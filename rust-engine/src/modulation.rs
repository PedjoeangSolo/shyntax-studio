use crate::model::{EffectKind, FxModule};
use std::f32::consts::{PI, TAU};

pub struct Modulator {
    phase: f32,
    stages: [[f32; 4]; 2],
    delay: Vec<[f32; 2]>,
    cursor: usize,
}

impl Modulator {
    pub fn new(kind: EffectKind, sr: f32) -> Self {
        let length = match kind {
            EffectKind::Flanger | EffectKind::Spreader => (sr * 0.032).ceil() as usize + 2,
            _ => 0,
        };
        Self {
            phase: 0.0,
            stages: [[0.0; 4]; 2],
            delay: vec![[0.0; 2]; length],
            cursor: 0,
        }
    }

    fn delayed(&self, samples: f32, channel: usize) -> f32 {
        let len = self.delay.len();
        let offset = samples.clamp(1.0, (len - 1) as f32);
        let index = (self.cursor + len - offset as usize) % len;
        let current = self.delay[index][channel];
        let older = self.delay[(index + len - 1) % len][channel];
        current + (older - current) * offset.fract()
    }

    fn all_pass(&mut self, channel: usize, mut sample: f32, coefficient: f32) -> f32 {
        for state in &mut self.stages[channel] {
            let output = *state - coefficient * sample;
            *state = sample + coefficient * output;
            sample = output;
        }
        sample
    }

    pub fn process(&mut self, fx: &FxModule, sr: f32, left: &mut [f32], right: &mut [f32]) {
        let amount = (fx.p1 * 0.01).clamp(0.0, 1.0);
        let mix = (fx.p2 * 0.01).clamp(0.0, 1.0);
        let step = TAU * fx.p0.clamp(0.05, 16.0) / sr;
        for (l, r) in left.iter_mut().zip(right) {
            let dry = [*l, *r];
            let wave = self.phase.sin();
            let wet = match fx.kind {
                EffectKind::Tremolo => {
                    let gain = 1.0 - amount * (0.5 + 0.5 * wave);
                    [dry[0] * gain, dry[1] * gain]
                }
                EffectKind::Phaser => {
                    let hz = 800.0 * (2.0 * amount * wave).exp2();
                    let tangent = (PI * (hz / sr).min(0.45)).tan();
                    let a = (1.0 - tangent) / (1.0 + tangent);
                    [self.all_pass(0, dry[0], a), self.all_pass(1, dry[1], a)]
                }
                EffectKind::Flanger => {
                    let sweep = 0.002 * wave * amount;
                    [self.delayed(sr * (0.0025 + sweep), 0),
                     self.delayed(sr * (0.0025 - sweep), 1)]
                }
                EffectKind::Spreader => {
                    // Anti-symmetric side signal cancels when summed to mono.
                    let delay = sr * fx.p0.clamp(1.0, 30.0) * 0.001;
                    let side = amount * 0.5 * (self.delayed(delay, 0) + self.delayed(delay, 1));
                    [dry[0] + side, dry[1] - side]
                }
                _ => unreachable!(),
            };
            if !self.delay.is_empty() {
                self.delay[self.cursor] = dry;
                self.cursor = (self.cursor + 1) % self.delay.len();
            }
            *l += mix * (wet[0] - dry[0]);
            *r += mix * (wet[1] - dry[1]);
            self.phase += step;
            if self.phase >= TAU {
                self.phase -= TAU;
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::dsp::ChannelFxRack;

    #[test]
    fn modulation_is_continuous_across_blocks_and_respects_bypass() {
        let input: Vec<f32> = (0..4096).map(|i| 0.25 * (i as f32 * 0.13).sin()).collect();
        for code in 7..=10 {
            let kind = EffectKind::from_i32(code);
            assert_eq!(kind as i32, code);
            let mut fx = FxModule { id: 42, kind, bypassed: false, p0: 4.0, p1: 80.0, p2: 50.0 };
            let render = |effect: &FxModule, block| {
                let mut rack = ChannelFxRack::new(48000.0);
                let (mut left, mut right) = (input.clone(), input.clone());
                for (l, r) in left.chunks_mut(block).zip(right.chunks_mut(block)) {
                    rack.process(std::slice::from_ref(effect), l, r);
                }
                (left, right)
            };
            let (l, r) = render(&fx, 127);
            assert!(l.iter().chain(&r).all(|v| v.is_finite()));
            assert_ne!(l, input);
            if kind == EffectKind::Spreader {
                assert_ne!(l, r);
                for i in 0..input.len() {
                    assert!(((l[i] + r[i]) * 0.5 - input[i]).abs() < 1e-6);
                }
            }
            assert_eq!((l, r), render(&fx, input.len()));
            fx.bypassed = true;
            assert_eq!(render(&fx, 256), (input.clone(), input.clone()));
            fx.bypassed = false;
            fx.p2 = 0.0;
            assert_eq!(render(&fx, 256), (input.clone(), input.clone()));
        }
    }
}
