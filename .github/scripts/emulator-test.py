#!/usr/bin/env python3
"""Drive Shyntax Studio on an emulator via adb + uiautomator dumps.

Taps are resolved from the accessibility tree (text/content-desc bounds),
never guessed coordinates. Screenshots + logcat land in emulator-artifacts/.
Exit code is non-zero only if the app crashes or never launches; individual
step results are printed as STEP lines for the report.
"""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PKG = "studio.shyntax.soundcraft"
OUT = Path("emulator-artifacts")
OUT.mkdir(exist_ok=True)
results = []


def adb(*args, check=False):
    r = subprocess.run(["adb", *args], capture_output=True, text=True)
    if check and r.returncode != 0:
        print(f"adb {' '.join(args)} failed: {r.stdout} {r.stderr}")
    return r


def step(name, ok, detail=""):
    results.append((name, ok))
    print(f"STEP {name}: {'PASS' if ok else 'FAIL'} {detail}", flush=True)


def screenshot(name):
    adb("shell", "screencap", "-p", f"/sdcard/{name}.png")
    adb("pull", f"/sdcard/{name}.png", str(OUT / f"{name}.png"))
    ok = (OUT / f"{name}.png").exists() and (OUT / f"{name}.png").stat().st_size > 10000
    print(f"screenshot {name}: {'ok' if ok else 'missing/small'}", flush=True)
    return ok


def dump_tree():
    adb("shell", "uiautomator", "dump", "/sdcard/window_dump.xml")
    r = adb("shell", "cat", "/sdcard/window_dump.xml")
    try:
        return ET.fromstring(r.stdout)
    except ET.ParseError:
        return None


def find_bounds(label, contains=False):
    """Return (cx, cy) of the topmost node whose text/content-desc matches."""
    root = dump_tree()
    if root is None:
        return None
    matches = []
    for node in root.iter("node"):
        for attr in ("text", "content-desc"):
            val = node.get(attr, "")
            if (label in val) if contains else (val == label):
                m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
                if m:
                    x1, y1, x2, y2 = map(int, m.groups())
                    matches.append(((x1 + x2) // 2, (y1 + y2) // 2, y1))
                break
    if not matches:
        return None
    matches.sort(key=lambda t: t[2])  # topmost first (tabs live in top bar)
    return matches[0][0], matches[0][1]


def tap_label(label, contains=False, wait=2.0):
    pos = find_bounds(label, contains)
    if pos is None:
        print(f"tap '{label}': not found in UI tree", flush=True)
        return False
    print(f"tap '{label}' at {pos}", flush=True)
    adb("shell", "input", "tap", str(pos[0]), str(pos[1]))
    time.sleep(wait)
    return True


def app_pid():
    r = adb("shell", "pidof", PKG)
    return r.stdout.strip()


def main():
    adb("wait-for-device")
    r = adb("install", "-r", "app/build/outputs/apk/debug/app-debug.apk", check=True)
    step("install", "Success" in r.stdout, r.stdout.strip().splitlines()[-1] if r.stdout else "")
    adb("shell", "pm", "grant", PKG, "android.permission.RECORD_AUDIO")
    adb("logcat", "-c")
    adb("shell", "am", "start", "-n", f"{PKG}/.MainActivity")
    time.sleep(8)
    pid = app_pid()
    step("launch", bool(pid), f"pid={pid or 'none'}")
    if not pid:
        dump_logcat()
        return 1
    # Dismiss any first-run dialog by tapping nothing; just capture.
    screenshot("01-edit-awal")

    for i, tab in enumerate(["Mix", "Piano", "Drums", "Library", "FX", "Edit"], start=2):
        ok = tap_label(tab)
        shot = screenshot(f"{i:02d}-tab-{tab.lower()}")
        step(f"tab-{tab}", ok and shot and bool(app_pid()))

    # Load a demo from Library, then play.
    tap_label("Library")
    ok_demo = tap_label("Jakarta Lo-Fi", contains=True, wait=3)
    screenshot("08-demo-dimuat")
    step("load-demo", ok_demo)
    ok_play = tap_label("Play/Pause", wait=5)
    screenshot("09-playing")
    step("play", ok_play and bool(app_pid()))
    time.sleep(3)
    tap_label("Stop", wait=1)

    # Preview a sample card in Library (first card below the demo bar:
    # tap a category chip then the first visible sample name if present).
    tap_label("Library")
    time.sleep(1)
    previewed = False
    for candidate in ("Kick", "Snare", "Loop", "Pad", "Bass"):
        if tap_label(candidate, contains=True, wait=2):
            previewed = True
            break
    screenshot("10-preview-sample")
    step("preview-sample", previewed)

    # Background -> foreground.
    adb("shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(3)
    adb("shell", "am", "start", "-n", f"{PKG}/.MainActivity")
    time.sleep(4)
    screenshot("11-kembali-dari-background")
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
                 if re.search(r"AudioTrack|AudioRecord|AAudio", ln) and re.search(r"error|fail|Error|FAIL", ln)]
    (OUT / "audio-errors.txt").write_text("\n".join(audio_err) or "(none)\n")
    print(f"logcat: FATAL EXCEPTION x{fatal}, audio error lines x{len(audio_err)}", flush=True)
    return fatal


if __name__ == "__main__":
    sys.exit(main())
