package com.example.player

import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Visibility
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import com.example.data.local.ResumeBehavior
import com.example.data.local.ScreenFitMode
import com.example.data.model.LocalFileItem
import com.example.data.model.MediaKind
import com.example.data.model.PlaybackPosition
import com.example.storage.StorageManagerHelper
import com.example.ui.files.MediaThumbnailBox
import com.example.ui.theme.CyanAccent
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class GestureHudKind {
    NONE, SEEK, BRIGHTNESS, VOLUME, ZOOM
}

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    player: Player?,
    title: String,
    initialFitMode: ScreenFitMode,
    resumeBehavior: ResumeBehavior = ResumeBehavior.ASK,
    savedPositionMs: Long = 0L,
    playlistItems: List<LocalFileItem> = emptyList(),
    currentItemId: String? = null,
    folderLabel: String = "Folder",
    storageHelper: StorageManagerHelper? = null,
    playbackPositions: Map<String, PlaybackPosition> = emptyMap(),
    isAudioItem: Boolean = false,
    onSelectPlaylistItem: (LocalFileItem) -> Unit = {},
    onSavePosition: (Long, Long) -> Unit = { _, _ -> },
    onClearPosition: () -> Unit = {},
    onFitModeChanged: (ScreenFitMode) -> Unit,
    onSaveEqSettings: (Int, List<Int>, Int) -> Unit,
    onEnterBackgroundPlay: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = remember(context) { context.findActivity() }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    // Default to YouTube-style compact docked top player in Portrait with folder playlist below.
    // Tapping Fullscreen or Orientation expands cleanly to fullscreen landscape.
    var isFullscreen by remember { mutableStateOf(false) }
    var isLandscape by remember { mutableStateOf(false) }
    var isControlsLocked by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var showEqSheet by remember { mutableStateOf(false) }
    var fitMode by remember { mutableStateOf(initialFitMode) }
    var fitToastText by remember { mutableStateOf<String?>(null) }

    // Two-finger pinch-to-zoom state
    var zoomScale by remember(title, currentItemId) { mutableFloatStateOf(1f) }
    var panOffset by remember(title, currentItemId) { mutableStateOf(Offset.Zero) }

    // Resume tracking: snapshot saved position ONCE per open item so periodic saves never re-trigger prompt
    val itemKey = currentItemId ?: title
    val initialSavedPosMs = remember(itemKey) { savedPositionMs }
    var resumeHandled by remember(itemKey) { mutableStateOf(false) }
    var showResumePrompt by remember(itemKey) { mutableStateOf(false) }
    val latestSavePos by rememberUpdatedState(onSavePosition)
    val latestClearPos by rememberUpdatedState(onClearPosition)

    // Playback state tracking
    var isPlaying by remember(player) { mutableStateOf(player?.isPlaying == true) }
    var currentPosMs by remember(player) { mutableLongStateOf(player?.currentPosition ?: 0L) }
    var durationMs by remember(player) { mutableLongStateOf(player?.duration?.coerceAtLeast(0L) ?: 0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPosMs by remember { mutableLongStateOf(0L) }

    // Gesture HUD state
    var containerSize by remember { mutableStateOf(IntSize(1, 1)) }
    var hudKind by remember { mutableStateOf(GestureHudKind.NONE) }
    var brightnessLevel by remember {
        val current = activity?.window?.attributes?.screenBrightness ?: -1f
        mutableFloatStateOf(if (current in 0.01f..1f) current else 0.5f)
    }
    val maxStreamVol = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }
    val fxState by AudioEffectsManager.state.collectAsState()
    var virtualVolumePct by remember {
        val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        mutableFloatStateOf((cur.toFloat() / maxStreamVol) * 100f + fxState.soundBoostPercent)
    }
    var seekDeltaMs by remember { mutableLongStateOf(0L) }
    var seekOriginMs by remember { mutableLongStateOf(0L) }

    val currentPlaylistIndex = remember(playlistItems, currentItemId, title) {
        playlistItems.indexOfFirst {
            (currentItemId != null && (it.id == currentItemId || it.pathOrUri == currentItemId)) ||
                it.name == title
        }
    }

    // Enforce Portrait initially, toggle Landscape via Fullscreen / Rotate buttons, restore on exit
    DisposableEffect(activity) {
        val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose {
            activity?.requestedOrientation = prevOrientation
        }
    }

    LaunchedEffect(isLandscape) {
        activity?.requestedOrientation = if (isLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    // Hide system bars only when in fullscreen or landscape
    DisposableEffect(view, isFullscreen, isLandscape) {
        val window = activity?.window ?: return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(window, view)
        val previousBehavior = controller.systemBarsBehavior
        if (isFullscreen || isLandscape) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller.systemBarsBehavior = previousBehavior
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    BackHandler {
        when {
            isLandscape -> {
                isLandscape = false
                isFullscreen = false
            }
            isFullscreen -> {
                isFullscreen = false
            }
            else -> onBack()
        }
    }

    // Player listeners + position polling + resume handling
    DisposableEffect(player, itemKey, resumeBehavior) {
        if (player == null) return@DisposableEffect onDispose {}

        fun handleResumeIfReady() {
            val dur = player.duration.coerceAtLeast(0L)
            if (!resumeHandled && player.playbackState == Player.STATE_READY &&
                initialSavedPosMs > 3000L && (dur <= 0L || initialSavedPosMs < dur - 3000L)
            ) {
                resumeHandled = true
                if (player.isPlaying || player.currentPosition > 1500L) return
                when (resumeBehavior) {
                    ResumeBehavior.RESUME -> {
                        player.seekTo(initialSavedPosMs)
                        currentPosMs = initialSavedPosMs
                        fitToastText = "Resumed from ${formatTimeMs(initialSavedPosMs)}"
                    }
                    ResumeBehavior.START_OVER -> Unit
                    ResumeBehavior.ASK -> {
                        showResumePrompt = true
                    }
                }
            }
        }

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (!playing) {
                    latestSavePos(player.currentPosition.coerceAtLeast(0L), player.duration.coerceAtLeast(0L))
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                durationMs = player.duration.coerceAtLeast(0L)
                if (playbackState == Player.STATE_READY) {
                    handleResumeIfReady()
                } else if (playbackState == Player.STATE_ENDED) {
                    latestClearPos()
                }
            }
        }
        handleResumeIfReady()
        player.addListener(listener)
        onDispose {
            latestSavePos(player.currentPosition.coerceAtLeast(0L), player.duration.coerceAtLeast(0L))
            player.removeListener(listener)
        }
    }

    LaunchedEffect(player, isPlaying) {
        var tick = 0
        while (player != null) {
            if (!isScrubbing) {
                currentPosMs = player.currentPosition.coerceAtLeast(0L)
                durationMs = player.duration.coerceAtLeast(0L)
                if (isPlaying && tick % 12 == 0 && durationMs > 0L) {
                    latestSavePos(currentPosMs, durationMs)
                }
            }
            tick++
            delay(250L)
        }
    }

    LaunchedEffect(showResumePrompt) {
        if (showResumePrompt) {
            delay(9000L)
            showResumePrompt = false
        }
    }

    // Auto-hide OSD controls while playing
    LaunchedEffect(showControls, isPlaying, isControlsLocked, showEqSheet) {
        if (showControls && isPlaying && !isControlsLocked && !showEqSheet) {
            delay(4000L)
            showControls = false
        }
    }

    DisposableEffect(isPlaying) {
        view.keepScreenOn = isPlaying
        onDispose { view.keepScreenOn = false }
    }

    val uiPrefs = remember { context.getSharedPreferences("player_ui", Context.MODE_PRIVATE) }
    var autoDim by remember { mutableStateOf(uiPrefs.getBoolean("auto_dim", true)) }
    var dimmed by remember { mutableStateOf(false) }
    var touchTick by remember { mutableStateOf(0) }
    var touching by remember { mutableStateOf(false) }
    LaunchedEffect(autoDim, isPlaying, touchTick, showEqSheet, touching) {
        dimmed = false
        if (autoDim && isPlaying && !showEqSheet && !isAudioItem && !touching) {
            delay(4000L)
            dimmed = true
        }
    }

    LaunchedEffect(fitToastText) {
        if (fitToastText != null) {
            delay(1300L)
            fitToastText = null
        }
    }

    LaunchedEffect(hudKind, seekDeltaMs) {
        if (hudKind == GestureHudKind.SEEK && abs(seekDeltaMs) == 10_000L) {
            delay(700L)
            if (hudKind == GestureHudKind.SEEK) hudKind = GestureHudKind.NONE
        }
    }

    val contentScale = when (fitMode) {
        ScreenFitMode.FIT_WIDTH -> ContentScale.FillWidth
        ScreenFitMode.FIT_HEIGHT -> ContentScale.FillHeight
        ScreenFitMode.FILL_CROP -> ContentScale.Crop
    }

    val isExpanded = isFullscreen || isLandscape

    @Composable
    fun PlayerViewport(viewportModifier: Modifier) {
        Box(
            modifier = viewportModifier
                .background(Color.Black)
                .clipToBounds()
                .onSizeChanged { containerSize = it }
                .pointerInput(isControlsLocked, player) {
                    detectTapGestures(
                        onTap = {
                            showControls = !showControls
                        },
                        onDoubleTap = { offset ->
                            if (isControlsLocked || player == null) return@detectTapGestures
                            val isRightSide = offset.x > containerSize.width / 2f
                            val delta = if (isRightSide) 10_000L else -10_000L
                            val target = (player.currentPosition + delta).coerceIn(0L, durationMs.coerceAtLeast(0L))
                            player.seekTo(target)
                            currentPosMs = target
                            seekDeltaMs = delta
                            hudKind = GestureHudKind.SEEK
                        }
                    )
                }
                // Unified conflict-free 2-finger pinch-to-zoom + 1-finger seek/brightness/volume gestures
                .pointerInput(isControlsLocked, player) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (isControlsLocked) return@awaitEachGesture

                        var mode = GestureHudKind.NONE
                        var totalDx = 0f
                        var totalDy = 0f
                        var isLeftZone = down.position.x < containerSize.width / 2f
                        var hasStartedDrag = false
                        var activePointerId = down.id
                        var prevPos = down.position

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) {
                                if (mode == GestureHudKind.SEEK && player != null) {
                                    val target = (seekOriginMs + seekDeltaMs).coerceIn(0L, durationMs.coerceAtLeast(1L))
                                    player.seekTo(target)
                                    currentPosMs = target
                                } else if (mode == GestureHudKind.ZOOM && zoomScale < 1.06f) {
                                    zoomScale = 1f
                                    panOffset = Offset.Zero
                                }
                                hudKind = GestureHudKind.NONE
                                break
                            }

                            if (pressed.size >= 2) {
                                if (mode != GestureHudKind.ZOOM) {
                                    mode = GestureHudKind.ZOOM
                                    seekDeltaMs = 0L
                                    hasStartedDrag = true
                                }
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                if (zoomChange != 1f || (zoomScale > 1.02f && panChange != Offset.Zero)) {
                                    val newZoom = (zoomScale * zoomChange).coerceIn(1f, 4f)
                                    zoomScale = newZoom
                                    if (newZoom <= 1.01f) {
                                        panOffset = Offset.Zero
                                    } else {
                                        val maxPanX = ((newZoom - 1f) * containerSize.width) / 2f
                                        val maxPanY = ((newZoom - 1f) * containerSize.height) / 2f
                                        panOffset = Offset(
                                            x = (panOffset.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                                            y = (panOffset.y + panChange.y).coerceIn(-maxPanY, maxPanY)
                                        )
                                    }
                                    hudKind = GestureHudKind.ZOOM
                                }
                                event.changes.forEach { it.consume() }
                                continue
                            }

                            val change = pressed.firstOrNull { it.id == activePointerId }
                                ?: pressed.first().also {
                                    activePointerId = it.id
                                    prevPos = it.position
                                }

                            if (mode == GestureHudKind.ZOOM) {
                                val dp = change.position - prevPos
                                prevPos = change.position
                                if (zoomScale > 1.02f && dp != Offset.Zero) {
                                    val maxPanX = ((zoomScale - 1f) * containerSize.width) / 2f
                                    val maxPanY = ((zoomScale - 1f) * containerSize.height) / 2f
                                    panOffset = Offset(
                                        x = (panOffset.x + dp.x).coerceIn(-maxPanX, maxPanX),
                                        y = (panOffset.y + dp.y).coerceIn(-maxPanY, maxPanY)
                                    )
                                    change.consume()
                                }
                                continue
                            }

                            val delta = change.position - prevPos
                            prevPos = change.position
                            totalDx += delta.x
                            totalDy += delta.y

                            if (!hasStartedDrag && (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop)) {
                                hasStartedDrag = true
                                if (abs(totalDx) > abs(totalDy)) {
                                    if (player != null) {
                                        mode = GestureHudKind.SEEK
                                        seekOriginMs = player.currentPosition
                                        seekDeltaMs = 0L
                                        hudKind = GestureHudKind.SEEK
                                    }
                                } else {
                                    isLeftZone = down.position.x < containerSize.width / 2f
                                    mode = if (isLeftZone) GestureHudKind.BRIGHTNESS else GestureHudKind.VOLUME
                                    hudKind = mode
                                }
                            }

                            if (hasStartedDrag && mode != GestureHudKind.NONE) {
                                when (mode) {
                                    GestureHudKind.SEEK -> {
                                        val width = containerSize.width.coerceAtLeast(1)
                                        val spanMs = durationMs.coerceAtLeast(60_000L).coerceAtMost(180_000L)
                                        seekDeltaMs += ((delta.x / width) * spanMs).toLong()
                                        change.consume()
                                    }
                                    GestureHudKind.BRIGHTNESS -> {
                                        val h = containerSize.height.coerceAtLeast(1)
                                        val deltaFrac = -delta.y / (h * 0.75f)
                                        brightnessLevel = (brightnessLevel + deltaFrac).coerceIn(0.02f, 1.0f)
                                        activity?.window?.let { w ->
                                            val lp = w.attributes
                                            lp.screenBrightness = brightnessLevel
                                            w.attributes = lp
                                        }
                                        change.consume()
                                    }
                                    GestureHudKind.VOLUME -> {
                                        val h = containerSize.height.coerceAtLeast(1)
                                        val deltaFrac = -delta.y / (h * 0.75f)
                                        virtualVolumePct = (virtualVolumePct + deltaFrac * 150f).coerceIn(0f, 200f)
                                        val basePct = virtualVolumePct.coerceIn(0f, 100f) / 100f
                                        val step = (basePct * maxStreamVol).roundToInt().coerceIn(0, maxStreamVol)
                                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, step, 0)
                                        val boostPct = (virtualVolumePct - 100f).coerceIn(0f, 100f).roundToInt()
                                        AudioEffectsManager.setSoundBoost(boostPct)
                                        change.consume()
                                    }
                                    else -> Unit
                                }
                            }
                        }
                    }
                }
        ) {
            if (player != null) {
                ContentFrame(
                    player = player,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                            translationX = panOffset.x
                            translationY = panOffset.y
                        },
                    contentScale = contentScale
                )
            }

            if (isAudioItem) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF0E1726), Color(0xFF060B14))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 24.dp)
                    ) {
                        Surface(
                            color = CyanAccent.copy(alpha = 0.16f),
                            shape = CircleShape,
                            modifier = Modifier.size(62.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = CyanAccent,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (zoomScale > 1.05f && !showControls && hudKind == GestureHudKind.NONE) {
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clickable {
                            zoomScale = 1f
                            panOffset = Offset.Zero
                        }
                ) {
                    Text(
                        text = "${((zoomScale * 10f).roundToInt() / 10f)}x • Reset",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanAccent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (hudKind != GestureHudKind.NONE) {
                GestureHudOverlay(
                    kind = hudKind,
                    brightnessPct = (brightnessLevel * 100).roundToInt(),
                    volumePct = virtualVolumePct.roundToInt(),
                    zoomScale = zoomScale,
                    seekDeltaMs = seekDeltaMs,
                    targetTimeMs = (seekOriginMs + seekDeltaMs).coerceIn(0L, durationMs.coerceAtLeast(1L)),
                    durationMs = durationMs,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            fitToastText?.let { label ->
                Surface(
                    color = Color.Black.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        color = CyanAccent,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = showResumePrompt,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (isExpanded) 112.dp else 56.dp, start = 12.dp, end = 12.dp)
            ) {
                Surface(
                    color = Color(0xE6111827),
                    shape = RoundedCornerShape(14.dp),
                    tonalElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Resume ${formatTimeMs(initialSavedPosMs)}?",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                resumeHandled = true
                                showResumePrompt = false
                                player?.seekTo(0L)
                                currentPosMs = 0L
                                latestClearPos()
                            }
                        ) {
                            Text("Start Over", color = Color.White.copy(alpha = 0.78f))
                        }
                        Button(
                            onClick = {
                                resumeHandled = true
                                showResumePrompt = false
                                player?.seekTo(initialSavedPosMs)
                                currentPosMs = initialSavedPosMs
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanAccent,
                                contentColor = Color.Black
                            ),
                            modifier = Modifier.testTag("player_resume_yes_button")
                        ) {
                            Text("Resume")
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showControls && (isExpanded || isControlsLocked),
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                if (isControlsLocked) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .let { m ->
                                if (isExpanded) m.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                                else m
                            }
                            .padding(16.dp)
                    ) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.65f),
                            shape = CircleShape,
                            modifier = Modifier.align(Alignment.CenterStart)
                        ) {
                            IconButton(
                                onClick = { isControlsLocked = false },
                                modifier = Modifier.testTag("unlock_controls_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "Unlock player controls",
                                    tint = CyanAccent
                                )
                            }
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Top OSD Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Black.copy(alpha = 0.80f), Color.Transparent)
                                    )
                                )
                                .let { m ->
                                    if (isExpanded) {
                                        m.windowInsetsPadding(
                                            WindowInsets.systemBars
                                                .union(WindowInsets.displayCutout)
                                                .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                                        )
                                    } else m
                                }
                                .padding(horizontal = 4.dp, vertical = if (isExpanded) 8.dp else 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    when {
                                        isLandscape -> {
                                            isLandscape = false
                                            isFullscreen = false
                                        }
                                        isFullscreen -> isFullscreen = false
                                        else -> onBack()
                                    }
                                },
                                modifier = Modifier.testTag("player_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = Color.White
                                )
                            }

                            Text(
                                text = title,
                                style = if (isExpanded) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 4.dp)
                            )

                            IconButton(
                                onClick = onEnterBackgroundPlay,
                                modifier = Modifier.testTag("player_background_play_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Headphones,
                                    contentDescription = "Play in Background",
                                    tint = Color.White
                                )
                            }

                            IconButton(
                                onClick = { showEqSheet = true },
                                modifier = Modifier.testTag("player_eq_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Equalizer,
                                    contentDescription = "Equalizer and Sound Boost",
                                    tint = if (fxState.soundBoostPercent > 0) CyanAccent else Color.White
                                )
                            }
                        }

                        // Center Play/Pause + Quick Seek (+ Prev/Next in playlist)
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalArrangement = Arrangement.spacedBy(if (isExpanded) 24.dp else 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (currentPlaylistIndex > 0) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.50f),
                                    shape = CircleShape
                                ) {
                                    IconButton(
                                        onClick = { onSelectPlaylistItem(playlistItems[currentPlaylistIndex - 1]) },
                                        modifier = Modifier.testTag("player_prev_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SkipPrevious,
                                            contentDescription = "Previous track",
                                            tint = Color.White
                                        )
                                    }
                                }
                            }

                            Surface(
                                color = Color.Black.copy(alpha = 0.50f),
                                shape = CircleShape
                            ) {
                                IconButton(
                                    onClick = {
                                        player?.let {
                                            it.seekTo((it.currentPosition - 10_000L).coerceAtLeast(0L))
                                        }
                                    },
                                    modifier = Modifier.testTag("player_rewind_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Replay10,
                                        contentDescription = "Rewind 10 seconds",
                                        tint = Color.White,
                                        modifier = Modifier.size(if (isExpanded) 28.dp else 24.dp)
                                    )
                                }
                            }

                            Surface(
                                color = CyanAccent.copy(alpha = 0.90f),
                                shape = CircleShape
                            ) {
                                IconButton(
                                    onClick = {
                                        player?.let { if (it.isPlaying) it.pause() else it.play() }
                                    },
                                    modifier = Modifier
                                        .size(if (isExpanded) 60.dp else 50.dp)
                                        .testTag("player_play_pause_button")
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isPlaying) "Pause" else "Play",
                                        tint = Color.Black,
                                        modifier = Modifier.size(if (isExpanded) 34.dp else 28.dp)
                                    )
                                }
                            }

                            Surface(
                                color = Color.Black.copy(alpha = 0.50f),
                                shape = CircleShape
                            ) {
                                IconButton(
                                    onClick = {
                                        player?.let {
                                            val target = (it.currentPosition + 10_000L)
                                                .coerceAtMost(durationMs.coerceAtLeast(0L))
                                            it.seekTo(target)
                                        }
                                    },
                                    modifier = Modifier.testTag("player_forward_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Forward10,
                                        contentDescription = "Forward 10 seconds",
                                        tint = Color.White,
                                        modifier = Modifier.size(if (isExpanded) 28.dp else 24.dp)
                                    )
                                }
                            }

                            if (currentPlaylistIndex in 0 until playlistItems.lastIndex) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.50f),
                                    shape = CircleShape
                                ) {
                                    IconButton(
                                        onClick = { onSelectPlaylistItem(playlistItems[currentPlaylistIndex + 1]) },
                                        modifier = Modifier.testTag("player_next_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SkipNext,
                                            contentDescription = "Next track",
                                            tint = Color.White
                                        )
                                    }
                                }
                            }
                        }

                        // Bottom OSD Bar
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                                    )
                                )
                                .let { m ->
                                    if (isExpanded) {
                                        m.windowInsetsPadding(
                                            WindowInsets.systemBars
                                                .union(WindowInsets.displayCutout)
                                                .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                                        )
                                    } else m
                                }
                                .padding(horizontal = 10.dp, vertical = if (isExpanded) 8.dp else 2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = formatTimeMs(if (isScrubbing) scrubPosMs else currentPosMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                                Slider(
                                    value = if (durationMs > 0) {
                                        ((if (isScrubbing) scrubPosMs else currentPosMs).toFloat() / durationMs).coerceIn(0f, 1f)
                                    } else 0f,
                                    onValueChange = { frac ->
                                        isScrubbing = true
                                        scrubPosMs = (frac * durationMs).toLong()
                                    },
                                    onValueChangeFinished = {
                                        player?.seekTo(scrubPosMs)
                                        currentPosMs = scrubPosMs
                                        isScrubbing = false
                                    },
                                    colors = SliderDefaults.colors(
                                        thumbColor = CyanAccent,
                                        activeTrackColor = CyanAccent,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 8.dp)
                                        .height(28.dp)
                                        .testTag("player_seek_slider")
                                )
                                Text(
                                    text = formatTimeMs(durationMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { isControlsLocked = true },
                                    modifier = Modifier.testTag("lock_controls_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LockOpen,
                                        contentDescription = "Lock screen controls",
                                        tint = Color.White
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            val next = when (fitMode) {
                                                ScreenFitMode.FIT_WIDTH -> ScreenFitMode.FIT_HEIGHT
                                                ScreenFitMode.FIT_HEIGHT -> ScreenFitMode.FILL_CROP
                                                ScreenFitMode.FILL_CROP -> ScreenFitMode.FIT_WIDTH
                                            }
                                            fitMode = next
                                            zoomScale = 1f
                                            panOffset = Offset.Zero
                                            fitToastText = next.label.uppercase()
                                            onFitModeChanged(next)
                                        },
                                        modifier = Modifier.testTag("player_fit_mode_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AspectRatio,
                                            contentDescription = "Screen Fit Mode: ${fitMode.label}",
                                            tint = CyanAccent
                                        )
                                    }

                                    // Fullscreen toggle (YouTube style expand/collapse + landscape)
                                    IconButton(
                                        onClick = {
                                            val next = !isExpanded
                                            isFullscreen = next
                                            isLandscape = next
                                        },
                                        modifier = Modifier.testTag("player_orientation_button")
                                    ) {
                                        Icon(
                                            imageVector = if (isExpanded) {
                                                Icons.Rounded.FullscreenExit
                                            } else {
                                                Icons.Rounded.Fullscreen
                                            },
                                            contentDescription = if (isExpanded) "Exit Fullscreen" else "Fullscreen",
                                            tint = Color.White
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            val next = !isLandscape
                                            isLandscape = next
                                            if (next) isFullscreen = true
                                        },
                                        modifier = Modifier.testTag("player_rotate_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ScreenRotation,
                                            contentDescription = "Rotate Orientation",
                                            tint = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (isExpanded) {
        PlayerViewport(viewportModifier = Modifier.fillMaxSize())
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            touching = e.changes.any { it.pressed }
                            if (e.changes.any { it.pressed != it.previousPressed }) touchTick++
                        }
                    }
                }
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Compact 16:9 YouTube-style top docked player
            PlayerViewport(
                viewportModifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            )

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxSize()) {
            androidx.compose.animation.AnimatedVisibility(visible = showControls || !isPlaying) {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column {
            androidx.compose.material3.Slider(
                value = if (durationMs > 0) ((if (isScrubbing) scrubPosMs else currentPosMs).toFloat() / durationMs).coerceIn(0f, 1f) else 0f,
                onValueChange = { isScrubbing = true; scrubPosMs = (it * durationMs).toLong() },
                onValueChangeFinished = { player?.seekTo(scrubPosMs); currentPosMs = scrubPosMs; isScrubbing = false },
                modifier = Modifier.fillMaxWidth().height(28.dp).padding(horizontal = 12.dp)
            )
            Text(
                "${formatTimeMs(currentPosMs)} / ${formatTimeMs(durationMs)}",
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                @Composable
                fun Btn(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: () -> Unit) {
                    IconButton(onClick = on, modifier = Modifier.weight(1f).height(40.dp)) {
                        Icon(icon, label, modifier = Modifier.size(22.dp))
                    }
                }
                Btn(Icons.Rounded.Replay10, "Back 10s") { player?.let { it.seekTo((it.currentPosition - 10_000L).coerceAtLeast(0L)) } }
                Btn(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play") { player?.let { if (it.isPlaying) it.pause() else it.play() } }
                Btn(Icons.Rounded.Forward10, "Forward 10s") { player?.let { it.seekTo((it.currentPosition + 10_000L).coerceAtMost(durationMs.coerceAtLeast(0L))) } }
                Btn(Icons.Rounded.AspectRatio, "Screen fit") {
                    val all = ScreenFitMode.values()
                    fitMode = all[(fitMode.ordinal + 1) % all.size]
                    zoomScale = 1f; panOffset = Offset.Zero
                    fitToastText = fitMode.label.uppercase()
                    onFitModeChanged(fitMode)
                }
                Btn(Icons.Rounded.Headphones, "Background") { onEnterBackgroundPlay() }
                Btn(Icons.Rounded.Equalizer, "Equalizer") { showEqSheet = true }
                Btn(if (autoDim) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Auto black screen") {
                    autoDim = !autoDim
                    uiPrefs.edit().putBoolean("auto_dim", autoDim).apply()
                    fitToastText = if (autoDim) "AUTO BLACK: ON" else "AUTO BLACK: OFF"
                }
                Btn(Icons.Rounded.Fullscreen, "Fullscreen") { isFullscreen = true; isLandscape = true }
            }
            }
            }
            }

            // Folder Playlist Section Below
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlaylistPlay,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = folderLabel.ifBlank { "Folder Playlist" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (playlistItems.isNotEmpty()) {
                                "${playlistItems.size} media files • Pinch video to zoom"
                            } else {
                                "Pinch video to zoom • Tap Fullscreen to expand"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (currentPlaylistIndex > 0) {
                        IconButton(
                            onClick = { onSelectPlaylistItem(playlistItems[currentPlaylistIndex - 1]) },
                            modifier = Modifier.testTag("docked_prev_button")
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous")
                        }
                    }
                    if (currentPlaylistIndex in 0 until playlistItems.lastIndex) {
                        IconButton(
                            onClick = { onSelectPlaylistItem(playlistItems[currentPlaylistIndex + 1]) },
                            modifier = Modifier.testTag("docked_next_button")
                        ) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Next")
                        }
                    }
                }
            }
            HorizontalDivider()

            if (playlistItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Tap the Fullscreen icon on the player to watch in landscape.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("player_folder_playlist")
                ) {
                    items(
                        items = playlistItems,
                        key = { it.id },
                        contentType = { it.mediaKind }
                    ) { item ->
                        val isActive = (currentItemId != null && (item.id == currentItemId || item.pathOrUri == currentItemId)) ||
                            item.name == title
                        val watchedFrac = remember(item.pathOrUri, playbackPositions) {
                            if (storageHelper == null) 0f
                            else {
                                val u = storageHelper.toPlayableUri(item.pathOrUri).toString()
                                val pos = playbackPositions[u]
                                if (pos != null && pos.durationMs > 0L) {
                                    (pos.positionMs.toFloat() / pos.durationMs.toFloat()).coerceIn(0f, 1f)
                                } else 0f
                            }
                        }

                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (isActive) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                }
                            ),
                            border = BorderStroke(
                                width = if (isActive) 1.4.dp else 0.8.dp,
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                }
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectPlaylistItem(item) }
                                .testTag("playlist_item_${item.name}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (storageHelper != null) {
                                    MediaThumbnailBox(
                                        item = item,
                                        storageHelper = storageHelper,
                                        watchedProgress = watchedFrac,
                                        showPlayBadge = isActive,
                                        iconSize = 22.dp,
                                        modifier = Modifier.size(width = 82.dp, height = 50.dp)
                                    )
                                } else {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.size(width = 64.dp, height = 46.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (item.mediaKind == MediaKind.AUDIO) {
                                                    Icons.Rounded.AudioFile
                                                } else {
                                                    Icons.Rounded.PlayArrow
                                                },
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sizeLabel = Formatter.formatShortFileSize(context, item.sizeBytes)
                                    val durLabel = if (item.durationMs > 0L) " • ${formatTimeMs(item.durationMs)}" else ""
                                    Text(
                                        text = "$sizeLabel$durLabel",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (isActive) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "Playing",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
            if (dimmed) Box(Modifier.fillMaxSize().background(Color.Black).clickable { dimmed = false })
            }
        }
    }

    if (showEqSheet) {
        EqualizerSheet(
            onDismiss = { showEqSheet = false },
            onSettingsChanged = onSaveEqSettings
        )
    }
}

@Composable
private fun GestureHudOverlay(
    kind: GestureHudKind,
    brightnessPct: Int,
    volumePct: Int,
    zoomScale: Float,
    seekDeltaMs: Long,
    targetTimeMs: Long,
    durationMs: Long,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.Black.copy(alpha = 0.78f),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        when (kind) {
            GestureHudKind.SEEK -> {
                val sign = if (seekDeltaMs >= 0) "+" else "-"
                val deltaSec = abs(seekDeltaMs) / 1000L
                Column(
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (seekDeltaMs >= 0) Icons.Rounded.FastForward else Icons.Rounded.FastRewind,
                        contentDescription = null,
                        tint = CyanAccent
                    )
                    Text(
                        text = "${formatTimeMs(targetTimeMs)} / ${formatTimeMs(durationMs)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = "[$sign${deltaSec}s]",
                        style = MaterialTheme.typography.labelMedium,
                        color = CyanAccent
                    )
                }
            }

            GestureHudKind.BRIGHTNESS -> {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BrightnessHigh,
                        contentDescription = null,
                        tint = CyanAccent
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Brightness  $brightnessPct%",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                        LinearProgressIndicator(
                            progress = { (brightnessPct / 100f).coerceIn(0f, 1f) },
                            color = CyanAccent,
                            trackColor = Color.White.copy(alpha = 0.2f),
                            modifier = Modifier
                                .width(110.dp)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    }
                }
            }

            GestureHudKind.VOLUME -> {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VolumeUp,
                        contentDescription = null,
                        tint = if (volumePct > 100) MaterialTheme.colorScheme.tertiary else CyanAccent
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (volumePct > 100) "Boost  $volumePct%" else "Volume  $volumePct%",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        LinearProgressIndicator(
                            progress = { (volumePct / 200f).coerceIn(0f, 1f) },
                            color = if (volumePct > 100) MaterialTheme.colorScheme.tertiary else CyanAccent,
                            trackColor = Color.White.copy(alpha = 0.2f),
                            modifier = Modifier
                                .width(110.dp)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    }
                }
            }

            GestureHudKind.ZOOM -> {
                val pct = (zoomScale * 100f).roundToInt()
                val labelX = (zoomScale * 10f).roundToInt() / 10f
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ZoomIn,
                        contentDescription = null,
                        tint = CyanAccent
                    )
                    Text(
                        text = "Zoom  ${labelX}x ($pct%)",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            GestureHudKind.NONE -> Unit
        }
    }
}

fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0) {
        String.format("%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format("%02d:%02d", mins, secs)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
