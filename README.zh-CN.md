# 微信视频号下载（V2.2 技术文档）

[首页简介](README.md) · [English](README.en.md) · 中文

Android 10+ 微信视频号原画视频与纯音频下载工具。作者：[nihaomaaa](https://github.com/nihaomaaa)。技术栈：Kotlin、Jetpack Compose、[`Kyant0/AndroidLiquidGlass` (`backdrop:1.0.6`)](https://github.com/Kyant0/AndroidLiquidGlass)、[`Kyant0/Shapes`](https://github.com/Kyant0/Shapes)，交互与光学弹簧严格遵循 [`bilalgursen/liquid-glass`](https://github.com/bilalgursen/liquid-glass) 规范。

V2.2 在 V2.1 的基础上完成两项核心升级：
1. **原画质解析修复**：针对腾讯元宝 / `finder-preview` 返回的 CDN 链接，移除 `X-snsvideoflag` 并将 `basedata` protobuf 的 `field 1` 从 `3` 安全改写为 `2`（保留签名与有效期），补充 `findergetobjecturl` 多锚点探测、`xA2` 纯音频体积碰撞防护及纯 Kotlin `WxIsaac64` 解密，使普通非 Root 安卓手机即可独立下载上传者原始画质（实测支持 500MB+ 1080p HLG HDR 原画）。
2. **全新 Liquid Glass 主题系统与设置/关于页重构**：新增 1:1 完整「主题」定制页（实时交互迷你预览、自动/浅色/深色、标准/纯黑 OLED、Android 12+ 动态壁纸取色与自定义取色器、4 套纯 Kotlin HCT 配色风格、悬浮/固定底栏、滑动/淡入切换动画、无/标准/极致液态玻璃强度、列表填充图标开关、系统字体选择、80%–140% 步进文本缩放 `LiquidSlider`），并将设置页重组为「解析与下载」「设置」「其他」及全新「关于」子页。

## 使用说明

1. 安装 APK（支持 Android 10–17）。
2. 复制微信视频号分享链接返回 App，或直接通过系统分享菜单转发到本应用。
3. 解析完成后，默认选中上传者最高原画；可自由切换其他清晰度档位、切换「仅下载音频（M4A）」或点击封面右下角「保存封面」。
4. 推荐优先使用腾讯元宝通道：若未登录，通过内置官方页面登录一次即可（登录会话仅保存在本机）。若选择免登录下载网站，网站不可用时将临时自动回退到元宝。
5. 文件默认保存至系统 `Download` 目录，可在「设置 → 保存位置」自定义任意 SAF 目录；历史页支持播放、分享、断点续传/重试和删除。

仅支持可访问的已发布视频；不支持直播。

## 本地构建

使用 Android Studio 打开本目录，安装 Android SDK 36，推荐使用 JDK 17 或 JDK 21：

```powershell
.\gradlew.bat testDebugUnitTest lintDebug
.\gradlew.bat assembleDebug assembleRelease
.\gradlew.bat connectedDebugAndroidTest
```

macOS / Linux 使用 `./gradlew`。产物输出路径：
- Debug APK：`app/build/outputs/apk/debug/WeChat-Channels-Downloader-V2.2-debug.apk`
- Release APK：`app/build/outputs/apk/release/WeChat-Channels-Downloader-V2.2-release.apk`

私人发布签名密钥不进入仓库；正式发布签名参数见 [维护说明](docs/MAINTENANCE.md)。

## 代码结构

Kotlin 源码位于 `app/src/main/java/app/streamsave/`：

| 模块 | 职责 |
| --- | --- |
| `parser/ResolverRouter.kt`、`WebsiteProbe.kt` | 用户通道偏好、网站健康检查（5 秒上限、60 秒防抖）与异常临时回退 |
| `parser/LocalTencentResolver.kt`、`ChannelsResolver.kt`、`login/` | 手机本地腾讯元宝直连解析（`get_parse_result`、`findergetobjecturl`、`finder-preview`）与官方网页登录，严格隔离 Cookie |
| `parser/TencentStreamSpecs.kt`、`Isaac64Cipher.kt` | `basedata` protobuf 解码与 `field 1: 3 -> 2` 原画重写、多锚点并行探针、`xA2` 音频碰撞保护、纯 Kotlin `WxIsaac64` 128 KiB 解密 |
| `parser/MiuiSiteClient.kt`、`MiuiSiteResolver.kt` | 免登录解析网站客户端、域名与格式校验、结果缓存 |
| `download/DownloadEngine.kt`、`HttpTransfer.kt`、`MediaLibrary.kt`、`PrefixMaskStore.kt` | 流式下载与断点续传、按 `prefixId` 隔离文件头解密、无损 AAC/M4A 音轨提取、1080p/HDR 媒体元数据校验、Download/SAF 发布 |
| `data/Preferences.kt`、`HistoryStore.kt`、`TencentSession.kt` | 完整主题与解析偏好持久化、SQLite 下载历史、本机元宝会话状态管理 |
| `update/UpdateChecker.kt` | 自动/手动检查 GitHub Releases 更新（多节点国内镜像容灾） |
| `ui/glass/HctColorEngine.kt`、`GlassTheme.kt`、`LiquidMotion.kt` | 纯 Kotlin HCT 色彩引擎（鲜明/氛围/柔和/单色 + 纯黑 + 4 角色 `GlyphFills` + 系统字体枚举）与 `bilalgursen/liquid-glass` 解析弹簧体系 |
| `ui/glass/LiquidBottomBar.kt`、`LiquidControls.kt`、`LiquidOverlays.kt`、`LiquidOnboarding.kt` | 悬浮与固定底栏、开关、分段器、步进滑块 `LiquidSlider`、5 弹簧生长菜单 `LiquidPopoverMenu`、弹窗、引导与悬浮玻璃顶栏（全组件适配无/标准/极致三档玻璃强度） |
| `ui/theme/` | 「主题」定制页（`ThemeScreen.kt`）、实时预览（`ThemeMiniPreview.kt`）、自定义颜色弹窗（`CustomColorDialog.kt`）与字体选择页（`FontPickerScreen.kt`） |
| `ui/HomeScreen.kt`、`HistoryScreen.kt`、`SettingsScreen.kt`、`AboutScreen.kt`、`CreditsScreen.kt`、`DisclaimerScreen.kt` | 主页面、分类设置页、全新关于页、开源致谢与免责声明 |

## 隐私、维护与许可

- 使用网站解析时，仅将分享链接发送至 `sph.miuistore.com`；使用元宝解析时，仅将请求直接发送至腾讯接口。
- 腾讯登录 Cookie 严格限制在元宝白名单接口，绝不发送给第三方解析站或视频 CDN，也不写入日志。所有登录会话与下载历史仅保存在本机。

相关文档：[设计规范](docs/DESIGN.md) · [解析机制](docs/RESOLVER.md) · [验证记录](docs/VERIFICATION.md) · [维护指南](docs/MAINTENANCE.md) · [第三方许可](THIRD_PARTY_NOTICES.md)

本项目自有代码采用 **MIT** 许可；上游组件保留各自许可。请仅下载你有权保存和使用的视频与音频内容。
