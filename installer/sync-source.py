"""Copies Starfall source code into a checkout of the GitHub repo (no build output, no binaries).

    python -I sync-source.py <repo checkout>

mod/       starfall-client (Fabric 1.21.11)
legacy/    starfall-legacy (1.16.5 and 1.8.9 ports)
launcher/  starfall-launcher (C# WinForms + WebView2)
installer/ starfall-installer (StarfallSetup, StarfallStart, release scripts)
docs/      starfall-site (the website, served by GitHub Pages)
"""
import os
import re
import shutil
import sys

HOME = os.path.expanduser("~")
PARTS = {
    "mod": os.path.join(HOME, "starfall-client"),
    "legacy": os.path.join(HOME, "starfall-legacy"),
    "launcher": os.path.join(HOME, "starfall-launcher"),
    "installer": os.path.join(HOME, "starfall-installer"),
    "docs": os.path.join(HOME, "starfall-site"),
}
SKIP_DIRS = {".gradle", "build", "run", "out", ".idea", ".vs", ".vscode", "bin", "obj", "publish", "publish-sc", "node_modules", "__pycache__"}
SKIP_EXT = {".key", ".env", ".zip", ".exe", ".dll", ".pdb", ".jar", ".log", ".user", ".suo", ".cache"}
KEEP = {"gradle-wrapper.jar"}
MAX = 5 * 1024 * 1024

# things that must never be published
SECRET = re.compile(
    r"\$2a\$10\$[A-Za-z0-9./]{20,}"        # CurseForge API key
    r"|ghp_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{30,}"
    r"|sk-[A-Za-z0-9_\-]{20,}|sk-ant-[A-Za-z0-9_\-]{20,}"
    r"|AIza[0-9A-Za-z_\-]{30,}"
    r"|xox[baprs]-[A-Za-z0-9\-]{10,}"
    r"|\b\d{8,10}:[A-Za-z0-9_\-]{35}\b"      # Telegram bot token
    r"|[MN][A-Za-z\d]{23}\.[\w-]{6}\.[\w-]{27}"  # Discord bot token
    r"|-----BEGIN [A-Z ]*PRIVATE KEY-----")


def copy(src, dst, found):
    for root, dirs, files in os.walk(src):
        dirs[:] = [d for d in dirs if d not in SKIP_DIRS and not d.startswith(".git")]
        rel = os.path.relpath(root, src)
        for f in files:
            ext = os.path.splitext(f)[1].lower()
            if f not in KEEP and ext in SKIP_EXT:
                continue
            path = os.path.join(root, f)
            if os.path.getsize(path) > MAX:
                print("skip (big):", path)
                continue
            try:
                text = open(path, encoding="utf-8", errors="ignore").read()
                for m in SECRET.finditer(text):
                    found.append(f"{path}: {m.group(0)[:6]}…")
            except OSError:
                pass
            out = os.path.join(dst, rel, f)
            os.makedirs(os.path.dirname(out), exist_ok=True)
            shutil.copy2(path, out)


def main():
    repo = sys.argv[1]
    found = []
    for name, src in PARTS.items():
        dst = os.path.join(repo, name)
        if os.path.isdir(dst):
            shutil.rmtree(dst)
        copy(src, dst, found)
    if found:
        print("POSSIBLE SECRETS, do not publish:")
        for f in found:
            print("  ", f)
        sys.exit(2)
    print("ok")


if __name__ == "__main__":
    main()
