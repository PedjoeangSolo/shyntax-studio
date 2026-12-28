package studio.shyntax.soundcraft

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import studio.shyntax.soundcraft.ui.components.WorkspaceTabs
import studio.shyntax.soundcraft.ui.components.ShapeEditor
import studio.shyntax.soundcraft.model.TrackType
import studio.shyntax.soundcraft.model.WorkspaceTab
import studio.shyntax.soundcraft.ui.DawViewModel
import studio.shyntax.soundcraft.ui.components.BounceDialog
import studio.shyntax.soundcraft.ui.components.DrumSequencerView
import studio.shyntax.soundcraft.ui.components.EditWindow
import studio.shyntax.soundcraft.ui.components.FlPerformanceDock
import studio.shyntax.soundcraft.ui.components.FlRackDrawer
import studio.shyntax.soundcraft.ui.components.LibraryBrowserView
import studio.shyntax.soundcraft.ui.components.MixWindow
import studio.shyntax.soundcraft.ui.components.NewTrackDialog
import studio.shyntax.soundcraft.ui.components.PianoRollView
import studio.shyntax.soundcraft.ui.components.SessionManagerDialog
import studio.shyntax.soundcraft.ui.components.TempoDialog
import studio.shyntax.soundcraft.ui.components.TransportBar
import studio.shyntax.soundcraft.ui.theme.SoundCraftTheme
import studio.shyntax.soundcraft.ui.theme.StudioColors

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        setContent {
            SoundCraftTheme {
                SoundCraftApp()
            }
        }
    }
}

@Composable
private fun SoundCraftApp(vm: DawViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()
    val meters by vm.meters.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> vm.onAppBackground()
                androidx.lifecycle.Lifecycle.Event.ON_START -> vm.onAppForeground()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) vm.toggleRecord(hasMicPermission = true)
        else vm.toggleRecord(hasMicPermission = false)
    }

    val wavImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.importWavUri(uri)
    }

    LaunchedEffect(state.statusSeq, state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(
            message = msg,
            duration = androidx.compose.material3.SnackbarDuration.Short
        )
        vm.clearStatus()
    }

    val selectedTrack = state.session.tracks.firstOrNull { it.id == state.selectedTrackId }
        ?: state.session.tracks.firstOrNull()
    val selectedClip = selectedTrack?.clips?.firstOrNull { it.id == state.selectedClipId }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.BgCanvas)
            .safeDrawingPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            WorkspaceTabs(state.activeTab, vm::selectTab)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    when (state.activeTab) {
                        WorkspaceTab.SHAPE -> ShapeEditor(vm, selectedTrack, selectedClip, state.stretching)
                        WorkspaceTab.EDIT -> EditWindow(
                            session = state.session,
                            playheadBeat = meters.playheadBeat,
                            trackPeaks = meters.trackPeaks,
                            selectedTrackId = state.selectedTrackId,
                            selectedClipId = state.selectedClipId,
                            editMode = state.editMode,
                            editTool = state.editTool,
                            pixelsPerBeat = state.pixelsPerBeat,
                            onSelectTrack = { vm.selectTrack(it) },
                            onSelectClip = { tid, cid -> vm.selectClip(tid, cid) },
                            onOpenClipEditor = { track, clip ->
                                vm.selectClip(track.id, clip.id)
                                when (track.type) {
                                    TrackType.INSTRUMENT -> vm.selectTab(WorkspaceTab.PIANO)
                                    TrackType.DRUM -> vm.selectTab(WorkspaceTab.DRUMS)
                                    TrackType.AUDIO -> vm.selectTab(WorkspaceTab.SHAPE)
                                }
                            },
                            onSeekBeat = { vm.seekToBeat(it) },
                            onLoopRange = vm::setLoopRange,
                            onToggleMute = { tid -> vm.updateTrack(tid) { it.copy(muted = !it.muted) } },
                            onToggleSolo = { tid -> vm.updateTrack(tid) { it.copy(solo = !it.solo) } },
                            onToggleRec = { tid -> vm.updateTrack(tid) { it.copy(recordEnabled = !it.recordEnabled) } },
                            onChangeVolume = { tid, db -> vm.updateTrack(tid) { it.copy(volumeDb = db) } },
                            onDeleteTrack = { vm.deleteTrack(it) },
                            onAddClipAt = { tid, beat -> vm.addClipAt(tid, beat) },
                            onDeleteClip = { tid, cid -> vm.deleteClip(tid, cid) },
                            onSplitAtPlayhead = { vm.splitSelectedClipAtPlayhead() },
                            onSplitClipAtBeat = { tid, cid, beat -> vm.splitClipAtBeat(tid, cid, beat) },
                            onDuplicateClip = { vm.duplicateSelectedClip() },
                            onAddMarker = { vm.addMarkerAtPlayhead() },
                            onAddTrack = { vm.setShowNewTrackDialog(true) },
                            onImportWav = { wavImportLauncher.launch(arrayOf("audio/*")) },
                            onSelectMode = { vm.selectEditMode(it) },
                            onSelectTool = { vm.selectEditTool(it) },
                            onZoom = { vm.zoomTimeline(it) }
                        )

                        WorkspaceTab.MIX -> MixWindow(
                            session = state.session,
                            trackPeaks = meters.trackPeaks,
                            masterLeft = meters.masterLeft,
                            masterRight = meters.masterRight,
                            selectedTrackId = state.selectedTrackId,
                            onSelectTrack = { vm.selectTrack(it) },
                            onOpenFx = { tid ->
                                vm.selectTrack(tid)
                                vm.setShowRackDrawer(true)
                            },
                            onChangeVolume = { tid, db -> vm.updateTrack(tid) { it.copy(volumeDb = db) } },
                            onChangePan = { tid, pan -> vm.updateTrack(tid) { it.copy(pan = pan) } },
                            onChangeReverbSend = { tid, send -> vm.updateTrack(tid) { it.copy(sendReverb = send) } },
                            onToggleMute = { tid -> vm.updateTrack(tid) { it.copy(muted = !it.muted) } },
                            onToggleSolo = { tid -> vm.updateTrack(tid) { it.copy(solo = !it.solo) } },
                            onChangeMasterVolume = { vm.setMasterVolume(it) },
                            onToggleMasterMute = { vm.toggleMasterMute() },
                            onAddTrack = { vm.setShowNewTrackDialog(true) }
                        )

                        WorkspaceTab.PIANO -> PianoRollView(
                            session = state.session,
                            selectedTrack = selectedTrack,
                            selectedClip = selectedClip,
                            playheadBeat = meters.playheadBeat,
                            onSelectTrack = { vm.selectTrack(it) },
                            onSelectClip = { tid, cid -> vm.selectClip(tid, cid) },
                            onChangePreset = { tid, p -> vm.updateTrack(tid) { it.copy(synthPreset = p) } },
                            onToggleNote = { tid, cid, pitch, start, dur ->
                                vm.toggleMidiNote(tid, cid, pitch, start, dur)
                            },
                            onPreviewNoteOn = { tid, pitch, preset -> vm.triggerPianoPreview(tid, pitch, preset) },
                            onPreviewNoteOff = { tid, pitch -> vm.releasePianoPreview(tid, pitch) }
                        )

                        WorkspaceTab.DRUMS -> DrumSequencerView(
                            session = state.session,
                            selectedTrack = selectedTrack,
                            selectedClip = selectedClip,
                            activeStep = meters.activeStep,
                            onSelectClip = { tid, cid -> vm.selectClip(tid, cid) },
                            onToggleStep = { tid, cid, row, step -> vm.toggleDrumStep(tid, cid, row, step) },
                            onClear = { tid, cid -> vm.clearDrumPattern(tid, cid) },
                            onLoadPreset = { tid, cid, name -> vm.loadDrumPreset(tid, cid, name) },
                            onChangeSwing = { vm.setSwing(it) },
                            onTriggerPad = { tid, pad -> vm.triggerDrumPad(tid, pad) }
                        )

                        WorkspaceTab.LIBRARY -> LibraryBrowserView(
                            items = state.libraryItems,
                            onPreview = { vm.previewLibraryItem(it) },
                            onInsertToTimeline = { vm.insertLibraryItemToTimeline(it) },
                            onLoadDemo = { vm.loadDemoById(it) }
                        )
                    }
                }

                if (state.showRackDrawer) {
                    FlRackDrawer(
                        track = selectedTrack,
                        onClose = { vm.setShowRackDrawer(false) },
                        onChangePreset = { tid, p -> vm.updateTrack(tid) { it.copy(synthPreset = p) } },
                        onUpdateTrack = { tid, transform -> vm.updateTrack(tid, recordUndo = false, transform = transform) },
                        onAddInsert = { tid, type -> vm.addInsert(tid, type) },
                        onRemoveInsert = { tid, insId -> vm.removeInsert(tid, insId) },
                        onToggleBypass = { tid, insId -> vm.toggleInsertBypass(tid, insId) },
                        onUpdateParam = { tid, insId, k, v -> vm.updateInsertParam(tid, insId, k, v) },
                        onApplyFxPreset = { tid, preset -> vm.applyFxPreset(tid, preset) }
                    )
                }
            }

            if (state.showKeysDock) {
                FlPerformanceDock(
                    track = selectedTrack,
                    onNoteOn = { tid, pitch, preset -> vm.triggerPianoPreview(tid, pitch, preset) },
                    onNoteOff = { tid, pitch -> vm.releasePianoPreview(tid, pitch) },
                    onTriggerDrum = { tid, pad -> vm.triggerDrumPad(tid, pad) }
                )
            }
            TransportBar(
                session = state.session,
                playheadBeat = meters.playheadBeat,
                isPlaying = state.isPlaying,
                isRecording = state.isRecording,
                canUndo = state.canUndo,
                canRedo = state.canRedo,
                masterLevel = maxOf(meters.masterLeft, meters.masterRight),
                isRustActive = vm.audioEngine.isRustActive,
                output = meters.output,
                underruns = meters.underruns,
                showRackDrawer = state.showRackDrawer,
                showKeysDock = state.showKeysDock,
                onPlayPause = { vm.togglePlay() },
                onStop = { vm.stopAndReturnToZero() },
                onRecord = {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) vm.toggleRecord(true)
                    else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onToggleLoop = { vm.toggleLoop() },
                onToggleMetronome = { vm.toggleMetronome() },
                onUndo = { vm.undo() },
                onRedo = { vm.redo() },
                onToggleRack = { vm.toggleRackDrawer() },
                onToggleKeys = { vm.toggleKeysDock() },
                onOpenSessions = { vm.setShowSessionDialog(true) },
                onOpenBounce = { vm.setShowBounceDialog(true) },
                onOpenTempo = { vm.setShowTempoDialog(true) }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = StudioColors.BgElevated,
                contentColor = StudioColors.TextPrimary
            )
        }
    }

    if (state.showNewTrackDialog) {
        NewTrackDialog(
            onDismiss = { vm.setShowNewTrackDialog(false) },
            onCreate = { name, type, preset -> vm.addTrack(name, type, preset) }
        )
    }

    if (state.showSessionDialog) {
        SessionManagerDialog(
            currentName = state.session.name,
            savedSessions = state.savedSessions,
            onDismiss = { vm.setShowSessionDialog(false) },
            onSave = { vm.saveCurrentSession(it) },
            onLoad = { vm.loadSavedSession(it) },
            onDelete = { vm.deleteSavedSession(it) },
            onNewEmpty = { vm.newEmptySession() },
            onLoadDemo = { vm.loadDemoSession() }
        )
    }

    if (state.showBounceDialog) {
        BounceDialog(
            sampleRate = vm.audioEngine.sampleRate,
            isBouncing = state.isBouncing,
            report = state.bounceReport,
            onDismiss = { vm.setShowBounceDialog(false) },
            onBounce = { useLoop, norm -> vm.bounceMix(useLoop, norm) },
            onShare = { vm.shareBounceFile(it) }
        )
    }

    if (state.showTempoDialog) {
        TempoDialog(
            currentBpm = state.session.bpm,
            onDismiss = { vm.setShowTempoDialog(false) },
            onApplyBpm = { vm.setBpm(it) }
        )
    }
}
