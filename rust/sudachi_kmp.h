#ifndef SUDACHI_KMP_H
#define SUDACHI_KMP_H

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

/* Opaque Rust-owned dictionary handle. Release with sudachi_engine_free. */
typedef struct SudachiEngine SudachiEngine;

/* Rust owns the returned bytes. Release every non-null result with sudachi_buffer_free. */
typedef struct {
    uint8_t *ptr;
    size_t len;
} SudachiBuffer;

SudachiEngine *sudachi_engine_new(const uint8_t *dictionary, size_t dictionary_len);
SudachiEngine *sudachi_engine_from_path(const char *path);
SudachiBuffer sudachi_engine_analyze_mode(
    SudachiEngine *engine, const uint8_t *text, size_t text_len, uint8_t mode);
SudachiBuffer sudachi_engine_analyze(
    SudachiEngine *engine, const uint8_t *text, size_t text_len);
void sudachi_engine_free(SudachiEngine *engine);
void sudachi_buffer_free(SudachiBuffer buffer);

#ifdef __cplusplus
}
#endif

#endif
