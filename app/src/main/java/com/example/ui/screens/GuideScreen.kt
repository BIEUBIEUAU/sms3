package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.SectionCard
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun GuideScreen(
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Hướng dẫn trạm SMS 24/7",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "APK cá nhân cho Xiaomi Mi 11 Lite 5G để máy cắm mạng ở nhà",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Personal APK Notice
        item {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Bản APK cá nhân (tự động nhận/gửi SMS nền)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = "Phiên bản này sử dụng RECEIVE_SMS, SEND_SMS, READ_PHONE_STATE và Foreground Service để tự nhận & gửi SMS khi màn hình tắt. Bản này dành cho cài APK cá nhân và không đủ điều kiện đăng lên Google Play Creator Program.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }
        }

        // Remote SMS Commands Reference
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Terminal,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text("Lệnh điều khiển từ xa qua SMS", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Chỉ số nằm trong danh sách được phép mới gửi được các lệnh sau:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val commands = listOf(
                        "PING" to "Xem % pin, nhiệt độ, sạc, Wi-Fi/4G, model, giới hạn ký tự",
                        "STATS" to "Thống kê hôm nay: thành công, chặn số lạ, lỗi",
                        "BAT / TAT" to "Bật hoặc tạm tắt tự động trả lời AI",
                        "MODEL 8B" to "Chuyển nhanh sang llama-3.1-8b-instant",
                        "MODEL 70B" to "Chuyển về llama-3.3-70b-versatile",
                        "DAU ON / OFF" to "Bật hoặc tắt tự bỏ dấu tiếng Việt (tiết kiệm cước)",
                        "RESET" to "Xóa ngữ cảnh hội thoại và bộ chống lặp"
                    )
                    commands.forEach { (cmd, desc) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = cmd,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        item {
            GuideStepCard(
                icon = Icons.Outlined.BatteryChargingFull,
                step = "Cài đặt bắt buộc trên Xiaomi Mi 11 Lite 5G",
                bullets = listOf(
                    "Vào Cài đặt máy → Ứng dụng → SMS AI Assistant → Quyền → Cho phép Nhận SMS, Gửi SMS và Điện thoại.",
                    "Trong Quyền khác (Other permissions) của MIUI/HyperOS → Bật 'Gửi tin nhắn SMS' ở chế độ Luôn cho phép.",
                    "Bật Tự khởi chạy (Autostart) để tự chạy nền sau khi máy khởi động lại.",
                    "Trong Tiết kiệm pin → chọn Không hạn chế (No restrictions).",
                    "Kéo màn hình đa nhiệm (Recents) → nhấn giữ thẻ SMS AI Assistant → bấm biểu tượng Ổ khóa để MIUI không tắt app khi màn hình ngủ."
                )
            )
        }

        item {
            GuideStepCard(
                icon = Icons.Outlined.SimCard,
                step = "Mẹo tiết kiệm cước với SIM 2 để nhà",
                bullets = listOf(
                    "Trong mục Cài đặt → Chọn SIM: đặt SIM nhận = SIM 2 và SIM gửi = SIM 2 (hoặc Theo SIM nhận).",
                    "Tiếng Việt có dấu (UCS-2) giới hạn 70 ký tự/1 tin; tiếng Việt KHÔNG DẤU (GSM-7) chứa tới 160 ký tự/1 tin. Bật 'Tự bỏ dấu tiếng Việt' và đặt 160 ký tự để AI luôn trả lời gọn trong đúng 1 SMS.",
                    "Bật 'Cảnh báo pin yếu / nóng (>43°C)' để nhận tin báo khi nhà mất điện hoặc máy nóng bất thường."
                )
            )
        }

        item {
            GuideStepCard(
                icon = Icons.Outlined.Key,
                step = "Quản lý nhiều Groq API Key miễn phí",
                bullets = listOf(
                    "Truy cập console.groq.com → API Keys → Create API Key. Bạn có thể thêm nhiều khóa từ các tài khoản khác nhau.",
                    "Trong mục Cài đặt → Nhiều Groq API Key → nhấn Thêm để lưu và sắp xếp thứ tự ưu tiên (#1, #2, #3...).",
                    "Khi một khóa chạm giới hạn miễn phí (HTTP 429) hoặc lỗi (401/403/5xx), ứng dụng tự động cho khóa đó nghỉ tạm và chuyển ngay sang khóa tiếp theo.",
                    "Lệnh SMS RESET cũng sẽ đặt lại trạng thái nghỉ (cooldown) cho toàn bộ API Key từ xa."
                )
            )
        }

        item {
            GuideStepCard(
                icon = Icons.Outlined.Security,
                step = "Bảo mật đã tích hợp",
                bullets = listOf(
                    "Chỉ số trong danh sách cho phép mới gọi được AI hoặc gửi lệnh điều khiển.",
                    "Tự chặn mọi SMS từ số lạ, tổng đài, OTP để tránh rò rỉ và tránh vòng lặp vô hạn.",
                    "Khóa API mã hóa AES-256-GCM trên máy, tắt sao lưu đám mây và không ghi log mạng."
                )
            )
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun GuideStepCard(
    icon: ImageVector,
    step: String,
    bullets: List<String>
) {
    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = step,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                bullets.forEach { bullet ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = bullet,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
