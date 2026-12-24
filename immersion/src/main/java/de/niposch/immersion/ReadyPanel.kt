package de.niposch.immersion

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Under the video, on a tab of its own: words and constructions from this video that may be new, the most
 * helpful first, each with a line of it to hear. As many as someone likes to look at: the video is a tap
 * away all the time. Only there for who opens it.
 */
@SuppressLint("ViewConstructor")
internal class ReadyPanel(context: Context, private val session: ImmersionSession) : LinearLayout(context) {
    private val colors = Colors(context)
    private val list = LinearLayout(context).apply {
        orientation = VERTICAL
        setPadding(dp(12), 0, dp(12), dp(16))
    }
    private val scroll = ScrollView(context).apply {
        addView(list)
        setOnScrollChangeListener { _, _, _, _, _ -> addMore() }
    }
    /** What's still to be added to [list], as it's scrolled to: a hundred cards at once take too long */
    private val rest = ArrayDeque<() -> Unit>()

    init {
        orientation = VERTICAL
        setBackgroundColor(colors.paper)
        isClickable = true // the page underneath gets no touches
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(Button(context, null, android.R.attr.borderlessButtonStyle).apply {
            setText(R.string.immersion_ready_watch)
            isAllCaps = false
            textSize = 16f
            setTextColor(this@ReadyPanel.colors.onBlue)
            background = RippleDrawable(ColorStateList.valueOf(this@ReadyPanel.colors.onBlue.alpha(60)), rounded(this@ReadyPanel.colors.blue, dp(24)), null)
            setOnClickListener { session.watch() }
        }, LayoutParams(LayoutParams.MATCH_PARENT, dp(48)).apply { setMargins(dp(16), dp(8), dp(16), dp(8)) })
    }

    /** Says only [text]: that it's being looked for, or that there's nothing */
    fun say(text: Int) {
        rest.clear()
        list.removeAllViews()
        list.addView(TextView(context).apply {
            setText(text)
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(this@ReadyPanel.colors.sub)
            setPadding(dp(16), dp(40), dp(16), dp(40))
        })
    }

    fun show(words: List<Preview>, grammar: List<Preview>) {
        if (words.isEmpty() && grammar.isEmpty()) return say(R.string.immersion_ready_nothing)
        val there = list.childCount
        rest.clear()
        list.removeAllViews()
        // Some of both before the rest, or the grammar would never be reached
        section(R.string.immersion_ready_words, words.take(FIRST_WORDS), grammar = false)
        section(R.string.immersion_ready_grammar, grammar.take(FIRST_GRAMMAR), grammar = true)
        section(R.string.immersion_ready_more_words, words.drop(FIRST_WORDS), grammar = false)
        section(R.string.immersion_ready_more_grammar, grammar.drop(FIRST_GRAMMAR), grammar = true)
        add(maxOf(there, AT_ONCE)) // as far as it was, so that it stays where it's scrolled to
    }

    private fun section(heading: Int, previews: List<Preview>, grammar: Boolean) {
        if (previews.isEmpty()) return
        rest += { heading(heading) }
        for (preview in previews) rest += { card(preview, grammar) }
    }

    private fun add(count: Int) = repeat(count) { rest.removeFirstOrNull()?.invoke() }

    private fun addMore() {
        if (rest.isNotEmpty() && list.height - scroll.scrollY - scroll.height < scroll.height) add(AT_ONCE)
    }

    private fun heading(text: Int) = list.addView(TextView(context).apply {
        setText(text)
        textSize = 13f
        setTextColor(this@ReadyPanel.colors.sub)
        setPadding(dp(6), dp(12), dp(6), dp(6))
    })

    private fun card(preview: Preview, grammar: Boolean) {
        val cue = session.track?.cues?.getOrNull(preview.line) ?: return
        val scale = session.settings.textScale
        fun text(text: String, size: Float, colour: Int) = TextView(context).apply { this.text = text; textSize = size; setTextColor(colour) }
        list.addView(LinearLayout(context).apply {
            orientation = VERTICAL
            background = rounded(this@ReadyPanel.colors.card, dp(18))
            setPadding(dp(16), dp(8), dp(4), dp(8))
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(LinearLayout(context).apply {
                    orientation = VERTICAL
                    addView(LinearLayout(context).apply {
                        isBaselineAligned = true
                        addView(text(preview.title, if (grammar) 18f else 22f, colors.ink).apply { setTypeface(typeface, Typeface.BOLD) })
                        val beside = listOfNotNull(preview.reading, "${preview.times}×".takeIf { preview.times > 1 }).joinToString("  ·  ")
                        addView(text(beside, 14f, colors.sub).apply { setPadding(dp(10), 0, 0, 0) })
                    })
                    addView(text(preview.meaning, 15f, colors.ink))
                }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
                addView(iconButton(context, R.drawable.immersion_known, R.string.immersion_ready_known, colors.sub) { session.markKnown(preview, grammar) }, LayoutParams(dp(48), dp(48)))
            })
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(CueTextView(context).apply {
                    setTextColor(colors.ink)
                    textSize = 17f * scale
                    text = cue.text
                    mark(preview.start until preview.end, colors.picked)
                    setPadding(0, dp(6), dp(8), dp(6))
                    onCharacter = { session.lookUp(preview.line, it, this) }
                    setOnClickListener { session.playMoment(preview.line) }
                }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
                addView(iconButton(context, R.drawable.immersion_play, R.string.immersion_ready_hear, colors.blue) { session.playMoment(preview.line) }, LayoutParams(dp(48), dp(48)))
            })
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
    }

    fun toTop() = scroll.scrollTo(0, 0)

    /** Nothing in it to be found while it isn't there */
    fun shown(on: Boolean) { visibility = if (on) View.VISIBLE else View.GONE }

    private companion object {
        const val FIRST_WORDS = 10
        const val FIRST_GRAMMAR = 5
        /** More than fit on a tablet's screen */
        const val AT_ONCE = 16
    }
}
