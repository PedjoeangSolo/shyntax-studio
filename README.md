# SoundCraft Android (Shyntax Studio)

Aplikasi Digital Audio Workstation (DAW) Android native berbasis **Kotlin + Jetpack Compose** yang terinspirasi dari [storytold/soundcraft](https://github.com/storytold/soundcraft), dirancang khusus untuk layar sentuh tablet & HP dalam mode landscape.

## Fitur Utama

- **Edit Window (Multitrack Timeline):** Track Drums, Instrument (MIDI), dan Audio dengan header M/S/R, volume slider, ruler Bars|Beats, loop region, marker, preview waveform/MIDI/step-grid, mode `Grid / Slip / Shuffle`, alat `Smart / Draw / Split / Erase`, duplikasi clip, dan zoom timeline.
- **Mix Window (Console Mixer):** Channel strip vertikal dengan fader dB, pan, reverb send, akses cepat FX, tombol Mute/Solo, LED peak meter live, serta Master Fader stereo.
- **Piano Roll MIDI Editor:** Keyboard virtual yang dapat langsung dimainkan, grid 16th-note, pilihan durasi (`1/16`–`1/2`), pergeseran oktaf, dan **10 preset synth** (`Lead`, `Warm Pad`, `Sub Bass`, `Pluck`, `Bell`, `Brass`, `Strings`, `808 Sub`, `Lo-Fi Keys`, `Retro Sqr`).
- **Drum Sequencer & Live Pads:** Step sequencer 8×16 dengan preset pola (`Basic`, `House`, `Trap`) dan 8 Live Pads bergaya MPC.
- **Library Audio Bawaan (40 Aset WAV Offline):** Tab `Library` dengan filter kategori (**All / Drums / Loops / Instruments**), pencarian, tombol **Play** (preview audio live), dan tombol `+` untuk memasukkan sample langsung ke timeline.
  - Seluruh aset dibangkitkan secara deterministik dari [scripts/generate_audio_library.py](scripts/generate_audio_library.py) (CC0 / Original Synthesized).
  - Manifest portabel tersedia di `audio-library/catalog.json` (`soundcraft.audio-library/v1`).
- **FX Insert Rack (DSP Realtime) + 6 Preset Siap Pakai:**
  - Efek stereo pure-Kotlin: **3-Band EQ**, **Compressor**, **Saturator**, **Mod Delay**, **Plate Reverb**.
  - Preset satu klik: `Vocal Air`, `Punchy Drums`, `Warm Bass`, `Dreamy Space`, `Lo-Fi Tape`, `Master Glue`.
- **3 Demo Session Siap Putar (dengan sample bawaan):**
  - **Nightingale Demo (118 BPM)** — memakai loop `Shaker & Rim 118`
  - **Jakarta Lo-Fi (85 BPM)** — memakai loop `Lo-Fi EP Chords 85`
  - **Club House (124 BPM)** — memakai loop `Club Brass Stabs 124`
- **Perekaman & Import Audio yang Aman:**
  - Rekam mikrofon **streaming langsung ke disk** (hemat memori untuk rekaman panjang), berhenti secara **asinkron** di background thread agar UI tidak freeze, dan selalu masuk ke **track yang tepat** (`targetTrackId`).
  - Import mendukung **MP3, M4A, AAC, OGG, FLAC, dan WAV** melalui `MediaExtractor` + `MediaCodec`.
- **Audio Engine Latensi Rendah & Lifecycle Aman:**
  - Membaca `PROPERTY_OUTPUT_SAMPLE_RATE` dan `PROPERTY_OUTPUT_FRAMES_PER_BUFFER` perangkat melalui `AudioManager` untuk buffer rendah latensi.
  - Playback otomatis berhenti dan rekaman difinalisasi saat aplikasi masuk background (`ON_STOP`).
- **Session & Export WAV:** Simpan/buka `.scraft.json`, Undo/Redo hingga 40 langkah, serta **Bounce Mix** offline ke stereo 16-bit WAV lengkap dengan laporan Peak/RMS dan tombol Share.

## Build & Jalankan Tes

Repository sudah menyertakan **Gradle Wrapper** (`./gradlew`), sehingga bisa langsung di-build setelah `git clone`:

```bash
git clone https://github.com/PedjoeangSolo/shyntax-studio.git
cd shyntax-studio

# Jalankan unit test JUnit 4
./gradlew testDebugUnitTest

# Build Debug APK
./gradlew assembleDebug
```

Hasil APK:
`app/build/outputs/apk/debug/app-debug.apk`

### Regenerasi Library Audio

```bash
python3 scripts/generate_audio_library.py
```

## Struktur Proyek

```text
├── scripts/generate_audio_library.py   # Generator deterministik 40 aset WAV + catalog.json
├── audio-library/                      # Manifest lintas platform (soundcraft.audio-library/v1)
├── gradlew / gradlew.bat / gradle/     # Gradle Wrapper 8.8
└── app/src/
    ├── main/assets/audio/              # 40 file WAV offline (Drums, Instruments, Loops)
    ├── main/res/drawable/              # Aset ikon vektor UI studio
    ├── test/java/studio/shyntax/soundcraft/
    │   ├── SessionModelsTest.kt        # Tes dB/MIDI, formatter, DrumPattern, demo sessions
    │   ├── WavUtilsTest.kt             # Tes WAV mono/stereo & streaming peaks
    │   └── PresetLibraryTest.kt        # Tes validitas preset synth & FX
    └── main/java/studio/shyntax/soundcraft/
        ├── MainActivity.kt
        ├── model/                      # SessionModels, PresetLibrary
        ├── audio/                      # AudioEngine, MediaAudioDecoder, SynthVoices, DspEffects, WavUtils
        ├── data/                       # SessionRepository, AudioLibraryRepository
        └── ui/                         # DawViewModel, Theme, Edit/Mix/Piano/Drums/Library/FX/Dialogs
```
