package app.streamsave.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Download
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.streamsave.BuildConfig
import app.streamsave.data.TabAnimationMode
import app.streamsave.parser.ResolverProvider
import app.streamsave.ui.glass.GlassButtonStyle
import app.streamsave.ui.glass.GlassOverlayHostState
import app.streamsave.ui.glass.HctColorEngine
import app.streamsave.ui.glass.LiquidAlertDialog
import app.streamsave.ui.glass.LiquidButton
import app.streamsave.ui.glass.LiquidGlassEasings
import app.streamsave.ui.glass.LiquidGlassTheme
import app.streamsave.ui.glass.LiquidOnboardingOverlay
import app.streamsave.ui.glass.LiquidOverlayHost
import app.streamsave.ui.glass.LocalGlassPalette
import app.streamsave.ui.glass.SystemFontCatalog
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlin.math.roundToInt

@Composable
fun StreamSaveScreen(
    model: MainViewModel,
    paste: (Boolean) -> Unit,
    download: () -> Unit,
    login: () -> Unit,
    pickDirectory: () -> Unit,
) {
    val settings by model.settings.collectAsStateWithLifecycle()
    val home by model.home.collectAsStateWithLifecycle()
    val history by model.history.collectAsStateWithLifecycle()
    val page by model.page.collectAsStateWithLifecycle()
    val tencentSession by model.graph.tencentSession.state.collectAsStateWithLifecycle()
    val resolverState by model.resolverState.collectAsStateWithLifecycle()
    val showOnboarding by model.showOnboarding.collectAsStateWithLifecycle()
    val updateState by model.updateState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    fun openExternalUrl(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: android.content.ActivityNotFoundException) {
            Toast.makeText(context, "未安装浏览器", Toast.LENGTH_SHORT).show()
        } catch (_: SecurityException) {
            Toast.makeText(context, "系统暂不允许打开链接", Toast.LENGTH_SHORT).show()
        }
    }

    val dark = settings.theme == 2 || (settings.theme == 0 && isSystemInDarkTheme())
    val seedArgb = settings.primaryColor ?: remember(context, dark) {
        HctColorEngine.resolveSystemAccentArgb(context, dark)
    }
    val activeFontFamily = remember(settings.fontFamily) {
        SystemFontCatalog.resolveFontFamily(settings.fontFamily)
    }

    val baseDensity = LocalDensity.current
    val systemFontScale = baseDensity.fontScale
    val effectiveFontScale = if (settings.customTextScaleEnabled) settings.textScale else systemFontScale

    val view = LocalView.current
    SideEffect {
        (view.context as? Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    var settingsInSubpage by remember { mutableStateOf(false) }
    val showBottomBar = !(page == 2 && settingsInSubpage)

    val pageBackdrop = rememberLayerBackdrop()
    val overlayHost = remember { GlassOverlayHostState() }

    CompositionLocalProvider(
        LocalDensity provides Density(baseDensity.density, fontScale = effectiveFontScale),
    ) {
        LiquidGlassTheme(
            dark = dark,
            pureBlack = settings.pureBlack,
            seedColorArgb = seedArgb,
            colorStyle = settings.colorStyle,
            glassMode = settings.glassMode,
            filledListIcons = settings.filledListIcons,
            fontFamily = activeFontFamily,
            pageBackdrop = pageBackdrop,
            overlayHost = overlayHost,
        ) {
            val palette = LocalGlassPalette.current
            BackHandler(page != 0 && !settingsInSubpage && !overlayHost.hasActiveOverlay && !showOnboarding) {
                model.navigate(0)
            }

            Box(Modifier.fillMaxSize().background(palette.background)) {
                // 1. Page content captured into `pageBackdrop` with user-selected TabAnimationMode (滑动 / 淡入)
                Box(
                    Modifier
                        .fillMaxSize()
                        .layerBackdrop(pageBackdrop)
                        .background(palette.background),
                ) {
                    AnimatedContent(
                        targetState = page,
                        transitionSpec = {
                            if (settings.tabAnimation == TabAnimationMode.SLIDE) {
                                val dir = if (targetState > initialState) 1 else -1
                                val slideSpring = spring<IntOffset>(dampingRatio = 0.88f, stiffness = 360f)
                                val scaleSpring = spring<Float>(dampingRatio = 0.88f, stiffness = 360f)
                                val enter = slideInHorizontally(slideSpring) { (it * 0.14f * dir).roundToInt() } +
                                    scaleIn(scaleSpring, initialScale = 0.985f) +
                                    fadeIn(tween(240, easing = LiquidGlassEasings.OutQuint))
                                val exit = slideOutHorizontally(slideSpring) { (-it * 0.10f * dir).roundToInt() } +
                                    scaleOut(scaleSpring, targetScale = 0.985f) +
                                    fadeOut(tween(160, easing = LiquidGlassEasings.OutQuint))
                                enter togetherWith exit
                            } else {
                                fadeIn(tween(220, easing = LiquidGlassEasings.OutQuint)) togetherWith
                                    fadeOut(tween(150, easing = LiquidGlassEasings.OutQuint))
                            }
                        },
                        label = "page_switch",
                    ) { currentPage ->
                        when (currentPage) {
                            0 -> {
                                val activeOption = home.activeOption
                                val activeTransfer = history.firstOrNull { row ->
                                    row.video.sourceUrl == home.video?.sourceUrl &&
                                        (activeOption == null || (row.video.mediaKind == activeOption.kind && row.video.qualityLabel == activeOption.label))
                                } ?: history.firstOrNull { it.active && it.video.sourceUrl == home.video?.sourceUrl }
                                HomeScreen(
                                    state = home,
                                    transfer = activeTransfer,
                                    edit = model::edit,
                                    paste = { paste(false) },
                                    parse = model::parse,
                                    download = download,
                                    cancel = { row -> model.cancel(row) },
                                    selectMediaKind = model::selectMediaKind,
                                    selectVideoOption = model::selectVideoOption,
                                    saveCover = {
                                        model.saveCover { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    sessionSaved = tencentSession.enabled,
                                    login = login,
                                    resolver = resolverState,
                                    selectResolver = model::selectResolver,
                                    checkWebsite = { model.checkWebsite(force = true) },
                                    saveDirShortLabel = settings.downloadShortLabel,
                                )
                            }
                            1 -> HistoryScreen(history, model)
                            else -> SettingsScreen(
                                settings = settings,
                                model = model,
                                systemFontScale = systemFontScale,
                                login = login,
                                pickDirectory = pickDirectory,
                                openOnboarding = model::openOnboarding,
                                updateState = updateState,
                                onSubpageChanged = { settingsInSubpage = it },
                            )
                        }
                    }
                }

                // 2. Subtle progressive edge fade at top & (when floating) bottom chrome
                if (showBottomBar) {
                    ProgressiveEdgeBlur(
                        backdrop = pageBackdrop,
                        top = true,
                        color = palette.background,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 24.dp),
                    )
                }
                if (showBottomBar && settings.floatingBottomBar) {
                    ProgressiveEdgeBlur(
                        backdrop = pageBackdrop,
                        top = false,
                        color = palette.background,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 108.dp),
                    )
                }

                // 3. Floating Liquid Glass Bottom Bar OR Fixed Docked Bottom Bar (smoothly hidden on subpages)
                AnimatedVisibility(
                    visible = showBottomBar,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    enter = slideInVertically(spring(dampingRatio = 0.85f, stiffness = 360f)) { it } +
                        fadeIn(tween(220, easing = LiquidGlassEasings.OutQuint)),
                    exit = slideOutVertically(tween(180, easing = LiquidGlassEasings.OutQuint)) { it } +
                        fadeOut(tween(150, easing = LiquidGlassEasings.OutQuint)),
                ) {
                    GlassNavigation(
                        selected = page,
                        select = model::navigate,
                        backdrop = pageBackdrop,
                        floating = settings.floatingBottomBar,
                    )
                }

                // 4. Persistent Root Overlay Host (morphing GlassMenu + GlassDialog with full exit animations)
                LiquidOverlayHost(overlayHost)

                // 5. Liquid Glass Update Available Dialog
                val release = updateState.available
                if (updateState.showDialog && release != null) {
                    val summary = buildString {
                        append("当前版本 ${BuildConfig.VERSION_NAME} → 最新版本 ${release.versionTag}")
                        if (release.changelog.isNotBlank()) {
                            append("\n\n")
                            append(release.changelog.take(320))
                            if (release.changelog.length > 320) append("…")
                        }
                    }
                    LiquidAlertDialog(
                        onDismissRequest = model::dismissUpdateDialog,
                        title = "发现新版本 ${release.versionTag}",
                        message = summary,
                    ) {
                        LiquidButton(
                            text = "国内加速下载（推荐）",
                            onClick = {
                                model.dismissUpdateDialog()
                                openExternalUrl(release.acceleratedDownloadUrl)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            style = GlassButtonStyle.PRIMARY,
                            icon = Icons.Rounded.Download,
                            minHeight = 48.dp,
                        )
                        LiquidButton(
                            text = "GitHub 原链下载",
                            onClick = {
                                model.dismissUpdateDialog()
                                openExternalUrl(release.directDownloadUrl)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            style = GlassButtonStyle.SECONDARY,
                            icon = Icons.AutoMirrored.Rounded.OpenInNew,
                            minHeight = 46.dp,
                        )
                        LiquidButton(
                            text = "稍后再说",
                            onClick = model::dismissUpdateDialog,
                            modifier = Modifier.fillMaxWidth(),
                            style = GlassButtonStyle.SECONDARY,
                            minHeight = 44.dp,
                        )
                    }
                }

                // 6. Liquid Glass 3-step Onboarding Guide
                LiquidOnboardingOverlay(
                    visible = showOnboarding,
                    settings = settings,
                    sessionSaved = tencentSession.enabled,
                    backdrop = pageBackdrop,
                    onUseYuanbaoAndLogin = {
                        model.selectResolver(ResolverProvider.YUANBAO)
                        if (!tencentSession.enabled) login()
                    },
                    onPickDirectory = pickDirectory,
                    onResetDirectory = model::resetDownloadDirectory,
                    onDismiss = model::dismissOnboarding,
                )
            }
        }
    }
}
