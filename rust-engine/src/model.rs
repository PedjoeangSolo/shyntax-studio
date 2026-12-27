//! Core data structures for the Shyntax Studio native Rust audio engine.

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum ChannelKind {
    Drum = 0,
    Instrument = 1,
    Audio = 2,
}

impl ChannelKind {
    pub fn from_i32(v: i32) -> Self {
        match v {
            0 => Self::Drum,
            2 => Self::Audio,
            _ => Self::Instrument,
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum SynthKind {
    MiniSynth = 0,
    SuperSaw = 1,
    ThreeXOsc = 2,
    SubBass808 = 3,
    WarmPad = 4,
    Pluck = 5,
    FmKeys = 6,
    AnalogBrass = 7,
    LushStrings = 8,
    RetroLead = 9,
}

impl SynthKind {
    pub fn from_i32(v: i32) -> Self {
        match v {
            0 => Self::MiniSynth,
            1 => Self::SuperSaw,
            2 => Self::ThreeXOsc,
            3 => Self::SubBass808,
            4 => Self::WarmPad,
            5 => Self::Pluck,
            6 => Self::FmKeys,
            7 => Self::AnalogBrass,
            8 => Self::LushStrings,
            _ => Self::RetroLead,
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum EffectKind {
    Eq3Band = 0,
    Filter = 1,
    Distortion = 2,
    Chorus = 3,
    Compressor = 4,
    Delay = 5,
    Reverb = 6,
    Flanger = 7,
    Phaser = 8,
    Tremolo = 9,
    Spreader = 10,
}

impl EffectKind {
    pub fn from_i32(v: i32) -> Self {
        match v {
            0 => Self::Eq3Band,
            1 => Self::Filter,
            2 => Self::Distortion,
            3 => Self::Chorus,
            4 => Self::Compressor,
            5 => Self::Delay,
            7 => Self::Flanger,
            8 => Self::Phaser,
            9 => Self::Tremolo,
            10 => Self::Spreader,
            _ => Self::Reverb,
        }
    }
}

#[derive(Clone, Debug)]
pub struct SynthParams {
    pub kind: SynthKind,
    pub cutoff: f32,    // 0.05..1.0
    pub resonance: f32, // 0.0..0.9
    pub attack: f32,    // seconds
    pub release: f32,   // seconds
    pub detune: f32,    // 0.0..1.0
}

impl Default for SynthParams {
    fn default() -> Self {
        Self {
            kind: SynthKind::MiniSynth,
            cutoff: 0.55,
            resonance: 0.2,
            attack: 0.01,
            release: 0.22,
            detune: 0.25,
        }
    }
}

#[derive(Clone, Debug)]
pub struct FxModule {
    pub id: u32,
    pub kind: EffectKind,
    pub bypassed: bool,
    pub p0: f32,
    pub p1: f32,
    pub p2: f32,
}

#[derive(Clone, Debug)]
pub struct MidiNote {
    pub pitch: i32,
    pub start_beat: f32,
    pub duration_beats: f32,
    pub velocity: f32, // 0.0..1.0
}

#[derive(Clone, Debug)]
pub struct Clip {
    pub start_beat: f32,
    pub length_beats: f32,
    pub muted: bool,
    pub gain_linear: f32,
    pub notes: Vec<MidiNote>,
    /// 8 rows x 16 steps bitmask (128 booleans packed into 8 u16 row masks).
    pub drum_rows: [u16; 8],
    pub has_drum_pattern: bool,
    pub audio_path: Option<String>,
    pub offset_sec: f32,
    pub level: Vec<(f32, f32)>,
    pub balance: Vec<(f32, f32)>,
}

#[derive(Clone, Debug)]
pub struct Channel {
    pub id: u32,
    pub kind: ChannelKind,
    pub volume_db: f32,
    pub pan: f32, // -1.0..1.0
    pub muted: bool,
    pub solo: bool,
    pub send_reverb: f32,
    pub synth: SynthParams,
    pub fx: Vec<FxModule>,
    pub clips: Vec<Clip>,
}

#[derive(Clone, Debug)]
pub struct ProjectState {
    pub bpm: f32,
    pub time_sig_num: i32,
    pub loop_enabled: bool,
    pub loop_start_beat: f32,
    pub loop_end_beat: f32,
    pub metronome_enabled: bool,
    pub swing: f32, // 0.0..0.5
    pub master_volume_db: f32,
    pub master_muted: bool,
    pub channels: Vec<Channel>,
}

impl Default for ProjectState {
    fn default() -> Self {
        Self {
            bpm: 124.0,
            time_sig_num: 4,
            loop_enabled: true,
            loop_start_beat: 0.0,
            loop_end_beat: 16.0,
            metronome_enabled: false,
            swing: 0.0,
            master_volume_db: -1.0,
            master_muted: false,
            channels: Vec::new(),
        }
    }
}

#[inline]
pub fn db_to_linear(db: f32) -> f32 {
    if db <= -59.5 {
        0.0
    } else {
        10.0_f32.powf(db / 20.0)
    }
}

#[inline]
pub fn linear_to_db(lin: f32) -> f32 {
    if lin <= 0.0001 {
        -60.0
    } else {
        (20.0 * lin.log10()).clamp(-60.0, 12.0)
    }
}

#[inline]
pub fn midi_to_freq(midi: i32) -> f32 {
    440.0 * 2.0_f32.powf((midi - 69) as f32 / 12.0)
}
