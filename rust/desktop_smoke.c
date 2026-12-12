#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include "sudachi_kmp.h"

static uint8_t *read_file(const char *path, size_t *length) {
    FILE *file = fopen(path, "rb");
    if (file == NULL) return NULL;
    if (fseek(file, 0, SEEK_END) != 0) {
        fclose(file);
        return NULL;
    }
    long size = ftell(file);
    if (size <= 0 || fseek(file, 0, SEEK_SET) != 0) {
        fclose(file);
        return NULL;
    }
    uint8_t *bytes = (uint8_t *)malloc((size_t)size);
    if (bytes == NULL || fread(bytes, 1, (size_t)size, file) != (size_t)size) {
        free(bytes);
        fclose(file);
        return NULL;
    }
    fclose(file);
    *length = (size_t)size;
    return bytes;
}

int main(int argc, char **argv) {
    if (argc != 2) {
        fprintf(stderr, "usage: %s /path/to/system.dic\n", argv[0]);
        return 2;
    }

    size_t dictionary_length = 0;
    uint8_t *dictionary = read_file(argv[1], &dictionary_length);
    if (dictionary == NULL) {
        fprintf(stderr, "could not read dictionary: %s\n", argv[1]);
        return 1;
    }
    SudachiEngine *engine = sudachi_engine_new(dictionary, dictionary_length);
    free(dictionary);
    if (engine == NULL) {
        fprintf(stderr, "Sudachi rejected dictionary bytes\n");
        return 1;
    }

    /* The emoji is two UTF-16 code units; its expected span is 11..13. */
    const char *text = "今日は学校に行きます。😊";
    SudachiBuffer result = sudachi_engine_analyze(
        engine, (const uint8_t *)text, strlen(text));
    if (result.ptr == NULL || result.len == 0) {
        fprintf(stderr, "Sudachi returned no analysis\n");
        sudachi_engine_free(engine);
        return 1;
    }

    const char *json = (const char *)result.ptr;
    int valid = strstr(json, "\"surface\":\"今日\"") != NULL &&
        strstr(json, "\"surface\":\"😊\"") != NULL &&
        strstr(json, "\"start\":11,\"endExclusive\":13") != NULL;
    sudachi_buffer_free(result);
    sudachi_engine_free(engine);
    if (!valid) {
        fprintf(stderr, "analysis did not contain the expected mode-B spans\n");
        return 1;
    }
    printf("Desktop smoke check passed (%zu bytes).\n", result.len);
    return 0;
}
