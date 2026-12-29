@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package net.wi7.chaosglotze.player

import android.os.SystemClock
import android.view.KeyEvent
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Size
import coil3.toBitmap
import kotlinx.coroutines.delay
import net.wi7.chaosglotze.LocalContainer
import net.wi7.chaosglotze.R
import net.wi7.chaosglotze.data.Frames
import net.wi7.chaosglotze.data.Library
import net.wi7.chaosglotze.data.MediaApi
import net.wi7.chaosglotze.data.Playable
import net.wi7.chaosglotze.data.Playables
import net.wi7.chaosglotze.data.Source
import net.wi7.chaosglotze.data.Version
import net.wi7.chaosglotze.nav.PlayRequest
import net.wi7.chaosglotze.ui.LocalLibrary
import net.wi7.chaosglotze.ui.MenuRow
import net.wi7.chaosglotze.ui.QButton
import net.wi7.chaosglotze.ui.QDialog
import net.wi7.chaosglotze.ui.QType
import net.wi7.chaosglotze.ui.languageName
import net.wi7.chaosglotze.ui.rememberLoad

/** Turns a request into files and the position to start at. */
internal suspend fun resolve(request: PlayRequest, api: MediaApi, library: Library): Playable = when (request) {
    is PlayRequest.Talk -> {
        val event = api.event(request.event.guid)
        val saved = library.data.value.progress[event.guid]?.takeIf { !it.watched }?.seconds
        Playables.ofEvent(event, event.speakers, PlayerLogic.startSeconds(request.startSeconds, saved, event.seconds))
    }
    is PlayRequest.Live -> Playables.ofRoom(request.conference, request.room)
    is PlayRequest.Relive -> Playables.ofRelive(request.talk).let { it.copy(startSeconds = library.data.value.positions[it.key] ?: it.startSeconds) }
}

/** Full-screen player for talks, live streams and ReLive. */
@Composable
fun PlayerScreen(request: PlayRequest, onExit: () -> Unit) {
    val container = LocalContainer.current
    var playable by remember(request) { mutableStateOf<Playable?>(null) }
    var failed by remember(request) { mutableStateOf(false) }
    var attempt by remember(request) { mutableIntStateOf(0) }
    LaunchedEffect(request, attempt) {
        runCatching { resolve(request, container.api, container.library) }.onSuccess { playable = it }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it else failed = true }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val p = playable
        when {
            failed -> Message(stringResource(R.string.player_error), onRetry = { failed = false; playable = null; attempt++ }, onExit)
            p == null -> Message(stringResource(R.string.player_loading), null, onExit)
            p.versions.isEmpty() -> Message(stringResource(R.string.player_error_none), null, onExit)
            else -> PlayerContent(p, container.library, onFailed = { failed = true }, onExit)
        }
    }
}

@Composable
private fun Message(text: String, onRetry: (() -> Unit)?, onExit: () -> Unit) {
    BackHandler(onBack = onExit)
    val focus = remember(onRetry != null) { FocusRequester() }
    Column(
        Modifier.fillMaxSize().padding(80.dp).then(if (onRetry == null) Modifier.focusRequester(focus).focusable() else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
    ) {
        Text(text, color = Color.White, textAlign = TextAlign.Center, style = QType.body.copy(fontSize = 18.sp, lineHeight = 25.sp))
        if (onRetry != null) QButton(stringResource(R.string.retry), onRetry, Modifier.focusRequester(focus), R.drawable.ic_refresh, primary = true)
    }
    LaunchedEffect(focus) { runCatching { focus.requestFocus() } }
}

private fun mediaItem(p: Playable, source: Source): MediaItem = MediaItem.Builder().setUri(source.url).setMimeType(source.mimeType)
    .setSubtitleConfigurations(
        p.subtitles.map { MediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse(it.url)).setMimeType(it.mimeType).setLanguage(it.language).build() },
    ).build()

private enum class Chooser { AUDIO, SUBTITLES, QUALITY, SPEED }

private class Option(val title: String, val selected: Boolean, val badge: String? = null, val onClick: () -> Unit)

@Composable
private fun PlayerContent(p: Playable, library: Library, onFailed: () -> Unit, onExit: () -> Unit) {
    val context = LocalContext.current
    val saved = LocalLibrary.current
    // The settings decide how a video starts; a choice in the player only counts for this video.
    val start = remember(p) { Playables.start(p, saved.audioLanguages) }
    var version by remember(p) { mutableStateOf(start.first) }
    var audioLanguage by remember(p) { mutableStateOf(start.second) }
    var height by remember(p) { mutableStateOf<Int?>(null) }
    var speed by remember(p) { mutableStateOf(1f) }
    var tracks by remember(p) { mutableStateOf(Tracks.EMPTY) }
    var playing by remember(p) { mutableStateOf(true) }
    var positionMs by remember(p) { mutableLongStateOf(p.startSeconds * 1000) }
    var durationMs by remember(p) { mutableLongStateOf(p.durationSeconds * 1000) }
    var osdVisible by remember { mutableStateOf(true) }
    var lastInteraction by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    var barFocused by remember { mutableStateOf(false) }
    var press by remember { mutableStateOf<SeekAccelerator.Press?>(null) }
    var hint by remember { mutableStateOf<String?>(null) }
    var chooser by remember { mutableStateOf<Chooser?>(null) }
    var retries by remember(p) { mutableIntStateOf(0) }
    var retryTick by remember(p) { mutableIntStateOf(0) }
    val playPauseFocus = remember { FocusRequester() }
    val barFocus = remember { FocusRequester() }
    val accelerator = remember { SeekAccelerator() }

    val source = PlayerLogic.pickSource(version, height)
    var loaded by remember(p) { mutableStateOf(source) }
    val player = remember(p) {
        // TVs usually have enough bandwidth: start in full quality, the player still steps down when it has to.
        val bandwidth = DefaultBandwidthMeter.Builder(context).setInitialBitrateEstimate(12_000_000).build()
        ExoPlayer.Builder(context).setBandwidthMeter(bandwidth).setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .setHandleAudioBecomingNoisy(true).build().apply {
                if (p.live) setMediaItem(mediaItem(p, source)) else setMediaItem(mediaItem(p, source), p.startSeconds * 1000)
                playWhenReady = true
                prepare()
            }
    }

    /** End of what can be reached: the live edge for streams, otherwise the length. */
    fun endMs(): Long {
        if (!p.live) return if (player.duration != C.TIME_UNSET) player.duration else durationMs
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return player.currentPosition
        val edge = timeline.getWindow(player.currentMediaItemIndex, Timeline.Window()).defaultPositionMs
        return maxOf(edge, player.currentPosition)
    }

    fun save() {
        if (p.live || player.playbackState == Player.STATE_IDLE) return
        val seconds = player.currentPosition / 1000
        val event = p.event
        if (event != null) library.savePosition(event, seconds, endMs() / 1000) else library.savePosition(p.key, seconds)
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) { playing = playWhenReady }
            override fun onTracksChanged(t: Tracks) { tracks = t }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) retries = 0
                if (state == Player.STATE_ENDED) {
                    save()
                    playing = false
                    osdVisible = true
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    player.seekToDefaultPosition()
                    player.prepare()
                } else if (retries < PlayerLogic.MAX_RETRIES) {
                    // The CDN sends every request to a random mirror, so another try often helps.
                    retries++
                    retryTick++
                } else {
                    onFailed()
                }
            }
        }
        player.addListener(listener)
        onDispose {
            save()
            player.removeListener(listener)
            player.release()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        save()
        player.pause()
    }
    LaunchedEffect(retryTick) {
        if (retryTick > 0) {
            delay(PlayerLogic.retryDelayMs(retries - 1))
            player.prepare()
        }
    }
    LaunchedEffect(speed, player) { player.setPlaybackSpeed(speed) }
    LaunchedEffect(source, player) {
        if (source == loaded) return@LaunchedEffect
        loaded = source
        if (p.live) player.setMediaItem(mediaItem(p, source)) else player.setMediaItem(mediaItem(p, source), player.currentPosition)
        player.prepare()
    }
    LaunchedEffect(audioLanguage, saved.subtitleLanguage, player) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setPreferredAudioLanguages(*listOfNotNull(audioLanguage, p.event?.let(Playables::originalLanguage)).distinct().toTypedArray())
            .setPreferredTextLanguage(saved.subtitleLanguage)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, saved.subtitleLanguage == null)
            .build()
    }
    // Adaptive streams: fix (or release) the video track.
    LaunchedEffect(height, tracks, player) { if (version.sources.size < 2) applyHeight(player, tracks, height) }
    LaunchedEffect(player) {
        while (true) {
            durationMs = endMs()
            if (press == null) positionMs = player.currentPosition
            delay(250)
        }
    }
    LaunchedEffect(player) {
        while (true) {
            delay(PlayerLogic.SAVE_INTERVAL_MS)
            if (player.isPlaying) save()
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(200)
            if (osdVisible && press == null && chooser == null && PlayerLogic.shouldHideOsd(playing, lastInteraction, SystemClock.uptimeMillis())) osdVisible = false
        }
    }
    LaunchedEffect(hint) { if (hint != null) { delay(1200); hint = null } }
    LaunchedEffect(Unit) { runCatching { playPauseFocus.requestFocus() } }

    fun touch() { lastInteraction = SystemClock.uptimeMillis(); osdVisible = true }
    fun togglePlay() {
        when {
            player.playbackState == Player.STATE_ENDED -> { player.seekTo(0); player.play() }
            player.playWhenReady -> { player.pause(); save() }
            else -> player.play()
        }
        touch()
    }
    fun seekTo(seconds: Long) {
        val end = endMs()
        // At the live edge the player's own default position is safer than a fixed one.
        if (p.live && seconds * 1000 >= end - PlayerLogic.LIVE_TOLERANCE_SECONDS * 1000) player.seekToDefaultPosition() else player.seekTo(seconds * 1000)
        positionMs = (seconds * 1000).coerceAtMost(end)
    }
    fun endSeek() {
        val s = press ?: return
        val target = accelerator.release(s, endMs() / 1000)
        press = null
        seekTo(target)
        hint = PlayerLogic.seekHint(target - s.basePositionSeconds, null)
        touch()
    }
    fun seekKey(direction: Int, down: Boolean, repeat: Boolean) {
        if (!down) { endSeek(); return }
        touch()
        // So the next tap seeks again instead of moving to a button.
        if (!barFocused) runCatching { barFocus.requestFocus() }
        if (press != null && press?.direction != direction) endSeek()
        val now = SystemClock.uptimeMillis()
        val s = press
        if (s == null) press = accelerator.start(direction, now, player.currentPosition / 1000) else if (repeat) press = accelerator.repeat(s, now)
    }

    // Back first hides the controls; only Back without controls leaves the video.
    BackHandler {
        if (osdVisible && playing) { endSeek(); osdVisible = false } else onExit()
    }

    val end = durationMs / 1000
    val s = press?.takeIf { it.scrubbing }
    val shown = if (s != null) (s.basePositionSeconds + s.deltaSeconds).coerceIn(0, end) else positionMs / 1000
    val label = if (s != null) PlayerLogic.seekHint(s.deltaSeconds, stepLabel(s.stepSeconds)) else hint
    val preview = rememberPreview(p, if (label != null) shown else null)

    // ---- Choices
    val audioTracks = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }
    val multiAudio = audioTracks.size > 1 && audioTracks.map { it.getTrackFormat(0).language }.distinct().size > 1
    val original = p.event?.let(Playables::originalLanguage)?.let(Util::normalizeLanguageCode)
    val ov = stringResource(R.string.original_version)
    fun badge(language: String?) = if (original != null && language?.let(Util::normalizeLanguageCode) == original) ov else null
    val audioOptions = buildList {
        if (multiAudio) audioTracks.forEach { g ->
            val language = g.getTrackFormat(0).language
            add(Option(language?.let(::languageName) ?: g.getTrackFormat(0).label ?: "?", g.isSelected, badge(language)) { audioLanguage = language })
        }
        p.versions.forEach { v ->
            if (v == version && multiAudio) return@forEach
            add(Option(versionName(v), v == version && !multiAudio, if (v.kind == Version.Kind.TALK) badge(v.label) else null) { version = v })
        }
    }
    val heights = if (version.sources.size > 1) version.sources.mapNotNull { it.height } else videoHeights(tracks)
    val auto = stringResource(R.string.player_quality_auto)
    val qualityOptions = if (heights.size < 2) emptyList() else
        listOf(Option(auto, height == null) { height = null }) + heights.map { h -> Option("${h}p", height == h) { height = h } }
    val wantedText = saved.subtitleLanguage?.let(Util::normalizeLanguageCode)
    val textOff = stringResource(R.string.player_off)
    val subtitleOptions = if (p.subtitles.isEmpty()) emptyList() else
        listOf(Option(textOff, p.subtitles.none { Util.normalizeLanguageCode(it.language) == wantedText }) { library.setSubtitleLanguage(null) }) +
            p.subtitles.map { t -> Option(languageName(t.language), Util.normalizeLanguageCode(t.language) == wantedText) { library.setSubtitleLanguage(t.language) } }
    val speedLabel = PlayerLogic.formatSpeed(speed)

    val open: (Chooser) -> (() -> Unit) = { { chooser = it; touch() } }
    val event = p.event
    val buttons = buildList {
        if (!p.live) add(OsdButton(R.drawable.ic_speed, stringResource(R.string.player_speed, speedLabel), open(Chooser.SPEED)))
        if (audioOptions.size > 1) add(OsdButton(R.drawable.ic_translate, stringResource(R.string.player_audio), open(Chooser.AUDIO)))
        if (subtitleOptions.isNotEmpty()) add(OsdButton(R.drawable.ic_closed_caption, stringResource(R.string.player_subtitles), open(Chooser.SUBTITLES)))
        if (qualityOptions.isNotEmpty()) add(OsdButton(R.drawable.ic_hd, stringResource(R.string.player_quality), open(Chooser.QUALITY)))
        if (event != null) {
            val marked = saved.isBookmarked(event.guid)
            add(OsdButton(if (marked) R.drawable.ic_bookmark_fill else R.drawable.ic_bookmark, stringResource(if (marked) R.string.talk_bookmarked else R.string.talk_bookmark)) { library.toggleBookmark(event); touch() })
        }
    }
    val model = OsdModel(
        context = if (p.live) stringResource(R.string.player_live) + " · " + p.context else p.context,
        place = "",
        info = listOfNotNull(
            audioOptions.firstOrNull { it.selected }?.title?.takeIf { audioOptions.size > 1 },
            tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }?.let { g -> (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let { g.getTrackFormat(it).height } }?.takeIf { it > 0 }?.let { "${it}p" },
            speedLabel.takeIf { speed != 1f },
        ).joinToString(" · "),
        title = p.title, subLine = p.subLine, live = p.live, positionSeconds = shown, durationSeconds = end, playing = playing,
        seekHint = label, timelineUrl = event?.timelineUrl, preview = preview,
        onBackToLive = if (p.live && end - shown > PlayerLogic.LIVE_TOLERANCE_SECONDS) ({ player.seekToDefaultPosition(); player.play(); touch(); runCatching { playPauseFocus.requestFocus() } }) else null,
        buttons = buttons,
    )

    val alpha by animateFloatAsState(if (osdVisible) 1f else 0f, label = "osd")
    Box(
        Modifier.fillMaxSize().onPreviewKeyEvent { e ->
            val code = e.nativeKeyEvent.keyCode
            val down = e.type == KeyEventType.KeyDown
            val first = down && e.nativeKeyEvent.repeatCount == 0
            val seek = when (code) {
                KeyEvent.KEYCODE_DPAD_LEFT -> if (barFocused || !osdVisible || press != null) -1 else 0
                KeyEvent.KEYCODE_DPAD_RIGHT -> if (barFocused || !osdVisible || press != null) 1 else 0
                KeyEvent.KEYCODE_MEDIA_REWIND -> -1
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> 1
                else -> 0
            }
            when {
                code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE -> false
                code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { if (first) togglePlay(); true }
                code == KeyEvent.KEYCODE_MEDIA_PLAY -> { if (first && !player.playWhenReady) togglePlay(); true }
                code == KeyEvent.KEYCODE_MEDIA_PAUSE || code == KeyEvent.KEYCODE_MEDIA_STOP -> { if (first && player.playWhenReady) togglePlay(); true }
                seek != 0 -> { seekKey(seek, down, e.nativeKeyEvent.repeatCount > 0); true }
                !osdVisible -> {
                    // The first key only reveals the controls; it never reaches an invisible button.
                    if (down) {
                        touch()
                        if (first && code in OK_KEYS) togglePlay()
                        runCatching { playPauseFocus.requestFocus() }
                    }
                    true
                }
                else -> { if (down) touch(); false }
            }
        },
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    useController = false
                    // Otherwise Android 14 shows the video in the wrong size inside Compose.
                    setEnableComposeSurfaceSyncWorkaround(true)
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    isFocusable = false
                    isFocusableInTouchMode = false
                }
            },
            update = { view ->
                view.player = player
                view.keepScreenOn = playing
                // Keep subtitles clear of the overscan edge, and above the controls while they are shown.
                view.subtitleView?.setBottomPaddingFraction(if (osdVisible) 0.42f else 0.1f)
            },
        )
        PlayerShade(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha })
        PlayerOsd(model, ::togglePlay, { barFocused = it }, playPauseFocus, Modifier.graphicsLayer { this.alpha = alpha }, barFocus)
    }
    val close = { chooser = null; touch() }
    when (chooser) {
        Chooser.AUDIO -> ChoiceDialog(stringResource(R.string.player_audio), audioOptions, close)
        Chooser.SUBTITLES -> ChoiceDialog(stringResource(R.string.player_subtitles), subtitleOptions, close)
        Chooser.QUALITY -> ChoiceDialog(stringResource(R.string.player_quality), qualityOptions, close)
        Chooser.SPEED -> ChoiceDialog(stringResource(R.string.player_speed_title), PlayerLogic.SPEEDS.map { v -> Option(PlayerLogic.formatSpeed(v), v == speed) { speed = v } }, close)
        null -> Unit
    }
}

private val OK_KEYS = setOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER)

@Composable
private fun ChoiceDialog(title: String, options: List<Option>, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    val start = options.indexOfFirst { it.selected }.coerceAtLeast(0)
    QDialog(title, null, onClose, initialFocus = focus) {
        options.forEachIndexed { i, o ->
            MenuRow(o.title, { onClose(); if (!o.selected) o.onClick() }, if (i == start) Modifier.focusRequester(focus) else Modifier, if (o.selected) R.drawable.ic_check else null, badge = o.badge)
        }
    }
}

/** Preview frame for the seek target; keeps the last sheet until the next one is there. */
@Composable
private fun rememberPreview(p: Playable, atSeconds: Long?): Preview? {
    val event = p.event ?: return null
    if (event.thumbnailsUrl == null) return null
    val api = LocalContainer.current.api
    val context = LocalContext.current
    val frames = rememberLoad("frames:${event.guid}") { api.frames(event) }.value.orEmpty()
    val frame = atSeconds?.let { Frames.at(frames, it * 1000) }
    val sheet by produceState<Pair<String, ImageBitmap>?>(null, frame?.sheetUrl) {
        val url = frame?.sheetUrl ?: return@produceState
        if (value?.first == url) return@produceState
        val request = ImageRequest.Builder(context).data(url).size(Size.ORIGINAL).build()
        (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.let { value = url to it.image.toBitmap().asImageBitmap() }
    }
    val current = sheet ?: return null
    if (frame == null || current.first != frame.sheetUrl) return null
    return Preview(current.second, frame)
}

@Composable
private fun versionName(v: Version): String = when (v.kind) {
    Version.Kind.SLIDES -> stringResource(R.string.player_version_slides) + languageName(v.label).let { if (it.isBlank()) "" else " ($it)" }
    Version.Kind.AUDIO -> stringResource(R.string.player_version_audio)
    else -> languageName(v.label).ifBlank { stringResource(R.string.player_version_original) }
}

@Composable
private fun stepLabel(seconds: Int): String =
    if (seconds < 60) stringResource(R.string.player_step_seconds, seconds) else stringResource(R.string.player_step_minutes, seconds / 60)

/** Heights of all playable video tracks, best first. */
private fun videoHeights(tracks: Tracks): List<Int> = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
    .flatMap { g -> (0 until g.length).filter { g.isTrackSupported(it) }.map { g.getTrackFormat(it).height } }
    .filter { it > 0 }.distinct().sortedDescending()

/** Fixes the video track of an adaptive stream to [height], or gives the choice back to the player for null. */
private fun applyHeight(player: ExoPlayer, tracks: Tracks, height: Int?) {
    val params = player.trackSelectionParameters
    if (height == null) {
        if (params.overrides.keys.any { it.type == C.TRACK_TYPE_VIDEO }) {
            player.trackSelectionParameters = params.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO).build()
        }
        return
    }
    for (group in tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }) {
        val indexes = (0 until group.length).filter { group.isTrackSupported(it) && group.getTrackFormat(it).height == height }
        if (indexes.isEmpty()) continue
        val override = TrackSelectionOverride(group.mediaTrackGroup, indexes)
        if (params.overrides[group.mediaTrackGroup] != override) player.trackSelectionParameters = params.buildUpon().setOverrideForType(override).build()
        return
    }
}
