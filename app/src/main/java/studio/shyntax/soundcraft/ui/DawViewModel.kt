package studio.shyntax.soundcraft.ui

import studio.shyntax.soundcraft.model.region
import studio.shyntax.soundcraft.model.slice
import studio.shyntax.soundcraft.nativeengine.RustAudioBridge
import android.app.Application
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import studio.shyntax.soundcraft.audio.AudioEngine
import studio.shyntax.soundcraft.audio.BounceReport
import studio.shyntax.soundcraft.audio.MediaAudioDecoder
import studio.shyntax.soundcraft.audio.MeterSnapshot
import studio.shyntax.soundcraft.audio.WavUtils
import studio.shyntax.soundcraft.data.AudioLibraryItem
import studio.shyntax.soundcraft.data.AudioLibraryRepository
import studio.shyntax.soundcraft.data.SavedSessionInfo
import studio.shyntax.soundcraft.data.SessionRepository
import studio.shyntax.soundcraft.model.Clip
import studio.shyntax.soundcraft.model.DemoSessionFactory
import studio.shyntax.soundcraft.model.DrumPadInfo
import studio.shyntax.soundcraft.model.DrumPattern
import studio.shyntax.soundcraft.model.EditMode
import studio.shyntax.soundcraft.model.EditTool
import studio.shyntax.soundcraft.model.EffectType
import studio.shyntax.soundcraft.model.FxChainPreset
import studio.shyntax.soundcraft.model.Marker
import studio.shyntax.soundcraft.model.MidiNote
import studio.shyntax.soundcraft.model.PluginInsert
import studio.shyntax.soundcraft.model.Session
import studio.shyntax.soundcraft.model.SynthPreset
import studio.shyntax.soundcraft.model.Track
import studio.shyntax.soundcraft.model.TrackPalette
import studio.shyntax.soundcraft.model.TrackType
import studio.shyntax.soundcraft.model.WorkspaceTab
import kotlin.math.floor

data class DawUiState(
    val session: Session = DemoSessionFactory.create(),
    val activeTab: WorkspaceTab = WorkspaceTab.EDIT,
    val selectedTrackId: String? = "track-lead",
    val selectedClipId: String? = "clip-lead-1",
    val isPlaying: Boolean = false,
    val isRecording: Boolean = false,
    val editMode: EditMode = EditMode.GRID,
    val editTool: EditTool = EditTool.SMART,
    val pixelsPerBeat: Float = 30f,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val showNewTrackDialog: Boolean = false,
    val showSessionDialog: Boolean = false,
    val showBounceDialog: Boolean = false,
    val showTempoDialog: Boolean = false,
    val showRackDrawer: Boolean = false,
    val showKeysDock: Boolean = false,
    val savedSessions: List<SavedSessionInfo> = emptyList(),
    val libraryItems: List<AudioLibraryItem> = emptyList(),
    val stretching: Boolean = false,
    val isBouncing: Boolean = false,
    val bounceReport: BounceReport? = null,
    val statusMessage: String? = null,
    val statusSeq: Long = 0L
)

class DawViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = SessionRepository(application)
    private val libraryRepo = AudioLibraryRepository(application)
    private val nativeAudioParams: Pair<Int, Int> = run {
        val am = application.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val sr = am?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()?.coerceIn(22050, 96000) ?: 44100
        val fpb = am?.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull()?.coerceIn(128, 512) ?: 256
        sr to fpb
    }
    val audioEngine = AudioEngine(
        sampleRate = nativeAudioParams.first,
        preferredFramesPerBuffer = nativeAudioParams.second
    )

    private val undoStack = ArrayDeque<Session>()
    private val redoStack = ArrayDeque<Session>()
    private val maxUndoSteps = 40

    private val initialSession = DemoSessionFactory.create()
    private val _uiState = MutableStateFlow(
        DawUiState(
            session = initialSession,
            selectedTrackId = initialSession.tracks.firstOrNull { it.type == TrackType.INSTRUMENT }?.id
                ?: initialSession.tracks.firstOrNull()?.id,
            selectedClipId = initialSession.tracks.firstOrNull { it.type == TrackType.INSTRUMENT }?.clips?.firstOrNull()?.id
        )
    )
    val uiState: StateFlow<DawUiState> = _uiState.asStateFlow()
    val meters: StateFlow<MeterSnapshot> = audioEngine.meters

    init {
        audioEngine.updateSession(initialSession)
        audioEngine.start()
        refreshSavedSessions()
        val catalog = libraryRepo.loadCatalog()
        _uiState.update { it.copy(libraryItems = catalog) }
        attachDemoBuiltInSample(demoId = "nightingale", catalog = catalog)
    }

    /**
     * Suspends audio hardware, pauses playback, and finalizes any active recording on background.
     */
    fun onAppBackground() {
        if (_uiState.value.isRecording) {
            stopRecordingAsync()
        }
        audioEngine.suspendAudio()
        if (_uiState.value.isPlaying || _uiState.value.isRecording) {
            _uiState.update { it.copy(isPlaying = false, isRecording = false) }
        }
    }

    fun onAppForeground() {
        audioEngine.resumeAudio()
    }

    override fun onCleared() {
        super.onCleared()
        audioEngine.stop()
    }

    private fun commitSession(newSession: Session, recordUndo: Boolean = true) {
        val prev = _uiState.value.session
        if (recordUndo && prev != newSession) {
            undoStack.addLast(prev)
            if (undoStack.size > maxUndoSteps) undoStack.removeFirst()
            redoStack.clear()
        }
        audioEngine.updateSession(newSession)
        _uiState.update {
            it.copy(
                session = newSession,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_uiState.value.session)
        audioEngine.updateSession(prev)
        _uiState.update {
            it.copy(
                session = prev,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                statusMessage = "Undo"
            )
        }
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_uiState.value.session)
        audioEngine.updateSession(next)
        _uiState.update {
            it.copy(
                session = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                statusMessage = "Redo"
            )
        }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun showStatus(msg: String) {
        _uiState.update { it.copy(statusMessage = msg, statusSeq = it.statusSeq + 1L) }
    }

    // Navigation & Tools
    fun selectTab(tab: WorkspaceTab) = _uiState.update {
        if (tab == WorkspaceTab.SHAPE) it.copy(activeTab = tab, showRackDrawer = false, showKeysDock = false)
        else it.copy(activeTab = tab)
    }
    fun selectEditMode(mode: EditMode) = _uiState.update { it.copy(editMode = mode) }
    fun selectEditTool(tool: EditTool) = _uiState.update { it.copy(editTool = tool) }
    fun zoomTimeline(factor: Float) = _uiState.update {
        it.copy(pixelsPerBeat = (it.pixelsPerBeat * factor).coerceIn(28f, 128f))
    }

    fun selectTrack(trackId: String) {
        val track = _uiState.value.session.tracks.firstOrNull { it.id == trackId }
        _uiState.update {
            it.copy(
                selectedTrackId = trackId,
                selectedClipId = track?.clips?.firstOrNull()?.id
            )
        }
    }

    fun selectClip(trackId: String, clipId: String) {
        _uiState.update { it.copy(selectedTrackId = trackId, selectedClipId = clipId) }
    }

    // Transport
    fun togglePlay() {
        if (_uiState.value.isPlaying) {
            if (_uiState.value.isRecording) stopRecordingAsync()
            audioEngine.pause()
            _uiState.update { it.copy(isPlaying = false, isRecording = false) }
        } else {
            audioEngine.play()
            _uiState.update { it.copy(isPlaying = true) }
        }
    }

    fun stopAndReturnToZero() {
        if (_uiState.value.isRecording) stopRecordingAsync()
        audioEngine.pause()
        audioEngine.seekTo(0f)
        _uiState.update { it.copy(isPlaying = false, isRecording = false) }
    }

    fun seekToBeat(beat: Float) {
        val snapped = if (_uiState.value.editMode == EditMode.GRID) {
            floor(beat.coerceAtLeast(0f) * 2f) / 2f
        } else {
            beat.coerceAtLeast(0f)
        }
        audioEngine.seekTo(snapped)
    }

    fun setLoopRange(start: Float, end: Float) {
        if (start < 0f || end <= start) return
        val session = _uiState.value.session
        commitSession(session.copy(loopEnabled = true, loopStartBeat = start, loopEndBeat = end))
        audioEngine.seekTo(start)
    }

    fun toggleLoop() {
        val s = _uiState.value.session
        commitSession(s.copy(loopEnabled = !s.loopEnabled), recordUndo = false)
    }

    fun toggleMetronome() {
        val s = _uiState.value.session
        commitSession(s.copy(metronomeEnabled = !s.metronomeEnabled), recordUndo = false)
    }

    fun setBpm(bpm: Float) {
        val s = _uiState.value.session
        commitSession(s.copy(bpm = bpm.coerceIn(40f, 240f)))
    }

    fun setSwing(swing: Float) {
        val s = _uiState.value.session
        commitSession(s.copy(swing = swing.coerceIn(0f, 0.5f)), recordUndo = false)
    }

    fun toggleRackDrawer() = _uiState.update { it.copy(showRackDrawer = !it.showRackDrawer) }
    fun setShowRackDrawer(show: Boolean) = _uiState.update { it.copy(showRackDrawer = show) }
    fun toggleKeysDock() = _uiState.update { it.copy(showKeysDock = !it.showKeysDock) }

    fun toggleRecord(hasMicPermission: Boolean) {
        if (_uiState.value.isRecording) {
            audioEngine.pause()
            _uiState.update { it.copy(isPlaying = false, isRecording = false, statusMessage = "Menyimpan rekaman…") }
            stopRecordingAsync()
            return
        }
        if (!hasMicPermission) {
            showStatus("Izin mikrofon diperlukan untuk merekam audio")
            return
        }
        val session = _uiState.value.session
        val armed = session.tracks.firstOrNull { it.type == TrackType.AUDIO && it.recordEnabled }
            ?: session.tracks.firstOrNull { it.type == TrackType.AUDIO }
        if (armed == null) {
            showStatus("Tambahkan track Audio terlebih dahulu untuk merekam")
            return
        }
        val file = repo.newRecordingFile(armed.name)
        val startBeat = audioEngine.getPlayheadBeat()
        val ok = audioEngine.startRecording(file, startBeat, targetTrackId = armed.id)
        if (ok) {
            _uiState.update {
                it.copy(
                    isPlaying = true,
                    isRecording = true,
                    selectedTrackId = armed.id,
                    statusMessage = "Merekam ke ${armed.name}…"
                )
            }
        } else {
            showStatus("Gagal memulai perekaman mikrofon")
        }
    }

    private fun stopRecordingAsync() {
        viewModelScope.launch {
            val take = withContext(Dispatchers.IO) { audioEngine.stopRecording() } ?: return@launch
            val s = _uiState.value.session
            val targetId = take.targetTrackId.takeIf { id -> s.tracks.any { it.id == id } }
                ?: s.tracks.firstOrNull { it.type == TrackType.AUDIO }?.id
                ?: return@launch
            val newClip = Clip(
                name = "Take ${System.currentTimeMillis() % 100}",
                startBeat = take.startBeat,
                lengthBeats = take.lengthBeats,
                colorHex = s.tracks.firstOrNull { it.id == targetId }?.colorHex ?: TrackPalette.colors[4],
                audioFilePath = take.file.absolutePath,
                waveformPeaks = take.peaks
            )
            val updatedTracks = s.tracks.map { t ->
                if (t.id == targetId) t.copy(clips = t.clips + newClip) else t
            }
            val newLen = maxOf(s.lengthBeats, take.startBeat + take.lengthBeats + 4f)
            commitSession(s.copy(tracks = updatedTracks, lengthBeats = newLen))
            _uiState.update { it.copy(selectedTrackId = targetId, selectedClipId = newClip.id, statusMessage = "Rekaman tersimpan!") }
        }
    }

    // Track actions
    fun addTrack(name: String, type: TrackType, preset: SynthPreset = SynthPreset.MINISYNTH) {
        val s = _uiState.value.session
        val color = TrackPalette.colors[s.tracks.size % TrackPalette.colors.size]
        val defaultClips = when (type) {
            TrackType.DRUM -> listOf(
                Clip(
                    name = "Pattern 1",
                    startBeat = 0f,
                    lengthBeats = 8f,
                    colorHex = color,
                    drumPattern = DrumPattern.empty()
                )
            )
            TrackType.INSTRUMENT -> listOf(
                Clip(
                    name = "MIDI 1",
                    startBeat = 0f,
                    lengthBeats = 8f,
                    colorHex = color
                )
            )
            TrackType.AUDIO -> emptyList()
        }
        val track = Track(
            name = name.ifBlank { "${type.label} ${s.tracks.size + 1}" },
            type = type,
            colorHex = color,
            synthPreset = preset,
            clips = defaultClips
        )
        commitSession(s.copy(tracks = s.tracks + track))
        _uiState.update {
            it.copy(
                selectedTrackId = track.id,
                selectedClipId = track.clips.firstOrNull()?.id,
                showNewTrackDialog = false,
                statusMessage = "Track '${track.name}' ditambahkan"
            )
        }
    }

    fun deleteTrack(trackId: String) {
        val s = _uiState.value.session
        if (s.tracks.size <= 1) {
            showStatus("Minimal harus ada 1 track")
            return
        }
        val remaining = s.tracks.filterNot { it.id == trackId }
        commitSession(s.copy(tracks = remaining))
        _uiState.update {
            it.copy(
                selectedTrackId = remaining.firstOrNull()?.id,
                selectedClipId = remaining.firstOrNull()?.clips?.firstOrNull()?.id
            )
        }
    }

    fun updateTrack(trackId: String, recordUndo: Boolean = false, transform: (Track) -> Track) {
        val s = _uiState.value.session
        val updated = s.tracks.map { if (it.id == trackId) transform(it) else it }
        commitSession(s.copy(tracks = updated), recordUndo = recordUndo)
    }

    fun setMasterVolume(db: Float) {
        commitSession(_uiState.value.session.copy(masterVolumeDb = db.coerceIn(-60f, 12f)), recordUndo = false)
    }

    fun toggleMasterMute() {
        val s = _uiState.value.session
        commitSession(s.copy(masterMuted = !s.masterMuted), recordUndo = false)
    }

    // Clip actions
    fun addClipAt(trackId: String, startBeat: Float) {
        val s = _uiState.value.session
        val track = s.tracks.firstOrNull { it.id == trackId } ?: return
        if (track.type == TrackType.AUDIO) {
            showStatus("Gunakan Rekam atau Import WAV untuk track Audio")
            return
        }
        val snappedStart = if (_uiState.value.editMode == EditMode.GRID) floor(startBeat / 4f) * 4f else startBeat
        val clip = Clip(
            name = if (track.type == TrackType.DRUM) "Beat ${track.clips.size + 1}" else "Clip ${track.clips.size + 1}",
            startBeat = snappedStart.coerceAtLeast(0f),
            lengthBeats = 8f,
            colorHex = track.colorHex,
            drumPattern = if (track.type == TrackType.DRUM) DrumPattern.empty() else null
        )
        updateTrack(trackId, recordUndo = true) { it.copy(clips = (it.clips + clip).sortedBy { c -> c.startBeat }) }
        _uiState.update { it.copy(selectedTrackId = trackId, selectedClipId = clip.id) }
    }

    fun applyClipEdit(trackId: String, clip: Clip, replacement: List<Clip>) {
        val session = _uiState.value.session
        val track = session.tracks.firstOrNull { it.id == trackId } ?: return
        if (clip !in track.clips || replacement.isEmpty()) return
        val clips = track.clips.flatMap { if (it.id == clip.id) replacement else listOf(it) }
        val tracks = session.tracks.map { if (it.id == trackId) it.copy(clips = clips) else it }
        val end = clips.maxOf { it.startBeat + it.lengthBeats }
        commitSession(session.copy(tracks = tracks, lengthBeats = maxOf(session.lengthBeats, end)))
        _uiState.update { it.copy(selectedTrackId = trackId, selectedClipId = replacement.first().id, activeTab = WorkspaceTab.EDIT) }
    }

    fun sliceAudio(trackId: String, clip: Clip, count: Int, order: List<Int>) {
        applyClipEdit(trackId, clip, clip.slice(count, order, _uiState.value.session.bpm))
    }

    fun stretchAudio(trackId: String, clip: Clip, factor: Float) {
        val path = clip.audioFilePath ?: return
        if (_uiState.value.stretching) return
        if (!RustAudioBridge.isLoaded) return showStatus("Mesin audio Rust belum aktif")
        val session = _uiState.value.session
        val duration = clip.lengthBeats * 60f / session.bpm
        if (duration > 120f) return showStatus("Pilih potongan maksimal 120 detik")
        _uiState.update { it.copy(stretching = true) }
        viewModelScope.launch {
            val file = repo.newRecordingFile("stretch")
            var saved = false
            try {
                val peaks = withContext(Dispatchers.IO) {
                    check(RustAudioBridge.nativeStretch(path, file.absolutePath, clip.sourceOffset, duration, factor))
                    check(RustAudioBridge.nativeRegisterAudioFile(file.absolutePath))
                    WavUtils.computePeaksFromWavFile(file)
                }
                if (_uiState.value.session !== session) {
                    showStatus("Proyek berubah. Ulangi stretch.")
                    return@launch
                }
                val result = clip.copy(audioFilePath = file.absolutePath, sourceOffset = 0f,
                    waveformPeaks = peaks, lengthBeats = clip.lengthBeats * factor)
                applyClipEdit(trackId, clip, listOf(result))
                saved = true
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                showStatus("Stretch gagal. Periksa WAV (sumber ≤64 MiB, hasil ≤24 MiB).")
            } finally {
                if (!saved) file.delete()
                _uiState.update { it.copy(stretching = false) }
            }
        }
    }

    fun duplicateSelectedClip() {
        val s = _uiState.value.session
        val tid = _uiState.value.selectedTrackId ?: return
        val cid = _uiState.value.selectedClipId ?: return
        val track = s.tracks.firstOrNull { it.id == tid } ?: return
        val clip = track.clips.firstOrNull { it.id == cid } ?: return
        val copy = clip.copy(
            id = java.util.UUID.randomUUID().toString(),
            startBeat = clip.startBeat + clip.lengthBeats
        )
        val newLen = maxOf(s.lengthBeats, copy.startBeat + copy.lengthBeats + 4f)
        val updated = s.tracks.map { if (it.id == tid) it.copy(clips = it.clips + copy) else it }
        commitSession(s.copy(tracks = updated, lengthBeats = newLen))
        _uiState.update { it.copy(selectedClipId = copy.id, statusMessage = "Clip diduplikasi") }
    }

    fun splitSelectedClipAtPlayhead() {
        val tid = _uiState.value.selectedTrackId ?: return
        val cid = _uiState.value.selectedClipId ?: return
        splitClipAtBeat(tid, cid, audioEngine.getPlayheadBeat())
    }

    fun splitClipAtBeat(trackId: String, clipId: String, rawBeat: Float) {
        val s = _uiState.value.session
        val track = s.tracks.firstOrNull { it.id == trackId } ?: return
        val clip = track.clips.firstOrNull { it.id == clipId } ?: return
        val beat = if (_uiState.value.editMode == EditMode.GRID) {
            kotlin.math.round(rawBeat * 2f) / 2f
        } else {
            rawBeat
        }
        if (beat <= clip.startBeat + 0.25f || beat >= clip.startBeat + clip.lengthBeats - 0.25f) {
            showStatus("Ketuk atau pindahkan playhead ke tengah clip untuk split")
            return
        }
        val relSplit = beat - clip.startBeat
        val leftNotes = clip.notes.filter { it.startBeat < relSplit }
        val rightNotes = clip.notes.filter { it.startBeat >= relSplit }.map { it.copy(startBeat = it.startBeat - relSplit) }
        val fraction = relSplit / clip.lengthBeats
        val left = clip.region(0f, fraction, s.bpm).copy(notes = leftNotes)
        val right = clip.region(fraction, 1f, s.bpm).copy(
            id = java.util.UUID.randomUUID().toString(),
            name = "${clip.name} B",
            startBeat = beat,
            lengthBeats = clip.lengthBeats - relSplit,
            notes = rightNotes
        )
        val updatedClips = track.clips.flatMap { if (it.id == clipId) listOf(left, right) else listOf(it) }
        updateTrack(trackId, recordUndo = true) { it.copy(clips = updatedClips) }
        _uiState.update {
            it.copy(
                selectedTrackId = trackId,
                selectedClipId = right.id,
                statusMessage = "Clip dipotong di beat %.1f".format(beat),
                statusSeq = it.statusSeq + 1L
            )
        }
    }

    fun deleteClip(trackId: String, clipId: String) {
        val shuffle = _uiState.value.editMode == EditMode.SHUFFLE
        updateTrack(trackId, recordUndo = true) { t ->
            val removed = t.clips.firstOrNull { it.id == clipId }
            val remaining = t.clips.filterNot { it.id == clipId }
            if (shuffle && removed != null) {
                val shift = removed.lengthBeats
                val shifted = remaining.map { c ->
                    if (c.startBeat >= removed.startBeat + removed.lengthBeats - 0.01f) {
                        c.copy(startBeat = (c.startBeat - shift).coerceAtLeast(0f))
                    } else c
                }
                t.copy(clips = shifted)
            } else {
                t.copy(clips = remaining)
            }
        }
        if (_uiState.value.selectedClipId == clipId) {
            _uiState.update { it.copy(selectedClipId = null) }
        }
    }

    fun addMarkerAtPlayhead() {
        val s = _uiState.value.session
        val beat = floor(audioEngine.getPlayheadBeat())
        val marker = Marker(name = "M${s.markers.size + 1}", beat = beat)
        commitSession(s.copy(markers = (s.markers + marker).sortedBy { it.beat }))
        showStatus("Marker '${marker.name}' ditambahkan")
    }

    // Piano Roll
    fun toggleMidiNote(trackId: String, clipId: String, pitch: Int, startBeat: Float, durationBeats: Float = 0.5f) {
        var added = false
        updateTrack(trackId, recordUndo = true) { track ->
            track.copy(clips = track.clips.map { clip ->
                if (clip.id != clipId) return@map clip
                val existing = clip.notes.firstOrNull {
                    it.pitch == pitch && kotlin.math.abs(it.startBeat - startBeat) < 0.24f
                }
                val newNotes = if (existing != null) {
                    clip.notes.filterNot { it.id == existing.id }
                } else {
                    added = true
                    clip.notes + MidiNote(pitch = pitch, startBeat = startBeat, durationBeats = durationBeats, velocity = 102)
                }
                clip.copy(notes = newNotes)
            })
        }
        if (added) {
            val track = _uiState.value.session.tracks.firstOrNull { it.id == trackId }
            if (track != null) {
                audioEngine.noteShort(track.id, pitch, track.synthPreset, velocity = 100, durationMs = 240)
            }
        }
    }

    fun triggerPianoPreview(trackId: String, pitch: Int, preset: SynthPreset) {
        audioEngine.noteOn(trackId, pitch, preset, 105)
    }

    fun releasePianoPreview(trackId: String, pitch: Int) {
        audioEngine.noteOff(trackId, pitch)
    }

    // Drum Sequencer
    fun toggleDrumStep(trackId: String, clipId: String, row: Int, step: Int) {
        updateTrack(trackId, recordUndo = true) { track ->
            track.copy(clips = track.clips.map { clip ->
                if (clip.id != clipId) return@map clip
                val pat = clip.drumPattern ?: DrumPattern.empty()
                clip.copy(drumPattern = pat.toggle(row, step))
            })
        }
    }

    fun clearDrumPattern(trackId: String, clipId: String) {
        updateTrack(trackId, recordUndo = true) { track ->
            track.copy(clips = track.clips.map { clip ->
                if (clip.id == clipId) clip.copy(drumPattern = DrumPattern.empty()) else clip
            })
        }
    }

    fun loadDrumPreset(trackId: String, clipId: String, presetName: String) {
        val pattern = when (presetName) {
            "House" -> DrumPattern.fromRows(
                mapOf(
                    0 to listOf(0, 4, 8, 12),
                    1 to listOf(4, 12),
                    2 to listOf(4, 12),
                    3 to listOf(2, 6, 10, 14),
                    4 to listOf(6, 14)
                )
            )
            "Trap" -> DrumPattern.fromRows(
                mapOf(
                    0 to listOf(0, 7, 10, 14),
                    1 to listOf(4, 12),
                    2 to listOf(12),
                    3 to listOf(0, 1, 2, 3, 4, 5, 6, 8, 9, 10, 12, 13, 14, 15),
                    7 to listOf(0)
                )
            )
            "EDM" -> DrumPattern.fromRows(
                mapOf(
                    0 to listOf(0, 4, 8, 12),
                    1 to listOf(4, 12),
                    2 to listOf(4, 12, 15),
                    3 to listOf(2, 6, 10, 14),
                    4 to listOf(2, 10),
                    7 to listOf(0)
                )
            )
            "Boom-Bap" -> DrumPattern.fromRows(
                mapOf(
                    0 to listOf(0, 7, 10),
                    1 to listOf(4, 12),
                    3 to listOf(0, 2, 4, 6, 8, 10, 12, 14),
                    4 to listOf(14),
                    5 to listOf(9)
                )
            )
            else -> DrumPattern.fromRows(
                mapOf(
                    0 to listOf(0, 6, 8),
                    1 to listOf(4, 12),
                    3 to listOf(0, 2, 4, 6, 8, 10, 12, 14),
                    4 to listOf(10)
                )
            )
        }
        updateTrack(trackId, recordUndo = true) { track ->
            track.copy(clips = track.clips.map { if (it.id == clipId) it.copy(drumPattern = pattern) else it })
        }
    }

    fun triggerDrumPad(trackId: String?, pad: DrumPadInfo) {
        val resolvedId = trackId ?: _uiState.value.session.tracks.firstOrNull { it.type == TrackType.DRUM }?.id
            ?: AudioEngine.LIVE_PREVIEW_TRACK_ID
        audioEngine.triggerDrum(resolvedId, pad, 0.96f)
    }

    // Plugin FX
    fun addInsert(trackId: String, type: EffectType) {
        updateTrack(trackId, recordUndo = true) { t ->
            t.copy(inserts = t.inserts + PluginInsert(type = type))
        }
    }

    fun removeInsert(trackId: String, insertId: String) {
        updateTrack(trackId, recordUndo = true) { t ->
            t.copy(inserts = t.inserts.filterNot { it.id == insertId })
        }
    }

    fun toggleInsertBypass(trackId: String, insertId: String) {
        updateTrack(trackId, recordUndo = false) { t ->
            t.copy(inserts = t.inserts.map { if (it.id == insertId) it.copy(bypassed = !it.bypassed) else it })
        }
    }

    fun updateInsertParam(trackId: String, insertId: String, key: String, value: Float) {
        updateTrack(trackId, recordUndo = false) { t ->
            t.copy(inserts = t.inserts.map { ins ->
                if (ins.id == insertId) ins.copy(params = ins.params + (key to value)) else ins
            })
        }
    }

    fun applyFxPreset(trackId: String, preset: FxChainPreset) {
        val fresh = preset.inserts.map {
            it.copy(id = java.util.UUID.randomUUID().toString())
        }
        updateTrack(trackId, recordUndo = true) { it.copy(inserts = fresh) }
        showStatus("Preset FX '${preset.name}' diterapkan")
    }

    // Built-in Audio Library
    fun previewLibraryItem(item: AudioLibraryItem) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = libraryRepo.materializeToFile(item) ?: return@launch
            audioEngine.previewWavFile(file)
        }
    }

    fun insertLibraryItemToTimeline(item: AudioLibraryItem) {
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) { libraryRepo.materializeToFile(item) } ?: run {
                showStatus("Gagal memuat sample '${item.name}'")
                return@launch
            }
            val decoded = withContext(Dispatchers.IO) { WavUtils.readWavMono(file) } ?: return@launch
            audioEngine.registerAudioFile(file.absolutePath)
            val s = _uiState.value.session
            val peaks = WavUtils.computePeaks(decoded.monoSamples, 96)
            val durSec = decoded.monoSamples.size.toFloat() / decoded.sampleRate.toFloat()
            val lenBeats = (durSec * s.bpm / 60f).coerceAtLeast(0.001f)
            val targetBeat = audioEngine.getPlayheadBeat()
            val audioTrack = s.tracks.firstOrNull { it.id == _uiState.value.selectedTrackId && it.type == TrackType.AUDIO }
                ?: s.tracks.firstOrNull { it.type == TrackType.AUDIO }

            val newClip = Clip(
                name = item.name,
                startBeat = targetBeat,
                lengthBeats = lenBeats,
                colorHex = audioTrack?.colorHex ?: TrackPalette.colors[4],
                audioFilePath = file.absolutePath,
                waveformPeaks = peaks
            )
            if (audioTrack != null) {
                val newLen = maxOf(s.lengthBeats, targetBeat + lenBeats + 4f)
                val updated = s.tracks.map { if (it.id == audioTrack.id) it.copy(clips = it.clips + newClip) else it }
                commitSession(s.copy(tracks = updated, lengthBeats = newLen))
                _uiState.update { it.copy(selectedTrackId = audioTrack.id, selectedClipId = newClip.id, statusMessage = "'${item.name}' ditambahkan ke ${audioTrack.name}") }
            } else {
                val created = Track(
                    name = item.category,
                    type = TrackType.AUDIO,
                    colorHex = TrackPalette.colors[4],
                    clips = listOf(newClip)
                )
                commitSession(s.copy(tracks = s.tracks + created))
                _uiState.update { it.copy(selectedTrackId = created.id, selectedClipId = newClip.id, statusMessage = "'${item.name}' ditambahkan ke track baru") }
            }
        }
    }

    fun loadDemoById(id: String) {
        val s = when (id) {
            "lofi" -> DemoSessionFactory.createLoFiDemo()
            "house" -> DemoSessionFactory.createHouseDemo()
            else -> DemoSessionFactory.create()
        }
        undoStack.clear(); redoStack.clear()
        audioEngine.pause(); audioEngine.seekTo(0f)
        commitSession(s, recordUndo = false)
        _uiState.update {
            it.copy(
                isPlaying = false,
                selectedTrackId = s.tracks.firstOrNull { t -> t.type == TrackType.INSTRUMENT }?.id ?: s.tracks.firstOrNull()?.id,
                selectedClipId = s.tracks.firstOrNull { t -> t.type == TrackType.INSTRUMENT }?.clips?.firstOrNull()?.id,
                showSessionDialog = false,
                statusMessage = "Demo '${s.name}' dimuat (${s.bpm.toInt()} BPM)"
            )
        }
        attachDemoBuiltInSample(demoId = id, catalog = _uiState.value.libraryItems)
    }

    /**
     * Attaches a real built-in audio loop WAV from assets/audio/ to the demo session so
     * users immediately see and hear built-in audio clips with waveforms on startup.
     */
    private fun attachDemoBuiltInSample(demoId: String, catalog: List<AudioLibraryItem>) {
        val itemId = when (demoId) {
            "lofi" -> "loop_lofi_chords_85"
            "house" -> "loop_brass_124"
            else -> "loop_perc_118"
        }
        val item = catalog.firstOrNull { it.id == itemId } ?: return
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) { libraryRepo.materializeToFile(item) } ?: return@launch
            val peaks = withContext(Dispatchers.IO) { WavUtils.computePeaksFromWavFile(file, 96) }
            withContext(Dispatchers.IO) { audioEngine.registerAudioFile(file.absolutePath) }
            val s = _uiState.value.session
            val durSec = WavUtils.readWavInfo(file)?.durationSec ?: item.durationSec
            val lenBeats = (durSec * s.bpm / 60f).coerceAtLeast(0.001f)
            val clip = Clip(
                name = item.name,
                startBeat = 0f,
                lengthBeats = lenBeats,
                colorHex = TrackPalette.colors[5],
                audioFilePath = file.absolutePath,
                waveformPeaks = peaks
            )
            val existingAudio = s.tracks.firstOrNull { it.type == TrackType.AUDIO }
            val newTracks = if (existingAudio != null) {
                if (existingAudio.clips.any { it.name == item.name }) return@launch
                s.tracks.map { if (it.id == existingAudio.id) it.copy(clips = it.clips + clip) else it }
            } else {
                s.tracks + Track(
                    id = "demo-sample-track",
                    name = "Built-in Loop",
                    type = TrackType.AUDIO,
                    colorHex = TrackPalette.colors[5],
                    volumeDb = -4.0f,
                    clips = listOf(clip)
                )
            }
            commitSession(s.copy(tracks = newTracks), recordUndo = false)
        }
    }

    // Audio Import (supports MP3, M4A, AAC, OGG, FLAC, WAV via Android MediaCodec)
    fun importWavUri(uri: Uri) {
        viewModelScope.launch {
            showStatus("Mengimpor audio…")
            val destFile = repo.newRecordingFile("import")
            val decodedOk = withContext(Dispatchers.IO) {
                val ok = MediaAudioDecoder.decodeUriToWav(getApplication(), uri, destFile)
                if (ok) {
                    true
                } else {
                    val raw = repo.importAudioFromUri(uri, "imported") ?: return@withContext false
                    val wav = WavUtils.readWavMono(raw) ?: return@withContext false
                    raw.copyTo(destFile, overwrite = true)
                    wav.monoSamples.isNotEmpty()
                }
            }
            if (destFile.length() > 24L * 1024 * 1024) {
                destFile.delete()
                showStatus("Hasil decode melebihi batas playback 24 MiB")
                return@launch
            }
            if (!decodedOk || !destFile.exists()) {
                showStatus("Gagal mengimpor audio. Pastikan file valid (MP3/M4A/AAC/OGG/FLAC/WAV).")
                return@launch
            }
            val peaks = withContext(Dispatchers.IO) { WavUtils.computePeaksFromWavFile(destFile, 96) }
            val wavInfo = withContext(Dispatchers.IO) { WavUtils.readWavInfo(destFile) }
            val durSec = wavInfo?.durationSec ?: (((destFile.length() - 44L).coerceAtLeast(0L) / 2L).toFloat() / 44100f)
            withContext(Dispatchers.IO) { audioEngine.registerAudioFile(destFile.absolutePath) }
            val s = _uiState.value.session
            val lenBeats = (durSec * s.bpm / 60f).coerceAtLeast(0.001f)
            val audioTrack = s.tracks.firstOrNull { it.id == _uiState.value.selectedTrackId && it.type == TrackType.AUDIO }
                ?: s.tracks.firstOrNull { it.type == TrackType.AUDIO }

            val newClip = Clip(
                name = "Imported Audio",
                startBeat = 0f,
                lengthBeats = lenBeats,
                colorHex = audioTrack?.colorHex ?: TrackPalette.colors[4],
                audioFilePath = destFile.absolutePath,
                waveformPeaks = peaks
            )
            if (audioTrack != null) {
                val newLen = maxOf(s.lengthBeats, lenBeats + 4f)
                val updated = s.tracks.map { if (it.id == audioTrack.id) it.copy(clips = it.clips + newClip) else it }
                commitSession(s.copy(tracks = updated, lengthBeats = newLen))
                _uiState.update { it.copy(selectedTrackId = audioTrack.id, selectedClipId = newClip.id, statusMessage = "Audio berhasil diimpor", statusSeq = it.statusSeq + 1L) }
            } else {
                val created = Track(
                    name = "Audio ${s.tracks.size + 1}",
                    type = TrackType.AUDIO,
                    colorHex = TrackPalette.colors[4],
                    clips = listOf(newClip)
                )
                commitSession(s.copy(tracks = s.tracks + created, lengthBeats = maxOf(s.lengthBeats, lenBeats + 4f)))
                _uiState.update { it.copy(selectedTrackId = created.id, selectedClipId = newClip.id, statusMessage = "Audio diimpor ke track baru", statusSeq = it.statusSeq + 1L) }
            }
        }
    }

    // Sessions
    fun refreshSavedSessions() {
        _uiState.update { it.copy(savedSessions = repo.listSessions()) }
    }

    fun saveCurrentSession(customName: String? = null) {
        val s = if (!customName.isNullOrBlank()) _uiState.value.session.copy(name = customName.trim()) else _uiState.value.session
        commitSession(s, recordUndo = false)
        viewModelScope.launch(Dispatchers.IO) {
            repo.saveSession(s)
            refreshSavedSessions()
            withContext(Dispatchers.Main) {
                showStatus("Session '${s.name}' tersimpan")
            }
        }
    }

    fun loadSavedSession(fileName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = repo.loadSession(fileName) ?: return@launch
            audioEngine.preloadSessionAudio(loaded)
            withContext(Dispatchers.Main) {
                undoStack.clear(); redoStack.clear()
                audioEngine.pause(); audioEngine.seekTo(0f)
                commitSession(loaded, recordUndo = false)
                _uiState.update {
                    it.copy(
                        isPlaying = false,
                        selectedTrackId = loaded.tracks.firstOrNull()?.id,
                        selectedClipId = loaded.tracks.firstOrNull()?.clips?.firstOrNull()?.id,
                        showSessionDialog = false,
                        statusMessage = "Membuka '${loaded.name}'",
                        statusSeq = it.statusSeq + 1L
                    )
                }
            }
        }
    }

    fun deleteSavedSession(fileName: String) {
        repo.deleteSession(fileName)
        refreshSavedSessions()
    }

    fun newEmptySession() {
        val s = DemoSessionFactory.createEmpty("Session ${System.currentTimeMillis() % 100}")
        undoStack.clear(); redoStack.clear()
        audioEngine.pause(); audioEngine.seekTo(0f)
        commitSession(s, recordUndo = false)
        _uiState.update {
            it.copy(
                isPlaying = false,
                selectedTrackId = s.tracks.firstOrNull()?.id,
                selectedClipId = s.tracks.firstOrNull()?.clips?.firstOrNull()?.id,
                showSessionDialog = false,
                statusMessage = "Session baru dibuat",
                statusSeq = it.statusSeq + 1L
            )
        }
    }

    fun loadDemoSession() {
        loadDemoById("nightingale")
    }

    // Bounce WAV
    fun bounceMix(useLoopRange: Boolean, normalize: Boolean) {
        val s = _uiState.value.session
        val start = if (useLoopRange && s.loopEndBeat > s.loopStartBeat) s.loopStartBeat else 0f
        val end = if (useLoopRange && s.loopEndBeat > s.loopStartBeat) s.loopEndBeat else maxOf(16f, s.tracks.flatMap { it.clips }.maxOfOrNull { it.startBeat + it.lengthBeats } ?: 16f)
        _uiState.update { it.copy(isBouncing = true, bounceReport = null) }
        viewModelScope.launch {
            val report = withContext(Dispatchers.IO) {
                val outFile = repo.newExportFile(s.name)
                audioEngine.bounceToWav(s, outFile, start, end, normalize)
            }
            _uiState.update { it.copy(isBouncing = false, bounceReport = report) }
        }
    }

    fun shareBounceFile(report: BounceReport) {
        val ctx = getApplication<Application>()
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", report.file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/wav"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(Intent.createChooser(intent, "Bagikan Mix WAV").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // Dialog toggles
    fun setShowNewTrackDialog(show: Boolean) = _uiState.update { it.copy(showNewTrackDialog = show) }
    fun setShowSessionDialog(show: Boolean) {
        if (show) refreshSavedSessions()
        _uiState.update { it.copy(showSessionDialog = show) }
    }
    fun setShowBounceDialog(show: Boolean) = _uiState.update { it.copy(showBounceDialog = show, bounceReport = if (show) null else it.bounceReport) }
    fun setShowTempoDialog(show: Boolean) = _uiState.update { it.copy(showTempoDialog = show) }

    fun getSelectedTrack(): Track? =
        _uiState.value.session.tracks.firstOrNull { it.id == _uiState.value.selectedTrackId }
}
