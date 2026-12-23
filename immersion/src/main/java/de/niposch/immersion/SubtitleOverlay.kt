package de.niposch.immersion

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

/** The line being said over the video, while the transcript isn't there to show it. Only the text itself takes touches. */
@SuppressLint("ViewConstructor")
internal class SubtitleOverlay(context: Context, private val session: ImmersionSession) : FrameLayout(context) {
    private val white = 0xFFFFFFFF.toInt()
    private val line = CueTextView(context).apply {
        setTextColor(white)
        gravity = Gravity.CENTER
        setBackgroundColor(0xB0000000.toInt())
        setPadding(dp(10), dp(4), dp(10), dp(4))
        onFling = { next -> session.stepLine(if (next) 1 else -1) }
    }
    private val translation = CueTextView(context).apply {
        setTextColor(0xFFE0E0E0.toInt())
        gravity = Gravity.CENTER
        setBackgroundColor(0x90000000.toInt())
        setPadding(dp(10), dp(2), dp(10), dp(2))
        setOnClickListener { revealed = !revealed; blur(!revealed && session.settings.second == Second.BLURRED) }
    }
    /** In full screen only: the small video has no room beside the player's own, and the transcript there has them */
    private val steps = LinearLayout(context).apply {
        gravity = Gravity.CENTER
        setBackgroundColor(0x90000000.toInt())
        addView(iconButton(context, R.drawable.immersion_previous, R.string.immersion_previous, white) { session.stepLine(-1) })
        addView(iconButton(context, R.drawable.immersion_replay, R.string.immersion_replay, white) { session.stepLine(0) })
        addView(iconButton(context, R.drawable.immersion_next, R.string.immersion_next, white) { session.stepLine(1) })
        addView(iconButton(context, R.drawable.immersion_transcript, R.string.immersion_open, white) { session.toggleSidePanel() })
        addView(iconButton(context, R.drawable.immersion_more, R.string.immersion_more, white) { session.showMenu() })
    }
    /** For a video without lines, or one wonders where all this is. Only with the player's own buttons: people watch other videos too */
    private val hint = TextView(context).apply {
        setTextColor(0xB3FFFFFF.toInt())
        textSize = 12f
        setPadding(dp(12), dp(6), dp(12), dp(6))
        setOnClickListener { session.showMenu() }
    }
    private val column = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        // The buttons last: they stay where they are however long the line is
        for (view in listOf(line, translation, steps, hint)) addView(view, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(3) })
    }
    private var revealed = false
    private var shown = -2

    init {
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply { marginStart = dp(24); marginEnd = dp(24) })
    }

    /** [controls]: the player's own buttons are up, and the text moves out of their way */
    fun show(index: Int, controls: Boolean, again: Boolean = false) {
        val cue = session.track?.cues?.getOrNull(index)
        steps.visibility = if (controls && session.fullScreen && session.track != null) View.VISIBLE else View.GONE
        hint.visibility = if (controls && session.lacking) View.VISIBLE else View.GONE
        if (session.lacking) hint.text = context.getString(R.string.immersion_lacking, Locale(session.settings.learning).displayLanguage)
        column.translationY = -(if (controls) dp(56) else dp(12)).toFloat()
        if (index == shown && !again) return
        shown = index
        revealed = false
        line.visibility = if (cue == null) View.GONE else View.VISIBLE
        val translated = if (cue == null || session.settings.second == Second.OFF) "" else session.translationOf(cue)
        translation.visibility = if (translated.isEmpty()) View.GONE else View.VISIBLE
        if (cue == null) return
        // YouTube's way: in proportion to the video, so small in portrait and bigger in landscape
        val video = minOf(height.toFloat(), width * 9f / 16)
        val size = (video / resources.displayMetrics.density * 0.055f).coerceIn(14f, 26f) * session.settings.textScale
        line.textSize = size
        line.text = cue.text
        line.onCharacter = { session.lookUp(index, it, line) }
        translation.textSize = size * 0.75f
        translation.text = translated
        translation.blur(session.settings.second == Second.BLURRED)
    }
}
