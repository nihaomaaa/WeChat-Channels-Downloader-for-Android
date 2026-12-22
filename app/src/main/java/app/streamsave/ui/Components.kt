package app.streamsave.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.streamsave.data.DownloadStatus
import app.streamsave.data.HistoryEntry
import app.streamsave.ui.glass.GlassButtonStyle
import app.streamsave.ui.glass.GlassText
import app.streamsave.ui.glass.GlassTypography
import app.streamsave.ui.glass.GroupedCard
import app.streamsave.ui.glass.LiquidButton
import app.streamsave.ui.glass.LiquidProgressBar
import app.streamsave.ui.glass.LocalGlassPalette
import java.util.Locale

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    GroupedCard(modifier = modifier, content = content)
}

@Composable
fun PrimaryAction(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    LiquidButton(
        text = text,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        style = GlassButtonStyle.PRIMARY,
        enabled = enabled,
        minHeight = 50.dp,
    )
}

@Composable
fun SecondaryAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    LiquidButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        style = GlassButtonStyle.SECONDARY,
        enabled = enabled,
        minHeight = 46.dp,
    )
}

@Composable
fun Caption(text: String, modifier: Modifier = Modifier) {
    GlassText(
        text = text,
        modifier = modifier,
        style = GlassTypography.footnote,
        color = LocalGlassPalette.current.onSurfaceSecondary,
    )
}

fun sizeText(bytes: Long): String = when {
    bytes < 0 -> "大小未知"
    bytes >= 1024L * 1024 * 1024 -> String.format(Locale.CHINA, "%.2f GB", bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024 * 1024 -> String.format(Locale.CHINA, "%.1f MB", bytes / (1024.0 * 1024))
    else -> "${bytes / 1024} KB"
}

fun statusText(row: HistoryEntry) = when (row.status) {
    DownloadStatus.QUEUED -> "等待网络 · 准备下载"
    DownloadStatus.DOWNLOADING -> if (row.total > 0) "下载中 · ${row.bytes * 100 / row.total}%" else "下载中 · ${sizeText(row.bytes)}"
    DownloadStatus.SAVING -> if (row.video.mediaKind == app.streamsave.parser.MediaKind.AUDIO) "正在提取并保存音频" else "正在保存文件"
    DownloadStatus.COMPLETE -> if (row.video.mediaKind == app.streamsave.parser.MediaKind.AUDIO) "音频已保存" else "视频已保存"
    DownloadStatus.PAUSED -> "下载已暂停"
    DownloadStatus.FAILED -> "下载未完成"
    DownloadStatus.CANCELLED -> "已取消"
}

@Composable
fun TransferProgress(row: HistoryEntry, cancel: () -> Unit) {
    val palette = LocalGlassPalette.current
    val statusColor = when (row.status) {
        DownloadStatus.COMPLETE -> palette.success
        DownloadStatus.FAILED -> palette.destructive
        DownloadStatus.DOWNLOADING, DownloadStatus.SAVING, DownloadStatus.QUEUED -> palette.primary
        else -> palette.onSurfaceSecondary
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassText(
                text = statusText(row),
                style = GlassTypography.subheadlineMedium,
                color = statusColor,
            )
            if (row.total > 0) {
                GlassText(
                    text = "${sizeText(row.bytes)} / ${sizeText(row.total)}",
                    style = GlassTypography.caption,
                    color = palette.onSurfaceSecondary,
                )
            }
        }
        if (row.active) {
            val fraction = if (row.total > 0 && row.status == DownloadStatus.DOWNLOADING) {
                (row.bytes.toFloat() / row.total).coerceIn(0f, 1f)
            } else {
                null
            }
            LiquidProgressBar(progress = fraction)
            LiquidButton(
                text = "取消下载",
                onClick = cancel,
                modifier = Modifier.fillMaxWidth(),
                style = GlassButtonStyle.SECONDARY,
                icon = Icons.Rounded.Close,
                minHeight = 42.dp,
            )
        }
        if (row.error.isNotBlank()) {
            GlassText(
                text = row.error,
                style = GlassTypography.footnote,
                color = palette.destructive,
            )
        }
    }
}
