package com.example.domain

import android.net.Uri

object PhoneNumberUtils {

    /**
     * Normalizes Vietnamese and international phone numbers to a comparable local form
     * (e.g., "+84 912 345 678" -> "0912345678", "84912345678" -> "0912345678").
     */
    fun normalizeVietnamPhone(raw: String): String? {
        val stripped = raw.trim()
            .replace(Regex("[\\s\\-().]+"), "")
        if (stripped.isEmpty()) return null

        val hasPlus = stripped.startsWith("+")
        val digitsOnly = stripped.filter { it.isDigit() }
        if (digitsOnly.length < 7 || digitsOnly.length > 15) return null

        return when {
            digitsOnly.startsWith("84") && digitsOnly.length in 10..12 -> "0${digitsOnly.drop(2)}"
            digitsOnly.startsWith("0") -> digitsOnly
            hasPlus -> "+$digitsOnly"
            else -> digitsOnly
        }
    }

    fun matches(first: String, second: String): Boolean {
        val normA = normalizeVietnamPhone(first) ?: return false
        val normB = normalizeVietnamPhone(second) ?: return false
        if (normA == normB) return true
        val tailA = normA.filter { it.isDigit() }.takeLast(9)
        val tailB = normB.filter { it.isDigit() }.takeLast(9)
        return tailA.length >= 9 && tailA == tailB
    }

    fun formatForDisplay(normalized: String): String {
        return if (normalized.startsWith("0") && normalized.length == 10) {
            "${normalized.substring(0, 4)} ${normalized.substring(4, 7)} ${normalized.substring(7)}"
        } else {
            normalized
        }
    }

    fun maskForPrivacy(phone: String): String {
        val digits = phone.filter { it.isDigit() }
        if (digits.length < 6) return phone
        return "${digits.take(3)}••••${digits.takeLast(3)}"
    }

    fun buildSmsToUri(phone: String): Uri {
        val clean = phone.filter { it.isDigit() || it == '+' }
        return Uri.parse("smsto:${Uri.encode(clean)}")
    }
}
