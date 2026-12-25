package app.streamsave.ui.theme

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.streamsave.ui.glass.GlassIcon
import app.streamsave.ui.glass.GlassShapes
import app.streamsave.ui.glass.GlassText
import app.streamsave.ui.glass.GlassTypography
import app.streamsave.ui.glass.GroupedCard
import app.streamsave.ui.glass.InsetDivider
import app.streamsave.ui.glass.LiquidSubpageTopBar
import app.streamsave.ui.glass.LocalGlassPalette
import app.streamsave.ui.glass.SectionHeader
import app.streamsave.ui.glass.SystemFontCatalog
import app.streamsave.ui.glass.FontOption
import app.streamsave.ui.glass.tactilePress
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun FontPickerScreen(
    selectedFontKey: String,
    onSelectFont: (String) -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current
    var installedFonts by remember { mutableStateOf<List<FontOption>>(emptyList()) }

    LaunchedEffect(Unit) {
        installedFonts = withContext(Dispatchers.IO) {
            SystemFontCatalog.loadInstalledFonts()
        }
    }

    BackHandler(onBack = onBack)
    val subpageBackdrop = rememberLayerBackdrop()

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(subpageBackdrop)
                .background(palette.background)
                .testTag("font_picker_list")
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 74.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Section 1: System Default
            item {
                GroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                    FontChoiceRow(
                        label = "默认",
                        previewSample = "Aa 系统默认字体",
                        fontFamily = FontFamily.Default,
                        selected = selectedFontKey.isBlank(),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectFont(SystemFontCatalog.KEY_DEFAULT)
                        },
                    )
                }
            }

            // Section 2: Installed System Fonts
            if (installedFonts.isNotEmpty()) {
                item {
                    SectionHeader(title = "已安装字体")
                }
                item {
                    GroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                        installedFonts.forEachIndexed { idx, option ->
                            val previewFamily = remember(option.id) {
                                SystemFontCatalog.resolveFontFamily(option.id)
                            }
                            FontChoiceRow(
                                label = option.displayName,
                                previewSample = "Aa 你好世界 123",
                                fontFamily = previewFamily,
                                selected = selectedFontKey == option.id,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectFont(option.id)
                                },
                            )
                            if (idx < installedFonts.lastIndex) {
                                InsetDivider()
                            }
                        }
                    }
                }
            }
        }

        LiquidSubpageTopBar(
            title = "字体",
            onBack = onBack,
            backdrop = subpageBackdrop,
            backContentDescription = "返回主题",
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun FontChoiceRow(
    label: String,
    previewSample: String,
    fontFamily: FontFamily,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tactilePress(pressedScale = 0.985f)
            .clip(GlassShapes.sm)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            GlassText(
                text = label,
                style = GlassTypography.bodyMedium.copy(fontFamily = fontFamily),
                color = palette.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            GlassText(
                text = previewSample,
                style = GlassTypography.caption.copy(fontFamily = fontFamily),
                color = palette.onSurfaceSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            GlassIcon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = palette.primary,
            )
        }
    }
}
