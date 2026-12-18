package app.streamsave.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.streamsave.data.DownloadStatus
import app.streamsave.data.HistoryEntry
import app.streamsave.parser.ResolverProvider
import app.streamsave.parser.ResolverState
import app.streamsave.parser.WebsiteHealth
import app.streamsave.ui.glass.GlassButtonStyle
import app.streamsave.ui.glass.GlassIcon
import app.streamsave.ui.glass.GlassIconBadge
import app.streamsave.ui.glass.GlassShapes
import app.streamsave.ui.glass.GlassText
import app.streamsave.ui.glass.GlassTypography
import app.streamsave.ui.glass.GroupedCard
import app.streamsave.ui.glass.InsetDivider
import app.streamsave.ui.glass.LiquidActionButton
import app.streamsave.ui.glass.LiquidActionState
import app.streamsave.ui.glass.LiquidBadge
import app.streamsave.ui.glass.LiquidButton
import app.streamsave.ui.glass.LiquidGlassEasings
import app.streamsave.ui.glass.LiquidPopoverMenu
import app.streamsave.ui.glass.LiquidProgressBar
import app.streamsave.ui.glass.LiquidSpinner
import app.streamsave.ui.glass.LiquidTextField
import app.streamsave.ui.glass.LocalGlassOverlayHost
import app.streamsave.ui.glass.LocalGlassPalette
import app.streamsave.ui.glass.PopoverMenuItem
import app.streamsave.ui.glass.smoothStep
import coil3.compose.AsyncImage
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

@Composable
fun HomeScreen(
    state: HomeState,
    transfer: HistoryEntry?,
    edit: (String) -> Unit,
    paste: () -> Unit,
    parse: () -> Unit,
    download: () -> Unit,
    cancel: (HistoryEntry) -> Unit,
    sessionSaved: Boolean,
    login: () -> Unit,
    resolver: ResolverState,
    selectResolver: (ResolverProvider) -> Unit,
    checkWebsite: () -> Unit,
    saveDirShortLabel: String,
    saveDirLabel: String,
    hasCustomSaveDir: Boolean,
) {
    val palette = LocalGlassPalette.current
    val overlayHost = LocalGlassOverlayHost.current
    var menuExpanded by remember { mutableStateOf(false) }
    var badgeBounds by remember { mutableStateOf(Rect.Zero) }

    val statusDotColor = when {
        resolver.checking -> palette.warning
        resolver.effective == ResolverProvider.YUANBAO -> if (sessionSaved) palette.primary else palette.warning
        resolver.health == WebsiteHealth.AVAILABLE -> palette.success
        else -> palette.onSurfaceTertiary
    }
    val statusLabel = resolverStatus(resolver)

    // True bilalgursen/liquid-glass GlassMenu (`opening: 'grow'` + `OVER_EDGE`) morphing directly out of the pill!
    LiquidPopoverMenu(
        expanded = menuExpanded,
        anchorBounds = badgeBounds,
        triggerLabel = statusLabel,
        triggerDotColor = statusDotColor,
        onDismiss = { menuExpanded = false },
        items = listOf(
            PopoverMenuItem(
                title = "下载网站解析",
                subtitle = "无需登录 · sph.miuistore.com",
                icon = Icons.Rounded.Language,
                selected = resolver.preferred == ResolverProvider.WEBSITE,
                onClick = { selectResolver(ResolverProvider.WEBSITE) },
            ),
            PopoverMenuItem(
                title = "腾讯元宝直连",
                subtitle = if (sessionSaved) "推荐 · 已保留网页会话" else "推荐 · 需登录腾讯官方网页",
                icon = Icons.Rounded.SmartToy,
                selected = resolver.preferred == ResolverProvider.YUANBAO,
                onClick = { selectResolver(ResolverProvider.YUANBAO) },
            ),
            PopoverMenuItem(
                title = "重新检测网站连通性",
                subtitle = if (resolver.checking) "检测中…" else "立即探测解析服务状态",
                icon = Icons.Rounded.Refresh,
                onClick = checkWebsite,
            ),
        ),
    )

    val cardEnter = fadeIn(tween(260, easing = LiquidGlassEasings.Reveal)) +
        scaleIn(spring(dampingRatio = 0.80f, stiffness = 360f), initialScale = 0.96f) +
        expandVertically(spring<IntSize>(dampingRatio = 0.84f, stiffness = 360f))
    val cardExit = fadeOut(tween(180, easing = LiquidGlassEasings.OutQuint)) +
        scaleOut(tween(180, easing = LiquidGlassEasings.OutQuint), targetScale = 0.97f) +
        shrinkVertically(tween(200, easing = LiquidGlassEasings.OutQuint))

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 24.dp, bottom = 136.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Editorial Apple Large Title Header + Interactive Channel Trigger Pill
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassText(
                text = "微信视频号下载",
                style = GlassTypography.largeTitle,
                color = palette.onBackground,
            )
            GlassText(
                text = "喜欢的视频，原画留在本地。",
                style = GlassTypography.subheadline,
                color = palette.onSurfaceSecondary,
            )
            val morphProgress = overlayHost?.popoverMorphProgress ?: 0f
            val triggerAlpha = (1f - smoothStep(0f, 0.04f, morphProgress)).coerceIn(0f, 1f)
            LiquidBadge(
                text = statusLabel,
                dotColor = statusDotColor,
                trailingIcon = Icons.Rounded.ExpandMore,
                trailingRotation = if (menuExpanded) 180f else 0f,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .graphicsLayer { alpha = triggerAlpha }
                    .border(0.6.dp, palette.cardBorder, GlassShapes.capsule)
                    .onGloballyPositioned { coords ->
                        badgeBounds = coords.boundsInRoot()
                    },
                onClick = { menuExpanded = !menuExpanded },
            )
        }

        // Primary Link Input Card
        GroupedCard(contentPadding = PaddingValues(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassIconBadge(
                    icon = Icons.Rounded.Link,
                    tint = palette.primary,
                    size = 36.dp,
                    iconSize = 20.dp,
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    GlassText(
                        text = "视频号链接",
                        style = GlassTypography.headline,
                        color = palette.onSurface,
                    )
                    GlassText(
                        text = "自动识别 weixin.qq.com/sph/ 分享地址",
                        style = GlassTypography.caption,
                        color = palette.onSurfaceSecondary,
                    )
                }
            }

            LiquidTextField(
                value = state.text,
                onValueChange = edit,
                placeholder = "粘贴视频号分享链接\nhttps://weixin.qq.com/sph/…",
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { parse() }),
                shakeTrigger = state.error,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LiquidButton(
                    text = "粘贴链接",
                    onClick = paste,
                    modifier = Modifier.weight(1f),
                    style = GlassButtonStyle.PRIMARY,
                    icon = Icons.Rounded.ContentPaste,
                    minHeight = 48.dp,
                )
                LiquidButton(
                    text = when {
                        state.loading -> "解析中…"
                        state.video != null -> "重新解析"
                        else -> "解析链接"
                    },
                    onClick = parse,
                    modifier = Modifier.weight(1f),
                    style = GlassButtonStyle.SECONDARY,
                    icon = if (state.loading) null else Icons.Rounded.AutoAwesome,
                    busy = state.loading,
                    enabled = !state.loading,
                    minHeight = 48.dp,
                )
            }
        }

        // Loading Card
        AnimatedVisibility(
            visible = state.loading,
            enter = cardEnter,
            exit = cardExit,
        ) {
            GroupedCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LiquidSpinner(color = palette.primary, size = 18.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        GlassText("正在获取视频信息", style = GlassTypography.headline, color = palette.onSurface)
                        GlassText("正在读取视频封面与下载地址", style = GlassTypography.footnote, color = palette.onSurfaceSecondary)
                    }
                }
                LiquidProgressBar(progress = null)
            }
        }

        // Error Card
        AnimatedVisibility(
            visible = state.error.isNotBlank(),
            enter = cardEnter,
            exit = cardExit,
        ) {
            GroupedCard(accentTint = palette.destructive) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GlassIconBadge(
                        icon = Icons.Rounded.ErrorOutline,
                        tint = palette.destructive,
                        size = 32.dp,
                        iconSize = 18.dp,
                    )
                    GlassText("暂时未能完成", style = GlassTypography.headline, color = palette.onSurface)
                }
                GlassText(
                    text = state.error,
                    style = GlassTypography.subheadline,
                    color = palette.onSurfaceSecondary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiquidButton(
                        text = "重试解析",
                        onClick = parse,
                        modifier = Modifier.weight(1f),
                        style = GlassButtonStyle.SECONDARY,
                        icon = Icons.Rounded.Refresh,
                        minHeight = 44.dp,
                    )
                    if (state.loginRequired) {
                        LiquidButton(
                            text = "登录腾讯元宝",
                            onClick = login,
                            modifier = Modifier.weight(1f),
                            style = GlassButtonStyle.PRIMARY,
                            icon = Icons.AutoMirrored.Rounded.Login,
                            minHeight = 44.dp,
                        )
                    }
                }
            }
        }

        // Resolved Video Preview Card
        AnimatedVisibility(
            visible = state.video != null,
            enter = cardEnter,
            exit = cardExit,
        ) {
            state.video?.let { video ->
                GroupedCard {
                    if (video.coverUrl.isNotBlank()) {
                        val coverBackdrop = rememberLayerBackdrop()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(208.dp)
                                .clip(GlassShapes.md)
                                .background(palette.inputFill)
                                .border(0.6.dp, palette.cardBorder, GlassShapes.md),
                        ) {
                            AsyncImage(
                                model = video.coverUrl,
                                contentDescription = "视频封面",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .layerBackdrop(coverBackdrop),
                                contentScale = ContentScale.Crop,
                            )
                            if (video.downloadable) {
                                LiquidBadge(
                                    text = "MP4 · $saveDirShortLabel",
                                    dotColor = palette.success,
                                    backdrop = coverBackdrop,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(10.dp),
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (video.author.isNotBlank()) {
                            GlassText(
                                text = video.author,
                                style = GlassTypography.caption,
                                color = palette.primary,
                            )
                        }
                        GlassText(
                            text = video.title,
                            style = GlassTypography.title2.copy(fontSize = 17.sp),
                            color = palette.onSurface,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (video.downloadable && video.coverUrl.isBlank()) {
                            Caption("MP4 视频 · 保存至 $saveDirShortLabel 目录")
                        }
                    }

                    if (video.notice.isNotBlank()) {
                        GlassText(
                            text = video.notice,
                            style = GlassTypography.footnote,
                            color = palette.onSurfaceSecondary,
                        )
                    }

                    if (video.needsLogin) {
                        LiquidButton(
                            text = "登录后获取下载地址",
                            onClick = login,
                            modifier = Modifier.fillMaxWidth(),
                            style = GlassButtonStyle.PRIMARY,
                            icon = Icons.AutoMirrored.Rounded.Login,
                            minHeight = 50.dp,
                        )
                    }

                    AnimatedVisibility(
                        visible = transfer != null,
                        enter = cardEnter,
                        exit = cardExit,
                    ) {
                        transfer?.let { row -> TransferProgress(row) { cancel(row) } }
                    }

                    if (transfer?.active != true && video.downloadable) {
                        val actionState = when {
                            state.busy -> LiquidActionState.PENDING
                            transfer?.status == DownloadStatus.COMPLETE -> LiquidActionState.SUCCESS
                            else -> LiquidActionState.IDLE
                        }
                        LiquidActionButton(
                            text = when {
                                state.busy -> "正在准备…"
                                transfer?.status == DownloadStatus.COMPLETE -> "再次下载"
                                else -> "下载视频"
                            },
                            state = actionState,
                            icon = Icons.Rounded.Download,
                            onClick = download,
                            style = GlassButtonStyle.PRIMARY,
                            enabled = !state.busy,
                            height = 50.dp,
                        )
                    }
                }
            }
        }

        // Calm, balanced quick-start guide when idle (gracefully collapses once video/loading/error appears)
        AnimatedVisibility(
            visible = state.video == null && !state.loading && state.error.isBlank(),
            enter = cardEnter,
            exit = cardExit,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                GroupedCard(contentPadding = PaddingValues(18.dp)) {
                    GlassText(
                        text = "快速使用",
                        style = GlassTypography.headline,
                        color = palette.onSurface,
                    )
                    GuideStepRow(
                        icon = Icons.Rounded.Share,
                        tint = palette.primary,
                        title = "复制或转发链接",
                        subtitle = "在微信视频号点转发复制链接，或直接分享到本应用",
                    )
                    InsetDivider(Modifier.padding(start = 44.dp))
                    GuideStepRow(
                        icon = Icons.Rounded.AutoAwesome,
                        tint = palette.warning,
                        title = "一键识别解析",
                        subtitle = "回到应用自动读取剪贴板，支持下载网站与元宝双通道",
                    )
                    InsetDivider(Modifier.padding(start = 44.dp))
                    GuideStepRow(
                        icon = Icons.Rounded.FolderOpen,
                        tint = palette.success,
                        title = "原画存至 $saveDirShortLabel 目录",
                        subtitle = if (hasCustomSaveDir) {
                            "当前自定义目录：$saveDirLabel"
                        } else {
                            "默认保存在安卓 Download 目录，可在设置中自定义"
                        },
                    )
                }

                AnimatedVisibility(
                    visible = resolver.effective == ResolverProvider.YUANBAO && !sessionSaved,
                    enter = fadeIn(tween(240, easing = LiquidGlassEasings.Reveal)) +
                        scaleIn(spring(0.82f, 360f), initialScale = 0.94f),
                    exit = fadeOut(tween(150, easing = LiquidGlassEasings.OutQuint)),
                ) {
                    GroupedCard(
                        accentTint = palette.primary,
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                GlassText("需要登录腾讯元宝", style = GlassTypography.bodyMedium, color = palette.onSurface)
                                GlassText("登录一次后即可直接解析视频号", style = GlassTypography.caption, color = palette.onSurfaceSecondary)
                            }
                            LiquidButton(
                                text = "登录腾讯元宝",
                                onClick = login,
                                style = GlassButtonStyle.PRIMARY,
                                icon = Icons.AutoMirrored.Rounded.Login,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                minHeight = 40.dp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideStepRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
) {
    val palette = LocalGlassPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GlassIconBadge(icon = icon, tint = tint, size = 32.dp, iconSize = 17.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            GlassText(title, style = GlassTypography.subheadlineMedium, color = palette.onSurface)
            GlassText(subtitle, style = GlassTypography.caption, color = palette.onSurfaceSecondary)
        }
    }
}
