package app.streamsave.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AltRoute
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.streamsave.BuildConfig
import app.streamsave.R
import app.streamsave.data.Settings
import app.streamsave.ui.glass.GlassButtonStyle
import app.streamsave.ui.glass.GlassShapes
import app.streamsave.ui.glass.GlassText
import app.streamsave.ui.glass.GlassTypography
import app.streamsave.ui.glass.GlyphTone
import app.streamsave.ui.glass.GroupedCard
import app.streamsave.ui.glass.InsetDivider
import app.streamsave.ui.glass.LiquidButton
import app.streamsave.ui.glass.LiquidGlassEasings
import app.streamsave.ui.glass.LiquidSubpageTopBar
import app.streamsave.ui.glass.LiquidSwitch
import app.streamsave.ui.glass.LocalGlassPalette
import app.streamsave.ui.glass.SectionHeader
import app.streamsave.ui.glass.SettingsActionRow
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/**
 * Dedicated "关于" subpage modeled 1:1 on the FlClash About structure:
 * - Centered Hero (96dp squircle icon container, app name, Version & License pills, description, Check Update pill)
 * - "更新" section (Auto-check switch + Update channel info)
 * - "更多" section (GitHub repository, Author, Open-source credits, Parsing website)
 */
@Composable
fun AboutScreen(
    settings: Settings,
    model: MainViewModel,
    updateState: UpdateUiState,
    onOpenCredits: () -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalGlassPalette.current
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

    BackHandler(onBack = onBack)
    val subpageBackdrop = rememberLayerBackdrop()

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(subpageBackdrop)
                .background(palette.background)
                .testTag("about_screen_scroll")
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 78.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            // Hero Header Block (1:1 visual rhythm from screenshot 9)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .shadow(
                            elevation = if (palette.dark) 14.dp else 10.dp,
                            shape = GlassShapes.card,
                            ambientColor = Color.Black.copy(alpha = if (palette.dark) 0.45f else 0.10f),
                            spotColor = Color.Black.copy(alpha = if (palette.dark) 0.45f else 0.12f),
                        )
                        .clip(GlassShapes.card)
                        .background(palette.card)
                        .border(0.75.dp, palette.cardBorder, GlassShapes.card),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher),
                        contentDescription = "应用图标",
                        modifier = Modifier
                            .size(68.dp)
                            .clip(GlassShapes.md),
                    )
                }

                Spacer(Modifier.height(18.dp))

                GlassText(
                    text = "微信视频号下载",
                    style = GlassTypography.title1.copy(fontWeight = FontWeight.Bold),
                    color = palette.onBackground,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(10.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(GlassShapes.capsule)
                            .background(palette.primary)
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        GlassText(
                            text = BuildConfig.VERSION_NAME,
                            style = GlassTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.onPrimary,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(GlassShapes.capsule)
                            .background(palette.secondaryFill)
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        GlassText(
                            text = "MIT",
                            style = GlassTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.onSurfaceSecondary,
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                GlassText(
                    text = "开源免费的安卓微信视频号下载工具，支持原画画质、纯音频提取与本地直存，简单易用，无广告。",
                    modifier = Modifier.widthIn(max = 360.dp),
                    style = GlassTypography.subheadline,
                    color = palette.onSurfaceSecondary,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(20.dp))

                LiquidButton(
                    text = when {
                        updateState.checking -> "正在检查更新…"
                        updateState.available != null -> "发现新版本 ${updateState.available.versionTag}"
                        else -> "检查更新"
                    },
                    onClick = {
                        if (updateState.available != null) model.openUpdateDialog()
                        else model.checkForUpdate(manual = true)
                    },
                    style = if (updateState.available != null) GlassButtonStyle.PRIMARY else GlassButtonStyle.SECONDARY,
                    icon = if (updateState.checking) null else if (updateState.available != null) Icons.Rounded.SystemUpdate else Icons.Rounded.Refresh,
                    busy = updateState.checking,
                    enabled = !updateState.checking,
                    minHeight = 44.dp,
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("about_check_update"),
                )

                AnimatedVisibility(
                    visible = updateState.statusHint.isNotBlank(),
                    enter = fadeIn(tween(220, easing = LiquidGlassEasings.Reveal)) + expandVertically(),
                    exit = fadeOut(tween(150, easing = LiquidGlassEasings.OutQuint)) + shrinkVertically(),
                ) {
                    GlassText(
                        text = updateState.statusHint,
                        modifier = Modifier.padding(top = 10.dp),
                        style = GlassTypography.footnote,
                        color = palette.onSurfaceSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            // Section 1: 更新
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "更新")
                GroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                    SettingsActionRow(
                        title = "自动检查更新",
                        icon = Icons.Rounded.History,
                        glyphTone = GlyphTone.SYSTEM,
                        trailingContent = {
                            LiquidSwitch(
                                checked = settings.autoCheckUpdate,
                                onCheckedChange = model.graph.preferences::autoCheckUpdate,
                            )
                        },
                    )
                    InsetDivider(Modifier.padding(start = 44.dp))
                    SettingsActionRow(
                        title = "更新渠道",
                        trailingText = "正式版 · 国内镜像",
                        icon = Icons.AutoMirrored.Rounded.AltRoute,
                        glyphTone = GlyphTone.SYSTEM,
                        trailingIcon = null,
                        onClick = { model.checkForUpdate(manual = true) },
                    )
                }
            }

            // Section 2: 更多
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "更多")
                GroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                    SettingsActionRow(
                        title = "项目",
                        subtitle = "github.com/nihaomaaa/WeChat-Channels-Downloader-for-Android",
                        icon = Icons.Rounded.Code,
                        glyphTone = GlyphTone.SYSTEM,
                        trailingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                        onClick = {
                            openExternal("https://github.com/nihaomaaa/WeChat-Channels-Downloader-for-Android")
                        },
                    )
                    InsetDivider(Modifier.padding(start = 44.dp))
                    SettingsActionRow(
                        title = "作者",
                        subtitle = "nihaomaaa · github.com/nihaomaaa",
                        icon = Icons.Rounded.Person,
                        glyphTone = GlyphTone.CONNECTION,
                        trailingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                        onClick = { openExternal("https://github.com/nihaomaaa") },
                    )
                    InsetDivider(Modifier.padding(start = 44.dp))
                    SettingsActionRow(
                        title = "开源项目与参考",
                        subtitle = "liquid-glass · AndroidLiquidGlass · prism_ui 等",
                        icon = Icons.Rounded.AutoAwesome,
                        glyphTone = GlyphTone.DATA,
                        trailingIcon = Icons.Rounded.ChevronRight,
                        onClick = onOpenCredits,
                    )
                    InsetDivider(Modifier.padding(start = 44.dp))
                    SettingsActionRow(
                        title = "解析网站",
                        subtitle = "sph.miuistore.com",
                        icon = Icons.Rounded.Language,
                        glyphTone = GlyphTone.SETTINGS,
                        trailingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                        onClick = { openExternal("https://sph.miuistore.com/") },
                    )
                }
            }
        }

        LiquidSubpageTopBar(
            title = "关于",
            onBack = onBack,
            backdrop = subpageBackdrop,
            backContentDescription = "返回设置",
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}
