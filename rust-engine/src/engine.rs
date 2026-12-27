//! Real-time DAW mixer, sequencer, resampler, and offline WAV bounce engine in pure Rust.

use std::collections::HashMap;
use std::f32::consts::FRAC_PI_4;
use std::path::Path;

use crate::drums::{DrumPool, Metronome};
use crate::dsp::{ChannelFxRack, PlateReverb};
use crate::model::{
    db_to_linear, linear_to_db, Channel, ChannelKind, Clip, EffectKind, FxModule, MidiNote,
    ProjectState, SynthKind, SynthParams,
};
use crate::synth::SynthPool;
use crate::wav::{read_wav, write_stereo_wav_16, DecodedAudio};

pub const LIVE_PREVIEW_CHANNEL: u32 = u32::MAX;

pub struct BounceResult {
    pub duration_sec: f32,
    pub peak_db: f32,
    pub rms_db: f32,
}

pub struct DawEngine {
    pub sample_rate: u32,
    pub project: ProjectState,
    pub playing: bool,
    pub playhead_beat: f64,
    last_block_end_beat: f64,
    last_metro_beat: i32,
    synth_pool: SynthPool,
    drum_pool: DrumPool,
    metro: Metronome,
    channel_fx: HashMap<u32, ChannelFxRack>,
    bus_reverb: PlateReverb,
    pub(crate) audio_cache: HashMap<String, DecodedAudio>,

    // Audition preview state
    preview_buf: Option<String>,
    preview_rate: u32,
    preview_pos: f64,

    // Scratch buffers (resized only if block size grows)
    mix_l: Vec<f32>,
    mix_r: Vec<f32>,
    rev_l: Vec<f32>,
    rev_r: Vec<f32>,
    trk_l: Vec<f32>,
    trk_r: Vec<f32>,

    // Latest meter readout
    pub master_peak_l: f32,
    pub master_peak_r: f32,
    pub channel_peaks: Vec<(u32, f32)>,
}

pub(crate) fn load_sample(path: &str) -> Option<DecodedAudio> {
    let path = Path::new(path);
    if path.metadata().ok()?.len() > crate::wav::MAX_PLAYBACK_BYTES as u64 {
        return None;
    }
    read_wav(path)
}

impl DawEngine {
    pub fn new(sample_rate: u32) -> Self {
        let sr = sample_rate.clamp(22050, 96000);
        let sr_f = sr as f32;
        Self {
            sample_rate: sr,
            project: ProjectState::default(),
            playing: false,
            playhead_beat: 0.0,
            last_block_end_beat: 0.0,
            last_metro_beat: -1,
            synth_pool: SynthPool::new(sr_f, 32),
            drum_pool: DrumPool::new(sr_f),
            metro: Metronome::new(sr_f),
            channel_fx: HashMap::new(),
            bus_reverb: PlateReverb::new(sr_f),
            audio_cache: HashMap::new(),
            preview_buf: None,
            preview_rate: 44100,
            preview_pos: 0.0,
            mix_l: vec![0.0; 512],
            mix_r: vec![0.0; 512],
            rev_l: vec![0.0; 512],
            rev_r: vec![0.0; 512],
            trk_l: vec![0.0; 512],
            trk_r: vec![0.0; 512],
            master_peak_l: 0.0,
            master_peak_r: 0.0,
            channel_peaks: Vec::new(),
        }
    }

    pub fn set_project(&mut self, project: ProjectState) {
        self.channel_fx.retain(|id, _| project.channels.iter().any(|ch| ch.id == *id));
        self.channel_peaks.clear();
        self.channel_peaks.reserve(project.channels.len());
        self.ensure_buffers(512);
        for ch in &project.channels {
            if !ch.fx.is_empty() {
                let rack = self.channel_fx.entry(ch.id)
                    .or_insert_with(|| ChannelFxRack::new(self.sample_rate as f32));
                rack.process(&ch.fx, &mut [], &mut []);
            }
        }
        self.project = project;
    }

    pub fn set_playing(&mut self, playing: bool) {
        if self.playing && !playing {
            self.synth_pool.stop_all();
            self.drum_pool.stop_all();
            self.last_metro_beat = -1;
        }
        if !self.playing && playing {
            self.last_block_end_beat = self.playhead_beat;
            self.last_metro_beat = -1;
        }
        self.playing = playing;
    }

    pub fn seek_to(&mut self, beat: f64) {
        let b = beat.max(0.0);
        self.playhead_beat = b;
        self.last_block_end_beat = b;
        self.last_metro_beat = -1;
    }

    pub fn note_on(&mut self, channel_id: u32, pitch: i32, velocity: f32) {
        self.synth_pool
            .trigger_note(channel_id, pitch, velocity, (self.sample_rate * 4) as i32, true);
    }

    pub fn note_short(&mut self, channel_id: u32, pitch: i32, velocity: f32, duration_ms: i32) {
        let samples = ((self.sample_rate as f32) * (duration_ms.max(40) as f32 / 1000.0)) as i32;
        self.synth_pool
            .trigger_note(channel_id, pitch, velocity, samples, false);
    }

    pub fn note_off(&mut self, channel_id: u32, pitch: i32) {
        self.synth_pool.release_note(channel_id, pitch);
    }

    pub fn trigger_drum(&mut self, channel_id: u32, pad: u8, velocity: f32) {
        self.drum_pool.trigger(channel_id, pad, velocity);
    }

    pub fn register_audio_file(&mut self, path: &str) -> bool {
        if self.audio_cache.contains_key(path) {
            return true;
        }
        if let Some(dec) = load_sample(path) {
            self.audio_cache.insert(path.to_string(), dec);
            true
        } else {
            false
        }
    }

    pub fn preview_audio_file(&mut self, path: &str) -> bool {
        if !self.audio_cache.contains_key(path) && !self.register_audio_file(path) {
            return false;
        }
        if let Some(dec) = self.audio_cache.get(path) {
            self.preview_buf = Some(path.to_owned());
            self.preview_rate = dec.sample_rate.max(8000);
            self.preview_pos = 0.0;
            true
        } else {
            false
        }
    }

    pub fn stop_all_voices(&mut self) {
        self.playing = false;
        self.synth_pool.stop_all();
        self.drum_pool.stop_all();
        self.preview_buf = None;
        self.last_metro_beat = -1;
    }

    fn ensure_buffers(&mut self, frames: usize) {
        if self.mix_l.len() < frames {
            self.mix_l.resize(frames, 0.0);
            self.mix_r.resize(frames, 0.0);
            self.rev_l.resize(frames, 0.0);
            self.rev_r.resize(frames, 0.0);
            self.trk_l.resize(frames, 0.0);
            self.trk_r.resize(frames, 0.0);
        }
    }

    /// Renders `frames` stereo interleaved float samples into `out_interleaved` (length >= frames * 2).
    pub fn render_block(&mut self, out_interleaved: &mut [f32], frames: usize) {
        let frames = frames.min(out_interleaved.len() / 2);
        if frames == 0 {
            return;
        }
        self.ensure_buffers(frames);

        for i in 0..frames {
            self.mix_l[i] = 0.0;
            self.mix_r[i] = 0.0;
            self.rev_l[i] = 0.0;
            self.rev_r[i] = 0.0;
        }

        let sr = self.sample_rate as f64;
        let bpm = self.project.bpm.clamp(40.0, 240.0) as f64;
        let beats_per_sample = (bpm / 60.0) / sr;
        let block_start = self.playhead_beat;
        let mut block_end = block_start;

        if self.playing {
            let raw_end = block_start + (frames as f64) * beats_per_sample;
            let mut trigger_end = raw_end;
            let mut wrapped = false;
            if self.project.loop_enabled && self.project.loop_end_beat > self.project.loop_start_beat {
                let le = self.project.loop_end_beat as f64;
                let ls = self.project.loop_start_beat as f64;
                if block_start < le && raw_end >= le {
                    trigger_end = le;
                    block_end = ls;
                    wrapped = true;
                } else {
                    block_end = raw_end;
                }
            } else {
                block_end = raw_end;
            }

            if self.project.metronome_enabled {
                let int_beat = block_start.floor() as i32;
                if int_beat != self.last_metro_beat {
                    self.last_metro_beat = int_beat;
                    let ts = self.project.time_sig_num.max(1);
                    self.metro.trigger((int_beat % ts) == 0);
                }
            }

            trigger_scheduled(
                &self.project,
                self.last_block_end_beat,
                trigger_end,
                self.sample_rate,
                &mut self.synth_pool,
                &mut self.drum_pool,
            );
            if wrapped {
                self.last_metro_beat = -1;
            }
            self.last_block_end_beat = block_end;
        }

        let has_solo = self.project.channels.iter().any(|c| c.solo);
        self.channel_peaks.clear();

        let sr_f = self.sample_rate as f32;
        let is_playing = self.playing;
        let proj_bpm = self.project.bpm.clamp(40.0, 240.0);

        for ch in &self.project.channels {
            let audible = !ch.muted && (!has_solo || ch.solo);
            for i in 0..frames {
                self.trk_l[i] = 0.0;
                self.trk_r[i] = 0.0;
            }

            match ch.kind {
                ChannelKind::Drum => {
                    self.drum_pool
                        .render_channel(ch.id, &mut self.trk_l[..frames], &mut self.trk_r[..frames]);
                }
                ChannelKind::Instrument => {
                    self.synth_pool.render_channel(
                        ch.id,
                        &ch.synth,
                        &mut self.trk_l[..frames],
                        &mut self.trk_r[..frames],
                    );
                }
                ChannelKind::Audio => {
                    if is_playing {
                        render_audio_clips(
                            &ch.clips,
                            &self.audio_cache,
                            block_start,
                            proj_bpm,
                            self.sample_rate,
                            &mut self.trk_l[..frames],
                            &mut self.trk_r[..frames],
                        );
                    }
                }
            }

            if !ch.fx.is_empty() {
                let rack = self
                    .channel_fx
                    .entry(ch.id)
                    .or_insert_with(|| ChannelFxRack::new(sr_f));
                rack.process(&ch.fx, &mut self.trk_l[..frames], &mut self.trk_r[..frames]);
            }

            if is_playing {
                crate::clip_edit::automate(&ch.clips, block_start, beats_per_sample,
                    &mut self.trk_l[..frames], &mut self.trk_r[..frames]);
            }
            let gain = if audible { db_to_linear(ch.volume_db) } else { 0.0 };
            let angle = (ch.pan.clamp(-1.0, 1.0) + 1.0) * FRAC_PI_4;
            let pan_l = angle.cos() * gain;
            let pan_r = angle.sin() * gain;
            let send = ch.send_reverb.clamp(0.0, 1.0) * gain;

            let mut peak = 0.0f32;
            for i in 0..frames {
                let l = self.trk_l[i] * pan_l;
                let r = self.trk_r[i] * pan_r;
                self.mix_l[i] += l;
                self.mix_r[i] += r;
                if send > 0.005 {
                    self.rev_l[i] += self.trk_l[i] * send;
                    self.rev_r[i] += self.trk_r[i] * send;
                }
                let a = l.abs().max(r.abs());
                if a > peak {
                    peak = a;
                }
            }
            self.channel_peaks.push((ch.id, peak.clamp(0.0, 1.2)));
        }

        // Orphan live preview triggers
        self.drum_pool.render_channel(
            LIVE_PREVIEW_CHANNEL,
            &mut self.mix_l[..frames],
            &mut self.mix_r[..frames],
        );
        self.synth_pool.render_channel(
            LIVE_PREVIEW_CHANNEL,
            &SynthParams::default(),
            &mut self.mix_l[..frames],
            &mut self.mix_r[..frames],
        );

        // Shared send reverb
        self.bus_reverb.process(
            &mut self.rev_l[..frames],
            &mut self.rev_r[..frames],
            62.0,
            42.0,
            100.0,
        );
        for i in 0..frames {
            self.mix_l[i] += self.rev_l[i] * 0.45;
            self.mix_r[i] += self.rev_r[i] * 0.45;
        }

        // Metronome
        self.metro
            .render(&mut self.mix_l[..frames], &mut self.mix_r[..frames]);

        // Resampled library audition preview
        if let Some(buf) = self.preview_buf.as_ref().and_then(|key| self.audio_cache.get(key)) {
            let step = (self.preview_rate as f64) / sr;
            let mut finished = false;
            for i in 0..frames {
                let idx0 = self.preview_pos as usize;
                if idx0 >= buf.left.len() {
                    finished = true;
                    break;
                }
                let (l, r) = buf.sample(self.preview_pos);
                self.mix_l[i] += l * 0.85;
                self.mix_r[i] += r * 0.85;
                self.preview_pos += step;
            }
            if finished {
                self.preview_buf = None;
            }
        }

        let master_gain = if self.project.master_muted {
            0.0
        } else {
            db_to_linear(self.project.master_volume_db)
        };
        let mut mp_l = 0.0f32;
        let mut mp_r = 0.0f32;

        for i in 0..frames {
            let l = soft_limit(self.mix_l[i] * master_gain);
            let r = soft_limit(self.mix_r[i] * master_gain);
            out_interleaved[i * 2] = l;
            out_interleaved[i * 2 + 1] = r;
            let al = l.abs();
            let ar = r.abs();
            if al > mp_l {
                mp_l = al;
            }
            if ar > mp_r {
                mp_r = ar;
            }
        }

        self.master_peak_l = mp_l.clamp(0.0, 1.2);
        self.master_peak_r = mp_r.clamp(0.0, 1.2);

        if self.playing {
            self.playhead_beat = block_end;
        }
    }

    /// Offline high-speed native Rust WAV bounce.
    pub fn bounce_to_wav(
        &mut self,
        output_path: &Path,
        start_beat: f32,
        end_beat: f32,
        normalize: bool,
    ) -> std::io::Result<BounceResult> {
        let bpm = self.project.bpm.clamp(40.0, 240.0);
        let dur_beats = (end_beat - start_beat).max(1.0);
        let dur_sec = ((dur_beats / bpm) * 60.0).min(600.0);
        let total_frames = ((dur_sec * self.sample_rate as f32) as usize).max(256);

        let mut out_l = vec![0.0f32; total_frames];
        let mut out_r = vec![0.0f32; total_frames];

        // Preload any audio clips referenced in project
        let paths: Vec<String> = self
            .project
            .channels
            .iter()
            .flat_map(|c| c.clips.iter())
            .filter_map(|cl| cl.audio_path.clone())
            .collect();
        for p in paths {
            self.register_audio_file(&p);
        }

        let sr_f = self.sample_rate as f32;
        let mut synth_pool = SynthPool::new(sr_f, 32);
        let mut drum_pool = DrumPool::new(sr_f);
        let mut fx_map: HashMap<u32, ChannelFxRack> = HashMap::new();
        let mut bus_reverb = PlateReverb::new(sr_f);

        let block = 256usize;
        let mut trk_l = vec![0.0f32; block];
        let mut trk_r = vec![0.0f32; block];
        let mut rev_l = vec![0.0f32; block];
        let mut rev_r = vec![0.0f32; block];
        let mut mix_l = vec![0.0f32; block];
        let mut mix_r = vec![0.0f32; block];

        let beats_per_sample = (bpm as f64 / 60.0) / (self.sample_rate as f64);
        let has_solo = self.project.channels.iter().any(|c| c.solo);
        let master_gain = if self.project.master_muted {
            0.0
        } else {
            db_to_linear(self.project.master_volume_db)
        };

        let mut offset = 0usize;
        let mut last_beat = start_beat as f64;

        while offset < total_frames {
            let count = block.min(total_frames - offset);
            let b_start = start_beat as f64 + (offset as f64) * beats_per_sample;
            let b_end = b_start + (count as f64) * beats_per_sample;

            trigger_scheduled(
                &self.project,
                last_beat,
                b_end,
                self.sample_rate,
                &mut synth_pool,
                &mut drum_pool,
            );
            last_beat = b_end;

            for i in 0..count {
                mix_l[i] = 0.0;
                mix_r[i] = 0.0;
                rev_l[i] = 0.0;
                rev_r[i] = 0.0;
            }

            for ch in &self.project.channels {
                let audible = !ch.muted && (!has_solo || ch.solo);
                for i in 0..count {
                    trk_l[i] = 0.0;
                    trk_r[i] = 0.0;
                }
                match ch.kind {
                    ChannelKind::Drum => drum_pool.render_channel(ch.id, &mut trk_l[..count], &mut trk_r[..count]),
                    ChannelKind::Instrument => {
                        synth_pool.render_channel(ch.id, &ch.synth, &mut trk_l[..count], &mut trk_r[..count])
                    }
                    ChannelKind::Audio => render_audio_clips(
                        &ch.clips,
                        &self.audio_cache,
                        b_start,
                        bpm,
                        self.sample_rate,
                        &mut trk_l[..count],
                        &mut trk_r[..count],
                    ),
                }
                if !ch.fx.is_empty() {
                    let rack = fx_map.entry(ch.id).or_insert_with(|| ChannelFxRack::new(sr_f));
                    rack.process(&ch.fx, &mut trk_l[..count], &mut trk_r[..count]);
                }

                crate::clip_edit::automate(&ch.clips, b_start, beats_per_sample,
                    &mut trk_l[..count], &mut trk_r[..count]);
                let gain = if audible { db_to_linear(ch.volume_db) } else { 0.0 };
                let angle = (ch.pan.clamp(-1.0, 1.0) + 1.0) * FRAC_PI_4;
                let pan_l = angle.cos() * gain;
                let pan_r = angle.sin() * gain;
                let send = ch.send_reverb.clamp(0.0, 1.0) * gain;

                for i in 0..count {
                    mix_l[i] += trk_l[i] * pan_l;
                    mix_r[i] += trk_r[i] * pan_r;
                    if send > 0.005 {
                        rev_l[i] += trk_l[i] * send;
                        rev_r[i] += trk_r[i] * send;
                    }
                }
            }

            bus_reverb.process(&mut rev_l[..count], &mut rev_r[..count], 62.0, 42.0, 100.0);
            for i in 0..count {
                out_l[offset + i] = soft_limit((mix_l[i] + rev_l[i] * 0.45) * master_gain);
                out_r[offset + i] = soft_limit((mix_r[i] + rev_r[i] * 0.45) * master_gain);
            }
            offset += count;
        }

        let mut peak = 0.0f32;
        let mut sum_sq = 0.0f64;
        for i in 0..total_frames {
            peak = peak.max(out_l[i].abs()).max(out_r[i].abs());
            sum_sq += ((out_l[i] * out_l[i] + out_r[i] * out_r[i]) * 0.5) as f64;
        }
        if normalize && peak > 0.001 {
            let g = 0.96 / peak;
            peak = 0.96;
            sum_sq = 0.0;
            for i in 0..total_frames {
                out_l[i] *= g;
                out_r[i] *= g;
                sum_sq += ((out_l[i] * out_l[i] + out_r[i] * out_r[i]) * 0.5) as f64;
            }
        }
        let rms = (sum_sq / total_frames as f64).sqrt() as f32;
        write_stereo_wav_16(output_path, self.sample_rate, &out_l, &out_r)?;

        Ok(BounceResult {
            duration_sec: dur_sec,
            peak_db: linear_to_db(peak),
            rms_db: linear_to_db(rms),
        })
    }
}

fn trigger_scheduled(
    project: &ProjectState,
    from_beat: f64,
    to_beat: f64,
    sample_rate: u32,
    synth_pool: &mut SynthPool,
    drum_pool: &mut DrumPool,
) {
    if to_beat <= from_beat {
        return;
    }
    let seconds_per_beat = 60.0 / (project.bpm.max(40.0) as f64);
    let swing_delay = (project.swing.clamp(0.0, 0.5) as f64) * 0.25; // up to half a 16th note

    for ch in &project.channels {
        match ch.kind {
            ChannelKind::Instrument => {
                for clip in &ch.clips {
                    if clip.muted {
                        continue;
                    }
                    let c_start = clip.start_beat as f64;
                    let c_end = c_start + clip.length_beats as f64;
                    if to_beat <= c_start || from_beat >= c_end {
                        continue;
                    }
                    for n in &clip.notes {
                        let abs_start = c_start + n.start_beat as f64;
                        if abs_start >= from_beat && abs_start < to_beat && abs_start < c_end {
                            let dur_samples =
                                (n.duration_beats as f64 * seconds_per_beat * sample_rate as f64) as i32;
                            synth_pool.trigger_note(ch.id, n.pitch, n.velocity, dur_samples, false);
                        }
                    }
                }
            }
            ChannelKind::Drum => {
                for clip in &ch.clips {
                    if clip.muted || !clip.has_drum_pattern {
                        continue;
                    }
                    let c_start = clip.start_beat as f64;
                    let c_end = c_start + clip.length_beats as f64;
                    if to_beat <= c_start || from_beat >= c_end {
                        continue;
                    }
                    let rel_from = (from_beat - c_start).max(0.0);
                    let rel_to = (to_beat - c_start).min(clip.length_beats as f64);
                    let s_from = ((rel_from * 4.0).floor() as i32 - 1).max(0);
                    let s_to = (rel_to * 4.0).floor() as i32;

                    for step_idx in s_from..=s_to {
                        let odd_swing = if (step_idx & 1) == 1 { swing_delay } else { 0.0 };
                        let step_beat = (step_idx as f64) * 0.25 + odd_swing;
                        if step_beat >= rel_from && step_beat < rel_to {
                            let p_step = ((step_idx % 16) + 16) % 16;
                            let mask = 1u16 << (p_step as u16);
                            for row in 0..8 {
                                if (clip.drum_rows[row] & mask) != 0 {
                                    drum_pool.trigger(ch.id, row as u8, 0.94);
                                }
                            }
                        }
                    }
                }
            }
            ChannelKind::Audio => {}
        }
    }
}

fn render_audio_clips(
    clips: &[Clip],
    cache: &HashMap<String, DecodedAudio>,
    block_start: f64,
    bpm: f32,
    sample_rate: u32,
    out_l: &mut [f32],
    out_r: &mut [f32],
) {
    let beats_per_sec = bpm as f64 / 60.0;
    let sr = sample_rate as f64;

    for clip in clips {
        if clip.muted {
            continue;
        }
        let path = match &clip.audio_path {
            Some(p) => p,
            None => continue,
        };
        let dec = match cache.get(path) {
            Some(d) => d,
            None => continue,
        };
        let c_start = clip.start_beat as f64;
        let c_end = c_start + clip.length_beats as f64;
        let src_rate = dec.sample_rate as f64;
        let gain = clip.gain_linear;

        for i in 0..out_l.len() {
            let cur_beat = block_start + (i as f64 / sr) * beats_per_sec;
            if cur_beat >= c_start && cur_beat < c_end {
                let elapsed_sec = (cur_beat - c_start) / beats_per_sec;
                let src_pos = (clip.offset_sec as f64 + elapsed_sec) * src_rate;
                if src_pos < dec.left.len() as f64 {
                    let (l, r) = dec.sample(src_pos);
                    out_l[i] += l * gain;
                    out_r[i] += r * gain;
                }
            }
        }
    }
}

#[inline]
fn soft_limit(x: f32) -> f32 {
    if !x.is_finite() {
        return 0.0;
    }
    if x > 0.98 {
        0.98 + (x - 0.98) / (1.0 + (x - 0.98).abs() * 8.0) * 0.02
    } else if x < -0.98 {
        -0.98 + (x + 0.98) / (1.0 + (x + 0.98).abs() * 8.0) * 0.02
    } else {
        x
    }
}

/// Zero-dependency line-based wire format parser used by Kotlin -> Rust JNI state sync.
///
/// Format:
///   P|bpm|timeSigNum|loopEn|loopStart|loopEnd|metroEn|swing|masterDb|masterMuted
///   C|id|kind|volDb|pan|muted|solo|sendRev|synthKind|cut|res|atk|rel|detune
///   F|id|kind|bypassed|p0|p1|p2
///   L|startBeat|lengthBeats|muted|gainLin|hasDrum|r0,r1,r2,r3,r4,r5,r6,r7|audioPath
///   N|pitch|startBeat|durBeats|velNorm
pub fn parse_project_wire(wire: &str) -> ProjectState {
    let mut proj = ProjectState::default();

    for line in wire.lines() {
        if line.is_empty() {
            continue;
        }
        let parts: Vec<&str> = line.split('|').collect();
        match parts[0] {
            "P" if parts.len() >= 10 => {
                proj.bpm = parts[1].parse().unwrap_or(124.0);
                proj.time_sig_num = parts[2].parse().unwrap_or(4);
                proj.loop_enabled = parts[3] == "1";
                proj.loop_start_beat = parts[4].parse().unwrap_or(0.0);
                proj.loop_end_beat = parts[5].parse().unwrap_or(16.0);
                proj.metronome_enabled = parts[6] == "1";
                proj.swing = parts[7].parse().unwrap_or(0.0);
                proj.master_volume_db = parts[8].parse().unwrap_or(-1.0);
                proj.master_muted = parts[9] == "1";
            }
            "C" if parts.len() >= 14 => {
                proj.channels.push(Channel {
                    id: parts[1].parse().unwrap_or(0),
                    kind: ChannelKind::from_i32(parts[2].parse().unwrap_or(1)),
                    volume_db: parts[3].parse().unwrap_or(0.0),
                    pan: parts[4].parse().unwrap_or(0.0),
                    muted: parts[5] == "1",
                    solo: parts[6] == "1",
                    send_reverb: parts[7].parse().unwrap_or(0.15),
                    synth: SynthParams {
                        kind: SynthKind::from_i32(parts[8].parse().unwrap_or(0)),
                        cutoff: parts[9].parse().unwrap_or(0.55),
                        resonance: parts[10].parse().unwrap_or(0.2),
                        attack: parts[11].parse().unwrap_or(0.01),
                        release: parts[12].parse().unwrap_or(0.22),
                        detune: parts[13].parse().unwrap_or(0.25),
                    },
                    fx: Vec::new(),
                    clips: Vec::new(),
                });
            }
            "F" if parts.len() >= 7 => {
                if let Some(ch) = proj.channels.last_mut() {
                    ch.fx.push(FxModule {
                        id: parts[1].parse().unwrap_or(0),
                        kind: EffectKind::from_i32(parts[2].parse().unwrap_or(0)),
                        bypassed: parts[3] == "1",
                        p0: parts[4].parse().unwrap_or(0.0),
                        p1: parts[5].parse().unwrap_or(0.0),
                        p2: parts[6].parse().unwrap_or(0.0),
                    });
                }
            }
            "L" if parts.len() >= 8 => {
                if let Some(ch) = proj.channels.last_mut() {
                    let mut rows = [0u16; 8];
                    for (idx, val) in parts[6].split(',').take(8).enumerate() {
                        rows[idx] = val.parse().unwrap_or(0);
                    }
                    let audio_path = if parts[7].is_empty() {
                        None
                    } else {
                        Some(parts[7].to_string())
                    };
                    ch.clips.push(Clip {
                        start_beat: parts[1].parse().unwrap_or(0.0),
                        length_beats: parts[2].parse().unwrap_or(4.0),
                        muted: parts[3] == "1",
                        gain_linear: parts[4].parse().unwrap_or(1.0),
                        has_drum_pattern: parts[5] == "1",
                        drum_rows: rows,
                        audio_path,
                        offset_sec: parts.get(8).and_then(|s| s.parse::<f32>().ok()).unwrap_or(0.0).max(0.0),
                        level: crate::clip_edit::curve(parts.get(9).unwrap_or(&"")),
                        balance: crate::clip_edit::curve(parts.get(10).unwrap_or(&"")),
                        notes: Vec::new(),
                    });
                }
            }
            "N" if parts.len() >= 5 => {
                if let Some(ch) = proj.channels.last_mut() {
                    if let Some(clip) = ch.clips.last_mut() {
                        clip.notes.push(MidiNote {
                            pitch: parts[1].parse().unwrap_or(60),
                            start_beat: parts[2].parse().unwrap_or(0.0),
                            duration_beats: parts[3].parse().unwrap_or(0.5),
                            velocity: parts[4].parse().unwrap_or(0.8),
                        });
                    }
                }
            }
            _ => {}
        }
    }

    proj
}

#[cfg(test)]
mod clip_tests {
    use super::*;

    #[test]
    fn stereo_wav_survives_preview_playback_and_bounce() {
        let source = std::env::temp_dir().join("shyntax_stereo_test.wav");
        let dest = source.with_extension("render.wav");
        write_stereo_wav_16(&source, 24000, &[0.5; 512], &[-0.25; 512]).unwrap();
        let path = source.to_str().unwrap();
        let mut engine = DawEngine::new(48000);
        let mut pcm = [0.0; 128];
        assert!(engine.preview_audio_file(path));
        engine.render_block(&mut pcm, 64);
        assert!(pcm[0] > 0.1 && pcm[1] < -0.1);
        engine.stop_all_voices();
        engine.set_project(parse_project_wire(&format!(
            "P|120|4|0|0|8|0|0|0|0\nC|1|2|0|0|0|0|0|0|1|0|0|0|0\nL|0|1|0|1|0||{path}"
        )));
        engine.set_playing(true);
        engine.render_block(&mut pcm, 64);
        assert!(pcm[2] > 0.1 && pcm[3] < -0.1);
        engine.bounce_to_wav(&dest, 0.0, 1.0, false).unwrap();
        let wav = read_wav(&dest).unwrap();
        assert!((wav.left[1] - pcm[2]).abs() < 0.001);
        assert!((wav.right.unwrap()[1] - pcm[3]).abs() < 0.001);
        std::fs::remove_file(source).unwrap();
        std::fs::remove_file(dest).unwrap();
    }

    #[test]
    fn slices_use_source_offset_and_apply_both_curves() {
        let project = parse_project_wire("P|60|4|0|0|8|0|0|0|0\nC|1|2|0|0|0|0|0|0|1|0|0|0|0\nL|0|1|0|1|0||test.wav|1|0:0,1:1|0:0,1:1");
        let clips = &project.channels[0].clips;
        let cache = HashMap::from([("test.wav".to_string(), DecodedAudio {
            sample_rate: 4, channels: 1, right: None, left: vec![0.,0.,0.,0.,1.,1.,1.,1.,1.]
        })]);
        let mut left = [0.0; 5];
        let mut right = left;
        render_audio_clips(clips, &cache, 0.0, 60.0, 4, &mut left, &mut right);
        assert_eq!(left, [1.,1.,1.,1.,0.]);
        crate::clip_edit::automate(clips, 0.0, 0.25, &mut left, &mut right);
        assert_eq!(left, [0.,0.25,0.5,0.375,0.]);
        assert_eq!(right, [0.,0.125,0.5,0.75,0.]);
    }
}
