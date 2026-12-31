"""一键将「晴见天气」最新代码、APK 与原型同步到 GitHub。

用法：python scripts/update_github.py ["本次更新说明"]
"""
import hashlib
import shutil
import subprocess
import sys
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
WORKSPACE = ROOT.parent


def run(*args, check=True):
    result = subprocess.run(args, cwd=ROOT, capture_output=True, text=True, encoding="utf-8", errors="replace")
    if check and result.returncode != 0:
        print(result.stdout.strip())
        print(result.stderr.strip())
        raise SystemExit(result.returncode)
    return result.stdout.strip()


def same_file(a: Path, b: Path) -> bool:
    if not a.exists() or not b.exists() or a.stat().st_size != b.stat().st_size:
        return False
    ha = hashlib.sha256(a.read_bytes()).hexdigest()
    hb = hashlib.sha256(b.read_bytes()).hexdigest()
    return ha == hb


def sync_assets():
    apk = ROOT / "app/build/outputs/apk/debug/app-debug.apk"
    if apk.exists():
        target = ROOT / "release/晴见天气-debug.apk"
        target.parent.mkdir(parents=True, exist_ok=True)
        if not same_file(apk, target):
            shutil.copy2(apk, target)
            print("已同步最新 APK → release/晴见天气-debug.apk")
    else:
        print("提示：未找到新编译的 APK，release/ 中保留上一次版本")

    docs = ROOT / "docs"
    docs.mkdir(parents=True, exist_ok=True)
    extras = ["晴见天气-高保真原型.html"] + [
        p.name for p in WORKSPACE.glob("模拟器*.png")
    ]
    for name in extras:
        src = WORKSPACE / name
        if src.exists() and not same_file(src, docs / name):
            shutil.copy2(src, docs / name)
            print(f"已同步文档 → docs/{name}")


def main():
    message = " ".join(sys.argv[1:]).strip() or f"更新晴见天气 {datetime.now():%Y-%m-%d %H:%M}"
    sync_assets()
    run("git", "add", "-A")
    status = run("git", "status", "--porcelain")
    if not status:
        print("没有需要提交的更改，仓库已是最新。")
        return
    print("即将提交：")
    print(status)
    print(run("git", "commit", "-m", message))
    branch = run("git", "rev-parse", "--abbrev-ref", "HEAD")
    print(run("git", "push", "-u", "origin", branch))
    print("推送完成，GitHub Actions 将自动编译并校验 APK。")


if __name__ == "__main__":
    main()
