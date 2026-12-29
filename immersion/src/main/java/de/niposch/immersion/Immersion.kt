package de.niposch.immersion

import android.app.Activity
import android.app.Application
import android.content.ComponentCallbacks
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo
import java.util.concurrent.Callable

/**
 * All the app knows of the immersion mode: one call from each of the few places marked IMMERSION in
 * its own code (docs/immersion/README.md lists them). Main thread, except [tap].
 */
object Immersion {
    /** The output playing, or that last did: there may be more, for a player being made ready */
    @Volatile
    internal var sink: TappedAudioSink? = null

    private var session: ImmersionSession? = null
    private var activity: Activity? = null
    private var latest: MediaItemFormatInfo? = null

    /** The player screen has its player: from here until [detach] the mode's views are on it */
    @JvmStatic
    fun attach(activity: Activity, player: ExoPlayer, videoArea: ViewGroup, watchArea: ViewGroup, controls: View, stockSubtitles: View?,
               holdsSpeed: Callable<Boolean>) {
        detach(this.activity)
        this.activity = activity
        session = ImmersionSession(activity, player, videoArea, watchArea, controls, stockSubtitles, holdsSpeed).also { s -> latest?.let(s::open) }
        activity.application.registerActivityLifecycleCallbacks(lifecycle)
        activity.registerComponentCallbacks(turned)
    }

    @JvmStatic
    fun detach(activity: Activity?) {
        if (activity == null || activity !== this.activity) return
        activity.application.unregisterActivityLifecycleCallbacks(lifecycle)
        activity.unregisterComponentCallbacks(turned)
        session?.close()
        session = null
        this.activity = null
        latest = null
    }

    /** The app is about to play this video */
    @JvmStatic
    fun open(info: MediaItemFormatInfo) {
        latest = info
        session?.open(info)
    }

    /** The player's previous and next: whether the mode went a line back or on instead */
    @JvmStatic
    fun step(by: Int): Boolean = session?.step(by) ?: false

    /** The same for headphones and the notification, which go by videos once the player isn't in front */
    @JvmStatic
    fun stepInFront(by: Int): Boolean = session?.let { it.inFront && it.step(by) } ?: false

    /** The app is about to give its page the colours of the other theme, which it only does if there's nothing of ours in it */
    @JvmStatic
    fun recolour(activity: Activity) { if (activity === this.activity) session?.recolour() }

    /** The status bar over the home screen in the colour of the top bar below it. Again whenever the app has set its own */
    @JvmStatic
    fun colourStatusBar(activity: Activity) {
        val colour = activity.getColor(R.color.kikitori_teal)
        @Suppress("DEPRECATION")
        activity.window.statusBarColor = colour // has no effect since Android 15, where the screen itself is behind the bar
        activity.findViewById<View>(android.R.id.content)?.let { if (it.background !is AboveContent) it.background = AboveContent(it, colour) }
    }

    /** The player's audio output, listened in on for the lines' audio */
    @JvmStatic
    fun tap(output: AudioSink?): AudioSink? = output?.let { TappedAudioSink(it) { playing -> sink = playing } }

    @JvmStatic
    fun showSettings(activity: Activity) = ImmersionMenu.show(activity, Settings(activity), null)

    /** Whether the first start is still to come, which then asks for what the app would */
    @JvmStatic
    fun firstStartDue(context: Context) = Settings(context).run { !started && !learningPicked }

    /** The home screen is in front: the first time ever, the languages and the dictionary are asked for */
    @JvmStatic
    fun firstStart(activity: Activity) { if (firstStartDue(activity)) FirstStartActivity.open(activity) else Dictionaries.homeShown(activity) }

    /** Whose dictionaries, settings and Anki setup are used, and the page that changes it */
    @JvmStatic
    fun showDictionaries(activity: Activity) = DictionariesActivity.open(activity)

    @JvmStatic
    fun dictionaries(context: Context) = Dictionaries.summary(context)

    /** Where the update sheet's release notes are */
    @JvmStatic
    fun releasePage(version: String) = "${Updates.KIKITORI}/releases/tag/kikitori-$version"

    /** Fills only the space a view keeps free above its content */
    private class AboveContent(private val view: View, colour: Int) : ColorDrawable(colour) {
        override fun draw(canvas: Canvas) {
            canvas.save()
            canvas.clipRect(0, 0, view.width, view.paddingTop)
            super.draw(canvas)
            canvas.restore()
        }
    }

    private val turned = object : ComponentCallbacks {
        // After the screen has laid itself out for it
        override fun onConfigurationChanged(newConfig: Configuration) { activity?.window?.decorView?.post { session?.place() } }
        @Deprecated("Deprecated in Java") override fun onLowMemory() {}
    }

    private val lifecycle = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityResumed(a: Activity) { if (a === activity) session?.resumed() }
        override fun onActivityPaused(a: Activity) { if (a === activity) session?.paused() }
        override fun onActivityCreated(a: Activity, state: Bundle?) {}
        override fun onActivityStarted(a: Activity) {}
        override fun onActivityStopped(a: Activity) {}
        override fun onActivitySaveInstanceState(a: Activity, state: Bundle) {}
        override fun onActivityDestroyed(a: Activity) {}
    }
}
