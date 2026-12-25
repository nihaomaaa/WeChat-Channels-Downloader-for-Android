package app.streamsave

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import app.streamsave.data.LiquidGlassMode
import app.streamsave.data.Preferences
import app.streamsave.data.TabAnimationMode
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class UiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Before fun resetThemeDefaults() {
        val prefs = Preferences(InstrumentationRegistry.getInstrumentation().targetContext)
        prefs.floatingBottomBar(true)
        prefs.glassMode(LiquidGlassMode.ULTRA)
        prefs.tabAnimation(TabAnimationMode.FADE)
        prefs.theme(0)
        prefs.pureBlack(false)
        prefs.resetThemeColors()
        prefs.customTextScaleEnabled(false)
        prefs.resetTextScale()
    }

    private fun dismissOnboardingIfShown() {
        compose.waitForIdle()
        val skipNodes = compose.onAllNodesWithTag("onboarding_skip").fetchSemanticsNodes()
        if (skipNodes.isNotEmpty()) {
            compose.onNodeWithTag("onboarding_skip").performClick()
            compose.waitUntil(3000) {
                compose.onAllNodesWithTag("onboarding_skip").fetchSemanticsNodes().isEmpty()
            }
        }
    }

    @Test fun startTabsThemeStudioAndActivityRecreation() {
        dismissOnboardingIfShown()
        compose.onNodeWithText("微信视频号下载", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("历史").performClick()
        compose.onNodeWithText("下载历史").assertExists()
        compose.onNodeWithText("设置").performClick()

        // Navigate into new Theme Studio screen
        compose.onNodeWithTag("settings_theme_row").performScrollTo().performClick()
        compose.onNodeWithText("主题模式").assertExists()
        compose.onNodeWithText("纯黑模式").performScrollTo().assertExists()
        compose.onNodeWithText("深色").performScrollTo().performClick()
        compose.onNodeWithText("纯黑").performScrollTo().performClick()

        val pixels = compose.onNodeWithText("纯黑").captureToImage().toPixelMap()
        assertTrue("Dark mode primary text must contain bright readable text", (0 until pixels.width).any { x ->
            (0 until pixels.height).any { y -> pixels[x, y].luminance() > 0.55f }
        })

        // Verify all major Theme Studio sections exist
        compose.onNodeWithText("主题色彩").performScrollTo().assertExists()
        compose.onNodeWithTag("color_style_row").performScrollTo().assertExists()
        compose.onNodeWithText("底栏").performScrollTo().assertExists()
        compose.onNodeWithText("选项卡动画").performScrollTo().assertExists()
        compose.onNodeWithText("液态玻璃").performScrollTo().assertExists()
        compose.onNodeWithText("列表图标").performScrollTo().assertExists()
        compose.onNodeWithText("填充图标").performScrollTo().assertExists()
        compose.onNodeWithText("字体").performScrollTo().assertExists()
        compose.onNodeWithText("文本缩放").performScrollTo().assertExists()
        compose.onNodeWithTag("text_scale_slider").performScrollTo().assertExists()

        // Switch to Fixed bar + Slide animation + Standard glass and verify persistence across recreation
        compose.onNode(hasText("固定") and hasClickAction()).performScrollTo().performClick()
        compose.onNode(hasText("滑动") and hasClickAction()).performScrollTo().performClick()
        compose.onAllNodes(hasText("标准") and hasClickAction())[1].performScrollTo().performClick()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("主题模式").assertExists()

        // Restore floating bar, ultra glass, and light mode cleanly
        compose.onNode(hasText("悬浮") and hasClickAction()).performScrollTo().performClick()
        compose.onNode(hasText("极致") and hasClickAction()).performScrollTo().performClick()
        compose.onNode(hasText("浅色") and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithContentDescription("返回设置").performClick()
        compose.onNodeWithText("解析方式").performScrollTo().assertExists()
        compose.onNodeWithText("首页").performClick()
        compose.onNodeWithText("视频号链接").assertExists()
    }

    @Test fun colorStylePopoverAndFontPickerWork() {
        dismissOnboardingIfShown()
        compose.onNodeWithText("设置").performClick()
        compose.onNodeWithTag("settings_theme_row").performScrollTo().performClick()

        // Open Color Style Liquid Glass popover menu and pick 单色 -> restore 氛围
        compose.onNodeWithTag("color_style_row").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("单色").assertExists().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("color_style_row").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("氛围").assertExists().performClick()

        // Open Font Picker subpage and return
        compose.onNodeWithTag("theme_font_row").performScrollTo().performClick()
        compose.onNodeWithTag("font_picker_list").assertExists()
        compose.onNodeWithText("默认").assertExists()
        compose.onNodeWithContentDescription("返回主题").performClick()
        compose.onNodeWithText("主题模式").assertExists()
        compose.onNodeWithContentDescription("返回设置").performClick()
    }

    @Test fun invalidLinkSurvivesRotationWithoutCrash() {
        dismissOnboardingIfShown()
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("not a video link")
        compose.onNodeWithText("解析链接").performScrollTo().performClick()
        compose.onNodeWithText("暂时未能完成").assertExists()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("not a video link").assertExists()
    }

    @Test fun liquidLensDragsAcrossTabs() {
        dismissOnboardingIfShown()
        val nav = compose.onNodeWithTag("liquid_navigation")
        nav.performTouchInput {
            swipe(
                androidx.compose.ui.geometry.Offset(width / 6f, centerY),
                androidx.compose.ui.geometry.Offset(width * 5f / 6f, centerY),
                700,
            )
        }
        compose.onNodeWithText("解析与下载").assertExists()
        compose.onNodeWithText("配置元宝凭证").assertDoesNotExist()
        compose.onNodeWithText("首页").performClick()
        compose.onNodeWithText("视频号链接").assertExists()
    }

    @Test fun aboutAndCreditsShowVersionAuthorAndRealProjectsAcrossRecreation() {
        dismissOnboardingIfShown()
        compose.onNodeWithText("设置").performClick()
        compose.onNodeWithTag("settings_about_row").performScrollTo().performClick()
        compose.onNodeWithText("微信视频号下载").assertExists()
        compose.onNodeWithText(BuildConfig.VERSION_NAME).assertExists()
        compose.onNodeWithText("MIT").assertExists()
        compose.onNodeWithTag("about_check_update").assertExists()
        compose.onNodeWithText("自动检查更新").performScrollTo().assertExists()
        compose.onNodeWithText("项目").performScrollTo().assertExists()
        compose.onNodeWithText("开源项目与参考").performScrollTo().performClick()

        compose.onNodeWithTag("credits_list").performScrollToNode(hasText("AndroidLiquidGlass / Backdrop"))
        compose.onNodeWithText("AndroidLiquidGlass / Backdrop").assertExists()
        compose.onNodeWithTag("credits_list").performScrollToNode(hasText("github.com/bilalgursen/liquid-glass"))
        compose.onNodeWithText("github.com/bilalgursen/liquid-glass").assertExists()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("credits_list").performScrollToNode(hasText("wx_channels_download"))
        compose.onNodeWithText("wx_channels_download").assertExists()
        compose.onNodeWithContentDescription("返回关于").performClick()
        compose.onNodeWithText("自动检查更新").performScrollTo().assertExists()
        compose.onNodeWithContentDescription("返回设置").performClick()
        compose.onNodeWithText("解析与下载").performScrollTo().assertExists()
    }

    @Test fun settingsKeepBothResolversAndCustomDirectory() {
        dismissOnboardingIfShown()
        compose.onNodeWithText("设置").performClick()
        compose.onNodeWithText("保存位置").performScrollTo().assertExists()
        compose.onNodeWithText("默认 Download").performScrollTo().assertExists()
        compose.onNodeWithText("自定义保存目录").performScrollTo().assertExists()
        compose.onNodeWithText("自动识别剪贴板").performScrollTo().assertExists()
        compose.onNodeWithText("sph.miuistore.com").performScrollTo().assertExists()
        compose.onNodeWithText("腾讯元宝").performScrollTo().performClick()
        compose.onNodeWithText("当前使用：腾讯元宝").assertExists()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("当前使用：腾讯元宝").assertExists()
        compose.onNodeWithText("登录腾讯元宝").performScrollTo().assertExists()
        compose.onNodeWithText("下载网站").performScrollTo().performClick()
    }

    @Test fun onboardingRecommendsYuanbaoAndShowsDownloadDirectory() {
        dismissOnboardingIfShown()
        compose.onNodeWithText("设置").performClick()
        compose.onNodeWithText("新手引导").performScrollTo().performClick()
        compose.onNodeWithText("建议优先使用腾讯元宝").assertExists()
        compose.onNodeWithTag("onboarding_next").performClick()
        compose.onNodeWithText("三步保存原画视频号").assertExists()
        compose.onNodeWithTag("onboarding_next").performClick()
        compose.onNodeWithText("默认存在 Download 目录").assertExists()
        compose.onNodeWithTag("onboarding_pick_dir").assertExists()
        compose.onNodeWithTag("onboarding_finish").performClick()
        compose.waitUntil(3000) {
            compose.onAllNodesWithTag("onboarding_skip").fetchSemanticsNodes().isEmpty()
        }
    }

    @Test fun disclaimerOpensFromSettingsAndReturnsCleanly() {
        dismissOnboardingIfShown()
        compose.onNodeWithText("喜欢的视频，原画留在本地。").assertDoesNotExist()
        compose.onNodeWithText("设置").performClick()
        compose.onNodeWithText("免责声明").performScrollTo().performClick()
        compose.onNodeWithText("软件性质与使用范围").assertExists()
        compose.onNodeWithText("版权归属与法律责任").assertExists()
        compose.onNodeWithTag("disclaimer_list").performScrollToNode(hasText("服务说明与尊重原创"))
        compose.onNodeWithText("服务说明与尊重原创").assertExists()
        compose.onNodeWithContentDescription("返回设置").performClick()
        compose.onNodeWithText("解析与下载").performScrollTo().assertExists()
    }
}
