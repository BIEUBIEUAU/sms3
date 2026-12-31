package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Loop
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.SmsHistoryStatus
import com.example.domain.PhoneNumberUtils
import com.example.domain.SmsLengthGuard
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusInfoDark
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessDark
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningDark
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SignalHeroSurface(
    active: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val startColor = when {
        !active -> MaterialTheme.colorScheme.surfaceContainerHigh
        isDark -> Color(0xFF0A3A33)
        else -> Color(0xFF005C50)
    }
    val endColor = when {
        !active -> MaterialTheme.colorScheme.surfaceVariant
        isDark -> Color(0xFF0E2930)
        else -> Color(0xFF00796A)
    }
    val waveColor = if (active) Color.White.copy(alpha = 0.09f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(startColor, endColor)))
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            // Subtle telecom signal rings on right edge
            drawCircle(
                color = waveColor,
                radius = h * 0.62f,
                center = Offset(w * 0.96f, h * 0.25f),
                style = Stroke(width = 2.dp.toPx())
            )
            drawCircle(
                color = waveColor,
                radius = h * 0.95f,
                center = Offset(w * 0.96f, h * 0.25f),
                style = Stroke(width = 1.5.dp.toPx())
            )
            val path = Path().apply {
                moveTo(0f, h * 0.85f)
                cubicTo(w * 0.28f, h * 0.58f, w * 0.58f, h * 1.05f, w, h * 0.66f)
            }
            drawPath(
                path = path,
                color = waveColor,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        Box(modifier = Modifier.padding(20.dp)) {
            content()
        }
    }
}

@Composable
fun StatusBadge(
    status: SmsHistoryStatus,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val (tint, bg, icon) = when (status) {
        SmsHistoryStatus.COMPOSING -> Triple(
            if (isDark) StatusInfoDark else StatusInfo,
            MaterialTheme.colorScheme.secondaryContainer,
            Icons.Outlined.Schedule
        )
        SmsHistoryStatus.SENT_AUTO -> Triple(
            if (isDark) StatusSuccessDark else StatusSuccess,
            MaterialTheme.colorScheme.primaryContainer,
            Icons.AutoMirrored.Outlined.Send
        )
        SmsHistoryStatus.READY_TO_SEND -> Triple(
            if (isDark) StatusSuccessDark else StatusSuccess,
            MaterialTheme.colorScheme.primaryContainer,
            Icons.Outlined.CheckCircle
        )
        SmsHistoryStatus.OPENED_SMS -> Triple(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primaryContainer,
            Icons.AutoMirrored.Outlined.Send
        )
        SmsHistoryStatus.REMOTE_CMD -> Triple(
            if (isDark) StatusInfoDark else StatusInfo,
            MaterialTheme.colorScheme.secondaryContainer,
            Icons.Outlined.Schedule
        )
        SmsHistoryStatus.BLOCKED_UNKNOWN -> Triple(
            if (isDark) StatusWarningDark else StatusWarning,
            MaterialTheme.colorScheme.tertiaryContainer,
            Icons.Outlined.Block
        )
        SmsHistoryStatus.SKIPPED_LOOP -> Triple(
            if (isDark) StatusInfoDark else StatusInfo,
            MaterialTheme.colorScheme.secondaryContainer,
            Icons.Outlined.Loop
        )
        SmsHistoryStatus.ERROR_SEND_SMS,
        SmsHistoryStatus.ERROR_NETWORK,
        SmsHistoryStatus.ERROR_API,
        SmsHistoryStatus.ERROR_NO_KEY -> Triple(
            MaterialTheme.colorScheme.error,
            MaterialTheme.colorScheme.errorContainer,
            Icons.Outlined.ErrorOutline
        )
    }

    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(999.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = status.displayLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SmsLengthMeter(
    text: String,
    maxChars: Int,
    modifier: Modifier = Modifier
) {
    val segInfo = SmsLengthGuard.estimateSegments(text)
    val ratio = (segInfo.charCount.toFloat() / maxChars.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val isDark = isSystemInDarkTheme()
    val meterColor = when {
        segInfo.charCount > maxChars -> MaterialTheme.colorScheme.error
        segInfo.charCount > (maxChars * 0.85f) -> if (isDark) StatusWarningDark else StatusWarning
        else -> MaterialTheme.colorScheme.primary
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${segInfo.charCount}/$maxChars ký tự",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.SemiBold
                ),
                color = meterColor
            )
            val encodingLabel = if (segInfo.isUnicode) "Tiếng Việt có dấu (UCS-2)" else "Không dấu (GSM-7)"
            Text(
                text = "$encodingLabel • ~${segInfo.estimatedParts.coerceAtLeast(1)} SMS",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = meterColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
    }
}

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        Box(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

fun formatTimestamp(timeMs: Long): String {
    val sdf = SimpleDateFormat("HH:mm • dd/MM", Locale.forLanguageTag("vi-VN"))
    return sdf.format(Date(timeMs))
}

fun openSystemSmsApp(
    context: Context,
    phoneNumber: String,
    body: String,
    onOpened: () -> Unit
) {
    val intent = Intent(Intent.ACTION_SENDTO).apply {
        data = PhoneNumberUtils.buildSmsToUri(phoneNumber)
        putExtra("sms_body", body)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val resolved = intent.resolveActivity(context.packageManager)
    if (resolved != null) {
        runCatching {
            context.startActivity(intent)
            onOpened()
        }.onFailure {
            copyToClipboard(context, "Nội dung SMS", body)
            Toast.makeText(
                context,
                "Không mở được ứng dụng Tin nhắn. Đã sao chép câu trả lời!",
                Toast.LENGTH_LONG
            ).show()
        }
    } else {
        copyToClipboard(context, "Nội dung SMS", body)
        Toast.makeText(
            context,
            "Không tìm thấy ứng dụng SMS mặc định. Đã sao chép câu trả lời!",
            Toast.LENGTH_LONG
        ).show()
    }
}

fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(ClipboardManager::class.java)
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "Đã sao chép vào bộ nhớ tạm.", Toast.LENGTH_SHORT).show()
}

@Composable
fun InfoPill(
    label: String,
    value: String,
    icon: ImageVector,
    tint: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
            Column {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 14.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun InlineAlertBanner(
    message: String,
    isError: Boolean,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val bg = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
    val fg = if (isError) MaterialTheme.colorScheme.onErrorContainer else if (isDark) StatusSuccessDark else MaterialTheme.colorScheme.onPrimaryContainer
    val icon = if (isError) Icons.Outlined.ErrorOutline else Icons.Outlined.CheckCircle

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = bg,
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(18.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = fg
            )
        }
    }
}
