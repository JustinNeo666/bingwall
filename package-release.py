#!/usr/bin/env python3
"""Build (optional) and package bingwall release artifacts.

Outputs (in ./out):
  BingWall-App-<version>.apk
  BingWall-Magisk-<version>.zip      (same APK embedded at bin/BingWall.apk)
  SHA256SUMS.txt
  bingwall-<version>-source.zip      (only with --include-source)

The script is intentionally dependency-free (Python 3 standard library only).
"""
from __future__ import annotations

import argparse
import hashlib
import os
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent
APP_GRADLE = ROOT / "app" / "build.gradle.kts"
MODULE_DIR = ROOT / "module"
OUT_DIR = ROOT / "out"
FIXED_ZIP_TIME = (2020, 1, 1, 0, 0, 0)
EXECUTABLE_NAMES = {"META-INF/com/google/android/update-binary"}


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def read_key_values(path: Path) -> dict[str, str]:
    values: dict[str, str] = {}
    for raw_line in path.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        values[key.strip()] = value.strip()
    return values


def app_version() -> tuple[str, int]:
    text = APP_GRADLE.read_text(encoding="utf-8")
    version_match = re.search(r'versionName\s*=\s*"([^"]+)"', text)
    code_match = re.search(r"versionCode\s*=\s*(\d+)", text)
    if not version_match or not code_match:
        raise SystemExit(f"无法从 {APP_GRADLE} 解析 versionName / versionCode")
    return version_match.group(1), int(code_match.group(1))


def check_module_prop(version: str, version_code: int) -> None:
    props = read_key_values(MODULE_DIR / "module.prop")
    if props.get("id") != "bingwall":
        raise SystemExit("module/module.prop 的 id 不是 bingwall")
    if props.get("version") != f"v{version}":
        raise SystemExit(
            f"module.prop 版本不匹配：version={props.get('version')!r}，期望 v{version}"
        )
    if props.get("versionCode") != str(version_code):
        raise SystemExit(
            f"module.prop versionCode 不匹配：{props.get('versionCode')!r}，期望 {version_code}"
        )


def find_aapt2(explicit: str | None) -> str | None:
    if explicit:
        return explicit
    env = os.environ.get("AAPT2")
    if env:
        return env
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if sdk:
        build_tools = Path(sdk) / "build-tools"
        if build_tools.is_dir():
            for directory in sorted(build_tools.iterdir(), reverse=True):
                for name in ("aapt2", "aapt2.exe"):
                    candidate = directory / name
                    if candidate.is_file():
                        return str(candidate)
    return shutil.which("aapt2")


def verify_apk(aapt2: str | None, apk: Path, version: str, version_code: int) -> None:
    if not aapt2 or (not Path(aapt2).exists() and shutil.which(aapt2) is None):
        print("警告：未找到 aapt2，跳过 APK 身份校验（包名/版本号）。", file=sys.stderr)
        return
    result = subprocess.run(
        [aapt2, "dump", "badging", str(apk)],
        capture_output=True,
        text=True,
    )
    if result.returncode != 0:
        raise SystemExit(f"aapt2 读取 APK 失败：{result.stderr.strip()}")
    badging = result.stdout
    match = re.search(
        r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'",
        badging,
    )
    if not match:
        raise SystemExit("无法从 aapt2 badging 输出解析包信息")
    actual = (match.group(1), int(match.group(2)), match.group(3))
    expected = ("com.bingwall", version_code, version)
    if actual != expected:
        raise SystemExit(f"APK 身份不匹配：实际 {actual}，期望 {expected}")
    if "targetSdkVersion:'30'" not in badging:
        raise SystemExit("APK targetSdkVersion 不是 30")
    print(f"APK 身份校验通过：{actual[0]} {actual[2]} ({actual[1]}), targetSdk 30")


def locate_apk(args: argparse.Namespace) -> Path:
    if args.apk:
        apk = Path(args.apk).expanduser().resolve()
        if not apk.is_file():
            raise SystemExit(f"APK 不存在：{apk}")
        return apk

    if not args.skip_build:
        gradle = args.gradle or shutil.which("gradle")
        if not gradle:
            raise SystemExit(
                "找不到 gradle。请用 --gradle 指定路径，或先自行构建再使用 --skip-build/--apk。"
            )
        print(f"运行 Gradle：{gradle} :app:assembleRelease")
        result = subprocess.run(
            [gradle, "--no-daemon", "--console=plain", ":app:assembleRelease"],
            cwd=ROOT,
        )
        if result.returncode != 0:
            raise SystemExit("Gradle assembleRelease 失败")

    release_dir = ROOT / "app" / "build" / "outputs" / "apk" / "release"
    for name in ("app-release.apk", "app-release-unsigned.apk"):
        candidate = release_dir / name
        if candidate.is_file():
            return candidate
    raise SystemExit(
        f"找不到 release APK（{release_dir}）。请先构建，或用 --apk 指定现有 APK。"
    )


def build_module_zip(staged_module: Path, apk: Path) -> Path:
    module_zip = OUT_DIR / f"BingWall-Magisk-{VERSION}.zip"
    files = sorted(path for path in staged_module.rglob("*") if path.is_file())
    if not any(path.relative_to(staged_module).as_posix() == "bin/BingWall.apk" for path in files):
        raise SystemExit("暂存模块中缺少 bin/BingWall.apk")

    with zipfile.ZipFile(module_zip, "w", compression=zipfile.ZIP_DEFLATED) as archive:
        for path in files:
            relative = path.relative_to(staged_module).as_posix()
            info = zipfile.ZipInfo(relative, date_time=FIXED_ZIP_TIME)
            info.compress_type = zipfile.ZIP_DEFLATED
            mode = 0o755 if (relative.endswith(".sh") or relative in EXECUTABLE_NAMES) else 0o644
            info.external_attr = (0o100000 | mode) << 16
            archive.writestr(info, path.read_bytes())

    with zipfile.ZipFile(module_zip) as archive:
        inner_apk_hash = hashlib.sha256(archive.read("bin/BingWall.apk")).hexdigest()
        inner_props = archive.read("module.prop").decode("utf-8")
    if inner_apk_hash != sha256_file(apk):
        raise SystemExit("模块内 APK 与 release APK 的 SHA-256 不一致")
    if f"version=v{VERSION}" not in inner_props or f"versionCode={VERSION_CODE}" not in inner_props:
        raise SystemExit("模块内 module.prop 版本信息不匹配")
    return module_zip


def build_source_zip() -> Path:
    try:
        status = subprocess.run(
            ["git", "status", "--porcelain", "--untracked-files=no"],
            cwd=ROOT,
            capture_output=True,
            text=True,
            check=True,
        )
    except (OSError, subprocess.CalledProcessError) as error:
        raise SystemExit(f"无法调用 git 生成源码包：{error}") from None
    if status.stdout.strip():
        raise SystemExit("工作区有未提交改动，无法生成干净的源码包；请先提交后再使用 --include-source")

    source_zip = OUT_DIR / f"bingwall-{VERSION}-source.zip"
    subprocess.run(
        [
            "git",
            "archive",
            "--format=zip",
            f"--prefix=bingwall-{VERSION}/",
            "-o",
            str(source_zip),
            "HEAD",
        ],
        cwd=ROOT,
        check=True,
    )
    return source_zip


VERSION = ""
VERSION_CODE = 0


def main() -> None:
    global VERSION, VERSION_CODE
    parser = argparse.ArgumentParser(description="打包 bingwall release APK 与 Magisk 模块")
    parser.add_argument("--skip-build", action="store_true", help="不运行 Gradle，使用已有 release APK")
    parser.add_argument("--apk", help="直接使用指定 APK，不运行 Gradle")
    parser.add_argument("--gradle", help="Gradle 可执行文件路径（默认从 PATH 查找）")
    parser.add_argument("--aapt2", help="aapt2 路径（默认从 ANDROID_HOME 或 PATH 查找）")
    parser.add_argument("--include-source", action="store_true", help="同时生成干净的源码 zip")
    args = parser.parse_args()

    VERSION, VERSION_CODE = app_version()
    check_module_prop(VERSION, VERSION_CODE)
    print(f"打包 bingwall {VERSION} (versionCode {VERSION_CODE})")

    OUT_DIR.mkdir(exist_ok=True)
    apk = locate_apk(args)
    verify_apk(find_aapt2(args.aapt2), apk, VERSION, VERSION_CODE)

    apk_out = OUT_DIR / f"BingWall-App-{VERSION}.apk"
    if apk.resolve() != apk_out.resolve():
        shutil.copy2(apk, apk_out)
    print(f"APK  : {apk_out}")

    with tempfile.TemporaryDirectory(prefix="bingwall-module-") as temp_dir:
        staged_module = Path(temp_dir) / "module"
        shutil.copytree(MODULE_DIR, staged_module)
        staged_bin = staged_module / "bin"
        staged_bin.mkdir(exist_ok=True)
        shutil.copy2(apk_out, staged_bin / "BingWall.apk")
        module_zip = build_module_zip(staged_module, apk_out)

    print(f"模块 : {module_zip}")

    checksums = [
        (sha256_file(apk_out), apk_out.name),
        (sha256_file(module_zip), module_zip.name),
    ]
    if args.include_source:
        source_zip = build_source_zip()
        checksums.append((sha256_file(source_zip), source_zip.name))
        print(f"源码 : {source_zip}")

    checksum_file = OUT_DIR / "SHA256SUMS.txt"
    checksum_file.write_text(
        "".join(f"{digest}  {name}\n" for digest, name in checksums),
        encoding="utf-8",
    )
    print(f"校验 : {checksum_file}")
    for digest, name in checksums:
        print(f"  {digest}  {name}")


if __name__ == "__main__":
    main()
