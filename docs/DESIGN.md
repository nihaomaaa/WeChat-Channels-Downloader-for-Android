# Liquid Glass 设计与工程规范（V2.2）

本应用基于 **Jetpack Compose + `Kyant0/AndroidLiquidGlass` (`backdrop:1.0.6`) + `Kyant0/Shapes` (`1.2.0`)** 构建，所有全局交互动效、物理弹簧与玻璃透镜行为严格遵循 [`bilalgursen/liquid-glass`](https://github.com/bilalgursen/liquid-glass)（MIT）规范，并在 V2.2 中引入完整的纯 Kotlin HCT 动态色彩与主题系统。

## 渲染管线、无环架构与三档液态玻璃强度

- **严格无环 `Backdrop` 拓扑**：
  - 根页面滚动内容捕获到 `pageBackdrop`，仅外部同级组件（悬浮底栏 `LiquidBottomBar`、弹出菜单 `LiquidPopoverMenu`、弹窗 `LiquidAlertDialog`、新手引导 `LiquidOnboardingOverlay`）采样 `pageBackdrop`。
  - 所有二级页（`ThemeScreen`、`FontPickerScreen`、`AboutScreen`、`CreditsScreen`、`DisclaimerScreen`）各自拥有独立的 `subpageBackdrop`（仅包住本页滚动列表，由同级悬浮 `LiquidSubpageTopBar` 采样），彻底杜绝 HWUI `RenderNode` 循环引用崩溃。
- **三档液态玻璃强度（设置 → 主题 → 液态玻璃）**：
  - **`无`（`LiquidGlassMode.NONE`）**：关闭实时 `drawBackdrop` 折射与模糊，呈现纯净高对比实体/磨砂表面，仍完整保留 `bilalgursen` 弹簧交互。
  - **`标准`（`LiquidGlassMode.STANDARD`）**：保留实时背景模糊与透镜折射，关闭高开销色散（`chromaticAberration = false`）、深度效应与二次放大捕获。
  - **`极致`（`LiquidGlassMode.ULTRA`，默认）**：完整开启 `vibrancy()` + `blur()` + `lens(..., depthEffect = true, chromaticAberration = true)` + `1.16×` 放大透镜与高光内阴影。
- **系统兼容**：Android 13+（API 33+）完整 GPU 折射，Android 12（API 31–32）模糊降级，Android 10–11（API 29–30）半透明高对比与细描边优雅降级。

## 纯 Kotlin HCT 色彩与主题系统

- **4 套配色风格（`HctColorEngine.kt`）**：
  - `鲜明`（`VIVID`）：保持种子色相与高饱和度，浅色 tone `[35, 60]`、深色 `[50, 75]`，低色度中性表面。
  - `氛围`（`TINTED`，默认）：在鲜明主色基础上为所有背景、卡片、输入槽、底栏与弹窗表面注入柔和种子色染色（`chroma = min(seed.chroma / 6, 10)`）。
  - `柔和`（`SOFT`）：克制低饱和的 TonalSpot 风格主色与状态色。
  - `单色`（`MONOCHROME`）：零色度高对比黑白灰体系。
- **纯黑模式**：仅在深色模式下生效，画布置为 `#000000`，所有容器阶调同步下移并保留原有色相与染色。
- **4 语义角色列表图标（`GlyphFills`）**：支持「填充图标」开关，开启时按 `CONNECTION` / `DATA` / `SETTINGS` / `SYSTEM` 派生活力圆角徽章，关闭时切换为极简无底色描边图标。
- **字体与文本缩放**：通过 `LocalGlassFontFamily` 与根级 `LocalDensity(fontScale = ...)` 实时全局生效，提供 `80%–140%` 13 档 5% 步进自定义缩放。

## 核心组件映射

| 组件 | 源码位置 | 规范特性 |
| --- | --- | --- |
| `HctColorEngine` / `SystemFontCatalog` | `ui/glass/HctColorEngine.kt` | 纯 Kotlin OkLCH/CIE-L* HCT 调色板、4 风格、纯黑、4 角色徽章、Android 12+ 动态取色与系统字体枚举 |
| `LiquidGlassTheme` / `GlassShapes` | `ui/glass/GlassTheme.kt` | 280ms `OutQuint` 全色板平滑动画 + `RoundedCornerStyle.Continuous` 连续超椭圆 |
| `ContinuousSpring` / `DampedDragAnimation` / `glassPullPress` | `ui/glass/LiquidMotion.kt` | `bilalgursen/liquid-glass` 解析弹簧（`Press` / `Slide` / `Drag` / `SwitchSlide` / `Menu*`）、橡皮筋拉扯与按压内光 `InteractiveHighlight` |
| `LiquidBottomBar` / `LiquidDockedBottomBar` | `ui/glass/LiquidBottomBar.kt` | 悬浮液态玻璃胶囊底栏（`1.16×` 放大色散透镜 + 横滑切页）与固定贴底导航栏 |
| `LiquidSegmentedControl` / `LiquidSwitch` / `LiquidSlider` / `LiquidSubpageTopBar` | `ui/glass/LiquidControls.kt` | 零外置 `alpha` 硬件圆角锁定的玻璃透镜分段器、水滴开关、13 档步进折射滑块与悬浮圆形玻璃返回栏 |
| `LiquidPopoverMenu` / `LiquidAlertDialog` | `ui/glass/LiquidOverlays.kt` | 5 弹簧原地生长/缩回菜单（支持左/右对齐）与 38dp 同心圆角弹窗 |
| `ThemeScreen` / `ThemeMiniPreview` / `CustomColorDialog` / `FontPickerScreen` | `ui/theme/` | 1:1 主题定制页、交互式 9:17 迷你预览、浅/深双预览 HSV 取色弹窗与系统字体选择器 |
| `SettingsScreen` / `AboutScreen` | `ui/SettingsScreen.kt`、`ui/AboutScreen.kt` | 「解析与下载 / 设置 / 其他」三分组设置页与独立「关于」子页 |
