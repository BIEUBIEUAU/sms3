package com.example.receiver

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.example.SmsAiApplication
import com.example.service.SmsGatewayForegroundService

class IncomingSmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent?.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val appContext = context.applicationContext
        val hasReceivePermission = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECEIVE_SMS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasReceivePermission) return

        val app = appContext as? SmsAiApplication ?: return
        val settings = app.container.settingsStore.settings.value
        if (!settings.assistantEnabled && !settings.remoteCommandsEnabled) return
        if (settings.allowedNumbers.isEmpty()) return

        val messages = runCatching {
            Telephony.Sms.Intents.getMessagesFromIntent(intent)
        }.getOrNull()
        if (messages.isNullOrEmpty()) return

        // Extract Dual-SIM metadata provided by Android/MIUI
        val subId = intent.getIntExtra("subscription", -1)
            .takeIf { it >= 0 }
            ?: intent.getIntExtra("android.telephony.extra.SUBSCRIPTION_INDEX", -1)
        val slotIndex = intent.getIntExtra("slot", -1)
            .takeIf { it >= 0 }
            ?: intent.getIntExtra("android.telephony.extra.SLOT_INDEX", -1)
                .takeIf { it >= 0 }
            ?: intent.getIntExtra("simId", -1)

        // Merge multipart SMS messages grouped by sender
        val groupedBySender = LinkedHashMap<String, StringBuilder>()
        for (sms in messages) {
            val sender = sms?.originatingAddress.orEmpty().trim()
            val body = sms?.messageBody.orEmpty()
            if (sender.isBlank() || body.isBlank()) continue
            groupedBySender.getOrPut(sender) { StringBuilder() }.append(body)
        }

        groupedBySender.forEach { (sender, bodyBuilder) ->
            SmsGatewayForegroundService.enqueueIncomingSms(
                context = appContext,
                sender = sender,
                body = bodyBuilder.toString(),
                subId = subId,
                slotIndex = slotIndex
            )
        }
    }
}
