package com.example.data.local

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class AllowedNumber(
    val id: String,
    val label: String,
    val phoneNumber: String,
    val normalizedDigits: String,
    val simSlotLabel: String = "SIM 1"
)

@JsonClass(generateAdapter = true)
data class StoredApiKeyRecord(
    val id: String,
    val label: String,
    val encryptedKey: String,
    val enabled: Boolean = true,
    val exhaustedUntilMs: Long = 0L,
    val lastStatus: String = "",
    val lastSuccess: Boolean? = null,
    val lastLatencyMs: Long = 0L
)

data class ApiKeyEntry(
    val id: String,
    val label: String,
    val apiKey: String,
    val enabled: Boolean = true,
    val exhaustedUntilMs: Long = 0L,
    val lastStatus: String = "",
    val lastSuccess: Boolean? = null,
    val lastLatencyMs: Long = 0L
) {
    fun isCoolingDown(nowMs: Long = System.currentTimeMillis()): Boolean =
        exhaustedUntilMs > nowMs

    fun isReady(nowMs: Long = System.currentTimeMillis()): Boolean =
        enabled && apiKey.isNotBlank() && !isCoolingDown(nowMs)

    val maskedKey: String
        get() {
            if (apiKey.isBlank()) return "Chưa có khóa"
            if (apiKey.length <= 10) return "••••••••"
            return "${apiKey.take(6)}••••${apiKey.takeLast(4)}"
        }
}

data class AppSettings(
    val assistantEnabled: Boolean = true,
    val autoReplySmsEnabled: Boolean = true,
    val apiKeys: List<ApiKeyEntry> = emptyList(),
    val groqModel: String = DEFAULT_GROQ_MODEL,
    val fallbackModelEnabled: Boolean = true,
    val maxReplyChars: Int = DEFAULT_MAX_CHARS,
    val stripVietnameseAccents: Boolean = false,
    val receiveSimSlot: Int = SIM_SLOT_ALL, // -1 = all, 0 = SIM 1, 1 = SIM 2
    val sendSimSlot: Int = SIM_SLOT_AUTO_MATCH, // -1 = match incoming, 0 = SIM 1, 1 = SIM 2
    val loopCooldownSeconds: Int = DEFAULT_COOLDOWN_SECONDS,
    val conversationMemoryEnabled: Boolean = true,
    val remoteCommandsEnabled: Boolean = true,
    val batteryAlertEnabled: Boolean = false,
    val bootAutoStartEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val allowedNumbers: List<AllowedNumber> = emptyList(),
    val lastTestStatus: String = "",
    val lastTestSuccess: Boolean? = null,
    val lastTestLatencyMs: Long = 0L
) {
    val hasApiKey: Boolean
        get() = apiKeys.any { it.enabled && it.apiKey.isNotBlank() }

    val readyApiKeyCount: Int
        get() {
            val now = System.currentTimeMillis()
            return apiKeys.count { it.isReady(now) }
        }

    val enabledApiKeyCount: Int
        get() = apiKeys.count { it.enabled && it.apiKey.isNotBlank() }

    val primaryApiKey: String
        get() = apiKeys.firstOrNull { it.isReady() }?.apiKey
            ?: apiKeys.firstOrNull { it.enabled && it.apiKey.isNotBlank() }?.apiKey
            ?: ""

    companion object {
        const val SIM_SLOT_ALL = -1
        const val SIM_SLOT_AUTO_MATCH = -1
        const val SIM_SLOT_1 = 0
        const val SIM_SLOT_2 = 1

        const val DEFAULT_GROQ_MODEL = "llama-3.3-70b-versatile"
        const val FALLBACK_GROQ_MODEL = "llama-3.1-8b-instant"
        const val DEFAULT_MAX_CHARS = 160
        const val MIN_MAX_CHARS = 50
        const val MAX_ALLOWED_CHARS = 320
        const val DEFAULT_COOLDOWN_SECONDS = 30
        const val RATE_LIMIT_COOLDOWN_MS = 5 * 60 * 1000L
        const val AUTH_ERROR_COOLDOWN_MS = 60 * 60 * 1000L

        val CHAR_LIMIT_PRESETS: List<Pair<Int, String>> = listOf(
            70 to "1 tin có dấu",
            134 to "2 tin có dấu",
            160 to "1 tin không dấu",
            170 to "Chuẩn 170",
            306 to "2 tin không dấu"
        )

        val SUGGESTED_MODELS: List<Pair<String, String>> = listOf(
            "llama-3.3-70b-versatile" to "Llama 3.3 70B (Tiếng Việt rất tốt, miễn phí)",
            "llama-3.1-8b-instant" to "Llama 3.1 8B Instant (Siêu nhanh, ít chạm giới hạn)",
            "meta-llama/llama-4-scout-17b-16e-instruct" to "Llama 4 Scout 17B (Thế hệ mới, nhanh)",
            "gemma2-9b-it" to "Gemma 2 9B (Ngắn gọn, ổn định)"
        )
    }
}
