# WeChat Channels Downloader for Android (V2.2)

[中文简介](README.md) · [中文技术文档](README.zh-CN.md) · English

A free, open-source native Android 10+ downloader for WeChat Channels (微信视频号), built with Kotlin, Jetpack Compose, [`Kyant0/AndroidLiquidGlass` (`backdrop:1.0.6`)](https://github.com/Kyant0/AndroidLiquidGlass), and [`Kyant0/Shapes`](https://github.com/Kyant0/Shapes), with optical & spring interactions following [`bilalgursen/liquid-glass`](https://github.com/bilalgursen/liquid-glass). Author: [nihaomaaa](https://github.com/nihaomaaa).

Runs 100% standalone on regular non-root Android phones — no self-hosted server, no desktop companion proxy, no root or LSPosed required.

## Highlights in V2.2

- **True Original-Quality & 1080p HDR Resolution Fix**:
  - Identified why authenticated Tencent Yuanbao / `finder-preview` links previously resolved only a ~27 MB compressed stream (`X-snsvideoflag=xWT113` with signed `basedata` protobuf `field 1 = 3`).
  - Added `patchBasedata` (strips `X-snsvideoflag` and rewrites `basedata` protobuf `field 1: 3 -> 2` while preserving signature/expiry), multi-anchor probing with `findergetobjecturl`, an `xA2` audio-size collision guard, pure-Kotlin `WxIsaac64` 128 KiB decryption, and per-option `prefixId` isolation across resumed/refreshed downloads.
  - Verified end-to-end on real Android 17 hardware/emulator downloading a `539.59 MB` 1080p HLG HDR master stream (`ARyjADOr6H`) plus two additional 1080p samples (`93.40 MB` and `43.93 MB`).
- **Complete Liquid Glass Theme Studio (`设置 → 主题`)**:
  - Live interactive 9:17 mini phone mockup preview + `Aa` font header + live status pills.
  - Theme Mode (`自动` / `浅色` / `深色`) & Pure Black AMOLED mode (`标准` / `纯黑`).
  - Theme Colors: Android 12+ Material You dynamic wallpaper swatch, 8 curated presets, custom 2D HSV + Hex color picker dialog with side-by-side light/dark previews, long-press edit/delete, and one-tap reset.
  - 4 pure-Kotlin HCT Color Styles (`鲜明` Vivid / `氛围` Tinted / `柔和` Soft / `单色` Monochrome) via a morphing `bilalgursen/liquid-glass` popover menu.
  - Bottom Navigation Bar style (`悬浮` Floating Liquid Glass vs `固定` Docked) and Tab Animation (`滑动` Slide vs `淡入` Fade).
  - 3-tier Liquid Glass optical intensity (`无` None / `标准` Standard / `极致` Ultra) applied consistently across every glass surface, switch, slider, segmented control, bottom bar, popover, dialog, and subpage back button.
  - List Icons (`填充图标` toggle switching between 4-role semantic HCT filled badges and minimal unboxed icons), installed System Font Picker, and 13-step Text Scaling (`跟随系统` / `自定义` `80%–140%` with a new `bilalgursen/liquid-glass` `LiquidSlider`).
- **Reorganized Settings & New About Screen**:
  - Cleanly categorized Settings (`解析与下载` / `设置` / `其他`) with automatic bottom-bar hiding on subpages and unified floating circular Liquid Glass back bars.
  - Dedicated About subpage featuring centered hero branding, `V2.2` & `MIT` badges, update check CTA, `更新` (auto-check & channel) and `更多` (GitHub repo, author, open-source credits, parser website).

## Usage

1. Install the V2.2 APK (Android 10–17).
2. Copy a WeChat Channels share link (`https://weixin.qq.com/sph/...`) and return to the app, or share directly to the app.
3. Choose quality (defaults to highest original master stream), switch to audio-only lossless M4A extraction, or save the original cover image.
4. Files save to the system `Download` directory by default (or any custom SAF folder configured in Settings). History supports playback, sharing, resume/retry, and deletion.

## Build & Test

Requires Android SDK 36 and JDK 17 or JDK 21:

```sh
./gradlew testDebugUnitTest lintDebug
./gradlew assembleDebug assembleRelease
./gradlew connectedDebugAndroidTest
```

On Windows use `.\gradlew.bat`. Output APKs:
- Debug: `app/build/outputs/apk/debug/WeChat-Channels-Downloader-V2.2-debug.apk`
- Release: `app/build/outputs/apk/release/WeChat-Channels-Downloader-V2.2-release.apk`

Release signing credentials are kept outside the repository; see [docs/MAINTENANCE.md](docs/MAINTENANCE.md).

## Architecture

Sources reside under `app/src/main/java/app/streamsave/`:

- `parser/`: `ResolverRouter`, `WebsiteProbe`, `LocalTencentResolver`, `ChannelsResolver`, `TencentStreamSpecs` (`basedata` patching & parallel range probing), `Isaac64Cipher` (pure-Kotlin `WxIsaac64`), `MiuiSiteClient`, `MiuiSiteResolver`, `ResolvedVideoCache`.
- `download/`: `DownloadEngine`, `HttpTransfer`, `MediaLibrary` (MediaStore/SAF publication, lossless AAC->M4A extraction, detailed resolution/HDR inspection), `PrefixMaskStore`, `DownloadDirectory`.
- `data/`: `Preferences` (full theme & app preferences), `HistoryStore` (SQLite), `TencentSession`.
- `update/`: `UpdateChecker` (GitHub Releases with China-accessible mirror failover).
- `ui/glass/`: `HctColorEngine` & `SystemFontCatalog`, `GlassTheme`, `LiquidMotion`, `LiquidBottomBar` (floating + docked), `LiquidControls` (including `LiquidSlider` & `LiquidSubpageTopBar`), `LiquidOverlays`, `LiquidOnboarding`.
- `ui/theme/`: `ThemeScreen`, `ThemeMiniPreview`, `CustomColorDialog`, `FontPickerScreen`.
- `ui/`: `StreamSaveScreen`, `HomeScreen`, `HistoryScreen`, `SettingsScreen`, `AboutScreen`, `CreditsScreen`, `DisclaimerScreen`.

## Privacy & Licensing

- All download history and Yuanbao web sessions stay strictly on-device. Yuanbao cookies are sent exclusively to allowlisted `yuanbao.tencent.com` endpoints and never to third-party parser sites or CDN hosts.
- First-party code is **MIT** licensed; dependencies retain their own licenses. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md), [docs/DESIGN.md](docs/DESIGN.md), [docs/RESOLVER.md](docs/RESOLVER.md), and [docs/VERIFICATION.md](docs/VERIFICATION.md).
- Not affiliated with Apple or Tencent. Download only content you have permission to save and use.
