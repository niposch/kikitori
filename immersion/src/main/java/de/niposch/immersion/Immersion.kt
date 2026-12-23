package de.niposch.immersion

import android.app.Activity
import android.app.Application
import android.content.ComponentCallbacks
import android.content.res.Configuration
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

    /** The player's audio output, listened in on for the lines' audio */
    @JvmStatic
    fun tap(output: AudioSink?): AudioSink? = output?.let { TappedAudioSink(it) { playing -> sink = playing } }

    @JvmStatic
    fun showSettings(activity: Activity) = ImmersionMenu.show(activity, Settings(activity), null)

    /** Where the update sheet's release notes are */
    @JvmStatic
    fun releasePage(version: String) = "${Updates.KIKITORI}/releases/tag/kikitori-$version"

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
