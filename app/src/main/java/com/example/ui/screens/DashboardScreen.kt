package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AppSettings
import com.example.data.local.SmsHistoryEntity
import com.example.data.local.SmsHistoryStatus
import com.example.ui.components.EmptyStateView
import com.example.ui.components.InfoPill
import com.example.ui.components.InlineAlertBanner
import com.example.ui.components.SectionCard
import com.example.ui.components.SignalHeroSurface
import com.example.ui.components.SmsLengthMeter
import com.example.ui.components.StatusBadge
import com.example.ui.components.copyToClipboard
import com.example.ui.components.formatTimestamp
import com.example.ui.components.openSystemSmsApp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.viewmodel.ComposerUiState
import com.example.ui.viewmodel.MainUiState

@Composable
fun DashboardScreen(
    uiState: MainUiState,
    composerState: ComposerUiState,
    recentHistory: List<SmsHistoryEntity>,
    isSenderAllowed: (String) -> Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onPermissionsUpdated: () -> Unit,
    onSenderChange: (String) -> Unit,
    onMessageChange: (String) -> Unit,
    onPickAllowedSender: (String) -> Unit,
    onProcessClick: () -> Unit,
    onSendAutoSmsClick: () -> Unit,
    onClearComposer: () -> Unit,
    onMarkOpenedSms: (Long) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings = uiState.settings
    val perms = uiState.permissions
    val health = uiState.deviceHealth

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onPermissionsUpdated()
    }

    val receiveSimLabel = when (settings.receiveSimSlot) {
        AppSettings.SIM_SLOT_1 -> "Nghe SIM 1"
        AppSettings.SIM_SLOT_2 -> "Nghe SIM 2"
        else -> "Mọi SIM"
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Gateway Status Card
        item {
            SignalHeroSurface(active = settings.assistantEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                !settings.assistantEnabled -> MaterialTheme.colorScheme.outline
                                                !perms.allRequiredGranted -> Color(0xFFFFD166)
                                                else -> Color(0xFF56F0CC)
                                            }
                                        )
                                )
                                Text(
                                    text = when {
                                        !settings.assistantEnabled -> "Đang tạm tắt"
                                        !perms.allRequiredGranted -> "Thiếu quyền SMS nền"
                                        settings.autoReplySmsEnabled -> "Tự động SMS nền: BẬT"
                                        else -> "Đang sẵn sàng (thủ công)"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (settings.assistantEnabled) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "$receiveSimLabel • ${if (settings.stripVietnameseAccents) "Không dấu (GSM-7)" else "Có dấu (UCS-2)"} • ≤${settings.maxReplyChars} ký tự",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (settings.assistantEnabled) Color.White.copy(alpha = 0.85f)
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Switch(
                            checked = settings.assistantEnabled,
                            onCheckedChange = onToggleEnabled,
                            modifier = Modifier.testTag("assistant_toggle_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF004D42),
                                checkedTrackColor = Color(0xFF7AF2D7)
                            )
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HeroMiniChip(
                            icon = if (uiState.isOnline) Icons.Outlined.Wifi else Icons.Outlined.WifiOff,
                            text = if (uiState.isOnline) health.networkLabel else "Mất mạng",
                            active = settings.assistantEnabled
                        )
                        HeroMiniChip(
                            icon = if (health.isCharging) Icons.Outlined.BatteryChargingFull else Icons.Outlined.BatteryStd,
                            text = if (health.batteryPercent >= 0) "${health.batteryPercent}% • ${health.temperatureCelsius}°C" else "Pin N/A",
                            active = settings.assistantEnabled
                        )
                        HeroMiniChip(
                            icon = Icons.Outlined.Key,
                            text = if (settings.hasApiKey) {
                                "API ${settings.readyApiKeyCount}/${settings.enabledApiKeyCount}"
                            } else "Chưa có Key",
                            active = settings.assistantEnabled
                        )
                    }
                }
            }
        }

        // Runtime Permissions Readiness Card
        if (!perms.allRequiredGranted || !perms.postNotifications) {
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Text(
                                text = "Cần cấp quyền chạy tự động nền",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        PermissionRow("Nhận SMS nền (RECEIVE_SMS)", perms.receiveSms)
                        PermissionRow("Gửi SMS tự động (SEND_SMS)", perms.sendSms)
                        PermissionRow("Đọc thông tin Dual-SIM (READ_PHONE_STATE)", perms.readPhoneState)
                        PermissionRow("Thông báo trạng thái (POST_NOTIFICATIONS)", perms.postNotifications)

                        Button(
                            onClick = {
                                val missing = perms.missingRuntimePermissions
                                if (missing.isNotEmpty()) {
                                    permissionLauncher.launch(missing)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("grant_sms_permissions_button")
                        ) {
                            Icon(Icons.Outlined.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Cấp đầy đủ quyền ngay")
                        }
                    }
                }
            }
        }

        // Quick Setup Warning if missing Key or Allowlist
        if (!settings.hasApiKey || settings.allowedNumbers.isEmpty()) {
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Text(
                                text = "Hoàn tất cấu hình trạm SMS",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = buildString {
                                if (!settings.hasApiKey) append("• Chưa nhập Groq API Key miễn phí.\n")
                                if (settings.allowedNumbers.isEmpty()) append("• Chưa thêm số điện thoại được phép hỏi AI.")
                            }.trim(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onNavigateToSettings,
                            modifier = Modifier.testTag("go_to_settings_setup_button")
                        ) {
                            Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Mở Cài đặt ngay")
                        }
                    }
                }
            }
        }

        // Compact Metrics Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                InfoPill(
                    label = "Số cho phép",
                    value = settings.allowedNumbers.size.toString(),
                    icon = Icons.Outlined.Security,
                    modifier = Modifier.weight(1f)
                )
                InfoPill(
                    label = "Đã trả lời",
                    value = uiState.successCount.toString(),
                    icon = Icons.Outlined.AutoAwesome,
                    modifier = Modifier.weight(1f)
                )
                InfoPill(
                    label = "Đã chặn",
                    value = uiState.blockedCount.toString(),
                    icon = Icons.Outlined.SimCard,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Interactive Tester / Manual Composer
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Kiểm tra nhanh SMS AI",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Mô phỏng tin đến để thử độ dài ${settings.maxReplyChars} ký tự & gửi qua SIM đã chọn",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (composerState.senderInput.isNotBlank() || composerState.messageInput.isNotBlank()) {
                            IconButton(
                                onClick = onClearComposer,
                                modifier = Modifier.testTag("clear_composer_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Clear,
                                    contentDescription = "Xóa nội dung"
                                )
                            }
                        }
                    }

                    if (settings.allowedNumbers.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            settings.allowedNumbers.forEach { allowed ->
                                val selected = composerState.senderInput == allowed.phoneNumber
                                FilterChip(
                                    selected = selected,
                                    onClick = { onPickAllowedSender(allowed.phoneNumber) },
                                    label = {
                                        Text(
                                            text = "${allowed.label} • ${allowed.simSlotLabel}",
                                            maxLines = 1
                                        )
                                    },
                                    modifier = Modifier.testTag("pick_allowed_${allowed.id}")
                                )
                            }
                        }
                    }

                    val senderEntered = composerState.senderInput.isNotBlank()
                    val senderValid = isSenderAllowed(composerState.senderInput)
                    OutlinedTextField(
                        value = composerState.senderInput,
                        onValueChange = onSenderChange,
                        label = { Text("Số điện thoại gửi / nhận thử") },
                        placeholder = { Text("0912 345 678 hoặc +84...") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFamily),
                        supportingText = {
                            if (senderEntered) {
                                Text(
                                    text = if (senderValid) "Thuộc danh sách được phép."
                                    else "Số lạ — hệ thống sẽ chặn khi xử lý.",
                                    color = if (senderValid) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.tertiary
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("composer_sender_input")
                    )

                    OutlinedTextField(
                        value = composerState.messageInput,
                        onValueChange = onMessageChange,
                        label = { Text("Nội dung câu hỏi hoặc lệnh (ví dụ: PING)") },
                        placeholder = { Text("Ví dụ: Hôm nay trời Hà Nội thế nào? hoặc PING") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("composer_message_input")
                    )

                    AnimatedVisibility(visible = composerState.bannerMessage != null) {
                        composerState.bannerMessage?.let { msg ->
                            InlineAlertBanner(
                                message = msg,
                                isError = composerState.bannerIsError
                            )
                        }
                    }

                    Button(
                        onClick = onProcessClick,
                        enabled = !composerState.isProcessing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("generate_ai_reply_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (composerState.isProcessing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Đang gọi Groq AI...")
                        } else {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Tạo trả lời AI (≤${settings.maxReplyChars} ký tự)")
                        }
                    }

                    val result = composerState.lastResultEntry
                    AnimatedVisibility(visible = result != null && result.reply.isNotBlank()) {
                        result?.let { entry ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        StatusBadge(status = entry.statusEnum)
                                        Text(
                                            text = if (entry.latencyMs > 0) "${entry.latencyMs} ms" else "Hệ thống",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFamily
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Text(
                                        text = entry.reply,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )

                                    SmsLengthMeter(
                                        text = entry.reply,
                                        maxChars = settings.maxReplyChars
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                copyToClipboard(context, "Trả lời SMS AI", entry.reply)
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("copy_reply_button")
                                        ) {
                                            Icon(
                                                Icons.Outlined.ContentCopy,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Chép")
                                        }
                                        Button(
                                            onClick = {
                                                if (perms.sendSms) {
                                                    onSendAutoSmsClick()
                                                } else {
                                                    openSystemSmsApp(
                                                        context = context,
                                                        phoneNumber = entry.senderNumber,
                                                        body = entry.reply
                                                    ) {
                                                        onMarkOpenedSms(entry.id)
                                                    }
                                                }
                                            },
                                            enabled = !composerState.isSendingSms,
                                            modifier = Modifier
                                                .weight(1.4f)
                                                .testTag("open_sms_app_button")
                                        ) {
                                            if (composerState.isSendingSms) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp,
                                                    color = MaterialTheme.colorScheme.onPrimary
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Đang gửi...")
                                            } else {
                                                Icon(
                                                    Icons.AutoMirrored.Outlined.Send,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(if (perms.sendSms) "Gửi SMS ngay" else "Mở Tin nhắn")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent Activity Preview
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Hoạt động gần đây",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (recentHistory.isNotEmpty()) {
                    TextButton(
                        onClick = onNavigateToHistory,
                        modifier = Modifier.testTag("view_all_history_button")
                    ) {
                        Text("Xem tất cả")
                    }
                }
            }
        }

        if (recentHistory.isEmpty()) {
            item {
                SectionCard {
                    EmptyStateView(
                        icon = Icons.Outlined.History,
                        title = "Chưa có tin nhắn nào",
                        subtitle = "Khi có SMS từ số được phép gửi tới, ứng dụng sẽ tự gọi Groq AI và gửi trả lời nền."
                    )
                }
            }
        } else {
            items(recentHistory.take(4), key = { it.id }) { entry ->
                CompactHistoryRow(
                    entry = entry,
                    onClick = onNavigateToHistory
                )
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun PermissionRow(label: String, granted: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (granted) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (granted) "Đã cấp" else "Thiếu",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
            )
        }
    }
}

@Composable
private fun HeroMiniChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    active: Boolean
) {
    Surface(
        color = if (active) Color.White.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CompactHistoryRow(
    entry: SmsHistoryEntity,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = entry.senderLabel.ifBlank { entry.senderNumber },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                StatusBadge(status = entry.statusEnum)
            }
            Text(
                text = entry.question,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (entry.reply.isNotBlank()) {
                Text(
                    text = entry.reply,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            } else if (entry.errorMessage.isNotBlank()) {
                Text(
                    text = entry.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (entry.statusEnum == SmsHistoryStatus.BLOCKED_UNKNOWN) {
                        MaterialTheme.colorScheme.tertiary
                    } else MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "${formatTimestamp(entry.createdAt)} • ${entry.charCount} ký tự",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
