package studio.shyntax.soundcraft.model

import java.util.UUID
import kotlin.math.pow

enum class TrackType(val label: String) {
    AUDIO("Audio"),
    INSTRUMENT("Instrument"),
    DRUM("Drums")
}

enum class SynthPreset(val label: String) {
    MINISYNTH("MiniSynth"),
    SUPERSAW("SuperSaw"),
    THREE_X_OSC("3xOsc"),
    SUB_BASS("808 Sub"),
    WARM_PAD("Warm Pad"),
    PLUCK("Pluck"),
    FM_BELL("FM Keys"),
    ANALOG_BRASS("Brass"),
    LUSH_STRINGS("Strings"),
    RETRO_SQUARE("Retro Lead")
}

enum class EffectType(val label: String) {
    EQ_3BAND("Param EQ"),
    FILTER("Multi Filter"),
    SATURATOR("Distortion"),
    CHORUS("Chorus"),
    COMPRESSOR("Compressor"),
    DELAY("Tape Delay"),
    REVERB("Reverb"),
    FLANGER("Flanger"),
    PHASER("Phaser"),
    TREMOLO("Tremolo"),
    SPREADER("Spreader")
}

enum class EditMode(val label: String) {
    GRID("Snap"),
    SLIP("Free"),
    SHUFFLE("Shuffle")
}

enum class EditTool(val label: String) {
    SMART("Select"),
    DRAW("Draw"),
    SPLIT("Slice"),
    ERASE("Delete")
}

enum class WorkspaceTab(val label: String) {
    EDIT("Arrange"),
    SHAPE("Shape"),
    DRUMS("Step Seq"),
    PIANO("Piano Roll"),
    MIX("Mixer"),
    LIBRARY("Samples")
}

enum class DrumPadInfo(val index: Int, val nameLabel: String, val shortLabel: String, val colorHex: Long) {
    KICK(0, "Kick", "KCK", 0xFFEB92BF),
    SNARE(1, "Snare", "SNR", 0xFFC0A6FF),
    CLAP(2, "Clap", "CLP", 0xFFEC4899),
    CLOSED_HAT(3, "Closed Hat", "CHH", 0xFF38BDF8),
    OPEN_HAT(4, "Open Hat", "OHH", 0xFF22D3EE),
    LOW_TOM(5, "Low Tom", "LTM", 0xFFA78BFA),
    HIGH_TOM(6, "High Tom", "HTM", 0xFF818CF8),
    CRASH(7, "Crash", "CRS", 0xFF74E6D1)
}

data class PluginParamSpec(
    val key: String,
    val label: String,
    val min: Float,
    val max: Float,
    val defaultValue: Float,
    val unit: String
)

fun effectParamSpecs(type: EffectType): List<PluginParamSpec> = when (type) {
    EffectType.EQ_3BAND -> listOf(
        PluginParamSpec("low", "Low", -12f, 12f, 0f, "dB"),
        PluginParamSpec("mid", "Mid", -12f, 12f, 0f, "dB"),
        PluginParamSpec("high", "High", -12f, 12f, 0f, "dB")
    )
    EffectType.FILTER -> listOf(
        PluginParamSpec("cutoff", "Cutoff", 120f, 12000f, 2400f, "Hz"),
        PluginParamSpec("resonance", "Reso", 0f, 0.85f, 0.25f, ""),
        PluginParamSpec("mode", "Mode (LP/BP/HP)", 0f, 2f, 0f, "")
    )
    EffectType.SATURATOR -> listOf(
        PluginParamSpec("drive", "Drive", 0f, 100f, 30f, "%"),
        PluginParamSpec("tone", "Tone", 0f, 100f, 25f, "%"),
        PluginParamSpec("mix", "Mix", 0f, 100f, 50f, "%")
    )
    EffectType.FLANGER, EffectType.PHASER, EffectType.TREMOLO -> listOf(
        PluginParamSpec("rate", "Rate", 0.05f, 16f, if (type == EffectType.TREMOLO) 5f else 0.4f, "Hz"),
        PluginParamSpec("depth", "Depth", 0f, 100f, 75f, "%"),
        PluginParamSpec("mix", "Mix", 0f, 100f, if (type == EffectType.TREMOLO) 100f else 50f, "%")
    )
    EffectType.SPREADER -> listOf(
        PluginParamSpec("delay", "Delay", 1f, 30f, 12f, "ms"),
        PluginParamSpec("width", "Width", 0f, 100f, 55f, "%"),
        PluginParamSpec("mix", "Mix", 0f, 100f, 65f, "%")
    )
    EffectType.CHORUS -> listOf(
        PluginParamSpec("rate", "Rate", 0.2f, 6.0f, 1.4f, "Hz"),
        PluginParamSpec("depth", "Depth", 0f, 100f, 45f, "%"),
        PluginParamSpec("mix", "Mix", 0f, 100f, 35f, "%")
    )
    EffectType.COMPRESSOR -> listOf(
        PluginParamSpec("threshold", "Thresh", -36f, 0f, -14f, "dB"),
        PluginParamSpec("ratio", "Ratio", 1f, 16f, 4f, ":1"),
        PluginParamSpec("makeup", "Gain", 0f, 18f, 3f, "dB")
    )
    EffectType.DELAY -> listOf(
        PluginParamSpec("time", "Time", 60f, 750f, 333f, "ms"),
        PluginParamSpec("feedback", "Fdbk", 0f, 85f, 35f, "%"),
        PluginParamSpec("mix", "Mix", 0f, 100f, 25f, "%")
    )
    EffectType.REVERB -> listOf(
        PluginParamSpec("size", "Room", 10f, 100f, 55f, "%"),
        PluginParamSpec("damping", "Damp", 0f, 100f, 40f, "%"),
        PluginParamSpec("mix", "Mix", 0f, 100f, 28f, "%")
    )
}

data class PluginInsert(
    val id: String = UUID.randomUUID().toString(),
    val type: EffectType,
    val bypassed: Boolean = false,
    val params: Map<String, Float> = effectParamSpecs(type).associate { it.key to it.defaultValue }
)

data class MidiNote(
    val id: String = UUID.randomUUID().toString(),
    val pitch: Int,
    val startBeat: Float,
    val durationBeats: Float,
    val velocity: Int = 100
)

/**
 * 8 drum rows x 16 steps stored as a flat Boolean list (row * 16 + step) for easy immutability.
 */
data class DrumPattern(
    val steps: List<Boolean> = List(8 * 16) { false }
) {
    fun isActive(row: Int, step: Int): Boolean {
        if (row !in 0..7 || step !in 0..15) return false
        return steps[row * 16 + step]
    }

    fun toggle(row: Int, step: Int): DrumPattern {
        if (row !in 0..7 || step !in 0..15) return this
        val copy = steps.toMutableList()
        val idx = row * 16 + step
        copy[idx] = !copy[idx]
        return DrumPattern(copy)
    }

    fun withStep(row: Int, step: Int, active: Boolean): DrumPattern {
        if (row !in 0..7 || step !in 0..15) return this
        val copy = steps.toMutableList()
        copy[row * 16 + step] = active
        return DrumPattern(copy)
    }

    companion object {
        fun empty(): DrumPattern = DrumPattern()
        fun fromRows(rows: Map<Int, List<Int>>): DrumPattern {
            val copy = MutableList(8 * 16) { false }
            rows.forEach { (row, activeSteps) ->
                if (row in 0..7) {
                    activeSteps.forEach { s ->
                        if (s in 0..15) copy[row * 16 + s] = true
                    }
                }
            }
            return DrumPattern(copy)
        }
    }
}

data class Clip(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val startBeat: Float,
    val lengthBeats: Float,
    val colorHex: Long,
    val notes: List<MidiNote> = emptyList(),
    val drumPattern: DrumPattern? = null,
    val audioFilePath: String? = null,
    val sourceOffset: Float = 0f,
    val levelCurve: List<Knot> = emptyList(),
    val panCurve: List<Knot> = emptyList(),
    val waveformPeaks: List<Float> = emptyList(),
    val gainDb: Float = 0f,
    val muted: Boolean = false
)

data class Track(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: TrackType,
    val colorHex: Long,
    val volumeDb: Float = 0f,
    val pan: Float = 0f,
    val muted: Boolean = false,
    val solo: Boolean = false,
    val recordEnabled: Boolean = false,
    val synthPreset: SynthPreset = SynthPreset.MINISYNTH,
    val synthCutoff: Float = 0.62f,
    val synthResonance: Float = 0.22f,
    val synthAttack: Float = 0.01f,
    val synthRelease: Float = 0.24f,
    val synthDetune: Float = 0.30f,
    val sendReverb: Float = 0.15f,
    val inserts: List<PluginInsert> = emptyList(),
    val clips: List<Clip> = emptyList()
)

data class Marker(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val beat: Float,
    val colorHex: Long = 0xFF74E6D1
)

data class Session(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Untitled Song",
    val bpm: Float = 124f,
    val timeSigNumerator: Int = 4,
    val timeSigDenominator: Int = 4,
    val loopEnabled: Boolean = true,
    val loopStartBeat: Float = 0f,
    val loopEndBeat: Float = 16f,
    val metronomeEnabled: Boolean = false,
    val swing: Float = 0f,
    val masterVolumeDb: Float = -1f,
    val masterMuted: Boolean = false,
    val sampleRate: Int = 44100,
    val lengthBeats: Float = 32f,
    val tracks: List<Track> = emptyList(),
    val markers: List<Marker> = emptyList()
)

object TrackPalette {
    val colors: List<Long> = listOf(
        0xFF2DD4BF, // FL Mint / Teal
        0xFFEB92BF, // Rose (Drums)
        0xFFC0A6FF, // Lavender / Amber (Lead)
        0xFF8B5CF6, // FL Violet (Bass)
        0xFF38BDF8, // FL Sky Cyan (Audio)
        0xFF74E6D1, // FL Emerald (Loops)
        0xFFEC4899, // FL Rose
        0xFF60A5FA  // FL Blue
    )
}

fun dbToLinear(db: Float): Float = if (db <= -59.5f) 0f else 10f.pow(db / 20f)

fun linearToDb(linear: Float): Float {
    if (linear <= 0.0001f) return -60f
    return (20f * kotlin.math.log10(linear)).coerceIn(-60f, 12f)
}

fun midiToFreq(midi: Int): Float = (440.0 * 2.0.pow((midi - 69) / 12.0)).toFloat()

private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

fun midiNoteName(midi: Int): String {
    val octave = (midi / 12) - 1
    return "${NOTE_NAMES[midi % 12]}$octave"
}

fun isBlackKey(midi: Int): Boolean {
    val mod = midi % 12
    return mod == 1 || mod == 3 || mod == 6 || mod == 8 || mod == 10
}

fun formatBarsBeats(beat: Float, beatsPerBar: Int = 4): String {
    val safeBeat = beat.coerceAtLeast(0f)
    val bar = (safeBeat / beatsPerBar).toInt() + 1
    val beatInBar = (safeBeat % beatsPerBar).toInt() + 1
    val ticks = (((safeBeat % 1f) * 960f).toInt()).coerceIn(0, 959)
    return "%02d|%d|%03d".format(bar, beatInBar, ticks)
}

fun formatMinSecs(beat: Float, bpm: Float): String {
    val seconds = (beat.coerceAtLeast(0f) / bpm.coerceAtLeast(1f)) * 60f
    val mins = (seconds / 60f).toInt()
    val secs = (seconds % 60f).toInt()
    val hundredths = ((seconds % 1f) * 100f).toInt()
    return "%02d:%02d.%02d".format(mins, secs, hundredths)
}

object DemoSessionFactory {
    fun create(): Session {
        val grooveA = DrumPattern.fromRows(
            mapOf(
                DrumPadInfo.KICK.index to listOf(0, 6, 8, 14),
                DrumPadInfo.SNARE.index to listOf(4, 12),
                DrumPadInfo.CLAP.index to listOf(12),
                DrumPadInfo.CLOSED_HAT.index to listOf(0, 2, 4, 6, 8, 10, 12, 14),
                DrumPadInfo.OPEN_HAT.index to listOf(10)
            )
        )
        val grooveB = DrumPattern.fromRows(
            mapOf(
                DrumPadInfo.KICK.index to listOf(0, 3, 6, 8, 11, 14),
                DrumPadInfo.SNARE.index to listOf(4, 12, 15),
                DrumPadInfo.CLAP.index to listOf(4, 12),
                DrumPadInfo.CLOSED_HAT.index to listOf(0, 1, 2, 4, 6, 7, 8, 9, 10, 12, 14),
                DrumPadInfo.OPEN_HAT.index to listOf(14),
                DrumPadInfo.LOW_TOM.index to listOf(13),
                DrumPadInfo.CRASH.index to listOf(0)
            )
        )

        val drumTrack = Track(
            id = "track-drums",
            name = "Drums",
            type = TrackType.DRUM,
            colorHex = TrackPalette.colors[1],
            volumeDb = -2.0f,
            sendReverb = 0.14f,
            inserts = listOf(
                PluginInsert(
                    type = EffectType.COMPRESSOR,
                    params = mapOf("threshold" to -12f, "ratio" to 3.5f, "makeup" to 2.5f)
                )
            ),
            clips = listOf(
                Clip(
                    id = "clip-drum-1",
                    name = "Beat A",
                    startBeat = 0f,
                    lengthBeats = 8f,
                    colorHex = TrackPalette.colors[1],
                    drumPattern = grooveA
                ),
                Clip(
                    id = "clip-drum-2",
                    name = "Beat B (Fill)",
                    startBeat = 8f,
                    lengthBeats = 8f,
                    colorHex = TrackPalette.colors[1],
                    drumPattern = grooveB
                ),
                Clip(
                    id = "clip-drum-3",
                    name = "Beat A",
                    startBeat = 16f,
                    lengthBeats = 8f,
                    colorHex = TrackPalette.colors[1],
                    drumPattern = grooveA
                )
            )
        )

        val bassNotes = listOf(
            // Bar 1-2: A minor -> F
            MidiNote(pitch = 45, startBeat = 0f, durationBeats = 1.5f, velocity = 112),
            MidiNote(pitch = 45, startBeat = 1.75f, durationBeats = 0.75f, velocity = 95),
            MidiNote(pitch = 48, startBeat = 3f, durationBeats = 0.75f, velocity = 100),
            MidiNote(pitch = 41, startBeat = 4f, durationBeats = 1.5f, velocity = 112),
            MidiNote(pitch = 41, startBeat = 5.75f, durationBeats = 0.75f, velocity = 92),
            MidiNote(pitch = 43, startBeat = 7f, durationBeats = 0.75f, velocity = 102),
            // Bar 3-4: C -> G
            MidiNote(pitch = 48, startBeat = 8f, durationBeats = 1.5f, velocity = 110),
            MidiNote(pitch = 48, startBeat = 9.75f, durationBeats = 0.75f, velocity = 95),
            MidiNote(pitch = 47, startBeat = 11f, durationBeats = 0.75f, velocity = 98),
            MidiNote(pitch = 43, startBeat = 12f, durationBeats = 1.5f, velocity = 112),
            MidiNote(pitch = 43, startBeat = 13.75f, durationBeats = 0.75f, velocity = 96),
            MidiNote(pitch = 45, startBeat = 15f, durationBeats = 0.75f, velocity = 104)
        )

        val bassTrack = Track(
            id = "track-bass",
            name = "Sub Bass",
            type = TrackType.INSTRUMENT,
            colorHex = TrackPalette.colors[3],
            volumeDb = -3.5f,
            synthPreset = SynthPreset.SUB_BASS,
            sendReverb = 0.0f,
            inserts = listOf(
                PluginInsert(
                    type = EffectType.SATURATOR,
                    params = mapOf("drive" to 22f, "mix" to 35f)
                )
            ),
            clips = listOf(
                Clip(
                    id = "clip-bass-1",
                    name = "Bassline",
                    startBeat = 0f,
                    lengthBeats = 16f,
                    colorHex = TrackPalette.colors[3],
                    notes = bassNotes
                )
            )
        )

        val padNotes = listOf(
            // Am7
            MidiNote(pitch = 57, startBeat = 0f, durationBeats = 3.8f, velocity = 78),
            MidiNote(pitch = 60, startBeat = 0f, durationBeats = 3.8f, velocity = 72),
            MidiNote(pitch = 64, startBeat = 0f, durationBeats = 3.8f, velocity = 74),
            MidiNote(pitch = 67, startBeat = 0f, durationBeats = 3.8f, velocity = 68),
            // Fmaj7
            MidiNote(pitch = 53, startBeat = 4f, durationBeats = 3.8f, velocity = 78),
            MidiNote(pitch = 57, startBeat = 4f, durationBeats = 3.8f, velocity = 72),
            MidiNote(pitch = 60, startBeat = 4f, durationBeats = 3.8f, velocity = 74),
            MidiNote(pitch = 64, startBeat = 4f, durationBeats = 3.8f, velocity = 68),
            // Cmaj7
            MidiNote(pitch = 60, startBeat = 8f, durationBeats = 3.8f, velocity = 78),
            MidiNote(pitch = 64, startBeat = 8f, durationBeats = 3.8f, velocity = 74),
            MidiNote(pitch = 67, startBeat = 8f, durationBeats = 3.8f, velocity = 72),
            MidiNote(pitch = 71, startBeat = 8f, durationBeats = 3.8f, velocity = 68),
            // G6
            MidiNote(pitch = 55, startBeat = 12f, durationBeats = 3.8f, velocity = 78),
            MidiNote(pitch = 59, startBeat = 12f, durationBeats = 3.8f, velocity = 74),
            MidiNote(pitch = 62, startBeat = 12f, durationBeats = 3.8f, velocity = 72),
            MidiNote(pitch = 64, startBeat = 12f, durationBeats = 3.8f, velocity = 68)
        )

        val padTrack = Track(
            id = "track-pad",
            name = "Warm Pad",
            type = TrackType.INSTRUMENT,
            colorHex = TrackPalette.colors[0],
            volumeDb = -8.5f,
            pan = -0.15f,
            synthPreset = SynthPreset.WARM_PAD,
            sendReverb = 0.45f,
            inserts = listOf(
                PluginInsert(
                    type = EffectType.EQ_3BAND,
                    params = mapOf("low" to -2f, "mid" to 0f, "high" to 2f)
                ),
                PluginInsert(
                    type = EffectType.REVERB,
                    params = mapOf("size" to 65f, "damping" to 45f, "mix" to 32f)
                )
            ),
            clips = listOf(
                Clip(
                    id = "clip-pad-1",
                    name = "Chords",
                    startBeat = 0f,
                    lengthBeats = 16f,
                    colorHex = TrackPalette.colors[0],
                    notes = padNotes
                )
            )
        )

        val leadNotes = listOf(
            MidiNote(pitch = 72, startBeat = 0f, durationBeats = 0.75f, velocity = 98),
            MidiNote(pitch = 76, startBeat = 1f, durationBeats = 0.75f, velocity = 104),
            MidiNote(pitch = 74, startBeat = 2f, durationBeats = 0.5f, velocity = 92),
            MidiNote(pitch = 72, startBeat = 2.5f, durationBeats = 1.0f, velocity = 95),
            MidiNote(pitch = 69, startBeat = 4f, durationBeats = 1.25f, velocity = 100),
            MidiNote(pitch = 72, startBeat = 5.5f, durationBeats = 0.75f, velocity = 94),
            MidiNote(pitch = 71, startBeat = 6.5f, durationBeats = 1.0f, velocity = 90),
            MidiNote(pitch = 76, startBeat = 8f, durationBeats = 0.75f, velocity = 106),
            MidiNote(pitch = 79, startBeat = 9f, durationBeats = 0.75f, velocity = 112),
            MidiNote(pitch = 76, startBeat = 10f, durationBeats = 0.75f, velocity = 98),
            MidiNote(pitch = 74, startBeat = 11f, durationBeats = 0.75f, velocity = 95),
            MidiNote(pitch = 71, startBeat = 12f, durationBeats = 1.5f, velocity = 102),
            MidiNote(pitch = 74, startBeat = 14f, durationBeats = 0.75f, velocity = 96),
            MidiNote(pitch = 72, startBeat = 15f, durationBeats = 0.75f, velocity = 92)
        )

        val leadTrack = Track(
            id = "track-lead",
            name = "Nightingale Lead",
            type = TrackType.INSTRUMENT,
            colorHex = TrackPalette.colors[2],
            volumeDb = -6.5f,
            pan = 0.18f,
            synthPreset = SynthPreset.PLUCK,
            sendReverb = 0.35f,
            inserts = listOf(
                PluginInsert(
                    type = EffectType.DELAY,
                    params = mapOf("time" to 254f, "feedback" to 38f, "mix" to 26f)
                )
            ),
            clips = listOf(
                Clip(
                    id = "clip-lead-1",
                    name = "Lead Hook",
                    startBeat = 0f,
                    lengthBeats = 16f,
                    colorHex = TrackPalette.colors[2],
                    notes = leadNotes
                )
            )
        )

        val vocalTrack = Track(
            id = "track-audio",
            name = "Vocal / Mic",
            type = TrackType.AUDIO,
            colorHex = TrackPalette.colors[4],
            volumeDb = 0f,
            sendReverb = 0.25f,
            inserts = listOf(
                PluginInsert(
                    type = EffectType.EQ_3BAND,
                    params = mapOf("low" to -3f, "mid" to 1.5f, "high" to 2.5f)
                )
            ),
            clips = emptyList()
        )

        return Session(
            name = "Nightingale Demo",
            bpm = 118f,
            loopEnabled = true,
            loopStartBeat = 0f,
            loopEndBeat = 16f,
            lengthBeats = 24f,
            masterVolumeDb = -1.5f,
            tracks = listOf(drumTrack, bassTrack, padTrack, leadTrack, vocalTrack),
            markers = listOf(
                Marker(name = "Intro", beat = 0f, colorHex = 0xFF2BB6A3),
                Marker(name = "Groove", beat = 8f, colorHex = 0xFFF5A623),
                Marker(name = "Chorus", beat = 16f, colorHex = 0xFFE5484D)
            )
        )
    }

    fun createEmpty(name: String = "New Session"): Session {
        return Session(
            name = name,
            bpm = 120f,
            loopEnabled = true,
            loopStartBeat = 0f,
            loopEndBeat = 16f,
            lengthBeats = 32f,
            tracks = listOf(
                Track(
                    name = "Drums",
                    type = TrackType.DRUM,
                    colorHex = TrackPalette.colors[1],
                    clips = listOf(
                        Clip(
                            name = "Pattern 1",
                            startBeat = 0f,
                            lengthBeats = 8f,
                            colorHex = TrackPalette.colors[1],
                            drumPattern = DrumPattern.empty()
                        )
                    )
                ),
                Track(
                    name = "MiniSynth",
                    type = TrackType.INSTRUMENT,
                    colorHex = TrackPalette.colors[0],
                    synthPreset = SynthPreset.MINISYNTH,
                    clips = listOf(
                        Clip(
                            name = "Pattern 1",
                            startBeat = 0f,
                            lengthBeats = 8f,
                            colorHex = TrackPalette.colors[0]
                        )
                    )
                ),
                Track(
                    name = "Audio Rec",
                    type = TrackType.AUDIO,
                    colorHex = TrackPalette.colors[4]
                )
            ),
            markers = listOf(Marker(name = "Start", beat = 0f))
        )
    }

    fun createLoFiDemo(): Session {
        val lofiBeat = DrumPattern.fromRows(
            mapOf(
                DrumPadInfo.KICK.index to listOf(0, 6, 10),
                DrumPadInfo.SNARE.index to listOf(4, 12),
                DrumPadInfo.CLOSED_HAT.index to listOf(0, 2, 4, 6, 8, 10, 12, 14),
                DrumPadInfo.OPEN_HAT.index to listOf(14)
            )
        )
        val drumTrack = Track(
            id = "lofi-drums",
            name = "Lo-Fi Drums",
            type = TrackType.DRUM,
            colorHex = TrackPalette.colors[1],
            volumeDb = -2.5f,
            sendReverb = 0.2f,
            inserts = PresetLibrary.fxChainPresets.first { it.id == "fx-lofi-tape" }.inserts,
            clips = listOf(
                Clip(id = "lofi-d1", name = "Dusty Beat", startBeat = 0f, lengthBeats = 16f, colorHex = TrackPalette.colors[1], drumPattern = lofiBeat)
            )
        )
        val keysNotes = listOf(
            // Dm9
            MidiNote(pitch = 62, startBeat = 0f, durationBeats = 3.7f, velocity = 76),
            MidiNote(pitch = 65, startBeat = 0f, durationBeats = 3.7f, velocity = 72),
            MidiNote(pitch = 69, startBeat = 0f, durationBeats = 3.7f, velocity = 74),
            MidiNote(pitch = 72, startBeat = 0f, durationBeats = 3.7f, velocity = 68),
            // G13
            MidiNote(pitch = 59, startBeat = 4f, durationBeats = 3.7f, velocity = 76),
            MidiNote(pitch = 65, startBeat = 4f, durationBeats = 3.7f, velocity = 72),
            MidiNote(pitch = 69, startBeat = 4f, durationBeats = 3.7f, velocity = 70),
            MidiNote(pitch = 74, startBeat = 4f, durationBeats = 3.7f, velocity = 68),
            // Cmaj9
            MidiNote(pitch = 60, startBeat = 8f, durationBeats = 3.7f, velocity = 76),
            MidiNote(pitch = 64, startBeat = 8f, durationBeats = 3.7f, velocity = 72),
            MidiNote(pitch = 67, startBeat = 8f, durationBeats = 3.7f, velocity = 70),
            MidiNote(pitch = 71, startBeat = 8f, durationBeats = 3.7f, velocity = 68),
            // A7
            MidiNote(pitch = 57, startBeat = 12f, durationBeats = 3.7f, velocity = 74),
            MidiNote(pitch = 61, startBeat = 12f, durationBeats = 3.7f, velocity = 70),
            MidiNote(pitch = 64, startBeat = 12f, durationBeats = 3.7f, velocity = 72),
            MidiNote(pitch = 67, startBeat = 12f, durationBeats = 3.7f, velocity = 68)
        )
        val keysTrack = Track(
            id = "lofi-keys",
            name = "FM Keys",
            type = TrackType.INSTRUMENT,
            colorHex = TrackPalette.colors[0],
            volumeDb = -5.5f,
            synthPreset = SynthPreset.FM_BELL,
            sendReverb = 0.4f,
            inserts = PresetLibrary.fxChainPresets.first { it.id == "fx-dreamy-space" }.inserts,
            clips = listOf(
                Clip(id = "lofi-k1", name = "Jazz Chords", startBeat = 0f, lengthBeats = 16f, colorHex = TrackPalette.colors[0], notes = keysNotes)
            )
        )
        val bassNotes = listOf(
            MidiNote(pitch = 38, startBeat = 0f, durationBeats = 3.0f, velocity = 96),
            MidiNote(pitch = 43, startBeat = 4f, durationBeats = 3.0f, velocity = 94),
            MidiNote(pitch = 36, startBeat = 8f, durationBeats = 3.0f, velocity = 96),
            MidiNote(pitch = 33, startBeat = 12f, durationBeats = 3.0f, velocity = 92)
        )
        val bassTrack = Track(
            id = "lofi-bass",
            name = "808 Sub",
            type = TrackType.INSTRUMENT,
            colorHex = TrackPalette.colors[3],
            volumeDb = -4.0f,
            synthPreset = SynthPreset.SUB_BASS,
            inserts = PresetLibrary.fxChainPresets.first { it.id == "fx-warm-bass" }.inserts,
            clips = listOf(
                Clip(id = "lofi-b1", name = "Sub Roots", startBeat = 0f, lengthBeats = 16f, colorHex = TrackPalette.colors[3], notes = bassNotes)
            )
        )
        return Session(
            name = "Jakarta Lo-Fi",
            bpm = 85f,
            loopEnabled = true,
            loopStartBeat = 0f,
            loopEndBeat = 16f,
            lengthBeats = 24f,
            masterVolumeDb = -1.5f,
            tracks = listOf(drumTrack, keysTrack, bassTrack),
            markers = listOf(
                Marker(name = "Intro", beat = 0f, colorHex = 0xFF2BB6A3),
                Marker(name = "Chill Loop", beat = 8f, colorHex = 0xFFF5A623)
            )
        )
    }

    fun createHouseDemo(): Session {
        val houseBeat = DrumPattern.fromRows(
            mapOf(
                DrumPadInfo.KICK.index to listOf(0, 4, 8, 12),
                DrumPadInfo.SNARE.index to listOf(4, 12),
                DrumPadInfo.CLAP.index to listOf(4, 12),
                DrumPadInfo.CLOSED_HAT.index to listOf(0, 2, 4, 6, 8, 10, 12, 14),
                DrumPadInfo.OPEN_HAT.index to listOf(2, 6, 10, 14),
                DrumPadInfo.CRASH.index to listOf(0)
            )
        )
        val drumTrack = Track(
            id = "house-drums",
            name = "House Drums",
            type = TrackType.DRUM,
            colorHex = TrackPalette.colors[1],
            volumeDb = -1.5f,
            inserts = PresetLibrary.fxChainPresets.first { it.id == "fx-punchy-drums" }.inserts,
            clips = listOf(
                Clip(id = "house-d1", name = "4-on-the-Floor", startBeat = 0f, lengthBeats = 16f, colorHex = TrackPalette.colors[1], drumPattern = houseBeat)
            )
        )
        val bassNotes = listOf(
            MidiNote(pitch = 45, startBeat = 0.5f, durationBeats = 0.45f, velocity = 112),
            MidiNote(pitch = 45, startBeat = 1.5f, durationBeats = 0.45f, velocity = 104),
            MidiNote(pitch = 48, startBeat = 2.5f, durationBeats = 0.45f, velocity = 110),
            MidiNote(pitch = 45, startBeat = 3.5f, durationBeats = 0.45f, velocity = 108),
            MidiNote(pitch = 41, startBeat = 4.5f, durationBeats = 0.45f, velocity = 112),
            MidiNote(pitch = 41, startBeat = 5.5f, durationBeats = 0.45f, velocity = 104),
            MidiNote(pitch = 43, startBeat = 6.5f, durationBeats = 0.45f, velocity = 110),
            MidiNote(pitch = 43, startBeat = 7.5f, durationBeats = 0.45f, velocity = 108)
        ).let { bar -> bar + bar.map { it.copy(id = java.util.UUID.randomUUID().toString(), startBeat = it.startBeat + 8f) } }
        val bassTrack = Track(
            id = "house-bass",
            name = "Punch Bass",
            type = TrackType.INSTRUMENT,
            colorHex = TrackPalette.colors[3],
            volumeDb = -3.0f,
            synthPreset = SynthPreset.SUB_BASS,
            inserts = PresetLibrary.fxChainPresets.first { it.id == "fx-warm-bass" }.inserts,
            clips = listOf(
                Clip(id = "house-b1", name = "Offbeat Bass", startBeat = 0f, lengthBeats = 16f, colorHex = TrackPalette.colors[3], notes = bassNotes)
            )
        )
        val brassNotes = listOf(
            MidiNote(pitch = 69, startBeat = 0f, durationBeats = 0.7f, velocity = 98),
            MidiNote(pitch = 72, startBeat = 0f, durationBeats = 0.7f, velocity = 94),
            MidiNote(pitch = 76, startBeat = 0f, durationBeats = 0.7f, velocity = 96),
            MidiNote(pitch = 69, startBeat = 1.5f, durationBeats = 0.5f, velocity = 90),
            MidiNote(pitch = 72, startBeat = 1.5f, durationBeats = 0.5f, velocity = 88),
            MidiNote(pitch = 76, startBeat = 1.5f, durationBeats = 0.5f, velocity = 90),
            MidiNote(pitch = 65, startBeat = 4f, durationBeats = 0.7f, velocity = 98),
            MidiNote(pitch = 69, startBeat = 4f, durationBeats = 0.7f, velocity = 94),
            MidiNote(pitch = 72, startBeat = 4f, durationBeats = 0.7f, velocity = 96)
        ).let { bar -> bar + bar.map { it.copy(id = java.util.UUID.randomUUID().toString(), startBeat = it.startBeat + 8f) } }
        val brassTrack = Track(
            id = "house-brass",
            name = "Analog Brass",
            type = TrackType.INSTRUMENT,
            colorHex = TrackPalette.colors[2],
            volumeDb = -6.0f,
            synthPreset = SynthPreset.ANALOG_BRASS,
            sendReverb = 0.35f,
            inserts = PresetLibrary.fxChainPresets.first { it.id == "fx-dreamy-space" }.inserts,
            clips = listOf(
                Clip(id = "house-br1", name = "Stab Chords", startBeat = 0f, lengthBeats = 16f, colorHex = TrackPalette.colors[2], notes = brassNotes)
            )
        )
        return Session(
            name = "Club House 124",
            bpm = 124f,
            loopEnabled = true,
            loopStartBeat = 0f,
            loopEndBeat = 16f,
            lengthBeats = 24f,
            masterVolumeDb = -1.5f,
            tracks = listOf(drumTrack, bassTrack, brassTrack),
            markers = listOf(
                Marker(name = "Build", beat = 0f, colorHex = 0xFFF5A623),
                Marker(name = "Drop", beat = 8f, colorHex = 0xFFE5484D)
            )
        )
    }
}
