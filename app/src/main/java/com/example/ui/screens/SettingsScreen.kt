package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SettingsApplications
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ApiKeyEntry
import com.example.data.local.AppSettings
import com.example.domain.SimInfoOption
import com.example.ui.components.InlineAlertBanner
import com.example.ui.components.SectionCard
import com.example.ui.theme.JetBrainsMonoFamily
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: AppSettings,
    activeSims: List<SimInfoOption>,
    isTestingConnection: Boolean,
    testingKeyId: String?,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleAutoReplySms: (Boolean) -> Unit,
    onAddApiKey: (label: String, rawKey: String) -> String?,
    onUpdateApiKey: (id: String, label: String, newRawKey: String?) -> String?,
    onRemoveApiKey: (String) -> Unit,
    onToggleApiKeyEnabled: (String, Boolean) -> Unit,
    onMoveApiKey: (id: String, moveUp: Boolean) -> Unit,
    onResetApiCooldowns: () -> Unit,
    onTestSingleKey: (ApiKeyEntry) -> Unit,
    onTestAllKeys: () -> Unit,
    onSelectModel: (String) -> Unit,
    onToggleFallbackModel: (Boolean) -> Unit,
    onSelectReceiveSim: (Int) -> Unit,
    onSelectSendSim: (Int) -> Unit,
    onMaxCharsChange: (Int) -> Unit,
    onToggleStripAccents: (Boolean) -> Unit,
    onCooldownChange: (Int) -> Unit,
    onToggleMemory: (Boolean) -> Unit,
    onClearMemory: () -> Unit,
    onToggleRemoteCommands: (Boolean) -> Unit,
    onToggleBatteryAlert: (Boolean) -> Unit,
    onToggleBootAutoStart: (Boolean) -> Unit,
    onAddAllowedNumber: (label: String, phone: String, simSlot: String) -> String?,
    onRemoveAllowedNumber: (String) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var customModelDraft by remember(settings.groqModel) { mutableStateOf(settings.groqModel) }
    var exactCharsDraft by remember(settings.maxReplyChars) { mutableStateOf(settings.maxReplyChars.toString()) }
    var showAddNumberDialog by remember { mutableStateOf(false) }
    var showAddApiKeyDialog by remember { mutableStateOf(false) }
    var editingApiKey by remember { mutableStateOf<ApiKeyEntry?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onToggleNotifications(granted)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Cài đặt trạm SMS AI",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // 1. Auto Background Gateway Controls
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingsSwitchRow(
                        icon = Icons.Outlined.PowerSettingsNew,
                        title = "Bật trợ lý AI",
                        subtitle = "Tổng công tắc nhận và xử lý tin nhắn từ số được phép",
                        checked = settings.assistantEnabled,
                        onCheckedChange = onToggleEnabled,
                        testTag = "settings_assistant_switch"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsSwitchRow(
                        icon = Icons.Outlined.Sms,
                        title = "Tự động gửi trả lời SMS nền",
                        subtitle = "Tự động gọi AI và gửi SMS về khi màn hình tắt (APK cá nhân)",
                        checked = settings.autoReplySmsEnabled,
                        onCheckedChange = onToggleAutoReplySms,
                        testTag = "settings_auto_reply_switch"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsSwitchRow(
                        icon = Icons.Outlined.BatteryChargingFull,
                        title = "Cảnh báo pin yếu / nóng (>43°C)",
                        subtitle = "Gửi 1 SMS tới số đầu tiên khi pin ≤20% mất sạc hoặc máy quá nóng",
                        checked = settings.batteryAlertEnabled,
                        onCheckedChange = onToggleBatteryAlert,
                        testTag = "settings_battery_alert_switch"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsSwitchRow(
                        icon = Icons.Outlined.SettingsApplications,
                        title = "Tự khởi chạy sau khi khởi động lại",
                        subtitle = "Khôi phục dịch vụ nền khi máy bật lại sau mất điện",
                        checked = settings.bootAutoStartEnabled,
                        onCheckedChange = onToggleBootAutoStart,
                        testTag = "settings_boot_autostart_switch"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsSwitchRow(
                        icon = Icons.Outlined.Notifications,
                        title = "Thông báo trạng thái",
                        subtitle = "Hiển thị thanh trạng thái dịch vụ nền và lượt trả lời mới",
                        checked = settings.notificationsEnabled,
                        onCheckedChange = { enable ->
                            if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onToggleNotifications(enable)
                            }
                        },
                        testTag = "settings_notifications_switch"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Bỏ tối ưu pin", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                            data = Uri.fromParts("package", context.packageName, null)
                                        }
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cài đặt MIUI", maxLines = 1)
                        }
                    }
                }
            }
        }

        // 2. Multi-API Key Pool (Automatic Failover)
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Outlined.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text("Nhiều Groq API Key", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Tự chuyển sang key tiếp theo khi hết hạn mức (429) hoặc lỗi",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Button(
                            onClick = { showAddApiKeyDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("add_api_key_button")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Thêm")
                        }
                    }

                    // Pool Status Summary Bar
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Mã hóa Keystore • ${settings.readyApiKeyCount}/${settings.enabledApiKeyCount} sẵn sàng",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFamily
                                    ),
                                    color = if (settings.readyApiKeyCount > 0) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.tertiary
                                )
                            }
                            if (settings.apiKeys.any { it.isCoolingDown() }) {
                                TextButton(
                                    onClick = onResetApiCooldowns,
                                    modifier = Modifier.testTag("reset_api_cooldowns_button")
                                ) {
                                    Text("Đặt lại")
                                }
                            }
                        }
                    }

                    if (settings.apiKeys.isEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Chưa có Groq API Key. Nhấn \"Thêm\" để nhập 1 hoặc nhiều khóa (gsk_...) — hệ thống sẽ tự xoay vòng khi 1 khóa hết lượt miễn phí.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        settings.apiKeys.forEachIndexed { index, entry ->
                            ApiKeyCard(
                                index = index,
                                total = settings.apiKeys.size,
                                entry = entry,
                                isTestingThis = testingKeyId == entry.id,
                                anyTesting = isTestingConnection || testingKeyId != null,
                                onToggleEnabled = { onToggleApiKeyEnabled(entry.id, it) },
                                onMoveUp = { onMoveApiKey(entry.id, true) },
                                onMoveDown = { onMoveApiKey(entry.id, false) },
                                onTest = { onTestSingleKey(entry) },
                                onEdit = { editingApiKey = entry },
                                onDelete = { onRemoveApiKey(entry.id) }
                            )
                        }
                    }

                    Button(
                        onClick = onTestAllKeys,
                        enabled = !isTestingConnection && settings.enabledApiKeyCount > 0,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_all_api_keys_button")
                    ) {
                        if (isTestingConnection) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Đang kiểm tra tất cả API Key...")
                        } else {
                            Icon(Icons.Outlined.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Kiểm tra tất cả API Key")
                        }
                    }

                    AnimatedVisibility(visible = settings.lastTestStatus.isNotBlank()) {
                        InlineAlertBanner(
                            message = settings.lastTestStatus,
                            isError = settings.lastTestSuccess == false
                        )
                    }
                }
            }
        }

        // 3. Dual-SIM Selector Card
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Outlined.SimCard,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text("Chọn SIM (Dual-SIM)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (activeSims.isEmpty()) {
                                    "Cấp quyền READ_PHONE_STATE để tự nhận diện nhà mạng."
                                } else {
                                    activeSims.joinToString("  |  ") { it.fullLabel }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text("SIM nhận SMS hỏi AI", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = settings.receiveSimSlot == AppSettings.SIM_SLOT_ALL,
                            onClick = { onSelectReceiveSim(AppSettings.SIM_SLOT_ALL) },
                            label = { Text("Tất cả SIM") },
                            modifier = Modifier.testTag("receive_sim_all")
                        )
                        FilterChip(
                            selected = settings.receiveSimSlot == AppSettings.SIM_SLOT_1,
                            onClick = { onSelectReceiveSim(AppSettings.SIM_SLOT_1) },
                            label = { Text(simChipLabel(activeSims, 0)) },
                            modifier = Modifier.testTag("receive_sim_1")
                        )
                        FilterChip(
                            selected = settings.receiveSimSlot == AppSettings.SIM_SLOT_2,
                            onClick = { onSelectReceiveSim(AppSettings.SIM_SLOT_2) },
                            label = { Text(simChipLabel(activeSims, 1)) },
                            modifier = Modifier.testTag("receive_sim_2")
                        )
                    }

                    Text("SIM gửi SMS trả lời", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = settings.sendSimSlot == AppSettings.SIM_SLOT_AUTO_MATCH,
                            onClick = { onSelectSendSim(AppSettings.SIM_SLOT_AUTO_MATCH) },
                            label = { Text("Theo SIM nhận") },
                            modifier = Modifier.testTag("send_sim_auto")
                        )
                        FilterChip(
                            selected = settings.sendSimSlot == AppSettings.SIM_SLOT_1,
                            onClick = { onSelectSendSim(AppSettings.SIM_SLOT_1) },
                            label = { Text(simChipLabel(activeSims, 0)) },
                            modifier = Modifier.testTag("send_sim_1")
                        )
                        FilterChip(
                            selected = settings.sendSimSlot == AppSettings.SIM_SLOT_2,
                            onClick = { onSelectSendSim(AppSettings.SIM_SLOT_2) },
                            label = { Text(simChipLabel(activeSims, 1)) },
                            modifier = Modifier.testTag("send_sim_2")
                        )
                    }
                }
            }
        }

        // 4. Exact SMS Character Limit & Diacritics Mode
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Giới hạn ký tự SMS (khớp AI)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Câu trả lời AI bị ép đúng bằng hoặc ngắn hơn con số này",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "≤${settings.maxReplyChars} kt",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppSettings.CHAR_LIMIT_PRESETS.forEach { (limit, label) ->
                            FilterChip(
                                selected = settings.maxReplyChars == limit,
                                onClick = {
                                    exactCharsDraft = limit.toString()
                                    onMaxCharsChange(limit)
                                },
                                label = { Text("$limit ($label)") },
                                modifier = Modifier.testTag("char_preset_$limit")
                            )
                        }
                    }

                    Slider(
                        value = settings.maxReplyChars.toFloat(),
                        onValueChange = {
                            val v = it.roundToInt()
                            exactCharsDraft = v.toString()
                            onMaxCharsChange(v)
                        },
                        valueRange = AppSettings.MIN_MAX_CHARS.toFloat()..AppSettings.MAX_ALLOWED_CHARS.toFloat(),
                        modifier = Modifier.testTag("max_chars_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = exactCharsDraft,
                            onValueChange = { exactCharsDraft = it.filter { ch -> ch.isDigit() }.take(3) },
                            label = { Text("Số ký tự (${AppSettings.MIN_MAX_CHARS}–${AppSettings.MAX_ALLOWED_CHARS})") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("exact_chars_input")
                        )
                        Button(
                            onClick = {
                                exactCharsDraft.toIntOrNull()?.let { num ->
                                    val clamped = num.coerceIn(AppSettings.MIN_MAX_CHARS, AppSettings.MAX_ALLOWED_CHARS)
                                    exactCharsDraft = clamped.toString()
                                    onMaxCharsChange(clamped)
                                }
                            },
                            modifier = Modifier.testTag("apply_exact_chars_button")
                        ) {
                            Text("Áp dụng")
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SettingsSwitchRow(
                        icon = Icons.Outlined.Sms,
                        title = "Tự bỏ dấu tiếng Việt (GSM-7)",
                        subtitle = "Gửi tối đa 160 ký tự/1 tin SMS thay vì 70 ký tự (tiết kiệm 2–3× cước)",
                        checked = settings.stripVietnameseAccents,
                        onCheckedChange = onToggleStripAccents,
                        testTag = "settings_strip_accents_switch"
                    )
                }
            }
        }

        // 5. Groq Model & Smart Features
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Outlined.SmartToy,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Text("Model Groq & Dự phòng", style = MaterialTheme.typography.titleMedium)
                    }

                    AppSettings.SUGGESTED_MODELS.forEach { (modelId, description) ->
                        val isSelected = settings.groqModel == modelId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = {
                                    customModelDraft = modelId
                                    onSelectModel(modelId)
                                },
                                modifier = Modifier.testTag("model_radio_$modelId")
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = modelId,
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    OutlinedTextField(
                        value = customModelDraft,
                        onValueChange = { customModelDraft = it },
                        label = { Text("Hoặc nhập mã model tùy chỉnh") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_model_input")
                    )
                    OutlinedButton(
                        onClick = { onSelectModel(customModelDraft) },
                        enabled = customModelDraft.isNotBlank() && customModelDraft.trim() != settings.groqModel,
                        modifier = Modifier.testTag("apply_custom_model_button")
                    ) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Áp dụng model tùy chỉnh")
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SettingsSwitchRow(
                        icon = Icons.Outlined.SmartToy,
                        title = "Tự chuyển model dự phòng (8B)",
                        subtitle = "Nếu tất cả API đều lỗi trên model chính, tự thử lại trên llama-3.1-8b-instant",
                        checked = settings.fallbackModelEnabled,
                        onCheckedChange = onToggleFallbackModel,
                        testTag = "settings_fallback_model_switch"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsSwitchRow(
                        icon = Icons.Outlined.Memory,
                        title = "Nhớ ngữ cảnh ngắn hạn",
                        subtitle = "Giữ 3 lượt hỏi đáp gần nhất trong 15 phút để hỏi nối tiếp",
                        checked = settings.conversationMemoryEnabled,
                        onCheckedChange = onToggleMemory,
                        testTag = "settings_memory_switch"
                    )
                    TextButton(
                        onClick = onClearMemory,
                        modifier = Modifier.testTag("clear_memory_button")
                    ) {
                        Text("Xóa ngữ cảnh & bộ chống lặp ngay")
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsSwitchRow(
                        icon = Icons.Outlined.Terminal,
                        title = "Lệnh điều khiển từ xa qua SMS",
                        subtitle = "PING, STATS, BAT, TAT, MODEL 8B/70B, DAU ON/OFF, RESET",
                        checked = settings.remoteCommandsEnabled,
                        onCheckedChange = onToggleRemoteCommands,
                        testTag = "settings_remote_cmds_switch"
                    )
                }
            }
        }

        // 6. Allowed Phone Numbers
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Outlined.SimCard,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text("Số điện thoại được phép", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Chỉ số trong danh sách này mới được trả lời / gửi lệnh",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Button(
                            onClick = { showAddNumberDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("add_allowed_number_button")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Thêm")
                        }
                    }

                    if (settings.allowedNumbers.isEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Chưa có số nào. Mọi SMS đến sẽ bị chặn cho đến khi bạn thêm ít nhất 1 số được phép.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        settings.allowedNumbers.forEach { allowed ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${allowed.label} • ${allowed.simSlotLabel}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = allowed.phoneNumber,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontFamily = JetBrainsMonoFamily
                                            ),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRemoveAllowedNumber(allowed.id) },
                                        modifier = Modifier.testTag("remove_allowed_${allowed.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "Xóa số ${allowed.label}",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 7. Anti-loop cooldown
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Thời gian chặn câu hỏi trùng lặp", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "${settings.loopCooldownSeconds} giây",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Slider(
                        value = settings.loopCooldownSeconds.toFloat(),
                        onValueChange = { onCooldownChange(it.roundToInt()) },
                        valueRange = 10f..120f,
                        steps = 10,
                        modifier = Modifier.testTag("cooldown_slider")
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }

    if (showAddApiKeyDialog) {
        ApiKeyEditorDialog(
            title = "Thêm Groq API Key",
            initialLabel = "API Key ${settings.apiKeys.size + 1}",
            isEditing = false,
            onDismiss = { showAddApiKeyDialog = false },
            onConfirm = { label, rawKey ->
                val error = onAddApiKey(label, rawKey)
                if (error == null) showAddApiKeyDialog = false
                error
            }
        )
    }

    editingApiKey?.let { entry ->
        ApiKeyEditorDialog(
            title = "Sửa API Key",
            initialLabel = entry.label,
            isEditing = true,
            onDismiss = { editingApiKey = null },
            onConfirm = { label, newRawKey ->
                val error = onUpdateApiKey(entry.id, label, newRawKey.takeIf { it.isNotBlank() })
                if (error == null) editingApiKey = null
                error
            }
        )
    }

    if (showAddNumberDialog) {
        AddAllowedNumberDialog(
            onDismiss = { showAddNumberDialog = false },
            onConfirm = { label, phone, sim ->
                val error = onAddAllowedNumber(label, phone, sim)
                if (error == null) showAddNumberDialog = false
                error
            }
        )
    }
}

@Composable
private fun ApiKeyCard(
    index: Int,
    total: Int,
    entry: ApiKeyEntry,
    isTestingThis: Boolean,
    anyTesting: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onTest: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isCooling = entry.isCoolingDown()
    val statusColor = when {
        !entry.enabled -> MaterialTheme.colorScheme.onSurfaceVariant
        isCooling -> MaterialTheme.colorScheme.tertiary
        entry.lastSuccess == false -> MaterialTheme.colorScheme.error
        entry.lastSuccess == true -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.primary
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (entry.enabled && !isCooling) MaterialTheme.colorScheme.outlineVariant
                else if (isCooling) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                shape = RoundedCornerShape(14.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = if (entry.enabled) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "#${index + 1}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (entry.enabled) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = entry.label,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = entry.maskedKey,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = when {
                            !entry.enabled -> "Đang tắt"
                            entry.lastStatus.isNotBlank() -> entry.lastStatus
                            else -> "Sẵn sàng"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Switch(
                    checked = entry.enabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("api_key_switch_${entry.id}")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onMoveUp,
                    enabled = index > 0,
                    modifier = Modifier.testTag("api_key_up_${entry.id}")
                ) {
                    Icon(Icons.Outlined.ArrowUpward, contentDescription = "Tăng ưu tiên", modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onMoveDown,
                    enabled = index < total - 1,
                    modifier = Modifier.testTag("api_key_down_${entry.id}")
                ) {
                    Icon(Icons.Outlined.ArrowDownward, contentDescription = "Giảm ưu tiên", modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onTest,
                    enabled = !anyTesting && entry.enabled,
                    modifier = Modifier.testTag("api_key_test_${entry.id}")
                ) {
                    if (isTestingThis) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Kiểm tra key", modifier = Modifier.size(18.dp))
                    }
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("api_key_edit_${entry.id}")
                ) {
                    Icon(Icons.Outlined.Edit, contentDescription = "Sửa key", modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("api_key_delete_${entry.id}")
                ) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = "Xóa key",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ApiKeyEditorDialog(
    title: String,
    initialLabel: String,
    isEditing: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (label: String, rawKey: String) -> String?
) {
    var label by remember { mutableStateOf(initialLabel) }
    var keyText by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Tên gợi nhớ") },
                    placeholder = { Text("Ví dụ: Key tài khoản 1") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_api_key_label_input")
                )
                OutlinedTextField(
                    value = keyText,
                    onValueChange = {
                        keyText = it
                        errorMsg = null
                    },
                    label = {
                        Text(if (isEditing) "API Key mới (để trống nếu giữ nguyên)" else "Groq API Key (gsk_...)")
                    },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showKey) "Ẩn API Key" else "Hiện API Key"
                            )
                        }
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                    isError = errorMsg != null,
                    supportingText = {
                        errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_api_key_value_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { errorMsg = onConfirm(label, keyText) },
                modifier = Modifier.testTag("dialog_confirm_api_key")
            ) {
                Text("Lưu")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        }
    )
}

@Composable
private fun SettingsSwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

private fun simChipLabel(activeSims: List<SimInfoOption>, slotIndex: Int): String {
    val found = activeSims.firstOrNull { it.slotIndex == slotIndex }
    return if (found != null && found.carrierName.isNotBlank()) {
        "SIM ${slotIndex + 1} (${found.carrierName})"
    } else {
        "SIM ${slotIndex + 1}"
    }
}

@Composable
private fun AddAllowedNumberDialog(
    onDismiss: () -> Unit,
    onConfirm: (label: String, phone: String, simSlot: String) -> String?
) {
    var label by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var simSlot by remember { mutableStateOf("SIM 1") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Thêm số điện thoại được phép") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Tên gợi nhớ") },
                    placeholder = { Text("Ví dụ: Số chính của tôi") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_number_label_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = {
                        phone = it
                        errorMsg = null
                    },
                    label = { Text("Số điện thoại") },
                    placeholder = { Text("0912345678 hoặc +84912345678") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                    isError = errorMsg != null,
                    supportingText = {
                        errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_number_phone_input")
                )
                OutlinedTextField(
                    value = simSlot,
                    onValueChange = { simSlot = it },
                    label = { Text("Nhãn số (ví dụ: SIM 1 cá nhân)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { errorMsg = onConfirm(label, phone, simSlot) },
                modifier = Modifier.testTag("dialog_confirm_add_number")
            ) {
                Text("Lưu số")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        }
    )
}
