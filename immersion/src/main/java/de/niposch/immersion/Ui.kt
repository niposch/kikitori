package de.niposch.immersion

import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageButton
import android.widget.TextView

internal fun View.dp(value: Number) = (value.toFloat() * resources.displayMetrics.density).toInt()

/** The app's colours: as its theme is, or [dark] whatever that is, as the player is in full screen */
internal class Colors(context: Context, dark: Boolean = false) {
    private val from = if (!dark) context else context.createConfigurationContext(Configuration(context.resources.configuration).apply {
        uiMode = uiMode and Configuration.UI_MODE_NIGHT_MASK.inv() or Configuration.UI_MODE_NIGHT_YES
    })
    val ink = from.getColor(R.color.kikitori_ink)
    val sub = from.getColor(R.color.kikitori_sub)
    val line = from.getColor(R.color.kikitori_line)
    val card = from.getColor(R.color.kikitori_card)
    val now = from.getColor(R.color.kikitori_teal_soft)
    val picked = from.getColor(R.color.kikitori_picked)
    val blue = from.getColor(R.color.kikitori_blue)
    val onBlue = from.getColor(R.color.kikitori_on_blue)
    /** The page's, which is black if the app's "Pure black" is on */
    val paper = if (dark) from.getColor(R.color.kikitori_paper) else context.color(android.R.attr.colorBackground, from.getColor(R.color.kikitori_paper))
}

private fun Context.color(attribute: Int, fallback: Int): Int {
    val value = TypedValue()
    if (!theme.resolveAttribute(attribute, value, true)) return fallback
    if (value.type in TypedValue.TYPE_FIRST_COLOR_INT..TypedValue.TYPE_LAST_COLOR_INT) return value.data
    return if (value.resourceId != 0) getColorStateList(value.resourceId)?.defaultColor ?: fallback else fallback
}

internal fun Int.alpha(alpha: Int) = Color.argb(alpha, Color.red(this), Color.green(this), Color.blue(this))

internal fun rounded(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = radius.toFloat() }

internal fun iconButton(context: Context, icon: Int, label: Int, tint: Int, onClick: () -> Unit) = ImageButton(context).apply {
    setImageResource(icon)
    imageTintList = ColorStateList.valueOf(tint)
    background = RippleDrawable(ColorStateList.valueOf(tint.alpha(60)), null, null)
    contentDescription = context.getString(label)
    minimumWidth = dp(48)
    minimumHeight = dp(48)
    setOnClickListener { onClick() }
}

/** A small rounded button that's filled while what it says is on */
internal class Chip(context: Context, private val colors: Colors) : TextView(context) {
    init {
        textSize = 14f
        gravity = Gravity.CENTER
        setTextColor(colors.ink)
        setPadding(dp(14), 0, dp(14), 0)
        isClickable = true
        on(false)
    }

    fun on(on: Boolean) {
        isSelected = on
        background = RippleDrawable(ColorStateList.valueOf(colors.ink.alpha(40)), rounded(if (on) colors.now else colors.card, dp(20)), null)
    }
}

/** Shown with the app's round corners and colours */
internal fun AlertDialog.Builder.showRounded(context: Context): AlertDialog = show().apply {
    val colors = Colors(context)
    val view = window?.decorView ?: return@apply
    window?.setBackgroundDrawable(InsetDrawable(rounded(colors.paper, view.dp(24)), view.dp(20)))
    for (button in listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL)) getButton(button)?.apply {
        isAllCaps = false
        setTextColor(colors.blue)
    }
}
