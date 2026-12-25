package app.streamsave.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.streamsave.ui.glass.GlassIconBadge
import app.streamsave.ui.glass.GlassText
import app.streamsave.ui.glass.GlassTypography
import app.streamsave.ui.glass.GroupedCard
import app.streamsave.ui.glass.LiquidSubpageTopBar
import app.streamsave.ui.glass.LocalGlassPalette
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

private data class DisclaimerSection(
    val title: String,
    val body: String,
    val icon: ImageVector,
    val tintSelector: (app.streamsave.ui.glass.GlassColorPalette) -> Color,
)

private val disclaimerSections = listOf(
    DisclaimerSection(
        title = "软件性质与使用范围",
        body = "本软件为免费、开源的个人学习与技术交流工具，仅用于辅助保存您拥有合法权利或已获得原作者明确授权的视频、音频及封面素材。请勿将本软件用于任何商业盈利、盗版搬运、批量抓取或侵犯他人合法权益的用途。",
        icon = Icons.Rounded.Info,
        tintSelector = { it.primary },
    ),
    DisclaimerSection(
        title = "版权归属与法律责任",
        body = "通过本软件获取的所有视频、音频及图片内容的著作权、肖像权、隐私权及其他知识产权均归原作者及原平台所有。使用者应严格遵守《中华人民共和国著作权法》及相关法律法规，因违规下载、二次传播或不当使用引发的一切法律责任与纠纷均由使用者自行承担，软件作者不承担任何直接或连带责任。",
        icon = Icons.Rounded.Gavel,
        tintSelector = { it.warning },
    ),
    DisclaimerSection(
        title = "非官方独立声明",
        body = "本软件为独立开源项目，与腾讯公司、微信、微信视频号、腾讯元宝及任何第三方解析网站均无隶属、合作、赞助或官方授权关系。文中涉及的产品名称、商标与标识均归其各自权利人所有。",
        icon = Icons.Rounded.VerifiedUser,
        tintSelector = { it.onSurfaceSecondary },
    ),
    DisclaimerSection(
        title = "隐私保护与本地数据",
        body = "本软件完全在您的设备本地运行，不设作者后台服务器，不收集、不追踪、不上传任何账号密码、登录 Cookie、剪贴板内容或下载历史。所有网页登录会话与已保存文件仅留存在您的本机存储中，您可随时在设置中一键清除。",
        icon = Icons.Rounded.Lock,
        tintSelector = { it.success },
    ),
    DisclaimerSection(
        title = "服务说明与尊重原创",
        body = "解析功能依赖相关平台的公开页面结构或第三方接口，若因平台策略调整、接口变动或网络原因导致部分功能失效，本软件不提供持续可用性担保。请尊重原创作者劳动成果；如相关内容涉及版权异议或权利人要求，请立即停止使用并删除本地文件。",
        icon = Icons.Rounded.Shield,
        tintSelector = { it.primary },
    ),
)

@Composable
fun DisclaimerScreen(back: () -> Unit) {
    val palette = LocalGlassPalette.current
    BackHandler(onBack = back)
    val subpageBackdrop = rememberLayerBackdrop()

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(subpageBackdrop)
                .background(palette.background)
                .testTag("disclaimer_list")
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            contentPadding = PaddingValues(top = 74.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(disclaimerSections, key = { it.title }) { section ->
                GroupedCard(contentPadding = PaddingValues(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GlassIconBadge(
                            icon = section.icon,
                            tint = section.tintSelector(palette),
                            size = 34.dp,
                            iconSize = 18.dp,
                            respectFilledPreference = true,
                        )
                        GlassText(
                            text = section.title,
                            style = GlassTypography.headline,
                            color = palette.onSurface,
                        )
                    }
                    GlassText(
                        text = section.body,
                        style = GlassTypography.subheadline,
                        color = palette.onSurfaceSecondary,
                    )
                }
            }
        }

        LiquidSubpageTopBar(
            title = "免责声明",
            onBack = back,
            backdrop = subpageBackdrop,
            backContentDescription = "返回设置",
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}
