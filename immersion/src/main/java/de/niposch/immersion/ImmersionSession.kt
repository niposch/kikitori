package de.niposch.immersion

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo
import de.niposch.yomitori.Protocol
import java.util.concurrent.Callable
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicInteger

/** The immersion mode of one player screen: its lines, its views, and what playback does at a line's end. */
internal class ImmersionSession(
    private val activity: Activity,
    private val player: ExoPlayer,
    private val videoArea: ViewGroup,
    private val watchArea: ViewGroup,
    private val controls: View,
    private val stockSubtitles: View?,
    /** A finger on the video has it at 2×, the app's own doing */
    private val holdsSpeed: Callable<Boolean>,
) {
    val settings = Settings(activity)
    private var on = settings.enabled
    var track: Track? = null
        private set
    private var second: Track? = null
    private var video: MediaItemFormatInfo? = null
    private var follower = LineFollower(emptyList())
    var repeating = false
        private set

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newCachedThreadPool()
    @Volatile private var generation = 0
    private var offset = 0L
    private var held = -1 // the line paused after, which stays on screen
    private var resumed = true
    val inFront get() = resumed
    private var normalSpeed: Float? = null
    private var selected: IntRange? = null
    private var lookedUpWhilePlaying = false
    private var lookedUpFrom: Long? = null // where the line begins that was being said then
    private var lookedUpFrame: Bitmap? = null // what the video showed then
    private var inSettings = false // to play on when back from them
    private var away = false // in the dictionary, to play on when back
    private var catchUp: CatchUp? = null

    private val screen = activity.findViewById<ViewGroup>(android.R.id.content)
    private val overlay = SubtitleOverlay(activity, this)
    /** The transcript under the video, on a tab next to the app's page, and beside it in full screen */
    private var below = TranscriptPanel(activity, this, dark = false)
    private var tabs = WatchTabs(activity, onPick = ::pickTab, onMore = ::showMenu)
    private var ready = ReadyPanel(activity, this)
    private var picked = Tab.LINES
    private val beside = TranscriptPanel(activity, this, dark = true) { toggleSidePanel() }
    private val panels get() = listOf(below, beside)
    private val buttons = PlayerButtons(controls, this)
    /** Over the video while a line is heard out for its card */
    private val still = ImageView(activity).apply { visibility = View.GONE; setBackgroundColor(0xFF000000.toInt()) }

    private val tick = object : Runnable {
        override fun run() {
            // Turned from one landscape to the other, which the app isn't told of
            if (camera() != placedCamera) place()
            follow()
            main.postDelayed(this, if (player.isPlaying) 40 else 200)
        }
    }

    private val listener = object : Player.Listener {
        override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
            if (reason != Player.DISCONTINUITY_REASON_SEEK || catchUp != null) return
            if (!seeking) { // moved by hand: that's where to go on
                before = null
                momentEnd = null
            }
            held = -1
            follower.reset()
        }
        override fun onPlayWhenReadyChanged(play: Boolean, reason: Int) {
            if (play) held = -1
            if (play && momentEnd == null && catchUp == null) before = null // played by hand: it goes on from there
            showPlaying()
        }
        override fun onPlaybackStateChanged(state: Int) = showPlaying()
    }

    /** Full screen isn't always a turned phone: an upright video fills an upright screen, and a tablet doesn't turn */
    private val resized = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> if (fullScreen != placedFullScreen) main.post(::place) }
    private var placedFullScreen = false

    /** A tap on one of the other lines, while Yomitori is over them: looked up as if it had come here. The name is only known to the Yomitori it's sent to */
    private val tapAction = "de.niposch.kikitori.TAP." + UUID.randomUUID()
    private val taps = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!away) return
            val x = intent.getIntExtra(Protocol.Extra.X, -1)
            val y = intent.getIntExtra(Protocol.Extra.Y, -1)
            val line = lines().firstOrNull { it.visibleBounds()?.contains(x, y) == true } ?: return
            val at = IntArray(2).also(line::getLocationOnScreen)
            line.onCharacter?.invoke(line.characterAt((x - at[0]).toFloat(), (y - at[1]).toFloat()) ?: return)
        }
    }

    init {
        videoArea.addView(still, FrameLayout.LayoutParams(-1, -1).apply { gravity = Gravity.CENTER })
        videoArea.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        watchArea.clipToPadding = false
        addUnderVideo()
        videoArea.addOnLayoutChangeListener(resized)
        // Over the whole screen rather than in the video's box, whose swipes would take the list's
        screen.addView(beside, FrameLayout.LayoutParams(0, -1, Gravity.END))
        player.addListener(listener)
        listenForTaps()
        showPlaying()
        place()
        main.post(tick)
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private fun listenForTaps() {
        if (Build.VERSION.SDK_INT >= 33) activity.registerReceiver(taps, IntentFilter(tapAction), Context.RECEIVER_NOT_EXPORTED)
        else activity.registerReceiver(taps, IntentFilter(tapAction))
    }

    private fun addUnderVideo() {
        below.visibility = View.GONE
        watchArea.addView(below, FrameLayout.LayoutParams(-1, -1))
        ready.shown(false)
        watchArea.addView(ready, FrameLayout.LayoutParams(-1, -1))
        // In the room that place() keeps free above the page
        watchArea.addView(tabs, FrameLayout.LayoutParams(-1, tabs.dp(TABS_DP)).apply { topMargin = -tabs.dp(TABS_DP) })
    }

    /** Between light and dark: what's under the video goes at once, and comes back in the new colours when the app's page has them */
    fun recolour() {
        val said = below.said
        for (view in listOf(below, ready, tabs)) watchArea.removeView(view)
        ready = ReadyPanel(activity, this)
        below = TranscriptPanel(activity, this, dark = false).apply { showTrack(said) }
        tabs = WatchTabs(activity, onPick = ::pickTab, onMore = ::showMenu)
        main.post {
            addUnderVideo()
            showPlaying()
            showReady()
            place()
        }
    }

    fun close() {
        generation++
        generation++
        ImmersionActivity.over = null
        endCatchUp(cancelled = true)
        slowDown()
        main.removeCallbacksAndMessages(null)
        player.removeListener(listener)
        activity.unregisterReceiver(taps)
        stockSubtitles?.alpha = 1f
        buttons.remove()
        for (view in listOf(still, overlay)) videoArea.removeView(view)
        videoArea.removeOnLayoutChangeListener(resized)
        for (view in listOf(below, ready, tabs)) watchArea.removeView(view)
        watchArea.setPadding(0, 0, 0, 0)
        letSleep()
        screen.removeView(beside)
        videoArea.setPadding(0, 0, 0, 0)
        worker.shutdown()
    }

    // ---- The lines ----

    fun open(info: MediaItemFormatInfo) {
        // The same video opened again after a hiccup keeps its lines
        if (info.videoId == video?.videoId && track != null) return
        if (info.videoId != video?.videoId) {
            picked = Tab.LINES
            language = null
        }
        video = info
        load()
    }

    fun retry() { if (track == null) load() }

    fun toggleMode() {
        settings.enabled = !settings.enabled
        load()
        Toast.makeText(activity, if (settings.enabled) R.string.immersion_is_on else R.string.immersion_is_off, Toast.LENGTH_SHORT).show()
    }

    private fun load() {
        on = settings.enabled
        slowDown()
        val info = video ?: return place()
        val now = ++generation
        track = null
        second = null
        untranslated = false
        failedAt = 0
        lookedUpFrom = null
        selected = null
        held = -1
        repeating = false
        forgetReady()
        offset = settings.offset(info.videoId.orEmpty())
        follower = LineFollower(emptyList())
        Immersion.sink?.memory?.clear()
        languages = if (info.isLive) emptyList() else CaptionLoader.languages(info.subtitles, settings.learned, info.title.orEmpty() + "\n" + info.description.orEmpty().take(ABOUT))
        if (language !in languages) language = languages.firstOrNull()
        val source = if (settings.enabled && !info.isLive) language?.let { CaptionLoader.pick(info.subtitles, it) } else null
        Log.d(TAG, "video ${info.videoId}: ${info.subtitles?.size ?: 0} caption tracks, ${settings.learned}: $language ${source?.let { if (it.automatic) "automatic" else "by people" } ?: "none"}")
        panels.forEach { it.showTrack(activity.getString(R.string.immersion_loading)) }
        available = source != null
        lacking = source == null && settings.enabled && !info.isLive
        place()
        if (source == null) return
        worker.execute {
            val began = SystemClock.uptimeMillis()
            val loaded = runCatching { CaptionLoader.load(source) }.onFailure { Log.w(TAG, "Captions failed", it) }
            main.post { if (now == generation) loaded(loaded.getOrNull()?.takeIf { it.cues.isNotEmpty() }) }
            Log.d(TAG, "captions took ${SystemClock.uptimeMillis() - began} ms")
            val other = CaptionLoader.pickTranslation(info.subtitles, source, settings.translation) ?: return@execute
            val translated = RETRIES_MS.firstNotNullOfOrNull { wait ->
                Thread.sleep(wait)
                if (now != generation) return@execute
                runCatching { CaptionLoader.load(other) }.onFailure { Log.w(TAG, "Translation failed: $it") }.getOrNull()
            }
            if (translated != null || !translateInYomitori(now, loaded.getOrNull() ?: return@execute, other.language)) main.post { if (now == generation) translated(translated) }
        }
    }

    private fun translated(translation: Track?) {
        second = translation
        untranslated = translation == null
        if (track != null) panels.forEach { it.say(description()) }
        panels.forEach { it.showLines() }
        overlay.show(shownLine(), controlsShown(), again = true)
    }

    /** YouTube didn't: line by line on the phone, from the one being said on. False if Yomitori can't */
    private fun translateInYomitori(now: Int, lines: Track, language: String): Boolean {
        val yomitori = Yomitori.inUse(activity)?.takeIf { it.fit == Yomitori.Fit.FITS && it.knows(lines.language) } ?: return false
        val done = ArrayList<Cue>()
        val at = AtomicInteger()
        val asked = CountDownLatch(1)
        main.post { at.set(lines.lastStarted(lineTime()).coerceAtLeast(0)); asked.countDown() }
        asked.await()
        for (batch in (lines.cues.drop(at.get()) + lines.cues.take(at.get())).chunked(AT_ONCE)) {
            if (now != generation) return true
            val texts = yomitori.translate(activity.applicationContext, batch.map { it.text }, lines.language, language) ?: return done.isNotEmpty()
            batch.zip(texts) { cue, text -> done += cue.copy(text = text) }
            val soFar = Track(done.toList(), language, automatic = true)
            main.post { if (now == generation) translated(soFar) }
        }
        Log.d(TAG, "${done.size} lines translated by Yomitori")
        return done.isNotEmpty()
    }

    /** The languages learned that this video has lines in, and the one shown */
    private var languages = emptyList<String>()
    private var language: String? = null

    private var available = false
    /** The video has no lines in the language being learned */
    var lacking = false
        private set
    private var failedAt = 0L
    /** There are lines, but they didn't load */
    val failed get() = failedAt > 0
    val justFailed get() = failed && SystemClock.uptimeMillis() - failedAt < FAILED_SHOWN_MS
    private var untranslated = false // YouTube refused its translation

    /** What's above the lines: whether people wrote them, or how many are held together */
    private fun description(): String {
        selected?.let { return activity.getString(R.string.immersion_selected, it.last - it.first + 1) }
        val track = track ?: return ""
        val about = activity.getString(if (track.automatic) R.string.immersion_automatic else R.string.immersion_human, Settings.nameOf(track.language))
        return if (untranslated) about + " · " + activity.getString(R.string.immersion_untranslated) else about
    }

    private fun loaded(track: Track?) {
        this.track = track
        if (track == null) {
            failedAt = SystemClock.uptimeMillis()
            panels.forEach { it.say(activity.getString(R.string.immersion_failed)) }
            return place()
        }
        Log.d(TAG, "${track.cues.size} lines, longest gap after " + track.cues.zipWithNext().maxByOrNull { (a, b) -> b.startMs - a.endMs }?.let { (a, b) -> "${a.endMs} until ${b.startMs}" })
        follower = LineFollower(track.cues)
        setModes()
        panels.forEach { it.showTrack(description()) }
        place()
        offerReady(track)
    }

    fun translationOf(cue: Cue) = second?.during(cue).orEmpty()

    /** Where in the video a line's time is */
    fun videoTime(lineMs: Long) = lineMs + offset

    private fun lineTime() = player.currentPosition - offset

    private fun shownLine(): Int = if (held >= 0) held else track?.at(lineTime()) ?: -1

    // ---- Playback ----

    private fun follow() {
        catchUp?.let { return it.step() }
        val track = track ?: return if (lacking || failed) overlay.show(-1, controlsShown()) else Unit
        if (!resumed) return slowDown()
        if (player.isPlaying && !followMoment()) {
            val now = lineTime()
            when (val action = follower.step(now).also { if (it != LineFollower.Action.None) Log.d(TAG, "at $now: $it") }) {
                is LineFollower.Action.Pause -> { player.pause(); held = action.index }
                is LineFollower.Action.Seek -> seek(action.ms + offset)
                LineFollower.Action.None -> {}
            }
            if (follower.hurrying) speedUp() else slowDown()
        }
        panels.forEach { it.showCurrent(if (held >= 0) held else track.lastStarted(lineTime())) }
        overlay.show(shownLine(), controlsShown())
    }

    /** How far the player keeps its buttons from the lower edge of the screen, clear of the home gesture */
    val controlsLift get() = controls.paddingBottom

    private fun controlsShown() = controls.isShown && controls.alpha > 0.5f

    private fun speedUp() {
        val now = player.playbackParameters.speed
        if (holdsSpeed.call() || normalSpeed != null && now == HURRY_SPEED) return
        // The app may set its own meanwhile, as it does whenever the video buffers: that's the normal one then
        normalSpeed = now
        Log.d(TAG, "at ${lineTime()}: fast")
        player.setPlaybackSpeed(HURRY_SPEED)
    }

    private fun slowDown() {
        val normal = normalSpeed ?: return
        if (holdsSpeed.call()) return
        if (player.playbackParameters.speed == HURRY_SPEED) player.setPlaybackSpeed(normal)
        Log.d(TAG, "at ${lineTime()}: normal speed")
        normalSpeed = null
    }

    /** [seek] is at it, not a finger */
    private var seeking = false

    /** To exactly there: the player's own seeks go to the nearest key frame, which may be another line */
    private fun seek(ms: Long) {
        val parameters = player.seekParameters
        player.setSeekParameters(SeekParameters.EXACT)
        seeking = true
        player.seekTo(ms.coerceAtLeast(0))
        seeking = false
        player.setSeekParameters(parameters)
    }

    fun play(index: Int) {
        val cue = track?.cues?.getOrNull(index) ?: return
        Log.d(TAG, "at ${lineTime()}: to line $index, ${cue.startMs}")
        before = null
        momentEnd = null
        seek(cue.startMs + offset)
        player.play()
        panels.forEach { it.nowFollow() }
    }

    /** The line [by] lines from the one being said, or last said; see [Track.step] for the way back */
    fun stepLine(by: Int) {
        val track = track ?: return
        val now = if (held >= 0) held else track.lastStarted(lineTime())
        play(track.step(now, by, lineTime(), said = held >= 0))
    }

    /** For the player's own previous and next: false if they're to go to another video */
    fun step(by: Int): Boolean {
        if (track == null || buttons.byVideos) return false
        stepLine(by)
        return true
    }

    fun togglePlay() {
        if (buttons.play()) return
        if (player.playWhenReady) player.pause() else player.play()
    }

    private fun showPlaying() {
        val playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED
        panels.forEach { it.showPlaying(playing) }
        stayAwake()
    }

    /**
     * The screen stays on for some minutes after the video paused, to read the line. The app lets it
     * go as it pauses, but in its own listener, which was there before this one.
     */
    fun stayAwake() {
        main.removeCallbacks(sleep)
        if (track == null || !resumed || activity.isInPictureInPictureMode) return
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        main.postDelayed(sleep, READING_MS)
    }

    private val sleep = Runnable { letSleep() }

    private fun letSleep() {
        val plays = player.playWhenReady && (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING)
        if (!plays) activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun setModes() {
        follower.autoPause = settings.autoPause
        follower.repeat = repeating
        follower.gaps = settings.gaps
        follower.reset()
        panels.forEach { it.showModes() }
    }

    /** Repeating is only for now: the next video would be stuck in its first line */
    val after get() = if (repeating) After.REPEAT else if (settings.autoPause) After.PAUSE else After.PLAY

    fun nextAfter() {
        goOnWith(After.entries[(after.ordinal + 1) % After.entries.size])
        sayBriefly(after.label)
    }

    private fun goOnWith(next: After) {
        repeating = next == After.REPEAT
        settings.autoPause = next == After.PAUSE
        setModes()
    }

    /** What a button without words was just switched to, in the panels' headline */
    private fun sayBriefly(text: Int) {
        panels.forEach { it.say(activity.getString(text)) }
        main.removeCallbacks(sayAgain)
        main.postDelayed(sayAgain, BRIEFLY_MS)
    }

    private val sayAgain = Runnable { if (track != null) panels.forEach { it.say(description()) } }

    fun nextSecond() {
        settings.second = Second.entries[(settings.second.ordinal + 1) % Second.entries.size]
        sayBriefly(settings.second.label)
        panels.forEach { it.showModes() }
        overlay.show(shownLine(), controlsShown(), again = true)
    }

    // ---- Views ----

    private fun pickTab(tab: Tab) {
        if (tab == picked) return
        if (tab == Tab.READY) startReady() else if (picked == Tab.READY) endReady()
        picked = tab
        place()
    }

    // ---- Before the video ----

    /** Yomitori can say what's in the lines, so there's a tab for it; nothing is looked for until that's opened */
    private var canReady = false
    private var readyWords: List<Preview>? = null
    private var readyGrammar = emptyList<Preview>()
    private var readyLooking = false
    private var readyFailed = false
    /** Where the video was as the tab was opened, and whether it played; null once it's played or moved by hand */
    private var before: Pair<Long, Boolean>? = null
    /** Where the line ends that's being heard from there, in the lines' time */
    private var momentEnd: Long? = null

    private fun forgetReady() {
        canReady = false
        readyWords = null
        readyGrammar = emptyList()
        readyLooking = false
        readyFailed = false
        before = null
        momentEnd = null
        if (picked == Tab.READY) picked = Tab.LINES
    }

    private fun offerReady(track: Track) {
        val now = generation
        worker.execute {
            val can = yomitoriFor(track)?.words(activity.applicationContext, emptyList(), track.language) != null
            main.post { if (now == generation && can) { canReady = true; place() } }
        }
    }

    private fun yomitoriFor(track: Track) = Yomitori.inUse(activity)?.takeIf { it.fit == Yomitori.Fit.FITS && it.knows(track.language) }

    private fun startReady() {
        slowDown()
        before = player.currentPosition to player.playWhenReady
        player.pause()
        if (readyWords == null && !readyLooking) findReady()
        showReady()
        ready.toTop()
    }

    /** Back to where the video was, if only lines were heard meanwhile */
    private fun endReady() {
        momentEnd = null
        val (at, played) = before ?: return
        before = null
        seek(at)
        if (played) player.play() else player.pause()
    }

    /** On to the video itself: from its start, if it had only just begun */
    fun watch() {
        before = before?.let { (at, _) -> (if (at < JUST_BEGUN_MS) 0 else at) to true }
        pickTab(Tab.LINES)
        player.play()
    }

    private fun findReady() {
        val track = track ?: return
        val now = generation
        readyLooking = true
        readyFailed = false
        worker.execute {
            val began = SystemClock.uptimeMillis()
            val context = activity.applicationContext
            val texts = track.cues.map { it.text }
            val yomitori = yomitoriFor(track)
            val found = yomitori?.words(context, texts, track.language)
            val split = SystemClock.uptimeMillis()
            val words = found?.let { yomitori.withMeanings(context, GetReady.words(it, track.cues, MOST_READY, track.automatic, track.language), track.language) }
            main.post { if (now == generation) { readyWords = words; showReady() } }
            val meant = SystemClock.uptimeMillis()
            val grammar = if (words == null) emptyList() else GetReady.grammar(yomitori.grammar(context, texts, track.language), track.cues, MOST_READY, track.language)
            Log.d(TAG, "get ready: ${texts.size} lines, ${found?.all?.size} words in ${split - began} ms, anki ${found?.anki}, meanings in ${meant - split} ms, grammar in ${SystemClock.uptimeMillis() - meant} ms")
            main.post {
                if (now != generation) return@post
                readyGrammar = grammar
                readyLooking = false
                readyFailed = words == null
                showReady()
            }
        }
    }

    private fun showReady() {
        val words = readyWords
        val known = settings.known(grammar = false)
        val knownGrammar = settings.known(grammar = true)
        when {
            readyFailed -> ready.say(R.string.immersion_ready_failed)
            // The grammar may take longer: the words are there meanwhile
            words == null || words.isEmpty() && readyLooking -> ready.say(R.string.immersion_ready_looking)
            else -> ready.show(words.filter { it.key !in known }, readyGrammar.filter { it.key !in knownGrammar })
        }
    }

    /** It goes, here and before other videos */
    fun markKnown(preview: Preview, grammar: Boolean) {
        settings.addKnown(preview.key, grammar)
        showReady()
    }

    /** Only this line; the video goes back to where it was when the tab is left */
    fun playMoment(index: Int) {
        val cue = track?.cues?.getOrNull(index) ?: return
        slowDown()
        if (before == null) before = player.currentPosition to false
        momentEnd = cue.endMs
        seek(cue.startMs + offset)
        player.play()
    }

    /** Whether a single line is being heard, which ends here */
    private fun followMoment(): Boolean {
        val end = momentEnd ?: return false
        if (lineTime() < end - LineFollower.EARLY_MS) return true
        player.pause()
        momentEnd = null
        return true
    }

    /** As the app has laid the video out, whichever way the screen is */
    private val fullScreen get() = videoArea.layoutParams.height == ViewGroup.LayoutParams.MATCH_PARENT

    fun toggleSidePanel() {
        settings.sidePanelOpen = !settings.sidePanelOpen
        place()
    }

    private var placedCamera = 0

    /** How far a camera reaches in from the right edge of the screen */
    private fun camera() = if (Build.VERSION.SDK_INT >= 28) activity.window.decorView.rootWindowInsets?.displayCutout?.safeInsetRight ?: 0 else 0

    /** The side panel [shown], and the video with its controls in what's left of the screen */
    private fun placeBeside(shown: Boolean) {
        beside.visibility = if (shown) View.VISIBLE else View.GONE
        var width = 0
        placedCamera = camera()
        if (shown) {
            // A camera in that edge of the screen gets its room besides
            val cutout = placedCamera
            val whole = activity.resources.displayMetrics.widthPixels
            width = (whole * SIDE_SHARE).toInt().coerceIn(minOf(beside.dp(280), whole / 2), maxOf(beside.dp(420), whole / 2)) + cutout
            beside.setPadding(0, 0, cutout, 0)
            if (beside.layoutParams.width != width) beside.layoutParams = beside.layoutParams.apply { this.width = width }
        }
        if (videoArea.paddingRight != width) videoArea.setPadding(0, 0, width, 0)
    }

    /** What shows where: under the video its lines or the app's page, and the line over it unless they're there */
    fun place() {
        val small = activity.isInPictureInPictureMode
        val shownBefore = panels.filter { it.visibility == View.VISIBLE }
        placedFullScreen = fullScreen
        val tabbed = available && !fullScreen && !small
        val panelShown = tabbed && picked == Tab.LINES
        // An upright screen has no room beside the video
        val roomBeside = available && fullScreen && !small && activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val besideShown = roomBeside && settings.sidePanelOpen
        tabs.show(picked, canReady)
        tabs.visibility = if (tabbed) View.VISIBLE else View.GONE
        val above = if (tabbed) tabs.dp(TABS_DP) else 0
        if (watchArea.paddingTop != above) watchArea.setPadding(0, above, 0, 0)
        placeBeside(besideShown)
        below.visibility = if (panelShown) View.VISIBLE else View.GONE
        ready.shown(tabbed && picked == Tab.READY)
        buttons.show(on, lines = track != null, below = panelShown, closed = roomBeside && !besideShown)
        overlay.visibility = if ((track != null || lacking || failed) && !panelShown && !small) View.VISIBLE else View.GONE
        // A hidden list can't scroll: once it has its size, to the line being said
        for (panel in panels - shownBefore) if (panel.visibility == View.VISIBLE) panel.post { panel.nowFollow() }
        // The app's own subtitles only where these aren't; its visibility is the app's to set
        stockSubtitles?.alpha = if (track != null && !small) 0f else 1f
        overlay.post { overlay.show(shownLine(), controlsShown(), again = true) }
    }

    fun resumed() {
        resumed = true
        if (on != settings.enabled) load() // switched in the app's settings meanwhile
        endCatchUp(cancelled = true)
        if (away) {
            away = false
            lookedUpFrame = null
            selected?.let { toggleSelected(it.first) } // looked up in: done with
            if (lookedUpWhilePlaying && settings.resume) {
                lookedUpFrom?.let(::seek) // the line again from its start, with the word now known
                player.play()
            }
        } else if (inSettings) player.play()
        inSettings = false
        place()
        stayAwake()
    }

    fun paused() {
        resumed = false
        // The dictionary is in front now: the rest of the line can be heard out unseen
        catchUp?.start()
    }

    // ---- Looking words up ----

    fun isSelected(index: Int) = selected?.contains(index) == true

    /** Lines held together count as one, for a sentence that goes over several */
    fun toggleSelected(index: Int) {
        val now = selected
        selected = when {
            now == null -> index..index
            index in now -> null
            else -> minOf(now.first, index)..maxOf(now.last, index)
        }
        panels.forEach { it.say(description()) }
        panels.forEach { it.showLines() }
    }

    /** The lines on the screen that can be tapped */
    private fun lines(): List<CueTextView> = (panels + ready + overlay).filter { it.isShown }.flatMap(::linesIn)

    private fun linesIn(view: View): List<CueTextView> = when {
        !view.isShown -> emptyList()
        view is CueTextView -> listOfNotNull(view.takeIf { it.onCharacter != null })
        view is ViewGroup -> (0 until view.childCount).flatMap { linesIn(view.getChildAt(it)) }
        else -> emptyList()
    }

    fun lookUp(index: Int, character: Int, view: CueTextView) {
        val track = track ?: return
        val info = video ?: return
        // For a language it doesn't know, the word goes to another dictionary app
        val yomitori = Yomitori.inUse(activity)?.takeIf { it.knows(track.language) }
        if (yomitori != null && yomitori.fit != Yomitori.Fit.FITS) {
            lookedUpWhilePlaying = player.playWhenReady
            player.pause()
            UpdateDialog.show(activity, yomitori, ::playOn)
            return
        }
        if (yomitori == null && Dictionaries.missing(activity, track.language)) {
            lookedUpWhilePlaying = player.playWhenReady
            player.pause()
            UpdateDialog.show(activity, null, ::playOn, track.language, onOther = {
                Settings(activity).otherApp = true
                playOn() // so that it also plays on after the lookup
                lookUp(index, character, view)
            }.takeIf { Lookup.hasOtherApp(activity) })
            return
        }
        val range = selected?.takeIf { index in it } ?: index..index
        val cues = track.cues.subList(range.first, range.last + 1)
        // Joined as one text; where the characters are is known only for the line tapped alone
        val alone = cues.size == 1
        var text = ""
        var at = character
        cues.forEachIndexed { i, cue ->
            if (text.isNotEmpty() && !(Captions.isCjk(text.last()) && Captions.isCjk(cue.text.first()))) text += " "
            if (range.first + i == index) at = text.length + character
            text += cue.text
        }
        // From one line to another in the open dictionary: what was before the first counts
        val further = away
        endCatchUp(cancelled = true)
        if (!further) lookedUpWhilePlaying = player.playWhenReady
        player.pause()
        away = true
        val start = cues.first().startMs + offset
        val end = cues.last().endMs + offset
        val frame = if (further) lookedUpFrame else frame().also { lookedUpFrame = it }
        // A line picked from the list isn't what's on screen: its own picture is taken on the way
        val elsewhere = player.currentPosition !in start - NEARBY_MS..end + NEARBY_MS
        if (!further) lookedUpFrom = if (elsewhere) null else track.cues.getOrNull(if (held >= 0) held else track.lastStarted(lineTime()))?.let { it.startMs + offset }
        val picture = CompletableFutureCompat()
        val short = end - start <= MAX_CLIP_MS
        val audio = if (yomitori != null && short) lineAudio(start - PAD_MS, end + PAD_MS, frame, picture.takeIf { elsewhere }) else null
        if (catchUp == null || !elsewhere) send(picture, frame)
        val moment = Moment(
            text, at, track.language, info.title,
            "https://www.youtube.com/watch?v=${info.videoId}&t=${start.coerceAtLeast(0) / 1000}s",
            TranscriptPanel.clock(start),
            view.screenBounds(), view.characterBounds().takeIf { alone },
            picture.future.takeIf { frame != null }, audio,
            lines().filter { it !== view }.mapNotNull { it.visibleBounds() },
            PendingIntent.getBroadcast(activity, 0, Intent(tapAction).setPackage(activity.packageName), PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0),
        )
        if (!Lookup.send(activity, moment, yomitori)) {
            away = false
            endCatchUp(cancelled = true)
            UpdateDialog.show(activity, null, ::playOn, track.language)
        } else if (!resumed) catchUp?.start() // Yomitori is over this already
    }

    /** After a dialog that came instead of a lookup */
    private fun playOn() {
        if (resumed && lookedUpWhilePlaying) player.play()
    }

    private fun send(picture: CompletableFutureCompat, frame: Bitmap?) {
        runCatching { worker.execute { picture.complete(frame?.let(::jpeg)) } }.onFailure { picture.complete(null) }
    }

    /** The picture on screen, without the subtitles or buttons over it */
    private fun frame(): Bitmap? {
        val texture = find(videoArea) ?: return null
        if (!texture.isAvailable || texture.width == 0) return null
        val size = player.videoSize
        val ratio = if (size.width > 0 && size.height > 0) size.width * size.pixelWidthHeightRatio / size.height else texture.width.toFloat() / texture.height
        val width = minOf(MAX_FRAME, maxOf(size.width, texture.width))
        return runCatching { texture.getBitmap(width, (width / ratio).toInt()) }.getOrNull()
    }

    private fun find(view: View): TextureView? = when (view) {
        is TextureView -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(view.getChildAt(it)) }
        else -> null
    }

    private fun jpeg(frame: Bitmap): ByteArray = ByteArrayOutputStream().also { frame.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()

    /** The sound from [start] to [end] of the video: from memory if it was all heard, else once the rest was; and [picture], if there's to be one from there */
    private fun lineAudio(start: Long, end: Long, frame: Bitmap?, picture: CompletableFutureCompat?): Future<ByteArray?>? {
        // Asked anew each time: before the video first plays there's no output yet
        fun clip() = Immersion.sink?.memory?.clip(RENDERER_START_US + start * 1000, RENDERER_START_US + end * 1000)
        val clip = clip()
        if (picture == null && clip != null && clip.heard >= ENOUGH) return worker.submit<ByteArray?> { encoded(clip) }
        val result = CompletableFutureCompat()
        catchUp = CatchUp(start, end, frame, picture) { heard ->
            val got = clip()
            Log.d(TAG, "line audio: ${got?.heard ?: 0f} heard, whole: $heard")
            if (got == null || got.heard < SOME) result.complete(null) else runCatching { worker.execute { result.complete(encoded(got)) } }.onFailure { result.complete(null) }
        }
        return result.future
    }

    private fun encoded(clip: Clip): ByteArray? = runCatching { ClipEncoder.m4a(clip, activity.cacheDir) }.onFailure { Log.w(TAG, "Audio failed", it) }.getOrNull()

    /**
     * Plays the stretch of a line that wasn't heard yet, silently and behind a still of the video,
     * while the dictionary is in front; then goes back to where the video was. Sound is kept before
     * it's sped up or silenced, so the clip is as in the video.
     */
    private inner class CatchUp(private val start: Long, private val end: Long, private val frame: Bitmap?, private var picture: CompletableFutureCompat?, private val done: (Boolean) -> Unit) {
        private val back = player.currentPosition
        private val volume = player.volume
        private val speed = player.playbackParameters.speed
        private var until = 0L
        private var latest = 0L
        private var stepped = 0L
        private var started = false

        fun start() {
            if (started) return
            started = true
            main.removeCallbacks(hideStill)
            Log.d(TAG, "catch-up starts")
            stepped = SystemClock.uptimeMillis()
            until = stepped + (end - start) + CATCH_UP_EXTRA_MS
            latest = stepped + CATCH_UP_LATEST_MS
            if (frame != null) {
                still.setImageBitmap(frame)
                still.visibility = View.VISIBLE
            }
            player.volume = 0f
            player.setPlaybackSpeed(CATCH_UP_SPEED)
            seek(start)
            player.play()
        }

        fun step() {
            if (!started) return
            if (player.currentPosition >= start + (end - start) / 3) picture?.let { send(it, frame()); picture = null }
            // What's heard is what was handed to the output, a little ahead of what plays
            if (player.currentPosition >= end || player.playbackState == Player.STATE_ENDED) return end(true)
            // Waiting for the video to load has its own, longer limit
            val now = SystemClock.uptimeMillis()
            if (!player.isPlaying) until += now - stepped
            stepped = now
            if (now > until || now > latest || !player.playWhenReady) end(false)
        }

        fun end(whole: Boolean) {
            Log.d(TAG, "catch-up ends: whole $whole, started $started, at ${player.currentPosition} of $start-$end, plays ${player.playWhenReady}, state ${player.playbackState}, resumed $resumed, time left ${until - SystemClock.uptimeMillis()}")
            catchUp = null
            picture?.let { send(it, frame) }
            if (started) {
                player.pause()
                player.setPlaybackSpeed(speed)
                player.volume = volume
                seek(back)
                stillUntil = SystemClock.uptimeMillis() + STILL_LATEST_MS
                main.postDelayed(hideStill, STILL_MS)
            }
            done(whole)
        }
    }

    private var stillUntil = 0L

    /** Once the video is back where it was: until then it would show the line heard out, or nothing */
    private val hideStill = object : Runnable {
        override fun run() {
            if (player.playbackState == Player.STATE_BUFFERING && SystemClock.uptimeMillis() < stillUntil) return again()
            still.visibility = View.GONE
            still.setImageBitmap(null)
        }

        private fun again() { main.postDelayed(this, STILL_MS) }
    }

    private fun endCatchUp(cancelled: Boolean) { catchUp?.end(!cancelled) }

    // ---- Settings ----

    /** On a page of its own: the video waits, and goes on when it's back */
    fun showMenu() {
        inSettings = player.playWhenReady
        player.pause()
        ImmersionActivity.open(activity, PlayerSettings(video?.videoId, { after.takeIf { track != null } }, ::goOnWith, { languages }, { language }, onLanguage = {
            language = it
            load()
        }, onLanguages = ::load, onLook = {
            setModes()
            place()
        }, onOffset = {
            offset = settings.offset(video?.videoId.orEmpty())
            follower.reset()
            panels.forEach { it.showLines() }
        }))
    }

    companion object {
        const val TAG = "Immersion"
        /** The most words, and constructions, to get ready with: as many as Yomitori says the meanings of at once */
        private const val MOST_READY = 100
        private const val JUST_BEGUN_MS = 20_000L
        /** So much of a video's description says its language; what follows is often links */
        private const val ABOUT = 600
        private const val BRIEFLY_MS = 1_800L
        /** How long to wait before each try for YouTube's translation, which it often refuses at first */
        private val RETRIES_MS = listOf(0L, 2_000L, 6_000L)
        /** Lines translated by Yomitori in one go: they show as they come */
        private const val AT_ONCE = 12
        private const val STILL_MS = 350L
        private const val STILL_LATEST_MS = 5_000L
        private const val TABS_DP = 48
        private const val READING_MS = 5 * 60_000L
        private const val FAILED_SHOWN_MS = 8_000L
        private const val SIDE_SHARE = 0.36f
        private const val HURRY_SPEED = 2f
        private const val CATCH_UP_SPEED = 2f
        private const val CATCH_UP_EXTRA_MS = 3_000L
        private const val CATCH_UP_LATEST_MS = 20_000L
        private const val PAD_MS = 250L
        private const val MAX_CLIP_MS = 30_000L
        private const val NEARBY_MS = 1_000L
        private const val MAX_FRAME = 1280
        private const val ENOUGH = 0.97f
        private const val SOME = 0.3f
        /** Where the video starts in the player's own clock: ExoPlayer gives its first item this, and the app only ever has one */
        private const val RENDERER_START_US = 1_000_000_000_000L
    }
}

/** A future somebody else completes */
internal class CompletableFutureCompat {
    val future = CompletableFuture<ByteArray?>()
    fun complete(bytes: ByteArray?) { future.complete(bytes) }
}
