//! Native Rust 8-pad Drum Rack synthesizer (isolated per channel_id) + Metronome.

use std::f64::consts::PI;

#[derive(Clone, Copy)]
struct DrumVoice {
    active: bool,
    channel_id: u32,
    pad: u8, // 0=Kick, 1=Snare, 2=Clap, 3=CHH, 4=OHH, 5=LowTom, 6=HighTom, 7=Crash
    phase: f64,
    t: f32,
    max_t: f32,
    velocity: f32,
    noise_lp: f32,
}

impl DrumVoice {
    fn new() -> Self {
        Self {
            active: false,
            channel_id: 0,
            pad: 0,
            phase: 0.0,
            t: 0.0,
            max_t: 0.5,
            velocity: 1.0,
            noise_lp: 0.0,
        }
    }
}

pub struct DrumPool {
    sr: f32,
    voices: Vec<DrumVoice>,
    rng: u64,
}

impl DrumPool {
    pub fn new(sr: f32) -> Self {
        Self {
            sr,
            voices: vec![DrumVoice::new(); 24],
            rng: 0x9E37_79B9_7F4A_7C15,
        }
    }

    #[inline]
    fn next_noise(&mut self) -> f32 {
        // Fast xorshift64* PRNG (zero heap, real-time safe)
        let mut x = self.rng;
        x ^= x >> 12;
        x ^= x << 25;
        x ^= x >> 27;
        self.rng = x;
        let bits = ((x.wrapping_mul(0x2545_F491_4F6C_DD1D)) >> 40) as u32;
        (bits as f32 / 8_388_608.0) - 1.0
    }

    pub fn trigger(&mut self, channel_id: u32, pad: u8, velocity: f32) {
        let idx = self
            .voices
            .iter()
            .position(|v| !v.active)
            .unwrap_or_else(|| {
                self.voices
                    .iter()
                    .enumerate()
                    .max_by(|a, b| a.1.t.total_cmp(&b.1.t))
                    .map(|(i, _)| i)
                    .unwrap_or(0)
            });

        let v = &mut self.voices[idx];
        v.active = true;
        v.channel_id = channel_id;
        v.pad = pad.min(7);
        v.phase = 0.0;
        v.t = 0.0;
        v.velocity = velocity.clamp(0.1, 1.0);
        v.noise_lp = 0.0;
        v.max_t = match v.pad {
            0 => 0.44, // Kick
            1 => 0.25, // Snare
            2 => 0.24, // Clap
            3 => 0.07, // CHH
            4 => 0.34, // OHH
            5 => 0.36, // Low Tom
            6 => 0.28, // High Tom
            _ => 0.90, // Crash
        };
    }

    pub fn stop_all(&mut self) {
        for v in &mut self.voices {
            v.active = false;
        }
    }

    pub fn render_channel(&mut self, channel_id: u32, left: &mut [f32], right: &mut [f32]) {
        let dt = 1.0 / self.sr;
        let sr64 = self.sr as f64;
        let len = left.len();

        for idx in 0..self.voices.len() {
            if !self.voices[idx].active || self.voices[idx].channel_id != channel_id {
                continue;
            }
            for i in 0..len {
                let noise = self.next_noise();
                let v = &mut self.voices[idx];
                let t = v.t;
                if t >= v.max_t {
                    v.active = false;
                    break;
                }
                let s = match v.pad {
                    0 => {
                        // Punchy FL Club Kick
                        let freq = 46.0 + 145.0 * (-t as f64 * 29.0).exp();
                        v.phase += freq / sr64;
                        let body = (2.0 * PI * v.phase).sin() as f32 * (-t * 9.0).exp();
                        let click = noise * (-t * 150.0).exp() * 0.28;
                        (body + click).tanh() * 0.95
                    }
                    1 => {
                        // Crisp Snare
                        v.phase += (188.0 + 40.0 * (-t as f64 * 35.0).exp()) / sr64;
                        let tone = (2.0 * PI * v.phase).sin() as f32 * (-t * 22.0).exp();
                        let snare = noise * (-t * 14.0).exp();
                        (tone * 0.42 + snare * 0.58) * 0.72
                    }
                    2 => {
                        // Layered Clap
                        let burst = if t < 0.032 {
                            if (t * 290.0).sin() > 0.0 { 1.0 } else { 0.28 }
                        } else {
                            1.0
                        };
                        v.noise_lp += 0.38 * (noise - v.noise_lp);
                        let hp = noise - v.noise_lp * 0.55;
                        hp * (-t * 15.0).exp() * burst * 0.58
                    }
                    3 => {
                        // Tight Closed Hat
                        v.noise_lp += 0.55 * (noise - v.noise_lp);
                        (noise - v.noise_lp) * (-t * 58.0).exp() * 0.44
                    }
                    4 => {
                        // Open Hat
                        v.noise_lp += 0.44 * (noise - v.noise_lp);
                        (noise - v.noise_lp) * (-t * 10.0).exp() * 0.38
                    }
                    5 => {
                        // Low Tom
                        let freq = 78.0 + 72.0 * (-t as f64 * 18.0).exp();
                        v.phase += freq / sr64;
                        (2.0 * PI * v.phase).sin() as f32 * (-t * 8.8).exp() * 0.70
                    }
                    6 => {
                        // High Tom
                        let freq = 148.0 + 92.0 * (-t as f64 * 20.0).exp();
                        v.phase += freq / sr64;
                        (2.0 * PI * v.phase).sin() as f32 * (-t * 11.0).exp() * 0.64
                    }
                    _ => {
                        // Bright Crash
                        v.noise_lp += 0.25 * (noise - v.noise_lp);
                        (noise - v.noise_lp * 0.68) * (-t * 3.4).exp() * 0.36
                    }
                };
                let pan: f32 = match v.pad {
                    3 | 4 => 0.20,
                    5 => -0.24,
                    6 => 0.26,
                    7 => -0.28,
                    _ => 0.0,
                };
                let g_l = (1.0 - pan).clamp(0.4, 1.1) * v.velocity;
                let g_r = (1.0 + pan).clamp(0.4, 1.1) * v.velocity;
                left[i] += s * g_l;
                right[i] += s * g_r;
                v.t += dt;
            }
        }
    }
}

pub struct Metronome {
    sr: f32,
    active: bool,
    phase: f64,
    t: f32,
    freq: f64,
}

impl Metronome {
    pub fn new(sr: f32) -> Self {
        Self {
            sr,
            active: false,
            phase: 0.0,
            t: 0.0,
            freq: 1000.0,
        }
    }

    pub fn trigger(&mut self, accent: bool) {
        self.active = true;
        self.phase = 0.0;
        self.t = 0.0;
        self.freq = if accent { 1320.0 } else { 880.0 };
    }

    pub fn render(&mut self, left: &mut [f32], right: &mut [f32]) {
        if !self.active {
            return;
        }
        let dt = 1.0 / self.sr;
        let sr64 = self.sr as f64;
        for i in 0..left.len() {
            if self.t > 0.045 {
                self.active = false;
                break;
            }
            self.phase += self.freq / sr64;
            let s = (2.0 * PI * self.phase).sin() as f32 * (-self.t * 85.0).exp() * 0.36;
            left[i] += s;
            right[i] += s;
            self.t += dt;
        }
    }
}
