package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class SmsHistoryStatus(val displayLabel: String) {
    COMPOSING("Đang xử lý AI"),
    SENT_AUTO("Đã gửi tự động"),
    READY_TO_SEND("Sẵn sàng gửi"),
    OPENED_SMS("Đã mở SMS"),
    REMOTE_CMD("Lệnh từ xa"),
    BLOCKED_UNKNOWN("Chặn số lạ"),
    SKIPPED_LOOP("Tránh lặp tin"),
    ERROR_SEND_SMS("Lỗi gửi SMS"),
    ERROR_NETWORK("Lỗi mạng"),
    ERROR_API("Lỗi Groq API"),
    ERROR_NO_KEY("Thiếu API Key");

    companion object {
        fun fromName(name: String): SmsHistoryStatus =
            entries.firstOrNull { it.name == name } ?: ERROR_API
    }
}

@Entity(tableName = "sms_history")
data class SmsHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val senderNumber: String,
    val senderLabel: String = "",
    val question: String,
    val reply: String,
    val modelUsed: String,
    val status: String,
    val errorMessage: String = "",
    val charCount: Int = 0,
    val latencyMs: Long = 0,
    val createdAt: Long = System.currentTimeMillis()
) {
    val statusEnum: SmsHistoryStatus
        get() = SmsHistoryStatus.fromName(status)
}
