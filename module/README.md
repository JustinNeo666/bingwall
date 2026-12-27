# BingWall Magisk Module / 必应每日壁纸模块说明

[English](#english) | [简体中文](#简体中文)

## English

This file is removed by the Magisk installer after installation (Magisk cleans up README.md). For full documentation, see the project root README.md or the README.md inside the zip.

- App package: `com.bingwall`
- Module directory: `/data/adb/modules/bingwall`
- Runtime directory: `/data/adb/bingwall` (logs, config, pid)
- Since the internal 2.1.0 work included in 2.2.0, installer, Action, CLI, status and self-test prompts are bilingual (Simplified Chinese | English); log bodies are not translated.
- The module version matches app 2.2.0. The app's country/region binding does not change module logic, exit codes, actions, daemon/watchdog behaviour or the fixed bilingual prompt format.
- Common commands:

```sh
su -c 'sh /data/adb/modules/bingwall/scripts/bingwall.sh status'
su -c 'sh /data/adb/modules/bingwall/scripts/bingwall.sh update force'
su -c 'sh /data/adb/modules/bingwall/scripts/bingwall.sh log 80'
```

---

## 简体中文

本文件在安装后会被 Magisk 删除（Magisk 安装器会清理 README.md），
完整说明请看项目根目录的 README.md 或 zip 内 README.md。

- 主程序 App：`com.bingwall`
- 模块目录：`/data/adb/modules/bingwall`
- 运行目录：`/data/adb/bingwall`（日志、配置、pid）
- 自内部 2.1.0 构建（已包含在 2.2.0 中）起，安装器、操作按钮、命令行、状态和自检提示均为中英双语（简体中文 | English）；日志正文不翻译。
- 模块版本与 App 2.2.0 对应。App 的“国家与地区”绑定不改变模块逻辑、退出码、操作按钮、daemon/watchdog 行为，也不改变固定双语提示格式。
- 常用命令：

```sh
su -c 'sh /data/adb/modules/bingwall/scripts/bingwall.sh status'
su -c 'sh /data/adb/modules/bingwall/scripts/bingwall.sh update force'
su -c 'sh /data/adb/modules/bingwall/scripts/bingwall.sh log 80'
```
