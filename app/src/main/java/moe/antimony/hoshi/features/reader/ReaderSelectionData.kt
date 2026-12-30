package moe.antimony.hoshi.features.reader

data class ReaderSelectionData(
    val text: String,
    val sentence: String,
    val rect: ReaderSelectionRect,
    val normalizedOffset: Int?,
    val sentenceOffset: Int? = null,
    val chapterIndex: Int? = null,
    /** Whole sentences just before/after [sentence] (possibly from neighbouring paragraphs). */
    val contextBefore: String = "",
    val contextAfter: String = "",
)

data class ReaderSelectionRect(
    val x: Double,
    val y: Double,
    val width: Double,
    val height: Double,
)
