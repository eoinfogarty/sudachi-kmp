#include "sudachi_kmp.h"

int main(void) {
    SudachiEngine *engine = sudachi_engine_new((const unsigned char *)"", 0);
    SudachiBuffer empty = sudachi_engine_analyze_mode(engine, (const unsigned char *)"", 0, 'B');
    sudachi_buffer_free(empty);
    sudachi_engine_free(engine);
    return engine == 0 ? 0 : 1;
}
