package com.example.service

import android.Manifest
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.example.SmsAiApplication
import com.example.domain.StatusNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class SmsGatewayForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastBatteryAlertMs = 0L
    private var lastChargingState: Boolean? = null

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_BATTERY_CHANGED) return
            val app = application as? SmsAiApplication ?: return
            if (!app.container.settingsStore.settings.value.batteryAlertEnabled) return

            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val pct = if (level >= 0 && scale > 0) (level * 100) / scale else return
            val tempC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL

            val now = System.currentTimeMillis()
            val cooldownPassed = now - lastBatteryAlertMs > 30 * 60 * 1000L

            val alertMessage = when {
                tempC >= 43f && cooldownPassed ->
                    "Canh bao nhiet do cao: pin may nha dang ${tempC}C ($pct%)."
                !charging && pct <= 20 && cooldownPassed ->
                    "Canh bao pin yeu: con $pct%, dang khong sac (co the mat dien)."
                lastChargingState == false && charging && pct <= 35 && cooldownPassed ->
                    "Da co dien sac lai: pin hien tai $pct% (${tempC}C)."
                else -> null
            }

            lastChargingState = charging
            if (alertMessage != null) {
                lastBatteryAlertMs = now
                serviceScope.launch {
                    app.container.smsAssistantEngine.sendBatteryAlertIfNeeded(alertMessage)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val app = application as SmsAiApplication
        app.container.notificationHelper.createChannel()
        startAsForeground(app)
        runCatching {
            ContextCompat.registerReceiver(
                this,
                batteryReceiver,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as SmsAiApplication
        if (!startAsForeground(app)) {
            stopSelf()
            return START_NOT_STICKY
        }

        when (intent?.action) {
            ACTION_PROCESS_SMS -> {
                val hasReceivePerm = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECEIVE_SMS
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasReceivePerm) return START_STICKY

                val sender = intent.getStringExtra(EXTRA_SENDER).orEmpty()
                val body = intent.getStringExtra(EXTRA_BODY).orEmpty()
                val subId = intent.getIntExtra(EXTRA_SUB_ID, -1)
                val slotIndex = intent.getIntExtra(EXTRA_SLOT_INDEX, -1)

                if (sender.isNotBlank() && body.isNotBlank()) {
                    processSmsWithWakeLock(app, sender, body, subId, slotIndex)
                }
            }

            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        return START_STICKY
    }

    private fun startAsForeground(app: SmsAiApplication): Boolean {
        val s = app.container.settingsStore.settings.value
        val notification = app.container.notificationHelper.buildForegroundNotification(
            enabled = s.assistantEnabled,
            allowedCount = s.allowedNumbers.size,
            hasApiKey = s.hasApiKey,
            receiveSimSlot = s.receiveSimSlot,
            maxChars = s.maxReplyChars
        )
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    StatusNotificationHelper.NOTIFICATION_ID_FOREGROUND,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
                )
            } else {
                startForeground(StatusNotificationHelper.NOTIFICATION_ID_FOREGROUND, notification)
            }
        }.isSuccess
    }

    private fun processSmsWithWakeLock(
        app: SmsAiApplication,
        sender: String,
        body: String,
        subId: Int,
        slotIndex: Int
    ) {
        val powerManager = getSystemService(PowerManager::class.java)
        val wakeLock = powerManager?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "SmsAiAssistant::ProcessSmsWakeLock"
        )?.apply {
            setReferenceCounted(false)
            acquire(35_000L)
        }

        serviceScope.launch {
            try {
                app.container.smsAssistantEngine.processIncomingMessage(
                    rawSender = sender,
                    question = body,
                    incomingSubId = subId,
                    incomingSlotIndex = slotIndex,
                    isAutoBackground = true
                )
                val updatedSettings = app.container.settingsStore.settings.value
                app.container.notificationHelper.updateForegroundNotification(
                    enabled = updatedSettings.assistantEnabled,
                    allowedCount = updatedSettings.allowedNumbers.size,
                    hasApiKey = updatedSettings.hasApiKey,
                    receiveSimSlot = updatedSettings.receiveSimSlot,
                    maxChars = updatedSettings.maxReplyChars
                )
            } finally {
                runCatching {
                    if (wakeLock?.isHeld == true) wakeLock.release()
                }
            }
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(batteryReceiver) }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.aistudio.smsai.ACTION_START"
        const val ACTION_PROCESS_SMS = "com.aistudio.smsai.ACTION_PROCESS_SMS"
        const val ACTION_STOP = "com.aistudio.smsai.ACTION_STOP"

        const val EXTRA_SENDER = "extra_sender"
        const val EXTRA_BODY = "extra_body"
        const val EXTRA_SUB_ID = "extra_sub_id"
        const val EXTRA_SLOT_INDEX = "extra_slot_index"

        fun startService(context: Context) {
            val intent = Intent(context, SmsGatewayForegroundService::class.java).apply {
                action = ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun enqueueIncomingSms(
            context: Context,
            sender: String,
            body: String,
            subId: Int,
            slotIndex: Int
        ) {
            val intent = Intent(context, SmsGatewayForegroundService::class.java).apply {
                action = ACTION_PROCESS_SMS
                putExtra(EXTRA_SENDER, sender)
                putExtra(EXTRA_BODY, body)
                putExtra(EXTRA_SUB_ID, subId)
                putExtra(EXTRA_SLOT_INDEX, slotIndex)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, SmsGatewayForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
