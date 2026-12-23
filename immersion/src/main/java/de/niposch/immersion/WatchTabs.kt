package de.niposch.immersion

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout

/** Above what's under the video: its lines, or the app's own page about it */
@SuppressLint("ViewConstructor")
internal class WatchTabs(context: Context, onPick: (lines: Boolean) -> Unit, onMore: () -> Unit) : LinearLayout(context) {
    private val colors = Colors(context)
    private val lines = Chip(context, colors).apply { setText(R.string.immersion_tab_lines); setOnClickListener { onPick(true) } }
    private val video = Chip(context, colors).apply { setText(R.string.immersion_tab_video); setOnClickListener { onPick(false) } }

    init {
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(colors.paper)
        setPadding(dp(12), 0, 0, 0)
        isClickable = true
        for (tab in listOf(lines, video)) addView(tab, LayoutParams(LayoutParams.WRAP_CONTENT, dp(36)).apply { marginEnd = dp(8) })
        addView(View(context), LayoutParams(0, 1, 1f))
        addView(iconButton(context, R.drawable.immersion_more, R.string.immersion_more, colors.sub, onMore), LayoutParams(dp(48), dp(48)))
    }

    fun show(linesPicked: Boolean) {
        lines.on(linesPicked)
        video.on(!linesPicked)
    }
}
