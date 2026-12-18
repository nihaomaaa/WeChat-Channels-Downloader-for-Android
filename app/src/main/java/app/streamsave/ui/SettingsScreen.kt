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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentPasteGo
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.TipsAndUpdates
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import app.streamsave.ui.glass.GroupedCard
import app.streamsave.ui.glass.InsetDivider
import app.streamsave.ui.glass.LiquidBadge
import app.streamsave.ui.glass.LiquidButton
import app.streamsave.ui.glass.LiquidGlassEasings
import app.streamsave.ui.glass.LiquidSegmentedControl
import app.streamsave.ui.glass.LiquidSwitch
import app.streamsave.ui.glass.LocalGlassPalette
import app.streamsave.ui.glass.SettingsActionRow
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: Settings,
    model: MainViewModel,
    login: () -> Unit,
    pickDirectory: () -> Unit,
    openOnboarding: () -> Unit,
) {
    var credits by rememberSaveable { mutableStateOf(false) }
    // Hoisted above AnimatedContent so pushing Credits & popping back preserves exact scroll offset!
    val settingsScrollState = rememberScrollState()

    AnimatedContent(
        targetState = credits,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            val slideSpec = spring<IntOffset>(dampingRatio = 0.88f, stiffness = 340f)
            val scaleSpec = spring<Float>(dampingRatio = 0.88f, stiffness = 340f)
            if (targetState) {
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
    ) { showingCredits ->
        if (showingCredits) {
            CreditsScreen { credits = false }
        } else {
            SettingsMainContent(
                settings = settings,
                model = model,
                login = login,
                pickDirectory = pickDirectory,
                openOnboarding = openOnboarding,
                scrollState = settingsScrollState,
                onOpenCredits = { credits = true },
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
    scrollState: androidx.compose.foundation.ScrollState,
    onOpenCredits: () -> Unit,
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp)
            .padding(top = 24.dp, bottom = 144.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        GlassText(
            text = "设置",
            style = GlassTypography.largeTitle,
            color = palette.onBackground,
        )

        // Group 1: Appearance & Clipboard
        GroupedCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlassIconBadge(icon = Icons.Rounded.Palette, tint = palette.primary)
                GlassText("外观", style = GlassTypography.headline, color = palette.onSurface)
            }
            LiquidSegmentedControl(
                options = listOf("跟随系统", "浅色", "深色"),
                selectedIndex = settings.theme.coerceIn(0, 2),
                onSelect = model.graph.preferences::theme,
            )

            InsetDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassIconBadge(icon = Icons.Rounded.ContentPasteGo, tint = palette.success)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    GlassText("自动识别剪贴板", style = GlassTypography.bodyMedium, color = palette.onSurface)
                    GlassText(
                        text = "回到应用时识别视频号链接",
                        style = GlassTypography.footnote,
                        color = palette.onSurfaceSecondary,
                    )
                }
                LiquidSwitch(
                    checked = settings.clipboard,
                    onCheckedChange = model.graph.preferences::clipboard,
                )
            }
        }

        // Group 2: Resolver Channel (Header + Status Pill symmetrically aligned!)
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
                    GlassIconBadge(icon = Icons.Rounded.Hub, tint = palette.primary)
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
            Caption("建议优先使用「腾讯元宝」通道，直连更稳定；下载网站打不开时也会自动切到元宝。")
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

        // Group 3: Tencent Session
        TencentSessionPanel(model, login)

        // Group 4: Custom Download Directory (Defaults to Android Download folder)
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
                    GlassIconBadge(icon = Icons.Rounded.FolderOpen, tint = palette.success)
                    GlassText("保存位置", style = GlassTypography.headline, color = palette.onSurface)
                }
                LiquidBadge(
                    text = if (settings.hasCustomDownloadDir) "自定义目录" else "默认 Download",
                    dotColor = if (settings.hasCustomDownloadDir) palette.primary else palette.success,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                GlassText(
                    text = settings.downloadDirLabel,
                    style = GlassTypography.bodyMedium,
                    color = palette.onSurface,
                )
                Caption(
                    if (settings.hasCustomDownloadDir) {
                        "新下载的视频将直接保存到你选择的目录，随时可一键恢复默认。"
                    } else {
                        "默认保存到安卓系统 Download 目录（与浏览器默认下载位置一致）。"
                    },
                )
            }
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
        }

        // Group 5: Parsing, Guide & About (Refined Apple Inset Grouped Rows with Icon Badges)
        GroupedCard {
            GlassText("解析与关于", style = GlassTypography.headline, color = palette.onSurface)
            SettingsActionRow(
                title = "新手引导",
                subtitle = "优先元宝推荐与自定义保存目录说明",
                trailingText = "查看",
                icon = Icons.Rounded.TipsAndUpdates,
                iconTint = palette.primary,
                onClick = openOnboarding,
            )
            InsetDivider(Modifier.padding(start = 44.dp))
            SettingsActionRow(
                title = "解析网站",
                subtitle = "sph.miuistore.com",
                trailingText = "打开",
                icon = Icons.Rounded.Language,
                iconTint = palette.primary,
                onClick = { openExternal("https://sph.miuistore.com/") },
            )
            InsetDivider(Modifier.padding(start = 44.dp))
            SettingsActionRow(
                title = "作者：nihaomaaa · GitHub",
                trailingText = BuildConfig.VERSION_NAME,
                icon = Icons.Rounded.Code,
                iconTint = palette.onSurfaceSecondary,
                onClick = { openExternal("https://github.com/nihaomaaa") },
            )
            InsetDivider(Modifier.padding(start = 44.dp))
            SettingsActionRow(
                title = "开源项目与参考",
                subtitle = "液态玻璃动效与开源组件许可",
                icon = Icons.Rounded.AutoAwesome,
                iconTint = palette.warning,
                onClick = onOpenCredits,
            )
        }
    }
}
