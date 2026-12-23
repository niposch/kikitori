package de.niposch.immersion

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSmoothScroller
import androidx.recyclerview.widget.RecyclerView

/** Under the video, in place of the page, or beside it in full screen ([dark], as the player is): every line, the one being said marked, and how to move between them. */
@SuppressLint("ViewConstructor", "NotifyDataSetChanged")
internal class TranscriptPanel(context: Context, private val session: ImmersionSession, dark: Boolean, onClose: () -> Unit) : LinearLayout(context) {
    private val ink = if (dark) 0xFFFFFFFF.toInt() else context.color(android.R.attr.textColorPrimary, 0xFFFFFFFF.toInt()).alpha(255)
    private val paper = if (dark) 0xFF0F0F0F.toInt() else context.color(android.R.attr.colorBackground, 0xFF0F0F0F.toInt())
    private val accent = 0xFF3EA6FF.toInt()

    private val autoPause = Chip(context, ink, accent).apply { setText(R.string.immersion_auto_pause); setOnClickListener { session.toggleAutoPause() } }
    private val repeat = Chip(context, ink, accent).apply { setText(R.string.immersion_repeat); setOnClickListener { session.toggleRepeat() } }
    private val gaps = Chip(context, ink, accent).apply { setOnClickListener { session.nextGaps() } }
    private val second = Chip(context, ink, accent).apply { setOnClickListener { session.nextSecond() } }
    private val about = TextView(context).apply {
        textSize = 12f
        setTextColor(ink.alpha(170))
        setPadding(dp(16), dp(2), dp(16), dp(6))
        setOnClickListener { session.retry() }
    }
    private val lines = LinearLayoutManager(context)
    private val adapter = Adapter()
    private val list = RecyclerView(context).apply {
        layoutManager = lines
        adapter = this@TranscriptPanel.adapter
        itemAnimator = null
        clipToPadding = false
        setPadding(0, 0, 0, dp(80))
        addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(view: RecyclerView, state: Int) {
                if (state == RecyclerView.SCROLL_STATE_DRAGGING) scrolledAt = SystemClock.uptimeMillis()
            }
        })
    }
    private var scrolledAt = 0L
    private var current = -1
    private val revealed = HashSet<Int>()

    init {
        orientation = VERTICAL
        setBackgroundColor(paper)
        isClickable = true // the page underneath gets no touches
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            val step = LayoutParams(0, dp(48), 1f)
            addView(iconButton(context, R.drawable.immersion_previous, R.string.immersion_previous, ink) { session.stepLine(-1) }, step)
            addView(iconButton(context, R.drawable.immersion_replay, R.string.immersion_replay, ink) { session.stepLine(0) }, step)
            addView(iconButton(context, R.drawable.immersion_next, R.string.immersion_next, ink) { session.stepLine(1) }, step)
            addView(iconButton(context, R.drawable.immersion_more, R.string.immersion_more, ink) { session.showMenu() }, step)
            addView(iconButton(context, R.drawable.immersion_close, R.string.immersion_close, ink) { onClose() }, step)
        })
        addView(HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(LinearLayout(context).apply {
                setPadding(dp(12), dp(4), dp(12), dp(4))
                for (chip in listOf(autoPause, repeat, gaps, second)) addView(chip, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)).apply { marginEnd = dp(8) })
            })
        })
        addView(about)
        addView(list, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        showModes()
    }

    fun showModes() {
        autoPause.on(session.settings.autoPause)
        repeat.on(session.repeating)
        gaps.setText(when (session.settings.gaps) { Gaps.PLAY -> R.string.immersion_gaps_play; Gaps.FAST -> R.string.immersion_gaps_fast; Gaps.SKIP -> R.string.immersion_gaps_skip })
        gaps.on(session.settings.gaps != Gaps.PLAY)
        second.setText(when (session.settings.second) { Second.OFF -> R.string.immersion_second_off; Second.BLURRED -> R.string.immersion_second_blurred; Second.SHOWN -> R.string.immersion_second_shown })
        second.on(session.settings.second != Second.OFF)
        adapter.notifyDataSetChanged()
    }

    /** Other lines, or none yet: what the line above the list says */
    fun showTrack(message: CharSequence) {
        about.text = message
        current = -1
        revealed.clear()
        adapter.notifyDataSetChanged()
    }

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

    private inner class Row(val box: LinearLayout, val time: TextView, val line: CueTextView, val translation: CueTextView) : RecyclerView.ViewHolder(box)

    private inner class Adapter : RecyclerView.Adapter<Row>() {
        override fun getItemCount() = session.track?.cues?.size ?: 0

        override fun onCreateViewHolder(parent: ViewGroup, type: Int): Row {
            val time = TextView(parent.context).apply {
                textSize = 12f
                setTextColor(ink.alpha(150))
                gravity = Gravity.TOP or Gravity.END
                setPadding(0, dp(12), dp(10), dp(12))
            }
            val line = CueTextView(parent.context).apply { setTextColor(ink); setPadding(0, dp(8), dp(16), dp(4)) }
            val translation = CueTextView(parent.context).apply { setTextColor(ink.alpha(190)); setPadding(0, 0, dp(16), dp(8)) }
            val box = LinearLayout(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                addView(time, LayoutParams(dp(56), ViewGroup.LayoutParams.MATCH_PARENT))
                addView(LinearLayout(context).apply {
                    orientation = VERTICAL
                    addView(line, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
                    addView(translation, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
                }, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            return Row(box, time, line, translation)
        }

        override fun onBindViewHolder(row: Row, position: Int) {
            val cue = session.track?.cues?.getOrNull(position) ?: return
            val scale = session.settings.textScale
            row.time.text = clock(session.videoTime(cue.startMs))
            row.time.contentDescription = context.getString(R.string.immersion_replay) + " " + row.time.text
            row.time.setOnClickListener { session.play(position) }
            row.line.text = cue.text
            row.line.textSize = 18f * scale
            row.line.onCharacter = { session.lookUp(position, it, row.line) }
            row.line.onHold = { session.toggleSelected(position) }
            row.line.setOnClickListener { session.play(position) }
            val now = position == current
            row.line.setTypeface(null, if (now) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
            row.box.setBackgroundColor(if (session.isSelected(position)) accent.alpha(80) else if (now) ink.alpha(28) else 0)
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
