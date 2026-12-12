package ie.redstar.sudachi

/**
 * Sudachi morphological unit split granularity.
 *
 * - [A]: Shortest unit (comparable to UniDic short units).
 * - [B]: Middle unit (default balanced word segmentation).
 * - [C]: Longest unit (named entities and compound nouns).
 */
enum class SplitMode {
    A,
    B,
    C,
}
