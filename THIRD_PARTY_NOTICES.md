# Third-party notices

The application's own source is MIT licensed. Dependencies retain their own licenses.

| Component | License | Source |
| --- | --- | --- |
| Backdrop 1.0.6 | Apache-2.0, Copyright Kyant | https://github.com/Kyant0/AndroidLiquidGlass/tree/1.0.6 |
| Shapes 1.2.0 | Apache-2.0 | https://github.com/Kyant0/Shapes |
| liquid-glass (optical & spring reference) | MIT, Copyright Bilal Abdullah Gürşen | https://github.com/bilalgursen/liquid-glass |
| prism_ui & FlClash (theme feature layout & HCT style reference; no code copied) | GPL-3.0 | https://github.com/chen08209/prism_ui |
| WeKit (basedata compatibility research reference; no code copied) | GPL-3.0 | https://github.com/Ujhhgtg/WeKit |
| wx_channels_download (protocol & ISAAC64 vector reference; no server/code copied) | MIT (with Commons Clause) | https://github.com/ltaoo/wx_channels_download |
| Miuix 0.8.8 (historical; removed in 2.0.0) | Apache-2.0 | https://github.com/compose-miuix-ui/miuix/tree/v0.8.8 |
| jsoup 1.23.2 (historical 1.1 only; removed from 1.2) | MIT | https://github.com/jhy/jsoup/tree/jsoup-1.23.2 |
| desugar_jdk_libs 2.1.5 | Apache-2.0 / GPLv2 with Classpath Exception (OpenJDK-derived portions) | https://github.com/google/desugar_jdk_libs |
| AndroidX / Jetpack Compose / Material icons | Apache-2.0 | https://android.googlesource.com/platform/frameworks/support/ |
| Kotlin / kotlinx.coroutines | Apache-2.0 | https://github.com/JetBrains/kotlin / https://github.com/Kotlin/kotlinx.coroutines |
| OkHttp / Okio | Apache-2.0 | https://github.com/square/okhttp / https://github.com/square/okio |
| Coil 3.3.0 | Apache-2.0 | https://github.com/coil-kt/coil/tree/3.3.0 |
| Gradle wrapper | Apache-2.0 | https://github.com/gradle/gradle |
| AndroidX Test (tests only) | Apache-2.0 | https://github.com/android/android-test |
| JUnit 4 (tests only) | EPL-1.0 | https://github.com/junit-team/junit4 |
| JSON-java (JVM tests only) | Public domain | https://github.com/stleary/JSON-java |

An Apache-2.0 license copy is included in `app/src/main/assets/licenses/Apache-2.0.txt` and packaged into the APK. Runtime third-party attribution is packaged as `assets/licenses/NOTICE.txt`. The list above includes primary direct dependencies and the Okio runtime dependency; inspect Gradle's dependency report for the complete resolved graph.

Protocol & design research:
- `ltaoo/wx_channels_download` and `Ujhhgtg/WeKit` were referenced solely for protocol research (such as `basedata` protobuf field behavior and standard ISAAC-64 test vectors). Their source code, servers, Xposed hooks, and credentials were not copied or incorporated.
- `chen08209/prism_ui` and `InstallerX-Revived` were visual/feature-organization references only; all Jetpack Compose UI components, HCT color math, and Liquid Glass physics in this repository are independently written in Kotlin following `bilalgursen/liquid-glass` and `Kyant0/AndroidLiquidGlass`.
- This project is not affiliated with Tencent, Apple, Xiaomi, or any referenced upstream project.

## sph.miuistore.com (external service)

User-selected online resolver; not an open-source dependency and not operated by this app. Its current public browser scripts execute from its own origin and are not redistributed in this repository. Response format and prefix processing were independently implemented.
