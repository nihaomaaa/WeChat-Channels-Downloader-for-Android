package app.streamsave.ui.theme

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.streamsave.data.LiquidGlassMode
import app.streamsave.data.Preferences
import app.streamsave.data.Settings
import app.streamsave.data.TabAnimationMode
import app.streamsave.data.ThemeColorStyle
import app.streamsave.data.ThemeDefaults
import app.streamsave.ui.glass.GlassButtonStyle
import app.streamsave.ui.glass.GlassIcon
import app.streamsave.ui.glass.GlassShapes
import app.streamsave.ui.glass.GlassText
import app.streamsave.ui.glass.GlassTypography
import app.streamsave.ui.glass.GroupedCard
import app.streamsave.ui.glass.HctColorEngine
import app.streamsave.ui.glass.InsetDivider
import app.streamsave.ui.glass.LiquidAlertDialog
import app.streamsave.ui.glass.LiquidButton
import app.streamsave.ui.glass.LiquidGlassEasings
import app.streamsave.ui.glass.LiquidIconButton
import app.streamsave.ui.glass.LiquidPopoverMenu
import app.streamsave.ui.glass.LiquidSegmentedControl
import app.streamsave.ui.glass.LiquidSlider
import app.streamsave.ui.glass.LiquidSubpageTopBar
import app.streamsave.ui.glass.LiquidSwitch
import app.streamsave.ui.glass.LocalGlassFontFamily
import app.streamsave.ui.glass.LocalGlassPalette
import app.streamsave.ui.glass.PopoverMenuItem
import app.streamsave.ui.glass.SectionHeader
import app.streamsave.ui.glass.SpringConfig
import app.streamsave.ui.glass.SystemFontCatalog
import app.streamsave.ui.glass.glassPullPress
import app.streamsave.ui.glass.tactilePress
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Full 1:1 Theme Studio screen replicating every functional feature from the screenshots
 * while adhering 100% to bilalgursen/liquid-glass optical & spring interaction specs.
 */
@Composable
fun ThemeScreen(
    settings: Settings,
    preferences: Preferences,
    systemFontScale: Float,
    onOpenFontPicker: () -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val activeFontFamily = LocalGlassFontFamily.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val isDark = settings.theme == 2 || (settings.theme == 0 && isSystemInDarkTheme())
    val systemAccentArgb = remember(context, isDark) {
        HctColorEngine.resolveSystemAccentArgb(context, isDark)
    }
    val effectiveSeedArgb = settings.primaryColor ?: systemAccentArgb
    val effectiveFontScale = if (settings.customTextScaleEnabled) settings.textScale else systemFontScale

    // Modal & menu state
    var colorStyleMenuOpen by remember { mutableStateOf(false) }
    var colorStyleAnchor by remember { mutableStateOf(Rect.Zero) }
    var showResetColorConfirm by remember { mutableStateOf(false) }
    var showAddColorDialog by remember { mutableStateOf(false) }
    var editingSwatchIndex by remember { mutableStateOf<Int?>(null) }
    var swatchMenuState by remember { mutableStateOf<Pair<Int, Rect>?>(null) }
    var pendingDeleteSwatchIndex by remember { mutableStateOf<Int?>(null) }

    // Draft scale while dragging slider so preview text updates at 120fps without SharedPrefs spam
    var draftTextScale by remember {
        mutableFloatStateOf(
            if (settings.customTextScaleEnabled) settings.textScale
            else ThemeDefaults.snapTextScale(systemFontScale),
        )
    }
    LaunchedEffect(settings.customTextScaleEnabled, settings.textScale, systemFontScale) {
        draftTextScale = if (settings.customTextScaleEnabled) {
            settings.textScale
        } else {
            ThemeDefaults.snapTextScale(systemFontScale)
        }
    }

    // Preview palettes for option thumbnails
    val lightPreviewPalette = rememberPreviewPalette(
        dark = false,
        pureBlack = false,
        seedArgb = effectiveSeedArgb,
        style = settings.colorStyle,
    )
    val darkStandardPalette = rememberPreviewPalette(
        dark = true,
        pureBlack = false,
        seedArgb = effectiveSeedArgb,
        style = settings.colorStyle,
    )
    val darkPureBlackPalette = rememberPreviewPalette(
        dark = true,
        pureBlack = true,
        seedArgb = effectiveSeedArgb,
        style = settings.colorStyle,
    )
    val activePreviewPalette = rememberPreviewPalette(
        dark = isDark,
        pureBlack = settings.pureBlack,
        seedArgb = effectiveSeedArgb,
        style = settings.colorStyle,
    )

    BackHandler(onBack = onBack)

    // Popover 1: Color style dropdown (`鲜明` / `氛围` / `柔和` / `单色`) morphing out of the pill!
    LiquidPopoverMenu(
        expanded = colorStyleMenuOpen,
        anchorBounds = colorStyleAnchor,
        triggerLabel = settings.colorStyle.label,
        alignEnd = true,
        minWidthDp = 176.dp,
        maxWidthDp = 220.dp,
        onDismiss = { colorStyleMenuOpen = false },
        items = ThemeColorStyle.entries.map { style ->
            PopoverMenuItem(
                title = style.label,
                selected = settings.colorStyle == style,
                onClick = { preferences.colorStyle(style) },
            )
        },
    )

    // Popover 2: Swatch long-press context menu (编辑 / 删除)
    swatchMenuState?.let { (swatchIdx, bounds) ->
        LiquidPopoverMenu(
            expanded = true,
            anchorBounds = bounds,
            triggerLabel = "",
            alignEnd = false,
            minWidthDp = 156.dp,
            maxWidthDp = 196.dp,
            onDismiss = { swatchMenuState = null },
            items = listOf(
                PopoverMenuItem(
                    title = "编辑",
                    icon = Icons.Rounded.Edit,
                    onClick = { editingSwatchIndex = swatchIdx },
                ),
                PopoverMenuItem(
                    title = "删除",
                    icon = Icons.Rounded.DeleteOutline,
                    destructive = true,
                    onClick = { pendingDeleteSwatchIndex = swatchIdx },
                ),
            ),
        )
    }

    val scrollState = rememberScrollState()
    val subpageBackdrop = rememberLayerBackdrop()

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(subpageBackdrop)
                .background(palette.background)
                .testTag("theme_screen_scroll")
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
                .padding(top = 74.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            // 0. Hero Live Theme Preview Card
            ThemeLivePreviewCard(
                settings = settings,
                effectiveFontScale = if (settings.customTextScaleEnabled) draftTextScale else systemFontScale,
                activeFontFamily = activeFontFamily,
            )

            // 1. 主题模式 (自动 / 浅色 / 深色)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "主题模式", icon = Icons.Rounded.LightMode)
                GroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                    ThemeChoiceRow(
                        label = "自动",
                        selected = settings.theme == 0,
                        onClick = { preferences.theme(0) },
                        thumb = {
                            MiniSplitScreenThumb(
                                lightPalette = lightPreviewPalette,
                                darkPalette = if (settings.pureBlack) darkPureBlackPalette else darkStandardPalette,
                                floatingBar = settings.floatingBottomBar,
                                glassMode = settings.glassMode,
                            )
                        },
                    )
                    InsetDivider(Modifier.padding(start = 58.dp))
                    ThemeChoiceRow(
                        label = "浅色",
                        selected = settings.theme == 1,
                        onClick = { preferences.theme(1) },
                        thumb = {
                            MiniScreenThumb(
                                palette = lightPreviewPalette,
                                floatingBar = settings.floatingBottomBar,
                                glassMode = settings.glassMode,
                            )
                        },
                    )
                    InsetDivider(Modifier.padding(start = 58.dp))
                    ThemeChoiceRow(
                        label = "深色",
                        selected = settings.theme == 2,
                        onClick = { preferences.theme(2) },
                        thumb = {
                            MiniScreenThumb(
                                palette = if (settings.pureBlack) darkPureBlackPalette else darkStandardPalette,
                                floatingBar = settings.floatingBottomBar,
                                glassMode = settings.glassMode,
                            )
                        },
                    )
                }
            }

            // 2. 纯黑模式 (标准 / 纯黑)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "纯黑模式", icon = Icons.Rounded.DesktopWindows)
                GroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                    ThemeChoiceRow(
                        label = "标准",
                        selected = !settings.pureBlack,
                        onClick = { preferences.pureBlack(false) },
                        thumb = {
                            MiniScreenThumb(
                                palette = darkStandardPalette,
                                floatingBar = settings.floatingBottomBar,
                                glassMode = settings.glassMode,
                            )
                        },
                    )
                    InsetDivider(Modifier.padding(start = 58.dp))
                    ThemeChoiceRow(
                        label = "纯黑",
                        selected = settings.pureBlack,
                        onClick = { preferences.pureBlack(true) },
                        thumb = {
                            MiniScreenThumb(
                                palette = darkPureBlackPalette,
                                floatingBar = settings.floatingBottomBar,
                                glassMode = settings.glassMode,
                            )
                        },
                    )
                }
            }

            // 3. 主题色彩 (动态色 + 8 预设色 + `+` 自定义 + 复位按钮 + 配色风格弹出菜单)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = "主题色彩",
                    icon = Icons.Rounded.Palette,
                    trailing = {
                        AnimatedVisibility(
                            visible = !settings.isDefaultThemeColorConfig,
                            enter = fadeIn(tween(200)) + scaleIn(tween(200), initialScale = 0.7f),
                            exit = fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.7f),
                        ) {
                            LiquidIconButton(
                                icon = Icons.Rounded.RestartAlt,
                                contentDescription = "重置主题色彩",
                                onClick = { showResetColorConfirm = true },
                                tint = palette.primary,
                                size = 32.dp,
                                iconSize = 20.dp,
                                useGlassSurface = false,
                                modifier = Modifier.testTag("theme_color_reset"),
                            )
                        }
                    },
                )

                // Color Swatch Grid Card
                GroupedCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp)) {
                    ColorSwatchGrid(
                        systemAccentArgb = systemAccentArgb,
                        selectedArgb = settings.primaryColor,
                        colors = settings.primaryColors,
                        onSelectDynamic = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            preferences.primaryColor(null)
                        },
                        onSelectColor = { argb ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            preferences.primaryColor(argb)
                        },
                        onLongPressColor = { index, bounds ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            swatchMenuState = index to bounds
                        },
                        onAddCustom = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showAddColorDialog = true
                        },
                    )
                }

                // Color Style Selector Card (`配色风格` -> `鲜明` / `氛围` / `柔和` / `单色`)
                GroupedCard(
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        colorStyleMenuOpen = true
                    },
                    modifier = Modifier.testTag("color_style_row"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassText(
                            text = "配色风格",
                            style = GlassTypography.bodyMedium,
                            color = palette.onSurface,
                        )
                        Row(
                            modifier = Modifier.onGloballyPositioned { coords ->
                                colorStyleAnchor = coords.boundsInRoot()
                            },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            GlassText(
                                text = settings.colorStyle.label,
                                style = GlassTypography.subheadline,
                                color = palette.onSurfaceSecondary,
                            )
                            GlassIcon(
                                imageVector = Icons.Rounded.UnfoldMore,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = palette.onSurfaceTertiary,
                            )
                        }
                    }
                }
            }

            // 4. 底栏 (悬浮 / 固定)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "底栏", icon = Icons.AutoMirrored.Rounded.FormatListBulleted)
                GroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                    ThemeChoiceRow(
                        label = "悬浮",
                        selected = settings.floatingBottomBar,
                        onClick = { preferences.floatingBottomBar(true) },
                        thumb = {
                            MiniScreenThumb(
                                palette = activePreviewPalette,
                                floatingBar = true,
                                glassMode = settings.glassMode,
                            )
                        },
                    )
                    InsetDivider(Modifier.padding(start = 58.dp))
                    ThemeChoiceRow(
                        label = "固定",
                        selected = !settings.floatingBottomBar,
                        onClick = { preferences.floatingBottomBar(false) },
                        thumb = {
                            MiniScreenThumb(
                                palette = activePreviewPalette,
                                floatingBar = false,
                                glassMode = settings.glassMode,
                            )
                        },
                    )
                }
            }

            // 5. 选项卡动画 (滑动 / 淡入)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "选项卡动画", icon = Icons.Rounded.Animation)
                GroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                    ThemeChoiceRow(
                        label = "滑动",
                        selected = settings.tabAnimation == TabAnimationMode.SLIDE,
                        onClick = { preferences.tabAnimation(TabAnimationMode.SLIDE) },
                        thumb = {
                            MiniScreenThumb(
                                palette = activePreviewPalette,
                                floatingBar = settings.floatingBottomBar,
                                glassMode = settings.glassMode,
                                tabSlideOffset = -0.26f,
                            )
                        },
                    )
                    InsetDivider(Modifier.padding(start = 58.dp))
                    ThemeChoiceRow(
                        label = "淡入",
                        selected = settings.tabAnimation == TabAnimationMode.FADE,
                        onClick = { preferences.tabAnimation(TabAnimationMode.FADE) },
                        thumb = {
                            MiniScreenThumb(
                                palette = activePreviewPalette,
                                floatingBar = settings.floatingBottomBar,
                                glassMode = settings.glassMode,
                                tabFadeAlpha = 0.55f,
                            )
                        },
                    )
                }
            }

            // 6. 液态玻璃 (无 / 标准 / 极致)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "液态玻璃", icon = Icons.Rounded.WaterDrop)
                GroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                    LiquidGlassMode.entries.forEachIndexed { idx, mode ->
                        ThemeChoiceRow(
                            label = mode.label,
                            selected = settings.glassMode == mode,
                            onClick = { preferences.glassMode(mode) },
                            thumb = {
                                MiniScreenThumb(
                                    palette = activePreviewPalette,
                                    floatingBar = true,
                                    glassMode = mode,
                                )
                            },
                        )
                        if (idx < LiquidGlassMode.entries.lastIndex) {
                            InsetDivider(Modifier.padding(start = 58.dp))
                        }
                    }
                }
            }

            // 7. 列表图标 (填充图标开关)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "列表图标", icon = Icons.Rounded.Image)
                GroupedCard(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        GlassText(
                            text = "填充图标",
                            modifier = Modifier.weight(1f),
                            style = GlassTypography.bodyMedium,
                            color = palette.onSurface,
                        )
                        LiquidSwitch(
                            checked = settings.filledListIcons,
                            onCheckedChange = preferences::filledListIcons,
                            modifier = Modifier.testTag("filled_icons_switch"),
                        )
                    }
                }
            }

            // 8. 字体 (Aa 默认 >)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "字体", icon = Icons.Rounded.TextFields)
                GroupedCard(
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenFontPicker()
                    },
                    modifier = Modifier.testTag("theme_font_row"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GlassText(
                            text = "Aa",
                            style = GlassTypography.headline.copy(fontFamily = activeFontFamily),
                            color = palette.onSurface,
                        )
                        GlassText(
                            text = SystemFontCatalog.displayNameFor(settings.fontFamily),
                            modifier = Modifier.weight(1f),
                            style = GlassTypography.subheadline,
                            color = palette.onSurfaceSecondary,
                        )
                        GlassIcon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                            tint = palette.onSurfaceTertiary,
                        )
                    }
                }
            }

            // 9. 文本缩放 (跟随系统 / 自定义 + 实时预览 + 步进液态玻璃滑块 80%..140%)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val showScaleReset = settings.customTextScaleEnabled &&
                    kotlin.math.abs(draftTextScale - 1.0f) > 0.01f
                SectionHeader(
                    title = "文本缩放",
                    icon = Icons.Rounded.FormatSize,
                    trailing = {
                        AnimatedVisibility(
                            visible = showScaleReset,
                            enter = fadeIn(tween(200)) + scaleIn(tween(200), initialScale = 0.7f),
                            exit = fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.7f),
                        ) {
                            LiquidIconButton(
                                icon = Icons.Rounded.RestartAlt,
                                contentDescription = "重置文本缩放",
                                onClick = {
                                    draftTextScale = 1.0f
                                    preferences.resetTextScale()
                                },
                                tint = palette.primary,
                                size = 32.dp,
                                iconSize = 20.dp,
                                useGlassSurface = false,
                                modifier = Modifier.testTag("text_scale_reset"),
                            )
                        }
                    },
                )

                LiquidSegmentedControl(
                    options = listOf("跟随系统", "自定义"),
                    selectedIndex = if (settings.customTextScaleEnabled) 1 else 0,
                    onSelect = { idx ->
                        val enable = idx == 1
                        preferences.customTextScaleEnabled(enable)
                        if (enable) {
                            draftTextScale = settings.textScale
                        }
                    },
                    accentThumb = true,
                    modifier = Modifier.testTag("text_scale_segment"),
                )

                GroupedCard(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp)) {
                    val baseDensity = LocalDensity.current
                    val previewScale = if (settings.customTextScaleEnabled) draftTextScale else systemFontScale
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        CompositionLocalProvider(
                            LocalDensity provides Density(baseDensity.density, fontScale = previewScale),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                GlassText(
                                    text = "Aa",
                                    style = GlassTypography.title2,
                                    color = palette.onSurface,
                                )
                                GlassText(
                                    text = "应用内的文字将以这个大小显示",
                                    style = GlassTypography.subheadline,
                                    color = palette.onSurfaceSecondary,
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(GlassShapes.capsule)
                                .background(palette.inputFill)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            GlassText(
                                text = "${(previewScale * 100f).roundToInt()}%",
                                style = GlassTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.onSurface,
                            )
                        }
                    }

                    // Fixed-scale slider row so the small/large `A` anchors never shift
                    CompositionLocalProvider(
                        LocalDensity provides Density(baseDensity.density, fontScale = 1f),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            GlassText(
                                text = "A",
                                style = GlassTypography.footnote.copy(fontSize = 13.sp),
                                color = palette.onSurfaceSecondary,
                            )
                            LiquidSlider(
                                value = draftTextScale,
                                onValueChange = { raw ->
                                    draftTextScale = ThemeDefaults.snapTextScale(raw)
                                },
                                onValueChangeFinished = {
                                    preferences.textScale(draftTextScale)
                                },
                                valueRange = ThemeDefaults.MIN_TEXT_SCALE..ThemeDefaults.MAX_TEXT_SCALE,
                                divisions = ThemeDefaults.TEXT_SCALE_DIVISIONS,
                                enabled = settings.customTextScaleEnabled,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("text_scale_slider"),
                            )
                            GlassText(
                                text = "A",
                                style = GlassTypography.title2.copy(fontSize = 21.sp),
                                color = palette.onSurface,
                            )
                        }
                    }
                }
            }
        }

        // Floating Liquid Glass Back Top Bar
        LiquidSubpageTopBar(
            title = "主题",
            onBack = onBack,
            backdrop = subpageBackdrop,
            backContentDescription = "返回设置",
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }

    // Dialog 1: Reset Theme Colors Confirmation
    if (showResetColorConfirm) {
        LiquidAlertDialog(
            onDismissRequest = { showResetColorConfirm = false },
            title = "重置主题色彩？",
            message = "将恢复默认预设色板、默认主题色以及默认配色风格。",
        ) {
            LiquidButton(
                text = "重置",
                onClick = {
                    showResetColorConfirm = false
                    preferences.resetThemeColors()
                },
                modifier = Modifier.fillMaxWidth(),
                style = GlassButtonStyle.ALERT_DESTRUCTIVE,
                minHeight = 46.dp,
            )
            LiquidButton(
                text = "取消",
                onClick = { showResetColorConfirm = false },
                modifier = Modifier.fillMaxWidth(),
                style = GlassButtonStyle.SECONDARY,
                minHeight = 46.dp,
            )
        }
    }

    // Dialog 2: Delete Swatch Confirmation
    pendingDeleteSwatchIndex?.let { idx ->
        LiquidAlertDialog(
            onDismissRequest = { pendingDeleteSwatchIndex = null },
            title = "删除此主题色？",
            message = "移除后可随时通过「+」重新添加或点击重置按钮恢复默认色板。",
        ) {
            LiquidButton(
                text = "删除",
                onClick = {
                    pendingDeleteSwatchIndex = null
                    preferences.deletePrimaryColor(idx)
                },
                modifier = Modifier.fillMaxWidth(),
                style = GlassButtonStyle.ALERT_DESTRUCTIVE,
                minHeight = 46.dp,
            )
            LiquidButton(
                text = "取消",
                onClick = { pendingDeleteSwatchIndex = null },
                modifier = Modifier.fillMaxWidth(),
                style = GlassButtonStyle.SECONDARY,
                minHeight = 46.dp,
            )
        }
    }

    // Dialog 3: Add Custom Color
    if (showAddColorDialog) {
        CustomColorDialog(
            title = "自定义颜色",
            initialArgb = effectiveSeedArgb,
            colorStyle = settings.colorStyle,
            pureBlack = settings.pureBlack,
            floatingBar = settings.floatingBottomBar,
            glassMode = settings.glassMode,
            onDismiss = { showAddColorDialog = false },
            onConfirm = { picked ->
                showAddColorDialog = false
                preferences.addCustomPrimaryColor(picked)
            },
        )
    }

    // Dialog 4: Edit Existing Swatch Color
    editingSwatchIndex?.let { idx ->
        val existingArgb = settings.primaryColors.getOrNull(idx) ?: effectiveSeedArgb
        CustomColorDialog(
            title = "编辑主题色",
            initialArgb = existingArgb,
            colorStyle = settings.colorStyle,
            pureBlack = settings.pureBlack,
            floatingBar = settings.floatingBottomBar,
            glassMode = settings.glassMode,
            onDismiss = { editingSwatchIndex = null },
            onConfirm = { picked ->
                editingSwatchIndex = null
                preferences.editPrimaryColor(idx, picked)
            },
        )
    }
}

@Composable
private fun ThemeChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    thumb: @Composable () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current
    val checkScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = SpringConfig.Press.toComposeSpring(0.01f),
        label = "choice_check_$label",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tactilePress(pressedScale = 0.985f)
            .clip(GlassShapes.sm)
            .semantics(mergeDescendants = true) {
                role = Role.RadioButton
                this.selected = selected
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        thumb()
        GlassText(
            text = label,
            modifier = Modifier.weight(1f),
            style = GlassTypography.bodyMedium,
            color = palette.onSurface,
        )
        Box(
            modifier = Modifier.size(22.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (checkScale > 0.02f) {
                GlassIcon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer {
                            scaleX = checkScale
                            scaleY = checkScale
                            alpha = checkScale.coerceIn(0f, 1f)
                        },
                    tint = palette.primary,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ColorSwatchGrid(
    systemAccentArgb: Int,
    selectedArgb: Int?,
    colors: List<Int>,
    onSelectDynamic: () -> Unit,
    onSelectColor: (Int) -> Unit,
    onLongPressColor: (Int, Rect) -> Unit,
    onAddCustom: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cellDp = 44.dp
        val minGapDp = 6.dp
        val columns = max(4, floor(((maxWidth + minGapDp) / (cellDp + minGapDp)).toDouble()).toInt()).coerceAtMost(6)

        // Total cells: [0 = Dynamic] + colors + [last = Add(+)]
        val totalCount = colors.size + 2
        val rowCount = (totalCount + columns - 1) / columns

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            for (r in 0 until rowCount) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (c in 0 until columns) {
                        val slot = r * columns + c
                        when {
                            slot == 0 -> {
                                SwatchCell(
                                    fill = Color(systemAccentArgb),
                                    selected = selectedArgb == null,
                                    contentDescription = "跟随系统配色",
                                    badge = {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .size(19.dp)
                                                .clip(GlassShapes.capsule)
                                                .background(palette.card)
                                                .padding(2.dp)
                                                .clip(GlassShapes.capsule)
                                                .background(palette.secondaryFill),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            GlassIcon(
                                                imageVector = Icons.Rounded.Colorize,
                                                contentDescription = null,
                                                modifier = Modifier.size(11.dp),
                                                tint = palette.onSurface,
                                            )
                                        }
                                    },
                                    onClick = onSelectDynamic,
                                )
                            }
                            slot in 1..colors.size -> {
                                val colorIdx = slot - 1
                                val argb = colors[colorIdx]
                                var cellBounds by remember { mutableStateOf(Rect.Zero) }
                                SwatchCell(
                                    fill = Color(argb),
                                    selected = selectedArgb == argb,
                                    contentDescription = "主题色 ${String.format("#%06X", argb and 0xFFFFFF)}",
                                    modifier = Modifier.onGloballyPositioned { cellBounds = it.boundsInRoot() },
                                    onClick = { onSelectColor(argb) },
                                    onLongClick = { onLongPressColor(colorIdx, cellBounds) },
                                )
                            }
                            slot == colors.size + 1 -> {
                                Box(
                                    modifier = Modifier
                                        .size(cellDp)
                                        .glassPullPress(enabled = true)
                                        .semantics {
                                            role = Role.Button
                                            contentDescription = "添加自定义颜色"
                                        }
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = onAddCustom,
                                        )
                                        .testTag("add_custom_color_btn"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(GlassShapes.capsule)
                                            .background(palette.secondaryFill),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        GlassIcon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp),
                                            tint = palette.onSurfaceSecondary,
                                        )
                                    }
                                }
                            }
                            else -> Spacer(Modifier.size(cellDp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SwatchCell(
    fill: Color,
    selected: Boolean,
    contentDescription: String,
    modifier: Modifier = Modifier,
    badge: (@Composable androidx.compose.foundation.layout.BoxScope.() -> Unit)? = null,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val ringAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(200, easing = LiquidGlassEasings.OutQuint),
        label = "swatch_ring",
    )
    val checkScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = SpringConfig.Press.toComposeSpring(0.01f),
        label = "swatch_check",
    )
    val animatedFill by animateColorAsState(fill, tween(220), label = "swatch_fill")
    val ink = remember(animatedFill) { HctColorEngine.highContrastInk(animatedFill) }

    Box(
        modifier = modifier
            .size(44.dp)
            .glassPullPress(enabled = true)
            .semantics {
                role = Role.RadioButton
                this.selected = selected
                this.contentDescription = contentDescription
            }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        // Outer active ring (2.5dp stroke)
        if (ringAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .graphicsLayer { alpha = ringAlpha }
                    .border(2.5.dp, animatedFill, GlassShapes.capsule),
            )
        }
        // Core 34dp color dot
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(GlassShapes.capsule)
                .background(animatedFill),
            contentAlignment = Alignment.Center,
        ) {
            if (checkScale > 0.02f) {
                GlassIcon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer {
                            scaleX = checkScale
                            scaleY = checkScale
                            alpha = checkScale.coerceIn(0f, 1f)
                        },
                    tint = ink,
                )
            }
        }
        badge?.invoke(this)
    }
}
