package app.streamsave.ui.glass

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.streamsave.data.Settings
import app.streamsave.parser.ResolverProvider
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Liquid Glass 3-step onboarding modal built directly on the bilalgursen/liquid-glass optical lens
 * & spring physics system (`GlassDialog` enter/exit + concentric 38dp geometry + spring step slides):
 *   Step 0: Recommend prioritizing Tencent Yuanbao channel (with 1-tap switch + login)
 *   Step 1: 3-step quick-start flow for saving WeChat Channels videos
 *   Step 2: Default Android Download directory + 1-tap custom folder picker
 */
@Composable
fun LiquidOnboardingOverlay(
    visible: Boolean,
    settings: Settings,
    sessionSaved: Boolean,
    backdrop: Backdrop = LocalPageBackdrop.current,
    onUseYuanbaoAndLogin: () -> Unit,
    onPickDirectory: () -> Unit,
    onResetDirectory: () -> Unit,
    onDismiss: () -> Unit,
) {
    var mounted by remember { mutableStateOf(visible) }
    var step by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(visible) {
        if (visible) {
            step = 0
            mounted = true
        }
    }

    if (!mounted) return

    val palette = LocalGlassPalette.current
    val glassMode = LocalLiquidGlassMode.current
    val isLight = !palette.dark
    val haptic = LocalHapticFeedback.current

    val scaleAnim = remember { Animatable(0.92f) }
    val alphaAnim = remember { Animatable(0f) }
    val dimAnim = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (visible) {
            val scaleJob = launch {
                scaleAnim.animateTo(1f, SpringConfig.DialogEnter.toComposeSpring(0.0005f))
            }
            val alphaJob = launch {
                alphaAnim.animateTo(1f, tween(durationMillis = 200, easing = EaseOut))
            }
            val dimJob = launch {
                dimAnim.animateTo(1f, tween(durationMillis = 200, easing = EaseOut))
            }
            scaleJob.join()
            alphaJob.join()
            dimJob.join()
        } else {
            val exitSpec = tween<Float>(durationMillis = 150, easing = LiquidGlassEasings.OutQuint)
            val scaleJob = launch { scaleAnim.animateTo(0.97f, exitSpec) }
            val alphaJob = launch { alphaAnim.animateTo(0f, exitSpec) }
            val dimJob = launch { dimAnim.animateTo(0f, exitSpec) }
            scaleJob.join()
            alphaJob.join()
            dimJob.join()
            mounted = false
        }
    }

    BackHandler(enabled = visible) {
        if (step > 0) step-- else onDismiss()
    }

    val currentAlpha = alphaAnim.value.coerceIn(0f, 1f)
    val currentDim = dimAnim.value.coerceIn(0f, 1f)
    val currentScale = scaleAnim.value

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.scrim.copy(alpha = palette.scrim.alpha * currentDim))
            .clickable(
                enabled = visible,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .padding(horizontal = 20.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        val onboardingCardMod = if (glassMode == app.streamsave.data.LiquidGlassMode.NONE) {
            Modifier
                .widthIn(max = 368.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = currentScale
                    scaleY = currentScale
                    alpha = currentAlpha
                    transformOrigin = TransformOrigin.Center
                }
                .clip(GlassShapes.alert)
                .background(palette.card)
                .border(0.75.dp, palette.cardBorder, GlassShapes.alert)
        } else {
            val isUltra = glassMode == app.streamsave.data.LiquidGlassMode.ULTRA
            Modifier
                .widthIn(max = 368.dp)
                .fillMaxWidth()
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { GlassShapes.alert },
                    effects = {
                        if (isUltra) {
                            colorControls(
                                brightness = if (isLight) 0.16f else 0f,
                                saturation = 1.5f,
                            )
                        }
                        blur((if (isLight) (if (isUltra) 16f else 12f) else (if (isUltra) 10f else 8f)).dp.toPx())
                        lens((if (isUltra) 20f else 12f).dp.toPx(), (if (isUltra) 40f else 24f).dp.toPx(), depthEffect = isUltra)
                    },
                    highlight = { Highlight.Plain },
                    shadow = {
                        Shadow(
                            radius = 32.dp,
                            offset = DpOffset(0.dp, 14.dp),
                            color = Color.Black,
                            alpha = (if (isLight) 0.16f else 0.50f) * currentAlpha,
                        )
                    },
                    layerBlock = {
                        scaleX = currentScale
                        scaleY = currentScale
                        alpha = currentAlpha
                        transformOrigin = TransformOrigin.Center
                    },
                    onDrawSurface = { drawRect(palette.modalSurface) },
                )
        }
        Column(
            modifier = onboardingCardMod
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(top = 20.dp, bottom = 14.dp),
        ) {
            // Top bar: Animated Liquid Glass capsule step indicator + Skip pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(3) { idx ->
                        val active = idx == step
                        val dotWidth by animateDpAsState(
                            targetValue = if (active) 22.dp else 7.dp,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                            label = "onboarding_dot_w_$idx",
                        )
                        val dotColor by animateColorAsState(
                            targetValue = if (active) palette.primary else palette.onSurfaceTertiary.copy(alpha = 0.42f),
                            animationSpec = tween(220, easing = LiquidGlassEasings.OutQuint),
                            label = "onboarding_dot_c_$idx",
                        )
                        Box(
                            modifier = Modifier
                                .width(dotWidth)
                                .height(7.dp)
                                .clip(GlassShapes.capsule)
                                .background(dotColor)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    step = idx
                                },
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .testTag("onboarding_skip")
                        .tactilePress(pressedScale = 0.94f)
                        .clip(GlassShapes.capsule)
                        .background(palette.secondaryFill.copy(alpha = if (palette.dark) 0.72f else 0.85f))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismiss()
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    GlassText(
                        text = "跳过",
                        style = GlassTypography.caption,
                        color = palette.onSurfaceSecondary,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Directional spring-animated step content
            AnimatedContent(
                targetState = step,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .verticalScroll(rememberScrollState()),
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    val slideSpec = spring<IntOffset>(dampingRatio = 0.86f, stiffness = 360f)
                    val scaleSpec = spring<Float>(dampingRatio = 0.86f, stiffness = 360f)
                    val enter = slideInHorizontally(slideSpec) { (it * 0.16f * dir).roundToInt() } +
                        scaleIn(scaleSpec, initialScale = 0.96f) +
                        fadeIn(tween(220, easing = LiquidGlassEasings.OutQuint))
                    val exit = slideOutHorizontally(slideSpec) { (-it * 0.12f * dir).roundToInt() } +
                        scaleOut(scaleSpec, targetScale = 0.96f) +
                        fadeOut(tween(150, easing = LiquidGlassEasings.OutQuint))
                    enter togetherWith exit
                },
                label = "onboarding_step",
            ) { currentStep ->
                when (currentStep) {
                    0 -> OnboardingYuanbaoStep(
                        usingYuanbao = settings.resolver == ResolverProvider.YUANBAO,
                        sessionSaved = sessionSaved,
                        onUseYuanbaoAndLogin = onUseYuanbaoAndLogin,
                    )
                    1 -> OnboardingQuickStartStep()
                    else -> OnboardingDirectoryStep(
                        settings = settings,
                        onPickDirectory = onPickDirectory,
                        onResetDirectory = onResetDirectory,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // Bottom concentric action bar (14dp padding matching 38dp outer corner radius)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (step > 0) {
                    LiquidButton(
                        text = "上一步",
                        onClick = { step-- },
                        modifier = Modifier.weight(0.85f),
                        style = GlassButtonStyle.SECONDARY,
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        minHeight = 48.dp,
                    )
                }
                if (step < 2) {
                    val yuanbaoReady = settings.resolver == ResolverProvider.YUANBAO && sessionSaved
                    LiquidButton(
                        text = "下一步",
                        onClick = { step++ },
                        modifier = Modifier
                            .weight(1.15f)
                            .testTag("onboarding_next"),
                        style = if (step == 0 && !yuanbaoReady) GlassButtonStyle.SECONDARY else GlassButtonStyle.PRIMARY,
                        icon = Icons.AutoMirrored.Rounded.ArrowForward,
                        minHeight = 48.dp,
                    )
                } else {
                    LiquidButton(
                        text = "开始使用",
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1.15f)
                            .testTag("onboarding_finish"),
                        style = GlassButtonStyle.PRIMARY,
                        icon = Icons.Rounded.Check,
                        minHeight = 48.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingYuanbaoStep(
    usingYuanbao: Boolean,
    sessionSaved: Boolean,
    onUseYuanbaoAndLogin: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val yuanbaoReady = usingYuanbao && sessionSaved

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlassIconBadge(
                icon = Icons.Rounded.SmartToy,
                tint = palette.primary,
                size = 48.dp,
                iconSize = 25.dp,
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LiquidBadge(
                    text = "强烈推荐",
                    dotColor = palette.primary,
                )
                GlassText(
                    text = "建议优先使用腾讯元宝",
                    style = GlassTypography.title2,
                    color = palette.onSurface,
                )
            }
        }

        GlassText(
            text = "免登录解析网站偶尔会拥堵或维护，优先选用「腾讯元宝」通道直连更稳、速度更快。只需在内置官方页面登录一次，账号信息仅留在本机。",
            style = GlassTypography.subheadline,
            color = palette.onSurfaceSecondary,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(GlassShapes.md)
                .background(palette.inputFill.copy(alpha = if (palette.dark) 0.78f else 0.88f))
                .border(0.6.dp, palette.cardBorder, GlassShapes.md)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassIcon(
                    imageVector = if (yuanbaoReady) Icons.Rounded.CheckCircle else Icons.Rounded.SmartToy,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = if (yuanbaoReady) palette.success else palette.primary,
                )
                GlassText(
                    text = when {
                        yuanbaoReady -> "已启用腾讯元宝通道，随时可以解析"
                        sessionSaved -> "已登录元宝，点击下方切换为默认优先"
                        else -> "一键切换为元宝优先并打开官方登录页"
                    },
                    style = GlassTypography.footnote,
                    color = palette.onSurface,
                )
            }
            if (!yuanbaoReady) {
                LiquidButton(
                    text = if (sessionSaved) "切换为优先使用元宝" else "切换为元宝并去登录",
                    onClick = onUseYuanbaoAndLogin,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onboarding_yuanbao_cta"),
                    style = GlassButtonStyle.PRIMARY,
                    icon = if (sessionSaved) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.Login,
                    minHeight = 44.dp,
                )
            }
        }
    }
}

@Composable
private fun OnboardingQuickStartStep() {
    val palette = LocalGlassPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlassIconBadge(
                icon = Icons.Rounded.AutoAwesome,
                tint = palette.warning,
                size = 48.dp,
                iconSize = 25.dp,
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LiquidBadge(
                    text = "快速上手",
                    dotColor = palette.warning,
                )
                GlassText(
                    text = "三步保存原画视频号",
                    style = GlassTypography.title2,
                    color = palette.onSurface,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(GlassShapes.md)
                .background(palette.inputFill.copy(alpha = if (palette.dark) 0.78f else 0.88f))
                .border(0.6.dp, palette.cardBorder, GlassShapes.md)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            OnboardingMiniRow(
                icon = Icons.Rounded.Share,
                tint = palette.primary,
                title = "1. 复制或转发链接",
                subtitle = "在微信视频号点「转发」→「复制链接」，或直接分享到本应用",
            )
            InsetDivider(Modifier.padding(start = 42.dp))
            OnboardingMiniRow(
                icon = Icons.Rounded.AutoAwesome,
                tint = palette.warning,
                title = "2. 回应用自动识别",
                subtitle = "回到首页自动读取剪贴板，点「解析链接」获取原画地址",
            )
            InsetDivider(Modifier.padding(start = 42.dp))
            OnboardingMiniRow(
                icon = Icons.Rounded.VideoLibrary,
                tint = palette.success,
                title = "3. 历史记录随时管理",
                subtitle = "下好的 MP4 可在「历史」页直接播放、分享、重试或删除",
            )
        }
    }
}

@Composable
private fun OnboardingDirectoryStep(
    settings: Settings,
    onPickDirectory: () -> Unit,
    onResetDirectory: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlassIconBadge(
                icon = Icons.Rounded.FolderOpen,
                tint = palette.success,
                size = 48.dp,
                iconSize = 25.dp,
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LiquidBadge(
                    text = "保存位置",
                    dotColor = palette.success,
                )
                GlassText(
                    text = "默认存在 Download 目录",
                    style = GlassTypography.title2,
                    color = palette.onSurface,
                )
            }
        }

        GlassText(
            text = "下载的视频默认保存在安卓系统的 Download 目录（和浏览器下载文件同一个文件夹），打开文件管理器就能找到；你也可以随时自定义保存位置。",
            style = GlassTypography.subheadline,
            color = palette.onSurfaceSecondary,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(GlassShapes.md)
                .background(palette.inputFill.copy(alpha = if (palette.dark) 0.78f else 0.88f))
                .border(0.6.dp, palette.cardBorder, GlassShapes.md)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                GlassText(
                    text = "当前保存目录",
                    style = GlassTypography.caption,
                    color = palette.onSurfaceSecondary,
                )
                GlassText(
                    text = settings.downloadDirLabel,
                    style = GlassTypography.bodyMedium,
                    color = palette.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LiquidButton(
                    text = "自定义保存目录",
                    onClick = onPickDirectory,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("onboarding_pick_dir"),
                    style = GlassButtonStyle.SECONDARY,
                    icon = Icons.Rounded.CreateNewFolder,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    minHeight = 42.dp,
                )
                if (settings.hasCustomDownloadDir) {
                    LiquidButton(
                        text = "恢复默认",
                        onClick = onResetDirectory,
                        style = GlassButtonStyle.SECONDARY,
                        icon = Icons.Rounded.RestartAlt,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        minHeight = 42.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingMiniRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
) {
    val palette = LocalGlassPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        GlassIconBadge(icon = icon, tint = tint, size = 32.dp, iconSize = 17.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            GlassText(title, style = GlassTypography.subheadlineMedium, color = palette.onSurface)
            GlassText(subtitle, style = GlassTypography.caption, color = palette.onSurfaceSecondary)
        }
    }
}
