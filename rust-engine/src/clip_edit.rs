use crate::model::Clip;
use crate::wav::{read_wav_mono, write_mono_wav_16};
use std::path::Path;

pub fn curve(text: &str) -> Vec<(f32, f32)> {
    let mut points = Vec::new();
    for pair in text.split(',') {
        let Some((x, y)) = pair.split_once(':') else {
            continue;
        };
        let (Ok(x), Ok(y)) = (x.parse::<f32>(), y.parse::<f32>()) else {
            continue;
        };
        if (0.0..=1.0).contains(&x)
            && (0.0..=1.0).contains(&y)
            && points.last().map_or(true, |&(prev, _)| x > prev)
        {
            points.push((x, y));
        }
    }
    points
}

fn value(points: &[(f32, f32)], x: f32, default: f32) -> f32 {
    let i = points.partition_point(|p| p.0 < x);
    if i == 0 {
        return points.first().map_or(default, |p| p.1);
    }
    let (start, a) = points[i - 1];
    let Some(&(end, b)) = points.get(i) else {
        return a;
    };
    a + (b - a) * (x - start) / (end - start)
}

// An envelope belongs to a clip but controls the track, including instrument voices.
pub fn automate(clips: &[Clip], start: f64, step: f64, left: &mut [f32], right: &mut [f32]) {
    for clip in clips {
        if clip.muted || (clip.level.is_empty() && clip.balance.is_empty()) {
            continue;
        }
        let offset = clip.start_beat as f64 - start;
        let length = clip.length_beats as f64;
        let first = (offset / step).ceil() as usize;
        let end = (((offset + length) / step).ceil() as usize).min(left.len());
        for i in first..end {
            let x = ((i as f64 * step - offset) / length) as f32;
            let gain = value(&clip.level, x, 1.0);
            let pan = value(&clip.balance, x, 0.5) * 2.0 - 1.0;
            left[i] *= gain * (1.0 - pan.max(0.0));
            right[i] *= gain * (1.0 + pan.min(0.0));
        }
    }
}

// Waveform similarity overlap-add. Copy grains at native rate, aligning
// each overlap to a nearby source waveform before crossfading.
fn stretch(input: &[f32], rate: usize, length: usize) -> Vec<f32> {
    let hop = (rate / 50).min(input.len() / 4).min(length / 4).max(1);
    let radius = hop / 2;
    let mut output = vec![0.0; length];
    output[..2 * hop].copy_from_slice(&input[..2 * hop]);
    for dst in (hop..length - hop).step_by(hop) {
        let count = (length - dst).min(2 * hop);
        let target = ((dst as f64 * input.len() as f64 / length as f64).round() as usize)
            .min(input.len() - count);
        let low = target.saturating_sub(radius);
        let high = (target + radius).min(input.len() - count);
        let mut best = target;
        let mut cost = f32::INFINITY;
        let stride = (rate / 8000).max(1);
        for pos in low..=high {
            let mut error = 0.0;
            for i in (0..hop).step_by(stride) {
                let delta = input[pos + i] - output[dst + i];
                error += delta * delta;
                if error > cost {
                    break;
                }
            }
            if error < cost || (error == cost && pos.abs_diff(target) < best.abs_diff(target)) {
                best = pos;
                cost = error;
            }
        }
        for i in 0..hop {
            let mix = i as f32 / hop as f32;
            output[dst + i] += (input[best + i] - output[dst + i]) * mix;
        }
        output[dst + hop..dst + count].copy_from_slice(&input[best + hop..best + count]);
    }
    output
}

pub fn stretch_file(source: &Path, dest: &Path, offset: f32, duration: f32, factor: f32) -> bool {
    if !(0.5..=2.0).contains(&factor)
        || !(0.001..=120.0).contains(&duration)
        || source
            .metadata()
            .map_or(true, |m| m.len() > 64 * 1024 * 1024)
    {
        return false;
    }
    let Some(audio) = read_wav_mono(source) else {
        return false;
    };
    let rate = audio.sample_rate;
    if !(8000..=96000).contains(&rate) {
        return false;
    }
    let start = (offset * rate as f32).round() as usize;
    let frames = (duration * rate as f32).round() as usize;
    let end = start.saturating_add(frames).min(audio.mono.len());
    if end.saturating_sub(start) < 16 {
        return false;
    }
    let input = &audio.mono[start..end];
    let output_frames = (input.len() as f32 * factor).round() as usize;
    if output_frames * 2 + 44 > crate::wav::MAX_PLAYBACK_BYTES {
        return false;
    }
    let result = stretch(input, rate as usize, output_frames);
    write_mono_wav_16(dest, rate, &result).is_ok()
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn stretched_tone_retains_frequency() {
        let rate = 16000;
        let input: Vec<_> = (0..rate)
            .map(|i| (std::f32::consts::TAU * 437.0 * i as f32 / rate as f32).sin())
            .collect();
        for length in [8000, 23457, 32000] {
            let audio = stretch(&input, rate, length);
            assert_eq!(audio.len(), length);
            let cycles = audio
                .windows(2)
                .filter(|w| w[0] < 0.0 && w[1] >= 0.0)
                .count();
            assert!((cycles as f32 * rate as f32 / length as f32 - 437.0).abs() < 3.0);
        }
    }
}
