# SoundCraft Cross-Platform Audio Library (`v1`)

Library audio bawaan yang dirancang portabel dan bebas royalti (`CC0 / Original Synthesized`) untuk digunakan lintas platform (**Android**, **Desktop Rust**, **WebAssembly**, dan **iOS**).

## Skema Manifest (`catalog.json`)

```json
{
  "schema": "soundcraft.audio-library/v1",
  "name": "SoundCraft Core Library",
  "sampleRate": 44100,
  "channels": 1,
  "format": "PCM_16",
  "license": "CC0 / Original Synthesized",
  "items": [
    {
      "id": "kick_punch",
      "name": "Punch Kick",
      "category": "Drums",
      "path": "samples/drums/kick_punch.wav",
      "bpm": null,
      "key": null,
      "durationSec": 0.42,
      "tags": ["kick", "punch", "edm"]
    }
  ]
}
```

## Isi Library (18 Aset)

- **Drum One-Shots (`samples/drums/`)** — `Punch Kick`, `Deep 808 Kick`, `Tight Snare`, `Lo-Fi Snare`, `Crisp Clap`, `Closed Hi-Hat`, `Open Hi-Hat`, `Low Tom`, `Bright Crash`.
- **Instrumen (`samples/instruments/`)** — `Sub Bass (C2)`, `Electric Piano (C4)`, `Warm Pad (C4)`, `Synth Pluck (C4)`, `FM Bell (C5)`.
- **Loop (`loops/`)** — `House Groove 120`, `Jakarta Lo-Fi 85`, `Night Arp Am 120`, `Sub Bassline Am 120`.

Pada aplikasi Android, file WAV & `catalog.json` dikemas di `app/src/main/assets/audio/` sehingga seluruh aset tersedia 100% offline.
