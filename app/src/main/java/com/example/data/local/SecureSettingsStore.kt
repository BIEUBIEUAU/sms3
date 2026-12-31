package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.domain.PhoneNumberUtils
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Local settings store encrypting every Groq API key individually using Android Keystore AES-256-GCM.
 * Never logs or exposes plaintext keys outside the device.
 */
class SecureSettingsStore(
    context: Context,
    moshi: Moshi
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val allowedListType = Types.newParameterizedType(List::class.java, AllowedNumber::class.java)
    private val allowedListAdapter = moshi.adapter<List<AllowedNumber>>(allowedListType)

    private val apiKeyListType = Types.newParameterizedType(List::class.java, StoredApiKeyRecord::class.java)
    private val apiKeyListAdapter = moshi.adapter<List<StoredApiKeyRecord>>(apiKeyListType)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun loadSettings(): AppSettings {
        val enabled = prefs.getBoolean(KEY_ENABLED, true)
        val autoReply = prefs.getBoolean(KEY_AUTO_REPLY_SMS, true)
        val apiKeys = loadApiKeysWithMigration()
        val model = prefs.getString(KEY_MODEL, AppSettings.DEFAULT_GROQ_MODEL)
            ?.takeIf { it.isNotBlank() } ?: AppSettings.DEFAULT_GROQ_MODEL
        val fallbackModel = prefs.getBoolean(KEY_FALLBACK_MODEL, true)
        val maxChars = prefs.getInt(KEY_MAX_CHARS, AppSettings.DEFAULT_MAX_CHARS)
            .coerceIn(AppSettings.MIN_MAX_CHARS, AppSettings.MAX_ALLOWED_CHARS)
        val stripAccents = prefs.getBoolean(KEY_STRIP_ACCENTS, false)
        val receiveSim = prefs.getInt(KEY_RECEIVE_SIM_SLOT, AppSettings.SIM_SLOT_ALL)
        val sendSim = prefs.getInt(KEY_SEND_SIM_SLOT, AppSettings.SIM_SLOT_AUTO_MATCH)
        val cooldown = prefs.getInt(KEY_COOLDOWN_SEC, AppSettings.DEFAULT_COOLDOWN_SECONDS)
            .coerceIn(5, 300)
        val memory = prefs.getBoolean(KEY_MEMORY, true)
        val remoteCmds = prefs.getBoolean(KEY_REMOTE_CMDS, true)
        val batteryAlert = prefs.getBoolean(KEY_BATTERY_ALERT, false)
        val bootAutoStart = prefs.getBoolean(KEY_BOOT_AUTO_START, true)
        val notificationsEnabled = prefs.getBoolean(KEY_NOTIFICATIONS, true)
        val allowedJson = prefs.getString(KEY_ALLOWED_NUMBERS, null)
        val allowedNumbers = runCatching {
            if (allowedJson.isNullOrBlank()) emptyList()
            else allowedListAdapter.fromJson(allowedJson).orEmpty()
        }.getOrDefault(emptyList())

        return AppSettings(
            assistantEnabled = enabled,
            autoReplySmsEnabled = autoReply,
            apiKeys = apiKeys,
            groqModel = model,
            fallbackModelEnabled = fallbackModel,
            maxReplyChars = maxChars,
            stripVietnameseAccents = stripAccents,
            receiveSimSlot = receiveSim,
            sendSimSlot = sendSim,
            loopCooldownSeconds = cooldown,
            conversationMemoryEnabled = memory,
            remoteCommandsEnabled = remoteCmds,
            batteryAlertEnabled = batteryAlert,
            bootAutoStartEnabled = bootAutoStart,
            notificationsEnabled = notificationsEnabled,
            allowedNumbers = allowedNumbers
        )
    }

    private fun loadApiKeysWithMigration(): List<ApiKeyEntry> {
        val rawPoolJson = prefs.getString(KEY_API_KEYS_POOL, null)
        if (!rawPoolJson.isNullOrBlank()) {
            val records = runCatching { apiKeyListAdapter.fromJson(rawPoolJson).orEmpty() }.getOrDefault(emptyList())
            return records.mapNotNull { rec ->
                val decrypted = decryptSecret(rec.encryptedKey)
                if (decrypted.isBlank()) null
                else ApiKeyEntry(
                    id = rec.id,
                    label = rec.label,
                    apiKey = decrypted,
                    enabled = rec.enabled,
                    exhaustedUntilMs = rec.exhaustedUntilMs,
                    lastStatus = rec.lastStatus,
                    lastSuccess = rec.lastSuccess,
                    lastLatencyMs = rec.lastLatencyMs
                )
            }
        }

        // Seamless migration from legacy single API key storage
        val legacyEncrypted = prefs.getString(KEY_API_KEY_ENC, "").orEmpty()
        if (legacyEncrypted.isNotBlank()) {
            val decrypted = decryptSecret(legacyEncrypted)
            if (decrypted.isNotBlank()) {
                val migrated = listOf(
                    ApiKeyEntry(
                        id = UUID.randomUUID().toString(),
                        label = "API Key 1",
                        apiKey = decrypted,
                        enabled = true
                    )
                )
                persistApiKeys(migrated)
                prefs.edit().remove(KEY_API_KEY_ENC).apply()
                return migrated
            }
        }
        return emptyList()
    }

    private fun persistApiKeys(entries: List<ApiKeyEntry>) {
        val records = entries.map { entry ->
            StoredApiKeyRecord(
                id = entry.id,
                label = entry.label,
                encryptedKey = encryptSecret(entry.apiKey),
                enabled = entry.enabled,
                exhaustedUntilMs = entry.exhaustedUntilMs,
                lastStatus = entry.lastStatus,
                lastSuccess = entry.lastSuccess,
                lastLatencyMs = entry.lastLatencyMs
            )
        }
        prefs.edit().putString(KEY_API_KEYS_POOL, apiKeyListAdapter.toJson(records)).apply()
        _settings.update { it.copy(apiKeys = entries) }
    }

    fun addApiKey(label: String, rawKey: String): ApiKeyResult {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) return ApiKeyResult.EmptyKey

        val current = _settings.value.apiKeys
        if (current.any { it.apiKey == trimmed }) return ApiKeyResult.Duplicate

        val nextNumber = current.size + 1
        val entry = ApiKeyEntry(
            id = UUID.randomUUID().toString(),
            label = label.trim().ifEmpty { "API Key $nextNumber" },
            apiKey = trimmed,
            enabled = true,
            lastStatus = "Sẵn sàng"
        )
        persistApiKeys(current + entry)
        return ApiKeyResult.Success(entry)
    }

    fun updateApiKey(id: String, label: String, newRawKey: String?): ApiKeyResult {
        val current = _settings.value.apiKeys
        val existing = current.firstOrNull { it.id == id } ?: return ApiKeyResult.NotFound
        val finalKey = if (newRawKey.isNullOrBlank()) existing.apiKey else newRawKey.trim()
        if (current.any { it.id != id && it.apiKey == finalKey }) return ApiKeyResult.Duplicate

        val updatedEntry = existing.copy(
            label = label.trim().ifEmpty { existing.label },
            apiKey = finalKey,
            exhaustedUntilMs = if (!newRawKey.isNullOrBlank()) 0L else existing.exhaustedUntilMs,
            lastStatus = if (!newRawKey.isNullOrBlank()) "Đã cập nhật khóa" else existing.lastStatus,
            lastSuccess = if (!newRawKey.isNullOrBlank()) null else existing.lastSuccess
        )
        persistApiKeys(current.map { if (it.id == id) updatedEntry else it })
        return ApiKeyResult.Success(updatedEntry)
    }

    fun removeApiKey(id: String) {
        val updated = _settings.value.apiKeys.filterNot { it.id == id }
        persistApiKeys(updated)
    }

    fun setApiKeyEnabled(id: String, enabled: Boolean) {
        val updated = _settings.value.apiKeys.map {
            if (it.id == id) it.copy(enabled = enabled, exhaustedUntilMs = if (enabled) 0L else it.exhaustedUntilMs)
            else it
        }
        persistApiKeys(updated)
    }

    fun moveApiKey(id: String, moveUp: Boolean) {
        val list = _settings.value.apiKeys.toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx == -1) return
        val target = if (moveUp) idx - 1 else idx + 1
        if (target !in list.indices) return
        val item = list.removeAt(idx)
        list.add(target, item)
        persistApiKeys(list)
    }

    fun updateApiKeyHealth(
        id: String,
        exhaustedUntilMs: Long? = null,
        status: String,
        success: Boolean?,
        latencyMs: Long = 0L
    ) {
        val current = _settings.value.apiKeys
        if (current.none { it.id == id }) return
        val updated = current.map { entry ->
            if (entry.id == id) {
                entry.copy(
                    exhaustedUntilMs = exhaustedUntilMs ?: entry.exhaustedUntilMs,
                    lastStatus = status,
                    lastSuccess = success,
                    lastLatencyMs = latencyMs
                )
            } else entry
        }
        persistApiKeys(updated)
    }

    fun resetAllApiKeyCooldowns() {
        val updated = _settings.value.apiKeys.map {
            it.copy(
                exhaustedUntilMs = 0L,
                lastStatus = if (it.enabled) "Sẵn sàng" else it.lastStatus,
                lastSuccess = null
            )
        }
        persistApiKeys(updated)
    }

    fun setAssistantEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        _settings.update { it.copy(assistantEnabled = enabled) }
    }

    fun setAutoReplySmsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_REPLY_SMS, enabled).apply()
        _settings.update { it.copy(autoReplySmsEnabled = enabled) }
    }

    fun setModel(model: String) {
        val clean = model.trim().ifEmpty { AppSettings.DEFAULT_GROQ_MODEL }
        prefs.edit().putString(KEY_MODEL, clean).apply()
        _settings.update {
            it.copy(
                groqModel = clean,
                lastTestStatus = "",
                lastTestSuccess = null,
                lastTestLatencyMs = 0L
            )
        }
    }

    fun setFallbackModelEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FALLBACK_MODEL, enabled).apply()
        _settings.update { it.copy(fallbackModelEnabled = enabled) }
    }

    fun setMaxReplyChars(maxChars: Int) {
        val clamped = maxChars.coerceIn(AppSettings.MIN_MAX_CHARS, AppSettings.MAX_ALLOWED_CHARS)
        prefs.edit().putInt(KEY_MAX_CHARS, clamped).apply()
        _settings.update { it.copy(maxReplyChars = clamped) }
    }

    fun setStripVietnameseAccents(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_STRIP_ACCENTS, enabled).apply()
        _settings.update { it.copy(stripVietnameseAccents = enabled) }
    }

    fun setReceiveSimSlot(slotIndex: Int) {
        val safe = slotIndex.coerceIn(AppSettings.SIM_SLOT_ALL, AppSettings.SIM_SLOT_2)
        prefs.edit().putInt(KEY_RECEIVE_SIM_SLOT, safe).apply()
        _settings.update { it.copy(receiveSimSlot = safe) }
    }

    fun setSendSimSlot(slotIndex: Int) {
        val safe = slotIndex.coerceIn(AppSettings.SIM_SLOT_AUTO_MATCH, AppSettings.SIM_SLOT_2)
        prefs.edit().putInt(KEY_SEND_SIM_SLOT, safe).apply()
        _settings.update { it.copy(sendSimSlot = safe) }
    }

    fun setLoopCooldownSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(5, 300)
        prefs.edit().putInt(KEY_COOLDOWN_SEC, clamped).apply()
        _settings.update { it.copy(loopCooldownSeconds = clamped) }
    }

    fun setConversationMemoryEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MEMORY, enabled).apply()
        _settings.update { it.copy(conversationMemoryEnabled = enabled) }
    }

    fun setRemoteCommandsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REMOTE_CMDS, enabled).apply()
        _settings.update { it.copy(remoteCommandsEnabled = enabled) }
    }

    fun setBatteryAlertEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BATTERY_ALERT, enabled).apply()
        _settings.update { it.copy(batteryAlertEnabled = enabled) }
    }

    fun setBootAutoStartEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BOOT_AUTO_START, enabled).apply()
        _settings.update { it.copy(bootAutoStartEnabled = enabled) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFICATIONS, enabled).apply()
        _settings.update { it.copy(notificationsEnabled = enabled) }
    }

    fun updateTestResult(success: Boolean, message: String, latencyMs: Long) {
        _settings.update {
            it.copy(
                lastTestSuccess = success,
                lastTestStatus = message,
                lastTestLatencyMs = latencyMs
            )
        }
    }

    fun addAllowedNumber(label: String, rawPhone: String, simSlotLabel: String = "SIM 1"): AddNumberResult {
        val normalized = PhoneNumberUtils.normalizeVietnamPhone(rawPhone)
            ?: return AddNumberResult.InvalidPhone

        val current = _settings.value.allowedNumbers
        if (current.any { PhoneNumberUtils.matches(it.normalizedDigits, normalized) }) {
            return AddNumberResult.Duplicate
        }

        val entry = AllowedNumber(
            id = UUID.randomUUID().toString(),
            label = label.trim().ifEmpty { "Số được phép" },
            phoneNumber = PhoneNumberUtils.formatForDisplay(normalized),
            normalizedDigits = normalized,
            simSlotLabel = simSlotLabel.trim().ifEmpty { "SIM 1" }
        )
        val updated = current + entry
        persistAllowedNumbers(updated)
        return AddNumberResult.Added(entry)
    }

    fun removeAllowedNumber(id: String) {
        val updated = _settings.value.allowedNumbers.filterNot { it.id == id }
        persistAllowedNumbers(updated)
    }

    private fun persistAllowedNumbers(list: List<AllowedNumber>) {
        val json = allowedListAdapter.toJson(list)
        prefs.edit().putString(KEY_ALLOWED_NUMBERS, json).apply()
        _settings.update { it.copy(allowedNumbers = list) }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encryptSecret(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val dataB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        return "$ivB64:$dataB64"
    }

    private fun decryptSecret(stored: String): String {
        return runCatching {
            val parts = stored.split(":", limit = 2)
            if (parts.size != 2) return ""
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val data = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        }.getOrDefault("")
    }

    sealed class ApiKeyResult {
        data class Success(val entry: ApiKeyEntry) : ApiKeyResult()
        data object EmptyKey : ApiKeyResult()
        data object Duplicate : ApiKeyResult()
        data object NotFound : ApiKeyResult()
    }

    sealed class AddNumberResult {
        data class Added(val number: AllowedNumber) : AddNumberResult()
        data object InvalidPhone : AddNumberResult()
        data object Duplicate : AddNumberResult()
    }

    companion object {
        private const val PREFS_NAME = "sms_ai_secure_prefs"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "sms_ai_groq_key_aes256"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        private const val KEY_ENABLED = "assistant_enabled"
        private const val KEY_AUTO_REPLY_SMS = "auto_reply_sms_enabled"
        private const val KEY_API_KEY_ENC = "groq_api_key_enc"
        private const val KEY_API_KEYS_POOL = "groq_api_keys_pool_json"
        private const val KEY_MODEL = "groq_model"
        private const val KEY_FALLBACK_MODEL = "fallback_model_enabled"
        private const val KEY_MAX_CHARS = "max_reply_chars"
        private const val KEY_STRIP_ACCENTS = "strip_vietnamese_accents"
        private const val KEY_RECEIVE_SIM_SLOT = "receive_sim_slot"
        private const val KEY_SEND_SIM_SLOT = "send_sim_slot"
        private const val KEY_COOLDOWN_SEC = "loop_cooldown_seconds"
        private const val KEY_MEMORY = "conversation_memory_enabled"
        private const val KEY_REMOTE_CMDS = "remote_commands_enabled"
        private const val KEY_BATTERY_ALERT = "battery_alert_enabled"
        private const val KEY_BOOT_AUTO_START = "boot_auto_start_enabled"
        private const val KEY_NOTIFICATIONS = "notifications_enabled"
        private const val KEY_ALLOWED_NUMBERS = "allowed_numbers_json"
    }
}
