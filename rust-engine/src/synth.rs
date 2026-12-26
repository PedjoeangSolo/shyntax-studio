//! Native Rust polyphonic synthesizers inspired by FL Studio Mobile:
//! MiniSynth, SuperSaw (7-osc unison), 3xOsc, 808 Sub, Warm Pad, Pluck, FM Keys, Brass, Strings, Retro Lead.

use std::f64::consts::PI;

use crate::model::{midi_to_freq, SynthKind, SynthParams};

#[derive(Clone)]
struct Voice {
    active: bool,
    channel_id: u32,
    pitch: i32,
    freq: f64,
    velocity: f32,
    phases: [f64; 7],
    env: f32,
    stage: u8, // 0=atk, 1=dec, 2=sus, 3=rel
    svf_lp: f32,
    svf_bp: f32,
    remaining_samples: i32,
    infinite_hold: bool,
}

impl Voice {
    fn new() -> Self {
        Self {
            active: false,
            channel_id: 0,
            pitch: 60,
            freq: 440.0,
            velocity: 0.8,
            phases: [0.0; 7],
            env: 0.0,
            stage: 0,
            svf_lp: 0.0,
            svf_bp: 0.0,
            remaining_samples: 0,
            infinite_hold: false,
        }
    }
}

pub struct SynthPool {
    sr: f32,
    voices: Vec<Voice>,
}

impl SynthPool {
    pub fn new(sr: f32, max_voices: usize) -> Self {
        Self {
            sr,
            voices: vec![Voice::new(); max_voices],
        }
    }

    pub fn trigger_note(
        &mut self,
        channel_id: u32,
        pitch: i32,
        velocity: f32,
        duration_samples: i32,
        infinite_hold: bool,
    ) {
        let idx = self
            .voices
            .iter()
            .position(|v| !v.active)
            .unwrap_or_else(|| {
                self.voices
                    .iter()
                    .enumerate()
                    .min_by(|a, b| a.1.env.total_cmp(&b.1.env))
                    .map(|(i, _)| i)
                    .unwrap_or(0)
            });

        let v = &mut self.voices[idx];
        v.active = true;
        v.channel_id = channel_id;
        v.pitch = pitch;
        v.freq = midi_to_freq(pitch) as f64;
        v.velocity = velocity.clamp(0.05, 1.0);
        // Slightly spread initial phases for lush unison without click
        for (k, ph) in v.phases.iter_mut().enumerate() {
            *ph = (k as f64) * 0.137;
        }
        v.env = 0.0;
        v.stage = 0;
        v.svf_lp = 0.0;
        v.svf_bp = 0.0;
        v.remaining_samples = duration_samples.max((self.sr * 0.035) as i32);
        v.infinite_hold = infinite_hold;
    }

    pub fn release_note(&mut self, channel_id: u32, pitch: i32) {
        for v in &mut self.voices {
            if v.active && v.channel_id == channel_id && v.pitch == pitch && v.stage < 3 {
                v.stage = 3;
                v.infinite_hold = false;
            }
        }
    }

    pub fn stop_all(&mut self) {
        for v in &mut self.voices {
            v.active = false;
            v.env = 0.0;
        }
    }

    pub fn render_channel(&mut self, channel_id: u32, params: &SynthParams, left: &mut [f32], right: &mut [f32]) {
        let sr = self.sr;
        let sr64 = sr as f64;
        let (def_atk, def_dec, sustain, def_rel, gain, base_cut) = preset_defaults(params.kind);
        let atk_s = params.attack.clamp(0.002, 1.5).max(def_atk * 0.25);
        let rel_s = params.release.clamp(0.02, 2.5).max(def_rel * 0.25);

        let atk_step = 1.0 / (atk_s * sr).max(1.0);
        let dec_step = (1.0 - sustain) / (def_dec * sr).max(1.0);
        let rel_step = 1.0 / (rel_s * sr).max(1.0);

        let user_cut = params.cutoff.clamp(0.05, 1.0);
        let q = (1.0 - params.resonance.clamp(0.0, 0.88)).max(0.12);
        let detune_amt = params.detune.clamp(0.0, 1.0) as f64;

        // 7-osc unison detune ratios for SuperSaw
        const UNISON_OFFSETS: [f64; 7] = [-0.026, -0.016, -0.007, 0.0, 0.007, 0.016, 0.026];

        for v in &mut self.voices {
            if !v.active || v.channel_id != channel_id {
                continue;
            }
            let base_inc = v.freq / sr64;

            for i in 0..left.len() {
                if !v.infinite_hold && v.stage < 3 {
                    v.remaining_samples -= 1;
                    if v.remaining_samples <= 0 {
                        v.stage = 3;
                    }
                }

                match v.stage {
                    0 => {
                        v.env += atk_step;
                        if v.env >= 1.0 {
                            v.env = 1.0;
                            v.stage = 1;
                        }
                    }
                    1 => {
                        v.env -= dec_step;
                        if v.env <= sustain {
                            v.env = sustain;
                            v.stage = 2;
                        }
                    }
                    2 => {}
                    _ => {
                        v.env -= rel_step;
                        if v.env <= 0.0008 {
                            v.env = 0.0;
                            v.active = false;
                            break;
                        }
                    }
                }

                let (raw_l, raw_r) = match params.kind {
                    SynthKind::SuperSaw => {
                        let mut sum_l = 0.0f32;
                        let mut sum_r = 0.0f32;
                        for k in 0..7 {
                            let s = (2.0 * v.phases[k] - 1.0) as f32;
                            let pan_r = (k as f32) / 6.0;
                            let pan_l = 1.0 - pan_r;
                            sum_l += s * (0.4 + 0.6 * pan_l);
                            sum_r += s * (0.4 + 0.6 * pan_r);
                            let ratio = 1.0 + UNISON_OFFSETS[k] * (0.4 + detune_amt * 1.4);
                            v.phases[k] = (v.phases[k] + base_inc * ratio) % 1.0;
                        }
                        (sum_l * 0.22, sum_r * 0.22)
                    }
                    SynthKind::ThreeXOsc => {
                        // Classic FL Studio 3xOsc: Saw + Square (-1 oct) + Triangle (+detune)
                        let o1 = (2.0 * v.phases[0] - 1.0) as f32;
                        let o2 = if v.phases[1] < 0.5 { 0.7 } else { -0.7 };
                        let o3 = (4.0 * (v.phases[2] - 0.5).abs() - 1.0) as f32;
                        v.phases[0] = (v.phases[0] + base_inc) % 1.0;
                        v.phases[1] = (v.phases[1] + base_inc * 0.5) % 1.0;
                        v.phases[2] = (v.phases[2] + base_inc * (1.0 + 0.008 * detune_amt)) % 1.0;
                        let mix = o1 * 0.45 + o2 * 0.30 + o3 * 0.25;
                        (mix, mix)
                    }
                    SynthKind::MiniSynth => {
                        let saw1 = (2.0 * v.phases[0] - 1.0) as f32;
                        let saw2 = (2.0 * v.phases[1] - 1.0) as f32;
                        let sub = (2.0 * PI * v.phases[2]).sin() as f32;
                        v.phases[0] = (v.phases[0] + base_inc) % 1.0;
                        v.phases[1] = (v.phases[1] + base_inc * (1.0 + 0.012 * detune_amt)) % 1.0;
                        v.phases[2] = (v.phases[2] + base_inc * 0.5) % 1.0;
                        (saw1 * 0.48 + saw2 * 0.32 + sub * 0.28, saw2 * 0.48 + saw1 * 0.32 + sub * 0.28)
                    }
                    SynthKind::SubBass808 => {
                        let sine = (2.0 * PI * v.phases[0]).sin() as f32;
                        let harm = (4.0 * PI * v.phases[0]).sin() as f32 * 0.18;
                        v.phases[0] = (v.phases[0] + base_inc) % 1.0;
                        let s = (sine + harm).tanh();
                        (s, s)
                    }
                    SynthKind::WarmPad | SynthKind::LushStrings => {
                        let mut l = 0.0f32;
                        let mut r = 0.0f32;
                        for k in 0..4 {
                            let s = (2.0 * v.phases[k] - 1.0) as f32;
                            if k % 2 == 0 {
                                l += s;
                            } else {
                                r += s;
                            }
                            let off = (k as f64 - 1.5) * 0.009 * (0.5 + detune_amt);
                            v.phases[k] = (v.phases[k] + base_inc * (1.0 + off)) % 1.0;
                        }
                        let sub = (2.0 * PI * v.phases[4]).sin() as f32 * 0.35;
                        v.phases[4] = (v.phases[4] + base_inc * 0.5) % 1.0;
                        (l * 0.28 + sub, r * 0.28 + sub)
                    }
                    SynthKind::Pluck => {
                        let saw = (2.0 * v.phases[0] - 1.0) as f32;
                        let tri = (4.0 * (v.phases[1] - 0.5).abs() - 1.0) as f32;
                        v.phases[0] = (v.phases[0] + base_inc) % 1.0;
                        v.phases[1] = (v.phases[1] + base_inc * (1.004 + 0.006 * detune_amt)) % 1.0;
                        let s = saw * 0.58 + tri * 0.42;
                        (s, s)
                    }
                    SynthKind::FmKeys => {
                        let mod_val = (2.0 * PI * v.phases[1]).sin() * (1.9 * v.env as f64);
                        let s = (2.0 * PI * v.phases[0] + mod_val).sin() as f32;
                        v.phases[0] = (v.phases[0] + base_inc) % 1.0;
                        v.phases[1] = (v.phases[1] + base_inc * 2.0) % 1.0;
                        (s, s)
                    }
                    SynthKind::AnalogBrass => {
                        let saw1 = (2.0 * v.phases[0] - 1.0) as f32;
                        let saw2 = (2.0 * v.phases[1] - 1.0) as f32;
                        v.phases[0] = (v.phases[0] + base_inc) % 1.0;
                        v.phases[1] = (v.phases[1] + base_inc * (1.007 + 0.01 * detune_amt)) % 1.0;
                        let s = (saw1 + saw2) * 0.45;
                        (s, s)
                    }
                    SynthKind::RetroLead => {
                        let sq1 = if v.phases[0] < 0.5 { 1.0 } else { -1.0 };
                        let sq2 = if v.phases[1] < 0.25 { 1.0 } else { -1.0 };
                        v.phases[0] = (v.phases[0] + base_inc) % 1.0;
                        v.phases[1] = (v.phases[1] + base_inc * (1.0 + 0.008 * detune_amt)) % 1.0;
                        let s = sq1 * 0.55 + sq2 * 0.30;
                        (s, s)
                    }
                };

                // Resonant State-Variable Low-Pass filter modulated by envelope + cutoff knob
                let cut_norm = (base_cut * 0.5 + user_cut * 0.5) * (0.25 + 0.75 * v.env);
                let f = (cut_norm * 0.85).clamp(0.02, 0.88);
                let mono = (raw_l + raw_r) * 0.5;
                let hp = mono - v.svf_lp - q * v.svf_bp;
                v.svf_bp = (v.svf_bp + f * hp).clamp(-3.0, 3.0);
                v.svf_lp = (v.svf_lp + f * v.svf_bp).clamp(-3.0, 3.0);

                // Keep stereo width from SuperSaw / MiniSynth while filtering cleanly
                let stereo_diff = (raw_l - raw_r) * 0.35;
                let env_gain = v.env * v.velocity * gain;
                left[i] += (v.svf_lp + stereo_diff) * env_gain;
                right[i] += (v.svf_lp - stereo_diff) * env_gain;
            }
        }
    }
}

fn preset_defaults(kind: SynthKind) -> (f32, f32, f32, f32, f32, f32) {
    // (attack, decay, sustain, release, gain, base_cutoff)
    match kind {
        SynthKind::MiniSynth => (0.008, 0.16, 0.58, 0.18, 0.28, 0.58),
        SynthKind::SuperSaw => (0.015, 0.22, 0.72, 0.28, 0.24, 0.65),
        SynthKind::ThreeXOsc => (0.006, 0.14, 0.60, 0.16, 0.27, 0.55),
        SynthKind::SubBass808 => (0.004, 0.32, 0.65, 0.28, 0.40, 0.30),
        SynthKind::WarmPad => (0.26, 0.45, 0.74, 0.65, 0.18, 0.26),
        SynthKind::Pluck => (0.003, 0.18, 0.10, 0.22, 0.34, 0.70),
        SynthKind::FmKeys => (0.004, 0.48, 0.16, 0.48, 0.28, 0.78),
        SynthKind::AnalogBrass => (0.045, 0.18, 0.68, 0.25, 0.25, 0.48),
        SynthKind::LushStrings => (0.34, 0.50, 0.78, 0.72, 0.17, 0.32),
        SynthKind::RetroLead => (0.005, 0.15, 0.50, 0.14, 0.24, 0.52),
    }
}
