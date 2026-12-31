package com.example.domain

data class SmsSegmentInfo(
    val charCount: Int,
    val isUnicode: Boolean,
    val estimatedParts: Int,
    val singlePartLimit: Int
)

object SmsLengthGuard {

    fun cleanWhitespace(input: String): String {
        return input
            .replace(Regex("```[a-zA-Z]*"), "")
            .replace("```", "")
            .replace(Regex("\\*\\*|__"), "")
            .replace(Regex("^\\s*(Trả lời|AI|Bot)\\s*:\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('"')
    }

    /**
     * Strictly guarantees the SMS reply never exceeds maxChars (default 170).
     * Prefers cutting at a sentence boundary or word boundary.
     */
    fun enforceMaxLength(input: String, maxChars: Int): String {
        val cleaned = cleanWhitespace(input)
        val safeMax = maxChars.coerceAtLeast(10)
        if (cleaned.length <= safeMax) return cleaned

        val slice = cleaned.substring(0, safeMax - 1)
        val sentenceCut = maxOf(
            slice.lastIndexOf('.'),
            slice.lastIndexOf('!'),
            slice.lastIndexOf('?')
        )
        if (sentenceCut >= safeMax / 2) {
            return slice.substring(0, sentenceCut + 1).trim()
        }

        val lastSpace = slice.lastIndexOf(' ')
        val cut = if (lastSpace >= safeMax / 2) slice.substring(0, lastSpace) else slice
        return cut.trimEnd(',', ';', ':', ' ') + "…"
    }

    /**
     * Calculates SMS segment count aware of GSM-7 vs UCS-2 (Vietnamese diacritics).
     */
    fun estimateSegments(text: String): SmsSegmentInfo {
        val isUnicode = text.any { it.code > 127 }
        val singleLimit = if (isUnicode) 70 else 160
        val multiLimit = if (isUnicode) 67 else 153
        val len = text.length
        val parts = when {
            len == 0 -> 0
            len <= singleLimit -> 1
            else -> ((len - 1) / multiLimit) + 1
        }
        return SmsSegmentInfo(
            charCount = len,
            isUnicode = isUnicode,
            estimatedParts = parts,
            singlePartLimit = singleLimit
        )
    }
}
