package com.example.pdf.design

import android.graphics.Color

enum class PaperSizePreset(val widthPt: Float, val heightPt: Float) {
    AUTO(595f, 842f),
    A4(595f, 842f),
    LETTER(612f, 792f),
    LEGAL(612f, 1008f),
    A5(420f, 595f),
    RECEIPT(227f, 640f)
}

enum class PaperOrientation {
    AUTO,
    PORTRAIT,
    LANDSCAPE
}

enum class MarginPreset(val marginPt: Float) {
    NONE(0f),
    COMPACT(18f),
    STANDARD(36f),
    WIDE(56f)
}

enum class PaperDesignTemplate {
    PLAIN_CLEAN,
    CLASSIC_LETTERHEAD,
    EXECUTIVE_DOUBLE_FRAME,
    MINIMAL_ACCENT_HEADER,
    LINED_NOTEBOOK,
    DOTTED_GRID,
    CORNER_MARKS,
    OFFICIAL_BORDER
}

enum class MultiUpLayout(val pagesPerSheet: Int) {
    ONE_UP(1),
    TWO_UP(2),
    FOUR_UP(4)
}

data class PrintPaperConfig(
    val paperSize: PaperSizePreset = PaperSizePreset.A4,
    val orientation: PaperOrientation = PaperOrientation.AUTO,
    val marginPreset: MarginPreset = MarginPreset.STANDARD,
    val template: PaperDesignTemplate = PaperDesignTemplate.PLAIN_CLEAN,
    val multiUp: MultiUpLayout = MultiUpLayout.ONE_UP,
    val headerText: String = "",
    val footerText: String = "",
    val showPageNumbers: Boolean = true,
    val showDateStamp: Boolean = false,
    val accentColorArgb: Int = Color.parseColor("#172945")
)
