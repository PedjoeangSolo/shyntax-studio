#!/usr/bin/env python3
"""Drive Shyntax Studio on an emulator via adb.

uiautomator dump returns nothing for this app (UI never idles: meters and
playhead redraw continuously), so taps use relative coordinates measured
from the verified 2400x1080 launch screenshot, scaled by `wm size`.
Screenshots + logcat land in emulator-artifacts/; every step prints a
STEP line and tab success is judged from screenshots differing, not taps.
"""
import hashlib
import re
import subprocess
import sys
import time
from pathlib import Path

PKG = "studio.shyntax.soundcraft"
OUT = Path("emulator-artifacts")
OUT.mkdir(exist_ok=True)
results = []
W, H = 2400, 1080

# Relative tap points measured on the launch screenshot (2400x1080).
# Tap x shifted one tab left for Mix/Piano/Drums: previous run showed
# taps landing one tab to the right on the left half of the bar.
TABS = {"Edit": 0.723, "Mix": 0.748, "Piano": 0.773,
        "Drums": 0.827, "Library": 0.935, "FX": 0.973}
TAB_Y = 0.067
PLAY = (0.365, 0.067)
STOP = (0.321, 0.067)


def adb(*args):
    return subprocess.run(["adb", *args], capture_output=True, text=True)


def step(name, ok, detail=""):
    results.append((name, ok))
    print(f"STEP {name}: {'PASS' if ok else 'FAIL'} {detail}", flush=True)


def tap_rel(fx, fy, wait=2.0, label=""):
    x, y = int(fx * W), int(fy * H)
    print(f"tap {label} at ({x},{y})", flush=True)
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(wait)


def screenshot(name):
    adb("shell", "screencap", "-p", f"/sdcard/{name}.png")
    adb("pull", f"/sdcard/{name}.png", str(OUT / f"{name}.png"))
    p = OUT / f"{name}.png"
    ok = p.exists() and p.stat().st_size > 10000
    print(f"screenshot {name}: {'ok' if ok else 'missing/small'}", flush=True)
    return hashlib.md5(p.read_bytes()).hexdigest() if ok else ""


def app_pid():
    return adb("shell", "pidof", PKG).stdout.strip()


def main():
    global W, H
    adb("wait-for-device")
    r = adb("install", "-r", "app/build/outputs/apk/debug/app-debug.apk")
    step("install", "Success" in r.stdout)
    adb("shell", "pm", "grant", PKG, "android.permission.RECORD_AUDIO")
    # Suppress Android's immersive "Viewing full screen" confirmation and
    # lock landscape so tap coordinates match the screenshot orientation.
    adb("shell", "settings", "put", "secure", "immersive_mode_confirmations", "confirmed")
    adb("shell", "settings", "put", "system", "accelerometer_rotation", "0")
    adb("shell", "settings", "put", "system", "user_rotation", "1")
    adb("logcat", "-c")
    adb("shell", "am", "start", "-n", f"{PKG}/.MainActivity")
    time.sleep(8)
    pid = app_pid()
    step("launch", bool(pid), f"pid={pid or 'none'}")
    if not pid:
        dump_logcat()
        return 1
    # Landscape size: wm size reports portrait physical; app is landscape.
    m = re.search(r"(\d+)x(\d+)", adb("shell", "wm", "size").stdout)
    if m:
        a, b = int(m.group(1)), int(m.group(2))
        W, H = max(a, b), min(a, b)
    print(f"screen landscape {W}x{H}", flush=True)

    # First tap triggers Android's immersive "Viewing full screen" dialog;
    # dismiss it via its "Got it" button before doing anything else.
    tap_rel(TABS["Edit"], TAB_Y, wait=1.5, label="tab Edit (trigger dialog)")
    tap_rel(0.760, 0.463, wait=1.5, label="Got it")
    hashes = {"Edit": screenshot("01-edit-awal")}
    for i, tab in enumerate(["Mix", "Piano", "Drums", "Library", "FX"], start=2):
        tap_rel(TABS[tab], TAB_Y, wait=3, label=f"tab {tab}")
        hashes[tab] = screenshot(f"{i:02d}-tab-{tab.lower()}")
        if hashes[tab] in [v for k, v in hashes.items() if k != tab]:
            tap_rel(TABS[tab], TAB_Y, wait=3, label=f"tab {tab} (retry)")
            hashes[tab] = screenshot(f"{i:02d}-tab-{tab.lower()}")
        step(f"tab-{tab}", bool(hashes[tab]) and hashes[tab] not in
             [v for k, v in hashes.items() if k != tab] and bool(app_pid()),
             "screenshot unique" )

    # Back to Edit, press Play on the default Nightingale demo.
    tap_rel(TABS["Edit"], TAB_Y, label="tab Edit")
    tap_rel(*PLAY, wait=5, label="Play")
    h_play = screenshot("07-playing")
    step("play", bool(h_play) and h_play != hashes["Edit"] and bool(app_pid()))
    time.sleep(3)
    tap_rel(*STOP, wait=1, label="Stop")

    # Library: capture layout, tap first demo button area and a sample card.
    # Demo bar sits under the header; sample grid below it. Coordinates are
    # refined from the 05-tab-library screenshot of the previous run.
    tap_rel(TABS["Library"], TAB_Y, label="tab Library")
    screenshot("08-library")
    tap_rel(0.448, 0.421, wait=3, label="demo Jakarta Lo-Fi")
    h_demo = screenshot("09-demo-dimuat")
    step("load-demo", bool(h_demo) and bool(app_pid()))
    tap_rel(*PLAY, wait=4, label="Play demo")
    screenshot("10-demo-playing")
    tap_rel(*STOP, wait=1, label="Stop")
    tap_rel(TABS["Library"], TAB_Y, label="tab Library")
    tap_rel(0.306, 0.565, wait=2, label="preview play Punch Kick")
    screenshot("11-preview-sample")
    step("preview-sample", bool(app_pid()))

    adb("shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(3)
    adb("shell", "am", "start", "-n", f"{PKG}/.MainActivity")
    time.sleep(4)
    screenshot("12-kembali-dari-background")
    step("background-foreground", bool(app_pid()))

    crashes = dump_logcat()
    step("no-crash", crashes == 0, f"fatal={crashes}")
    print("SUMMARY:", ", ".join(f"{n}={'PASS' if ok else 'FAIL'}" for n, ok in results))
    return 0 if crashes == 0 else 1


def dump_logcat():
    r = adb("logcat", "-d")
    (OUT / "logcat.txt").write_text(r.stdout, errors="replace")
    fatal = len(re.findall(r"FATAL EXCEPTION", r.stdout))
    audio_err = [ln for ln in r.stdout.splitlines()
                 if re.search(r"AudioTrack|AudioRecord|AAudio", ln)
                 and re.search(r"error|fail|Error|FAIL", ln)]
    (OUT / "audio-errors.txt").write_text("\n".join(audio_err) or "(none)\n")
    print(f"logcat: FATAL EXCEPTION x{fatal}, audio error lines x{len(audio_err)}", flush=True)
    return fatal


if __name__ == "__main__":
    sys.exit(main())
