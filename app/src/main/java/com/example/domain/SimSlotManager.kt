package com.example.domain

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat

data class SimInfoOption(
    val subscriptionId: Int,
    val slotIndex: Int, // 0 = SIM 1, 1 = SIM 2
    val displayName: String,
    val carrierName: String,
    val phoneNumber: String
) {
    val slotLabel: String get() = "SIM ${slotIndex + 1}"
    val fullLabel: String
        get() = buildString {
            append(slotLabel)
            if (carrierName.isNotBlank()) append(" • ").append(carrierName)
            else if (displayName.isNotBlank()) append(" • ").append(displayName)
        }
}

class SimSlotManager(private val context: Context) {

    fun hasReadPhoneStatePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
    }

    @Suppress("DEPRECATION")
    fun getActiveSims(): List<SimInfoOption> {
        if (!hasReadPhoneStatePermission()) return emptyList()
        return runCatching {
            val subManager = context.getSystemService(SubscriptionManager::class.java)
                ?: return emptyList()
            val list = subManager.activeSubscriptionInfoList.orEmpty()
            list.sortedBy { it.simSlotIndex }.map { info ->
                val number = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    runCatching { subManager.getPhoneNumber(info.subscriptionId) }.getOrDefault("")
                } else {
                    info.number.orEmpty()
                }
                SimInfoOption(
                    subscriptionId = info.subscriptionId,
                    slotIndex = info.simSlotIndex,
                    displayName = info.displayName?.toString().orEmpty(),
                    carrierName = info.carrierName?.toString().orEmpty(),
                    phoneNumber = number
                )
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Resolves slotIndex (0 = SIM 1, 1 = SIM 2) from a subscriptionId.
     */
    fun findSlotIndexBySubId(subscriptionId: Int): Int? {
        if (subscriptionId < 0) return null
        return getActiveSims().firstOrNull { it.subscriptionId == subscriptionId }?.slotIndex
    }

    /**
     * Resolves subscriptionId from a preferred slotIndex (0 = SIM 1, 1 = SIM 2).
     */
    fun findSubIdBySlotIndex(slotIndex: Int): Int? {
        if (slotIndex < 0) return null
        return getActiveSims().firstOrNull { it.slotIndex == slotIndex }?.subscriptionId
    }

    @Suppress("DEPRECATION")
    fun getSmsManagerForSlot(preferredSlotIndex: Int, incomingSubId: Int): SmsManager? {
        val targetSubId = when {
            preferredSlotIndex >= 0 -> findSubIdBySlotIndex(preferredSlotIndex) ?: incomingSubId
            incomingSubId >= 0 -> incomingSubId
            else -> SubscriptionManager.getDefaultSmsSubscriptionId()
        }

        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val defaultManager = context.getSystemService(SmsManager::class.java)
                if (targetSubId >= 0 && defaultManager != null) {
                    defaultManager.createForSubscriptionId(targetSubId)
                } else {
                    defaultManager
                }
            } else {
                if (targetSubId >= 0) {
                    SmsManager.getSmsManagerForSubscriptionId(targetSubId)
                } else {
                    SmsManager.getDefault()
                }
            }
        }.getOrElse {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(SmsManager::class.java)
                } else {
                    SmsManager.getDefault()
                }
            }.getOrNull()
        }
    }
}
