# Mori third-party components

Components Mori ships directly. The in-app list is Settings → Giới thiệu → *Giấy phép mã nguồn mở*
(`feature/settings/OpenSourceLicenses.kt`; `LicenseNoticeTest` keeps its versions equal to `gradle/libs.versions.toml`).

Every module of `releaseRuntimeClasspath` (231 at the last scan, UI20 Phase 8) was checked against its POM: Apache-2.0,
BSD, MIT, Go, and Google's SDK terms only; none GPL, AGPL, CC-NC or unknown. No advertising or analytics SDK. From 0.18.0
(owner decision 2026-11-15) Firebase Crashlytics sends crash reports from release builds only, and Firebase Cloud Messaging
receives Mori Admin's push notices on the topics "all" and "plus"; both are in the privacy policy and Data safety.

| Component | Version | URL | Licence | Purpose |
|---|---|---|---|---|
| Jetpack Compose (BOM) | 2026.02.01 | https://developer.android.com/jetpack/compose | Apache-2.0 | UI |
| AndroidX Activity Compose | 1.13.0 | https://developer.android.com/jetpack/androidx/releases/activity | Apache-2.0 | Host, back handling |
| AndroidX CameraX | 1.6.2 | https://developer.android.com/jetpack/androidx/releases/camera | Apache-2.0 | Camera preview and capture |
| AndroidX CameraX Video (`camera-video`) | 1.6.2 | https://developer.android.com/jetpack/androidx/releases/camera | Apache-2.0 | Recording video memories (hold the shutter) |
| Lucide icons (SVGs converted to vector drawables `line_icon_*`; `line_icon_jar` is Mori's own in the same style) | 0.460.0 | https://lucide.dev | ISC | Line icons of the Profile, Settings and Privacy rows, the map rail (`line_icon_compass`) and the Mori+ tiles |
| Unicode Emoji data | 17.0 | https://www.unicode.org/Public/17.0.0/emoji/emoji-test.txt | Unicode License V3 | Fully qualified emoji grouped by category and skin tone. The data and notice ship under `assets/emoji`. |
| AndroidX Media3 ExoPlayer + UI Compose | 1.10.1 | https://developer.android.com/jetpack/androidx/releases/media3 | Apache-2.0 | Playing video memories |
| AndroidX Credentials | 1.6.0 | https://developer.android.com/jetpack/androidx/releases/credentials | Apache-2.0 | Google sign-in |
| AndroidX ProfileInstaller | 1.4.1 | https://developer.android.com/jetpack/androidx/releases/profileinstaller | Apache-2.0 | Installs the baseline profile (AAR 54 KB) |
| Firebase Authentication (BoM 34.19.0) | 24.2.0 | https://firebase.google.com/docs/auth | Android SDK License | Accounts |
| Cloud Firestore (BoM 34.19.0) | 26.6.0 | https://firebase.google.com/docs/firestore | Apache-2.0 | Opt-in sync, Friends, chat |
| Firebase Crashlytics (BoM 34.19.0) | via BoM | https://firebase.google.com/docs/crashlytics | Android SDK License | Crash reports, release builds only |
| Firebase Cloud Messaging (BoM 34.19.0) | via BoM | https://firebase.google.com/docs/cloud-messaging | Android SDK License | Push notices from Mori Admin |
| Google Identity (googleid) | 1.2.0 | https://developer.android.com/identity/sign-in/credential-manager | Android SDK License | Google sign-in token |
| Kotlin standard library | 2.2.10 | https://kotlinlang.org | Apache-2.0 | Language runtime |
| Kotlinx Coroutines Play Services | 1.10.2 (resolved) | https://github.com/Kotlin/kotlinx.coroutines | Apache-2.0 | Awaiting Firebase tasks |
| MapLibre Native Android (OpenGL ES) | 13.7.1 | https://github.com/maplibre/maplibre-native | BSD | Map rendering |
| ZXing Core | 3.5.4 | https://github.com/zxing/zxing/tree/zxing-3.5.4/core | Apache-2.0 | Encode and decode invitation QR codes on device |
| Reorderable | 3.1.0 | https://github.com/Calvin-LL/Reorderable | Apache-2.0 | Photo order drag (AAR 279 KB) |
| Guava | 33.7.2-android | https://github.com/google/guava | Apache-2.0 | Version constraint for GHSA-xxph-c9ww-hj94 |

## Bundled assets

| Asset | Source | Licence | SHA-256 (first 16) |
|---|---|---|---|
| `res/font/inter_regular.otf` | Inter 4.1, https://rsms.me/inter | SIL OFL 1.1 | `a7e791e8f5a0fb02` |
| `res/font/inter_medium.otf` | Inter 4.1 | SIL OFL 1.1 | `99dab2bdcb613c4c` |
| `res/font/inter_semibold.otf` | Inter 4.1 | SIL OFL 1.1 | `8c1990b6012254ea` |
| `res/font/inter_bold.otf` | Inter 4.1 | SIL OFL 1.1 | `1e9dfd6a6e33ac63` |

Colour palettes of "Giao diện của bạn" (`designsystem/MoriLook.kt`, 2026-11-16): colour values only, no files, from
Catppuccin (https://catppuccin.com), Nord (https://www.nordtheme.com), Dracula (https://draculatheme.com), Rosé Pine
(https://rosepinetheme.com), Tokyo Night (https://github.com/enkia/tokyo-night-vscode-theme), Gruvbox
(https://github.com/morhetz/gruvbox), Solarized (https://ethanschoonover.com/solarized), Everforest
(https://github.com/sainnhe/everforest), Kanagawa (https://github.com/rebelot/kanagawa.nvim) and One Dark
(https://github.com/atom/atom/tree/master/packages/one-dark-syntax), each under the MIT License. Mori's own palettes and
backgrounds are original.

No Lottie or Rive files and no third-party animation libraries are used: every animation is Compose or Canvas code in
this repository. Map tiles are © Vietmap, under the owner's Vietmap plan.
