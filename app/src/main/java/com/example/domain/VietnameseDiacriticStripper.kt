package com.example.domain

import java.text.Normalizer
import java.util.regex.Pattern

object VietnameseDiacriticStripper {
    private val combiningMarks = Pattern.compile("\\p{InCombiningDiacriticalMarks}+")

    fun strip(input: String): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        val noMarks = combiningMarks.matcher(decomposed).replaceAll("")
        return noMarks
            .replace('đ', 'd')
            .replace('Đ', 'D')
    }
}
