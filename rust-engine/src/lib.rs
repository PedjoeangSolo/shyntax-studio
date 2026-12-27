//! Shyntax Studio native Rust audio engine (FL Studio Mobile-style DAW core).

mod clip_edit;
pub mod drums;
pub mod dsp;
pub mod engine;
pub mod jni_bridge;
pub mod model;
#[cfg(any(target_os = "android", test))]
mod output;
mod modulation;
pub mod synth;
pub mod wav;

#[cfg(test)]
mod tests {
    use super::drums::DrumPool;
    use super::dsp::ChannelFxRack;
    use super::engine::{parse_project_wire, DawEngine};
    use super::model::{EffectKind, FxModule, SynthKind, SynthParams};
    use super::synth::SynthPool;
    use super::wav::read_wav;

    #[test]
    fn supersaw_and_3xosc_render_finite_stereo_audio() {
        let mut pool = SynthPool::new(48000.0, 16);
        let mut l = vec![0.0f32; 512];
        let mut r = vec![0.0f32; 512];

        for kind in [SynthKind::MiniSynth, SynthKind::SuperSaw, SynthKind::ThreeXOsc] {
            pool.stop_all();
            l.fill(0.0);
            r.fill(0.0);
            pool.trigger_note(1, 60, 0.9, 12000, false);
            let params = SynthParams {
                kind,
                ..Default::default()
            };
            pool.render_channel(1, &params, &mut l, &mut r);
            let peak = l.iter().chain(r.iter()).fold(0.0f32, |a, &x| a.max(x.abs()));
            assert!(peak > 0.01, "{kind:?} should produce audible output");
            assert!(l.iter().all(|x| x.is_finite()) && r.iter().all(|x| x.is_finite()));
        }
    }

    #[test]
    fn drum_pool_isolates_multiple_channels() {
        let mut pool = DrumPool::new(44100.0);
        pool.trigger(10, 0, 1.0); // Kick on channel 10

        let mut la = vec![0.0f32; 512];
        let mut ra = vec![0.0f32; 512];
        let mut lb = vec![0.0f32; 512];
        let mut rb = vec![0.0f32; 512];

        pool.render_channel(20, &mut lb, &mut rb);
        pool.render_channel(10, &mut la, &mut ra);

        let peak_a = la.iter().fold(0.0f32, |a, &x| a.max(x.abs()));
        let peak_b = lb.iter().fold(0.0f32, |a, &x| a.max(x.abs()));
        assert!(peak_a > 0.1, "Channel 10 should sound");
        assert!(peak_b == 0.0, "Channel 20 must remain silent");
    }

    #[test]
    fn fx_rack_handles_original_modules_and_duplicates() {
        let mut rack = ChannelFxRack::new(48000.0);
        let modules = vec![
            FxModule { id: 1, kind: EffectKind::Eq3Band, bypassed: false, p0: 2.0, p1: -1.0, p2: 3.0 },
            FxModule { id: 2, kind: EffectKind::Filter, bypassed: false, p0: 2200.0, p1: 0.35, p2: 0.0 },
            FxModule { id: 3, kind: EffectKind::Distortion, bypassed: false, p0: 35.0, p1: 20.0, p2: 40.0 },
            FxModule { id: 4, kind: EffectKind::Chorus, bypassed: false, p0: 1.4, p1: 50.0, p2: 35.0 },
            FxModule { id: 5, kind: EffectKind::Compressor, bypassed: false, p0: -14.0, p1: 4.0, p2: 3.0 },
            FxModule { id: 6, kind: EffectKind::Delay, bypassed: false, p0: 240.0, p1: 35.0, p2: 25.0 },
            FxModule { id: 7, kind: EffectKind::Reverb, bypassed: false, p0: 60.0, p1: 40.0, p2: 30.0 },
            FxModule { id: 8, kind: EffectKind::Delay, bypassed: false, p0: 120.0, p1: 20.0, p2: 20.0 },
        ];
        let mut l = vec![0.0f32; 256];
        let mut r = vec![0.0f32; 256];
        l[0] = 0.8;
        r[0] = 0.8;
        rack.process(&modules, &mut l, &mut r);
        assert!(l.iter().all(|x| x.is_finite()) && r.iter().all(|x| x.is_finite()));
    }

    #[test]
    fn wire_parser_and_offline_wav_bounce_work_end_to_end() {
        let wire = "\
P|128|4|1|0|8|0|0.15|-1.0|0
C|1|0|-1.5|0|0|0|0.1|0|0.55|0.2|0.01|0.2|0.25
L|0|8|0|1.0|1|4369,4112,0,21845,0,0,0,0|
C|2|1|-4.0|0|0|0|0.3|1|0.7|0.25|0.01|0.25|0.6
F|10|5|0|234|35|28
F|11|7|0|0.4|75|50
F|12|8|0|0.35|75|45
F|13|9|0|4|35|80
F|14|10|0|10|50|60
L|0|8|0|1.0|0|0,0,0,0,0,0,0,0|
N|60|0.0|1.0|0.9
N|64|1.0|1.0|0.85
N|67|2.0|2.0|0.9
";
        let proj = parse_project_wire(wire);
        assert_eq!(proj.channels.len(), 2);
        assert_eq!(proj.channels[1].clips[0].notes.len(), 3);

        let mut eng = DawEngine::new(44100);
        eng.set_project(proj);
        eng.set_playing(true);

        let mut buf = vec![0.0f32; 512];
        eng.render_block(&mut buf, 256);
        assert!(eng.playhead_beat > 0.0);

        let tmp = std::env::temp_dir().join("shyntax_rust_bounce_test.wav");
        let rep = eng.bounce_to_wav(&tmp, 0.0, 4.0, true).expect("bounce ok");
        assert!(rep.duration_sec > 1.5);
        assert!(rep.peak_db > -3.0);

        let dec = read_wav(&tmp).expect("wav readable");
        assert_eq!(dec.sample_rate, 44100);
        assert_eq!(dec.channels, 2);
        let _ = std::fs::remove_file(&tmp);
    }
}
