# V2.2 验证记录

日期：2026-12-25（北京时间）。版本 `V2.2`，`versionCode = 22`。

## 1. 构建、Lint 与 JVM 单元测试

命令：
```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug assembleRelease
```

- **构建状态**：`BUILD SUCCESSFUL`（Debug APK + R8 混淆压缩 Release APK 均生成通过，Kotlin 编译 **0 警告**）
- **Android Lint**：**0 errors**
- **JVM 单元测试（26/26 全部通过，0 失败，0 跳过）**：
  - `Isaac64AndSpecsTest`：9/9（`basedata` 解码与 `field 1: 3 -> 2` 改写、边界保护、`xA2` 碰撞防护）
  - `Isaac64ReferenceTest`：3/3（`WxIsaac64` 密钥流与参考向量逐比特对齐）
  - `LiquidGlassPhysicsTest`：7/7（`bilalgursen/liquid-glass` 弹簧过冲、速度保持、橡皮筋与平滑插值）
  - `ThemeEngineTest`：4/4（HCT 往返精度、4 种配色风格色度规则、纯黑阶调下移、文本缩放 5% 步进钳制）
  - `QualityAndUpdateTest`：3/3（版本比较、国内加速代理包装、`basedata` 规格解析）

## 2. 真实网络端到端原画下载验收（3 个样本）

环境：Android 17 模拟器 `StreamSave_API37_2`（`emulator-5554`），通过应用内官方腾讯元宝登录执行 `LiveDownloadTest`（`live=true`）+ ISO-BMFF 盒结构完整校验：

| 视频样本 | 解析原画大小 | 媒体属性与完整性结果 |
| --- | --- | --- |
| `https://weixin.qq.com/sph/ARyjADOr6H` | **539.59 MB**（`565,805,528` B；旧版压缩流 `28,365,225` B） | `1080×1920`，`video/dolby-vision`（`hvc1` HEVC Main10，BT.2020 `colorStandard=6`，HLG HDR `colorTransfer=7`）+ `audio/mp4a-latm`；ISO-BMFF 盒总长精确等于 `565,805,528` B（15,818 视频帧 + 11,356 音频帧均完整非空），音轨解码通过（注：AOSP 模拟器本身不含 10-bit Main10/DV 视频解码器） |
| `https://weixin.qq.com/sph/ABGuGHqZkl` | **93.40 MB**（`97,940,628` B） | `1920×1080` AVC + AAC，`IS_PENDING == 0`，片头/片中/90% 位置解码与 ISO-BMFF 校验通过 |
| `https://weixin.qq.com/sph/AzGrUgqzFv` | **43.93 MB**（`46,066,492` B） | `1080×1920` AVC + AAC，`IS_PENDING == 0`，片头/片中/90% 位置解码与 ISO-BMFF 校验通过 |

## 3. Android 17 模拟器全量自动化 UI & 引擎测试（17/17 通过）

命令：`am instrument -w -e class app.streamsave.UiTest,app.streamsave.PipelineTest,app.streamsave.BackgroundTransferTest,app.streamsave.ShareIntentTest,app.streamsave.LoginActivityTest app.streamsave.test/androidx.test.runner.AndroidJUnitRunner`

- `UiTest`：**8/8 PASS**（覆盖三页切换与悬浮底栏拖动手势、「主题」页全部 9 项配置及 Activity 重建持久化、配色风格玻璃弹出菜单、字体选择页、全新「关于」页与版本/MIT/开源致谢跳转、免责声明、3 步新手引导、解析渠道与保存位置）
- `PipelineTest`：**6/6 PASS**（含 ISAAC64 断点续传与无损音频提取）
- `BackgroundTransferTest`：**1/1 PASS**
- `ShareIntentTest`：**1/1 PASS**
- `LoginActivityTest`：**1/1 PASS**
- **崩溃日志（`logcat -b crash`）**：空（**0 崩溃 / 0 ANR**）
- **实机视觉截图核验**：已逐页截取并核验浅色/深色/纯黑主题页、配色风格弹出菜单、自定义取色弹窗、悬浮与固定底栏、分类设置页、关于页与首页。

## 4. 独立运行合规检查

- 检索 `app/src/main/**` 是否包含 `127.0.0.1`、`LSPosed`、`xposed`、`su`、`Runtime.getRuntime().exec`：**0 命中**。
