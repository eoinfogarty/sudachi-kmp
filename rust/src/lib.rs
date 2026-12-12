use std::rc::Rc;

use serde::Serialize;
use sudachi::analysis::stateless_tokenizer::StatelessTokenizer;
use sudachi::analysis::{Mode, Tokenize};
use sudachi::dic::dictionary::JapaneseDictionary;
use sudachi::dic::DictionaryAccess;
use wasm_bindgen::prelude::*;

#[repr(C)]
pub struct SudachiBuffer {
    pub ptr: *mut u8,
    pub len: usize,
}

#[derive(Serialize)]
struct Morpheme {
    surface: String,
    #[serde(rename = "dictionaryForm")]
    dictionary_form: String,
    reading: Option<String>,
    #[serde(rename = "normalizedForm")]
    normalized_form: Option<String>,
    #[serde(rename = "partOfSpeech")]
    part_of_speech: Vec<String>,
    start: usize,
    #[serde(rename = "endExclusive")]
    end_exclusive: usize,
    #[serde(rename = "isOov")]
    is_oov: bool,
}

fn dictionary_from_system_bytes(
    bytes: Vec<u8>,
) -> sudachi::prelude::SudachiResult<JapaneseDictionary> {
    let cfg = sudachi::config::Config::new_embedded()?;
    let storage = sudachi::dic::storage::SudachiDicData::new(
        sudachi::dic::storage::Storage::Owned(bytes),
    );
    JapaneseDictionary::from_cfg_storage(&cfg, storage)
}

/// A browser-local Sudachi tokenizer backed by an owned dictionary byte buffer.
#[wasm_bindgen]
pub struct SudachiTokenizer {
    dictionary: Rc<JapaneseDictionary>,
}

#[wasm_bindgen]
impl SudachiTokenizer {
    /// Construct a tokenizer from a Sudachi `system_*.dic` byte array.
    #[wasm_bindgen(constructor)]
    pub fn new(dictionary: Vec<u8>) -> Result<SudachiTokenizer, JsValue> {
        dictionary_from_system_bytes(dictionary)
            .map(|dictionary| SudachiTokenizer {
                dictionary: Rc::new(dictionary),
            })
            .map_err(|error| JsValue::from_str(&format!("Sudachi dictionary load failed: {error}")))
    }

    /// Analyze text in Sudachi mode (A, B, or C) and return JSON morphemes with UTF-16 offsets.
    #[wasm_bindgen(js_name = analyzeJson)]
    pub fn analyze_json(&self, text: &str, mode: Option<String>) -> Result<String, JsValue> {
        let split_mode = match mode.as_deref() {
            Some("A") | Some("a") => Mode::A,
            Some("C") | Some("c") => Mode::C,
            _ => Mode::B,
        };
        analyze_json_impl(Rc::clone(&self.dictionary), text, split_mode)
            .map_err(|error| JsValue::from_str(&error))
    }
}

/// Streams dictionary chunks into a single pre-allocated WASM buffer so the
/// browser never holds a full JS Uint8Array alongside the WASM copy.
#[wasm_bindgen]
pub struct SudachiDictionaryBuilder {
    buf: Vec<u8>,
}

#[wasm_bindgen]
impl SudachiDictionaryBuilder {
    #[wasm_bindgen(constructor)]
    pub fn new(capacity: usize) -> SudachiDictionaryBuilder {
        SudachiDictionaryBuilder {
            buf: Vec::with_capacity(capacity),
        }
    }

    #[wasm_bindgen(js_name = appendChunk)]
    pub fn append_chunk(&mut self, chunk: &[u8]) {
        self.buf.extend_from_slice(chunk);
    }

    pub fn len(&self) -> usize {
        self.buf.len()
    }

    pub fn build(self) -> Result<SudachiTokenizer, JsValue> {
        dictionary_from_system_bytes(self.buf)
            .map(|dictionary| SudachiTokenizer {
                dictionary: Rc::new(dictionary),
            })
            .map_err(|error| JsValue::from_str(&format!("Sudachi dictionary load failed: {error}")))
    }
}

fn analyze_json_impl<T>(dictionary: T, text: &str, split_mode: Mode) -> Result<String, String>
where
    T: DictionaryAccess + Clone,
{
    let tokenizer = StatelessTokenizer::new(dictionary);
    let morphemes = tokenizer
        .tokenize(text, split_mode, false)
        .map_err(|error| format!("Sudachi analysis failed: {error}"))?;

    // Sudachi exposes code-point offsets (`begin_c`/`end_c`). Kotlin and JS
    // String ranges use UTF-16 code units, so convert at the boundary in O(n).
    let mut utf16_offsets = Vec::with_capacity(text.chars().count() + 1);
    let mut current_utf16_offset = 0usize;
    for c in text.chars() {
        utf16_offsets.push(current_utf16_offset);
        current_utf16_offset += c.len_utf16();
    }
    utf16_offsets.push(current_utf16_offset);

    let to_utf16 = |code_point: usize| -> usize {
        utf16_offsets
            .get(code_point)
            .copied()
            .unwrap_or(current_utf16_offset)
    };

    let output = morphemes
        .iter()
        .map(|morpheme| Morpheme {
            surface: morpheme.surface().to_string(),
            dictionary_form: morpheme.dictionary_form().to_string(),
            reading: non_empty(morpheme.reading_form()),
            normalized_form: non_empty(morpheme.normalized_form()),
            part_of_speech: morpheme.part_of_speech().to_vec(),
            start: to_utf16(morpheme.begin_c()),
            end_exclusive: to_utf16(morpheme.end_c()),
            is_oov: morpheme.is_oov(),
        })
        .collect::<Vec<_>>();

    serde_json::to_string(&output)
        .map_err(|error| format!("Sudachi JSON encoding failed: {error}"))
}

fn non_empty(value: &str) -> Option<String> {
    (!value.is_empty()).then(|| value.to_string())
}

#[no_mangle]
pub extern "C" fn sudachi_engine_new(
    dictionary: *const u8,
    dictionary_len: usize,
) -> *mut JapaneseDictionary {
    if dictionary.is_null() || dictionary_len == 0 {
        return std::ptr::null_mut();
    }
    let bytes = unsafe { std::slice::from_raw_parts(dictionary, dictionary_len) }.to_vec();
    match dictionary_from_system_bytes(bytes) {
        Ok(dictionary) => Box::into_raw(Box::new(dictionary)),
        Err(_) => std::ptr::null_mut(),
    }
}

#[cfg(not(target_arch = "wasm32"))]
#[no_mangle]
pub extern "C" fn sudachi_engine_from_path(
    path: *const std::os::raw::c_char,
) -> *mut JapaneseDictionary {
    if path.is_null() {
        return std::ptr::null_mut();
    }
    let c_str = unsafe { std::ffi::CStr::from_ptr(path) };
    let Ok(path_str) = c_str.to_str() else {
        return std::ptr::null_mut();
    };
    let file = match std::fs::File::open(path_str) {
        Ok(f) => f,
        Err(_) => return std::ptr::null_mut(),
    };
    let mmap = match unsafe { memmap2::Mmap::map(&file) } {
        Ok(m) => m,
        Err(_) => return std::ptr::null_mut(),
    };
    let cfg = match sudachi::config::Config::new_embedded() {
        Ok(c) => c,
        Err(_) => return std::ptr::null_mut(),
    };
    let storage = sudachi::dic::storage::SudachiDicData::new(
        sudachi::dic::storage::Storage::File(mmap),
    );
    match JapaneseDictionary::from_cfg_storage(&cfg, storage) {
        Ok(dic) => Box::into_raw(Box::new(dic)),
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "C" fn sudachi_engine_analyze_mode(
    engine: *mut JapaneseDictionary,
    text: *const u8,
    text_len: usize,
    mode: u8,
) -> SudachiBuffer {
    if engine.is_null() || text.is_null() {
        return SudachiBuffer {
            ptr: std::ptr::null_mut(),
            len: 0,
        };
    }
    let text = unsafe { std::slice::from_raw_parts(text, text_len) };
    let Ok(text) = std::str::from_utf8(text) else {
        return SudachiBuffer {
            ptr: std::ptr::null_mut(),
            len: 0,
        };
    };
    let split_mode = match mode {
        b'A' | b'a' | 0 => Mode::A,
        b'C' | b'c' | 2 => Mode::C,
        _ => Mode::B,
    };
    let result = unsafe { analyze_json_impl(&*engine, text, split_mode) };
    let Ok(result) = result else {
        return SudachiBuffer {
            ptr: std::ptr::null_mut(),
            len: 0,
        };
    };
    // Export an exact-length allocation so the C caller can free it without
    // knowing the Vec's spare capacity.
    let bytes = result.into_bytes().into_boxed_slice();
    let len = bytes.len();
    SudachiBuffer {
        ptr: Box::into_raw(bytes) as *mut u8,
        len,
    }
}

#[no_mangle]
pub extern "C" fn sudachi_engine_analyze(
    engine: *mut JapaneseDictionary,
    text: *const u8,
    text_len: usize,
) -> SudachiBuffer {
    sudachi_engine_analyze_mode(engine, text, text_len, b'B')
}

#[no_mangle]
pub extern "C" fn sudachi_engine_free(engine: *mut JapaneseDictionary) {
    if !engine.is_null() {
        unsafe {
            drop(Box::from_raw(engine));
        }
    }
}

#[no_mangle]
pub extern "C" fn sudachi_buffer_free(buffer: SudachiBuffer) {
    if !buffer.ptr.is_null() {
        let slice = std::ptr::slice_from_raw_parts_mut(buffer.ptr, buffer.len);
        unsafe {
            drop(Box::from_raw(slice));
        }
    }
}
