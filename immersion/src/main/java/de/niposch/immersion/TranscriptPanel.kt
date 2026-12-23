package de.niposch.immersion

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSmoothScroller
import androidx.recyclerview.widget.RecyclerView

/**
 * Under the video, in place of the page, or beside it in full screen ([dark], as the player is), with
 * its own buttons for the settings and to close it ([onClose]), which the tabs have otherwise: every line, the one being said marked, and at the foot the player's buttons, which aren't on the video then.
 */
@SuppressLint("ViewConstructor", "NotifyDataSetChanged")
internal class TranscriptPanel(context: Context, private val session: ImmersionSession, dark: Boolean, onClose: (() -> Unit)? = null) : LinearLayout(context) {
    private val colors = Colors(context, dark)

    private val about = TextView(context).apply {
        textSize = 13f
        setTextColor(colors.sub)
        gravity = Gravity.CENTER_VERTICAL
        maxLines = 2
        minHeight = dp(32)
        setPadding(dp(16), 0, dp(8), 0)
        setOnClickListener { session.retry() }
    }
    private val after = iconButton(context, R.drawable.immersion_after_play, R.string.immersion_after_play, colors.ink) { session.nextAfter() }
    private val second = iconButton(context, R.drawable.immersion_second_blurred, R.string.immersion_second_blurred, colors.ink) { session.nextSecond() }
    private val previous = iconButton(context, R.drawable.immersion_previous, R.string.immersion_previous, colors.ink) { session.stepLine(-1) }
    private val next = iconButton(context, R.drawable.immersion_next, R.string.immersion_next, colors.ink) { session.stepLine(1) }
    private val play = iconButton(context, R.drawable.immersion_play, R.string.immersion_play, colors.onBlue) { session.togglePlay() }.apply {
        background = RippleDrawable(ColorStateList.valueOf(colors.onBlue.alpha(80)), GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(this@TranscriptPanel.colors.blue) }, null)
    }

    private val lines = LinearLayoutManager(context)
    private val adapter = Adapter()
    private val list = RecyclerView(context).apply {
        layoutManager = lines
        adapter = this@TranscriptPanel.adapter
        itemAnimator = null
        clipToPadding = false
        setPadding(dp(8), 0, dp(8), dp(24))
        addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(view: RecyclerView, state: Int) {
                if (state != RecyclerView.SCROLL_STATE_DRAGGING) return
                scrolledAt = SystemClock.uptimeMillis()
                session.stayAwake()
            }
        })
    }
    private var scrolledAt = 0L
    private var current = -1
    private val revealed = HashSet<Int>()

    init {
        orientation = VERTICAL
        setBackgroundColor(colors.paper)
        isClickable = true // the page underneath gets no touches
        addView(LinearLayout(context).apply {
            addView(about, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
            if (onClose == null) return@apply
            addView(iconButton(context, R.drawable.immersion_more, R.string.immersion_more, colors.sub) { session.showMenu() }, LayoutParams(dp(48), dp(48)))
            addView(iconButton(context, R.drawable.immersion_close, R.string.immersion_close, colors.sub) { onClose() }, LayoutParams(dp(48), dp(48)))
        })
        addView(list, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(View(context).apply { setBackgroundColor(colors.line) }, LayoutParams(LayoutParams.MATCH_PARENT, dp(1)))
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(4), dp(8), dp(4))
            for (button in listOf(after, previous, play, next, second)) {
                val size = dp(if (button === play) 52 else 48)
                addView(FrameLayout(context).apply { addView(button, FrameLayout.LayoutParams(size, size, Gravity.CENTER)) }, LayoutParams(0, dp(52), 1f))
            }
        })
        showModes()
    }

    fun showModes() {
        after.show(session.after.icon, session.after.label, session.after != After.PLAY)
        val shown = session.settings.second
        second.show(shown.icon, shown.label, shown != Second.OFF)
        adapter.notifyDataSetChanged()
    }

    private fun ImageButton.show(icon: Int, label: Int, on: Boolean) {
        setImageResource(icon)
        contentDescription = context.getString(label)
        background = RippleDrawable(ColorStateList.valueOf(colors.ink.alpha(60)), if (on) rounded(colors.now, dp(24)) else null, null)
    }

    fun showPlaying(on: Boolean) {
        play.setImageResource(if (on) R.drawable.immersion_pause else R.drawable.immersion_play)
        play.contentDescription = context.getString(if (on) R.string.immersion_pause else R.string.immersion_play)
    }

    /** Other lines, or none yet: what the line above the list says */
    fun showTrack(message: CharSequence) {
        about.text = message
        current = -1
        revealed.clear()
        for (button in listOf(previous, next)) {
            button.isEnabled = session.track != null
            button.alpha = if (button.isEnabled) 1f else 0.4f
        }
        adapter.notifyDataSetChanged()
    }

    val said: CharSequence get() = about.text

    fun say(message: CharSequence) { about.text = message }

    fun showLines() = adapter.notifyDataSetChanged()

    fun showCurrent(index: Int) {
        if (index == current) return
        val before = current
        current = index
        adapter.notifyItemChanged(before)
        adapter.notifyItemChanged(index)
        follow(SystemClock.uptimeMillis() - scrolledAt > BROWSING_MS)
    }

    /** The line being said brought to the upper third, unless the list was just scrolled by hand */
    fun follow(on: Boolean) {
        if (!on || current < 0 || !isShown) return
        val far = kotlin.math.abs(lines.findFirstVisibleItemPosition() - current) > 15
        if (far) return lines.scrollToPositionWithOffset(current, list.height / 4)
        lines.startSmoothScroll(object : LinearSmoothScroller(context) {
            override fun calculateDtToFit(viewStart: Int, viewEnd: Int, boxStart: Int, boxEnd: Int, snap: Int) = boxStart + (boxEnd - boxStart) / 4 - viewStart
        }.apply { targetPosition = current })
    }

    fun nowFollow() {
        scrolledAt = 0
        follow(true)
    }

    private inner class Row(val box: LinearLayout, val back: GradientDrawable, val time: TextView, val line: CueTextView, val translation: CueTextView) : RecyclerView.ViewHolder(box)

    private inner class Adapter : RecyclerView.Adapter<Row>() {
        override fun getItemCount() = session.track?.cues?.size ?: 0

        override fun onCreateViewHolder(parent: ViewGroup, type: Int): Row {
            val time = TextView(parent.context).apply {
                textSize = 12f
                setTextColor(colors.sub)
                gravity = Gravity.TOP or Gravity.END
                setPadding(0, dp(12), dp(10), dp(12))
            }
            val line = CueTextView(parent.context).apply { setTextColor(colors.ink); setPadding(0, dp(8), dp(12), dp(8)) }
            val translation = CueTextView(parent.context).apply { setTextColor(colors.sub); setPadding(0, 0, dp(12), dp(10)) }
            val back = rounded(0, dp(18))
            val box = LinearLayout(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                background = back
                addView(time, LayoutParams(dp(50), ViewGroup.LayoutParams.MATCH_PARENT))
                addView(LinearLayout(context).apply {
                    orientation = VERTICAL
                    addView(line, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
                    addView(translation, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
                }, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            return Row(box, back, time, line, translation)
        }

        override fun onBindViewHolder(row: Row, position: Int) {
            val cue = session.track?.cues?.getOrNull(position) ?: return
            val scale = session.settings.textScale
            row.time.text = clock(session.videoTime(cue.startMs))
            row.time.contentDescription = context.getString(R.string.immersion_play_from, row.time.text)
            row.time.setOnClickListener { session.play(position) }
            row.line.text = cue.text
            row.line.textSize = 18f * scale
            row.line.onCharacter = { session.lookUp(position, it, row.line) }
            row.line.onHold = { session.toggleSelected(position) }
            row.line.setOnClickListener { session.play(position) }
            val now = position == current
            row.line.setTypeface(null, if (now) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
            row.back.setColor(if (session.isSelected(position)) colors.picked else if (now) colors.now else 0)
            // Only the line being said has its translation; for others it's a tap away on their time
            val translated = if (now && session.settings.second != Second.OFF) session.translationOf(cue) else ""
            row.translation.visibility = if (translated.isEmpty()) View.GONE else View.VISIBLE
            row.translation.text = translated
            row.translation.textSize = 14f * scale
            row.translation.blur(session.settings.second == Second.BLURRED && position !in revealed)
            row.translation.setOnClickListener {
                if (!revealed.add(position)) revealed.remove(position)
                notifyItemChanged(position)
            }
        }
    }

    companion object {
        private const val BROWSING_MS = 5_000L

        fun clock(ms: Long): String {
            val s = ms.coerceAtLeast(0) / 1000
            return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
        }
    }
}
