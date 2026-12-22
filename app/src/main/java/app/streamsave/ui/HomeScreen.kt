package app.streamsave.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.streamsave.data.DownloadStatus
import app.streamsave.data.HistoryEntry
import app.streamsave.parser.MediaKind
import app.streamsave.parser.ResolverProvider
import app.streamsave.parser.ResolverState
import app.streamsave.parser.VideoOption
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
import app.streamsave.ui.glass.LiquidSegmentedControl
import app.streamsave.ui.glass.LiquidSpinner
import app.streamsave.ui.glass.LiquidTextField
import app.streamsave.ui.glass.LocalGlassOverlayHost
import app.streamsave.ui.glass.LocalGlassPalette
import app.streamsave.ui.glass.PopoverMenuItem
import app.streamsave.ui.glass.smoothStep
import app.streamsave.ui.glass.tactilePress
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
    selectMediaKind: (MediaKind) -> Unit,
    selectVideoOption: (String) -> Unit,
    saveCover: () -> Unit,
    sessionSaved: Boolean,
    login: () -> Unit,
    resolver: ResolverState,
    selectResolver: (ResolverProvider) -> Unit,
    checkWebsite: () -> Unit,
    saveDirShortLabel: String,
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
                GlassText(
                    text = "视频号链接",
                    style = GlassTypography.headline,
                    color = palette.onSurface,
                )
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
                    GlassText("正在解析视频与可用画质", style = GlassTypography.headline, color = palette.onSurface)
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

        // Resolved Video Preview Card (with Liquid Glass Quality Selector, Audio-Only & Cover Save!)
        AnimatedVisibility(
            visible = state.video != null,
            enter = cardEnter,
            exit = cardExit,
        ) {
            state.video?.let { video ->
                val videoOptions = video.effectiveVideoOptions
                val audioOption = video.effectiveAudioOption
                val activeOpt = state.activeOption

                GroupedCard(contentPadding = PaddingValues(18.dp)) {
                    if (video.coverUrl.isNotBlank()) {
                        val coverBackdrop = rememberLayerBackdrop()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(204.dp)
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
                            if (video.downloadable && activeOpt != null) {
                                val badgeText = buildString {
                                    append(if (activeOpt.kind == MediaKind.AUDIO) "M4A · 纯音频" else "MP4 · ${activeOpt.label}")
                                    if (activeOpt.sizeBytes > 0) append(" · ${sizeText(activeOpt.sizeBytes)}")
                                }
                                LiquidBadge(
                                    text = badgeText,
                                    dotColor = if (activeOpt.kind == MediaKind.AUDIO) palette.primary else palette.success,
                                    backdrop = coverBackdrop,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(10.dp),
                                )
                            }
                            // Floating Liquid Glass "Save Cover" pill refracting over the cover image
                            LiquidBadge(
                                text = if (state.savingCover) "保存封面中…" else "保存封面",
                                dotColor = palette.warning,
                                trailingIcon = Icons.Rounded.Image,
                                backdrop = coverBackdrop,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(10.dp)
                                    .testTag("save_cover_pill"),
                                onClick = if (state.savingCover) null else saveCover,
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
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
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (video.downloadable) {
                            val cleanSource = video.notice
                                .lineSequence()
                                .firstOrNull { it.isNotBlank() }
                                ?.removePrefix("解析方式：")
                                .orEmpty()
                            GlassText(
                                text = "保存至 $saveDirShortLabel 目录" +
                                    if (cleanSource.isNotBlank()) " · $cleanSource" else "",
                                style = GlassTypography.caption,
                                color = palette.onSurfaceSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (video.needsLogin) {
                        if (video.notice.isNotBlank()) {
                            GlassText(
                                text = video.notice,
                                style = GlassTypography.footnote,
                                color = palette.onSurfaceSecondary,
                            )
                        }
                        LiquidButton(
                            text = "登录后获取下载地址",
                            onClick = login,
                            modifier = Modifier.fillMaxWidth(),
                            style = GlassButtonStyle.PRIMARY,
                            icon = Icons.AutoMirrored.Rounded.Login,
                            minHeight = 50.dp,
                        )
                    }

                    // Quality & Audio-Only Selection Area (Pure Liquid Glass!)
                    if (video.downloadable) {
                        InsetDivider()

                        LiquidSegmentedControl(
                            options = listOf("下载视频", "仅下载音频"),
                            selectedIndex = if (state.selectedKind == MediaKind.VIDEO) 0 else 1,
                            onSelect = { idx ->
                                selectMediaKind(if (idx == 0) MediaKind.VIDEO else MediaKind.AUDIO)
                            },
                            modifier = Modifier.testTag("media_kind_segment"),
                        )

                        AnimatedContent(
                            targetState = state.selectedKind,
                            transitionSpec = {
                                (fadeIn(tween(200, easing = LiquidGlassEasings.OutQuint)) +
                                    scaleIn(spring(0.86f, 380f), initialScale = 0.97f)) togetherWith
                                    fadeOut(tween(130, easing = LiquidGlassEasings.OutQuint))
                            },
                            label = "media_kind_panel",
                        ) { kind ->
                            if (kind == MediaKind.VIDEO) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            GlassIcon(
                                                imageVector = Icons.Rounded.HighQuality,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = palette.primary,
                                            )
                                            GlassText(
                                                text = "选择画质",
                                                style = GlassTypography.subheadlineMedium,
                                                color = palette.onSurface,
                                            )
                                        }
                                        GlassText(
                                            text = if (videoOptions.size > 1) "共 ${videoOptions.size} 档 · 默认原画" else "已匹配最高原画",
                                            style = GlassTypography.caption,
                                            color = palette.onSurfaceSecondary,
                                        )
                                    }

                                    // Balanced 2-column Apple grid of Liquid Glass quality tiles
                                    val selectedId = activeOpt?.id ?: videoOptions.firstOrNull()?.id.orEmpty()
                                    val rows = videoOptions.chunked(2)
                                    Column(
                                        modifier = Modifier.testTag("quality_grid"),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        rows.forEach { pair ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                pair.forEach { opt ->
                                                    val isBest = opt.id == videoOptions.firstOrNull()?.id
                                                    QualityOptionTile(
                                                        option = opt,
                                                        selected = opt.id == selectedId,
                                                        recommended = isBest,
                                                        onClick = { selectVideoOption(opt.id) },
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                }
                                                if (pair.size == 1) {
                                                    Spacer(Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                // Audio-Only Mode Card
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(GlassShapes.md)
                                        .background(palette.inputFill)
                                        .border(0.6.dp, palette.cardBorder, GlassShapes.md)
                                        .padding(14.dp)
                                        .testTag("audio_mode_card"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    GlassIconBadge(
                                        icon = Icons.Rounded.MusicNote,
                                        tint = palette.primary,
                                        size = 38.dp,
                                        iconSize = 20.dp,
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        GlassText(
                                            text = "原音质纯音频（M4A）",
                                            style = GlassTypography.bodyMedium,
                                            color = palette.onSurface,
                                        )
                                        GlassText(
                                            text = if (audioOption != null && !audioOption.requiresAudioExtract && audioOption.sizeBytes > 0) {
                                                "约 ${sizeText(audioOption.sizeBytes)}"
                                            } else {
                                                "M4A 无损音轨"
                                            },
                                            style = GlassTypography.caption,
                                            color = palette.onSurfaceSecondary,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = transfer != null,
                        enter = cardEnter,
                        exit = cardExit,
                    ) {
                        transfer?.let { row -> TransferProgress(row) { cancel(row) } }
                    }

                    if (transfer?.active != true && video.downloadable && activeOpt != null) {
                        val actionState = when {
                            state.busy -> LiquidActionState.PENDING
                            transfer?.status == DownloadStatus.COMPLETE -> LiquidActionState.SUCCESS
                            else -> LiquidActionState.IDLE
                        }
                        val sizeSuffix = if (activeOpt.sizeBytes > 0) " · ${sizeText(activeOpt.sizeBytes)}" else ""
                        val actionLabel = when {
                            state.busy -> "正在准备…"
                            transfer?.status == DownloadStatus.COMPLETE -> "再次下载"
                            activeOpt.kind == MediaKind.AUDIO -> "下载纯音频 (M4A)$sizeSuffix"
                            else -> "下载${activeOpt.label}视频$sizeSuffix"
                        }
                        LiquidActionButton(
                            text = actionLabel,
                            state = actionState,
                            icon = if (activeOpt.kind == MediaKind.AUDIO) Icons.Rounded.MusicNote else Icons.Rounded.Download,
                            onClick = download,
                            style = GlassButtonStyle.PRIMARY,
                            enabled = !state.busy,
                            height = 50.dp,
                        )
                    }
                }
            }
        }

        // Show compact Yuanbao login prompt only when Yuanbao is selected and not yet signed in
        AnimatedVisibility(
            visible = state.video == null && !state.loading && state.error.isBlank() &&
                resolver.effective == ResolverProvider.YUANBAO && !sessionSaved,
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
                    GlassText(
                        text = "需要登录腾讯元宝",
                        modifier = Modifier.weight(1f),
                        style = GlassTypography.bodyMedium,
                        color = palette.onSurface,
                    )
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

@Composable
private fun QualityOptionTile(
    option: VideoOption,
    selected: Boolean,
    recommended: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current
    val bgColor by animateColorAsState(
        targetValue = if (selected) {
            palette.primary.copy(alpha = if (palette.dark) 0.18f else 0.10f)
        } else {
            palette.inputFill
        },
        animationSpec = tween(200, easing = LiquidGlassEasings.OutQuint),
        label = "quality_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) palette.primary.copy(alpha = 0.72f) else palette.cardBorder,
        animationSpec = tween(200, easing = LiquidGlassEasings.OutQuint),
        label = "quality_border",
    )

    Column(
        modifier = modifier
            .tactilePress(pressedScale = 0.965f)
            .clip(GlassShapes.md)
            .background(bgColor)
            .border(if (selected) 1.2.dp else 0.6.dp, borderColor, GlassShapes.md)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                GlassText(
                    text = option.label,
                    style = GlassTypography.bodyMedium,
                    color = if (selected) palette.primary else palette.onSurface,
                    maxLines = 1,
                )
                if (recommended) {
                    Box(
                        modifier = Modifier
                            .clip(GlassShapes.capsule)
                            .background(palette.primary.copy(alpha = if (palette.dark) 0.28f else 0.14f))
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    ) {
                        GlassText(
                            text = "推荐",
                            style = GlassTypography.tabLabel.copy(fontSize = 10.sp),
                            color = palette.primary,
                        )
                    }
                }
            }
            if (selected) {
                GlassIcon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = palette.primary,
                )
            }
        }
        val metaText = buildList {
            if (option.sizeBytes > 0) add(sizeText(option.sizeBytes))
            if (option.detail.isNotBlank()) add(option.detail)
        }.joinToString(" · ").ifBlank { "可下载" }
        GlassText(
            text = metaText,
            style = GlassTypography.caption,
            color = palette.onSurfaceSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
