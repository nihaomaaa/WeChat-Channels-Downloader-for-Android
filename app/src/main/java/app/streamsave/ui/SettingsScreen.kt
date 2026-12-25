package app.streamsave.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.ContentPasteGo
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.TipsAndUpdates
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.streamsave.BuildConfig
import app.streamsave.data.Settings
import app.streamsave.parser.ResolverProvider
import app.streamsave.parser.WebsiteHealth
import app.streamsave.ui.glass.GlassButtonStyle
import app.streamsave.ui.glass.GlassIconBadge
import app.streamsave.ui.glass.GlassText
import app.streamsave.ui.glass.GlassTypography
import app.streamsave.ui.glass.GlyphTone
import app.streamsave.ui.glass.GroupedCard
import app.streamsave.ui.glass.InsetDivider
import app.streamsave.ui.glass.LiquidBadge
import app.streamsave.ui.glass.LiquidButton
import app.streamsave.ui.glass.LiquidGlassEasings
import app.streamsave.ui.glass.LiquidSegmentedControl
import app.streamsave.ui.glass.LiquidSwitch
import app.streamsave.ui.glass.LocalGlassPalette
import app.streamsave.ui.glass.SectionHeader
import app.streamsave.ui.glass.SettingsActionRow
import app.streamsave.ui.theme.FontPickerScreen
import app.streamsave.ui.theme.ThemeScreen
import kotlin.math.roundToInt

private enum class SettingsSubpage(val depth: Int) {
    MAIN(0),
    THEME(1),
    ABOUT(1),
    DISCLAIMER(1),
    FONT_PICKER(2),
    CREDITS(2),
}

@Composable
fun SettingsScreen(
    settings: Settings,
    model: MainViewModel,
    systemFontScale: Float,
    login: () -> Unit,
    pickDirectory: () -> Unit,
    openOnboarding: () -> Unit,
    updateState: UpdateUiState,
    onSubpageChanged: (Boolean) -> Unit = {},
) {
    var subpage by rememberSaveable { mutableStateOf(SettingsSubpage.MAIN) }
    val settingsScrollState = rememberScrollState()

    LaunchedEffect(subpage) {
        onSubpageChanged(subpage != SettingsSubpage.MAIN)
    }

    AnimatedContent(
        targetState = subpage,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            val slideSpec = spring<IntOffset>(dampingRatio = 0.88f, stiffness = 340f)
            val scaleSpec = spring<Float>(dampingRatio = 0.88f, stiffness = 340f)
            val forward = targetState.depth >= initialState.depth && targetState != SettingsSubpage.MAIN
            if (forward) {
                val enter = slideInHorizontally(slideSpec) { (it * 0.28f).roundToInt() } +
                    scaleIn(scaleSpec, initialScale = 0.97f) +
                    fadeIn(tween(240, easing = LiquidGlassEasings.OutQuint))
                val exit = slideOutHorizontally(slideSpec) { (-it * 0.14f).roundToInt() } +
                    scaleOut(scaleSpec, targetScale = 0.96f) +
                    fadeOut(tween(180, easing = LiquidGlassEasings.OutQuint))
                enter togetherWith exit
            } else {
                val enter = slideInHorizontally(slideSpec) { (-it * 0.14f).roundToInt() } +
                    scaleIn(scaleSpec, initialScale = 0.96f) +
                    fadeIn(tween(240, easing = LiquidGlassEasings.OutQuint))
                val exit = slideOutHorizontally(slideSpec) { (it * 0.28f).roundToInt() } +
                    scaleOut(scaleSpec, targetScale = 0.97f) +
                    fadeOut(tween(170, easing = LiquidGlassEasings.OutQuint))
                enter togetherWith exit
            }
        },
        label = "settings_subpage",
    ) { page ->
        when (page) {
            SettingsSubpage.THEME -> ThemeScreen(
                settings = settings,
                preferences = model.graph.preferences,
                systemFontScale = systemFontScale,
                onOpenFontPicker = { subpage = SettingsSubpage.FONT_PICKER },
                onBack = { subpage = SettingsSubpage.MAIN },
            )
            SettingsSubpage.FONT_PICKER -> FontPickerScreen(
                selectedFontKey = settings.fontFamily,
                onSelectFont = model.graph.preferences::fontFamily,
                onBack = { subpage = SettingsSubpage.THEME },
            )
            SettingsSubpage.ABOUT -> AboutScreen(
                settings = settings,
                model = model,
                updateState = updateState,
                onOpenCredits = { subpage = SettingsSubpage.CREDITS },
                onBack = { subpage = SettingsSubpage.MAIN },
            )
            SettingsSubpage.CREDITS -> CreditsScreen(
                back = { subpage = SettingsSubpage.ABOUT },
            )
            SettingsSubpage.DISCLAIMER -> DisclaimerScreen(
                back = { subpage = SettingsSubpage.MAIN },
            )
            SettingsSubpage.MAIN -> SettingsMainContent(
                settings = settings,
                model = model,
                login = login,
                pickDirectory = pickDirectory,
                openOnboarding = openOnboarding,
                updateState = updateState,
                scrollState = settingsScrollState,
                onOpenTheme = { subpage = SettingsSubpage.THEME },
                onOpenDisclaimer = { subpage = SettingsSubpage.DISCLAIMER },
                onOpenAbout = { subpage = SettingsSubpage.ABOUT },
            )
        }
    }
}

@Composable
private fun SettingsMainContent(
    settings: Settings,
    model: MainViewModel,
    login: () -> Unit,
    pickDirectory: () -> Unit,
    openOnboarding: () -> Unit,
    updateState: UpdateUiState,
    scrollState: androidx.compose.foundation.ScrollState,
    onOpenTheme: () -> Unit,
    onOpenDisclaimer: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val resolverState by model.resolverState.collectAsState()
    val context = LocalContext.current

    fun openExternal(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: android.content.ActivityNotFoundException) {
            Toast.makeText(context, "未安装浏览器", Toast.LENGTH_SHORT).show()
        } catch (_: SecurityException) {
            Toast.makeText(context, "系统暂不允许打开链接", Toast.LENGTH_SHORT).show()
        }
    }

    val bottomPadding = if (settings.floatingBottomBar) 144.dp else 112.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_main_scroll")
            .statusBarsPadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp)
            .padding(top = 24.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        GlassText(
            text = "设置",
            style = GlassTypography.largeTitle,
            color = palette.onBackground,
        )

        // Category 1: 解析与下载 (Core Resolver + Yuanbao Session + Storage & Clipboard)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionHeader(title = "解析与下载")

            // Resolver Channel Card
            GroupedCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GlassIconBadge(
                            icon = Icons.Rounded.Hub,
                            tint = palette.primary,
                            glyphTone = GlyphTone.CONNECTION,
                            respectFilledPreference = true,
                        )
                        GlassText("解析方式", style = GlassTypography.headline, color = palette.onSurface)
                    }
                    LiquidBadge(
                        text = resolverStatus(resolverState),
                        dotColor = when {
                            resolverState.checking -> palette.warning
                            resolverState.effective == ResolverProvider.YUANBAO -> palette.primary
                            resolverState.health == WebsiteHealth.AVAILABLE -> palette.success
                            else -> palette.onSurfaceTertiary
                        },
                    )
                }
                LiquidSegmentedControl(
                    options = listOf("下载网站", "腾讯元宝"),
                    selectedIndex = if (settings.resolver == ResolverProvider.WEBSITE) 0 else 1,
                    onSelect = { idx ->
                        model.selectResolver(if (idx == 0) ResolverProvider.WEBSITE else ResolverProvider.YUANBAO)
                    },
                )
                AnimatedVisibility(
                    visible = resolverState.detail.isNotBlank(),
                    enter = fadeIn(tween(240, easing = LiquidGlassEasings.Reveal)) + expandVertically(),
                    exit = fadeOut(tween(150, easing = LiquidGlassEasings.OutQuint)) + shrinkVertically(),
                ) {
                    Caption(resolverState.detail)
                }
                LiquidButton(
                    text = if (resolverState.checking) "正在检测…" else "重新检测网站",
                    onClick = { model.checkWebsite(force = true) },
                    modifier = Modifier.fillMaxWidth(),
                    style = GlassButtonStyle.SECONDARY,
                    icon = if (resolverState.checking) null else Icons.Rounded.Refresh,
                    busy = resolverState.checking,
                    enabled = !resolverState.checking,
                    minHeight = 44.dp,
                )
            }

            // Tencent Yuanbao Session Card
            TencentSessionPanel(model, login)

            // Download Directory & Clipboard Card
            GroupedCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GlassIconBadge(
                            icon = Icons.Rounded.FolderOpen,
                            tint = palette.success,
                            glyphTone = GlyphTone.DATA,
                            respectFilledPreference = true,
                        )
                        GlassText("保存位置", style = GlassTypography.headline, color = palette.onSurface)
                    }
                    LiquidBadge(
                        text = if (settings.hasCustomDownloadDir) "自定义目录" else "默认 Download",
                        dotColor = if (settings.hasCustomDownloadDir) palette.primary else palette.success,
                    )
                }
                GlassText(
                    text = settings.downloadDirLabel,
                    style = GlassTypography.bodyMedium,
                    color = palette.onSurface,
                )
                LiquidButton(
                    text = if (settings.hasCustomDownloadDir) "更换保存目录" else "自定义保存目录",
                    onClick = pickDirectory,
                    modifier = Modifier.fillMaxWidth(),
                    style = GlassButtonStyle.SECONDARY,
                    icon = Icons.Rounded.CreateNewFolder,
                    minHeight = 44.dp,
                )
                AnimatedVisibility(
                    visible = settings.hasCustomDownloadDir,
                    enter = fadeIn(tween(220, easing = LiquidGlassEasings.Reveal)) + expandVertically(),
                    exit = fadeOut(tween(150, easing = LiquidGlassEasings.OutQuint)) + shrinkVertically(),
                ) {
                    LiquidButton(
                        text = "恢复默认（Download 目录）",
                        onClick = {
                            model.resetDownloadDirectory()
                            Toast.makeText(context, "已恢复默认保存到 Download 目录", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        style = GlassButtonStyle.SECONDARY,
                        icon = Icons.Rounded.RestartAlt,
                        minHeight = 44.dp,
                    )
                }

                InsetDivider()

                SettingsActionRow(
                    title = "自动识别剪贴板",
                    icon = Icons.Rounded.ContentPasteGo,
                    glyphTone = GlyphTone.DATA,
                    trailingContent = {
                        LiquidSwitch(
                            checked = settings.clipboard,
                            onCheckedChange = model.graph.preferences::clipboard,
                        )
                    },
                )
            }
        }

        // Category 2: 设置 (Theme Studio + Onboarding + Web Parser — modeled directly on Screenshots 2 & 8)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionHeader(title = "设置")
            GroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                SettingsActionRow(
                    title = "主题",
                    trailingText = "${settings.themeModeLabel} · ${settings.colorStyle.label}",
                    icon = Icons.Rounded.Brush,
                    glyphTone = GlyphTone.SETTINGS,
                    modifier = Modifier.testTag("settings_theme_row"),
                    onClick = onOpenTheme,
                )
                InsetDivider(Modifier.padding(start = 44.dp))
                SettingsActionRow(
                    title = "新手引导",
                    trailingText = "查看",
                    icon = Icons.Rounded.TipsAndUpdates,
                    glyphTone = GlyphTone.DATA,
                    onClick = openOnboarding,
                )
                InsetDivider(Modifier.padding(start = 44.dp))
                SettingsActionRow(
                    title = "解析网站",
                    subtitle = "sph.miuistore.com",
                    trailingText = "打开",
                    icon = Icons.Rounded.Language,
                    glyphTone = GlyphTone.CONNECTION,
                    onClick = { openExternal("https://sph.miuistore.com/") },
                )
            }
        }

        // Category 3: 其他 (Disclaimer + About — 1:1 matching Screenshot 8)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionHeader(title = "其他")
            GroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                SettingsActionRow(
                    title = "免责声明",
                    icon = Icons.Rounded.Gavel,
                    glyphTone = GlyphTone.SYSTEM,
                    onClick = onOpenDisclaimer,
                )
                InsetDivider(Modifier.padding(start = 44.dp))
                SettingsActionRow(
                    title = "关于",
                    trailingText = if (updateState.available != null) {
                        "新版本 ${updateState.available.versionTag}"
                    } else {
                        BuildConfig.VERSION_NAME
                    },
                    icon = Icons.Rounded.Info,
                    glyphTone = GlyphTone.SYSTEM,
                    modifier = Modifier.testTag("settings_about_row"),
                    onClick = onOpenAbout,
                )
            }
        }
    }
}
