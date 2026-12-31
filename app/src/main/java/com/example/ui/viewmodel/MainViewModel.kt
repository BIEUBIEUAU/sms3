package com.example.ui.viewmodel

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.ApiKeyEntry
import com.example.data.local.AppSettings
import com.example.data.local.SecureSettingsStore
import com.example.data.local.SmsHistoryEntity
import com.example.data.local.SmsHistoryStatus
import com.example.data.remote.GroqResult
import com.example.domain.DeviceHealthReader
import com.example.domain.DeviceHealthSnapshot
import com.example.domain.PhoneNumberUtils
import com.example.domain.ProcessOutcome
import com.example.domain.SimInfoOption
import com.example.domain.SmsSendResult
import com.example.service.SmsGatewayForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HistoryFilter(val label: String) {
    ALL("Tất cả"),
    SUCCESS("Đã gửi / OK"),
    REMOTE("Lệnh từ xa"),
    BLOCKED("Chặn số lạ"),
    LOOP("Tránh lặp"),
    ERROR("Lỗi")
}

data class PermissionStatus(
    val receiveSms: Boolean = false,
    val sendSms: Boolean = false,
    val readPhoneState: Boolean = false,
    val postNotifications: Boolean = true
) {
    val allRequiredGranted: Boolean get() = receiveSms && sendSms && readPhoneState
    val missingRuntimePermissions: Array<String>
        get() = buildList {
            if (!receiveSms) add(Manifest.permission.RECEIVE_SMS)
            if (!sendSms) add(Manifest.permission.SEND_SMS)
            if (!readPhoneState) add(Manifest.permission.READ_PHONE_STATE)
            if (!postNotifications && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
}

data class ComposerUiState(
    val senderInput: String = "",
    val messageInput: String = "",
    val isProcessing: Boolean = false,
    val isSendingSms: Boolean = false,
    val lastResultEntry: SmsHistoryEntity? = null,
    val wasAutoShortened: Boolean = false,
    val bannerMessage: String? = null,
    val bannerIsError: Boolean = false
)

data class MainUiState(
    val settings: AppSettings = AppSettings(),
    val isOnline: Boolean = true,
    val isTestingConnection: Boolean = false,
    val permissions: PermissionStatus = PermissionStatus(),
    val activeSims: List<SimInfoOption> = emptyList(),
    val deviceHealth: DeviceHealthSnapshot = DeviceHealthSnapshot(-1, 0f, false, "Online"),
    val historyCount: Int = 0,
    val successCount: Int = 0,
    val blockedCount: Int = 0
)

class MainViewModel(
    private val appContext: Context,
    private val container: AppContainer
) : ViewModel() {

    val settings: StateFlow<AppSettings> = container.settingsStore.settings

    val allHistory: StateFlow<List<SmsHistoryEntity>> = container.historyRepository.allHistory
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow(HistoryFilter.ALL)
    val selectedFilter: StateFlow<HistoryFilter> = _selectedFilter.asStateFlow()

    val filteredHistory: StateFlow<List<SmsHistoryEntity>> = combine(
        allHistory,
        _searchQuery,
        _selectedFilter
    ) { items, query, filter ->
        val q = query.trim().lowercase()
        items.filter { entry ->
            val matchFilter = when (filter) {
                HistoryFilter.ALL -> true
                HistoryFilter.SUCCESS -> entry.statusEnum == SmsHistoryStatus.SENT_AUTO ||
                    entry.statusEnum == SmsHistoryStatus.READY_TO_SEND ||
                    entry.statusEnum == SmsHistoryStatus.OPENED_SMS
                HistoryFilter.REMOTE -> entry.statusEnum == SmsHistoryStatus.REMOTE_CMD
                HistoryFilter.BLOCKED -> entry.statusEnum == SmsHistoryStatus.BLOCKED_UNKNOWN
                HistoryFilter.LOOP -> entry.statusEnum == SmsHistoryStatus.SKIPPED_LOOP
                HistoryFilter.ERROR -> entry.statusEnum == SmsHistoryStatus.ERROR_API ||
                    entry.statusEnum == SmsHistoryStatus.ERROR_NETWORK ||
                    entry.statusEnum == SmsHistoryStatus.ERROR_NO_KEY ||
                    entry.statusEnum == SmsHistoryStatus.ERROR_SEND_SMS
            }
            val matchQuery = q.isEmpty() ||
                entry.senderNumber.lowercase().contains(q) ||
                entry.senderLabel.lowercase().contains(q) ||
                entry.question.lowercase().contains(q) ||
                entry.reply.lowercase().contains(q)
            matchFilter && matchQuery
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _composer = MutableStateFlow(ComposerUiState())
    val composer: StateFlow<ComposerUiState> = _composer.asStateFlow()

    private val _isTestingConnection = MutableStateFlow(false)
    val isTestingConnection: StateFlow<Boolean> = _isTestingConnection.asStateFlow()

    private val _testingKeyId = MutableStateFlow<String?>(null)
    val testingKeyId: StateFlow<String?> = _testingKeyId.asStateFlow()

    private val _isOnline = MutableStateFlow(container.smsAssistantEngine.isNetworkAvailable())
    private val _permissions = MutableStateFlow(readPermissions())
    private val _activeSims = MutableStateFlow(container.simSlotManager.getActiveSims())
    private val _deviceHealth = MutableStateFlow(DeviceHealthReader.read(appContext))

    private val _feedbackEvent = MutableStateFlow<String?>(null)
    val feedbackEvent: StateFlow<String?> = _feedbackEvent.asStateFlow()

    val summaryState: StateFlow<MainUiState> = combine(
        settings,
        allHistory,
        _isTestingConnection,
        _isOnline,
        combine(_permissions, _activeSims, _deviceHealth) { p, sims, h -> Triple(p, sims, h) }
    ) { s, list, testing, online, extra ->
        MainUiState(
            settings = s,
            isOnline = online,
            isTestingConnection = testing,
            permissions = extra.first,
            activeSims = extra.second,
            deviceHealth = extra.third,
            historyCount = list.size,
            successCount = list.count {
                it.statusEnum == SmsHistoryStatus.SENT_AUTO ||
                    it.statusEnum == SmsHistoryStatus.READY_TO_SEND ||
                    it.statusEnum == SmsHistoryStatus.OPENED_SMS
            },
            blockedCount = list.count { it.statusEnum == SmsHistoryStatus.BLOCKED_UNKNOWN }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState()
    )

    private fun readPermissions(): PermissionStatus {
        val receive = ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
        val send = ContextCompat.checkSelfPermission(appContext, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
        val phone = ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
        return PermissionStatus(receive, send, phone, notif)
    }

    fun refreshDeviceState() {
        _isOnline.value = container.smsAssistantEngine.isNetworkAvailable()
        _permissions.value = readPermissions()
        _activeSims.value = container.simSlotManager.getActiveSims()
        _deviceHealth.value = DeviceHealthReader.read(appContext)
        syncGatewayService()
    }

    fun syncGatewayService() {
        val s = settings.value
        val perms = readPermissions()
        if (s.assistantEnabled && (perms.receiveSms || perms.sendSms)) {
            SmsGatewayForegroundService.startService(appContext)
        } else {
            SmsGatewayForegroundService.stopService(appContext)
        }
    }

    fun consumeFeedback() {
        _feedbackEvent.value = null
    }

    fun onSharedSmsReceived(sharedText: String) {
        val trimmed = sharedText.trim()
        if (trimmed.isEmpty()) return
        val defaultAllowed = settings.value.allowedNumbers.firstOrNull()?.phoneNumber.orEmpty()
        _composer.update {
            it.copy(
                senderInput = it.senderInput.ifBlank { defaultAllowed },
                messageInput = trimmed,
                bannerMessage = "Đã nhận nội dung SMS được chia sẻ. Kiểm tra số gửi và bấm Tạo trả lời AI.",
                bannerIsError = false
            )
        }
    }

    fun updateComposerSender(value: String) {
        _composer.update { it.copy(senderInput = value, bannerMessage = null) }
    }

    fun updateComposerMessage(value: String) {
        _composer.update { it.copy(messageInput = value, bannerMessage = null) }
    }

    fun pickAllowedSenderForComposer(phoneNumber: String) {
        _composer.update { it.copy(senderInput = phoneNumber, bannerMessage = null) }
    }

    fun clearComposer() {
        _composer.value = ComposerUiState()
    }

    fun processComposerMessage(bypassLoopGuard: Boolean = false) {
        val state = _composer.value
        if (state.isProcessing) return

        if (state.senderInput.isBlank()) {
            _composer.update {
                it.copy(bannerMessage = "Vui lòng nhập hoặc chọn số điện thoại gửi.", bannerIsError = true)
            }
            return
        }
        if (state.messageInput.isBlank()) {
            _composer.update {
                it.copy(bannerMessage = "Vui lòng nhập nội dung câu hỏi SMS.", bannerIsError = true)
            }
            return
        }

        viewModelScope.launch {
            refreshDeviceState()
            _composer.update { it.copy(isProcessing = true, bannerMessage = null, wasAutoShortened = false) }
            val outcome = container.smsAssistantEngine.processIncomingMessage(
                rawSender = state.senderInput,
                question = state.messageInput,
                isAutoBackground = false,
                bypassLoopGuard = bypassLoopGuard
            )
            when (outcome) {
                is ProcessOutcome.Success -> _composer.update {
                    it.copy(
                        isProcessing = false,
                        lastResultEntry = outcome.historyEntry,
                        wasAutoShortened = outcome.wasAutoShortened,
                        bannerMessage = if (outcome.wasAutoShortened) {
                            "Đã tự rút gọn khớp giới hạn: ${outcome.historyEntry.charCount}/${settings.value.maxReplyChars} ký tự."
                        } else {
                            "Đã tạo trả lời AI: ${outcome.historyEntry.charCount}/${settings.value.maxReplyChars} ký tự."
                        },
                        bannerIsError = false
                    )
                }

                is ProcessOutcome.RemoteCommandHandled -> _composer.update {
                    it.copy(
                        isProcessing = false,
                        lastResultEntry = outcome.historyEntry,
                        bannerMessage = "Đã xử lý lệnh điều khiển từ xa (${outcome.historyEntry.charCount} ký tự).",
                        bannerIsError = false
                    )
                }

                is ProcessOutcome.Blocked -> _composer.update {
                    it.copy(
                        isProcessing = false,
                        lastResultEntry = outcome.historyEntry,
                        bannerMessage = outcome.reason,
                        bannerIsError = true
                    )
                }

                is ProcessOutcome.SkippedLoop -> _composer.update {
                    it.copy(
                        isProcessing = false,
                        lastResultEntry = outcome.historyEntry,
                        bannerMessage = outcome.reason,
                        bannerIsError = true
                    )
                }

                is ProcessOutcome.Disabled -> _composer.update {
                    it.copy(
                        isProcessing = false,
                        bannerMessage = outcome.reason,
                        bannerIsError = true
                    )
                }

                is ProcessOutcome.Error -> _composer.update {
                    it.copy(
                        isProcessing = false,
                        lastResultEntry = outcome.historyEntry,
                        bannerMessage = outcome.message,
                        bannerIsError = true
                    )
                }
            }
        }
    }

    fun sendComposerReplyAutomatically() {
        val entry = _composer.value.lastResultEntry ?: return
        if (entry.reply.isBlank() || _composer.value.isSendingSms) return
        viewModelScope.launch {
            _composer.update { it.copy(isSendingSms = true) }
            when (
                val res = container.autoSmsSender.sendSms(
                    recipientPhone = entry.senderNumber,
                    body = entry.reply,
                    preferredSendSimSlot = settings.value.sendSimSlot,
                    incomingSubId = -1
                )
            ) {
                is SmsSendResult.Sent -> {
                    container.historyRepository.updateStatus(entry.id, SmsHistoryStatus.SENT_AUTO)
                    _composer.update {
                        it.copy(
                            isSendingSms = false,
                            lastResultEntry = entry.copy(status = SmsHistoryStatus.SENT_AUTO.name),
                            bannerMessage = "Đã gửi SMS qua ${res.simLabel} (${res.partsSent} phần).",
                            bannerIsError = false
                        )
                    }
                }
                is SmsSendResult.Failed -> {
                    container.historyRepository.updateStatus(entry.id, SmsHistoryStatus.ERROR_SEND_SMS)
                    _composer.update {
                        it.copy(
                            isSendingSms = false,
                            bannerMessage = res.reason,
                            bannerIsError = true
                        )
                    }
                }
            }
        }
    }

    fun retryHistoryEntry(entry: SmsHistoryEntity) {
        viewModelScope.launch {
            refreshDeviceState()
            val outcome = container.smsAssistantEngine.processIncomingMessage(
                rawSender = entry.senderNumber,
                question = entry.question,
                isAutoBackground = settings.value.autoReplySmsEnabled,
                bypassLoopGuard = true
            )
            _feedbackEvent.value = when (outcome) {
                is ProcessOutcome.Success ->
                    if (outcome.sentAutomatically) "Đã gọi lại AI và gửi SMS tự động (${outcome.historyEntry.charCount} ký tự)."
                    else "Đã tạo lại trả lời AI (${outcome.historyEntry.charCount} ký tự)."
                is ProcessOutcome.RemoteCommandHandled -> "Đã xử lý lại lệnh từ xa."
                is ProcessOutcome.Error -> outcome.message
                is ProcessOutcome.Blocked -> outcome.reason
                is ProcessOutcome.Disabled -> outcome.reason
                is ProcessOutcome.SkippedLoop -> outcome.reason
            }
        }
    }

    fun markHistoryOpenedSms(entryId: Long) {
        viewModelScope.launch {
            container.smsAssistantEngine.markOpenedInSmsApp(entryId)
            val current = _composer.value.lastResultEntry
            if (current != null && current.id == entryId) {
                _composer.update {
                    it.copy(lastResultEntry = current.copy(status = SmsHistoryStatus.OPENED_SMS.name))
                }
            }
        }
    }

    fun deleteHistoryEntry(id: Long) {
        viewModelScope.launch {
            container.historyRepository.deleteById(id)
            if (_composer.value.lastResultEntry?.id == id) {
                _composer.update { it.copy(lastResultEntry = null) }
            }
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            container.historyRepository.clearAll()
            container.loopGuard.clear()
            container.conversationMemory.clearAll()
            _composer.update { it.copy(lastResultEntry = null) }
            _feedbackEvent.value = "Đã xóa toàn bộ lịch sử và ngữ cảnh."
        }
    }

    fun clearConversationMemory() {
        container.conversationMemory.clearAll()
        container.loopGuard.clear()
        _feedbackEvent.value = "Đã xóa bộ nhớ ngữ cảnh hội thoại và bộ chống lặp."
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateFilter(filter: HistoryFilter) {
        _selectedFilter.value = filter
    }

    fun setAssistantEnabled(enabled: Boolean) {
        container.settingsStore.setAssistantEnabled(enabled)
        syncGatewayService()
    }

    fun setAutoReplySmsEnabled(enabled: Boolean) {
        container.settingsStore.setAutoReplySmsEnabled(enabled)
    }

    // ---- Multi-API Key Pool Management ----

    fun addApiKey(label: String, rawKey: String): String? {
        return when (val res = container.settingsStore.addApiKey(label, rawKey)) {
            is SecureSettingsStore.ApiKeyResult.Success -> {
                _feedbackEvent.value = "Đã mã hóa và thêm ${res.entry.label}."
                syncGatewayService()
                null
            }
            SecureSettingsStore.ApiKeyResult.EmptyKey -> "Vui lòng nhập Groq API Key."
            SecureSettingsStore.ApiKeyResult.Duplicate -> "API Key này đã tồn tại trong danh sách."
            SecureSettingsStore.ApiKeyResult.NotFound -> "Không tìm thấy khóa."
        }
    }

    fun updateApiKey(id: String, label: String, newRawKey: String?): String? {
        return when (val res = container.settingsStore.updateApiKey(id, label, newRawKey)) {
            is SecureSettingsStore.ApiKeyResult.Success -> {
                _feedbackEvent.value = "Đã cập nhật ${res.entry.label}."
                syncGatewayService()
                null
            }
            SecureSettingsStore.ApiKeyResult.EmptyKey -> "API Key không được rỗng."
            SecureSettingsStore.ApiKeyResult.Duplicate -> "API Key này bị trùng với một mục khác."
            SecureSettingsStore.ApiKeyResult.NotFound -> "Không tìm thấy API Key để sửa."
        }
    }

    fun removeApiKey(id: String) {
        container.settingsStore.removeApiKey(id)
        syncGatewayService()
        _feedbackEvent.value = "Đã xóa API Key khỏi danh sách."
    }

    fun setApiKeyEnabled(id: String, enabled: Boolean) {
        container.settingsStore.setApiKeyEnabled(id, enabled)
        syncGatewayService()
    }

    fun moveApiKey(id: String, moveUp: Boolean) {
        container.settingsStore.moveApiKey(id, moveUp)
    }

    fun resetAllApiKeyCooldowns() {
        container.settingsStore.resetAllApiKeyCooldowns()
        _feedbackEvent.value = "Đã đặt lại trạng thái sẵn sàng cho tất cả API Key."
    }

    fun testSingleApiKey(entry: ApiKeyEntry) {
        if (_isTestingConnection.value || _testingKeyId.value != null) return
        viewModelScope.launch {
            refreshDeviceState()
            if (!_isOnline.value) {
                container.settingsStore.updateTestResult(false, "Không có kết nối Internet.", 0L)
                return@launch
            }
            _testingKeyId.value = entry.id
            when (val res = container.groqRepository.testSingleKey(entry, settings.value.groqModel)) {
                is GroqResult.Success -> {
                    container.settingsStore.updateApiKeyHealth(
                        id = entry.id,
                        exhaustedUntilMs = 0L,
                        status = "OK • ${res.latencyMs} ms",
                        success = true,
                        latencyMs = res.latencyMs
                    )
                    container.settingsStore.updateTestResult(
                        success = true,
                        message = "${entry.label}: Kết nối tốt (${res.latencyMs} ms)",
                        latencyMs = res.latencyMs
                    )
                }
                is GroqResult.Failure -> {
                    val cooldown = if (res.errorMessage.contains("429")) AppSettings.RATE_LIMIT_COOLDOWN_MS else 0L
                    container.settingsStore.updateApiKeyHealth(
                        id = entry.id,
                        exhaustedUntilMs = if (cooldown > 0L) System.currentTimeMillis() + cooldown else 0L,
                        status = res.errorMessage,
                        success = false,
                        latencyMs = res.latencyMs
                    )
                    container.settingsStore.updateTestResult(
                        success = false,
                        message = "${entry.label}: ${res.errorMessage}",
                        latencyMs = res.latencyMs
                    )
                }
            }
            _testingKeyId.value = null
        }
    }

    fun testAllApiKeys() {
        if (_isTestingConnection.value) return
        val enabledKeys = settings.value.apiKeys.filter { it.enabled && it.apiKey.isNotBlank() }
        if (enabledKeys.isEmpty()) {
            container.settingsStore.updateTestResult(
                false,
                "Chưa có API Key nào đang bật để kiểm tra.",
                0L
            )
            return
        }
        viewModelScope.launch {
            refreshDeviceState()
            if (!_isOnline.value) {
                container.settingsStore.updateTestResult(
                    false,
                    "Không có kết nối Internet. Vui lòng kiểm tra Wi-Fi hoặc 4G.",
                    0L
                )
                return@launch
            }
            _isTestingConnection.value = true
            var okCount = 0
            for (entry in enabledKeys) {
                _testingKeyId.value = entry.id
                when (val res = container.groqRepository.testSingleKey(entry, settings.value.groqModel)) {
                    is GroqResult.Success -> {
                        okCount += 1
                        container.settingsStore.updateApiKeyHealth(
                            id = entry.id,
                            exhaustedUntilMs = 0L,
                            status = "OK • ${res.latencyMs} ms",
                            success = true,
                            latencyMs = res.latencyMs
                        )
                    }
                    is GroqResult.Failure -> {
                        val cooldown = if (res.errorMessage.contains("429")) AppSettings.RATE_LIMIT_COOLDOWN_MS else 0L
                        container.settingsStore.updateApiKeyHealth(
                            id = entry.id,
                            exhaustedUntilMs = if (cooldown > 0L) System.currentTimeMillis() + cooldown else 0L,
                            status = res.errorMessage,
                            success = false,
                            latencyMs = res.latencyMs
                        )
                    }
                }
            }
            _testingKeyId.value = null
            _isTestingConnection.value = false
            container.settingsStore.updateTestResult(
                success = okCount > 0,
                message = "Đã kiểm tra ${enabledKeys.size} API Key: $okCount/${enabledKeys.size} sẵn sàng.",
                latencyMs = 0L
            )
        }
    }

    // ---- Other Settings ----

    fun setGroqModel(model: String) {
        container.settingsStore.setModel(model)
        _feedbackEvent.value = "Đã chuyển model sang: ${model.trim()}"
    }

    fun setFallbackModelEnabled(enabled: Boolean) {
        container.settingsStore.setFallbackModelEnabled(enabled)
    }

    fun setMaxReplyChars(maxChars: Int) {
        container.settingsStore.setMaxReplyChars(maxChars)
        syncGatewayService()
    }

    fun setStripVietnameseAccents(enabled: Boolean) {
        container.settingsStore.setStripVietnameseAccents(enabled)
    }

    fun setReceiveSimSlot(slotIndex: Int) {
        container.settingsStore.setReceiveSimSlot(slotIndex)
        syncGatewayService()
    }

    fun setSendSimSlot(slotIndex: Int) {
        container.settingsStore.setSendSimSlot(slotIndex)
    }

    fun setLoopCooldownSeconds(seconds: Int) {
        container.settingsStore.setLoopCooldownSeconds(seconds)
    }

    fun setConversationMemoryEnabled(enabled: Boolean) {
        container.settingsStore.setConversationMemoryEnabled(enabled)
    }

    fun setRemoteCommandsEnabled(enabled: Boolean) {
        container.settingsStore.setRemoteCommandsEnabled(enabled)
    }

    fun setBatteryAlertEnabled(enabled: Boolean) {
        container.settingsStore.setBatteryAlertEnabled(enabled)
    }

    fun setBootAutoStartEnabled(enabled: Boolean) {
        container.settingsStore.setBootAutoStartEnabled(enabled)
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        container.settingsStore.setNotificationsEnabled(enabled)
        syncGatewayService()
    }

    fun addAllowedNumber(label: String, phone: String, simSlotLabel: String): String? {
        return when (val result = container.settingsStore.addAllowedNumber(label, phone, simSlotLabel)) {
            is SecureSettingsStore.AddNumberResult.Added -> {
                syncGatewayService()
                _feedbackEvent.value = "Đã thêm ${result.number.label} (${result.number.phoneNumber})."
                null
            }
            SecureSettingsStore.AddNumberResult.Duplicate -> "Số điện thoại này đã có trong danh sách cho phép."
            SecureSettingsStore.AddNumberResult.InvalidPhone -> "Số điện thoại không hợp lệ. Ví dụ: 0912345678 hoặc +84912345678."
        }
    }

    fun removeAllowedNumber(id: String) {
        container.settingsStore.removeAllowedNumber(id)
        syncGatewayService()
        _feedbackEvent.value = "Đã xóa số khỏi danh sách cho phép."
    }

    fun isSenderAllowed(phoneInput: String): Boolean {
        if (phoneInput.isBlank()) return false
        return settings.value.allowedNumbers.any {
            PhoneNumberUtils.matches(it.normalizedDigits, phoneInput)
        }
    }

    class Factory(
        private val appContext: Context,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(appContext.applicationContext, container) as T
        }
    }
}
