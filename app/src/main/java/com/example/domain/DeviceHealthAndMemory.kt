package com.example.domain

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import java.util.concurrent.ConcurrentHashMap

data class DeviceHealthSnapshot(
    val batteryPercent: Int,
    val temperatureCelsius: Float,
    val isCharging: Boolean,
    val networkLabel: String
)

/**
 * Keeps short-term conversation context (last 2-3 turns within 15 minutes) per sender
 * so SMS users can ask natural follow-up questions.
 */
class ConversationMemory {
    data class Turn(
        val question: String,
        val reply: String,
        val timestampMs: Long
    )

    private val historyBySender = ConcurrentHashMap<String, MutableList<Turn>>()

    fun getRecentTurns(
        normalizedSender: String,
        nowMs: Long = System.currentTimeMillis()
    ): List<Turn> {
        val list = historyBySender[normalizedSender] ?: return emptyList()
        synchronized(list) {
            list.removeAll { nowMs - it.timestampMs > TTL_MS }
            return list.takeLast(MAX_TURNS)
        }
    }

    fun recordTurn(
        normalizedSender: String,
        question: String,
        reply: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val list = historyBySender.getOrPut(normalizedSender) { mutableListOf() }
        synchronized(list) {
            list.removeAll { nowMs - it.timestampMs > TTL_MS }
            list.add(Turn(question.trim(), reply.trim(), nowMs))
            while (list.size > MAX_TURNS) {
                list.removeAt(0)
            }
        }
    }

    fun clearSender(normalizedSender: String) {
        historyBySender.remove(normalizedSender)
    }

    fun clearAll() {
        historyBySender.clear()
    }

    companion object {
        private const val TTL_MS = 15 * 60 * 1000L
        private const val MAX_TURNS = 3
    }
}

object DeviceHealthReader {
    fun read(context: Context): DeviceHealthSnapshot {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percent = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val networkLabel = when {
            caps == null -> "Mat mang"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WiFi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "4G/5G"
            else -> "Online"
        }

        return DeviceHealthSnapshot(
            batteryPercent = percent,
            temperatureCelsius = tempTenths / 10f,
            isCharging = isCharging,
            networkLabel = networkLabel
        )
    }
}
