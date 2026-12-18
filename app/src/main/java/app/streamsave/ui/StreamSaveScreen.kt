package app.streamsave.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.streamsave.parser.ResolverProvider
import app.streamsave.ui.glass.GlassOverlayHostState
import app.streamsave.ui.glass.LiquidGlassEasings
import app.streamsave.ui.glass.LiquidGlassTheme
import app.streamsave.ui.glass.LiquidOnboardingOverlay
import app.streamsave.ui.glass.LiquidOverlayHost
import app.streamsave.ui.glass.LocalGlassPalette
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

    val dark = settings.theme == 2 || (settings.theme == 0 && isSystemInDarkTheme())

    val view = LocalView.current
    SideEffect {
        (view.context as? Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    // Single, strictly acyclic pageBackdrop:
    // - Captures clean grouped scrolling content (0% idle GPU).
    // - ONLY external sibling chrome (EdgeBlur, BottomBar, Morphing Popover, Alert Dialog) samples it.
    val pageBackdrop = rememberLayerBackdrop()
    val overlayHost = remember { GlassOverlayHostState() }

    LiquidGlassTheme(
        dark = dark,
        pageBackdrop = pageBackdrop,
        overlayHost = overlayHost,
    ) {
        val palette = LocalGlassPalette.current
        BackHandler(page != 0 && !overlayHost.hasActiveOverlay && !showOnboarding) {
            model.navigate(0)
        }

        Box(Modifier.fillMaxSize().background(palette.background)) {
            // 1. Page content captured into `pageBackdrop` with smooth directional spatial transitions
            Box(
                Modifier
                    .fillMaxSize()
                    .layerBackdrop(pageBackdrop)
                    .background(palette.background),
            ) {
                AnimatedContent(
                    targetState = page,
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        val slideSpring = spring<IntOffset>(dampingRatio = 0.88f, stiffness = 360f)
                        val scaleSpring = spring<Float>(dampingRatio = 0.88f, stiffness = 360f)
                        val enter = slideInHorizontally(slideSpring) { (it * 0.08f * dir).roundToInt() } +
                            scaleIn(scaleSpring, initialScale = 0.985f) +
                            fadeIn(tween(240, easing = LiquidGlassEasings.OutQuint))
                        val exit = slideOutHorizontally(slideSpring) { (-it * 0.06f * dir).roundToInt() } +
                            scaleOut(scaleSpring, targetScale = 0.985f) +
                            fadeOut(tween(160, easing = LiquidGlassEasings.OutQuint))
                        enter togetherWith exit
                    },
                    label = "page_switch",
                ) { currentPage ->
                    when (currentPage) {
                        0 -> HomeScreen(
                            state = home,
                            transfer = history.firstOrNull { it.video.sourceUrl == home.video?.sourceUrl },
                            edit = model::edit,
                            paste = { paste(false) },
                            parse = model::parse,
                            download = download,
                            cancel = { row -> model.cancel(row) },
                            sessionSaved = tencentSession.enabled,
                            login = login,
                            resolver = resolverState,
                            selectResolver = model::selectResolver,
                            checkWebsite = { model.checkWebsite(force = true) },
                            saveDirShortLabel = settings.downloadShortLabel,
                            saveDirLabel = settings.downloadDirLabel,
                            hasCustomSaveDir = settings.hasCustomDownloadDir,
                        )
                        1 -> HistoryScreen(history, model)
                        else -> SettingsScreen(
                            settings = settings,
                            model = model,
                            login = login,
                            pickDirectory = pickDirectory,
                            openOnboarding = model::openOnboarding,
                        )
                    }
                }
            }

            // 2. Subtle progressive edge fade at top & bottom chrome
            ProgressiveEdgeBlur(
                backdrop = pageBackdrop,
                top = true,
                color = palette.background,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 24.dp),
            )
            ProgressiveEdgeBlur(
                backdrop = pageBackdrop,
                top = false,
                color = palette.background,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 108.dp),
            )

            // 3. Floating Liquid Glass Bottom Bar
            GlassNavigation(
                selected = page,
                select = model::navigate,
                backdrop = pageBackdrop,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(bottom = 12.dp),
            )

            // 4. Persistent Root Overlay Host (morphing GlassMenu + GlassDialog with full exit animations)
            LiquidOverlayHost(overlayHost)

            // 5. Liquid Glass 3-step Onboarding Guide (first launch + re-openable from Settings)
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
