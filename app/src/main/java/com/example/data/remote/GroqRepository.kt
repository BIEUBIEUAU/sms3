package com.example.data.remote

import com.example.data.local.ApiKeyEntry
import com.example.data.local.AppSettings
import com.example.domain.ConversationMemory
import com.example.domain.SmsLengthGuard
import com.example.domain.VietnameseDiacriticStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ApiKeyHealthUpdate(
    val keyId: String,
    val exhaustedUntilMs: Long,
    val status: String,
    val success: Boolean,
    val latencyMs: Long
)

sealed class GroqResult {
    data class Success(
        val reply: String,
        val modelUsed: String,
        val usedKeyId: String,
        val usedKeyLabel: String,
        val latencyMs: Long,
        val wasAutoShortened: Boolean,
        val usedFallbackModel: Boolean = false,
        val didFailoverKey: Boolean = false
    ) : GroqResult()

    data class Failure(
        val errorMessage: String,
        val isNetworkError: Boolean,
        val isMissingKey: Boolean = false,
        val latencyMs: Long = 0L
    ) : GroqResult()
}

class GroqRepository(private val apiService: GroqApiService) {

    /**
     * Generates a concise Vietnamese SMS reply by automatically failing over across
     * enabled API keys whenever a key hits HTTP 429 (quota/rate limit), 401/403 (auth error),
     * or 5xx/timeout errors.
     */
    suspend fun generateConciseSmsReplyWithPool(
        apiKeys: List<ApiKeyEntry>,
        model: String,
        question: String,
        maxChars: Int,
        stripAccents: Boolean = false,
        recentTurns: List<ConversationMemory.Turn> = emptyList(),
        allowFallbackModel: Boolean = true,
        onKeyHealthUpdate: (ApiKeyHealthUpdate) -> Unit = {}
    ): GroqResult = withContext(Dispatchers.IO) {
        val enabledKeys = apiKeys.filter { it.enabled && it.apiKey.isNotBlank() }
        if (enabledKeys.isEmpty()) {
            return@withContext GroqResult.Failure(
                errorMessage = "Chưa có Groq API Key đang bật. Vào Cài đặt để thêm ít nhất 1 khóa.",
                isNetworkError = false,
                isMissingKey = true
            )
        }

        val now = System.currentTimeMillis()
        // Prioritize non-exhausted keys in user order; if all are cooling down, still try soonest-expiring keys last
        val orderedKeys = enabledKeys.filter { !it.isCoolingDown(now) } +
            enabledKeys.filter { it.isCoolingDown(now) }.sortedBy { it.exhaustedUntilMs }

        val cleanModel = model.trim()
        val modelsToTry = buildList {
            add(cleanModel)
            if (allowFallbackModel && cleanModel != AppSettings.FALLBACK_GROQ_MODEL) {
                add(AppSettings.FALLBACK_GROQ_MODEL)
            }
        }

        val accentRule = if (stripAccents) {
            "- Viết tiếng Việt KHÔNG DẤU (chuẩn ASCII) để gửi gọn trong SMS GSM-7."
        } else {
            "- Trả lời bằng tiếng Việt tự nhiên, có dấu đầy đủ, dễ hiểu."
        }
        val targetSoftMax = (maxChars - 5).coerceAtLeast(30)
        val systemPrompt = """
            Bạn là trợ lý trả lời SMS tiếng Việt.
            QUY TẮC BẮT BUỘC (KHÔNG ĐƯỢC VI PHẠM):
            $accentRule
            - Độ dài câu trả lời TUYỆT ĐỐI KHÔNG VƯỢT QUÁ $maxChars ký tự (tốt nhất ≤ $targetSoftMax ký tự, tính cả dấu cách và dấu câu).
            - Trả lời thẳng vào ý chính, không markdown, không xuống dòng thừa, không tiền tố như "Trả lời:".
            - Ưu tiên câu văn trọn nghĩa, không bị cắt cụt giữa chừng.
        """.trimIndent()

        val conversationMessages = buildList {
            add(GroqChatMessage("system", systemPrompt))
            recentTurns.forEach { turn ->
                add(GroqChatMessage("user", turn.question))
                add(GroqChatMessage("assistant", turn.reply))
            }
            add(GroqChatMessage("user", question.trim()))
        }

        val totalStart = System.currentTimeMillis()
        var lastErrorMsg = "Tất cả Groq API Key đều không phản hồi."
        var lastIsNetwork = false
        var attemptedCount = 0

        for ((modelIdx, candidateModel) in modelsToTry.withIndex()) {
            val isFallbackModel = modelIdx > 0
            val maxTokensForLimit = (maxChars * 2).coerceIn(80, 320)

            for (keyEntry in orderedKeys) {
                attemptedCount += 1
                val keyStart = System.currentTimeMillis()
                val attempt = callGroq(
                    apiKey = keyEntry.apiKey.trim(),
                    model = candidateModel,
                    messages = conversationMessages,
                    maxTokens = maxTokensForLimit
                )
                val keyLatency = System.currentTimeMillis() - keyStart

                when (attempt) {
                    is InternalCallResult.Error -> {
                        lastErrorMsg = attempt.message
                        lastIsNetwork = attempt.isNetworkError

                        val cooldownMs = when (attempt.httpCode) {
                            429 -> attempt.retryAfterMs ?: AppSettings.RATE_LIMIT_COOLDOWN_MS
                            401, 403 -> AppSettings.AUTH_ERROR_COOLDOWN_MS
                            else -> 0L
                        }
                        val statusLabel = when (attempt.httpCode) {
                            429 -> "Hết hạn mức (429) • nghỉ đến ${formatClock(System.currentTimeMillis() + cooldownMs)}"
                            401, 403 -> "Khóa lỗi (${attempt.httpCode})"
                            404 -> "Không tìm thấy model (404)"
                            in 500..599 -> "Máy chủ bận (${attempt.httpCode})"
                            else -> if (attempt.isNetworkError) "Lỗi mạng" else "Lỗi API"
                        }
                        onKeyHealthUpdate(
                            ApiKeyHealthUpdate(
                                keyId = keyEntry.id,
                                exhaustedUntilMs = if (cooldownMs > 0L) System.currentTimeMillis() + cooldownMs else 0L,
                                status = statusLabel,
                                success = false,
                                latencyMs = keyLatency
                            )
                        )

                        // Fail fast if device has no Internet connection
                        if (attempt.isNoHostNetwork) {
                            return@withContext GroqResult.Failure(
                                errorMessage = attempt.message,
                                isNetworkError = true,
                                latencyMs = System.currentTimeMillis() - totalStart
                            )
                        }
                        // Otherwise continue to next API key!
                    }

                    is InternalCallResult.Ok -> {
                        var candidateText = normalizeCandidate(attempt.text, stripAccents)
                        var shortened = false

                        if (candidateText.length > maxChars) {
                            val shortenLimit = (maxChars - 6).coerceAtLeast(25)
                            for (pass in 1..2) {
                                val shortenPrompt = """
                                    Viết lại câu sau thật súc tích, giữ trọn ý chính, TUYỆT ĐỐI ≤ $shortenLimit ký tự (${if (stripAccents) "tiếng Việt KHÔNG DẤU" else "tiếng Việt có dấu"}), không giải thích thêm:
                                    "$candidateText"
                                """.trimIndent()
                                val retryRes = callGroq(
                                    apiKey = keyEntry.apiKey.trim(),
                                    model = candidateModel,
                                    messages = listOf(
                                        GroqChatMessage(
                                            "system",
                                            "Chuyên gia rút gọn SMS. Chỉ xuất nội dung cuối cùng dài tối đa $shortenLimit ký tự."
                                        ),
                                        GroqChatMessage("user", shortenPrompt)
                                    ),
                                    maxTokens = (maxChars * 2).coerceIn(60, 260)
                                )
                                if (retryRes is InternalCallResult.Ok) {
                                    candidateText = normalizeCandidate(retryRes.text, stripAccents)
                                    shortened = true
                                    if (candidateText.length <= maxChars) break
                                } else {
                                    break
                                }
                            }
                        }

                        val guaranteedReply = SmsLengthGuard.enforceMaxLength(candidateText, maxChars)
                        val totalLatency = System.currentTimeMillis() - totalStart
                        onKeyHealthUpdate(
                            ApiKeyHealthUpdate(
                                keyId = keyEntry.id,
                                exhaustedUntilMs = 0L,
                                status = "Sẵn sàng • ${keyLatency} ms",
                                success = true,
                                latencyMs = keyLatency
                            )
                        )
                        return@withContext GroqResult.Success(
                            reply = guaranteedReply,
                            modelUsed = candidateModel,
                            usedKeyId = keyEntry.id,
                            usedKeyLabel = keyEntry.label,
                            latencyMs = totalLatency,
                            wasAutoShortened = shortened || normalizeCandidate(attempt.text, stripAccents).length > maxChars,
                            usedFallbackModel = isFallbackModel,
                            didFailoverKey = attemptedCount > 1 && keyEntry.id != orderedKeys.first().id
                        )
                    }
                }
            }
        }

        GroqResult.Failure(
            errorMessage = "Đã thử ${orderedKeys.size} API Key nhưng đều lỗi. Gần nhất: $lastErrorMsg",
            isNetworkError = lastIsNetwork,
            latencyMs = System.currentTimeMillis() - totalStart
        )
    }

    suspend fun testSingleKey(
        keyEntry: ApiKeyEntry,
        model: String
    ): GroqResult = withContext(Dispatchers.IO) {
        val cleanKey = keyEntry.apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext GroqResult.Failure(
                errorMessage = "API Key rỗng.",
                isNetworkError = false,
                isMissingKey = true
            )
        }
        val start = System.currentTimeMillis()
        when (
            val res = callGroq(
                apiKey = cleanKey,
                model = model.trim(),
                messages = listOf(
                    GroqChatMessage("system", "Chỉ trả lời đúng 2 từ tiếng Việt: Sẵn sàng."),
                    GroqChatMessage("user", "Kiểm tra kết nối")
                ),
                maxTokens = 20
            )
        ) {
            is InternalCallResult.Ok -> GroqResult.Success(
                reply = SmsLengthGuard.cleanWhitespace(res.text),
                modelUsed = model.trim(),
                usedKeyId = keyEntry.id,
                usedKeyLabel = keyEntry.label,
                latencyMs = System.currentTimeMillis() - start,
                wasAutoShortened = false
            )
            is InternalCallResult.Error -> GroqResult.Failure(
                errorMessage = res.message,
                isNetworkError = res.isNetworkError,
                latencyMs = System.currentTimeMillis() - start
            )
        }
    }

    private fun normalizeCandidate(text: String, stripAccents: Boolean): String {
        val cleaned = SmsLengthGuard.cleanWhitespace(text)
        return if (stripAccents) VietnameseDiacriticStripper.strip(cleaned) else cleaned
    }

    private suspend fun callGroq(
        apiKey: String,
        model: String,
        messages: List<GroqChatMessage>,
        maxTokens: Int
    ): InternalCallResult {
        return try {
            val response = apiService.createChatCompletion(
                authorization = "Bearer $apiKey",
                request = GroqChatRequest(
                    model = model,
                    messages = messages,
                    temperature = 0.3,
                    maxTokens = maxTokens
                )
            )
            if (response.isSuccessful) {
                val content = response.body()
                    ?.choices
                    ?.firstOrNull()
                    ?.message
                    ?.content
                    ?.trim()
                if (!content.isNullOrEmpty()) {
                    InternalCallResult.Ok(content)
                } else {
                    InternalCallResult.Error("Groq AI không trả về nội dung.", false, false, response.code(), null)
                }
            } else {
                val code = response.code()
                val retryAfterSec = response.headers()["Retry-After"]?.toLongOrNull()
                val retryAfterMs = retryAfterSec?.coerceIn(30L, 3600L)?.times(1000L)
                val errorDetail = extractErrorDetail(response.errorBody()?.string())
                InternalCallResult.Error(
                    message = mapHttpError(code, errorDetail),
                    isNetworkError = false,
                    isNoHostNetwork = false,
                    httpCode = code,
                    retryAfterMs = retryAfterMs
                )
            }
        } catch (_: UnknownHostException) {
            InternalCallResult.Error("Không có kết nối Internet hoặc không tìm thấy máy chủ Groq.", true, true, 0, null)
        } catch (_: SocketTimeoutException) {
            InternalCallResult.Error("Hết thời gian chờ phản hồi từ Groq API.", true, false, 0, null)
        } catch (_: IOException) {
            InternalCallResult.Error("Lỗi kết nối mạng khi gọi Groq API.", true, false, 0, null)
        } catch (e: Exception) {
            InternalCallResult.Error("Lỗi không xác định: ${e.localizedMessage ?: "Thử lại sau."}", false, false, 0, null)
        }
    }

    private fun extractErrorDetail(rawBody: String?): String {
        if (rawBody.isNullOrBlank()) return ""
        return runCatching {
            val json = JSONObject(rawBody)
            val msg = json.optJSONObject("error")?.optString("message").orEmpty()
            msg.replace(Regex("gsk_[A-Za-z0-9_-]+"), "gsk_[REDACTED]").take(180)
        }.getOrDefault("")
    }

    private fun mapHttpError(code: Int, detail: String): String {
        return when (code) {
            401 -> "API Key không hợp lệ hoặc đã bị thu hồi (HTTP 401)."
            403 -> "Không có quyền truy cập model này (HTTP 403)."
            404 -> "Không tìm thấy model Groq đã chọn (HTTP 404)."
            429 -> "Đã chạm giới hạn gói miễn phí Groq (HTTP 429)."
            in 500..599 -> "Máy chủ Groq đang bận (HTTP $code)."
            else -> if (detail.isNotBlank()) "Lỗi Groq API ($code): $detail" else "Lỗi Groq API (HTTP $code)."
        }
    }

    private fun formatClock(timeMs: Long): String {
        return SimpleDateFormat("HH:mm", Locale.forLanguageTag("vi-VN")).format(Date(timeMs))
    }

    private sealed class InternalCallResult {
        data class Ok(val text: String) : InternalCallResult()
        data class Error(
            val message: String,
            val isNetworkError: Boolean,
            val isNoHostNetwork: Boolean,
            val httpCode: Int,
            val retryAfterMs: Long?
        ) : InternalCallResult()
    }
}
