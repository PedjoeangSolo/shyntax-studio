//! Native Rust stereo DSP effects rack for FL Studio Mobile-style channel FX slots.

use std::collections::{HashMap, HashSet};
use std::f32::consts::PI;

use crate::model::{EffectKind, FxModule};

struct StereoBiquad {
    b0: f32,
    b1: f32,
    b2: f32,
    a1: f32,
    a2: f32,
    x1_l: f32,
    x2_l: f32,
    y1_l: f32,
    y2_l: f32,
    x1_r: f32,
    x2_r: f32,
    y1_r: f32,
    y2_r: f32,
}

impl StereoBiquad {
    fn new() -> Self {
        Self {
            b0: 1.0,
            b1: 0.0,
            b2: 0.0,
            a1: 0.0,
            a2: 0.0,
            x1_l: 0.0,
            x2_l: 0.0,
            y1_l: 0.0,
            y2_l: 0.0,
            x1_r: 0.0,
            x2_r: 0.0,
            y1_r: 0.0,
            y2_r: 0.0,
        }
    }

    fn set_low_shelf(&mut self, sr: f32, freq: f32, gain_db: f32) {
        let a = 10.0_f32.powf(gain_db / 40.0);
        let w0 = 2.0 * PI * freq / sr;
        let cos_w0 = w0.cos();
        let sin_w0 = w0.sin();
        let alpha = sin_w0 / 2.0_f32.sqrt();
        let two_sqrt_a_alpha = 2.0 * a.sqrt() * alpha;
        let a0 = (a + 1.0) + (a - 1.0) * cos_w0 + two_sqrt_a_alpha;
        self.b0 = (a * ((a + 1.0) - (a - 1.0) * cos_w0 + two_sqrt_a_alpha)) / a0;
        self.b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cos_w0)) / a0;
        self.b2 = (a * ((a + 1.0) - (a - 1.0) * cos_w0 - two_sqrt_a_alpha)) / a0;
        self.a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cos_w0)) / a0;
        self.a2 = ((a + 1.0) + (a - 1.0) * cos_w0 - two_sqrt_a_alpha) / a0;
    }

    fn set_high_shelf(&mut self, sr: f32, freq: f32, gain_db: f32) {
        let a = 10.0_f32.powf(gain_db / 40.0);
        let w0 = 2.0 * PI * freq / sr;
        let cos_w0 = w0.cos();
        let sin_w0 = w0.sin();
        let alpha = sin_w0 / 2.0_f32.sqrt();
        let two_sqrt_a_alpha = 2.0 * a.sqrt() * alpha;
        let a0 = (a + 1.0) - (a - 1.0) * cos_w0 + two_sqrt_a_alpha;
        self.b0 = (a * ((a + 1.0) + (a - 1.0) * cos_w0 + two_sqrt_a_alpha)) / a0;
        self.b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cos_w0)) / a0;
        self.b2 = (a * ((a + 1.0) + (a - 1.0) * cos_w0 - two_sqrt_a_alpha)) / a0;
        self.a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cos_w0)) / a0;
        self.a2 = ((a + 1.0) - (a - 1.0) * cos_w0 - two_sqrt_a_alpha) / a0;
    }

    fn set_peaking(&mut self, sr: f32, freq: f32, q: f32, gain_db: f32) {
        let a = 10.0_f32.powf(gain_db / 40.0);
        let w0 = 2.0 * PI * freq / sr;
        let cos_w0 = w0.cos();
        let alpha = w0.sin() / (2.0 * q);
        let a0 = 1.0 + alpha / a;
        self.b0 = (1.0 + alpha * a) / a0;
        self.b1 = (-2.0 * cos_w0) / a0;
        self.b2 = (1.0 - alpha * a) / a0;
        self.a1 = (-2.0 * cos_w0) / a0;
        self.a2 = (1.0 - alpha / a) / a0;
    }

    fn process(&mut self, left: &mut [f32], right: &mut [f32]) {
        for i in 0..left.len() {
            let xl = left[i];
            let yl = self.b0 * xl + self.b1 * self.x1_l + self.b2 * self.x2_l
                - self.a1 * self.y1_l
                - self.a2 * self.y2_l;
            self.x2_l = self.x1_l;
            self.x1_l = xl;
            self.y2_l = self.y1_l;
            self.y1_l = if yl.is_finite() { yl } else { 0.0 };
            left[i] = self.y1_l;

            let xr = right[i];
            let yr = self.b0 * xr + self.b1 * self.x1_r + self.b2 * self.x2_r
                - self.a1 * self.y1_r
                - self.a2 * self.y2_r;
            self.x2_r = self.x1_r;
            self.x1_r = xr;
            self.y2_r = self.y1_r;
            self.y1_r = if yr.is_finite() { yr } else { 0.0 };
            right[i] = self.y1_r;
        }
    }
}

struct Eq3Band {
    sr: f32,
    low: StereoBiquad,
    mid: StereoBiquad,
    high: StereoBiquad,
    last: [f32; 3],
}

impl Eq3Band {
    fn new(sr: f32) -> Self {
        Self {
            sr,
            low: StereoBiquad::new(),
            mid: StereoBiquad::new(),
            high: StereoBiquad::new(),
            last: [f32::NAN; 3],
        }
    }

    fn process(&mut self, left: &mut [f32], right: &mut [f32], low_db: f32, mid_db: f32, high_db: f32) {
        if low_db != self.last[0] {
            self.low.set_low_shelf(self.sr, 180.0, low_db);
            self.last[0] = low_db;
        }
        if mid_db != self.last[1] {
            self.mid.set_peaking(self.sr, 1100.0, 1.0, mid_db);
            self.last[1] = mid_db;
        }
        if high_db != self.last[2] {
            self.high.set_high_shelf(self.sr, 4800.0, high_db);
            self.last[2] = high_db;
        }
        if low_db.abs() > 0.05 {
            self.low.process(left, right);
        }
        if mid_db.abs() > 0.05 {
            self.mid.process(left, right);
        }
        if high_db.abs() > 0.05 {
            self.high.process(left, right);
        }
    }
}

/// Stereo Chamberlin State-Variable Multi-Mode Filter (LP / BP / HP blend).
struct MultiFilter {
    sr: f32,
    lp_l: f32,
    bp_l: f32,
    lp_r: f32,
    bp_r: f32,
}

impl MultiFilter {
    fn new(sr: f32) -> Self {
        Self {
            sr,
            lp_l: 0.0,
            bp_l: 0.0,
            lp_r: 0.0,
            bp_r: 0.0,
        }
    }

    fn process(&mut self, left: &mut [f32], right: &mut [f32], cutoff_hz: f32, resonance: f32, mode: f32) {
        let freq = cutoff_hz.clamp(60.0, self.sr * 0.42);
        let f = (2.0 * (PI * freq / self.sr).sin()).clamp(0.005, 0.92);
        let q = (1.0 - resonance.clamp(0.0, 0.92)).max(0.08);
        let mode_int = mode.round() as i32; // 0 = LP, 1 = BP, 2 = HP

        for i in 0..left.len() {
            let hp_l = left[i] - self.lp_l - q * self.bp_l;
            self.bp_l = (self.bp_l + f * hp_l).clamp(-4.0, 4.0);
            self.lp_l = (self.lp_l + f * self.bp_l).clamp(-4.0, 4.0);
            left[i] = match mode_int {
                1 => self.bp_l,
                2 => hp_l,
                _ => self.lp_l,
            };

            let hp_r = right[i] - self.lp_r - q * self.bp_r;
            self.bp_r = (self.bp_r + f * hp_r).clamp(-4.0, 4.0);
            self.lp_r = (self.lp_r + f * self.bp_r).clamp(-4.0, 4.0);
            right[i] = match mode_int {
                1 => self.bp_r,
                2 => hp_r,
                _ => self.lp_r,
            };
        }
    }
}

struct StereoChorus {
    sr: f32,
    buf_l: Vec<f32>,
    buf_r: Vec<f32>,
    write_pos: usize,
    lfo_phase: f32,
}

impl StereoChorus {
    fn new(sr: f32) -> Self {
        let len = (sr * 0.06) as usize + 64;
        Self {
            sr,
            buf_l: vec![0.0; len],
            buf_r: vec![0.0; len],
            write_pos: 0,
            lfo_phase: 0.0,
        }
    }

    fn process(&mut self, left: &mut [f32], right: &mut [f32], rate_hz: f32, depth_pct: f32, mix_pct: f32) {
        let len = self.buf_l.len();
        let rate = rate_hz.clamp(0.1, 8.0);
        let depth_samples = (depth_pct.clamp(0.0, 100.0) / 100.0) * (self.sr * 0.012);
        let base_delay = self.sr * 0.015;
        let wet = (mix_pct / 100.0).clamp(0.0, 1.0);
        let dry = 1.0 - wet * 0.35;
        let phase_inc = 2.0 * PI * rate / self.sr;

        for i in 0..left.len() {
            let lfo_l = self.lfo_phase.sin();
            let lfo_r = (self.lfo_phase + PI * 0.5).sin();
            self.lfo_phase = (self.lfo_phase + phase_inc) % (2.0 * PI);

            let d_l = (base_delay + lfo_l * depth_samples).clamp(2.0, (len - 2) as f32);
            let d_r = (base_delay + lfo_r * depth_samples).clamp(2.0, (len - 2) as f32);

            let r_l = (self.write_pos + len - d_l as usize) % len;
            let r_r = (self.write_pos + len - d_r as usize) % len;

            let wl = self.buf_l[r_l];
            let wr = self.buf_r[r_r];

            self.buf_l[self.write_pos] = left[i];
            self.buf_r[self.write_pos] = right[i];
            self.write_pos = (self.write_pos + 1) % len;

            left[i] = left[i] * dry + wl * wet;
            right[i] = right[i] * dry + wr * wet;
        }
    }
}

struct Compressor {
    env: f32,
    attack_coef: f32,
    release_coef: f32,
}

impl Compressor {
    fn new(sr: f32) -> Self {
        Self {
            env: 0.0,
            attack_coef: (-1.0 / (0.006 * sr)).exp(),
            release_coef: (-1.0 / (0.105 * sr)).exp(),
        }
    }

    fn process(&mut self, left: &mut [f32], right: &mut [f32], thresh_db: f32, ratio: f32, makeup_db: f32) {
        let thresh_lin = 10.0_f32.powf(thresh_db / 20.0).max(0.001);
        let makeup_lin = 10.0_f32.powf(makeup_db / 20.0);
        let inv_ratio = 1.0 / ratio.max(1.0);

        for i in 0..left.len() {
            let peak = left[i].abs().max(right[i].abs());
            if peak > self.env {
                self.env = self.attack_coef * self.env + (1.0 - self.attack_coef) * peak;
            } else {
                self.env = self.release_coef * self.env + (1.0 - self.release_coef) * peak;
            }
            let gain = if self.env > thresh_lin {
                let env_db = 20.0 * self.env.log10();
                let reduced = (env_db - thresh_db) * (1.0 - inv_ratio);
                10.0_f32.powf(-reduced / 20.0)
            } else {
                1.0
            };
            let total = gain * makeup_lin;
            left[i] *= total;
            right[i] *= total;
        }
    }
}

struct StereoDelay {
    sr: f32,
    buf_l: Vec<f32>,
    buf_r: Vec<f32>,
    write_pos: usize,
    damp_l: f32,
    damp_r: f32,
}

impl StereoDelay {
    fn new(sr: f32) -> Self {
        let max_s = (sr * 1.2) as usize + 64;
        Self {
            sr,
            buf_l: vec![0.0; max_s],
            buf_r: vec![0.0; max_s],
            write_pos: 0,
            damp_l: 0.0,
            damp_r: 0.0,
        }
    }

    fn process(&mut self, left: &mut [f32], right: &mut [f32], time_ms: f32, feedback_pct: f32, mix_pct: f32) {
        let max_s = self.buf_l.len();
        let delay_s = (((time_ms / 1000.0) * self.sr) as usize).clamp(32, max_s - 1);
        let fb = (feedback_pct / 100.0).clamp(0.0, 0.88);
        let wet = (mix_pct / 100.0).clamp(0.0, 1.0);
        let dry = 1.0 - wet * 0.4;

        for i in 0..left.len() {
            let rp = (self.write_pos + max_s - delay_s) % max_s;
            let dl = self.buf_l[rp];
            let dr = self.buf_r[rp];
            self.damp_l = self.damp_l * 0.35 + dl * 0.65;
            self.damp_r = self.damp_r * 0.35 + dr * 0.65;
            // Cross-coupled ping-pong feedback
            self.buf_l[self.write_pos] = (left[i] + self.damp_r * fb).clamp(-2.0, 2.0);
            self.buf_r[self.write_pos] = (right[i] + self.damp_l * fb).clamp(-2.0, 2.0);
            left[i] = left[i] * dry + self.damp_l * wet;
            right[i] = right[i] * dry + self.damp_r * wet;
            self.write_pos = (self.write_pos + 1) % max_s;
        }
    }
}

pub struct PlateReverb {
    combs_l: Vec<Vec<f32>>,
    combs_r: Vec<Vec<f32>>,
    c_idx_l: Vec<usize>,
    c_idx_r: Vec<usize>,
    c_lp_l: Vec<f32>,
    c_lp_r: Vec<f32>,
    aps_l: Vec<Vec<f32>>,
    aps_r: Vec<Vec<f32>>,
    a_idx_l: Vec<usize>,
    a_idx_r: Vec<usize>,
}

impl PlateReverb {
    pub fn new(sr: f32) -> Self {
        let scale = sr / 44100.0;
        let cl = [1116, 1188, 1277, 1356].map(|n| ((n as f32 * scale) as usize).max(16));
        let cr = [1139, 1211, 1300, 1379].map(|n| ((n as f32 * scale) as usize).max(16));
        let al = [556, 441].map(|n| ((n as f32 * scale) as usize).max(16));
        let ar = [579, 464].map(|n| ((n as f32 * scale) as usize).max(16));
        Self {
            combs_l: cl.iter().map(|&n| vec![0.0; n]).collect(),
            combs_r: cr.iter().map(|&n| vec![0.0; n]).collect(),
            c_idx_l: vec![0; cl.len()],
            c_idx_r: vec![0; cr.len()],
            c_lp_l: vec![0.0; cl.len()],
            c_lp_r: vec![0.0; cr.len()],
            aps_l: al.iter().map(|&n| vec![0.0; n]).collect(),
            aps_r: ar.iter().map(|&n| vec![0.0; n]).collect(),
            a_idx_l: vec![0; al.len()],
            a_idx_r: vec![0; ar.len()],
        }
    }

    pub fn process(&mut self, left: &mut [f32], right: &mut [f32], size_pct: f32, damp_pct: f32, mix_pct: f32) {
        let feedback = 0.62 + (size_pct / 100.0).clamp(0.0, 1.0) * 0.28;
        let damp = (damp_pct / 100.0).clamp(0.0, 0.9) * 0.6;
        let wet = (mix_pct / 100.0).clamp(0.0, 1.0);
        let dry = 1.0 - wet * 0.35;

        for i in 0..left.len() {
            let input = (left[i] + right[i]) * 0.035;
            let mut out_l = 0.0;
            let mut out_r = 0.0;

            for c in 0..self.combs_l.len() {
                let idx_l = self.c_idx_l[c];
                let y_l = self.combs_l[c][idx_l];
                self.c_lp_l[c] = y_l * (1.0 - damp) + self.c_lp_l[c] * damp;
                self.combs_l[c][idx_l] = (input + self.c_lp_l[c] * feedback).clamp(-4.0, 4.0);
                self.c_idx_l[c] = (idx_l + 1) % self.combs_l[c].len();
                out_l += y_l;

                let idx_r = self.c_idx_r[c];
                let y_r = self.combs_r[c][idx_r];
                self.c_lp_r[c] = y_r * (1.0 - damp) + self.c_lp_r[c] * damp;
                self.combs_r[c][idx_r] = (input + self.c_lp_r[c] * feedback).clamp(-4.0, 4.0);
                self.c_idx_r[c] = (idx_r + 1) % self.combs_r[c].len();
                out_r += y_r;
            }

            for a in 0..self.aps_l.len() {
                let idx_l = self.a_idx_l[a];
                let b_l = self.aps_l[a][idx_l];
                let y_l = -out_l + b_l;
                self.aps_l[a][idx_l] = out_l + b_l * 0.5;
                self.a_idx_l[a] = (idx_l + 1) % self.aps_l[a].len();
                out_l = y_l;

                let idx_r = self.a_idx_r[a];
                let b_r = self.aps_r[a][idx_r];
                let y_r = -out_r + b_r;
                self.aps_r[a][idx_r] = out_r + b_r * 0.5;
                self.a_idx_r[a] = (idx_r + 1) % self.aps_r[a].len();
                out_r = y_r;
            }

            left[i] = left[i] * dry + out_l * wet * 2.2;
            right[i] = right[i] * dry + out_r * wet * 2.2;
        }
    }
}

fn process_distortion(left: &mut [f32], right: &mut [f32], drive_pct: f32, tone_pct: f32, mix_pct: f32) {
    let drive = 1.0 + (drive_pct.clamp(0.0, 100.0) / 100.0) * 14.0;
    let wet = (mix_pct / 100.0).clamp(0.0, 1.0);
    let dry = 1.0 - wet;
    let asym = (tone_pct.clamp(0.0, 100.0) / 100.0) * 0.25;
    let norm = 1.0 / drive.tanh().max(0.2);

    for i in 0..left.len() {
        let wl = ((left[i] * drive + asym).tanh() - asym.tanh()) * norm;
        let wr = ((right[i] * drive + asym).tanh() - asym.tanh()) * norm;
        left[i] = left[i] * dry + wl * wet;
        right[i] = right[i] * dry + wr * wet;
    }
}

/// Per-channel FX rack maintaining independent DSP state per `FxModule.id`.
pub struct ChannelFxRack {
    sr: f32,
    modulation: HashMap<u32, (EffectKind, crate::modulation::Modulator)>,
    eqs: HashMap<u32, Eq3Band>,
    filters: HashMap<u32, MultiFilter>,
    choruses: HashMap<u32, StereoChorus>,
    comps: HashMap<u32, Compressor>,
    delays: HashMap<u32, StereoDelay>,
    reverbs: HashMap<u32, PlateReverb>,
}

impl ChannelFxRack {
    pub fn new(sr: f32) -> Self {
        Self {
            sr,
            modulation: HashMap::new(),
            eqs: HashMap::new(),
            filters: HashMap::new(),
            choruses: HashMap::new(),
            comps: HashMap::new(),
            delays: HashMap::new(),
            reverbs: HashMap::new(),
        }
    }

    pub fn process(&mut self, modules: &[FxModule], left: &mut [f32], right: &mut [f32]) {
        self.modulation.retain(|id, (kind, _)| {
            modules.iter().any(|fx| fx.id == *id && fx.kind == *kind)
        });
        if modules.is_empty() {
            return;
        }
        let active: HashSet<u32> = modules.iter().map(|m| m.id).collect();
        self.eqs.retain(|k, _| active.contains(k));
        self.filters.retain(|k, _| active.contains(k));
        self.choruses.retain(|k, _| active.contains(k));
        self.comps.retain(|k, _| active.contains(k));
        self.delays.retain(|k, _| active.contains(k));
        self.reverbs.retain(|k, _| active.contains(k));

        for m in modules {
            if m.bypassed {
                continue;
            }
            match m.kind {
                EffectKind::Flanger | EffectKind::Phaser | EffectKind::Tremolo | EffectKind::Spreader => {
                    let (_, processor) = self.modulation.entry(m.id).or_insert_with(|| {
                        (m.kind, crate::modulation::Modulator::new(m.kind, self.sr))
                    });
                    processor.process(m, self.sr, left, right);
                }
                EffectKind::Eq3Band => {
                    self.eqs
                        .entry(m.id)
                        .or_insert_with(|| Eq3Band::new(self.sr))
                        .process(left, right, m.p0, m.p1, m.p2);
                }
                EffectKind::Filter => {
                    self.filters
                        .entry(m.id)
                        .or_insert_with(|| MultiFilter::new(self.sr))
                        .process(left, right, m.p0, m.p1, m.p2);
                }
                EffectKind::Distortion => {
                    process_distortion(left, right, m.p0, m.p1, m.p2);
                }
                EffectKind::Chorus => {
                    self.choruses
                        .entry(m.id)
                        .or_insert_with(|| StereoChorus::new(self.sr))
                        .process(left, right, m.p0, m.p1, m.p2);
                }
                EffectKind::Compressor => {
                    self.comps
                        .entry(m.id)
                        .or_insert_with(|| Compressor::new(self.sr))
                        .process(left, right, m.p0, m.p1, m.p2);
                }
                EffectKind::Delay => {
                    self.delays
                        .entry(m.id)
                        .or_insert_with(|| StereoDelay::new(self.sr))
                        .process(left, right, m.p0, m.p1, m.p2);
                }
                EffectKind::Reverb => {
                    self.reverbs
                        .entry(m.id)
                        .or_insert_with(|| PlateReverb::new(self.sr))
                        .process(left, right, m.p0, m.p1, m.p2);
                }
            }
        }
    }
}
