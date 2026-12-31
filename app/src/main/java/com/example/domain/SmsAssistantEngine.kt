package com.example.domain

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.local.AppSettings
import com.example.data.local.SecureSettingsStore
import com.example.data.local.SmsHistoryEntity
import com.example.data.local.SmsHistoryRepository
import com.example.data.local.SmsHistoryStatus
import com.example.data.remote.GroqRepository
import com.example.data.remote.GroqResult
import kotlinx.coroutines.flow.firstOrNull

sealed class ProcessOutcome {
    data class Success(
        val historyEntry: SmsHistoryEntity,
        val wasAutoShortened: Boolean,
        val sentAutomatically: Boolean = false
    ) : ProcessOutcome()

    data class RemoteCommandHandled(
        val historyEntry: SmsHistoryEntity,
        val reply: String
    ) : ProcessOutcome()

    data class Blocked(
        val historyEntry: SmsHistoryEntity,
        val reason: String
    ) : ProcessOutcome()

    data class SkippedLoop(
        val historyEntry: SmsHistoryEntity,
        val reason: String
    ) : ProcessOutcome()

    data class Disabled(val reason: String) : ProcessOutcome()

    data class Error(
        val historyEntry: SmsHistoryEntity,
        val message: String
    ) : ProcessOutcome()
}

class SmsAssistantEngine(
    private val context: Context,
    private val settingsStore: SecureSettingsStore,
    private val historyRepository: SmsHistoryRepository,
    private val groqRepository: GroqRepository,
    private val loopGuard: ReplyLoopGuard,
    private val conversationMemory: ConversationMemory,
    private val simSlotManager: SimSlotManager,
    private val autoSmsSender: AutoSmsSender,
    private val notificationHelper: StatusNotificationHelper
) {

    fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    suspend fun processIncomingMessage(
        rawSender: String,
        question: String,
        incomingSubId: Int = -1,
        incomingSlotIndex: Int = -1,
        isAutoBackground: Boolean = false,
        bypassLoopGuard: Boolean = false
    ): ProcessOutcome {
        val settings = settingsStore.settings.value
        val cleanQuestion = question.trim()
        val normalizedSender = PhoneNumberUtils.normalizeVietnamPhone(rawSender)
            ?: rawSender.trim()
        val displaySender = PhoneNumberUtils.formatForDisplay(normalizedSender)

        if (isAutoBackground && settings.receiveSimSlot >= 0) {
            val resolvedSlot = if (incomingSlotIndex >= 0) {
                incomingSlotIndex
            } else {
                simSlotManager.findSlotIndexBySubId(incomingSubId)
            }
            if (resolvedSlot != null && resolvedSlot != settings.receiveSimSlot) {
                return ProcessOutcome.Disabled(
                    "Bỏ qua SMS từ SIM ${resolvedSlot + 1} (chỉ lắng nghe SIM ${settings.receiveSimSlot + 1})."
                )
            }
        }

        val matchedAllowed = settings.allowedNumbers.firstOrNull {
            PhoneNumberUtils.matches(it.normalizedDigits, normalizedSender)
        }

        if (matchedAllowed == null) {
            val reason = "Số $displaySender chưa có trong danh sách được phép. Đã chặn để bảo mật."
            val blocked = SmsHistoryEntity(
                senderNumber = displaySender,
                senderLabel = "Số lạ",
                question = "[Đã ẩn nội dung số lạ để bảo mật]",
                reply = "",
                modelUsed = settings.groqModel,
                status = SmsHistoryStatus.BLOCKED_UNKNOWN.name,
                errorMessage = reason
            )
            val id = historyRepository.insert(blocked)
            return ProcessOutcome.Blocked(blocked.copy(id = id), reason)
        }

        if (settings.remoteCommandsEnabled) {
            val cmdReply = tryHandleRemoteCommand(
                commandRaw = cleanQuestion,
                normalizedSender = matchedAllowed.normalizedDigits,
                settings = settings
            )
            if (cmdReply != null) {
                val safeReply = finalizeReplyText(cmdReply, settings.maxReplyChars, settings.stripVietnameseAccents)
                val shouldSend = isAutoBackground && settings.autoReplySmsEnabled
                var status = SmsHistoryStatus.REMOTE_CMD
                var errorMsg = ""
                if (shouldSend) {
                    when (val sendRes = autoSmsSender.sendSms(
                        recipientPhone = matchedAllowed.normalizedDigits,
                        body = safeReply,
                        preferredSendSimSlot = settings.sendSimSlot,
                        incomingSubId = incomingSubId
                    )) {
                        is SmsSendResult.Sent -> status = SmsHistoryStatus.REMOTE_CMD
                        is SmsSendResult.Failed -> {
                            status = SmsHistoryStatus.ERROR_SEND_SMS
                            errorMsg = sendRes.reason
                        }
                    }
                }
                val entry = SmsHistoryEntity(
                    senderNumber = matchedAllowed.phoneNumber,
                    senderLabel = matchedAllowed.label,
                    question = cleanQuestion,
                    reply = safeReply,
                    modelUsed = "Hệ thống",
                    status = status.name,
                    errorMessage = errorMsg,
                    charCount = safeReply.length
                )
                val id = historyRepository.insert(entry)
                return ProcessOutcome.RemoteCommandHandled(entry.copy(id = id), safeReply)
            }
        }

        if (!settings.assistantEnabled) {
            return ProcessOutcome.Disabled(
                "Trợ lý đang tạm tắt. Nhắn BAT từ số được phép hoặc bật công tắc trong ứng dụng."
            )
        }

        if (!bypassLoopGuard) {
            val skipReason = loopGuard.shouldSkip(
                normalizedSender = matchedAllowed.normalizedDigits,
                question = cleanQuestion,
                cooldownSeconds = settings.loopCooldownSeconds
            )
            if (skipReason != null) {
                val skipped = SmsHistoryEntity(
                    senderNumber = matchedAllowed.phoneNumber,
                    senderLabel = matchedAllowed.label,
                    question = cleanQuestion,
                    reply = "",
                    modelUsed = settings.groqModel,
                    status = SmsHistoryStatus.SKIPPED_LOOP.name,
                    errorMessage = skipReason.message
                )
                val id = historyRepository.insert(skipped)
                return ProcessOutcome.SkippedLoop(skipped.copy(id = id), skipReason.message)
            }
        }

        if (!settings.hasApiKey) {
            val msg = "Chưa có Groq API Key đang bật. Vào Cài đặt để thêm khóa API."
            val entry = SmsHistoryEntity(
                senderNumber = matchedAllowed.phoneNumber,
                senderLabel = matchedAllowed.label,
                question = cleanQuestion,
                reply = "",
                modelUsed = settings.groqModel,
                status = SmsHistoryStatus.ERROR_NO_KEY.name,
                errorMessage = msg
            )
            val id = historyRepository.insert(entry)
            return ProcessOutcome.Error(entry.copy(id = id), msg)
        }

        if (!isNetworkAvailable()) {
            val msg = "Thiết bị không có kết nối Internet. Vui lòng kiểm tra Wi-Fi/4G."
            val entry = SmsHistoryEntity(
                senderNumber = matchedAllowed.phoneNumber,
                senderLabel = matchedAllowed.label,
                question = cleanQuestion,
                reply = "",
                modelUsed = settings.groqModel,
                status = SmsHistoryStatus.ERROR_NETWORK.name,
                errorMessage = msg
            )
            val id = historyRepository.insert(entry)
            return ProcessOutcome.Error(entry.copy(id = id), msg)
        }

        val pending = SmsHistoryEntity(
            senderNumber = matchedAllowed.phoneNumber,
            senderLabel = matchedAllowed.label,
            question = cleanQuestion,
            reply = "",
            modelUsed = settings.groqModel,
            status = SmsHistoryStatus.COMPOSING.name
        )
        val pendingId = historyRepository.insert(pending)

        val recentTurns = if (settings.conversationMemoryEnabled) {
            conversationMemory.getRecentTurns(matchedAllowed.normalizedDigits)
        } else {
            emptyList()
        }

        return when (
            val result = groqRepository.generateConciseSmsReplyWithPool(
                apiKeys = settings.apiKeys,
                model = settings.groqModel,
                question = cleanQuestion,
                maxChars = settings.maxReplyChars,
                stripAccents = settings.stripVietnameseAccents,
                recentTurns = recentTurns,
                allowFallbackModel = settings.fallbackModelEnabled,
                onKeyHealthUpdate = { update ->
                    settingsStore.updateApiKeyHealth(
                        id = update.keyId,
                        exhaustedUntilMs = update.exhaustedUntilMs,
                        status = update.status,
                        success = update.success,
                        latencyMs = update.latencyMs
                    )
                }
            )
        ) {
            is GroqResult.Success -> {
                val exactReply = finalizeReplyText(
                    text = result.reply,
                    maxChars = settings.maxReplyChars,
                    stripAccents = settings.stripVietnameseAccents
                )
                loopGuard.recordProcessed(
                    normalizedSender = matchedAllowed.normalizedDigits,
                    question = cleanQuestion,
                    reply = exactReply
                )
                if (settings.conversationMemoryEnabled) {
                    conversationMemory.recordTurn(matchedAllowed.normalizedDigits, cleanQuestion, exactReply)
                }

                var finalStatus = SmsHistoryStatus.READY_TO_SEND
                var sendErrorMsg = ""
                var didAutoSend = false

                if (isAutoBackground && settings.autoReplySmsEnabled) {
                    when (
                        val sendResult = autoSmsSender.sendSms(
                            recipientPhone = matchedAllowed.normalizedDigits,
                            body = exactReply,
                            preferredSendSimSlot = settings.sendSimSlot,
                            incomingSubId = incomingSubId
                        )
                    ) {
                        is SmsSendResult.Sent -> {
                            finalStatus = SmsHistoryStatus.SENT_AUTO
                            didAutoSend = true
                        }
                        is SmsSendResult.Failed -> {
                            finalStatus = SmsHistoryStatus.ERROR_SEND_SMS
                            sendErrorMsg = sendResult.reason
                        }
                    }
                }

                val modelTag = buildString {
                    append(result.modelUsed)
                    if (result.usedFallbackModel) append(" (dự phòng)")
                    append(" • ").append(result.usedKeyLabel)
                    if (result.didFailoverKey) append(" [chuyển API]")
                }

                val updated = pending.copy(
                    id = pendingId,
                    reply = exactReply,
                    modelUsed = modelTag,
                    status = finalStatus.name,
                    charCount = exactReply.length,
                    latencyMs = result.latencyMs,
                    errorMessage = sendErrorMsg
                )
                historyRepository.update(updated)

                if (settings.notificationsEnabled) {
                    val titlePrefix = if (didAutoSend) "Đã gửi trả lời tới" else "Đã soạn trả lời cho"
                    notificationHelper.showReplyReady("$titlePrefix ${matchedAllowed.label}", exactReply)
                }

                if (finalStatus == SmsHistoryStatus.ERROR_SEND_SMS) {
                    ProcessOutcome.Error(updated, sendErrorMsg)
                } else {
                    ProcessOutcome.Success(updated, result.wasAutoShortened, didAutoSend)
                }
            }

            is GroqResult.Failure -> {
                val status = when {
                    result.isMissingKey -> SmsHistoryStatus.ERROR_NO_KEY
                    result.isNetworkError -> SmsHistoryStatus.ERROR_NETWORK
                    else -> SmsHistoryStatus.ERROR_API
                }
                val updated = pending.copy(
                    id = pendingId,
                    status = status.name,
                    errorMessage = result.errorMessage,
                    latencyMs = result.latencyMs
                )
                historyRepository.update(updated)
                ProcessOutcome.Error(updated, result.errorMessage)
            }
        }
    }

    private suspend fun tryHandleRemoteCommand(
        commandRaw: String,
        normalizedSender: String,
        settings: AppSettings
    ): String? {
        val cmd = commandRaw.trim().uppercase()
        return when (cmd) {
            "PING" -> {
                val health = DeviceHealthReader.read(context)
                val chargeStr = if (health.isCharging) "sac" else "xa"
                val stateStr = if (settings.assistantEnabled) "BAT" else "TAT"
                val keyInfo = "API ${settings.readyApiKeyCount}/${settings.enabledApiKeyCount}"
                "OK | $stateStr | Pin ${health.batteryPercent}% ($chargeStr, ${health.temperatureCelsius}C) | ${health.networkLabel} | $keyInfo | ${settings.maxReplyChars}kt"
            }

            "STATS" -> {
                val all = historyRepository.allHistory.firstOrNull().orEmpty()
                val startOfDay = java.util.Calendar.getInstance().apply {
                    set(java.util.Calendar.HOUR_OF_DAY, 0)
                    set(java.util.Calendar.MINUTE, 0)
                    set(java.util.Calendar.SECOND, 0)
                    set(java.util.Calendar.MILLISECOND, 0)
                }.timeInMillis
                val today = all.filter { it.createdAt >= startOfDay }
                val sent = today.count {
                    it.statusEnum == SmsHistoryStatus.SENT_AUTO ||
                        it.statusEnum == SmsHistoryStatus.READY_TO_SEND ||
                        it.statusEnum == SmsHistoryStatus.OPENED_SMS
                }
                val blocked = today.count { it.statusEnum == SmsHistoryStatus.BLOCKED_UNKNOWN }
                val errors = today.count {
                    it.statusEnum == SmsHistoryStatus.ERROR_API ||
                        it.statusEnum == SmsHistoryStatus.ERROR_NETWORK ||
                        it.statusEnum == SmsHistoryStatus.ERROR_SEND_SMS
                }
                "Hom nay: $sent OK, $blocked chan, $errors loi | API ${settings.readyApiKeyCount}/${settings.enabledApiKeyCount} | ${settings.maxReplyChars}kt."
            }

            "BAT" -> {
                settingsStore.setAssistantEnabled(true)
                "Da BAT tu dong tra loi AI."
            }

            "TAT" -> {
                settingsStore.setAssistantEnabled(false)
                "Da TAM TAT tra loi AI. Nhan BAT de mo lai."
            }

            "MODEL 8B" -> {
                settingsStore.setModel("llama-3.1-8b-instant")
                "Da doi model sang llama-3.1-8b-instant."
            }

            "MODEL 70B" -> {
                settingsStore.setModel("llama-3.3-70b-versatile")
                "Da doi model sang llama-3.3-70b-versatile."
            }

            "DAU ON" -> {
                settingsStore.setStripVietnameseAccents(true)
                "Da BAT tu bo dau tieng Viet (tiet kiem SMS)."
            }

            "DAU OFF" -> {
                settingsStore.setStripVietnameseAccents(false)
                "Da TAT bo dau: AI se tra loi co dau."
            }

            "RESET" -> {
                conversationMemory.clearSender(normalizedSender)
                loopGuard.clear()
                settingsStore.resetAllApiKeyCooldowns()
                "Da xoa ngu canh, chong lap va reset cooldown API."
            }

            else -> null
        }
    }

    private fun finalizeReplyText(text: String, maxChars: Int, stripAccents: Boolean): String {
        val cleaned = SmsLengthGuard.cleanWhitespace(text)
        val processed = if (stripAccents) VietnameseDiacriticStripper.strip(cleaned) else cleaned
        return SmsLengthGuard.enforceMaxLength(processed, maxChars)
    }

    suspend fun sendBatteryAlertIfNeeded(message: String) {
        val settings = settingsStore.settings.value
        if (!settings.batteryAlertEnabled || settings.allowedNumbers.isEmpty()) return
        val target = settings.allowedNumbers.first()
        val safeMsg = finalizeReplyText(message, settings.maxReplyChars, settings.stripVietnameseAccents)
        autoSmsSender.sendSms(
            recipientPhone = target.normalizedDigits,
            body = safeMsg,
            preferredSendSimSlot = settings.sendSimSlot,
            incomingSubId = -1
        )
        historyRepository.insert(
            SmsHistoryEntity(
                senderNumber = target.phoneNumber,
                senderLabel = target.label,
                question = "[Cảnh báo thiết bị]",
                reply = safeMsg,
                modelUsed = "Hệ thống",
                status = SmsHistoryStatus.SENT_AUTO.name,
                charCount = safeMsg.length
            )
        )
    }

    suspend fun markOpenedInSmsApp(entryId: Long) {
        historyRepository.updateStatus(entryId, SmsHistoryStatus.OPENED_SMS)
    }
}
