#!/usr/bin/env python3
"""Install the test build, use it, install the stable over it, and compare the app's data."""
import re, subprocess, sys, time
PKG = sys.argv[1]
DATA = f"/data/data/{PKG}"

def adb(*a, check=True):
    r = subprocess.run(["adb", *a], capture_output=True, text=True, errors="replace", timeout=300)
    if check and r.returncode:
        sys.exit(f"::error::adb {' '.join(a)}: {r.stdout} {r.stderr}")
    return r.stdout + r.stderr

def sh(c, check=True):
    return adb("shell", c, check=check)

def info():
    d = sh(f"dumpsys package {PKG}")
    g = lambda p: re.search(p, d).group(1)
    return dict(name=g(r"versionName=(\S+)"), code=int(g(r"versionCode=(\d+)")),
                first=g(r"firstInstallTime=(.+)"), uid=g(r"(?:userId|appId)=(\d+)"))

def files():
    out = sh(f"cd {DATA} && find . -type f -not -path './cache/*' -not -path './code_cache/*' "
             "-not -path './no_backup/*' -exec sha256sum {} +")
    return {l.split(None, 1)[1]: l.split()[0] for l in out.splitlines() if l.strip()}

def keys():
    out = sh(f"cat {DATA}/shared_prefs/*.xml 2>/dev/null", check=False)
    return set(re.findall(r'name="([^"]+)"', out))

def start(step):
    for attempt in (1, 2):
        adb("logcat", "-c", check=False)
        print("launch", attempt, sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1", check=False).strip()[-160:])
        for second in range(5, 26, 5):
            time.sleep(5)
            print(f"  {second}s pid", sh(f"pidof {PKG}", check=False).strip() or "none",
                  "|", sh("dumpsys activity activities | grep -m1 -i ResumedActivity", check=False).strip()[:140])
        crash = adb("logcat", "-b", "crash", "-d", check=False)
        if PKG in crash:
            sys.exit(f"::error::{step}: crashed\n{crash[-4000:]}")
        if sh(f"pidof {PKG}", check=False).strip():
            print(f"ok: runs, {step}, launch {attempt}")
            return
        log = adb("logcat", "-d", check=False).splitlines()
        print("why:", *[l[:300] for l in log if PKG in l][-50:], sep="\n")
    sys.exit(f"::error::{step}: not running after two launches")

adb("root"); time.sleep(3); adb("wait-for-device")
sh("settings put global hide_error_dialogs 1")
print(adb("install", "--no-streaming", "-g", "test.apk").strip())
start("test build")
sh(f"am force-stop {PKG}"); time.sleep(2)
before = info()
sh(f"mkdir -p {DATA}/files && echo keep-me > {DATA}/files/update-check.txt && "
   f"chown -R {before['uid']}:{before['uid']} {DATA}/files/update-check.txt")
kept, prefs = files(), keys()
print("test build:", before, len(kept), "files", len(prefs), "settings")

if PKG == "com.mradio.app":  # 8.2 has a lower build number than its test build
    out = adb("install", "--no-streaming", "-r", "previous.apk", check=False).strip()
    print("previous stable over the test build:", out[-300:])
    if info()["code"] != before["code"]:
        sys.exit("::error::the previous stable was expected to be refused")
print(adb("install", "--no-streaming", "-r", "stable.apk").strip())
after, now = info(), files()
print("new stable:", after)
changed = [f for f in kept if now.get(f) != kept[f]]
if changed or after["first"] != before["first"] or after["uid"] != before["uid"] or after["code"] <= before["code"]:
    sys.exit(f"::error::data or identity changed: {changed} {before} {after}")
if "experimental" in after["name"] or "debug" in after["name"]:
    sys.exit("::error::not a stable name: " + after["name"])
print("ok: all", len(kept), "files kept, byte for byte")
start("new stable")
if sh(f"cat {DATA}/files/update-check.txt").strip() != "keep-me":
    sys.exit("::error::marker lost")
lost = prefs - keys()
if lost:
    sys.exit(f"::error::settings lost after the start: {lost}")
print("ok: marker and", len(prefs), "settings still there after the start")
print("PASS", before["name"], before["code"], "->", after["name"], after["code"])
