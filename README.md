# SoundCraft Android (Shyntax Studio)

Aplikasi Digital Audio Workstation (DAW) Android native berbasis **Kotlin + Jetpack Compose** yang terinspirasi dari [storytold/soundcraft](https://github.com/storytold/soundcraft), dirancang ulang khusus untuk layar sentuh tablet & HP dalam mode landscape.

## Fitur Utama

- **Edit Window (Multitrack Timeline):** Track Drums, Instrument (MIDI), dan Audio dengan header M/S/R, volume slider, ruler Bars|Beats, loop region, marker, preview waveform/MIDI/step-grid, mode `Grid / Slip / Shuffle`, alat `Smart / Draw / Split / Erase`, duplikasi clip, dan zoom timeline.
- **Mix Window (Console Mixer):** Channel strip vertikal dengan fader dB, pan, reverb send, akses cepat FX, tombol Mute/Solo, LED peak meter live, serta Master Fader stereo.
- **Piano Roll MIDI Editor:** Keyboard virtual yang dapat langsung dimainkan, grid 16th-note untuk menambah/menghapus note, pilihan durasi (`1/16`–`1/2`), pergeseran oktaf, dan 5 preset synth (`Lead`, `Warm Pad`, `Sub Bass`, `Pluck`, `Bell`).
- **Drum Sequencer & Live Pads:** Step sequencer 8 baris × 16 langkah dengan preset pola (`Basic`, `House`, `Trap`) dan 8 pad drum live bergaya MPC (Kick, Snare, Clap, CHH, OHH, Low Tom, High Tom, Crash).
- **FX Insert Rack (DSP Realtime):** 5 efek stereo pure-Kotlin — **3-Band EQ**, **Compressor**, **Saturator**, **Mod Delay**, dan **Plate Reverb** — dengan bypass per plugin.
- **Perekaman & Import Audio:** Rekam mikrofon langsung ke track Audio (`AudioRecord`) atau impor file WAV 16-bit PCM dari penyimpanan perangkat.
- **Session & Export WAV:** Simpan/buka session format `.scraft.json`, Undo/Redo hingga 40 langkah, serta **Bounce Mix** offline ke stereo 16-bit WAV (44.1 kHz) lengkap dengan laporan Peak/RMS dan tombol Share.
- **Demo Bawaan ("Nightingale Demo"):** Langsung bisa diputar saat aplikasi dibuka.

## Build APK

Prasyarat: Android SDK (`compileSdk 35`), JDK 17+, Gradle 8.8+.

```bash
gradle assembleDebug
```

Hasil APK:
`app/build/outputs/apk/debug/app-debug.apk`

Atau buka folder proyek ini di **Android Studio** dan klik **Run**.

## Struktur Proyek

```text
app/src/main/java/studio/shyntax/soundcraft/
├── MainActivity.kt               # Entry point Compose & izin audio/SAF
├── model/SessionModels.kt        # Model data Session/Track/Clip/MIDI + DemoSessionFactory
├── audio/
│   ├── AudioEngine.kt            # AudioTrack low-latency streaming, metering, mic record & WAV bounce
│   ├── SynthVoices.kt            # Synth polifonik, drum synth 8 suara, metronom
│   ├── DspEffects.kt             # EQ, Compressor, Saturator, Stereo Delay, Plate Reverb
│   └── WavUtils.kt               # Reader/writer WAV 16-bit PCM & peak waveform
├── data/SessionRepository.kt     # Simpan/buka .scraft.json & import WAV
└── ui/
    ├── DawViewModel.kt           # StateFlow, Undo/Redo, transport & aksi DAW
    ├── theme/Theme.kt            # Palet studio gelap terinspirasi SoundCraft
    └── components/               # TransportBar, EditWindow, MixWindow, PianoRoll, DrumSequencer, PluginRack, Dialogs
```

## Lisensi & Atribusi

Proyek ini adalah implementasi Android native terpisah yang terinspirasi oleh konsep dan antarmuka [storytold/soundcraft](https://github.com/storytold/soundcraft) (Apache-2.0 / MIT).
