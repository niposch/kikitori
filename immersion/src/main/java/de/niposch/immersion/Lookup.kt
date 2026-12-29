package de.niposch.immersion

import android.app.Activity
import android.app.PendingIntent
import android.content.ClipData
import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import android.view.WindowInsets
import de.niposch.yomitori.Protocol
import java.text.BreakIterator
import java.util.Locale
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

/** A line looked up: what a card about a word in it needs. */
internal class Moment(
    val text: String,
    val offset: Int,
    val language: String,
    val title: String?,
    val url: String,
    val playbackTime: String,
    val textBounds: Rect?,
    val characterBounds: IntArray?,
    val picture: Future<ByteArray?>?,
    val audio: Future<ByteArray?>?,
    /** The other lines on the screen, and whom Yomitori tells of a tap on them */
    val more: List<Rect> = emptyList(),
    val onMore: PendingIntent? = null,
)

/** Sends a [Moment] to Yomitori (its docs/lookup-intent.md), or its word to any other dictionary app. */
internal object Lookup {
    /** Has [yomitori] set [languages] up; one from before there were others than Japanese just opens */
    fun setUp(activity: Activity, yomitori: Yomitori, languages: List<String>, speaks: String) {
        val intent = if (yomitori.hasLanguages) Intent(Protocol.LOOK_UP).setType("text/plain").setComponent(yomitori.component)
            .putExtra(Protocol.Extra.VERSION, yomitori.version).putExtra(Protocol.Extra.LANGUAGE, languages.joinToString(",")).putExtra(Protocol.Extra.SPEAKS, speaks)
        else activity.packageManager.getLaunchIntentForPackage(yomitori.component.packageName) ?: return
        runCatching { activity.startActivity(intent) }
    }

    /** False if there's no app to look it up in. A [yomitori] must understand this app ([Yomitori.fit]) */
    fun send(activity: Activity, moment: Moment, yomitori: Yomitori?): Boolean {
        if (yomitori == null) return sendWord(activity, moment)
        val intent = Intent(Protocol.LOOK_UP).setType("text/plain").setComponent(yomitori.component)
            // The user isn't leaving: no picture-in-picture
            .addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .putExtra(Protocol.Extra.VERSION, yomitori.version)
            .putExtra(Intent.EXTRA_TEXT, moment.text)
            .putExtra(Protocol.Extra.OFFSET, moment.offset)
            .putExtra(Protocol.Extra.LANGUAGE, moment.language)
            .putExtra(Protocol.Extra.TITLE, moment.title)
            .putExtra(Protocol.Extra.URL, moment.url)
            .putExtra(Protocol.Extra.PLAYBACK_TIME, moment.playbackTime)
        moment.textBounds?.let { intent.putExtra(Protocol.Extra.TEXT_BOUNDS, intArrayOf(it.left, it.top, it.right, it.bottom)) }
        moment.characterBounds?.let { intent.putExtra(Protocol.Extra.CHARACTER_BOUNDS, it) }
        if (moment.onMore != null && moment.more.isNotEmpty()) intent.putExtra(Protocol.Extra.ON_MORE, moment.onMore)
            .putExtra(Protocol.Extra.MORE_BOUNDS, moment.more.flatMap { listOf(it.left, it.top, it.right, it.bottom) }.toIntArray())
        // Else Yomitori's window brings it back, over the transcript's buttons
        if (Build.VERSION.SDK_INT >= 30 && activity.window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.statusBars()) == false) intent.putExtra(Protocol.Extra.HIDE_STATUS_BAR, true)
        val uris = MomentProvider.offer(activity, moment)
        uris.first?.let { intent.putExtra(Protocol.Extra.PICTURE, it) }
        uris.second?.let { intent.putExtra(Protocol.Extra.AUDIO, it) }
        // The right to read them goes with the clip
        val all = listOfNotNull(uris.first, uris.second)
        if (all.isNotEmpty()) intent.clipData = ClipData.newRawUri(null, all.first()).apply { all.drop(1).forEach { addItem(ClipData.Item(it)) } }
        return runCatching { activity.startActivity(intent) }.isSuccess
    }

    private fun sendWord(activity: Activity, moment: Moment): Boolean {
        val intent = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
            .addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            .putExtra(Intent.EXTRA_PROCESS_TEXT, word(moment.text, moment.offset, moment.language))
            .putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
        val (useful, useless) = takers(activity).partition(::helps)
        if (useful.isEmpty()) return false
        val chooser = Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, useless.toTypedArray())
        return runCatching { activity.startActivity(chooser) }.isSuccess
    }

    /** What takes a word from Android's selection menu */
    private fun takers(context: Context) = context.packageManager.queryIntentActivities(Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain"), 0)
        .map { ComponentName(it.activityInfo.packageName, it.activityInfo.name) }

    /** Not Yomitori, which is only here if it doesn't know the language, nor TalkBack, which reads the word aloud */
    private fun helps(app: ComponentName) = app.packageName !in Yomitori.preferred(true) + "com.google.android.marvin.talkback"

    fun hasOtherApp(context: Context) = takers(context).any(::helps)

    /** The word at [offset], as Android splits [text] */
    fun word(text: String, offset: Int, language: String): String {
        val words = BreakIterator.getWordInstance(Locale(language)).apply { setText(text) }
        val end = words.following(offset.coerceIn(0, text.length - 1)).let { if (it == BreakIterator.DONE) text.length else it }
        val start = words.previous().let { if (it == BreakIterator.DONE) 0 else it }
        return text.substring(start, end)
    }
}

/** Hands out a moment's frame and sound. They may still be in the making: reading waits for them. */
class MomentProvider : ContentProvider() {
    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("read only")
        val file = synchronized(files) { files[uri.path] } ?: throw java.io.FileNotFoundException(uri.toString())
        return openPipeHelper(uri, getType(uri), null, file) { out, _, _, _, data ->
            runCatching {
                val bytes = data!!.get(READY_MS, TimeUnit.MILLISECONDS)
                if (bytes != null) ParcelFileDescriptor.AutoCloseOutputStream(out).use { it.write(bytes) }
                Log.d(ImmersionSession.TAG, "sent ${uri.lastPathSegment}: ${bytes?.size ?: 0} bytes")
            }.onFailure { Log.w(ImmersionSession.TAG, "Couldn't send ${uri.lastPathSegment}", it) }
        }
    }

    override fun getType(uri: Uri) = if (uri.path.orEmpty().endsWith(".jpg")) "image/jpeg" else "audio/mp4"
    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0

    internal companion object {
        private const val READY_MS = 25_000L
        private const val KEPT = 6

        private val files = LinkedHashMap<String, Future<ByteArray?>>()

        fun offer(context: Context, moment: Moment): Pair<Uri?, Uri?> {
            val id = java.util.UUID.randomUUID()
            fun put(name: String, data: Future<ByteArray?>?): Uri? {
                if (data == null) return null
                synchronized(files) {
                    files["/$id/$name"] = data
                    while (files.size > KEPT) files.remove(files.keys.first())
                }
                return Uri.parse("content://${context.packageName}.immersion.moments/$id/$name")
            }
            return put("frame.jpg", moment.picture) to put("line.m4a", moment.audio)
        }
    }
}
