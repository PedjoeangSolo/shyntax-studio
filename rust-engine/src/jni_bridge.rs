//! Zero-dependency C-ABI JNI bridge connecting Kotlin (`RustAudioBridge`) to `DawEngine`.
//! Uses standard JNI function table offsets (JNI 1.6+) so no external Rust crates are required.

use std::ffi::{c_char, c_void, CStr};
use std::path::Path;
use std::sync::{Mutex, OnceLock};

use crate::engine::{parse_project_wire, DawEngine};

type JniEnv = *mut *const *const c_void;
type JObject = *mut c_void;
type JString = *mut c_void;
type JFloatArray = *mut c_void;
type JInt = i32;
type JFloat = f32;
type JBoolean = u8;

// Standard JNINativeInterface function table indices (verified against jni.h):
// GetStringUTFChars = 169, ReleaseStringUTFChars = 170
// GetArrayLength = 171
// GetFloatArrayElements = 189, ReleaseFloatArrayElements = 197
const IDX_GET_STRING_UTF_CHARS: usize = 169;
const IDX_RELEASE_STRING_UTF_CHARS: usize = 170;
const IDX_GET_ARRAY_LENGTH: usize = 171;
const IDX_GET_FLOAT_ARRAY_ELEMENTS: usize = 189;
const IDX_RELEASE_FLOAT_ARRAY_ELEMENTS: usize = 197;

static ENGINE: OnceLock<Mutex<DawEngine>> = OnceLock::new();

fn engine() -> &'static Mutex<DawEngine> {
    ENGINE.get_or_init(|| Mutex::new(DawEngine::new(44100)))
}

unsafe fn jstring_to_rust(env: JniEnv, jstr: JString) -> Option<String> {
    if env.is_null() || jstr.is_null() {
        return None;
    }
    let table = *env;
    let get_utf: unsafe extern "C" fn(JniEnv, JString, *mut JBoolean) -> *const c_char =
        std::mem::transmute(*table.add(IDX_GET_STRING_UTF_CHARS));
    let rel_utf: unsafe extern "C" fn(JniEnv, JString, *const c_char) =
        std::mem::transmute(*table.add(IDX_RELEASE_STRING_UTF_CHARS));

    let ptr = get_utf(env, jstr, std::ptr::null_mut());
    if ptr.is_null() {
        return None;
    }
    let s = CStr::from_ptr(ptr).to_string_lossy().into_owned();
    rel_utf(env, jstr, ptr);
    Some(s)
}

unsafe fn with_float_array_mut<F: FnOnce(&mut [f32])>(env: JniEnv, arr: JFloatArray, f: F) {
    if env.is_null() || arr.is_null() {
        return;
    }
    let table = *env;
    let get_len: unsafe extern "C" fn(JniEnv, JFloatArray) -> JInt =
        std::mem::transmute(*table.add(IDX_GET_ARRAY_LENGTH));
    let get_elems: unsafe extern "C" fn(JniEnv, JFloatArray, *mut JBoolean) -> *mut f32 =
        std::mem::transmute(*table.add(IDX_GET_FLOAT_ARRAY_ELEMENTS));
    let rel_elems: unsafe extern "C" fn(JniEnv, JFloatArray, *mut f32, JInt) =
        std::mem::transmute(*table.add(IDX_RELEASE_FLOAT_ARRAY_ELEMENTS));

    let len = get_len(env, arr);
    if len <= 0 {
        return;
    }
    let ptr = get_elems(env, arr, std::ptr::null_mut());
    if ptr.is_null() {
        return;
    }
    let slice = std::slice::from_raw_parts_mut(ptr, len as usize);
    f(slice);
    rel_elems(env, arr, ptr, 0);
}

#[no_mangle]
pub unsafe extern "C" fn Java_studio_shyntax_soundcraft_nativeengine_RustAudioBridge_nativeInit(
    _env: JniEnv,
    _obj: JObject,
    sample_rate: JInt,
) {
    let sr = sample_rate.clamp(22050, 96000) as u32;
    if let Ok(mut eng) = engine().lock() {
        if eng.sample_rate != sr {
            let proj = eng.project.clone();
            *eng = DawEngine::new(sr);
            eng.set_project(proj);
        }
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_studio_shyntax_soundcraft_nativeengine_RustAudioBridge_nativeSyncProject(
    env: JniEnv,
    _obj: JObject,
    wire: JString,
) {
    if let Some(text) = jstring_to_rust(env, wire) {
        let parsed = parse_project_wire(&text);
        if let Ok(mut eng) = engine().lock() {
            eng.set_project(parsed);
        }
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_studio_shyntax_soundcraft_nativeengine_RustAudioBridge_nativeSetPlaying(
    _env: JniEnv,
    _obj: JObject,
    playing: JBoolean,
) {
    if let Ok(mut eng) = engine().lock() {
        eng.set_playing(playing != 0);
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_studio_shyntax_soundcraft_nativeengine_RustAudioBridge_nativeSeek(
    _env: JniEnv,
    _obj: JObject,
    beat: JFloat,
) {
    if let Ok(mut eng) = engine().lock() {
        eng.seek_to(beat as f64);
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_studio_shyntax_soundcraft_nativeengine_RustAudioBridge_nativeStopAll(
    _env: JniEnv,
    _obj: JObject,
) {
    if let Ok(mut eng) = engine().lock() {
        eng.stop_all_voices();
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_studio_shyntax_soundcraft_nativeengine_RustAudioBridge_nativeNoteOn(
    _env: JniEnv,
    _obj: JObject,
    channel_id: JInt,
    pitch: JInt,
    velocity: JFloat,
) {
    if let Ok(mut eng) = engine().lock() {
        eng.note_on(channel_id as u32, pitch, velocity);
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_studio_shyntax_soundcraft_nativeengine_RustAudioBridge_nativeNoteShort(
    _env: JniEnv,
    _obj: JObject,
    channel_id: JInt,
    pitch: JInt,
    velocity: JFloat,
    duration_ms: JInt,
) {
    if let Ok(mut eng) = engine().lock() {
        eng.note_short(channel_id as u32, pitch, velocity, duration_ms);
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_studio_shyntax_soundcraft_nativeengine_RustAudioBridge_nativeNoteOff(
    _env: JniEnv,
    _obj: JObject,
    channel_id: JInt,
    pitch: JInt,
) {
    if let Ok(mut eng) = engine().lock() {
        eng.note_off(channel_id as u32, pitch);
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_studio_shyntax_soundcraft_nativeengine_RustAudioBridge_nativeTriggerDrum(
    _env: JniEnv,
    _obj: JObject,
    channel_id: JInt,
    pad: JInt,
    velocity: JFloat,
) {
    if let Ok(mut eng) = engine().lock() {
        eng.trigger_drum(channel_id as u32, pad.clamp(0, 7) as u8, velocity);
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_studio_shyntax_soundcraft_nativeengine_RustAudioBridge_nativeRegisterAudioFile(
    env: JniEnv,
    _obj: JObject,
    path: JString,
) -> JBoolean {
    let Some(p) = jstring_to_rust(env, path) else {
        return 0;
    };
    cache_wav(&p) as JBoolean
}

// Reading and decoding a file must not hold the render worker's engine lock.
fn cache_wav(path: &str) -> bool {
    if engine().lock().is_ok_and(|eng| eng.audio_cache.contains_key(path)) {
        return true;
    }
    let Some(audio) = crate::engine::load_sample(path) else { return false };
    let Ok(mut eng) = engine().lock() else { return false };
    eng.audio_cache.entry(path.to_owned()).or_insert(audio);
    true
}

#[no_mangle]
pub unsafe extern "C" fn Java_studio_shyntax_soundcraft_nativeengine_RustAudioBridge_nativePreviewAudioFile(
    env: JniEnv,
    _obj: JObject,
    path: JString,
) -> JBoolean {
    let Some(p) = jstring_to_rust(env, path) else {
        return 0;
    };
    if !cache_wav(&p) { return 0; }
    if let Ok(mut eng) = engine().lock() {
        if eng.preview_audio_file(&p) { 1 } else { 0 }
    } else {
        0
    }
}

/// Renders one stereo interleaved float block and writes metering into `meters_out`:
/// meters_out[0] = playhead_beat
/// meters_out[1] = master_peak_l
/// meters_out[2] = master_peak_r
/// meters_out[3] = active_step (-1 when stopped)
/// meters_out[4 + i*2] = channel_id raw bits, meters_out[5 + i*2] = peak
#[no_mangle]
pub unsafe extern "C" fn Java_studio_shyntax_soundcraft_nativeengine_RustAudioBridge_nativeRenderBlock(
    env: JniEnv,
    _obj: JObject,
    out_interleaved: JFloatArray,
    frames: JInt,
    meters_out: JFloatArray,
) -> JInt {
    let Ok(mut eng) = engine().lock() else {
        return 0;
    };
    let f = frames.max(0) as usize;
    with_float_array_mut(env, out_interleaved, |buf| {
        eng.render_block(buf, f);
    });

    let mut written_channels = 0i32;
    with_float_array_mut(env, meters_out, |m| {
        if m.len() >= 4 {
            m[0] = eng.playhead_beat as f32;
            m[1] = eng.master_peak_l;
            m[2] = eng.master_peak_r;
            m[3] = if eng.playing {
                (((eng.playhead_beat % 4.0) * 4.0) as i32).clamp(0, 15) as f32
            } else {
                -1.0
            };
        }
        for (idx, &(cid, pk)) in eng.channel_peaks.iter().enumerate() {
            let base = 4 + idx * 2;
            if base + 1 < m.len() {
                m[base] = f32::from_bits(cid);
                m[base + 1] = pk;
                written_channels += 1;
            }
        }
    });
    written_channels
}

/// Offline WAV bounce in pure Rust. Writes [durationSec, peakDb, rmsDb] into `report_out`.
#[no_mangle]
pub unsafe extern "C" fn Java_studio_shyntax_soundcraft_nativeengine_RustAudioBridge_nativeBounceWav(
    env: JniEnv,
    _obj: JObject,
    output_path: JString,
    start_beat: JFloat,
    end_beat: JFloat,
    normalize: JBoolean,
    report_out: JFloatArray,
) -> JBoolean {
    let Some(p) = jstring_to_rust(env, output_path) else {
        return 0;
    };
    let (sr, project_snapshot) = {
        let Ok(eng) = engine().lock() else {
            return 0;
        };
        (eng.sample_rate, eng.project.clone())
    };
    let mut offline_eng = DawEngine::new(sr);
    offline_eng.set_project(project_snapshot);
    match offline_eng.bounce_to_wav(Path::new(&p), start_beat, end_beat, normalize != 0) {
        Ok(rep) => {
            with_float_array_mut(env, report_out, |r| {
                if r.len() >= 3 {
                    r[0] = rep.duration_sec;
                    r[1] = rep.peak_db;
                    r[2] = rep.rms_db;
                }
            });
            1
        }
        Err(_) => 0,
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_studio_shyntax_soundcraft_nativeengine_RustAudioBridge_nativeStretch(
    env: JniEnv,
    _obj: JObject,
    source: JString,
    destination: JString,
    offset: JFloat,
    duration: JFloat,
    factor: JFloat,
) -> JBoolean {
    let Some(src) = jstring_to_rust(env, source) else { return 0 };
    let Some(dst) = jstring_to_rust(env, destination) else { return 0 };
    crate::clip_edit::stretch_file(Path::new(&src), Path::new(&dst), offset, duration, factor) as JBoolean
}

#[cfg(target_os = "android")]
#[no_mangle]
pub extern "C" fn Java_studio_shyntax_soundcraft_nativeengine_RustAudioBridge_nativeOpenOutput(
    _env: JniEnv, _obj: JObject, rate: JInt, frames: JInt,
) -> JBoolean {
    crate::output::android::open(rate, frames) as JBoolean
}

#[cfg(target_os = "android")]
#[no_mangle]
pub unsafe extern "C" fn Java_studio_shyntax_soundcraft_nativeengine_RustAudioBridge_nativeSubmitOutput(
    env: JniEnv, _obj: JObject, samples: JFloatArray,
) -> JInt {
    let mut status = -2;
    with_float_array_mut(env, samples, |pcm| status = crate::output::android::submit(pcm));
    status
}

#[cfg(target_os = "android")]
#[no_mangle]
pub extern "C" fn Java_studio_shyntax_soundcraft_nativeengine_RustAudioBridge_nativeCloseOutput(
    _env: JniEnv, _obj: JObject,
) {
    crate::output::android::close();
}
