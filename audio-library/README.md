# SoundCraft Cross-Platform Audio Library (`v1`)

Library audio bawaan yang dirancang portabel dan bebas royalti (`CC0 / Original Synthesized`) untuk digunakan lintas platform.

Seluruh **40 file WAV** dihasilkan secara deterministik dari kode matematika menggunakan skrip:

```bash
python3 scripts/generate_audio_library.py
```

Tidak ada sample eksternal/pihak ketiga — siapa pun dapat mereproduksi seluruh aset dan `catalog.json` bit-for-bit dari kode sumber.

## Isi Library (40 Aset, 44.1 kHz, 16-bit PCM)

- **17 Drum One-Shots (`samples/drums/`):** Punch Kick, Deep 808 Kick, Club Kick, Warm Lo-Fi Kick, Tight Snare, Lo-Fi Snare, Snap Trap Snare, Crisp Clap, Wide Room Clap, Closed Hi-Hat, Tight Hat, Open Hi-Hat, Wood Rimshot, Soft Shaker, Low Tom, High Tom, Bright Crash.
- **13 Instrumen (`samples/instruments/`):** Sub Bass (C2), Acid Bass (A1), Punch Bass (E2), Electric Piano (C4), Lo-Fi Keys (A3), Warm Pad (C4), Lush Strings (A3), Synth Pluck (C4 & E4), FM Bell (C5), Chime Bell (G4), Analog Brass (A3), Nightingale Lead (C4).
- **10 Loop (`loops/`):** House Groove 120, Jakarta Lo-Fi 85, Trap Bounce 140, Boom-Bap Classic 92, Shaker & Rim 118, Night Arp Am 120, Sub Bassline Am 120, Lo-Fi EP Chords 85, Club Brass Stabs 124, Nightingale Bell 118.

Pada aplikasi Android, file WAV & `catalog.json` dikemas di `app/src/main/assets/audio/` sehingga seluruh aset tersedia 100% offline.
