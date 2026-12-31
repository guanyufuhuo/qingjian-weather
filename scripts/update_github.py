"""一键将「晴见天气」最新代码、APK 与原型更新到 GitHub，并发布可供 App 自动更新的 Release。

用法：
    python scripts/update_github.py "本次更新说明"
    python scripts/update_github.py "本次更新说明" --no-bump   # 仅同步代码，不递增版本/不发布 Release
"""
import hashlib
import os
import re
import shutil
import subprocess
import sys
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
WORKSPACE = ROOT.parent
GRADLE_FILE = ROOT / "app/build.gradle.kts"
RELEASE_APK = ROOT / "release/qingjian-weather-debug.apk"
BUILD_APK = ROOT / "app/build/outputs/apk/debug/app-debug.apk"
GH = r"C:\Program Files\GitHub CLI\gh.exe"


def run(*args, check=True, env=None):
    result = subprocess.run(
        args, cwd=ROOT, capture_output=True, text=True,
        encoding="utf-8", errors="replace", env=env,
    )
    if check and result.returncode != 0:
        print(result.stdout.strip())
        print(result.stderr.strip())
        raise SystemExit(result.returncode)
    return result.stdout.strip()


def same_file(a: Path, b: Path) -> bool:
    if not a.exists() or not b.exists() or a.stat().st_size != b.stat().st_size:
        return False
    return hashlib.sha256(a.read_bytes()).hexdigest() == hashlib.sha256(b.read_bytes()).hexdigest()


def read_version():
    text = GRADLE_FILE.read_text(encoding="utf-8")
    code = int(re.search(r"versionCode\s*=\s*(\d+)", text).group(1))
    name = re.search(r'versionName\s*=\s*"([^"]+)"', text).group(1)
    return code, name


def bump_version():
    code, name = read_version()
    parts = name.split(".")
    if parts and parts[-1].isdigit():
        parts[-1] = str(int(parts[-1]) + 1)
        new_name = ".".join(parts)
    else:
        new_name = f"{name}.1"
    text = GRADLE_FILE.read_text(encoding="utf-8")
    text = re.sub(r"versionCode\s*=\s*\d+", f"versionCode = {code + 1}", text, count=1)
    text = re.sub(r'versionName\s*=\s*"[^"]+"', f'versionName = "{new_name}"', text, count=1)
    GRADLE_FILE.write_text(text, encoding="utf-8")
    print(f"版本递增：v{name} ({code}) → v{new_name} ({code + 1})")
    return new_name


def build_apk():
    env = os.environ.copy()
    jbr = Path(r"D:\Program Files\Andriod Studio\jbr")
    sdk = Path(r"C:\Users\Beyond\AppData\Local\Android\Sdk")
    if jbr.exists():
        env["JAVA_HOME"] = str(jbr)
    if sdk.exists():
        env["ANDROID_HOME"] = str(sdk)
    gradle = Path(r"C:\Users\Beyond\.gradle\gradle-9.1.0\bin\gradle.bat")
    if gradle.exists():
        print("正在编译 APK 并运行单元测试…")
        run(str(gradle), "assembleDebug", "testDebugUnitTest", "--offline", "--console=plain", env=env)
    else:
        wrapper = "gradlew.bat" if os.name == "nt" else "./gradlew"
        print("正在通过 Gradle Wrapper 编译 APK 并运行单元测试…")
        run(wrapper, "assembleDebug", "testDebugUnitTest", "--console=plain", env=env)
    if not BUILD_APK.exists():
        raise SystemExit("编译未产出 APK：" + str(BUILD_APK))
    RELEASE_APK.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(BUILD_APK, RELEASE_APK)
    workspace_apk = WORKSPACE / "晴见天气-debug.apk"
    shutil.copy2(BUILD_APK, workspace_apk)
    print(f"已同步最新 APK → {RELEASE_APK.name}（{RELEASE_APK.stat().st_size} 字节）")


def sync_assets():
    docs = ROOT / "docs"
    docs.mkdir(parents=True, exist_ok=True)
    extras = ["晴见天气-高保真原型.html"] + [p.name for p in WORKSPACE.glob("模拟器*.png")]
    for name in extras:
        src = WORKSPACE / name
        if src.exists() and not same_file(src, docs / name):
            shutil.copy2(src, docs / name)
            print(f"已同步文档 → docs/{name}")


def publish_release(version: str, note: str):
    gh = GH if Path(GH).exists() else shutil.which("gh")
    if not gh:
        print("提示：未找到 GitHub CLI，跳过自动发布 Release；请手动在 GitHub 创建 Release 并上传 APK。")
        return
    tag = f"v{version}"
    exists = run(gh, "release", "view", tag, "--repo", "guanyufuhuo/qingjian-weather", check=False)
    if exists:
        run(gh, "release", "upload", tag, str(RELEASE_APK), "--repo", "guanyufuhuo/qingjian-weather", "--clobber")
        print(f"已更新 Release {tag} 的 APK 附件")
    else:
        run(
            gh, "release", "create", tag, str(RELEASE_APK),
            "--repo", "guanyufuhuo/qingjian-weather",
            "--title", f"晴见天气 {tag}",
            "--notes", note or f"晴见天气 {tag} 更新",
        )
        print(f"已发布 Release {tag}（App 打开时会自动检查并下载该版本）")


def main():
    args = sys.argv[1:]
    do_bump = "--no-bump" not in args
    note = " ".join(a for a in args if not a.startswith("--")).strip() or f"更新晴见天气 {datetime.now():%Y-%m-%d %H:%M}"

    sync_assets()
    if do_bump:
        version = bump_version()
        build_apk()
    else:
        version = read_version()[1]

    run("git", "add", "-A")
    status = run("git", "status", "--porcelain")
    if not status:
        print("没有需要提交的更改，仓库已是最新。")
        return
    print("即将提交：")
    print(status)
    commit_msg = f"发布 v{version}：{note}" if do_bump else note
    print(run("git", "commit", "-m", commit_msg))
    branch = run("git", "rev-parse", "--abbrev-ref", "HEAD")
    print(run("git", "push", "-u", "origin", branch))
    if do_bump:
        publish_release(version, note)
    print(f"完成：v{version} 已同步到 GitHub。")


if __name__ == "__main__":
    main()
