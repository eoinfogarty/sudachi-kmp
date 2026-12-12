/*
 * Unified JNI shim for ie.redstar.sudachi.internal.SudachiJni (JVM & Android).
 */
#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

#include "sudachi_kmp.h"

static jlong create_engine(JNIEnv *env, jbyteArray dictionary) {
    if (dictionary == NULL) return 0;
    jsize length = (*env)->GetArrayLength(env, dictionary);
    if (length <= 0) return 0;
    jbyte *bytes = (*env)->GetByteArrayElements(env, dictionary, NULL);
    if (bytes == NULL) return 0;
    void *engine = sudachi_engine_new((const uint8_t *)bytes, (size_t)length);
    (*env)->ReleaseByteArrayElements(env, dictionary, bytes, JNI_ABORT);
    return (jlong)(intptr_t)engine;
}

static jlong create_engine_from_path(JNIEnv *env, jstring path) {
    if (path == NULL) return 0;
    const char *native_path = (*env)->GetStringUTFChars(env, path, NULL);
    if (native_path == NULL) return 0;
    void *engine = sudachi_engine_from_path(native_path);
    (*env)->ReleaseStringUTFChars(env, path, native_path);
    return (jlong)(intptr_t)engine;
}

static uint8_t *utf8_from_jstring(JNIEnv *env, jstring text, size_t *length) {
    if (text == NULL) return NULL;
    jsize units = (*env)->GetStringLength(env, text);
    const jchar *chars = (*env)->GetStringChars(env, text, NULL);
    if (chars == NULL) return NULL;
    size_t capacity = (size_t)units * 3 + 1;
    uint8_t *result = (uint8_t *)malloc(capacity);
    if (result == NULL) {
        (*env)->ReleaseStringChars(env, text, chars);
        return NULL;
    }
    size_t cursor = 0;
    for (jsize i = 0; i < units; i++) {
        uint32_t codepoint = chars[i];
        if (codepoint >= 0xd800 && codepoint <= 0xdbff && i + 1 < units &&
            chars[i + 1] >= 0xdc00 && chars[i + 1] <= 0xdfff) {
            codepoint = 0x10000 + ((codepoint - 0xd800) << 10) + (chars[++i] - 0xdc00);
        }
        if (codepoint <= 0x7f) {
            result[cursor++] = (uint8_t)codepoint;
        } else if (codepoint <= 0x7ff) {
            result[cursor++] = (uint8_t)(0xc0 | (codepoint >> 6));
            result[cursor++] = (uint8_t)(0x80 | (codepoint & 0x3f));
        } else if (codepoint <= 0xffff) {
            result[cursor++] = (uint8_t)(0xe0 | (codepoint >> 12));
            result[cursor++] = (uint8_t)(0x80 | ((codepoint >> 6) & 0x3f));
            result[cursor++] = (uint8_t)(0x80 | (codepoint & 0x3f));
        } else {
            result[cursor++] = (uint8_t)(0xf0 | (codepoint >> 18));
            result[cursor++] = (uint8_t)(0x80 | ((codepoint >> 12) & 0x3f));
            result[cursor++] = (uint8_t)(0x80 | ((codepoint >> 6) & 0x3f));
            result[cursor++] = (uint8_t)(0x80 | (codepoint & 0x3f));
        }
    }
    (*env)->ReleaseStringChars(env, text, chars);
    *length = cursor;
    return result;
}

static jstring utf16_jstring(JNIEnv *env, const uint8_t *bytes, size_t length) {
    jchar *chars = (jchar *)malloc((length * 2 + 1) * sizeof(jchar));
    if (chars == NULL) return NULL;
    size_t cursor = 0;
    size_t i = 0;
    while (i < length) {
        uint32_t codepoint;
        uint8_t first = bytes[i++];
        if (first < 0x80) {
            codepoint = first;
        } else if ((first & 0xe0) == 0xc0 && i < length) {
            codepoint = ((uint32_t)(first & 0x1f) << 6) | (bytes[i++] & 0x3f);
        } else if ((first & 0xf0) == 0xe0 && i + 1 < length) {
            uint8_t second = bytes[i++];
            uint8_t third = bytes[i++];
            codepoint = ((uint32_t)(first & 0x0f) << 12) |
                ((uint32_t)(second & 0x3f) << 6) | (third & 0x3f);
        } else if ((first & 0xf8) == 0xf0 && i + 2 < length) {
            uint8_t second = bytes[i++];
            uint8_t third = bytes[i++];
            uint8_t fourth = bytes[i++];
            codepoint = ((uint32_t)(first & 0x07) << 18) |
                ((uint32_t)(second & 0x3f) << 12) |
                ((uint32_t)(third & 0x3f) << 6) | (fourth & 0x3f);
        } else {
            codepoint = 0xfffd;
        }
        if (codepoint <= 0xffff) {
            chars[cursor++] = (jchar)codepoint;
        } else {
            codepoint -= 0x10000;
            chars[cursor++] = (jchar)(0xd800 | (codepoint >> 10));
            chars[cursor++] = (jchar)(0xdc00 | (codepoint & 0x3ff));
        }
    }
    jstring result = (*env)->NewString(env, chars, (jsize)cursor);
    free(chars);
    return result;
}

static jstring analyze_mode(JNIEnv *env, jlong handle, jstring text, jbyte mode) {
    size_t text_length = 0;
    uint8_t *utf8 = utf8_from_jstring(env, text, &text_length);
    if (utf8 == NULL) return NULL;
    SudachiBuffer result = sudachi_engine_analyze_mode(
        (SudachiEngine *)(intptr_t)handle,
        (const uint8_t *)utf8,
        text_length,
        (uint8_t)mode
    );
    free(utf8);
    if (result.ptr == NULL) return NULL;
    jstring output = utf16_jstring(env, result.ptr, result.len);
    sudachi_buffer_free(result);
    return output;
}

JNIEXPORT jlong JNICALL
Java_ie_redstar_sudachi_internal_SudachiJni_nativeCreate(
    JNIEnv *env, jobject self, jbyteArray dictionary) {
    (void)self;
    return create_engine(env, dictionary);
}

JNIEXPORT jlong JNICALL
Java_ie_redstar_sudachi_internal_SudachiJni_nativeCreateFromPath(
    JNIEnv *env, jobject self, jstring path) {
    (void)self;
    return create_engine_from_path(env, path);
}

JNIEXPORT jstring JNICALL
Java_ie_redstar_sudachi_internal_SudachiJni_nativeAnalyzeMode(
    JNIEnv *env, jobject self, jlong handle, jstring text, jbyte mode) {
    (void)self;
    return analyze_mode(env, handle, text, mode);
}

JNIEXPORT void JNICALL
Java_ie_redstar_sudachi_internal_SudachiJni_nativeFree(
    JNIEnv *env, jobject self, jlong handle) {
    (void)env;
    (void)self;
    sudachi_engine_free((SudachiEngine *)(intptr_t)handle);
}
