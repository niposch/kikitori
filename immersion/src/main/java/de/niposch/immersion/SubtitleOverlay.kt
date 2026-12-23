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
        background = rounded(0xB01C1510.toInt(), dp(12))
        setPadding(dp(10), dp(4), dp(10), dp(4))
        onFling = { next -> session.stepLine(if (next) 1 else -1) }
    }
    private val translation = CueTextView(context).apply {
        setTextColor(0xFFE0E0E0.toInt())
        gravity = Gravity.CENTER
        background = rounded(0x901C1510.toInt(), dp(10))
        setPadding(dp(10), dp(2), dp(10), dp(2))
        setOnClickListener { revealed = !revealed; blur(!revealed && session.settings.second == Second.BLURRED) }
    }
    /** For a video without lines, or one wonders where all this is. Only with the player's own buttons, as people watch other videos too, but at first without them if the lines didn't load */
    private val hint = TextView(context).apply {
        setTextColor(0xB3FFFFFF.toInt())
        textSize = 12f
        setPadding(dp(12), dp(6), dp(12), dp(6))
        background = rounded(0x901C1510.toInt(), dp(10))
        setOnClickListener { if (session.failed) session.retry() else session.showMenu() }
    }
    private val column = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        for (view in listOf(line, translation, hint)) addView(view, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(3) })
    }
    private var translated = ""
    private var revealed = false
    private var shown = -2

    init {
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply { marginStart = dp(24); marginEnd = dp(24) })
    }

    /** [controls]: the player's own buttons are up, and the text moves out of their way */
    fun show(index: Int, controls: Boolean, again: Boolean = false) {
        val cue = session.track?.cues?.getOrNull(index)
        hint.visibility = if (controls && session.lacking || session.failed && (controls || session.justFailed)) View.VISIBLE else View.GONE
        if (session.failed) hint.setText(R.string.immersion_failed)
        else if (session.lacking) hint.text = context.getString(R.string.immersion_lacking, Locale(session.settings.learning).displayLanguage)
        column.translationY = -(if (controls) dp(56) else dp(12)).toFloat()
        if (index == shown && !again) return showTranslation(controls)
        shown = index
        revealed = false
        line.visibility = if (cue == null) View.GONE else View.VISIBLE
        translated = if (cue == null || session.settings.second == Second.OFF) "" else session.translationOf(cue)
        showTranslation(controls)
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

    /** In portrait there's no room for both lines under the player's buttons */
    private fun showTranslation(controls: Boolean) {
        translation.visibility = if (translated.isEmpty() || controls && height < dp(300)) View.GONE else View.VISIBLE
    }
}
