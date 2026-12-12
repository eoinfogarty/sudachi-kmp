use serde::Serialize;
use sudachi::analysis::stateless_tokenizer::StatelessTokenizer;
use sudachi::analysis::{Mode, Tokenize};
use sudachi::dic::dictionary::JapaneseDictionary;
use sudachi::dic::DictionaryAccess;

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

#[cfg(not(target_arch = "wasm32"))]
fn dictionary_from_system_path(
    path_str: &str,
) -> Option<JapaneseDictionary> {
    let file = std::fs::File::open(path_str).ok()?;
    let mmap = unsafe { memmap2::Mmap::map(&file) }.ok()?;
    let cfg = sudachi::config::Config::new_embedded().ok()?;
    let storage = sudachi::dic::storage::SudachiDicData::new(
        sudachi::dic::storage::Storage::File(mmap),
    );
    JapaneseDictionary::from_cfg_storage(&cfg, storage).ok()
}

#[cfg(target_arch = "wasm32")]
mod wasm_bridge {
    use std::rc::Rc;

    use sudachi::analysis::Mode;
    use sudachi::dic::dictionary::JapaneseDictionary;
    use wasm_bindgen::prelude::*;

    use super::{analyze_json_impl, dictionary_from_system_bytes};

    /// Browser-local Sudachi tokenizer backed by an owned dictionary byte buffer.
    #[wasm_bindgen]
    pub struct SudachiTokenizer {
        dictionary: Rc<JapaneseDictionary>,
    }

    #[wasm_bindgen]
    impl SudachiTokenizer {
        #[wasm_bindgen(constructor)]
        pub fn new(dictionary: Vec<u8>) -> Result<SudachiTokenizer, JsValue> {
            dictionary_from_system_bytes(dictionary)
                .map(|dictionary| SudachiTokenizer {
                    dictionary: Rc::new(dictionary),
                })
                .map_err(|error| JsValue::from_str(&format!("Sudachi dictionary load failed: {error}")))
        }

        #[wasm_bindgen(js_name = analyzeJson)]
        pub fn analyze_json(&self, text: &str, mode: Option<String>) -> Result<String, JsValue> {
            let split_mode = parse_mode_str(mode.as_deref());
            analyze_json_impl(Rc::clone(&self.dictionary), text, split_mode)
                .map_err(|error| JsValue::from_str(&error))
        }
    }

    /// Streams dictionary chunks into a single pre-allocated WASM buffer.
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

    fn parse_mode_str(mode: Option<&str>) -> Mode {
        match mode {
            Some("A") | Some("a") => Mode::A,
            Some("C") | Some("c") => Mode::C,
            _ => Mode::B,
        }
    }
}

#[cfg(not(target_arch = "wasm32"))]
fn parse_mode_byte(mode: u8) -> Mode {
    match mode {
        b'A' | b'a' | 0 => Mode::A,
        b'C' | b'c' | 2 => Mode::C,
        _ => Mode::B,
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

#[cfg(target_os = "ios")]
mod c_abi {
    use sudachi::dic::dictionary::JapaneseDictionary;

    use super::{
        analyze_json_impl, dictionary_from_system_bytes, dictionary_from_system_path,
        parse_mode_byte,
    };

    #[repr(C)]
    pub struct SudachiBuffer {
        pub ptr: *mut u8,
        pub len: usize,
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
        match dictionary_from_system_path(path_str) {
            Some(dic) => Box::into_raw(Box::new(dic)),
            None => std::ptr::null_mut(),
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
        let result = unsafe { analyze_json_impl(&*engine, text, parse_mode_byte(mode)) };
        let Ok(result) = result else {
            return SudachiBuffer {
                ptr: std::ptr::null_mut(),
                len: 0,
            };
        };
        let bytes = result.into_bytes().into_boxed_slice();
        let len = bytes.len();
        SudachiBuffer {
            ptr: Box::into_raw(bytes) as *mut u8,
            len,
        }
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
}

#[cfg(not(any(target_arch = "wasm32", target_os = "ios")))]
mod jni_bridge {
    use jni::objects::{JByteArray, JObject, JString};
    use jni::sys::{jbyte, jlong, jstring};
    use jni::JNIEnv;
    use sudachi::dic::dictionary::JapaneseDictionary;

    use super::{
        analyze_json_impl, dictionary_from_system_bytes, dictionary_from_system_path, parse_mode_byte,
    };

    #[no_mangle]
    pub extern "system" fn Java_ie_redstar_sudachi_internal_SudachiJni_nativeCreate(
        env: JNIEnv,
        _class: JObject,
        dictionary: JByteArray,
    ) -> jlong {
        if dictionary.is_null() {
            return 0;
        }
        let Ok(bytes) = env.convert_byte_array(dictionary) else {
            return 0;
        };
        if bytes.is_empty() {
            return 0;
        }
        match dictionary_from_system_bytes(bytes) {
            Ok(dic) => Box::into_raw(Box::new(dic)) as jlong,
            Err(_) => 0,
        }
    }

    #[no_mangle]
    pub extern "system" fn Java_ie_redstar_sudachi_internal_SudachiJni_nativeCreateFromPath(
        mut env: JNIEnv,
        _class: JObject,
        path: JString,
    ) -> jlong {
        if path.is_null() {
            return 0;
        }
        let Ok(path_jstr) = env.get_string(&path) else {
            return 0;
        };
        let path_cow: std::borrow::Cow<'_, str> = (&path_jstr).into();
        match dictionary_from_system_path(path_cow.as_ref()) {
            Some(dic) => Box::into_raw(Box::new(dic)) as jlong,
            None => 0,
        }
    }

    #[no_mangle]
    pub extern "system" fn Java_ie_redstar_sudachi_internal_SudachiJni_nativeAnalyzeMode(
        mut env: JNIEnv,
        _class: JObject,
        handle: jlong,
        text: JString,
        mode: jbyte,
    ) -> jstring {
        if handle == 0 || text.is_null() {
            return std::ptr::null_mut();
        }
        let Ok(text_jstr) = env.get_string(&text) else {
            return std::ptr::null_mut();
        };
        let text_cow: std::borrow::Cow<'_, str> = (&text_jstr).into();
        let engine = unsafe { &*(handle as *const JapaneseDictionary) };
        let Ok(json) = analyze_json_impl(engine, text_cow.as_ref(), parse_mode_byte(mode as u8))
        else {
            return std::ptr::null_mut();
        };
        match env.new_string(json) {
            Ok(s) => s.into_raw(),
            Err(_) => std::ptr::null_mut(),
        }
    }

    #[no_mangle]
    pub extern "system" fn Java_ie_redstar_sudachi_internal_SudachiJni_nativeFree(
        _env: JNIEnv,
        _class: JObject,
        handle: jlong,
    ) {
        if handle != 0 {
            unsafe {
                drop(Box::from_raw(handle as *mut JapaneseDictionary));
            }
        }
    }
}
