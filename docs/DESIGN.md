# Fusion Liquid Glass 设计与工程规范（v2.0.0）

本应用已完全移除旧版 Miuix 界面层，基于 **Jetpack Compose + Android 13+ AGSL `RuntimeShader` + Kyant0 Backdrop / Shapes** 从零重构，融合两套业界顶级开源方案的核心优势：

1. **光学层（参考 `bilalgursen/liquid-glass`，MIT）**：3D 倒角高度场与梯度法线、曲面倒角折射 + 7 通道光谱色散、周围邻居弧面镜面反射（`MIRROR`）与环境反弹色、3 层内侧体积阴影、6 次幂 Fresnel + 触控偏转高光、底边暖色焦散（Caustic）、幂次保色按压辉光 $L' = L^{1/(1+\text{glow})}$。
2. **物理与动效层（参考 `FlClash / prism_ui`，iOS 27 实测参数）**：可连续重定目标并保留瞬时速度的解析阻尼弹簧引擎（`ContinuousSpring`）、`ElasticPress` 弹性按压（轻触必达 96% 峰值 Commit-to-Peak + UIKit 橡皮筋方向拉伸）、速度与刹车减速度双驱动的果冻透镜形变（`k = 100, ζ = 0.4`）、以及基于多项式平滑并集 SDF（`smin`）的水滴展开/收回菜单（`k = 400 / 165`）。

## 渲染管线与系统兼容

- **Android 13+（API 33+）**：通过 `BackdropEffectScope` 扩展捕获边距（`padding`），将玻璃正下方及四周扩展区域的实时 GPU 纹理直接喂入自定义 AGSL 着色器 `LiquidGlassShaders.OPTICS_AGSL` 与 `LiquidGlassShaders.GOO_PAIR_AGSL`，零 CPU 位图拷贝，支持 120 Hz 流畅渲染。
- **Android 12（API 31–32）**：使用硬件 `RenderEffect.createBlurEffect` + 多层光学 Canvas（方向高光、暖色焦散渐变、触控辉光）优雅降级。
- **Android 10–11（API 29–30）**：使用半透明高对比染色 + 方向性 Fresnel 描边与按压辉光完整运行，保持深浅色可读性。
- **双档画质切换（设置 → 液态玻璃光学画质）**：
  - **极致光学（Ultra，默认）**：全开 7 通道光谱色散、`MIRROR` 周边邻居反射、双层雾度（28% 清晰 + 72% 14dp Vogel 黄金角圆盘模糊）。
  - **流畅标准（Standard）**：关闭光谱色散与周边镜像反射，合并双层雾度为单次模糊，适合老旧低端 GPU 省电运行。

## 核心组件映射

| 组件 | 文件位置 | 融合特性 |
| --- | --- | --- |
| `LiquidGlassTheme` / `GlassShapes` | `ui/glass/GlassTheme.kt` | 深浅色高对比调色板 + 全站 `RoundedCornerStyle.Continuous` 连续超椭圆 |
| `AmbientGlassCanvas` | `ui/glass/AmbientGlassCanvas.kt` | 位于 `layerBackdrop` 内的克制呼吸氛围光场，随页面切换视差流动，让透明玻璃随时有光可折、有色可映 |
| `LiquidGlassShaders` | `ui/glass/LiquidGlassShaders.kt` | `OPTICS_AGSL` + `GOO_PAIR_AGSL` 两大 AGSL 片元着色器 |
| `LiquidGlassSurface` | `ui/glass/LiquidGlassSurface.kt` | 7 套光学材质预设（ClearButton / TintedButton / Card / DockBar / RaisedLens / Modal / InputWell / Badge） |
| `ContinuousSpring` / `ElasticPress` | `ui/glass/LiquidPhysics.kt` | 解析弹簧、Commit-to-Peak 轻触必达峰值、UIKit 橡皮筋拖拽、面积守恒拉伸、幂次辉光 |
| `LiquidGlassBottomDock` | `ui/glass/LiquidBottomDock.kt` | 双层雾度底栏 + `1.16×` 放大炫彩透镜 + 速度/刹车果冻形变 + 甩动预测切换 + 边缘橡皮筋过拖 |
| `LiquidGlassSegmentedControl` | `ui/glass/LiquidGlassComponents.kt` | 抬起化作透明彩虹折射透镜的分段控件，支持按住拖动实时跟随与果冻拉伸 |
| `LiquidGlassSwitch` | `ui/glass/LiquidGlassComponents.kt` | 静止实体胶囊，按压/拖动/切换时抬起为拉长的透明折射液滴透镜 |
| `LiquidGlassActionButton` | `ui/glass/LiquidGlassComponents.kt` | 右侧独立液滴图标在异步准备时丝滑融入主胶囊，完成后脉冲弹出 |
| `LiquidGlassTextField` | `ui/glass/LiquidGlassComponents.kt` | 内凹磨砂玻璃输入槽 + 有文字时从右侧萌发出的独立清空液滴按钮 |
| `LiquidGlassDropletMenu` | `ui/glass/LiquidGlassOverlays.kt` | 首页解析器胶囊点击触发，基于 `GOO_PAIR_AGSL` 平滑并集的水滴梨形展开与独立弹簧收回 |
| `LiquidGlassDialog` | `ui/glass/LiquidGlassOverlays.kt` | iOS 27 临界阻尼 `1.2 → 1.0` 弹出动画 + 整块 34dp 超椭圆磨砂弹窗 `ElasticPress` 弹性按压 |
