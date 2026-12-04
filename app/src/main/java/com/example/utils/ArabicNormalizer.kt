package com.example.utils

object ArabicNormalizer {
    private val tashkeelRegex = Regex("[\u064B-\u065F\u0670\u06D6-\u06ED]")
    private val tatweelRegex = Regex("\u0640")
    private val whitespaceRegex = Regex("\\s+")

    /**
     * Produces a normalized search index string without ever mutating original stored Arabic text.
     * Unifies alef variants, alef maksura, teh marbuta, strips diacritics/tatweel, and normalizes digits.
     */
    fun normalizeForSearch(input: String): String {
        if (input.isBlank()) return ""
        val noDiacritics = tashkeelRegex.replace(input, "")
        val noTatweel = tatweelRegex.replace(noDiacritics, "")
        val sb = StringBuilder(noTatweel.length)
        for (ch in noTatweel) {
            sb.append(
                when (ch) {
                    'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                    'ى' -> 'ي'
                    'ة' -> 'ه'
                    'ؤ' -> 'و'
                    'ئ' -> 'ي'
                    '٠' -> '0'
                    '١' -> '1'
                    '٢' -> '2'
                    '٣' -> '3'
                    '٤' -> '4'
                    '٥' -> '5'
                    '٦' -> '6'
                    '٧' -> '7'
                    '٨' -> '8'
                    '٩' -> '9'
                    else -> ch.lowercaseChar()
                }
            )
        }
        return whitespaceRegex.replace(sb.toString(), " ").trim()
    }

    fun containsArabic(text: String): Boolean {
        return text.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' }
    }
}
