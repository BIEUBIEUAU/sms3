package com.example.domain

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

sealed class SmsSendResult {
    data class Sent(val partsSent: Int, val simLabel: String) : SmsSendResult()
    data class Failed(val reason: String) : SmsSendResult()
}

class AutoSmsSender(
    private val context: Context,
    private val simSlotManager: SimSlotManager
) {
    fun hasSendSmsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun sendSms(
        recipientPhone: String,
        body: String,
        preferredSendSimSlot: Int, // -1 = auto follow incoming SIM, 0 = SIM 1, 1 = SIM 2
        incomingSubId: Int = -1
    ): SmsSendResult {
        if (!hasSendSmsPermission()) {
            return SmsSendResult.Failed("Chưa cấp quyền Gửi SMS (SEND_SMS).")
        }

        val cleanPhone = recipientPhone.filter { it.isDigit() || it == '+' }
        val digitCount = cleanPhone.count { it.isDigit() }
        if (digitCount !in 7..15) {
            return SmsSendResult.Failed("Số điện thoại nhận không hợp lệ.")
        }

        val smsManager = simSlotManager.getSmsManagerForSlot(preferredSendSimSlot, incomingSubId)
            ?: return SmsSendResult.Failed("Không truy cập được SmsManager trên thiết bị.")

        val simLabel = when (preferredSendSimSlot) {
            0 -> "SIM 1"
            1 -> "SIM 2"
            else -> {
                val slot = simSlotManager.findSlotIndexBySubId(incomingSubId)
                if (slot != null) "SIM ${slot + 1}" else "SIM mặc định"
            }
        }

        val parts = smsManager.divideMessage(body)
        if (parts.isEmpty()) {
            return SmsSendResult.Failed("Nội dung SMS rỗng.")
        }

        val action = "com.aistudio.smsai.SMS_SENT_${UUID.randomUUID()}"
        val deferred = CompletableDeferred<Int>()
        var remaining = parts.size
        var firstError = Activity.RESULT_OK

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val code = resultCode
                if (code != Activity.RESULT_OK && firstError == Activity.RESULT_OK) {
                    firstError = code
                }
                remaining -= 1
                if (remaining <= 0 && !deferred.isCompleted) {
                    deferred.complete(firstError)
                }
            }
        }

        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(action),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        return try {
            val sentIntents = ArrayList<PendingIntent>(parts.size)
            for (i in parts.indices) {
                val intent = Intent(action).apply { setPackage(context.packageName) }
                sentIntents.add(
                    PendingIntent.getBroadcast(
                        context,
                        i + action.hashCode(),
                        intent,
                        PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
            }

            if (parts.size == 1) {
                smsManager.sendTextMessage(cleanPhone, null, parts[0], sentIntents[0], null)
            } else {
                smsManager.sendMultipartTextMessage(cleanPhone, null, parts, sentIntents, null)
            }

            val resultCode = withTimeoutOrNull(18_000L) { deferred.await() }
            when (resultCode) {
                null -> SmsSendResult.Sent(parts.size, simLabel) // Dispatched to carrier; timeout waiting callback
                Activity.RESULT_OK -> SmsSendResult.Sent(parts.size, simLabel)
                SmsManager.RESULT_ERROR_NO_SERVICE -> SmsSendResult.Failed("Không có sóng nhà mạng ($simLabel).")
                SmsManager.RESULT_ERROR_RADIO_OFF -> SmsSendResult.Failed("Sóng di động hoặc chế độ máy bay đang bật ($simLabel).")
                SmsManager.RESULT_ERROR_GENERIC_FAILURE -> SmsSendResult.Failed("Gửi thất bại trên $simLabel (kiểm tra số dư/SIM).")
                SmsManager.RESULT_ERROR_NULL_PDU -> SmsSendResult.Failed("Lỗi dữ liệu PDU khi gửi SMS.")
                else -> SmsSendResult.Failed("Lỗi gửi SMS mã $resultCode ($simLabel).")
            }
        } catch (e: SecurityException) {
            SmsSendResult.Failed("Thiếu quyền SEND_SMS hoặc bị MIUI chặn gửi nền.")
        } catch (e: Exception) {
            SmsSendResult.Failed("Lỗi gửi SMS: ${e.localizedMessage ?: "Không xác định"}")
        } finally {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
}
