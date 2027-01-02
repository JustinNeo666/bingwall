# bingwall — Bing Daily Wallpaper / 必应每日壁纸

> [!TIP]
> 🎨 **想先体验界面？本仓库提供 UI Demo 2.3.1，可直接下载安装体验！**
> 独立包名与签名，可与正式版共存，不会覆盖正式版或改动你的壁纸；界面与交互同正式版 2.3.1，支持 MD3E / MIUIX（Android 12+，操作模拟数据）。
> 👉 **[下载 UI Demo APK](https://github.com/JustinNeo666/bingwall/releases/download/v2.3.1/BingWall-UI-Demo-2.3.1.apk)**
> Demo 使用与正式版相同的第三方组件，完整声明见 [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md)，Demo APK 内也附带同一份。
>
> 🎨 **Want to try the UI first? Download BingWall UI Demo 2.3.1!**
> Independent package name and signing key; installs alongside the official app without replacing it or changing your wallpaper. Same UI and interactions as official 2.3.1, with MD3E and MIUIX (Android 12+, simulated data).
> 👉 **[Download UI Demo APK](https://github.com/JustinNeo666/bingwall/releases/download/v2.3.1/BingWall-UI-Demo-2.3.1.apk)**
> The Demo uses the same third-party components as the official app; full notices are in [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md) and are bundled in the Demo APK as well.

[English](#english) | [简体中文](#简体中文)

## English

Bring the daily Bing wallpaper to your Android device automatically, or pick one manually from Bing's history. Works with root (Magisk module) and without root.

Current version: **2.3.1** (versionCode `20031`, GitHub release)<br>
Author: **JustinNeo**  
Licence: [MIT](LICENSE)

### Features

- **Daily auto-update**: applies the Bing wallpaper daily at 00:00:03 in the selected market's local time (Asia/Shanghai for Mainland China, Europe/London with DST for the United Kingdom); retries on failure using only that market, uses backup alarms and reschedules after boot/time/region changes; catches up on today's missing wallpaper when the app is opened.
- **Market-local dates**: displayed dates, the applied date, retry budgets and daily cache target use the selected market's local calendar date, derived from Bing's UTC `fullstartdate`.
- **Manual selection**: browse Bing wallpaper history; apply one or many, select all, cache all qualities, and delete old cache entries.
- **Multi-quality cache**: fill-screen / landscape original / portrait 1080×1920; saves the wallpaper title, copyright, host, and urlbase when caching.
- **Apply targets**: home screen, lock screen, or both; home and lock screen can keep separate selections and rotate independently.
- **Auto cache**: after an upgrade, caches about 15 days of the current Bing history in all qualities (one-shot best-effort; no endless background retries). When auto cache is enabled, the app also caches each day's current image in all three qualities, including in manual-wallpaper mode, without replacing the current manual wallpaper. While the app is actually in the foreground it may retry until complete; in the background it makes at most three attempts per market day, five minutes apart.
- **UI**: MIUIX-based Compose UI is the default for fresh installs and upgrades from 2.2.0. The previous Material 3 Expressive (MD3E) interface is retained and can be selected in Settings → Interface style. MIUIX includes its own appearance settings (colour mode, Monet, key colour, palette style, colour spec, pure black and blur); light/dark and predictive back are supported. Blur/glass effects require Android 13+ and fall back on older devices. Both interfaces use the same real app logic. 2.3.1 adds open/close animation to every MIUIX `WindowDialog`, a Done/Next label for single/multiple manual selections, a 1 minute–24 hour manual rotation interval, and Settings button-layout fixes. The Done/Next label and Settings button fixes apply to both interface styles.
- **Country and region**: Settings offers only **Mainland China** and **United Kingdom**. The choice is mandatory on first launch after a fresh install or upgrade, and it binds the app UI language (Simplified Chinese or British English), Bing market (zh-CN or en-GB), wallpaper title/copyright language and daily time zone. The UK market uses www.bing.com + en-GB; China keeps the Chinese Bing route + zh-CN; wrong-market data is not accepted.
- **Localized cached titles**: each cached entry keeps a Chinese and a British English title/copyright. Titles are refreshed by matching the Bing OHR image identity against the current market history; if no title exists for the current region, the app shows Cached wallpaper / 已缓存壁纸 instead of the other language's title. No machine translation is used.
- **Bilingual module prompts**: Magisk installer, Action, CLI, status and self-test prompts are always printed in Simplified Chinese and English; log bodies are not translated.
- **Dual-screen switch**: when the target is home + lock screen, the home screen is applied first and the lock screen immediately after; no 5-second wait.
- **Background permissions**: checks battery optimisation and OEM auto-start; AOSP-like systems without an OEM auto-start entry only require battery optimisation; the permission dialog supports “Don't remind again”.
- **Magisk module**: configures appops, Doze whitelist, and standby bucket; provides a module Action button and daemon; module scripts stay compatible with 1.2.x.
- **Upgrade compatible**: package `com.bingwall` and the signing certificate match 1.x; the same-signed APK can be installed over 1.2.3/1.2.4, 2.0.0, internal 2.1.0 builds, 2.2.0 and 2.3.0, keeping old settings and manual cache. 2.3.0 defaults to MIUIX after an upgrade (2.2.0 had no style preference); MD3E remains selectable in Settings. 2.3.1 is a UI/fix release on top of 2.3.0. 2.2.0's legacy cache/state date-key migration is unchanged; back up app data before upgrading if you may roll back.

### Release artifacts (2.3.1)

2.3.1 is the latest GitHub release (`v2.3.1`), following 2.3.0 (`v2.3.0`). Compared with 2.3.0, 2.3.1 adds enter/exit animation to every MIUIX `WindowDialog` (including waiting for the apply-target close animation before opening the interval dialog), shows Done for a single-wallpaper apply and Next for multiple selections, changes the MIUIX manual rotation interval range to 1 minute–24 hours, and fixes the “Restore automatic updates” and background-permission button layouts in both interface styles.

GitHub release: https://github.com/JustinNeo666/bingwall/releases/tag/v2.3.1

- Non-root: `BingWall-App-2.3.1.apk`, install directly.
- Root: `BingWall-Magisk-2.3.1.zip`, flash in Magisk. The module embeds the same APK and configures background permissions; reboot after flashing.
- Source: `bingwall-2.3.1-source.zip`.
- Checksums: `SHA256SUMS.txt`.
- Third-party notices: `THIRD-PARTY-NOTICES.md` (also bundled in the APK under `assets/licenses/` and in the source package).
- UI Demo (optional, try the interface first): `BingWall-UI-Demo-2.3.1.apk` — standalone UI Demo (`com.bingwall.composedemo`, independent signing key, Android 12+, simulated data). It installs alongside the official app and does not replace it; the same third-party notices are bundled at `assets/licenses/THIRD-PARTY-NOTICES.md`.

Requirements: Android 7.0+ (minSdk 24). targetSdk stays at 30 to preserve the 1.x exact-alarm and background behaviour.

#### Upgrade, signing and rollback notes

- Non-root: install the new APK over the old one (same package and signature); data is preserved.
- Root: flash the new module zip in Magisk; the module reinstalls the embedded APK.
- Back up the old app/module and data before upgrading to 2.3.1.
- Release builds are signed with the project's own signing key. APKs built from source with a different key cannot be installed over the release package.
- 2.3.1 changes neither the package name nor the signing key; 2.3.0 data and cache are kept, and rolling back to 2.3.0 keeps the app data. For an exact rollback to versions before 2.2.0, restore the pre-2.2.0 app-data backup together with the matching APK/module zip. 2.3.0 is the previous GitHub release; 2.3.1 is the latest release.

### Build

Requirements:

- JDK 17
- Android SDK Platform 37.1 (`compileSdk 37` + `compileSdkMinor 1`)
- Gradle 9.3.1
- Python 3 (packaging script)

Run from the repository root:

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
gradle --no-daemon --console=plain :app:assembleRelease
python3 package-release.py --skip-build
```

The packaging script can also invoke Gradle itself:

```bash
python3 package-release.py --gradle /path/to/gradle
```

`package-release.py` will:

1. copy the release APK to `out/BingWall-App-<version>.apk`;
2. put the same APK into the module at `bin/BingWall.apk` and create `out/BingWall-Magisk-<version>.zip`;
3. verify that the APK inside the module has the same SHA-256 as the release APK;
4. write `out/SHA256SUMS.txt`.

Options:

- `--apk <path>`: package an existing APK without running Gradle;
- `--skip-build`: do not run Gradle; use the existing APK under `app/build/outputs/apk/release/`;
- `--include-source`: generate a clean source zip with `git archive` and add it to the checksums (requires a clean working tree);
- `--aapt2 <path>`: specify aapt2 to verify the APK package/version; if it cannot be found, verification is skipped with a warning.

PowerShell users can also run `package-release.ps1` (which calls the same Python script).

#### Signing configuration

The repository **does not contain** the signing private key. To build an installable release APK:

1. copy `keystore.properties.example` to `keystore.properties`;
2. fill in the keystore path, alias, and passwords;
3. put the keystore file under `keystore/`.

`keystore/` and `keystore.properties` are ignored by `.gitignore`. Without `keystore.properties`, the release build produces an unsigned APK and the debug build uses Gradle's default debug signing. **Never commit a real keystore or password.**

### Project structure

```text
app/                      Android app (Kotlin/Compose UI + 1.2.x Java business layer)
module/                   Magisk module template (scripts keep 1.2.4 behaviour)
docs/                     release notes, version history, code audit report
package-release.py        cross-platform packaging script
package-release.ps1       PowerShell wrapper (calls the Python script)
keystore.properties.example
LICENSE
THIRD-PARTY-NOTICES.md   third-party attribution and licence texts
```

Main sources:

- `app/src/main/java/com/bingwall/BingWallRoot.kt`: entry point and MIUIX/MD3E style switch
- `app/src/main/java/com/bingwall/BingWallApp.kt`: Material 3 Expressive (MD3E) UI
- `app/src/main/java/com/bingwall/BingWallMiuixApp.kt` and `Miuix*.kt`: MIUIX UI, theme and appearance settings
- `app/src/main/java/com/bingwall/AppController.kt`: UI state and action controller
- `app/src/main/java/com/bingwall/*.java`: 1.2.4 business layer (updates, alarms, manual cache, wallpaper setting, etc.)
- `app/src/main/java/com/bingwall/L10n.kt` and `BingWallApplication.kt`: region-bound locale resolution, the background-safe localisation helper, foreground tracking and daily-cache lifecycle hooks
- `app/src/main/java/com/bingwall/DailyCacheJobService.java`: foreground/background daily auto-cache retry scheduling
- `app/src/main/res/values/strings.xml` and `values-zh-rCN/strings.xml`: British English and Simplified Chinese strings
- `module/`: Magisk module scripts and metadata

### Documentation

- [2.3.1 release notes](docs/更新说明-2.3.1.md)
- [2.3.0 release notes](docs/更新说明-2.3.0.md)
- [2.2.0 release notes](docs/更新说明-2.2.0.md)
- [2.0.0 release notes](docs/更新说明-2.0.0.md)
- [Version history](docs/版本记录.md)
- Internal build, never published: [2.1.0 internal build notes](docs/更新说明-2.1.0.md)
- [Code audit report](docs/代码审计报告.md)

### Known notes

- The app supports Simplified Chinese and British English, bound to the selected country/region. The UK region uses the `en-GB` Bing market; the mainland China region uses `zh-CN`.
- On a mainland-China network, Bing may force UK requests back to Chinese data. The app does not bypass this and rejects wrong-market data; UK titles/images may be unavailable or show `Cached wallpaper`.
- Old cached images keep their Chinese titles and may receive British English titles only from current `en-GB` history. If no title is available for the selected region, the localized `Cached wallpaper` / `已缓存壁纸` placeholder is shown; titles are not translated.
- 2.3.0 keeps 2.2.0's in-place migration of legacy date keys and cache files; back up app data before upgrading and restore the backup as well as the APK/module zip when rolling back before 2.2.0.
- A last-result line written by an older version or in another language is not machine-translated; the Home page labels it as recorded in another language until the next update.
- Magisk module prompts are bilingual; log bodies and app data returned by the ContentProvider are not translated.
- MIUIX is the default interface in 2.3.0; MD3E remains selectable in Settings. Blur/glass effects need Android 13 (API 33)+ and automatically fall back on older supported Android versions.
- The APK is about 1.7 MB because of Compose UI and MIUIX (1.x was about 57 KB).
- targetSdk remains 30; this is not suitable for Google Play.
- If Android 17 removes the battery optimisation page, regular users may have no manual whitelist entry; the root module can still configure it with `deviceidle whitelist`.
- Background auto-start and lock-screen wallpaper behaviour varies by ROM/vendor; AOSP-like systems with no OEM auto-start entry only need battery optimisation.
- Some legacy 1.2.x business-layer behaviour (retry policy, some OEM compatibility) is kept as-is to avoid affecting stability.

### Licence

[MIT Licence](LICENSE) © 2026 JustinNeo

### Credits / Third-party notices

- **[Miuix](https://github.com/compose-miuix-ui/miuix)** — the Compose Multiplatform UI library used for the MIUIX interface (version `0.9.5-rc06`); created and maintained by **YuKongA** and `compose-miuix-ui` contributors, licensed under **Apache License 2.0**. Copyright 2025, compose-miuix-ui contributors.
- **[AndroidX / Jetpack Compose / Material 3](https://developer.android.com/jetpack/androidx)** — Google's AndroidX libraries implementing the MD3E interface; Copyright The Android Open Source Project and contributors, licensed under **Apache License 2.0**.
- **[MaterialKolor](https://github.com/jordond/materialkolor)** (`com.materialkolor:material-color-utilities:6.1.0`) — dynamic Material 3 colour utilities by **Jordon de Hoog**; MIT License (Copyright (c) 2026 Jordon de Hoog) and Apache License 2.0 (upstream Material Color Utilities).
- See [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md) for attribution and the full license texts; the same notices are packaged in the APK under `assets/licenses/THIRD-PARTY-NOTICES.md`.
- The same third-party notices apply to the UI Demo, and its APK also bundles them under `assets/licenses/THIRD-PARTY-NOTICES.md`.

---

## 简体中文

自动应用每日必应壁纸，也可以手动从必应历史中挑选壁纸。支持 root（Magisk 模块）和免 root 两种用法。

当前版本：**2.3.1**（versionCode `20031`，GitHub 正式发布）<br>
作者：**JustinNeo**  
许可证：[MIT](LICENSE)

### 功能

- **每日自动更新**：在所选市场当地 0 点 + 3 秒自动更新（中国大陆 `Asia/Shanghai`，英国 `Europe/London` 并自动处理夏令时）；失败后只按同一市场重试，使用备份闹钟，开机/时区/地区变化后重新排程；打开 App 时会补更当天缺失的壁纸。
- **市场当地日期**：首页/手动列表日期、已应用日期、重试预算和每日缓存目标都使用所选市场的当地日期（由必应 UTC `fullstartdate` 换算）。
- **手动选择**：浏览必应历史壁纸，支持单张应用、多张轮换、全选、缓存全部画质、删除旧缓存。
- **多画质缓存**：填满屏幕 / 横版原图 / 竖版 1080×1920；缓存图片时同时保存壁纸名称、版权和来源信息。
- **应用位置**：主屏、锁屏或两者；主屏/锁屏可以分别保存选择并独立轮换。
- **自动缓存**：升级后自动缓存必应当前历史约 15 天的全部画质（一次性尽力而为，不无限后台重试）；自动缓存开启时，每天还会缓存所选市场当天壁纸的三种画质并保存标题/版权，手动壁纸模式下同样执行且不替换当前手动壁纸。App 真正在前台时可以一直重试到完成；退到后台后每个市场日最多三次，每次间隔五分钟。
- **界面**：采用 UI Demo 的 MIUIX Compose UI 作为默认界面；全新安装或从 2.2.0 升级后直接进入 MIUIX。原 Material 3 Expressive（MD3E）界面保留，可在设置 → 界面风格中切换。MIUIX 提供外观设置（颜色模式、莫奈取色、主题色、调色板、颜色规范、纯黑、模糊）；支持深色/浅色和预测式返回。模糊/玻璃效果需要 Android 13+，旧版本自动降级；两种界面共用真实功能逻辑。2.3.1 为所有 MIUIX `WindowDialog` 增加打开/关闭动画，为单张/多张手动选择分别显示“完成”/“下一步”，手动轮换间隔改为 1 分钟～24 小时，并修复设置页按钮布局；“完成”/“下一步”和设置页按钮修复在 MIUIX、MD3E 两种界面中同步生效。
- **国家与地区**：设置页只提供**中国大陆**与**英国**。全新安装或升级后首次打开必须选择，并与界面语言（简体中文/英式英语）、必应市场（zh-CN/en-GB）、壁纸标题/版权语言及每日换图时区强绑定。英国区使用 www.bing.com + en-GB；中国区继续使用中国区路由 + zh-CN；不接受错市场数据。
- **按地区保存缓存标题**：每个缓存条目分别保存中文与英式英语标题/版权。切换地区时按必应 OHR 图片标识从当前市场历史刷新；当前地区没有标题时显示 `Cached wallpaper` / `已缓存壁纸`，不回退显示另一种语言的旧标题；不做机器翻译。
- **模块提示双语**：Magisk 安装器、操作按钮、命令行、状态和自检提示始终同时输出简体中文与英文；日志正文不翻译。
- **双屏切换**：目标为主屏 + 锁屏时，先换主屏、立即换锁屏，不再等待 5 秒。
- **后台权限**：检测电池优化和厂商自启动；没有厂商自启动入口的类原生系统只检查电池优化；权限弹窗支持“不再提示”。
- **Magisk 模块**：配置 appops、Doze 白名单、standby bucket，提供模块 Action 按钮和 daemon；模块脚本与 1.2.x 保持兼容。
- **升级兼容**：包名 `com.bingwall`、签名与 1.x 一致；同签名 APK 可覆盖安装 1.2.3/1.2.4、2.0.0（以及内部 2.1.0 构建）、2.2.0 和 2.3.0，旧设置和手动缓存保留。2.3.0 升级后默认使用 MIUIX（2.2.0 没有界面风格设置），MD3E 仍可在设置中选择。2.3.1 是在 2.3.0 之上的 UI/修复版本。2.2.0 的旧缓存/状态日期键迁移逻辑不变；如可能回滚，请先备份 App 数据。

### 2.3.1 发布产物

2.3.1 已作为 GitHub 正式版发布（`v2.3.1`），上一个版本是 2.3.0（`v2.3.0`）。与 2.3.0 相比，2.3.1 为所有 MIUIX `WindowDialog` 增加了打开/关闭动画（其中“应用位置”会先等关闭动画结束再打开“应用间隔”），单张壁纸应用时按钮显示“完成”、多张显示“下一步”，MIUIX 手动轮换间隔范围改为 1 分钟～24 小时，并修复两种界面中的“恢复自动更新”和后台权限按钮布局。

GitHub 发布：https://github.com/JustinNeo666/bingwall/releases/tag/v2.3.1

- 免 root：`BingWall-App-2.3.1.apk`，直接安装。
- root：`BingWall-Magisk-2.3.1.zip`，在 Magisk 中刷入。模块内置同一个 APK，并配置后台权限；刷入后重启即可。
- 源码包：`bingwall-2.3.1-source.zip`。
- 校验文件：`SHA256SUMS.txt`。
- 第三方许可声明：`THIRD-PARTY-NOTICES.md`（同时打包在 APK 的 `assets/licenses/` 与源码包中）。
- UI Demo（可选，先体验界面）：`BingWall-UI-Demo-2.3.1.apk`，独立 UI Demo（包名 `com.bingwall.composedemo`、独立签名、Android 12+、模拟数据），可与正式版共存、不覆盖正式版；第三方声明同样内置在 APK 的 `assets/licenses/THIRD-PARTY-NOTICES.md`。

系统要求：Android 7.0+（minSdk 24）。targetSdk 保持 30，用于保留 1.x 的精确闹钟和后台行为。

#### 升级、签名与回滚说明

- 免 root：用新 APK 覆盖安装（相同包名和签名），数据保留。
- root：用 Magisk 刷入新模块 zip，模块会重新安装内置 APK。
- 升级到 2.3.1 前建议先备份旧 App/模块和数据。
- 发布包使用项目自己的签名密钥签名；从源码自行构建的包签名不同，不能覆盖安装发布包。
- 2.3.1 不改变包名和签名密钥，2.3.0 的数据与缓存保留，回退到 2.3.0 也会保留 App 数据。若要完整回退到 2.2.0 之前的版本，请同时恢复升级前的 App 数据备份与对应 APK/模块 zip。2.3.0 是上一个 GitHub 发布版本；2.3.1 是最新正式版。

### 构建

依赖：

- JDK 17
- Android SDK Platform 37.1（compileSdk 37 + compileSdkMinor 1）
- Gradle 9.3.1
- Python 3（打包脚本）

在仓库根目录执行：

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
gradle --no-daemon --console=plain :app:assembleRelease
python3 package-release.py --skip-build
```

也可以让打包脚本自己调用 Gradle：

```bash
python3 package-release.py --gradle /path/to/gradle
```

`package-release.py` 会：

1. 复制 release APK 到 `out/BingWall-App-<版本>.apk`；
2. 把同一个 APK 放进模块 `bin/BingWall.apk`，生成 `out/BingWall-Magisk-<版本>.zip`；
3. 校验模块内 APK 与 release APK 的 SHA-256 一致；
4. 写出 `out/SHA256SUMS.txt`。

可选参数：

- `--apk <路径>`：直接使用已有 APK 打包，不运行 Gradle；
- `--skip-build`：不运行 Gradle，使用 `app/build/outputs/apk/release/` 下已有的 APK；
- `--include-source`：用 `git archive` 生成干净的源码 zip 并加入校验清单（要求工作区没有未提交改动）；
- `--aapt2 <路径>`：指定 aapt2 校验 APK 的包名/版本号；找不到时会跳过校验并给出警告。

PowerShell 用户也可以用 `package-release.ps1`（内部调用同一个 Python 脚本）。

#### 签名配置

仓库**不包含**签名私钥。如果要打一个可安装的 release 包：

1. 复制 `keystore.properties.example` 为 `keystore.properties`；
2. 填入 keystore 路径、别名和密码；
3. 把 keystore 文件放在 `keystore/` 下。

`keystore/` 和 `keystore.properties` 都已被 `.gitignore` 忽略。没有 `keystore.properties` 时，release 构建输出未签名 APK，debug 构建使用 Gradle 默认 debug 签名。**请勿把真实的 keystore 或密码提交到 Git。**

### 项目结构

```text
app/                      Android 应用（Kotlin/Compose UI + 1.2.x Java 业务层）
module/                   Magisk 模块模板（脚本保持 1.2.4 行为）
docs/                     更新说明、版本记录、代码审计报告
package-release.py        跨平台打包脚本
package-release.ps1       PowerShell 包装器（调用 Python 脚本）
keystore.properties.example
LICENSE
THIRD-PARTY-NOTICES.md   第三方署名与许可证文本
```

主要源码：

- `app/src/main/java/com/bingwall/BingWallRoot.kt`：入口与 MIUIX/MD3E 界面切换
- `app/src/main/java/com/bingwall/BingWallApp.kt`：Material 3 Expressive（MD3E）界面
- `app/src/main/java/com/bingwall/BingWallMiuixApp.kt` 与 `Miuix*.kt`：MIUIX 界面、主题与外观设置
- `app/src/main/java/com/bingwall/AppController.kt`：界面状态与操作控制器
- `app/src/main/java/com/bingwall/*.java`：1.2.4 业务层（更新、闹钟、手动缓存、壁纸设置等）
- `app/src/main/java/com/bingwall/L10n.kt` 与 `BingWallApplication.kt`：地区绑定的语言解析、后台可用的本地化辅助工具、前台状态跟踪与每日缓存生命周期钩子
- `app/src/main/java/com/bingwall/DailyCacheJobService.java`：前台/后台每日自动缓存重试调度
- `app/src/main/res/values/strings.xml` 与 `values-zh-rCN/strings.xml`：英式英语与简体中文文案
- `module/`：Magisk 模块脚本与元数据

### 文档

- [2.3.1 更新说明](docs/更新说明-2.3.1.md)
- [2.3.0 更新说明](docs/更新说明-2.3.0.md)
- [2.2.0 更新说明](docs/更新说明-2.2.0.md)
- [2.0.0 更新说明](docs/更新说明-2.0.0.md)
- [版本记录](docs/版本记录.md)
- 内部构建、未发布：[2.1.0 内部版本说明](docs/更新说明-2.1.0.md)
- [代码审计报告](docs/代码审计报告.md)

### 已知说明

- App 支持简体中文与英式英语，并与所选国家/地区绑定：英国区使用 `en-GB` 必应市场，中国大陆区使用 `zh-CN`。
- 中国大陆网络下，必应可能把英国区请求强制回中文数据；App 不做绕过，会拒绝错市场数据，英国区壁纸/标题可能暂不可用或显示 `Cached wallpaper`。
- 旧缓存保留中文标题，只有目标市场当前历史提供英文标题时才会补上英文；当前地区没有可用标题时显示本地化占位 `Cached wallpaper` / `已缓存壁纸`，不做翻译。
- 2.3.0 保留 2.2.0 的旧日期键与缓存文件就地迁移；升级前请备份 App 数据，回退到 2.2.0 之前的版本时需同时恢复该备份与对应 APK/模块 zip。
- 旧版本或其他语言写入的“最近结果”不会机器翻译；首页会标注“上次结果以其他语言记录”，直到下一次更新刷新。
- Magisk 模块提示固定中英双语；日志正文和 App ContentProvider 返回的数据不翻译。
- 2.3.0 默认使用 MIUIX，设置中仍可切换 MD3E；模糊/玻璃效果需要 Android 13（API 33）及以上，旧版本自动降级。
- APK 因 Compose UI 与 MIUIX 约 1.7 MB（1.x 约 57 KB）。
- targetSdk 保持 30，不适合上架 Google Play。
- Android 17 如果移除电池优化页面，普通用户可能没有手动加白名单的入口；root 模块仍可通过 `deviceidle whitelist` 配置。
- 不同系统/厂商对后台自启动和锁屏壁纸的处理不同；类原生系统没有厂商自启动入口时只检查电池优化。
- 1.2.x 业务层的部分历史实现（如失败重试策略、部分 OEM 兼容）按原样保留，没有大改，以免影响稳定性。

### 许可证

[MIT Licence](LICENSE) © 2026 JustinNeo

### 致谢 / 第三方声明

- **[Miuix](https://github.com/compose-miuix-ui/miuix)**：MIUIX 界面使用的 Compose Multiplatform UI 组件库（版本 `0.9.5-rc06`），由 **YuKongA** 与 `compose-miuix-ui` 贡献者开发/维护，采用 **Apache License 2.0**；版权 `Copyright 2025, compose-miuix-ui contributors`。
- **[AndroidX / Jetpack Compose / Material 3](https://developer.android.com/jetpack/androidx)**：Google AndroidX 组件库，实现 MD3E 界面；版权归 Android Open Source Project 及贡献者，采用 **Apache License 2.0**。
- **[MaterialKolor](https://github.com/jordond/materialkolor)**（`com.materialkolor:material-color-utilities:6.1.0`）：由 **Jordon de Hoog** 开发的动态 Material 3 取色工具；MIT License（`Copyright (c) 2026 Jordon de Hoog`）+ Apache License 2.0（上游 Material Color Utilities）。
- 完整署名与许可证全文见 [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md)；同一份声明也打包在 APK 的 `assets/licenses/THIRD-PARTY-NOTICES.md`。
- 同一份第三方声明同样适用于 UI Demo；Demo APK 内也在 `assets/licenses/THIRD-PARTY-NOTICES.md` 内置了一份。
