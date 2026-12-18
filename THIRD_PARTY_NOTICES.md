# Third-party notices

The application's own source is MIT licensed. Dependencies retain their own licenses.

| Component | License | Source |
| --- | --- | --- |
| Backdrop 1.0.6 | Apache-2.0, Copyright Kyant | https://github.com/Kyant0/AndroidLiquidGlass/tree/1.0.6 |
| Shapes 1.2.0 | Apache-2.0 | https://github.com/Kyant0/Shapes |
| liquid-glass (optical reference) | MIT, Copyright Bilal Abdullah Gürşen | https://github.com/bilalgursen/liquid-glass |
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

Protocol research: ltaoo/wx_channels_download is MIT with Commons Clause; its source, worker, decryptor and credentials were not incorporated. Version 1.2 provided a private-server adapter; version 1.3 independently implements the Tencent protocol inside Android and opens official Tencent pages for the user to log in. The 1.2 server remains archived, not required by the app. No upstream identity constants or server source were copied. Token/eid Tencent preview links remain supported. Do not casually copy future upstream code without reviewing its license. InstallerX-Revived and other app screenshots/navigation patterns were design references only; their code is not distributed here. This project is not affiliated with Tencent, Xiaomi, Miuix or those upstream applications.

The adapted liquid navigation files retain their upstream attribution; see ui/liquid/UPSTREAM.md. Full Backdrop Apache-2.0 and jsoup MIT texts are included in APK assets/licenses. Review upstream licenses before changing vendored code.

Private deployment tools (not bundled in the APK): Node.js (https://github.com/nodejs/node, MIT and bundled third-party licenses), Caddy (https://github.com/caddyserver/caddy, Apache-2.0), Cloudflare Workers SDK (https://github.com/cloudflare/workers-sdk, Apache-2.0/MIT by package). These are linked from the in-app credits alongside all direct Android dependencies, build/test tools and actual design/protocol references.

## sph.miuistore.com (1.4 external service)

User-selected online resolver; not an open-source dependency and not operated by this app. Its current public browser scripts execute from its own origin and are not redistributed in this repository. Response format and prefix processing were independently implemented.
