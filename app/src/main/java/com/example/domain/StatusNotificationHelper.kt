package com.example.domain

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class StatusNotificationHelper(private val context: Context) {

    fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                context.getString(R.string.notification_channel_id),
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    fun hasPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun buildForegroundNotification(
        enabled: Boolean,
        allowedCount: Int,
        hasApiKey: Boolean,
        receiveSimSlot: Int,
        maxChars: Int
    ): Notification {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_FOREGROUND,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val simText = when (receiveSimSlot) {
            0 -> "SIM 1"
            1 -> "SIM 2"
            else -> "Tất cả SIM"
        }

        val body = when {
            !enabled -> "Đang tạm dừng — gửi SMS 'BAT' hoặc mở app để bật."
            !hasApiKey -> "Chưa có Groq API Key — chạm để cài đặt."
            allowedCount == 0 -> "Chưa thêm số được phép — chạm để cấu hình."
            else -> "Nghe $simText • $allowedCount số • ≤$maxChars ký tự"
        }

        val title = if (enabled) "SMS AI Gateway đang chạy nền" else "SMS AI Gateway (Tạm tắt)"

        return NotificationCompat.Builder(
            context,
            context.getString(R.string.notification_channel_id)
        )
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    fun showReplyReady(title: String, replyPreview: String) {
        if (!hasPermission()) return
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_REPLY,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(
            context,
            context.getString(R.string.notification_channel_id)
        )
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(replyPreview)
            .setStyle(NotificationCompat.BigTextStyle().bigText(replyPreview))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_REPLY, notification)
        }
    }

    fun updateForegroundNotification(
        enabled: Boolean,
        allowedCount: Int,
        hasApiKey: Boolean,
        receiveSimSlot: Int,
        maxChars: Int
    ) {
        if (!hasPermission()) return
        val notification = buildForegroundNotification(enabled, allowedCount, hasApiKey, receiveSimSlot, maxChars)
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_FOREGROUND, notification)
        }
    }

    companion object {
        const val NOTIFICATION_ID_FOREGROUND = 1001
        private const val NOTIFICATION_ID_REPLY = 1002
    }
}
