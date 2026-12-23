package de.niposch.immersion

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout

/** What's under the video: its lines, the app's own page about it, or what's good to know before it */
internal enum class Tab { LINES, VIDEO, READY }

/** Above what's under the video */
@SuppressLint("ViewConstructor")
internal class WatchTabs(context: Context, onPick: (Tab) -> Unit, onMore: () -> Unit) : LinearLayout(context) {
    private val colors = Colors(context)
    private val lines = Chip(context, colors).apply { setText(R.string.immersion_tab_lines); setOnClickListener { onPick(Tab.LINES) } }
    private val video = Chip(context, colors).apply { setText(R.string.immersion_tab_video); setOnClickListener { onPick(Tab.VIDEO) } }
    private val ready = Chip(context, colors).apply { setText(R.string.immersion_tab_ready); setOnClickListener { onPick(Tab.READY) } }

    init {
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(colors.paper)
        setPadding(dp(12), 0, 0, 0)
        isClickable = true
        for (tab in listOf(lines, video, ready)) addView(tab, LayoutParams(LayoutParams.WRAP_CONTENT, dp(36)).apply { marginEnd = dp(8) })
        addView(View(context), LayoutParams(0, 1, 1f))
        addView(iconButton(context, R.drawable.immersion_more, R.string.immersion_more, colors.sub, onMore), LayoutParams(dp(48), dp(48)))
    }

    /** [canReady]: there's something to show before the video */
    fun show(picked: Tab, canReady: Boolean) {
        lines.on(picked == Tab.LINES)
        video.on(picked == Tab.VIDEO)
        ready.on(picked == Tab.READY)
        ready.visibility = if (canReady) View.VISIBLE else View.GONE
    }
}
