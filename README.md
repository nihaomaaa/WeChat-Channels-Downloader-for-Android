# 📱 微信视频号下载器 V2.2

[中文详细文档](README.zh-CN.md) · [English](README.en.md)

一个免费开源的 Android 微信视频号下载工具，把喜欢的视频号视频按你选的画质（含上传者原画 / 1080p HDR）或纯音频 M4A 直接保存到手机本地 🎬

全程在普通非 Root 安卓手机上独立运行，不用自己搭服务器，也不用折腾电脑抓包、LSPosed 或手动复制 Cookie，复制链接点一下就能下。

---

## ✨ 怎么用？

1. 🔗 在微信视频号里点「转发」→ 复制链接（或者直接分享到本应用）
2. 📋 切回 App，会自动识别剪贴板里的链接，也可以手动点「粘贴链接」
3. ⬇️ 点「解析链接」拿到视频后，自由选择画质（默认选中上传者最高原画）、切到「仅下载音频」提取纯音频，或直接点封面右下角「保存封面」
4. 📂 下好的视频默认存在手机的 **`Download` 目录**（和浏览器默认下载文件同一个文件夹），也可以在「设置 → 保存位置」里自定义文件夹；历史记录页支持直接播放、分享、重试和删除

> 💡 **建议优先使用腾讯元宝通道**：免登录的下载网站偶尔会拥堵或维护，腾讯元宝直连更稳、速度更快，且已支持直接解析上传者原画（含 500MB+ 1080p HDR 原画流）；只需在 App 内置的腾讯官方页面登录一次，登录信息仅留在本机。

---

## 🆕 V2.2 更新日志

### 🎞️ 彻底修复腾讯元宝原画质解析（支持 1080p HDR 500MB+ 原画）
- **根因修复**：定位到腾讯元宝 / `finder-preview` 返回的 CDN 链接携带 `X-snsvideoflag=xWT113` 且 `basedata` protobuf 的 `field 1 = 3`，仅去除 `X-snsvideoflag` 仍会回落为约 27 MB 的压缩流。V2.2 新增 `patchBasedata`（移除 `X-snsvideoflag` 并将 `basedata` `field 1` 从 `3` 安全改写为 `2`，完整保留签名与过期字段），直接解锁未加密的上传者原画流（实测示例 1080p HLG HDR 视频从 `27.1 MB` 解锁至 **`539.59 MB`** 完整原画）。
- **多锚点探测与解密加固**：新增 `findergetobjecturl` 并行/回退解析、多锚点并发探测、`xA2` 纯音频体积碰撞防护（防止原画大视频被误判为纯音频），并内置纯 Kotlin `WxIsaac64` 解密与按画质选项隔离的 `prefixId` 断点续传机制。
- **100% 非 Root 安卓独立运行**：全流程集成在 App 内，无需电脑伴侣端、无需 Root 或 LSPosed。

### 🎨 新增全功能「主题」定制中心（严格遵循 `bilalgursen/liquid-glass` 规范）
在「设置 → 主题」中引入完整主题定制功能，所有控件与玻璃交互 100% 遵循 [`bilalgursen/liquid-glass`](https://github.com/bilalgursen/liquid-glass) 物理弹簧与光学折射规范：
- **实时交互预览卡**：左侧 9:17 迷你手机模型支持点击底栏切换、切换选项卡动画时自动演示效果；右侧实时展示 `Aa` 字体名及「配色风格」「悬浮/固定底栏」「文本缩放百分比」三枚状态胶囊。
- **主题模式 & 纯黑模式**：支持 `自动`（浅/深对角拼图预览）、`浅色`、`深色`，以及深色模式下的 `标准` / `纯黑`（AMOLED `#000000` 纯黑画布 + HCT 阶调同步下移）。
- **主题色彩 & 4 种 HCT 配色风格**：
  - 首位支持 **Android 12+ 动态壁纸取色**（带吸管徽标）+ 8 个精选预设色 + `+` **自定义颜色弹窗**（浅/深双实时预览、`#RRGGBB` 输入、2D 饱和度/亮度面板 + 彩虹色相条）；长按任意色块支持**编辑 / 删除**，支持一键恢复默认。
  - 点击「配色风格」原地生长出 5 弹簧液态玻璃弹出菜单，支持 **鲜明 / 氛围 / 柔和 / 单色** 4 套纯 Kotlin HCT 色彩算法。
- **底栏 & 选项卡动画**：支持 `悬浮`（液态玻璃胶囊底栏）与 `固定`（全宽贴底导航栏）自由切换；支持 `滑动` 与 `淡入` 两种页面切换动画。
- **液态玻璃三档强度**：支持 `无` / `标准` / `极致` 三档实时切换，统一联动底栏、分段器、开关、滑块、弹出菜单、弹窗、封面胶囊与二级页返回按钮。
- **列表图标、字体与文本缩放**：
  - 支持「填充图标」开关（在 4 语义角色 HCT 填充圆角徽章与极简无底色图标间切换）。
  - 支持「字体」子页选择「默认」或设备已安装的系统字体，逐项本体预览并全局生效。
  - 支持「文本缩放」（`跟随系统` / `自定义`），内置全新遵循 `bilalgursen/liquid-glass` 规范的步进液态玻璃滑块 `LiquidSlider`（`80%`–`140%`，13 档 5% 步进 + 实时 `Aa` 预览 + 一键重置）。

### 🧭 重新分类「设置」与全新「关于」页面
- **设置主页重新分组**：梳理为 **解析与下载**（解析方式、腾讯网页登录、保存位置、自动识别剪贴板）、**设置**（主题、新手引导、解析网站）、**其他**（免责声明、关于）三大清晰分区；进入二级页面时底栏平滑收起，所有二级页统一配备悬浮圆形液态玻璃返回顶栏。
- **全新「关于」子页**：采用居中主视觉（圆角图标、`V2.2` 与 `MIT` 胶囊、简介与居中「检查更新」按钮），下方清晰划分「更新」（自动检查更新、更新渠道）与「更多」（项目仓库、作者、开源项目与参考、解析网站）。

---

## 🆕 V2.1 更新日志

根据社区反馈补齐了画质选择、单独音频下载与自动检查更新：

- 🎞️ **多画质自由选择（下载网站 + 腾讯元宝双通道均支持）**：解析后自动探测腾讯 CDN 全部可用清晰度与真实文件大小，默认优先选中最高原画，同时提供超清 / 高清 / 标清 / 省流等档位自由切换（显示真实体积与 H.264/H.265 编码）。
- 🎵 **新增单独下载音频（M4A）与保存封面**：一键切到「仅下载音频」无损提取原视频 AAC 音轨为 `.m4a`；封面图右下角悬浮液态玻璃按钮一键保存原图。
- 🔄 **新增自动检查更新（支持国内加速镜像）**：优先走国内可直连的 GitHub 加速镜像（`gh-proxy` / `hk.gh-proxy` / `jsDelivr` 多节点容灾），提供「国内加速下载（推荐）」与「GitHub 原链下载」。
- 🛡️ **新增免责声明与极简界面整理**：新增 Liquid Glass 风格的「免责声明」页面，清理多余解释性小字。

## 🆕 V2.0 更新日志

- 🫧 **全新 Liquid Glass 液态玻璃界面**：参考 [`bilalgursen/liquid-glass`](https://github.com/bilalgursen/liquid-glass) 动效规范与 [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) 原生 GPU 折射管线彻底重构 UI。
- 🎞️ **全链路弹簧过渡动画**：原地生长/缩回的弹出菜单、弹窗进退场、输入框清空液滴与错误轻抖、丝滑深浅变色与景深页面切换。
- 📂 **默认 Download 目录 + 自定义保存位置**：默认保存至系统 `Download` 目录，支持 SAF 自定义任意目录与一键恢复默认。
- 🧭 **内置 3 步 Liquid Glass 新手引导** & 🛠️ **修复 Android 17 渲染崩溃、分段器圆角闪烁与元宝登录页白屏问题**。

---

## 📦 环境与安装说明

- 支持 **Android 10 及以上**（实测兼容至 Android 17，Android 13+ 开启完整 GPU 光学折射）
- 正式安装包：`WeChat-Channels-Downloader-V2.2.apk`（如使用相同正式签名发布，V2.0 / V2.1 老用户可直接覆盖安装；自建 Debug 包与正式签名不同，需先卸载旧版）

---

## 🛠️ 本地构建与测试

需要 Android SDK 36 与 JDK 17/21：

```powershell
.\gradlew.bat testDebugUnitTest lintDebug
.\gradlew.bat assembleDebug assembleRelease
.\gradlew.bat connectedDebugAndroidTest
```

详细架构与维护文档见 [README.zh-CN.md](README.zh-CN.md)、[DESIGN.md](docs/DESIGN.md)、[RESOLVER.md](docs/RESOLVER.md) 与 [VERIFICATION.md](docs/VERIFICATION.md)。

---

## 🙏 开源与致谢

- 作者：[nihaomaaa](https://github.com/nihaomaaa)
- 液态玻璃动效与光学规范参考：[bilalgursen/liquid-glass](https://github.com/bilalgursen/liquid-glass)（MIT）
- Android 原生 Backdrop 实时折射管线：[Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)（Apache-2.0）
- 连续曲率超椭圆形状：[Kyant0/Shapes](https://github.com/Kyant0/Shapes)（Apache-2.0）
- 主题功能结构与 HCT 配色思路参考：[chen08209/prism_ui](https://github.com/chen08209/prism_ui)（GPL-3.0，未复制其代码）
- 视频号协议研究参考：[ltaoo/wx_channels_download](https://github.com/ltaoo/wx_channels_download)（MIT）、[Ujhhgtg/WeKit](https://github.com/Ujhhgtg/WeKit)（GPL-3.0，未复制其代码）

本工具采用 MIT 许可开源，仅用于方便保存自己有权使用的视频内容，所有下载记录和登录状态均只保存在本地手机。
