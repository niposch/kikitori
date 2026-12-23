package de.niposch.immersion

import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout

/**
 * The player's own buttons, and what the immersion mode makes of them, so that there's each only once:
 * - the bird, before CC, turns the mode off and on; CC itself goes while there are lines;
 * - the one with the lines on it opens the transcript beside the video in full screen, and is there while that's closed;
 * - previous and next go by lines (the app asks [Immersion.step]), and held, by videos;
 * - with the transcript open under the video, those and play are at its foot instead; beside it, they're on the video too, where one taps to pause.
 * Found by name, so a NewTube that names them otherwise only lacks these; the settings have the switch too.
 */
internal class PlayerButtons(controls: View, private val session: ImmersionSession) {
    private val captions = controls.named("mobile_player_subtitles")
    private val row = captions?.parent as? LinearLayout
    private val title = controls.named("mobile_player_title")
    private val titleEnd = title?.paddingEnd ?: 0
    private val transport = controls.named("mobile_player_transport")
    private val play = controls.named("mobile_player_play_pause")
    private val previous = controls.named("mobile_player_previous")
    private val next = controls.named("mobile_player_next")
    private val videoNames = listOf(previous, next).map { it?.contentDescription }

    /** Whether previous and next are to do what they do without the mode */
    var byVideos = false
        private set

    private val transcript = button(controls) { session.toggleSidePanel() }.apply {
        setImageResource(R.drawable.immersion_transcript)
        contentDescription = context.getString(R.string.immersion_open)
        visibility = View.GONE
    }
    private val bird = button(controls) { session.toggleMode() }.apply { setOnLongClickListener { session.showMenu(); true } }

    init {
        if (captions != null && row != null) {
            for (button in listOf(transcript, bird)) row.addView(button, row.indexOfChild(captions), LinearLayout.LayoutParams(captions.layoutParams.width, captions.layoutParams.height))
        }
        for (button in listOf(previous, next)) button?.setOnLongClickListener {
            byVideos = true
            it.performClick()
            byVideos = false
            true
        }
    }

    /** [on]: the mode; [lines]: there are some; [below]: they're under the video, with play at their foot; [closed]: the transcript could be beside it */
    fun show(on: Boolean, lines: Boolean, below: Boolean, closed: Boolean) {
        bird.setImageResource(if (on) R.drawable.immersion_on else R.drawable.immersion_off)
        bird.contentDescription = bird.context.getString(if (on) R.string.immersion_is_on else R.string.immersion_is_off)
        transcript.visibility = if (closed) View.VISIBLE else View.GONE
        captions?.visibility = if (lines) View.GONE else View.VISIBLE
        transport?.visibility = if (below) View.GONE else View.VISIBLE
        val lineNames = listOf(R.string.immersion_previous, R.string.immersion_next).map { bird.context.getString(it) }
        listOf(previous, next).forEachIndexed { i, button ->
            button?.contentDescription = if (lines) lineNames[i] else videoNames[i]
            button?.isLongClickable = lines
        }
        // It ends where the buttons start
        val more = 1 + (if (closed) 1 else 0) - (if (lines) 1 else 0)
        title?.endAt(titleEnd + more * (captions?.layoutParams?.width ?: 0))
    }

    /** The app's own play button also tries again after an error and starts over at the end */
    fun play(): Boolean = play?.performClick() ?: false

    fun remove() {
        for (button in listOf(transcript, bird)) row?.removeView(button)
        captions?.visibility = View.VISIBLE
        transport?.visibility = View.VISIBLE
        listOf(previous, next).forEachIndexed { i, button ->
            button?.contentDescription = videoNames[i]
            button?.setOnLongClickListener(null)
            button?.isLongClickable = false
        }
        title?.endAt(titleEnd)
    }

    private fun button(controls: View, onClick: () -> Unit) = ImageButton(controls.context).apply {
        setPadding(dp(12), dp(12), dp(12), dp(12))
        scaleType = ImageView.ScaleType.FIT_CENTER
        background = captions?.background?.constantState?.newDrawable(resources)?.mutate()
        setOnClickListener { onClick() }
    }

    private fun View.endAt(padding: Int) { if (paddingEnd != padding) setPaddingRelative(paddingStart, paddingTop, padding, paddingBottom) }

    private fun View.named(name: String): View? {
        val id = resources.getIdentifier(name, "id", context.packageName)
        return if (id == 0) null else (this as? ViewGroup)?.findViewById(id)
    }
}
