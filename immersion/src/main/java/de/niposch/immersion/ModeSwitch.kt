package de.niposch.immersion

import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout

/**
 * The bird among the player's own buttons, before CC: one tap turns the immersion mode off for ordinary watching,
 * and on again. Found by name, so a NewTube that names them otherwise only lacks the switch; the settings have it too.
 */
internal class ModeSwitch(controls: View, private val session: ImmersionSession) {
    private val captions = controls.named("mobile_player_subtitles")
    private val row = captions?.parent as? LinearLayout
    private val title = controls.named("mobile_player_title")
    private val button = ImageButton(controls.context).apply {
        setPadding(dp(12), dp(12), dp(12), dp(12))
        scaleType = ImageView.ScaleType.FIT_CENTER
        background = captions?.background?.constantState?.newDrawable(resources)?.mutate()
        setOnClickListener { session.toggleMode() }
        setOnLongClickListener { session.showMenu(); true }
    }

    init {
        if (captions != null && row != null) {
            row.addView(button, row.indexOfChild(captions), LinearLayout.LayoutParams(captions.layoutParams.width, captions.layoutParams.height))
            title?.widen(captions.layoutParams.width) // it ends where the buttons start
        }
    }

    fun show(on: Boolean) {
        button.setImageResource(if (on) R.drawable.immersion_on else R.drawable.immersion_off)
        button.contentDescription = button.context.getString(if (on) R.string.immersion_is_on else R.string.immersion_is_off)
    }

    fun remove() {
        if (captions == null || row == null) return
        row.removeView(button)
        title?.widen(-captions.layoutParams.width)
    }

    private fun View.widen(by: Int) = setPaddingRelative(paddingStart, paddingTop, paddingEnd + by, paddingBottom)

    private fun View.named(name: String): View? {
        val id = resources.getIdentifier(name, "id", context.packageName)
        return if (id == 0) null else (this as? ViewGroup)?.findViewById(id)
    }
}
