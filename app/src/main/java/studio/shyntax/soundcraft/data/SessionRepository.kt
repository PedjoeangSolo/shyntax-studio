package studio.shyntax.soundcraft.data

import studio.shyntax.soundcraft.model.encodeCurve
import studio.shyntax.soundcraft.model.decodeCurve
import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import studio.shyntax.soundcraft.model.Clip
import studio.shyntax.soundcraft.model.DrumPattern
import studio.shyntax.soundcraft.model.EffectType
import studio.shyntax.soundcraft.model.Marker
import studio.shyntax.soundcraft.model.MidiNote
import studio.shyntax.soundcraft.model.PluginInsert
import studio.shyntax.soundcraft.model.Session
import studio.shyntax.soundcraft.model.SynthPreset
import studio.shyntax.soundcraft.model.Track
import studio.shyntax.soundcraft.model.TrackType
import java.io.File
import java.io.FileOutputStream

data class SavedSessionInfo(
    val fileName: String,
    val name: String,
    val bpm: Float,
    val trackCount: Int,
    val modifiedAt: Long
)

class SessionRepository(private val context: Context) {
    val sessionsDir: File get() = File(context.filesDir, "sessions").apply { mkdirs() }
    val recordingsDir: File get() = File(context.filesDir, "recordings").apply { mkdirs() }
    val exportsDir: File get() = File(context.filesDir, "exports").apply { mkdirs() }

    fun saveSession(session: Session): File {
        val safeName = session.name.lowercase()
            .replace(Regex("[^a-z0-9_-]+"), "_")
            .trim('_')
            .ifEmpty { "session" }
        val file = File(sessionsDir, "$safeName.scraft.json")
        file.writeText(encodeSession(session).toString(2))
        return file
    }

    fun listSessions(): List<SavedSessionInfo> {
        return sessionsDir.listFiles { f -> f.name.endsWith(".scraft.json") }
            ?.sortedByDescending { it.lastModified() }
            ?.mapNotNull { file ->
                try {
                    val obj = JSONObject(file.readText())
                    SavedSessionInfo(
                        fileName = file.name,
                        name = obj.optString("name", file.nameWithoutExtension),
                        bpm = obj.optDouble("bpm", 120.0).toFloat(),
                        trackCount = obj.optJSONArray("tracks")?.length() ?: 0,
                        modifiedAt = file.lastModified()
                    )
                } catch (_: Exception) {
                    null
                }
            } ?: emptyList()
    }

    fun loadSession(fileName: String): Session? {
        val file = File(sessionsDir, fileName)
        if (!file.exists()) return null
        return try {
            decodeSession(JSONObject(file.readText()))
        } catch (_: Exception) {
            null
        }
    }

    fun deleteSession(fileName: String) {
        File(sessionsDir, fileName).delete()
    }

    fun importAudioFromUri(uri: Uri, targetName: String): File? {
        return try {
            val clean = targetName.replace(Regex("[^a-zA-Z0-9._-]+"), "_")
            val dest = File(recordingsDir, "import_${System.currentTimeMillis()}_$clean.wav")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            } ?: return null
            dest
        } catch (_: Exception) {
            null
        }
    }

    fun newRecordingFile(trackName: String): File {
        val clean = trackName.lowercase().replace(Regex("[^a-z0-9]+"), "_").ifEmpty { "audio" }
        return File(recordingsDir, "${clean}_${System.currentTimeMillis()}.wav")
    }

    fun newExportFile(sessionName: String): File {
        val clean = sessionName.lowercase().replace(Regex("[^a-z0-9_-]+"), "_").ifEmpty { "mix" }
        return File(exportsDir, "${clean}_bounce.wav")
    }

    private fun encodeSession(s: Session): JSONObject {
        return JSONObject().apply {
            put("id", s.id)
            put("name", s.name)
            put("bpm", s.bpm.toDouble())
            put("timeSigNumerator", s.timeSigNumerator)
            put("timeSigDenominator", s.timeSigDenominator)
            put("loopEnabled", s.loopEnabled)
            put("loopStartBeat", s.loopStartBeat.toDouble())
            put("loopEndBeat", s.loopEndBeat.toDouble())
            put("metronomeEnabled", s.metronomeEnabled)
            put("swing", s.swing.toDouble())
            put("masterVolumeDb", s.masterVolumeDb.toDouble())
            put("masterMuted", s.masterMuted)
            put("sampleRate", s.sampleRate)
            put("lengthBeats", s.lengthBeats.toDouble())
            put("markers", JSONArray().apply {
                s.markers.forEach { m ->
                    put(JSONObject().apply {
                        put("id", m.id)
                        put("name", m.name)
                        put("beat", m.beat.toDouble())
                        put("colorHex", m.colorHex)
                    })
                }
            })
            put("tracks", JSONArray().apply {
                s.tracks.forEach { t ->
                    put(JSONObject().apply {
                        put("id", t.id)
                        put("name", t.name)
                        put("type", t.type.name)
                        put("colorHex", t.colorHex)
                        put("volumeDb", t.volumeDb.toDouble())
                        put("pan", t.pan.toDouble())
                        put("muted", t.muted)
                        put("solo", t.solo)
                        put("synthPreset", t.synthPreset.name)
                        put("synthCutoff", t.synthCutoff.toDouble())
                        put("synthResonance", t.synthResonance.toDouble())
                        put("synthAttack", t.synthAttack.toDouble())
                        put("synthRelease", t.synthRelease.toDouble())
                        put("synthDetune", t.synthDetune.toDouble())
                        put("sendReverb", t.sendReverb.toDouble())
                        put("inserts", JSONArray().apply {
                            t.inserts.forEach { ins ->
                                put(JSONObject().apply {
                                    put("id", ins.id)
                                    put("type", ins.type.name)
                                    put("bypassed", ins.bypassed)
                                    put("params", JSONObject().apply {
                                        ins.params.forEach { (k, v) -> put(k, v.toDouble()) }
                                    })
                                })
                            }
                        })
                        put("clips", JSONArray().apply {
                            t.clips.forEach { c ->
                                put(JSONObject().apply {
                                    put("id", c.id)
                                    put("name", c.name)
                                    put("startBeat", c.startBeat.toDouble())
                                    put("lengthBeats", c.lengthBeats.toDouble())
                                    put("colorHex", c.colorHex)
                                    put("sourceOffset", c.sourceOffset.toDouble())
                                    put("levelCurve", c.levelCurve.encodeCurve())
                                    put("panCurve", c.panCurve.encodeCurve())
                                    put("gainDb", c.gainDb.toDouble())
                                    put("muted", c.muted)
                                    c.audioFilePath?.let { put("audioFilePath", it) }
                                    put("waveformPeaks", JSONArray().apply {
                                        c.waveformPeaks.forEach { put(it.toDouble()) }
                                    })
                                    put("notes", JSONArray().apply {
                                        c.notes.forEach { n ->
                                            put(JSONObject().apply {
                                                put("id", n.id)
                                                put("pitch", n.pitch)
                                                put("startBeat", n.startBeat.toDouble())
                                                put("durationBeats", n.durationBeats.toDouble())
                                                put("velocity", n.velocity)
                                            })
                                        }
                                    })
                                    c.drumPattern?.let { dp ->
                                        put("drumPattern", JSONArray().apply {
                                            dp.steps.forEach { put(it) }
                                        })
                                    }
                                })
                            }
                        })
                    })
                }
            })
        }
    }

    private fun decodeSession(o: JSONObject): Session {
        val markers = mutableListOf<Marker>()
        o.optJSONArray("markers")?.let { arr ->
            for (i in 0 until arr.length()) {
                val m = arr.getJSONObject(i)
                markers.add(
                    Marker(
                        id = m.optString("id"),
                        name = m.optString("name", "Marker"),
                        beat = m.optDouble("beat", 0.0).toFloat(),
                        colorHex = m.optLong("colorHex", 0xFF2BB6A3)
                    )
                )
            }
        }

        val tracks = mutableListOf<Track>()
        o.optJSONArray("tracks")?.let { arr ->
            for (i in 0 until arr.length()) {
                val t = arr.getJSONObject(i)
                val inserts = mutableListOf<PluginInsert>()
                t.optJSONArray("inserts")?.let { iArr ->
                    for (j in 0 until iArr.length()) {
                        val ins = iArr.getJSONObject(j)
                        val type = runCatching { EffectType.valueOf(ins.optString("type")) }.getOrNull() ?: continue
                        val params = mutableMapOf<String, Float>()
                        ins.optJSONObject("params")?.let { po ->
                            po.keys().forEach { k -> params[k] = po.optDouble(k, 0.0).toFloat() }
                        }
                        inserts.add(
                            PluginInsert(
                                id = ins.optString("id"),
                                type = type,
                                bypassed = ins.optBoolean("bypassed", false),
                                params = params
                            )
                        )
                    }
                }

                val clips = mutableListOf<Clip>()
                t.optJSONArray("clips")?.let { cArr ->
                    for (j in 0 until cArr.length()) {
                        val c = cArr.getJSONObject(j)
                        val notes = mutableListOf<MidiNote>()
                        c.optJSONArray("notes")?.let { nArr ->
                            for (k in 0 until nArr.length()) {
                                val n = nArr.getJSONObject(k)
                                notes.add(
                                    MidiNote(
                                        id = n.optString("id"),
                                        pitch = n.optInt("pitch", 60),
                                        startBeat = n.optDouble("startBeat", 0.0).toFloat(),
                                        durationBeats = n.optDouble("durationBeats", 0.5).toFloat(),
                                        velocity = n.optInt("velocity", 100)
                                    )
                                )
                            }
                        }
                        val drumPattern = c.optJSONArray("drumPattern")?.let { dArr ->
                            DrumPattern(List(dArr.length()) { idx -> dArr.optBoolean(idx, false) })
                        }
                        val peaks = mutableListOf<Float>()
                        c.optJSONArray("waveformPeaks")?.let { pArr ->
                            for (k in 0 until pArr.length()) peaks.add(pArr.optDouble(k, 0.0).toFloat())
                        }
                        clips.add(
                            Clip(
                                id = c.optString("id"),
                                name = c.optString("name", "Clip"),
                                startBeat = c.optDouble("startBeat", 0.0).toFloat(),
                                lengthBeats = c.optDouble("lengthBeats", 4.0).toFloat(),
                                colorHex = c.optLong("colorHex", 0xFF2BB6A3),
                                notes = notes,
                                drumPattern = drumPattern,
                                audioFilePath = if (c.has("audioFilePath")) c.optString("audioFilePath") else null,
                                waveformPeaks = peaks,
                                sourceOffset = c.optDouble("sourceOffset", 0.0).toFloat().coerceAtLeast(0f),
                                levelCurve = decodeCurve(c.optString("levelCurve", "")),
                                panCurve = decodeCurve(c.optString("panCurve", "")),
                                gainDb = c.optDouble("gainDb", 0.0).toFloat(),
                                muted = c.optBoolean("muted", false)
                            )
                        )
                    }
                }

                tracks.add(
                    Track(
                        id = t.optString("id"),
                        name = t.optString("name", "Track"),
                        type = runCatching { TrackType.valueOf(t.optString("type")) }.getOrDefault(TrackType.INSTRUMENT),
                        colorHex = t.optLong("colorHex", 0xFF2BB6A3),
                        volumeDb = t.optDouble("volumeDb", 0.0).toFloat(),
                        pan = t.optDouble("pan", 0.0).toFloat(),
                        muted = t.optBoolean("muted", false),
                        solo = t.optBoolean("solo", false),
                        synthPreset = runCatching { SynthPreset.valueOf(t.optString("synthPreset")) }.getOrDefault(SynthPreset.MINISYNTH),
                        synthCutoff = t.optDouble("synthCutoff", 0.62).toFloat(),
                        synthResonance = t.optDouble("synthResonance", 0.22).toFloat(),
                        synthAttack = t.optDouble("synthAttack", 0.01).toFloat(),
                        synthRelease = t.optDouble("synthRelease", 0.24).toFloat(),
                        synthDetune = t.optDouble("synthDetune", 0.30).toFloat(),
                        sendReverb = t.optDouble("sendReverb", 0.15).toFloat(),
                        inserts = inserts,
                        clips = clips
                    )
                )
            }
        }

        return Session(
            id = o.optString("id"),
            name = o.optString("name", "Untitled"),
            bpm = o.optDouble("bpm", 120.0).toFloat(),
            timeSigNumerator = o.optInt("timeSigNumerator", 4),
            timeSigDenominator = o.optInt("timeSigDenominator", 4),
            loopEnabled = o.optBoolean("loopEnabled", true),
            loopStartBeat = o.optDouble("loopStartBeat", 0.0).toFloat(),
            loopEndBeat = o.optDouble("loopEndBeat", 16.0).toFloat(),
            metronomeEnabled = o.optBoolean("metronomeEnabled", false),
            swing = o.optDouble("swing", 0.0).toFloat(),
            masterVolumeDb = o.optDouble("masterVolumeDb", -1.0).toFloat(),
            masterMuted = o.optBoolean("masterMuted", false),
            sampleRate = o.optInt("sampleRate", 44100),
            lengthBeats = o.optDouble("lengthBeats", 32.0).toFloat(),
            tracks = tracks,
            markers = markers
        )
    }
}
