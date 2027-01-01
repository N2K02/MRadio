#!/usr/bin/env python3
"""Install the current stable APK, update it in place to this commit's R8 release build, and use it.

Everything runs on a throwaway emulator. Both APKs carry the same throwaway test key, so the
update keeps the app's data like a real one. The check fails when the app crashes, stops
responding, closes, or does not show a page that the settings file names.
"""
import json
import os
from pathlib import Path
import re
import shlex
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from reliability import assert_quit, capture_layout, cold_start_baseline, record
from neutral_palette import assert_neutral_dark, verify_palette_fixture
from update_hero_contract import assert_neutral_update_hero, self_test as verify_update_hero_fixture

from smoke_fixture import (
    AudioFixture, BACKUP_NAME, STATION_NAME, backup, fixture_metadata_selected,
    INVALID_PLAYLIST_NAME, VALID_PLAYLIST_NAME, PARTIAL_NAME, FIRST_NAME, SECOND_NAME,
    DUPLICATE_NAME, playlist_fixtures, assert_playlist_snapshot,
)

CONFIG = json.loads(Path(sys.argv[1]).read_text())
OLD_APK, NEW_APK = sys.argv[2], sys.argv[3]
OUT = Path(sys.argv[4])
HELPERS = sys.argv[5:]
OUT.mkdir(parents=True, exist_ok=True)
PACKAGE = CONFIG["package"]


def adb(*args, check=True, binary=False, timeout=120):
    result = subprocess.run(["adb", *args], capture_output=True, timeout=timeout)
    if check and result.returncode:
        raise SystemExit(f"adb {' '.join(args)} failed: {result.stdout[-800:]!r} {result.stderr[-800:]!r}")
    return result.stdout if binary else result.stdout.decode(errors="replace")


def shell(command, check=True, **kw):
    return adb("shell", command, check=check, **kw)


def running():
    return bool(shell(f"pidof {PACKAGE}", check=False).strip())


def assert_healthy(step):
    crashes = adb("logcat", "-b", "crash", "-d", check=False)
    system = adb("logcat", "-b", "system", "-d", check=False)
    if PACKAGE in crashes or f"ANR in {PACKAGE}" in system:
        print(crashes[-6000:])
        raise SystemExit(f"{step}: the app crashed or stopped responding")
    if not running():
        raise SystemExit(f"{step}: the app is not running")
    print(f"ok: {step}")


def screenshot(name):
    (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", binary=True))


def nodes():
    for _ in range(4):
        shell("uiautomator dump /sdcard/ui.xml", check=False)
        text = shell("cat /sdcard/ui.xml", check=False)
        try:
            return list(ET.fromstring(text[text.index("<"):]).iter("node"))
        except (ValueError, ET.ParseError):
            time.sleep(2)
    return []


def find(label):
    shown = nodes()
    matches = [n for n in shown if label in (n.get("text"), n.get("content-desc"))]
    # The bottom bar and the header can share a word; the last exact match is the one in the bar.
    if matches:
        return matches[-1]
    # Shared grouped rows merge title/supporting text into a single accessible action.
    # Accept an exact title at the start of the merged label, never an arbitrary substring.
    merged = [n for n in shown if n.get("clickable") == "true" and n.get("enabled") == "true"
              and any(any(value.startswith(label + separator) for separator in (", ", "\n", "; "))
                      for child in n.iter("node")
                      for value in (child.get("text", ""), child.get("content-desc", "")))]
    return merged[0] if len(merged) == 1 else None


def center(node):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
    return f"{(x1 + x2) // 2} {(y1 + y2) // 2}"


def dismiss_system_dialog():
    """Answers "Wait" when a slow emulator's own app, never the tested one, is not responding."""
    shown = nodes()
    if not any((n.get("text") or "").endswith("isn't responding") for n in shown):
        return False
    assert_healthy("the dialog is about another app")
    for node in shown:
        if node.get("text") == "Wait":
            shell(f"input tap {center(node)}")
            time.sleep(3)
    return True


def wait_for(label, scroll=False):
    for attempt in range(8):
        node = find(label)
        if node is not None:
            return node
        if dismiss_system_dialog():
            launch(3)
        elif scroll and attempt >= 1:
            width, height = map(int, re.findall(r"(\d+)x(\d+)", shell("wm size"))[-1])
            shell(f"input swipe {width // 2} {height * 7 // 10} {width // 2} {height * 4 // 10} 300")
        time.sleep(1.5)
    screenshot("missing")
    seen = sorted({n.get("text") for n in nodes() if n.get("text")})
    raise SystemExit(f"'{label}' is not on the screen. Visible: {seen}")


def screen_text():
    return " | ".join(n.get("text") for n in nodes() if n.get("text"))


def wait_for_text(contains, absent, step):
    text = ""
    for _ in range(8):
        dismiss_system_dialog()
        text = screen_text()
        if all(c in text for c in contains) and not any(a in text for a in absent):
            return
        time.sleep(1)
    raise SystemExit(f"{step}: expected {contains}, not {absent}. Visible: {text}")


def app_sounds():
    """What this app is playing right now, by Android's own account."""
    uid = re.search(r"uid:(\d+)", shell(f"pm list packages -U {PACKAGE}")).group(1)
    return [line.strip() for line in shell("dumpsys audio").splitlines()
            if "AudioPlaybackConfiguration" in line and f"u/pid:{uid}/" in line and "state:started" in line]


def heard(line, usage):
    """On the right channel and, where Android says so, not muted. Muted media is expected here."""
    muted = re.search(r"mutedState:(\S+)", line)
    return f"usage={usage} " in line and (usage != "USAGE_ALARM" or not muted or muted.group(1) == "none")


def wait_for_sound(usage, step, fixture=None, since=None, station=False):
    playing = []
    station_selected = False
    served = False
    for _ in range(30):
        playing = app_sounds()
        station_selected = not station or fixture_metadata_selected(shell("dumpsys media_session", check=False))
        served = since is None or fixture.requests() > since
        if playing and all(heard(line, usage) for line in playing) and station_selected and served:
            print(f"  sound: {playing[0][playing[0].find('u/pid'):]}")
            return
        time.sleep(2)
    print(shell("dumpsys audio | grep -iE 'focus|mode' | head -60", check=False))
    raise SystemExit(f"{step}: expected {usage}, playing: {playing or 'nothing'}, "
                     f"fixture station selected={station_selected}, new fixture request={served}")


def wait_for_silence(step):
    for _ in range(20):
        if not app_sounds():
            return
        time.sleep(1)
    raise SystemExit(f"{step}: app audio did not pause")


def wait_for_output(check, step, last_try=True):
    text = ""
    for _ in range(10):
        text = shell(check["command"], check=False)
        if re.search(check["matches"], text):
            return True
        time.sleep(1.5)
    if not last_try:
        return False
    raise SystemExit(f"{step}: {check['command']} doesn't match {check['matches']}: {text[-800:]}")


def tap(label):
    shell(f"input tap {center(wait_for(label, scroll=True))}")
    time.sleep(2)


def check_dashboard_controls():
    """Exercise the shared compact switch and real statistics page in the R8 app."""
    tap("Settings")
    wait_for_text(["Listening", "Library", "App"], [], "Shared grouped Settings")
    screenshot("dashboard-settings-grouped")
    tap("Playback & audio")
    wait_for("Normalize station volume", scroll=True)
    def switch():
        controls = [n for n in nodes() if n.get("checkable") == "true" and
                    n.get("clickable") == "true" and any(
                        "Normalize station volume" in (child.get("text", "") + " " + child.get("content-desc", ""))
                        for child in n.iter("node"))]
        if len(controls) > 1:
            raise AssertionError("Grouped normalize switch has duplicate actionable controls")
        return controls[0] if controls else None
    initial = switch()
    if initial is None:
        raise AssertionError("Labelled compact normalize switch missing")
    checked = initial.get("checked")
    def toggle(expected):
        node = switch()
        if node is None: raise AssertionError("Compact switch disappeared")
        shell(f"input tap {center(node)}")
        for _ in range(8):
            time.sleep(.6)
            node = switch()
            if node is not None and node.get("checked") == expected: return
        raise AssertionError("Compact switch failed to change the existing setting")
    toggle("false" if checked == "true" else "true")
    toggle(checked)
    screenshot("dashboard-normalize")
    shell("input keyevent BACK")
    time.sleep(1.5)
    tap("Listening statistics")
    wait_for_text(["Listening time", "Wi-Fi · estimated", "Mobile data · estimated"], [], "Real listening metric grid")
    screenshot("dashboard-listening-metrics")
    shell("input keyevent BACK")
    time.sleep(1.5)
    tap("About & updates")
    wait_for_text(["Experimental updates"], [], "Real shared updater grouped route")
    screenshot("dashboard-updates")
    # The stable test app may have a recent last-check timestamp, so refreshIfDue
    # correctly skips a new request after the in-place update. Exercise the ordinary
    # visible manual check exactly once. Never trigger an APK download or install.
    tap("Check for updates")
    pid = shell(f"pidof {PACKAGE}", check=False).strip().split()
    active = False
    for _ in range(25):
        logs = adb("logcat", "-d", "--pid", pid[0], "-s", "N2K02Updater:I", check=False) if pid else ""
        active = ("Rust metadata object scan active" in logs or "Rust metadata array scan active" in logs)
        if active:
            break
        time.sleep(2)
    record(OUT, "updater-native-metadata", {"rust": active, "visible": screen_text()})
    screenshot("dashboard-updates-after-manual-check")
    verify_update_hero_fixture()
    # Existing release smoke invokes this after explicitly selecting dark mode.
    assert "Night mode: yes" in shell("cmd uimode night"), "Expected explicit dark-mode smoke"
    assert_neutral_update_hero(adb("exec-out", "screencap", binary=True), nodes())
    screenshot("dashboard-updates-neutral-dark")
    if not active:
        raise AssertionError("Running release updater did not prove Rust metadata scan through manual Check for updates: " + screen_text())
    tap("Home")


def launch(settle=8):
    shell(f"monkey -p {PACKAGE} -c android.intent.category.LAUNCHER 1")
    time.sleep(settle)


def install(apk, *flags):
    adb("install", "--no-streaming", *flags, apk, timeout=300)


def import_fixture(fixture):
    # Use the ordinary app Backup & restore flow. Do not inject preferences or
    # provide a production-only test hook. The stable APK must preserve this station on update.
    source = OUT / BACKUP_NAME
    source.write_text(json.dumps(backup(fixture.port)))
    destination = f"/sdcard/Download/{BACKUP_NAME}"
    shell("mkdir -p /sdcard/Download")
    adb("push", str(source), destination)
    shell(f"am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://{destination}",
          check=False)
    tap("Settings")
    tap("Backup & restore")
    tap("Restore backup")
    if find(BACKUP_NAME) is None:
        tap("Show roots")
        tap("Downloads")
    tap(BACKUP_NAME)
    wait_for_text(["Restored 1 favorite stations and settings"], [], "Restore test station")
    tap("Home")
    wait_for("Favourite Radios")
    wait_for(f"Play {STATION_NAME}", scroll=True)


def import_playlist(filename):
    """Use the same ordinary DocumentsUI OpenDocument route as Backup & restore."""
    tap("Settings")
    tap("Custom stations")
    tap("Import station playlist")
    if find(filename) is None:
        tap("Show roots")
        tap("Downloads")
    tap(filename)


def export_playlist_snapshot(fixture, imported, label):
    """Read the app's ordinary exported backup, never inject or inspect preferences."""
    # Only synthetic files in this disposable emulator's Downloads directory.
    def exports():
        paths = shell("ls -1 /sdcard/Download/mradio-backup*.json 2>/dev/null", check=False).splitlines()
        return [p for p in paths if re.fullmatch(r"/sdcard/Download/mradio-backup(?: \(\d+\))?\.json", p)]
    if exports():
        raise AssertionError("Unexpected pre-existing export in the synthetic Downloads directory")
    tap("Settings")
    tap("Backup & restore")
    tap("Export backup")
    # Explicitly choose Downloads even if DocumentsUI remembers the previous picker root.
    for _ in range(8):
        if find("Show roots") is not None:
            tap("Show roots")
            tap("Downloads")
            break
        if find("Downloads") is not None:
            break
        time.sleep(1)
    else:
        raise SystemExit("Backup CreateDocument did not open Downloads")
    for _ in range(8):
        save = find("Save")
        if save is None:
            save = find("SAVE")
        if save is not None and save.get("enabled") != "false":
            shell(f"input tap {center(save)}")
            time.sleep(2)
            break
        time.sleep(1)
    else:
        raise SystemExit("Backup CreateDocument did not offer Save")
    wait_for_text(["Backup exported successfully"], ["Export failed"], f"{label}: export backup")
    written = exports()
    if len(written) != 1:
        raise AssertionError(f"Expected one new synthetic backup in Downloads, got {written}")
    exported = shlex.quote(written[0])
    payload = shell(f"cat {exported}")
    snapshot = assert_playlist_snapshot(json.loads(payload), fixture.port, imported)
    record(OUT, f"playlist-{label}", snapshot)
    # Remove only the just-created synthetic export so the next Save cannot collide.
    shell(f"rm -f {exported}")
    print(f"ok: {label}: exact custom stations and favorite IDs/order in exported backup")


def quit_and_reopen_for_playlist(step):
    tap("Quit")
    assert_quit(shell, PACKAGE, ("PlaybackService",), extra=lambda: not app_sounds())
    # Android may retain a quiescent cached process after normal Quit.
    # Only after the original full Quit assertion do a separate cold
    # restart so persisted-record tests cannot pass using Library memory.
    shell(f"am force-stop {PACKAGE}")
    launch()
    assert_healthy(step)
    wait_for("Favourite Radios")
    if app_sounds():
        raise AssertionError("Playlist test must not start playback")


def check_playlist_import(fixture):
    """After the original playback/Quit scenario, exercise the actual release SAF importer."""
    for filename, content in playlist_fixtures().items():
        source = OUT / filename
        source.write_text(content, encoding="utf-8")
        destination = f"/sdcard/Download/{filename}"
        shell("mkdir -p /sdcard/Download")
        adb("push", str(source), destination)
        shell(f"am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://{destination}",
              check=False)

    mark = fixture.requests()
    # The original active-playback Quit was already verified; reopening is intentional here.
    launch()
    assert_healthy("Explicit reopen for playlist import")
    import_playlist(INVALID_PLAYLIST_NAME)
    wait_for_text(["Import failed:", "Enter a valid HTTP or HTTPS stream URL"],
                  [PARTIAL_NAME], "Reject playlist with invalid later URL")
    screenshot("94-playlist-rejected")
    quit_and_reopen_for_playlist("Reopen after invalid playlist")
    export_playlist_snapshot(fixture, imported=False, label="invalid-reopened")

    # Return from the Backup submenu to Settings before choosing the actual import route.
    shell("input keyevent BACK")
    time.sleep(1.5)
    import_playlist(VALID_PLAYLIST_NAME)
    wait_for_text(["Imported 2 stations"], [DUPLICATE_NAME, PARTIAL_NAME],
                  "Valid playlist imports two distinct ordered stations")
    if "RUST_PLAYLIST_PRODUCTION_SCAN_OK" not in adb("logcat", "-d", "-s", "MRadio-Rust", check=False):
        raise AssertionError("Expected actual release native playlist scan marker")
    wait_for(FIRST_NAME, scroll=True)
    wait_for(SECOND_NAME, scroll=True)
    screenshot("95-playlist-imported")
    quit_and_reopen_for_playlist("Reopen after valid playlist")
    export_playlist_snapshot(fixture, imported=True, label="valid-reopened")
    if "RUST_STATION_RECORDS_REOPEN_OK" not in adb("logcat", "-d", "-s", "MRadio-Rust", check=False):
        raise AssertionError("Expected persisted station JSON decoded by actual signed Rust record index")
    if app_sounds() or fixture.requests() != mark:
        raise AssertionError("Import/export/reopen unexpectedly started media playback")
    tap("Quit")
    assert_quit(shell, PACKAGE, ("PlaybackService",), extra=lambda: not app_sounds())
    print("ok: late invalid playlist saved nothing; valid ordered/deduplicated stations persisted, then Quit")


def save_diagnostics(name):
    # Only this throwaway emulator and synthetic station; no real device or user logs.
    pid = shell(f"pidof {PACKAGE}", check=False).strip().split()
    logs = adb("logcat", "-d", "--pid", pid[0], check=False) if pid else ""
    for title, data in (
        ("app-logcat", logs),
        ("media-session", shell("dumpsys media_session", check=False)),
        ("audio", shell("dumpsys audio", check=False)),
        ("screen", screen_text()),
    ):
        (OUT / f"{name}-{title}.txt").write_text(data)


def status_bar_contrast(raw, dark):
    """Actual Android system clock contrast, allowing translucent gray glyphs."""
    import struct
    if len(raw) < 12:
        raise ValueError("missing raw screenshot")
    width, height, fmt = struct.unpack_from("<III", raw)
    header = len(raw) - width * height * 4
    if not (100 <= width <= 4096 and 100 <= height <= 4096 and fmt in (1, 2, 5) and header in (12, 16)):
        raise ValueError("unexpected raw screenshot layout")
    # Android renders system glyphs with opacity; an accessible dark-gray
    # clock is not supposed to be pure black. Measure relative luminance
    # using WCAG contrast rather than requiring fixed RGB values.
    def channel(value):
        v = value / 255
        return v / 12.92 if v <= 0.04045 else ((v + 0.055) / 1.055) ** 2.4
    lut = tuple(channel(i) for i in range(256))
    def lum(offset):
        r, g, b = raw[offset:offset+3]
        if fmt == 5:  # BGRA_8888
            r, b = b, r
        return .2126 * lut[r] + .7152 * lut[g] + .0722 * lut[b]
    levels = sorted(lum(header + (y * width + x) * 4)
                    for y in range(height // 25) for x in range(width // 5))
    background = levels[len(levels) // 2]
    if dark:
        marks = sum((v + .05) / (background + .05) >= 4.5 for v in levels)
    else:
        marks = sum((background + .05) / (v + .05) >= 4.5 for v in levels)
    return (background <= .11 if dark else background >= .37) and marks >= max(25, width * height // 80000)



def assert_status_bar_contrast(dark):
    deadline = time.monotonic() + 20
    while time.monotonic() < deadline:
        if status_bar_contrast(adb("exec-out", "screencap", binary=True), dark):
            return
        time.sleep(1)
    screenshot("status-contrast-failure-" + ("dark" if dark else "light"))
    raise AssertionError("System status clock has insufficient contrast for " + ("dark" if dark else "light"))

def text_contrast_in_bounds(raw, bounds):
    """Measure readable text against the dominant actual row background."""
    import struct
    width, height, fmt = struct.unpack_from("<III", raw)
    head = len(raw) - width * height * 4
    assert fmt in (1, 2, 5) and head in (12, 16)
    x1, y1, x2, y2 = bounds
    assert 0 <= x1 < x2 <= width and 0 <= y1 < y2 <= height
    def ch(v):
        v /= 255
        return v / 12.92 if v <= .04045 else ((v+.055)/1.055)**2.4
    lut = tuple(ch(i) for i in range(256))
    def lum(x, y):
        at = head + (y*width+x)*4
        r,g,b=raw[at:at+3]
        if fmt == 5: r,b=b,r
        return .2126*lut[r]+.7152*lut[g]+.0722*lut[b]
    levels = sorted(lum(x,y) for y in range(y1,y2) for x in range(x1,x2))
    bg = levels[len(levels)//2]
    readable = sum((max(v,bg)+.05)/(min(v,bg)+.05)>=4.5 for v in levels)
    return readable >= max(25, len(levels)//100)


def check_selected_station_contrast():
    shown = nodes()
    subtitles = [n for n in shown if n.get("text") == "synthetic test fixture"]
    titles = [n for n in shown if n.get("text") == STATION_NAME]
    assert len(subtitles) == 1 and len(titles) >= 2, "Expected actual selected favorite row and player"
    title = max(titles, key=lambda n: int(re.findall(r"\d+",n.get("bounds"))[1]))
    raw = adb("exec-out", "screencap", binary=True)
    for label, node in (("title",title),("subtitle",subtitles[0])):
        bounds = tuple(map(int,re.findall(r"\d+",node.get("bounds"))))
        if not text_contrast_in_bounds(raw,bounds):
            screenshot("selected-station-contrast-" + label)
            raise AssertionError("Selected station " + label + " must meet 4.5:1 contrast")


def verify_status_bar_fixture():
    import struct
    width, height = 300, 500
    def fixture(bg, ink):
        pixels = bytearray(bytes((bg,bg,bg,255)) * (width * height))
        for y in range(3, 13):
            for x in range(3, 23):
                start = (y * width + x) * 4
                pixels[start:start+4] = bytes((ink,ink,ink,255))
        return struct.pack("<IIII", width, height, 1, 0) + pixels
    assert status_bar_contrast(fixture(16, 245), True)
    assert status_bar_contrast(fixture(249, 100), False)
    assert not status_bar_contrast(fixture(249, 160), False)
    assert not status_bar_contrast(fixture(16, 16), True)


def run(fixture):
    verify_status_bar_fixture()
    adb("wait-for-device")
    # A slow emulator can report its own launcher as not responding and cover the app with a dialog.
    # Faults of the tested app are read from the logs, so hiding dialogs hides none of them.
    shell("settings put global hide_error_dialogs 1")
    shell("settings put global window_animation_scale 0; settings put global transition_animation_scale 0")
    adb("logcat", "-c", check=False)

    if OLD_APK != "-":
        install(OLD_APK)
        for command in CONFIG.get("setup", []):
            shell(command, check=False)
        launch()
        assert_healthy("current stable starts")
        screenshot("00-stable")
        import_fixture(fixture)
        mark = fixture.requests()
        tap(f"Play {STATION_NAME}")
        wait_for_sound("USAGE_MEDIA", "Stable plays the local station",
                       fixture, since=mark, station=True)
        wait_for_text(["NOW PLAYING", STATION_NAME, "Live"], ["Choose a station"],
                      "Stable selected the fixture")
        shell("cmd media_session dispatch pause")
        wait_for_silence("Stable pauses")
        save_diagnostics("stable")
        install(NEW_APK, "-r")
    else:
        install(NEW_APK)
    for helper in HELPERS:
        install(helper, "-g")
    for command in CONFIG.get("setup", []):
        shell(command, check=False)

    adb("logcat", "-c", check=False)
    cold_start_baseline(shell, PACKAGE, OUT)
    launch()
    assert_healthy("release build starts after the update")
    screenshot("01-start")
    if OLD_APK == "-":
        import_fixture(fixture)
    else:
        # Real backup-created favorite survives the in-place upgrade.
        wait_for("Favourite Radios")
        wait_for(f"Play {STATION_NAME}", scroll=True)

    for number, path in enumerate(CONFIG["pages"], start=2):
        attempts = path.get("attempts", 1)
        if "fixture_available" in path:
            fixture.set_available(path["fixture_available"])
        mark = fixture.requests() if path.get("fresh_fixture_request") else None
        for attempt in range(1, attempts + 1):
            for command in path.get("emulator", []):
                adb("emu", *command.split())
                time.sleep(3)
            for command in path.get("shell", []):
                shell(command)
                time.sleep(1)
            # The emulated phone network can still be starting and lose a first call.
            if "output" not in path or wait_for_output(path["output"], path["name"], attempt == attempts):
                break
        if "sound" in path and not path.get("sound_after_tap"):
            wait_for_sound(path["sound"], path["name"], fixture, since=mark,
                           station=path.get("fixture_station", False))
        if path.get("launch"):
            launch(2)
        for label in path.get("tap", []):
            tap(label)
        if "sound" in path and path.get("sound_after_tap"):
            wait_for_sound(path["sound"], path["name"], fixture, since=mark,
                           station=path.get("fixture_station", False))
        for label in path.get("expect", []):
            wait_for(label, scroll=True)
        if "contains" in path or "absent" in path:
            wait_for_text(path.get("contains", []), path.get("absent", []), path["name"])
        screenshot(f"{number:02d}-{re.sub('[^a-z0-9]+', '-', path['name'].lower())}")
        assert_healthy(path["name"])
        for _ in range(path.get("back", 0)):
            shell("input keyevent BACK")
            time.sleep(1.5)

    shell("settings put system accelerometer_rotation 0; settings put system user_rotation 1")
    time.sleep(5)
    assert_healthy("rotation")
    screenshot("90-landscape")
    shell("settings put system user_rotation 0")
    shell("cmd uimode night no")
    time.sleep(4)
    assert_healthy("light theme")
    assert_status_bar_contrast(False)
    check_selected_station_contrast()
    screenshot("90-light")
    shell("cmd uimode night yes")
    time.sleep(4)
    assert_healthy("dark theme")
    assert_status_bar_contrast(True)
    screenshot("91-dark")
    shell("input keyevent HOME")
    time.sleep(2)
    launch()
    assert_healthy("return to the app")
    shell("settings put system font_scale 1.3")
    try:
        time.sleep(4)
        tap("Home")
        capture_layout(adb, shell, PACKAGE, OUT, "92-dark-large-home", ["Home","Search","Settings","Quit"], ("Home", "mRadio"))
        check_selected_station_contrast()
        tap("Settings")
        capture_layout(adb, shell, PACKAGE, OUT, "93-dark-large-settings", ["Home","Search","Settings","Quit"], ("Settings", "mRadio"))
        verify_palette_fixture()
        assert_neutral_dark(adb("exec-out", "screencap", binary=True))
        tap("Radio alarm")
        wait_for_text(["Alarm station", "Repeat"], [], "Large grouped alarm controls")
        capture_layout(adb, shell, PACKAGE, OUT, "94-dark-large-alarm", ["Home","Search","Settings","Quit"], ("Radio alarm", "mRadio"))
        tap("Home")
    finally:
        shell("settings put system font_scale 1.0")
        time.sleep(3)
    check_dashboard_controls()
    wait_for_sound("USAGE_MEDIA", "Active local radio before Quit", fixture, station=True)
    # Verify real native policy in the installed minified release service.
    pid = shell(f"pidof {PACKAGE}", check=False).strip().split()
    arne_logs = adb("logcat", "-d", "--pid", pid[0], "-s", "ARNE-Radio:I", check=False) if pid else ""
    record(OUT, "arne-live-policy", {"rust": "event=live_policy engine=RUST routing=system_default" in arne_logs})
    if "event=live_policy engine=RUST routing=system_default" not in arne_logs:
        raise AssertionError("Running release radio did not execute shared Rust live policy")
    samples = []
    for _ in range(6):
        samples.append({"elapsed_s": time.monotonic(), "audio_started": bool(app_sounds())})
        time.sleep(1)
    record(OUT, "playback-continuity", samples)
    if not all(sample["audio_started"] for sample in samples):
        raise AssertionError("Radio was not continuously in Android's started-audio state")
    tap("Quit")
    assert_quit(shell, PACKAGE, ("PlaybackService",), extra=lambda: not app_sounds())
    pcm_logs = adb("logcat", "-d", "-s", "MRADIO-PCM", check=False)
    if "RUST_PCM_PRODUCTION_BUFFER_OK" not in pcm_logs:
        raise AssertionError("Running minified fixture did not process actual PCM through Rust")
    record(OUT,"rust-pcm",{"native":True})
    habit_logs = adb("logcat", "-d", "-s", "MRADIO-HABITS", check=False)
    for marker in ["RUST_LISTENING_MODEL_PARITY_OK", "RUST_LISTENING_MODEL_PRODUCTION_OK", "RUST_STATION_INDEX_PARITY_OK"]:
        if marker not in habit_logs:
            raise AssertionError("Missing verified Rust radio behavior: " + marker)
    check_playlist_import(fixture)
    print("Release smoke test passed")


if __name__ == "__main__":
    with AudioFixture() as fixture:
        try:
            run(fixture)
        except (Exception, SystemExit):
            try:
                screenshot("failure")
                save_diagnostics("failure")
            except (Exception, SystemExit) as err:
                print(f"Could not collect failure diagnostics: {err}")
            raise
