# bingwall — Bing Daily Wallpaper / 必应每日壁纸

[English](#english) | [简体中文](#简体中文)

## English

Bring the daily Bing wallpaper to your Android device automatically, or pick one manually from Bing's history. Works with root (Magisk module) and without root.

Current version: **2.1.0** (versionCode `20010`)  
Author: **JustinNeo**  
Licence: [MIT](LICENSE)

### Features

- **Daily auto-update**: applies the Bing wallpaper daily at 00:00:03; retries on failure, uses backup alarms and reschedules after boot/time changes; catches up on today's missing wallpaper when the app is opened.
- **Manual selection**: browse Bing wallpaper history; apply one or many, select all, cache all qualities, and delete old cache entries.
- **Multi-quality cache**: fill-screen / landscape original / portrait 1080×1920; saves the wallpaper title, copyright, host, and urlbase when caching.
- **Apply targets**: home screen, lock screen, or both; home and lock screen can keep separate selections and rotate independently.
- **Auto cache**: after an upgrade, caches about 15 days of the current Bing history in all qualities; when auto cache is enabled, each successful daily update also adds that day's wallpaper to the manual list.
- **UI**: Material 3 Expressive Compose UI with light/dark support; Android 12+ follows the system wallpaper for Monet dynamic colour; predictive back animation (can be disabled in Settings).
- **Language**: the UI, dialogs, Toasts and background status messages are available in Simplified Chinese and British English. The app follows the system language by default (Chinese system languages use Simplified Chinese; everything else uses English); Settings offers Follow system / 简体中文 / English and applies the choice immediately.
- **Bilingual module prompts**: Magisk installer, Action, CLI, status and self-test prompts are always printed in Simplified Chinese and English; log bodies are not translated.
- **Dual-screen switch**: when the target is home + lock screen, the home screen is applied first and the lock screen immediately after; no 5-second wait.
- **Background permissions**: checks battery optimisation and OEM auto-start; AOSP-like systems without an OEM auto-start entry only require battery optimisation; the permission dialog supports “Don't remind again”.
- **Magisk module**: configures appops, Doze whitelist, and standby bucket; provides a module Action button and daemon; module scripts stay compatible with 1.2.x.
- **Upgrade compatible**: package `com.bingwall` and the signing certificate match 1.x; the same-signed APK can be installed over 1.2.3/1.2.4 and 2.0.0, keeping old settings and manual cache.

### Local release artifacts (2.1.0)

2.1.0 is built locally and has not been pushed to GitHub; there is no 2.1.0 GitHub Release. The 2.0.0 release and its assets remain available for rollback.

- Non-root: `BingWall-App-2.1.0.apk`, install directly.
- Root: `BingWall-Magisk-2.1.0.zip`, flash in Magisk. The module embeds the same APK and configures background permissions; reboot after flashing.
- Source: `bingwall-2.1.0-source.zip`.
- Checksums: `SHA256SUMS.txt`.

Requirements: Android 7.0+ (minSdk 24). targetSdk stays at 30 to preserve the 1.x exact-alarm and background behaviour.

#### Upgrade, signing and rollback notes

- Non-root: install the new APK over the old one (same package and signature); data is preserved.
- Root: flash the new module zip in Magisk; the module reinstalls the embedded APK.
- Back up the old app/module and data before upgrading to 2.1.0.
- Release builds are signed with the project's own signing key. APKs built from source with a different key cannot be installed over the release package.
- Rollback: reinstall the 2.0.0 APK and flash the 2.0.0 module zip. The package name and signing key are unchanged, so data is preserved. Locally, the `v2.0.0` and `pre-2.1.0` Git tags and the `2.0-Release` folder are kept as rollback points. The 2.1.0 work is on the local `dev/2.1.0` branch; `main` remains at 2.0.0.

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
- `app/src/main/java/com/bingwall/L10n.kt` and `BingWallApplication.kt`: app-level language resolution and the background-safe localisation helper
- `app/src/main/res/values/strings.xml` and `values-zh-rCN/strings.xml`: British English and Simplified Chinese strings
- `module/`: Magisk module scripts and metadata

### Documentation

- [2.1.0 release notes](docs/更新说明-2.1.0.md)
- [2.0.0 release notes](docs/更新说明-2.0.0.md)
- [Version history](docs/版本记录.md)
- [Code audit report](docs/代码审计报告.md)

### Known notes

- The app supports Simplified Chinese and British English. The default follows the system language: Chinese system languages use Simplified Chinese, and all other languages use English.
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

当前版本：**2.1.0**（versionCode `20010`）  
作者：**JustinNeo**  
许可证：[MIT](LICENSE)

### 功能

- **每日自动更新**：每天 00:00:03 自动更新壁纸；失败重试、备份闹钟，开机/时区变化后重新排程；打开 App 时会补更当天缺失的壁纸。
- **手动选择**：浏览必应历史壁纸，支持单张应用、多张轮换、全选、缓存全部画质、删除旧缓存。
- **多画质缓存**：填满屏幕 / 横版原图 / 竖版 1080×1920；缓存图片时同时保存壁纸名称、版权和来源信息。
- **应用位置**：主屏、锁屏或两者；主屏/锁屏可以分别保存选择并独立轮换。
- **自动缓存**：升级后自动缓存必应当前历史约 15 天的全部画质；自动缓存开启时，每日更新成功后会把当天壁纸缓存进手动列表。
- **界面**：Material 3 Expressive Compose UI，支持深色/浅色；Android 12+ 跟随系统壁纸的莫奈取色；支持预测式返回动画（可在设置中关闭）。
- **多语言**：界面、对话框、Toast 和后台状态文案支持简体中文与英式英语；默认跟随系统（中文系统语言使用简体中文，其他系统语言回退英文）；设置页提供跟随系统 / 简体中文 / English，选择后立即生效。
- **模块提示双语**：Magisk 安装器、操作按钮、命令行、状态和自检提示始终同时输出简体中文与英文；日志正文不翻译。
- **双屏切换**：目标为主屏 + 锁屏时，先换主屏、立即换锁屏，不再等待 5 秒。
- **后台权限**：检测电池优化和厂商自启动；没有厂商自启动入口的类原生系统只检查电池优化；权限弹窗支持“不再提示”。
- **Magisk 模块**：配置 appops、Doze 白名单、standby bucket，提供模块 Action 按钮和 daemon；模块脚本与 1.2.x 保持兼容。
- **升级兼容**：包名 `com.bingwall`、签名与 1.x 一致；同签名 APK 可覆盖安装 1.2.3/1.2.4 和 2.0.0，旧设置和手动缓存保留。

### 本地 2.1.0 发布产物

2.1.0 仅在本地构建，尚未推送到 GitHub，也没有 2.1.0 的 GitHub Release。2.0.0 的发布包及其附件仍保留，可用于回滚。

- 免 root：`BingWall-App-2.1.0.apk`，直接安装。
- root：`BingWall-Magisk-2.1.0.zip`，在 Magisk 中刷入。模块内置同一个 APK，并配置后台权限；刷入后重启即可。
- 源码包：`bingwall-2.1.0-source.zip`。
- 校验文件：`SHA256SUMS.txt`。

系统要求：Android 7.0+（minSdk 24）。targetSdk 保持 30，用于保留 1.x 的精确闹钟和后台行为。

#### 升级、签名与回滚说明

- 免 root：用新 APK 覆盖安装（相同包名和签名），数据保留。
- root：用 Magisk 刷入新模块 zip，模块会重新安装内置 APK。
- 升级到 2.1.0 前建议先备份旧 App/模块和数据。
- 发布包使用项目自己的签名密钥签名；从源码自行构建的包签名不同，不能覆盖安装发布包。
- 回滚：重新安装 2.0.0 的 APK 并刷入 2.0.0 模块 zip；包名和签名密钥不变，数据保留。本地的 `v2.0.0`、`pre-2.1.0` Git 标签和 `2.0-Release` 目录均保留作回滚点；2.1.0 开发在本地 `dev/2.1.0` 分支，`main` 仍停在 2.0.0。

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
- `app/src/main/java/com/bingwall/L10n.kt` 与 `BingWallApplication.kt`：应用级语言解析，以及后台可用的本地化辅助工具
- `app/src/main/res/values/strings.xml` 与 `values-zh-rCN/strings.xml`：英式英语与简体中文文案
- `module/`：Magisk 模块脚本与元数据

### 文档

- [2.1.0 更新说明](docs/更新说明-2.1.0.md)
- [2.0.0 更新说明](docs/更新说明-2.0.0.md)
- [版本记录](docs/版本记录.md)
- [代码审计报告](docs/代码审计报告.md)

### 已知说明

- App 支持简体中文与英式英语，默认跟随系统：中文系统语言使用简体中文，其他系统语言回退英文。
- 旧版本或其他语言写入的“最近结果”不会机器翻译；首页会标注“上次结果以其他语言记录”，直到下一次更新刷新。
- Magisk 模块提示固定中英双语；日志正文和 App ContentProvider 返回的数据不翻译。
- APK 因 Compose UI 约 1.3 MB（1.x 约 57 KB）。
- targetSdk 保持 30，不适合上架 Google Play。
- Android 17 如果移除电池优化页面，普通用户可能没有手动加白名单的入口；root 模块仍可通过 `deviceidle whitelist` 配置。
- 不同系统/厂商对后台自启动和锁屏壁纸的处理不同；类原生系统没有厂商自启动入口时只检查电池优化。
- 1.2.x 业务层的部分历史实现（如失败重试策略、部分 OEM 兼容）按原样保留，没有大改，以免影响稳定性。

### 许可证

[MIT Licence](LICENSE) © 2026 JustinNeo
