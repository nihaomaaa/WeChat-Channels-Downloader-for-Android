package app.streamsave.ui

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.streamsave.data.DownloadStatus
import app.streamsave.data.HistoryEntry
import app.streamsave.parser.MediaKind
import app.streamsave.ui.glass.GlassButtonStyle
import app.streamsave.ui.glass.GlassIconBadge
import app.streamsave.ui.glass.GlassShapes
import app.streamsave.ui.glass.GlassText
import app.streamsave.ui.glass.GlassTypography
import app.streamsave.ui.glass.GroupedCard
import app.streamsave.ui.glass.LiquidAlertDialog
import app.streamsave.ui.glass.LiquidButton
import app.streamsave.ui.glass.LocalGlassPalette
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(rows: List<HistoryEntry>, model: MainViewModel) {
    val palette = LocalGlassPalette.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var deletion by remember { mutableStateOf<HistoryEntry?>(null) }
    var deleting by remember { mutableStateOf(false) }

    fun message(text: String) {
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    }

    fun open(row: HistoryEntry, share: Boolean) {
        scope.launch {
            if (!withContext(Dispatchers.IO) { model.graph.library.exists(row.uri) }) {
                message("视频已被移走或删除，可以重新下载")
                return@launch
            }
            val uri = Uri.parse(row.uri)
            val mime = if (row.video.mediaKind == MediaKind.AUDIO) "audio/mp4" else "video/mp4"
            val label = if (row.video.mediaKind == MediaKind.AUDIO) "音频" else "视频"
            val intent = if (share) {
                Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
            } else {
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
            }
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            intent.clipData = ClipData.newRawUri(label, uri)
            try {
                context.startActivity(if (share) Intent.createChooser(intent, "分享$label") else intent)
            } catch (_: android.content.ActivityNotFoundException) {
                message("未找到支持此操作的应用")
            } catch (_: SecurityException) {
                message("无法访问此视频，请重新下载")
            }
        }
    }

    val savedVideos = rows.count { it.status == DownloadStatus.COMPLETE && it.video.mediaKind == MediaKind.VIDEO }
    val savedAudios = rows.count { it.status == DownloadStatus.COMPLETE && it.video.mediaKind == MediaKind.AUDIO }
    val savedSummary = when {
        rows.isEmpty() -> ""
        savedVideos > 0 && savedAudios > 0 -> "已保存 $savedVideos 个视频 · $savedAudios 个音频"
        savedAudios > 0 -> "已保存 $savedAudios 个音频"
        else -> "已保存 $savedVideos 个视频"
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 136.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GlassText(
                    text = "下载历史",
                    style = GlassTypography.largeTitle,
                    color = palette.onBackground,
                )
                if (savedSummary.isNotBlank()) {
                    GlassText(
                        text = savedSummary,
                        style = GlassTypography.subheadline,
                        color = palette.onSurfaceSecondary,
                    )
                }
            }
        }

        if (rows.isEmpty()) {
            item {
                GroupedCard(
                    modifier = Modifier.padding(top = 6.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 38.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GlassIconBadge(
                            icon = Icons.Rounded.VideoLibrary,
                            tint = palette.primary,
                            size = 58.dp,
                            iconSize = 28.dp,
                        )
                        Spacer(Modifier.height(4.dp))
                        GlassText(
                            text = "还没有下载记录",
                            style = GlassTypography.title2,
                            color = palette.onSurface,
                        )
                        LiquidButton(
                            text = "去首页",
                            onClick = { model.navigate(0) },
                            modifier = Modifier.padding(top = 10.dp),
                            style = GlassButtonStyle.PRIMARY,
                            icon = Icons.Rounded.Home,
                            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp),
                            minHeight = 46.dp,
                        )
                    }
                }
            }
        }

        items(rows, key = { it.id }) { row ->
            GroupedCard(modifier = Modifier.animateItem()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = row.video.coverUrl,
                        contentDescription = null,
                        modifier = Modifier
                            .size(76.dp)
                            .clip(GlassShapes.sm)
                            .background(palette.inputFill)
                            .border(0.6.dp, palette.cardBorder, GlassShapes.sm),
                        contentScale = ContentScale.Crop,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        GlassText(
                            text = row.video.title,
                            style = GlassTypography.bodyMedium,
                            color = palette.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val tagPrefix = when {
                            row.video.mediaKind == MediaKind.AUDIO -> "纯音频 M4A · "
                            row.video.qualityLabel.isNotBlank() -> "${row.video.qualityLabel} · "
                            else -> ""
                        }
                        GlassText(
                            text = tagPrefix + SimpleDateFormat("MM月dd日 HH:mm", Locale.CHINA).format(Date(row.created)) +
                                " · " + sizeText(row.bytes),
                            style = GlassTypography.caption,
                            color = palette.onSurfaceSecondary,
                        )
                    }
                }

                TransferProgress(row) { model.cancel(row) }

                if (!row.active) {
                    if (row.status == DownloadStatus.COMPLETE) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            LiquidButton(
                                text = "播放",
                                onClick = { open(row, false) },
                                modifier = Modifier.weight(1f),
                                style = GlassButtonStyle.PRIMARY,
                                icon = Icons.Rounded.PlayArrow,
                                minHeight = 42.dp,
                            )
                            LiquidButton(
                                text = "分享",
                                onClick = { open(row, true) },
                                modifier = Modifier.weight(1f),
                                style = GlassButtonStyle.SECONDARY,
                                icon = Icons.Rounded.Share,
                                minHeight = 42.dp,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LiquidButton(
                            text = if (row.status == DownloadStatus.COMPLETE) "重新下载" else "继续 / 重试",
                            onClick = {
                                if (row.status == DownloadStatus.COMPLETE) {
                                    model.receive(row.video.sourceUrl)
                                } else {
                                    model.retry(row)
                                }
                            },
                            modifier = Modifier.weight(1f),
                            style = GlassButtonStyle.SECONDARY,
                            icon = Icons.Rounded.Refresh,
                            minHeight = 42.dp,
                        )
                        LiquidButton(
                            text = "删除",
                            onClick = { deletion = row },
                            modifier = Modifier.weight(1f),
                            style = GlassButtonStyle.SECONDARY,
                            icon = Icons.Rounded.DeleteOutline,
                            minHeight = 42.dp,
                        )
                    }
                }
            }
        }
    }

    deletion?.let { row ->
        LiquidAlertDialog(
            onDismissRequest = { if (!deleting) deletion = null },
            title = "删除这条记录？",
            message = "仅移除记录会保留本地视频文件。删除视频后将无法从本机恢复。",
        ) {
            fun remove(file: Boolean) {
                if (deleting) return
                deleting = true
                scope.launch {
                    try {
                        model.delete(row, file)
                        deletion = null
                    } catch (_: Exception) {
                        message("删除未完成，系统可能已变更文件访问权限")
                    } finally {
                        deleting = false
                    }
                }
            }

            LiquidButton(
                text = "仅移除记录",
                onClick = { remove(false) },
                modifier = Modifier.fillMaxWidth(),
                style = GlassButtonStyle.PRIMARY,
                enabled = !deleting,
                minHeight = 48.dp,
            )
            if (row.uri.isNotBlank()) {
                LiquidButton(
                    text = "删除视频与记录",
                    onClick = { remove(true) },
                    modifier = Modifier.fillMaxWidth(),
                    style = GlassButtonStyle.ALERT_DESTRUCTIVE,
                    enabled = !deleting,
                    minHeight = 48.dp,
                )
            }
            LiquidButton(
                text = "取消",
                onClick = { if (!deleting) deletion = null },
                modifier = Modifier.fillMaxWidth(),
                style = GlassButtonStyle.SECONDARY,
                enabled = !deleting,
                minHeight = 48.dp,
            )
        }
    }
}
