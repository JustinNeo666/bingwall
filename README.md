# bingwall — 必应每日壁纸

自动应用每日必应壁纸，也可以手动从必应历史中挑选壁纸。支持 root（Magisk 模块）和免 root 两种用法。

当前版本：**2.0.0**（versionCode `20000`）  
作者：**JustinNeo**  
许可证：[MIT](LICENSE)

## 功能

- **每日自动更新**：每天 00:00:03 自动更新壁纸；失败重试、备份闹钟，开机/时区变化后重新排程；打开 App 时会补更当天缺失的壁纸。
- **手动选择**：浏览必应历史壁纸，支持单张应用、多张轮换、全选、缓存全部画质、删除旧缓存。
- **多画质缓存**：填满屏幕 / 横版原图 / 竖版 1080×1920；缓存图片时同时保存壁纸名称、版权和来源信息。
- **应用位置**：主屏、锁屏或两者；主屏/锁屏可以分别保存选择并独立轮换。
- **自动缓存**：升级后自动缓存必应当前历史约 15 天的全部画质；自动缓存开启时，每日更新成功后会把当天壁纸缓存进手动列表。
- **界面**：Material 3 Expressive Compose UI，支持深色/浅色；Android 12+ 跟随系统壁纸的莫奈取色；支持预测式返回动画（可在设置中关闭）。
- **双屏切换**：目标为主屏 + 锁屏时，先换主屏、立即换锁屏，不再等待 5 秒。
- **后台权限**：检测电池优化和厂商自启动；没有厂商自启动入口的类原生系统只检查电池优化；权限弹窗支持“不再提示”。
- **Magisk 模块**：配置 appops、Doze 白名单、standby bucket，提供模块 Action 按钮和 daemon；模块脚本与 1.2.x 保持兼容。
- **升级兼容**：包名 `com.bingwall`、签名与 1.x 一致；同签名 APK 可覆盖安装 1.2.3/1.2.4，旧设置和手动缓存保留。

## 下载与安装

到本仓库的 **Releases** 页面下载：

- 免 root：`BingWall-App-2.0.0.apk`，直接安装。
- root：`BingWall-Magisk-2.0.0.zip`，在 Magisk 中刷入。模块内置同一个 APK，并配置后台权限；刷入后重启即可。
- 源码包：`bingwall-2.0.0-source.zip`（GitHub 自动生成的 Source code 也可以）。
- 校验文件：`SHA256SUMS.txt`。

系统要求：Android 7.0+（minSdk 24）。targetSdk 保持 30，用于保留 1.x 的精确闹钟和后台行为。

### 升级与签名说明

- 免 root：用新 APK 覆盖安装（相同包名和签名），数据保留。
- root：用 Magisk 刷入新模块 zip，模块会重新安装内置 APK。
- 从 1.x 升级到 2.0.0 前建议先备份旧 App/模块和数据。
- 官方发布包使用项目自己的签名密钥签名；从源码自行构建的包签名不同，不能覆盖安装官方包。

## 构建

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

### 签名配置

仓库**不包含**签名私钥。如果要打一个可安装的 release 包：

1. 复制 `keystore.properties.example` 为 `keystore.properties`；
2. 填入 keystore 路径、别名和密码；
3. 把 keystore 文件放在 `keystore/` 下。

`keystore/` 和 `keystore.properties` 都已被 `.gitignore` 忽略。没有 `keystore.properties` 时，release 构建输出未签名 APK，debug 构建使用 Gradle 默认 debug 签名。**请勿把真实的 keystore 或密码提交到 Git。**

## 项目结构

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
- `module/`：Magisk 模块脚本与元数据

## 文档

- [2.0.0 更新说明](docs/更新说明-2.0.0.md)
- [版本记录](docs/版本记录.md)
- [代码审计报告](docs/代码审计报告.md)

## 已知说明

- 界面语言为中文。
- APK 因 Compose UI 约 1.3 MB（1.x 约 57 KB）。
- targetSdk 保持 30，不适合上架 Google Play。
- Android 17 如果移除电池优化页面，普通用户可能没有手动加白名单的入口；root 模块仍可通过 `deviceidle whitelist` 配置。
- 不同系统/厂商对后台自启动和锁屏壁纸的处理不同；类原生系统没有厂商自启动入口时只检查电池优化。
- 1.2.x 业务层的部分历史实现（如失败重试策略、部分 OEM 兼容）按原样保留，没有大改，以免影响稳定性。

## 许可证

[MIT License](LICENSE) © 2026 JustinNeo
