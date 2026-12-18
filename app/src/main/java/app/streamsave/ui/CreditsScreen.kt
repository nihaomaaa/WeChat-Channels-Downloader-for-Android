package app.streamsave.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.streamsave.ui.glass.GlassButtonStyle
import app.streamsave.ui.glass.GlassIcon
import app.streamsave.ui.glass.GlassText
import app.streamsave.ui.glass.GlassTypography
import app.streamsave.ui.glass.GroupedCard
import app.streamsave.ui.glass.LiquidBadge
import app.streamsave.ui.glass.LiquidButton
import app.streamsave.ui.glass.LocalGlassPalette

private data class Credit(
    val name: String,
    val repository: String,
    val license: String,
    val role: String,
)

private val runtimeCredits = listOf(
    Credit("AndroidLiquidGlass / Backdrop", "Kyant0/AndroidLiquidGlass", "Apache-2.0", "Android 原生 120fps Liquid Glass GPU 折射管线、底栏、开关与高光参考"),
    Credit("Shapes", "Kyant0/Shapes", "Apache-2.0", "iOS 连续曲率超椭圆形状（Continuous Superellipse）"),
    Credit("AndroidX / Jetpack Compose", "androidx/androidx", "Apache-2.0", "Android 组件、Compose 与矢量图标"),
    Credit("Kotlin", "JetBrains/kotlin", "Apache-2.0", "语言与标准库"),
    Credit("kotlinx.coroutines", "Kotlin/kotlinx.coroutines", "Apache-2.0", "协程与异步调度"),
    Credit("OkHttp", "square/okhttp", "Apache-2.0", "网络传输；测试使用 MockWebServer"),
    Credit("Okio", "square/okio", "Apache-2.0", "流式 I/O"),
    Credit("Coil", "coil-kt/coil", "Apache-2.0", "异步封面图片加载"),
    Credit("desugar_jdk_libs", "google/desugar_jdk_libs", "Apache-2.0", "Java API 兼容"),
)

private val referenceCredits = listOf(
    Credit("liquid-glass", "bilalgursen/liquid-glass", "MIT", "核心液态玻璃动效规范与弹簧参数参考（GlassMenu 生长形变、GlassDialog 进退场、GlassLens、GlassActionButton、Switch 与 PULL）"),
    Credit("wx_channels_download", "ltaoo/wx_channels_download", "MIT", "视频号协议研究参考；未复制其服务器或解密器"),
    Credit("InstallerX-Revived", "wxxsfxyzm/InstallerX-Revived", "GPL-3.0", "早期视觉参考；未复制其代码"),
)

private val toolingCredits = listOf(
    Credit("Gradle", "gradle/gradle", "Apache-2.0", "构建与 Wrapper"),
    Credit("AndroidX Test", "android/android-test", "Apache-2.0", "设备自动化测试"),
    Credit("JUnit 4", "junit-team/junit4", "EPL-1.0", "单元测试"),
    Credit("JSON-java", "stleary/JSON-java", "Public Domain", "JVM 测试"),
)

@Composable
fun CreditsScreen(back: () -> Unit) {
    val palette = LocalGlassPalette.current
    val context = LocalContext.current
    BackHandler(onBack = back)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("credits_list")
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
        contentPadding = PaddingValues(top = 20.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            LiquidButton(
                text = "返回设置",
                onClick = back,
                style = GlassButtonStyle.SECONDARY,
                icon = Icons.Rounded.ArrowBackIosNew,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                minHeight = 42.dp,
            )
        }
        item {
            Column(
                modifier = Modifier.padding(top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                GlassText("开源项目与参考", style = GlassTypography.title1, color = palette.onBackground)
                Caption("感谢以下开源项目及其维护者。点击卡片可打开 GitHub 仓库，各项目保留原作者与原始许可证。")
            }
        }
        listOf(
            "交互与设计参考" to referenceCredits,
            "运行时组件" to runtimeCredits,
            "构建与测试工具" to toolingCredits,
        ).forEach { (heading, entries) ->
            item {
                GlassText(
                    text = heading,
                    modifier = Modifier.padding(top = 10.dp, start = 4.dp),
                    style = GlassTypography.footnote,
                    color = palette.onSurfaceSecondary,
                )
            }
            items(entries, key = { it.repository }) { item ->
                GroupedCard(
                    contentPadding = PaddingValues(16.dp),
                    onClick = {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${item.repository}")))
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, "没有可打开链接的浏览器", Toast.LENGTH_SHORT).show()
                        } catch (_: SecurityException) {
                            Toast.makeText(context, "系统暂不允许打开此链接", Toast.LENGTH_SHORT).show()
                        }
                    },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassText(
                            text = item.name,
                            modifier = Modifier.weight(1f),
                            style = GlassTypography.headline,
                            color = palette.onSurface,
                        )
                        LiquidBadge(text = item.license)
                    }
                    Caption(item.role)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassText("github.com/${item.repository}", style = GlassTypography.caption, color = palette.primary)
                        GlassIcon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = palette.onSurfaceTertiary,
                        )
                    }
                }
            }
        }
    }
}
