#!/usr/bin/env python3
"""
Deterministic generator for the SoundCraft Android / Shyntax Studio audio library.
Every WAV file in app/src/main/assets/audio/ and both catalog.json manifests are
synthesized purely from math using Python's standard library (zero external samples).

License: CC0 / Original Synthesized
Usage:   python3 scripts/generate_audio_library.py
"""
import json
import math
import os
import random
import struct
import wave

SR = 44100
REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "audio")
XPLAT_DIR = os.path.join(REPO_ROOT, "audio-library")

os.makedirs(os.path.join(OUT, "samples", "drums"), exist_ok=True)
os.makedirs(os.path.join(OUT, "samples", "instruments"), exist_ok=True)
os.makedirs(os.path.join(OUT, "loops"), exist_ok=True)
os.makedirs(XPLAT_DIR, exist_ok=True)

random.seed(42)


def write_wav(rel_path, samples):
    full = os.path.join(OUT, rel_path)
    peak = max((abs(s) for s in samples), default=1.0)
    scale = (0.90 / peak) if peak > 0.90 else 1.0
    with wave.open(full, "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(SR)
        frames = bytearray()
        for s in samples:
            v = max(-1.0, min(1.0, s * scale))
            frames += struct.pack("<h", int(v * 32767))
        wf.writeframes(frames)
    return round(len(samples) / SR, 2)


def gen_kick(dur=0.45, f0=155.0, f1=44.0, decay=9.0, punch=1.0):
    n = int(SR * dur)
    out = []
    ph = 0.0
    for i in range(n):
        t = i / SR
        freq = f1 + (f0 - f1) * math.exp(-t * 28.0)
        ph += freq / SR
        env = math.exp(-t * decay)
        click = math.exp(-t * 140.0) * 0.35 * punch
        s = math.sin(2 * math.pi * ph) * env + click * (random.random() * 2 - 1)
        out.append(math.tanh(s * (1.2 + 0.5 * punch)))
    return out


def gen_snare(dur=0.28, tone_f=190.0, noise_amt=0.72, decay=13.0):
    n = int(SR * dur)
    out = []
    ph = 0.0
    lp = 0.0
    for i in range(n):
        t = i / SR
        ph += (tone_f + 40 * math.exp(-t * 35)) / SR
        noise = random.random() * 2 - 1
        lp += 0.42 * (noise - lp)
        tone = math.sin(2 * math.pi * ph) * math.exp(-t * 22.0)
        body = (noise - lp * 0.25) * math.exp(-t * decay)
        out.append(tone * (1 - noise_amt * 0.5) + body * noise_amt)
    return out


def gen_clap(dur=0.24, spread=0.011, tail_decay=14.0):
    n = int(SR * dur)
    out = []
    lp = 0.0
    for i in range(n):
        t = i / SR
        noise = random.random() * 2 - 1
        lp += 0.35 * (noise - lp)
        hp = noise - lp * 0.65
        burst = 0.0
        for d in (0.0, spread, spread * 2, spread * 3):
            if t >= d:
                burst += math.exp(-(t - d) * 180.0) * 0.45
        tail = math.exp(-max(0.0, t - spread * 2) * tail_decay) * 0.75
        out.append(hp * min(1.3, burst + tail))
    return out


def gen_hat(dur=0.08, decay=52.0, shimmer_f=6200.0):
    n = int(SR * dur)
    out = []
    prev = 0.0
    for i in range(n):
        t = i / SR
        noise = random.random() * 2 - 1
        hp = noise - prev * 0.85
        prev = noise
        metal = math.sin(2 * math.pi * shimmer_f * t) * 0.12 + math.sin(2 * math.pi * (shimmer_f * 1.4) * t) * 0.08
        out.append((hp + metal) * math.exp(-t * decay))
    return out


def gen_rim(dur=0.08):
    n = int(SR * dur)
    out = []
    ph = 0.0
    for i in range(n):
        t = i / SR
        ph += (820.0 + 400.0 * math.exp(-t * 90.0)) / SR
        body = math.sin(2 * math.pi * ph) * math.exp(-t * 55.0)
        click = (random.random() * 2 - 1) * math.exp(-t * 160.0) * 0.4
        out.append(body * 0.85 + click)
    return out


def gen_shaker(dur=0.14):
    n = int(SR * dur)
    out = []
    prev = 0.0
    for i in range(n):
        t = i / SR
        noise = random.random() * 2 - 1
        hp = noise - prev * 0.72
        prev = noise
        env = math.sin(math.pi * min(1.0, t / dur)) ** 2
        out.append(hp * env * 0.7)
    return out


def gen_tom(dur=0.36, f0=140.0, f1=72.0):
    n = int(SR * dur)
    out = []
    ph = 0.0
    for i in range(n):
        t = i / SR
        ph += (f1 + (f0 - f1) * math.exp(-t * 16.0)) / SR
        out.append(math.sin(2 * math.pi * ph) * math.exp(-t * 8.5))
    return out


def gen_crash(dur=1.1, decay=2.9):
    n = int(SR * dur)
    out = []
    lp = 0.0
    for i in range(n):
        t = i / SR
        noise = random.random() * 2 - 1
        lp += 0.28 * (noise - lp)
        shimmer = math.sin(2 * math.pi * 4120 * t) * 0.06 + math.sin(2 * math.pi * 5890 * t) * 0.05
        out.append((noise - lp * 0.6 + shimmer) * math.exp(-t * decay))
    return out


def gen_inst(kind, freq, dur=1.0):
    n = int(SR * dur)
    out = []
    ph1 = 0.0
    ph2 = 0.0
    lp = 0.0
    for i in range(n):
        t = i / SR
        ph1 = (ph1 + freq / SR) % 1.0
        if kind == "sub_bass":
            ph2 = (ph2 + freq * 2.0 / SR) % 1.0
            env = min(1.0, t / 0.008) * math.exp(-t * 2.4)
            s = math.sin(2 * math.pi * ph1) * 0.8 + math.sin(2 * math.pi * ph2) * 0.2
            out.append(math.tanh(s * env * 1.4))
        elif kind == "acid_bass":
            ph2 = (ph2 + freq * 1.005 / SR) % 1.0
            env = min(1.0, t / 0.004) * math.exp(-t * 4.0)
            raw = (2 * ph1 - 1) * 0.7 + (2 * ph2 - 1) * 0.3
            lp += (0.55 * env + 0.08) * (raw - lp)
            out.append(math.tanh(lp * 1.8) * env)
        elif kind == "epiano":
            ph2 = (ph2 + freq * 2.0 / SR) % 1.0
            env = min(1.0, t / 0.005) * math.exp(-t * 2.6)
            mod = math.sin(2 * math.pi * ph2) * 1.4 * math.exp(-t * 5.0)
            out.append(math.sin(2 * math.pi * ph1 + mod) * env)
        elif kind == "lofi_keys":
            ph2 = (ph2 + freq * 1.004 / SR) % 1.0
            env = min(1.0, t / 0.012) * math.exp(-t * 2.2)
            tri = 4 * abs(ph2 - 0.5) - 1
            raw = math.sin(2 * math.pi * ph1) * 0.65 + tri * 0.35
            lp += 0.22 * (raw - lp)
            out.append(lp * env)
        elif kind == "pad":
            ph2 = (ph2 + freq * 1.005 / SR) % 1.0
            env = min(1.0, t / 0.22) * math.exp(-max(0.0, t - 0.35) * 1.8)
            saw1 = 2 * ph1 - 1
            saw2 = 2 * ph2 - 1
            raw = (saw1 + saw2) * 0.4 + math.sin(2 * math.pi * ph1 * 0.5) * 0.25
            lp += 0.14 * (raw - lp)
            out.append(lp * env)
        elif kind == "strings":
            ph2 = (ph2 + freq * 1.009 / SR) % 1.0
            env = min(1.0, t / 0.28) * math.exp(-max(0.0, t - 0.45) * 1.5)
            raw = (2 * ph1 - 1) * 0.38 + (2 * ph2 - 1) * 0.38 + math.sin(math.pi * ph1) * 0.24
            lp += 0.18 * (raw - lp)
            out.append(lp * env)
        elif kind == "pluck":
            ph2 = (ph2 + freq * 1.003 / SR) % 1.0
            env = min(1.0, t / 0.003) * math.exp(-t * 6.5)
            raw = (2 * ph1 - 1) * 0.6 + (4 * abs(ph2 - 0.5) - 1) * 0.4
            lp += (0.45 * env + 0.05) * (raw - lp)
            out.append(lp * env * 1.2)
        elif kind == "bell":
            ph2 = (ph2 + freq * 3.0 / SR) % 1.0
            env = min(1.0, t / 0.002) * math.exp(-t * 2.8)
            mod = math.sin(2 * math.pi * ph2) * 2.0 * math.exp(-t * 6.0)
            out.append(math.sin(2 * math.pi * ph1 + mod) * env)
        elif kind == "brass":
            ph2 = (ph2 + freq * 1.008 / SR) % 1.0
            env = min(1.0, t / 0.04) * math.exp(-max(0.0, t - 0.25) * 2.6)
            raw = (2 * ph1 - 1) * 0.5 + (2 * ph2 - 1) * 0.5
            lp += (0.18 + 0.35 * min(1.0, t / 0.06)) * (raw - lp)
            out.append(math.tanh(lp * 1.3) * env)
        elif kind == "lead":
            ph2 = (ph2 + freq * 0.5 / SR) % 1.0
            env = min(1.0, t / 0.006) * math.exp(-max(0.0, t - 0.18) * 3.2)
            sq = 1.0 if ph2 < 0.5 else -1.0
            raw = (2 * ph1 - 1) * 0.65 + sq * 0.35
            lp += 0.35 * (raw - lp)
            out.append(lp * env)
    return out


def mix_into(buf, sample, start_idx, gain=1.0):
    end = min(len(buf), start_idx + len(sample))
    for i in range(start_idx, end):
        buf[i] += sample[i - start_idx] * gain


def main():
    catalog = []

    # --- 16 Drum One-Shots ---
    kick_punch = gen_kick(0.42, 165, 48, 10.5, 1.1)
    kick_808 = gen_kick(0.65, 120, 38, 4.8, 0.5)
    kick_club = gen_kick(0.38, 180, 52, 11.5, 1.3)
    kick_lofi = gen_kick(0.44, 130, 46, 9.2, 0.6)
    snare_tight = gen_snare(0.24, 200, 0.72, 15.0)
    snare_lofi = gen_snare(0.28, 165, 0.65, 11.5)
    snare_trap = gen_snare(0.20, 235, 0.80, 17.5)
    clap_crisp = gen_clap(0.24, 0.011, 14.0)
    clap_wide = gen_clap(0.30, 0.018, 10.5)
    hh_closed = gen_hat(0.07, 56.0, 6200.0)
    hh_tight = gen_hat(0.05, 78.0, 7600.0)
    hh_open = gen_hat(0.32, 11.0, 5900.0)
    rim_wood = gen_rim(0.08)
    shaker = gen_shaker(0.14)
    tom_low = gen_tom(0.34, 125, 65)
    tom_high = gen_tom(0.26, 210, 115)
    crash = gen_crash(1.1, 2.8)

    drums_meta = [
        ("kick_punch", "Punch Kick", "samples/drums/kick_punch.wav", kick_punch, ["kick", "punch", "edm"]),
        ("kick_808", "Deep 808 Kick", "samples/drums/kick_808.wav", kick_808, ["kick", "808", "trap", "sub"]),
        ("kick_club", "Club Kick", "samples/drums/kick_club.wav", kick_club, ["kick", "house", "club"]),
        ("kick_lofi", "Warm Lo-Fi Kick", "samples/drums/kick_lofi.wav", kick_lofi, ["kick", "lofi", "chill"]),
        ("snare_tight", "Tight Snare", "samples/drums/snare_tight.wav", snare_tight, ["snare", "tight", "pop"]),
        ("snare_lofi", "Lo-Fi Snare", "samples/drums/snare_lofi.wav", snare_lofi, ["snare", "lofi", "chill"]),
        ("snare_trap", "Snap Trap Snare", "samples/drums/snare_trap.wav", snare_trap, ["snare", "trap", "snap"]),
        ("clap_crisp", "Crisp Clap", "samples/drums/clap_crisp.wav", clap_crisp, ["clap", "house", "pop"]),
        ("clap_wide", "Wide Room Clap", "samples/drums/clap_wide.wav", clap_wide, ["clap", "wide", "reverb"]),
        ("hihat_closed", "Closed Hi-Hat", "samples/drums/hihat_closed.wav", hh_closed, ["hihat", "closed"]),
        ("hihat_tight", "Tight Hat", "samples/drums/hihat_tight.wav", hh_tight, ["hihat", "trap", "tight"]),
        ("hihat_open", "Open Hi-Hat", "samples/drums/hihat_open.wav", hh_open, ["hihat", "open"]),
        ("rim_wood", "Wood Rimshot", "samples/drums/rim_wood.wav", rim_wood, ["rim", "perc", "lofi"]),
        ("shaker_soft", "Soft Shaker", "samples/drums/shaker_soft.wav", shaker, ["shaker", "perc", "groove"]),
        ("tom_low", "Low Tom", "samples/drums/tom_low.wav", tom_low, ["tom", "perc"]),
        ("tom_high", "High Tom", "samples/drums/tom_high.wav", tom_high, ["tom", "perc"]),
        ("crash_bright", "Bright Crash", "samples/drums/crash_bright.wav", crash, ["crash", "cymbal"]),
    ]
    for sid, name, path, data, tags in drums_meta:
        dur = write_wav(path, data)
        catalog.append({"id": sid, "name": name, "category": "Drums", "path": path, "bpm": None, "key": None, "durationSec": dur, "tags": tags})

    # --- 13 Instrument One-Shots ---
    inst_meta = [
        ("inst_sub_bass", "Sub Bass (C2)", "samples/instruments/bass_sub_c2.wav", gen_inst("sub_bass", 65.41, 0.9), "C2", ["bass", "sub"]),
        ("inst_acid_bass", "Acid Bass (A1)", "samples/instruments/bass_acid_a1.wav", gen_inst("acid_bass", 55.00, 0.7), "A1", ["bass", "acid", "edm"]),
        ("inst_bass_e2", "Punch Bass (E2)", "samples/instruments/bass_punch_e2.wav", gen_inst("sub_bass", 82.41, 0.8), "E2", ["bass", "punch"]),
        ("inst_epiano", "Electric Piano (C4)", "samples/instruments/epiano_c4.wav", gen_inst("epiano", 261.63, 1.0), "C4", ["keys", "ep", "chill"]),
        ("inst_lofi_keys", "Lo-Fi Keys (A3)", "samples/instruments/lofi_keys_a3.wav", gen_inst("lofi_keys", 220.00, 1.0), "A3", ["keys", "lofi"]),
        ("inst_warm_pad", "Warm Pad (C4)", "samples/instruments/pad_warm_c4.wav", gen_inst("pad", 261.63, 1.2), "C4", ["pad", "ambient"]),
        ("inst_strings", "Lush Strings (A3)", "samples/instruments/strings_a3.wav", gen_inst("strings", 220.00, 1.2), "A3", ["strings", "pad"]),
        ("inst_pluck", "Synth Pluck (C4)", "samples/instruments/pluck_c4.wav", gen_inst("pluck", 261.63, 0.65), "C4", ["pluck", "lead"]),
        ("inst_pluck_e4", "Synth Pluck (E4)", "samples/instruments/pluck_e4.wav", gen_inst("pluck", 329.63, 0.65), "E4", ["pluck", "melody"]),
        ("inst_bell", "FM Bell (C5)", "samples/instruments/bell_c5.wav", gen_inst("bell", 523.25, 0.95), "C5", ["bell", "fm"]),
        ("inst_bell_g4", "Chime Bell (G4)", "samples/instruments/bell_g4.wav", gen_inst("bell", 392.00, 0.95), "G4", ["bell", "chime"]),
        ("inst_brass", "Analog Brass (A3)", "samples/instruments/brass_a3.wav", gen_inst("brass", 220.00, 0.85), "A3", ["brass", "stab"]),
        ("inst_lead", "Nightingale Lead (C4)", "samples/instruments/lead_c4.wav", gen_inst("lead", 261.63, 0.75), "C4", ["lead", "synth"]),
    ]
    for sid, name, path, data, key, tags in inst_meta:
        dur = write_wav(path, data)
        catalog.append({"id": sid, "name": name, "category": "Instruments", "path": path, "bpm": None, "key": key, "durationSec": dur, "tags": tags})

    # --- 10 Seamless Musical Loops ---
    def make_loop(bpm, bars=2):
        return SR * 60.0 / bpm, int((SR * 60.0 / bpm) * 4 * bars)

    # 1. House Groove 120
    spb, n = make_loop(120, 2)
    buf = [0.0] * n
    for b in range(8):
        mix_into(buf, kick_club, int(b * spb), 0.92)
        mix_into(buf, hh_open, int((b + 0.5) * spb), 0.36)
        if b % 2 == 1:
            mix_into(buf, clap_crisp, int(b * spb), 0.58)
            mix_into(buf, snare_tight, int(b * spb), 0.30)
    catalog.append({"id": "loop_house_120", "name": "House Groove 120", "category": "Loops", "path": "loops/loop_house_120.wav", "bpm": 120, "key": None, "durationSec": write_wav("loops/loop_house_120.wav", buf), "tags": ["loop", "house", "drums", "120bpm"]})

    # 2. Jakarta Lo-Fi 85
    spb, n = make_loop(85, 2)
    buf = [0.0] * n
    for bar in range(2):
        off = bar * 4
        for kb in (0.0, 1.5, 2.75):
            mix_into(buf, kick_lofi, int((off + kb) * spb), 0.78)
        for sb in (1.0, 3.0):
            mix_into(buf, snare_lofi, int((off + sb) * spb), 0.66)
        for hb in range(8):
            mix_into(buf, hh_closed, int((off + hb * 0.5 + (0.035 if hb % 2 == 1 else 0.0)) * spb), 0.25)
    catalog.append({"id": "loop_lofi_85", "name": "Jakarta Lo-Fi 85", "category": "Loops", "path": "loops/loop_lofi_85.wav", "bpm": 85, "key": None, "durationSec": write_wav("loops/loop_lofi_85.wav", buf), "tags": ["loop", "lofi", "chill", "85bpm"]})

    # 3. Trap Bounce 140
    spb, n = make_loop(140, 2)
    buf = [0.0] * n
    for kb in (0.0, 1.75, 2.5, 4.0, 5.75, 6.75):
        mix_into(buf, kick_808, int(kb * spb), 0.85)
    for sb in (2.0, 6.0):
        mix_into(buf, snare_trap, int(sb * spb), 0.78)
        mix_into(buf, clap_wide, int(sb * spb), 0.42)
    for hs in range(32):
        if hs % 2 == 0 or hs in (13, 15, 29, 31):
            mix_into(buf, hh_tight, int(hs * 0.25 * spb), 0.30)
    catalog.append({"id": "loop_trap_140", "name": "Trap Bounce 140", "category": "Loops", "path": "loops/loop_trap_140.wav", "bpm": 140, "key": None, "durationSec": write_wav("loops/loop_trap_140.wav", buf), "tags": ["loop", "trap", "808", "140bpm"]})

    # 4. Boom-Bap Classic 92
    spb, n = make_loop(92, 2)
    buf = [0.0] * n
    for kb in (0.0, 2.25, 2.5, 4.0, 6.5):
        mix_into(buf, kick_punch, int(kb * spb), 0.86)
    for sb in (1.0, 3.0, 5.0, 7.0):
        mix_into(buf, snare_lofi, int(sb * spb), 0.74)
    for hb in range(16):
        mix_into(buf, hh_closed, int(hb * 0.5 * spb), 0.26 if hb % 2 == 0 else 0.17)
    catalog.append({"id": "loop_boombap_92", "name": "Boom-Bap Classic 92", "category": "Loops", "path": "loops/loop_boombap_92.wav", "bpm": 92, "key": None, "durationSec": write_wav("loops/loop_boombap_92.wav", buf), "tags": ["loop", "hiphop", "boombap", "92bpm"]})

    # 5. Percussion Shaker 118
    spb, n = make_loop(118, 2)
    buf = [0.0] * n
    for hs in range(32):
        mix_into(buf, shaker, int(hs * 0.25 * spb), 0.42 if hs % 4 == 2 else 0.22)
    for rb in (1.5, 3.5, 5.5, 7.5):
        mix_into(buf, rim_wood, int(rb * spb), 0.45)
    catalog.append({"id": "loop_perc_118", "name": "Shaker & Rim 118", "category": "Loops", "path": "loops/loop_perc_118.wav", "bpm": 118, "key": None, "durationSec": write_wav("loops/loop_perc_118.wav", buf), "tags": ["loop", "perc", "shaker", "118bpm"]})

    # 6. Night Arp Am 120
    spb, n = make_loop(120, 2)
    buf = [0.0] * n
    arp_notes = [220.0, 261.63, 329.63, 392.0, 329.63, 261.63, 220.0, 329.63] * 2
    for idx, freq in enumerate(arp_notes):
        mix_into(buf, gen_inst("pluck", freq, 0.35), int(idx * 0.5 * spb), 0.55)
    catalog.append({"id": "loop_synth_arp_120", "name": "Night Arp Am 120", "category": "Loops", "path": "loops/loop_synth_arp_120.wav", "bpm": 120, "key": "Am", "durationSec": write_wav("loops/loop_synth_arp_120.wav", buf), "tags": ["loop", "synth", "arp", "120bpm"]})

    # 7. Sub Bassline Am 120
    spb, n = make_loop(120, 2)
    buf = [0.0] * n
    bass_seq = [(0.0, 110.0), (1.5, 110.0), (2.5, 130.81), (3.5, 98.0), (4.0, 87.31), (5.5, 87.31), (6.5, 98.0), (7.5, 110.0)]
    for bt, freq in bass_seq:
        mix_into(buf, gen_inst("sub_bass", freq, 0.45), int(bt * spb), 0.78)
    catalog.append({"id": "loop_bass_120", "name": "Sub Bassline Am 120", "category": "Loops", "path": "loops/loop_bass_120.wav", "bpm": 120, "key": "Am", "durationSec": write_wav("loops/loop_bass_120.wav", buf), "tags": ["loop", "bass", "120bpm"]})

    # 8. Lo-Fi Electric Piano Chords 85 Dm9
    spb, n = make_loop(85, 2)
    buf = [0.0] * n
    for chord_beat, freqs in [(0.0, [293.66, 349.23, 440.0, 523.25]), (4.0, [261.63, 329.63, 392.0, 493.88])]:
        for f in freqs:
            mix_into(buf, gen_inst("lofi_keys", f, 2.2), int(chord_beat * spb), 0.28)
    catalog.append({"id": "loop_lofi_chords_85", "name": "Lo-Fi EP Chords 85", "category": "Loops", "path": "loops/loop_lofi_chords_85.wav", "bpm": 85, "key": "Dm", "durationSec": write_wav("loops/loop_lofi_chords_85.wav", buf), "tags": ["loop", "chords", "lofi", "85bpm"]})

    # 9. Club Brass Stabs 124 Am
    spb, n = make_loop(124, 2)
    buf = [0.0] * n
    for bt in (0.0, 1.5, 4.0, 5.5, 7.0):
        for f in (220.0, 261.63, 329.63):
            mix_into(buf, gen_inst("brass", f, 0.35), int(bt * spb), 0.28)
    catalog.append({"id": "loop_brass_124", "name": "Club Brass Stabs 124", "category": "Loops", "path": "loops/loop_brass_124.wav", "bpm": 124, "key": "Am", "durationSec": write_wav("loops/loop_brass_124.wav", buf), "tags": ["loop", "brass", "house", "124bpm"]})

    # 10. Nightingale Bell Hook 118 Am
    spb, n = make_loop(118, 2)
    buf = [0.0] * n
    for bt, f in [(0.0, 523.25), (1.0, 659.25), (2.0, 587.33), (3.0, 523.25), (4.5, 440.0), (6.0, 493.88), (7.0, 523.25)]:
        mix_into(buf, gen_inst("bell", f, 0.65), int(bt * spb), 0.42)
    catalog.append({"id": "loop_bell_hook_118", "name": "Nightingale Bell 118", "category": "Loops", "path": "loops/loop_bell_hook_118.wav", "bpm": 118, "key": "Am", "durationSec": write_wav("loops/loop_bell_hook_118.wav", buf), "tags": ["loop", "bell", "hook", "118bpm"]})

    manifest = {
        "schema": "soundcraft.audio-library/v1",
        "name": "SoundCraft Core Library",
        "generator": "scripts/generate_audio_library.py",
        "sampleRate": SR,
        "channels": 1,
        "format": "PCM_16",
        "license": "CC0 / Original Synthesized",
        "items": catalog,
    }

    for dest in (os.path.join(OUT, "catalog.json"), os.path.join(XPLAT_DIR, "catalog.json")):
        with open(dest, "w") as f:
            json.dump(manifest, f, indent=2)

    total_bytes = sum(
        os.path.getsize(os.path.join(root, fn))
        for root, _, files in os.walk(OUT)
        for fn in files
    )
    print(f"Generated {len(catalog)} assets, total size: {total_bytes / 1024:.1f} KB")


if __name__ == "__main__":
    main()
