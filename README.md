# Shyntax Studio Mobile (Kotlin + Rust DAW)

Aplikasi Digital Audio Workstation (DAW) Android yang dibangun dengan arsitektur hybrid **Kotlin (Jetpack Compose UI & Android I/O)** + **Rust (`libshyntax_engine.so` Native Real-Time DSP/Synth Engine via JNI)**.

## Pemutaran dan navigasi

- Ketuk ikon track untuk mute, solo atau arm rekaman. Geser fader di bawah nama track untuk mengatur volume.
- Ketuk klip untuk memilihnya, ketuk dua kali untuk membuka editor, atau tahan untuk mengulang, menyalin, atau menghapus klip. Not piano, langkah drum dan gelombang audio tampil sesuai isi klip.
- Ketuk penggaris untuk berpindah posisi. Tahan lalu seret untuk memilih rentang loop. Buka **Tools** untuk Snap, Draw, Slice, Delete dan Import. Tekan **+** untuk menambah track.
- Cubit dua jari di timeline Playlist untuk mengubah skala horizontal. Tombol zoom tetap tersedia di toolbar.
- Transport bawah menyesuaikan lebar layar. Buka menu tiga titik untuk proyek, ekspor, kontrol tambahan dan statistik output. Indikator audio gaps menghitung kekurangan data antrean dan xrun perangkat sejak stream dibuka. Nilai ini bukan pengukuran latensi.
- AAudio meminta mode low latency dengan dua blok antrean awal. Jika terjadi kekurangan data, antrean dapat bertambah hingga empat blok. Callback Rust hanya membaca antrean atomik dan mengisi bagian kosong dengan nol. Worker render terpisah masih menggunakan mutex untuk sinkronisasi data proyek. AudioTrack menangani perangkat yang gagal membuka AAudio atau kehilangan stream.
- Impor mempertahankan kanal kiri dan kanan untuk preview, timeline, stretch, serta ekspor WAV. Rekaman mikrofon tetap mono. Audio multikanal menggunakan dua kanal pertama. Batas pemutaran 24 MiB dihitung dari WAV hasil decode.

## Shape

Pilih klip di Playlist dan buka Shape. Ketuk dua kali klip audio untuk langsung membuka editor.

- **Volume dan Pan**. Ketuk grafik untuk menambah atau mengganti titik pada grid 1/32 panjang klip. Tekan lama untuk menghapus titik interior. Apply curves menyimpan kedua kurva. Perubahan mengikuti panjang klip dan mengatur hasil track sesudah efek, termasuk semua suara yang tumpang tindih pada track itu. Dua kurva aktif pada posisi yang sama dikalikan.
- **Slice**. Pilih 2, 4, 8, atau 16 bagian. Ketuk segmen untuk menentukan urutan, termasuk pengulangan. Posisi yang belum diisi mengikuti urutan asal. Tombol Slice menampilkan urutan hasil dan membagi klip secara nondestruktif.
- **Stretch**. Pilih durasi 50–200% dan tekan Stretch. Rust memproses audio mono atau stereo dengan WSOLA yang memakai posisi potong sama untuk kedua kanal di luar thread playback dan menulis WAV baru. Batas durasi sumber 120 detik dengan ukuran sumber maksimum 64 MiB dan hasil maksimum 24 MiB sesuai batas playback. Transien atau materi kompleks bisa mengalami artefak. Klip lain tetap pada posisinya.
- Terapkan satu operasi sebelum beralih atau meninggalkan editor. Undo dan Redo tersedia pada transport. Simpan sesi untuk membuka ulang kurva dan posisi sampel. Pertahankan berkas WAV sumber dan hasil stretch.

## Modulasi stereo

Pilih track, buka **Rack**, lalu pilih **Orbit** untuk memasang rangkaian Phaser, Tremolo dan Spreader. Untuk menambah satu efek, geser baris **Add FX Module**. Atur Mix ke 0% untuk mendengar sinyal asli.

| Modul | Implementasi Shyntax | Kontrol |
| --- | --- | --- |
| Flanger | Delay pendek dengan sapuan berlawanan di kanal kiri dan kanan | Rate, Depth, Mix |
| Phaser | Empat filter all-pass dengan frekuensi yang berubah | Rate, Depth, Mix |
| Tremolo | Modulasi amplitudo sinusoidal pada kedua kanal | Rate, Depth, Mix |
| Spreader | Salinan tertunda dengan polaritas berlawanan agar penjumlahan mono tetap stabil | Delay, Width, Mix |

Referensi fungsi berasal dari [manual FL Studio Mobile](https://www.image-line.com/fl-studio-learning/fl-studio-mobile-online-manual/html/plugins/FL%20Studio%20Mobile.htm). Algoritme dan rentang parameter dirancang untuk Shyntax. Playback dan ekspor WAV memakai rack Rust yang sama.

## Pembagian Bahasa & Arsitektur

### 1. Rust Native Audio Engine (`rust-engine/` → `libshyntax_engine.so`)
Menangani seluruh pemrosesan audio real-time dan offline tanpa garbage-collection pause (zero external crates, pure `std` + C-ABI JNI):
- **10 Polyphonic Synth Engines (32 voices):** `MiniSynth`, `SuperSaw` (7-osc stereo unison), `3xOsc`, `808 Sub`, `Warm Pad`, `Pluck`, `FM Keys`, `Analog Brass`, `Lush Strings`, `Retro Lead` — masing-masing dengan SVF filter (`Cutoff`, `Resonance`), `Detune`, dan `Attack`/`Release` real-time.
- **8-Pad Drum Rack & Swing Step Sequencer:** Isolasi per channel, groove swing (`0%–50%`), dan metronome presisi tinggi.
- **11 Stereo DSP FX Modules (keyed per insert ID):** `Param EQ`, `Multi Filter` (LP/HP/BP), `Distortion`, `Chorus`, `Compressor`, `Tape Delay` (ping-pong), `Plate Reverb`, `Flanger`, `Phaser`, `Tremolo`, dan `Spreader` + shared reverb send bus & soft limiter.
- **Resampling & Offline WAV Bounce:** Linear-interpolated resampling untuk audio clip & WAV preview + offline 16-bit stereo WAV bounce lock-free (tidak memblokir audio thread).

### 2. Kotlin + Jetpack Compose (`app/`)
Tab editor di atas, transport di bawah, dan track berwarna di atas latar grafit.
- **Bottom Transport Bar:** Badge status engine `RUST`, Play/Stop/Record/Loop/Metronome, posisi bar dan beat + BPM, tab **Playlist / Shape / Step Seq / Piano Roll / Mixer / Samples**, Undo/Redo, tombol toggle **RACK** & **KEYS**, VU meter, dan export **WAV**.
- **Right-Side Channel Rack Drawer (`RACK`):** Panel untuk memilih preset synth, mengatur knob `Cutoff / Resonance / Detune / Attack / Release` secara live, serta mengelola stack FX (tambah, bypass, preset 1-tap, parameter).
- **Bottom Performance Dock (`KEYS`):** Dock bawah yang bisa dibuka/tutup — otomatis menampilkan **keyboard piano 2 oktaf** (`Oct -` / `Oct +`) untuk track Instrument atau **8 MPC Live Drum Pads** untuk track Drum.
- **Step Sequencer:** 16 langkah dengan warna per instrumen, slider **Swing** real-time, 5 preset groove (`Basic`, `House`, `Trap`, `EDM`, `Boom-Bap`), dan 2×4 Live Pads.
- **Playlist, Piano Roll, Mixer & Samples:** Multitrack timeline dengan waveform preview, vertical console faders + LED meters, Piano Roll sentuh, 40 sample/loop WAV offline (`scripts/generate_audio_library.py`), rekaman mikrofon streaming langsung ke disk, serta import MP3/M4A/AAC/OGG/FLAC/WAV via `MediaExtractor` + `MediaCodec`.

## Build & Tes Lokal

```bash
# 1. Jalankan unit test Rust DSP/Synth/Bounce engine
cargo test --manifest-path rust-engine/Cargo.toml

# 2. Cross-compile native Rust .so (memerlukan Android NDK & rustup Android targets)
# Lihat langkah otomatis di .github/workflows/android-build.yml

# 3. Jalankan unit test Kotlin & build Debug APK
./gradlew testDebugUnitTest assembleDebug
```

Hasil APK (termasuk `libshyntax_engine.so` untuk `arm64-v8a`, `armeabi-v7a`, dan `x86_64`):
`app/build/outputs/apk/debug/app-debug.apk`

## Struktur Proyek

```text
├── rust-engine/                         # Native Rust audio/synth/DSP/WAV engine (cdylib via JNI)
│   ├── Cargo.toml
│   └── src/
│       ├── lib.rs                       # Module root & Rust unit tests
│       ├── model.rs                     # Channel, SynthParams, FxModule, Clip, ProjectState
│       ├── synth.rs                     # MiniSynth, SuperSaw, 3xOsc, 808 Sub, Pad, Pluck, FM, dll.
│       ├── drums.rs                     # 8-pad DrumPool terisolasi per track + Metronome
│       ├── dsp.rs                       # 7 modul stereo FX + ChannelFxRack
│       ├── engine.rs                    # DawEngine mixer, swing sequencer, resampler, WAV bounce
│       ├── wav.rs                       # Pure Rust 16-bit WAV reader & writer
│       └── jni_bridge.rs                # Zero-dependency C-ABI JNI bridge ke Kotlin
├── scripts/generate_audio_library.py    # Generator deterministik 40 aset WAV + catalog.json
├── audio-library/                       # Manifest library audio lintas platform
└── app/src/
    ├── main/assets/audio/               # 40 file WAV offline (Drums, Instruments, Loops)
    ├── test/java/studio/shyntax/soundcraft/
    └── main/java/studio/shyntax/soundcraft/
        ├── MainActivity.kt              # Layout Shyntax (Transport + Workspace + Rack + Keys)
        ├── nativeengine/RustAudioBridge.kt
        ├── model/                       # SessionModels, PresetLibrary
        ├── audio/                       # AudioEngine (AAudio + AudioTrack + AudioRecord + Rust JNI), MediaAudioDecoder
        ├── data/                        # SessionRepository, AudioLibraryRepository
        └── ui/                          # DawViewModel, Theme, Edit/Mix/Piano/Drums/Library/FlRackDrawer/FlPerformanceDock
```
