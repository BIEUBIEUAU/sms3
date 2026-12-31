package com.example.domain

import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Prevents duplicate or infinite reply loops by tracking recent sender+message hashes
 * within a configurable cooldown window and ignoring known AI echo prefixes.
 */
class ReplyLoopGuard {
    private val recentProcessed = ConcurrentHashMap<String, Long>()
    private val recentAiReplies = ConcurrentHashMap<String, Long>()

    fun shouldSkip(
        normalizedSender: String,
        question: String,
        cooldownSeconds: Int,
        nowMs: Long = System.currentTimeMillis()
    ): SkipReason? {
        pruneOldEntries(nowMs, cooldownSeconds * 1000L * 4L)

        val cleanQuestion = question.trim().lowercase()
        val replyEchoKey = hashKey(normalizedSender, cleanQuestion)
        val lastEchoTime = recentAiReplies[replyEchoKey]
        if (lastEchoTime != null && nowMs - lastEchoTime < 10 * 60 * 1000L) {
            return SkipReason.ECHO_OF_AI_REPLY
        }

        val messageKey = hashKey(normalizedSender, cleanQuestion)
        val lastProcessed = recentProcessed[messageKey]
        if (lastProcessed != null && nowMs - lastProcessed < cooldownSeconds * 1000L) {
            return SkipReason.DUPLICATE_IN_COOLDOWN
        }
        return null
    }

    fun recordProcessed(
        normalizedSender: String,
        question: String,
        reply: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        recentProcessed[hashKey(normalizedSender, question.trim().lowercase())] = nowMs
        if (reply.isNotBlank()) {
            recentAiReplies[hashKey(normalizedSender, reply.trim().lowercase())] = nowMs
        }
    }

    fun clear() {
        recentProcessed.clear()
        recentAiReplies.clear()
    }

    private fun pruneOldEntries(nowMs: Long, maxAgeMs: Long) {
        val threshold = maxOf(maxAgeMs, 10 * 60 * 1000L)
        recentProcessed.entries.removeIf { nowMs - it.value > threshold }
        recentAiReplies.entries.removeIf { nowMs - it.value > threshold }
    }

    private fun hashKey(sender: String, body: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$sender|$body".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    enum class SkipReason(val message: String) {
        DUPLICATE_IN_COOLDOWN("Đã xử lý câu hỏi giống hệt gần đây. Bỏ qua để tránh lặp tin."),
        ECHO_OF_AI_REPLY("Nội dung trùng với câu trả lời AI vừa tạo. Bỏ qua để tránh vòng lặp vô hạn.")
    }
}
