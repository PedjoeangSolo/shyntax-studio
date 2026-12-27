//! Pure Rust 16-bit PCM WAV reader, writer, and O(1)-memory peak extractor.

use std::fs::File;
use std::io::{BufWriter, Read, Write};
use std::path::Path;

pub const MAX_PLAYBACK_BYTES: usize = 24 * 1024 * 1024;

#[derive(Clone, Debug)]
pub struct DecodedAudio {
    pub sample_rate: u32,
    pub channels: u16,
    pub left: Vec<f32>,
    pub right: Option<Vec<f32>>,
}

impl DecodedAudio {
    pub fn sample(&self, pos: f64) -> (f32, f32) {
        let i = pos as usize;
        let frac = pos.fract() as f32;
        let interpolate = |samples: &[f32]| {
            let a = samples[i];
            let b = samples.get(i + 1).copied().unwrap_or_default();
            a + (b - a) * frac
        };
        let left = interpolate(&self.left);
        (left, self.right.as_deref().map_or(left, interpolate))
    }
}

pub fn read_wav(path: &Path) -> Option<DecodedAudio> {
    let mut f = File::open(path).ok()?;
    let mut bytes = Vec::new();
    f.read_to_end(&mut bytes).ok()?;
    if bytes.len() < 44 || &bytes[0..4] != b"RIFF" || &bytes[8..12] != b"WAVE" {
        return None;
    }

    let mut pos = 12usize;
    let mut sample_rate = 44100u32;
    let mut channels = 1u16;
    let mut bits_per_sample = 16u16;
    let mut data_offset = None;
    let mut data_size = 0usize;

    while pos + 8 <= bytes.len() {
        let id = &bytes[pos..pos + 4];
        let size = u32::from_le_bytes([
            bytes[pos + 4],
            bytes[pos + 5],
            bytes[pos + 6],
            bytes[pos + 7],
        ]) as usize;
        let chunk_start = pos + 8;
        if id == b"fmt " && chunk_start + 16 <= bytes.len() {
            channels = u16::from_le_bytes([bytes[chunk_start + 2], bytes[chunk_start + 3]]).max(1);
            sample_rate = u32::from_le_bytes([
                bytes[chunk_start + 4],
                bytes[chunk_start + 5],
                bytes[chunk_start + 6],
                bytes[chunk_start + 7],
            ])
            .max(8000);
            bits_per_sample =
                u16::from_le_bytes([bytes[chunk_start + 14], bytes[chunk_start + 15]]);
        } else if id == b"data" {
            data_offset = Some(chunk_start);
            data_size = size.min(bytes.len().saturating_sub(chunk_start));
            break;
        }
        pos = chunk_start.saturating_add(size).saturating_add(size & 1);
    }

    let offset = data_offset?;
    if bits_per_sample != 16 || data_size < 2 {
        return None;
    }
    let ch = channels as usize;
    let frame_bytes = ch * 2;
    let frames = data_size / frame_bytes;
    let mut left = Vec::with_capacity(frames);
    let mut right = (channels > 1).then(|| Vec::with_capacity(frames));
    for frame in bytes[offset..offset + data_size].chunks_exact(frame_bytes) {
        left.push(i16::from_le_bytes([frame[0], frame[1]]) as f32 / 32768.0);
        if let Some(samples) = &mut right {
            samples.push(i16::from_le_bytes([frame[2], frame[3]]) as f32 / 32768.0);
        }
    }

    Some(DecodedAudio {
        sample_rate,
        channels,
        left,
        right,
    })
}

pub fn write_stereo_wav_16(
    path: &Path,
    sample_rate: u32,
    left: &[f32],
    right: &[f32],
) -> std::io::Result<()> {
    write_pcm_16(path, sample_rate, left, Some(right))
}

pub fn write_mono_wav_16(path: &Path, sample_rate: u32, samples: &[f32]) -> std::io::Result<()> {
    write_pcm_16(path, sample_rate, samples, None)
}

fn write_pcm_16(
    path: &Path,
    sample_rate: u32,
    left: &[f32],
    right: Option<&[f32]>,
) -> std::io::Result<()> {
    let frames = right.map_or(left.len(), |r| left.len().min(r.len()));
    let channels: u16 = if right.is_some() { 2 } else { 1 };
    let byte_rate = sample_rate * (channels as u32) * 2;
    let data_size = frames as u32 * channels as u32 * 2;

    if let Some(parent) = path.parent() {
        let _ = std::fs::create_dir_all(parent);
    }
    let file = File::create(path)?;
    let mut w = BufWriter::new(file);

    w.write_all(b"RIFF")?;
    w.write_all(&(36u32.saturating_add(data_size)).to_le_bytes())?;
    w.write_all(b"WAVE")?;
    w.write_all(b"fmt ")?;
    w.write_all(&16u32.to_le_bytes())?;
    w.write_all(&1u16.to_le_bytes())?;
    w.write_all(&channels.to_le_bytes())?;
    w.write_all(&sample_rate.to_le_bytes())?;
    w.write_all(&byte_rate.to_le_bytes())?;
    w.write_all(&(channels * 2).to_le_bytes())?;
    w.write_all(&16u16.to_le_bytes())?;
    w.write_all(b"data")?;
    w.write_all(&data_size.to_le_bytes())?;

    for i in 0..frames {
        let sl = (left[i].clamp(-1.0, 1.0) * 32767.0) as i16;
        w.write_all(&sl.to_le_bytes())?;
        if let Some(right) = right {
            let sr = (right[i].clamp(-1.0, 1.0) * 32767.0) as i16;
            w.write_all(&sr.to_le_bytes())?;
        }
    }
    w.flush()
}
