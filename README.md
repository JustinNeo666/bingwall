# bingwall — Bing Daily Wallpaper / 必应每日壁纸

[English](#english) | [简体中文](#简体中文)

## English

Bring the daily Bing wallpaper to your Android device automatically, or pick one manually from Bing's history. Works with root (Magisk module) and without root.

Current version: **2.2.0** (versionCode `20020`, GitHub release)  
Author: **JustinNeo**  
Licence: [MIT](LICENSE)

### Features

- **Daily auto-update**: applies the Bing wallpaper daily at 00:00:03 in the selected market's local time (Asia/Shanghai for Mainland China, Europe/London with DST for the United Kingdom); retries on failure using only that market, uses backup alarms and reschedules after boot/time/region changes; catches up on today's missing wallpaper when the app is opened.
- **Market-local dates**: displayed dates, the applied date, retry budgets and daily cache target use the selected market's local calendar date, derived from Bing's UTC `fullstartdate`.
- **Manual selection**: browse Bing wallpaper history; apply one or many, select all, cache all qualities, and delete old cache entries.
- **Multi-quality cache**: fill-screen / landscape original / portrait 1080×1920; saves the wallpaper title, copyright, host, and urlbase when caching.
- **Apply targets**: home screen, lock screen, or both; home and lock screen can keep separate selections and rotate independently.
- **Auto cache**: after an upgrade, caches about 15 days of the current Bing history in all qualities (one-shot best-effort; no endless background retries). When auto cache is enabled, the app also caches each day's current image in all three qualities, including in manual-wallpaper mode, without replacing the current manual wallpaper. While the app is actually in the foreground it may retry until complete; in the background it makes at most three attempts per market day, five minutes apart.
- **UI**: Material 3 Expressive Compose UI with light/dark support; Android 12+ follows the system wallpaper for Monet dynamic colour; predictive back animation (can be disabled in Settings).
- **Country and region**: Settings offers only **Mainland China** and **United Kingdom**. The choice is mandatory on first launch after a fresh install or upgrade, and it binds the app UI language (Simplified Chinese or British English), Bing market (zh-CN or en-GB), wallpaper title/copyright language and daily time zone. The UK market uses www.bing.com + en-GB; China keeps the Chinese Bing route + zh-CN; wrong-market data is not accepted.
- **Localized cached titles**: each cached entry keeps a Chinese and a British English title/copyright. Titles are refreshed by matching the Bing OHR image identity against the current market history; if no title exists for the current region, the app shows Cached wallpaper / 已缓存壁纸 instead of the other language's title. No machine translation is used.
- **Bilingual module prompts**: Magisk installer, Action, CLI, status and self-test prompts are always printed in Simplified Chinese and English; log bodies are not translated.
- **Dual-screen switch**: when the target is home + lock screen, the home screen is applied first and the lock screen immediately after; no 5-second wait.
- **Background permissions**: checks battery optimisation and OEM auto-start; AOSP-like systems without an OEM auto-start entry only require battery optimisation; the permission dialog supports “Don't remind again”.
- **Magisk module**: configures appops, Doze whitelist, and standby bucket; provides a module Action button and daemon; module scripts stay compatible with 1.2.x.
- **Upgrade compatible**: package `com.bingwall` and the signing certificate match 1.x; the same-signed APK can be installed over 1.2.3/1.2.4 and 2.0.0 (and internal 2.1.0 builds), keeping old settings and manual cache. 2.2.0 migrates legacy cache/state date keys in place; back up app data before upgrading if you may roll back.

### Release artifacts (2.2.0)

2.2.0 is the latest stable GitHub release (`v2.2.0`), following 2.0.0. It includes the bilingual app and Magisk-prompt work from the internal 2.1.0 build, which was never published as a release. The main changes since 2.0.0 are bilingual UI/module prompts plus the country/region binding, market-specific titles and daily auto-cache behavior described in the 2.2.0 release notes. Local 2.0.0 artifacts are retained for rollback.

GitHub release: https://github.com/JustinNeo666/bingwall/releases/tag/v2.2.0

- Non-root: `BingWall-App-2.2.0.apk`, install directly.
- Root: `BingWall-Magisk-2.2.0.zip`, flash in Magisk. The module embeds the same APK and configures background permissions; reboot after flashing.
- Source: `bingwall-2.2.0-source.zip`.
- Checksums: `SHA256SUMS.txt`.

Requirements: Android 7.0+ (minSdk 24). targetSdk stays at 30 to preserve the 1.x exact-alarm and background behaviour.

#### Upgrade, signing and rollback notes

- Non-root: install the new APK over the old one (same package and signature); data is preserved.
- Root: flash the new module zip in Magisk; the module reinstalls the embedded APK.
- Back up the old app/module and data before upgrading to 2.2.0.
- Release builds are signed with the project's own signing key. APKs built from source with a different key cannot be installed over the release package.
- Rollback: the package name and signing key are unchanged, so 2.2.0 installs over 2.0.0 (and internal 2.1.0 builds). 2.2.0 migrates legacy cache/state date keys in place; for an exact rollback to 2.0.0, restore the pre-upgrade app-data backup together with the 2.0.0 APK/module zip. 2.1.0 was an internal build and was never a published release; local `v2.0.0`/`2.0-Release` and the internal 2.1.0 tags/backups remain available for developer rollback. The 2.2.0 code is on `main` and tagged `v2.2.0`; 2.2.0 is the latest stable release.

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
```

Main sources:

- `app/src/main/java/com/bingwall/BingWallApp.kt`: Compose UI
- `app/src/main/java/com/bingwall/AppController.kt`: UI state and action controller
- `app/src/main/java/com/bingwall/*.java`: 1.2.4 business layer (updates, alarms, manual cache, wallpaper setting, etc.)
- `app/src/main/java/com/bingwall/L10n.kt` and `BingWallApplication.kt`: region-bound locale resolution, the background-safe localisation helper, foreground tracking and daily-cache lifecycle hooks
- `app/src/main/java/com/bingwall/DailyCacheJobService.java`: foreground/background daily auto-cache retry scheduling
- `app/src/main/res/values/strings.xml` and `values-zh-rCN/strings.xml`: British English and Simplified Chinese strings
- `module/`: Magisk module scripts and metadata

### Documentation

- [2.2.0 release notes](docs/更新说明-2.2.0.md)
- [2.0.0 release notes](docs/更新说明-2.0.0.md)
- [Version history](docs/版本记录.md)
- Internal build, never published: [2.1.0 internal build notes](docs/更新说明-2.1.0.md)
- [Code audit report](docs/代码审计报告.md)

### Known notes

- The app supports Simplified Chinese and British English, bound to the selected country/region. The UK region uses the `en-GB` Bing market; the mainland China region uses `zh-CN`.
- On a mainland-China network, Bing may force UK requests back to Chinese data. The app does not bypass this and rejects wrong-market data; UK titles/images may be unavailable or show `Cached wallpaper`.
- Old cached images keep their Chinese titles and may receive British English titles only from current `en-GB` history. If no title is available for the selected region, the localized `Cached wallpaper` / `已缓存壁纸` placeholder is shown; titles are not translated.
- 2.2.0 migrates legacy date keys and cache files in place; back up app data before upgrading and restore the backup as well as the APK/module zip when rolling back to 2.0.0.
- A last-result line written by an older version or in another language is not machine-translated; the Home page labels it as recorded in another language until the next update.
- Magisk module prompts are bilingual; log bodies and app data returned by the ContentProvider are not translated.
- The APK is about 1.3 MB because of Compose UI (1.x was about 57 KB).
- targetSdk remains 30; this is not suitable for Google Play.
- If Android 17 removes the battery optimisation page, regular users may have no manual whitelist entry; the root module can still configure it with `deviceidle whitelist`.
- Background auto-start and lock-screen wallpaper behaviour varies by ROM/vendor; AOSP-like systems with no OEM auto-start entry only need battery optimisation.
- Some legacy 1.2.x business-layer behaviour (retry policy, some OEM compatibility) is kept as-is to avoid affecting stability.

### Licence

[MIT Licence](LICENSE) © 2026 JustinNeo

---

## 简体中文

自动应用每日必应壁纸，也可以手动从必应历史中挑选壁纸。支持 root（Magisk 模块）和免 root 两种用法。

当前版本：**2.2.0**（versionCode `20020`，GitHub 正式发行）  
作者：**JustinNeo**  
许可证：[MIT](LICENSE)

### 功能

- **每日自动更新**：在所选市场当地 0 点 + 3 秒自动更新（中国大陆 `Asia/Shanghai`，英国 `Europe/London` 并自动处理夏令时）；失败后只按同一市场重试，使用备份闹钟，开机/时区/地区变化后重新排程；打开 App 时会补更当天缺失的壁纸。
- **市场当地日期**：首页/手动列表日期、已应用日期、重试预算和每日缓存目标都使用所选市场的当地日期（由必应 UTC `fullstartdate` 换算）。
- **手动选择**：浏览必应历史壁纸，支持单张应用、多张轮换、全选、缓存全部画质、删除旧缓存。
- **多画质缓存**：填满屏幕 / 横版原图 / 竖版 1080×1920；缓存图片时同时保存壁纸名称、版权和来源信息。
- **应用位置**：主屏、锁屏或两者；主屏/锁屏可以分别保存选择并独立轮换。
- **自动缓存**：升级后自动缓存必应当前历史约 15 天的全部画质（一次性尽力而为，不无限后台重试）；自动缓存开启时，每天还会缓存所选市场当天壁纸的三种画质并保存标题/版权，手动壁纸模式下同样执行且不替换当前手动壁纸。App 真正在前台时可以一直重试到完成；退到后台后每个市场日最多三次，每次间隔五分钟。
- **界面**：Material 3 Expressive Compose UI，支持深色/浅色；Android 12+ 跟随系统壁纸的莫奈取色；支持预测式返回动画（可在设置中关闭）。
- **国家与地区**：设置页只提供**中国大陆**与**英国**。全新安装或升级后首次打开必须选择，并与界面语言（简体中文/英式英语）、必应市场（zh-CN/en-GB）、壁纸标题/版权语言及每日换图时区强绑定。英国区使用 www.bing.com + en-GB；中国区继续使用中国区路由 + zh-CN；不接受错市场数据。
- **按地区保存缓存标题**：每个缓存条目分别保存中文与英式英语标题/版权。切换地区时按必应 OHR 图片标识从当前市场历史刷新；当前地区没有标题时显示 `Cached wallpaper` / `已缓存壁纸`，不回退显示另一种语言的旧标题；不做机器翻译。
- **模块提示双语**：Magisk 安装器、操作按钮、命令行、状态和自检提示始终同时输出简体中文与英文；日志正文不翻译。
- **双屏切换**：目标为主屏 + 锁屏时，先换主屏、立即换锁屏，不再等待 5 秒。
- **后台权限**：检测电池优化和厂商自启动；没有厂商自启动入口的类原生系统只检查电池优化；权限弹窗支持“不再提示”。
- **Magisk 模块**：配置 appops、Doze 白名单、standby bucket，提供模块 Action 按钮和 daemon；模块脚本与 1.2.x 保持兼容。
- **升级兼容**：包名 `com.bingwall`、签名与 1.x 一致；同签名 APK 可覆盖安装 1.2.3/1.2.4 和 2.0.0（以及内部 2.1.0 构建），旧设置和手动缓存保留。2.2.0 会就地迁移旧缓存/状态日期键；如可能回滚，请先备份 App 数据。

### 2.2.0 发布产物

2.2.0 是 2.0.0 之后的最新稳定 GitHub Release（标签 `v2.2.0`）。它包含未发布为正式版本的内部 2.1.0 构建所做的中英双语界面与 Magisk 模块提示；相对 2.0.0 的主要变化是双语界面/模块提示、国家与地区绑定、分地区标题和每日自动缓存行为，详见 2.2.0 更新说明。本地 2.0.0 产物继续保留用于回滚。

GitHub Release：https://github.com/JustinNeo666/bingwall/releases/tag/v2.2.0

- 免 root：`BingWall-App-2.2.0.apk`，直接安装。
- root：`BingWall-Magisk-2.2.0.zip`，在 Magisk 中刷入。模块内置同一个 APK，并配置后台权限；刷入后重启即可。
- 源码包：`bingwall-2.2.0-source.zip`。
- 校验文件：`SHA256SUMS.txt`。

系统要求：Android 7.0+（minSdk 24）。targetSdk 保持 30，用于保留 1.x 的精确闹钟和后台行为。

#### 升级、签名与回滚说明

- 免 root：用新 APK 覆盖安装（相同包名和签名），数据保留。
- root：用 Magisk 刷入新模块 zip，模块会重新安装内置 APK。
- 升级到 2.2.0 前建议先备份旧 App/模块和数据。
- 发布包使用项目自己的签名密钥签名；从源码自行构建的包签名不同，不能覆盖安装发布包。
- 回滚：包名与签名密钥不变，2.2.0 可覆盖安装 2.0.0（以及内部 2.1.0 构建）。2.2.0 会就地迁移旧缓存/状态日期键；若要完整回退到 2.0.0，请同时恢复升级前的 App 数据备份与 2.0.0 APK/模块 zip。2.1.0 是内部构建，从未作为正式版本发布；本地 `v2.0.0`/`2.0-Release` 与内部 2.1.0 标签/备份也保留供开发者回滚。2.2.0 代码位于 `main` 并打了 `v2.2.0` 标签；2.2.0 为最新稳定版。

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
```

主要源码：

- `app/src/main/java/com/bingwall/BingWallApp.kt`：Compose UI
- `app/src/main/java/com/bingwall/AppController.kt`：界面状态与操作控制器
- `app/src/main/java/com/bingwall/*.java`：1.2.4 业务层（更新、闹钟、手动缓存、壁纸设置等）
- `app/src/main/java/com/bingwall/L10n.kt` 与 `BingWallApplication.kt`：地区绑定的语言解析、后台可用的本地化辅助工具、前台状态跟踪与每日缓存生命周期钩子
- `app/src/main/java/com/bingwall/DailyCacheJobService.java`：前台/后台每日自动缓存重试调度
- `app/src/main/res/values/strings.xml` 与 `values-zh-rCN/strings.xml`：英式英语与简体中文文案
- `module/`：Magisk 模块脚本与元数据

### 文档

- [2.2.0 更新说明](docs/更新说明-2.2.0.md)
- [2.0.0 更新说明](docs/更新说明-2.0.0.md)
- [版本记录](docs/版本记录.md)
- 内部构建、未发布：[2.1.0 内部版本说明](docs/更新说明-2.1.0.md)
- [代码审计报告](docs/代码审计报告.md)

### 已知说明

- App 支持简体中文与英式英语，并与所选国家/地区绑定：英国区使用 `en-GB` 必应市场，中国大陆区使用 `zh-CN`。
- 中国大陆网络下，必应可能把英国区请求强制回中文数据；App 不做绕过，会拒绝错市场数据，英国区壁纸/标题可能暂不可用或显示 `Cached wallpaper`。
- 旧缓存保留中文标题，只有目标市场当前历史提供英文标题时才会补上英文；当前地区没有可用标题时显示本地化占位 `Cached wallpaper` / `已缓存壁纸`，不做翻译。
- 2.2.0 会就地迁移旧日期键与缓存文件；升级前请备份 App 数据，回滚到 2.0.0 时需同时恢复该备份与 2.0.0 APK/模块 zip。
- 旧版本或其他语言写入的“最近结果”不会机器翻译；首页会标注“上次结果以其他语言记录”，直到下一次更新刷新。
- Magisk 模块提示固定中英双语；日志正文和 App ContentProvider 返回的数据不翻译。
- APK 因 Compose UI 约 1.3 MB（1.x 约 57 KB）。
- targetSdk 保持 30，不适合上架 Google Play。
- Android 17 如果移除电池优化页面，普通用户可能没有手动加白名单的入口；root 模块仍可通过 `deviceidle whitelist` 配置。
- 不同系统/厂商对后台自启动和锁屏壁纸的处理不同；类原生系统没有厂商自启动入口时只检查电池优化。
- 1.2.x 业务层的部分历史实现（如失败重试策略、部分 OEM 兼容）按原样保留，没有大改，以免影响稳定性。

### 许可证

[MIT Licence](LICENSE) © 2026 JustinNeo
