package de.niposch.immersion

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageButton
import android.widget.TextView

internal fun View.dp(value: Number) = (value.toFloat() * resources.displayMetrics.density).toInt()

internal fun Context.color(attribute: Int, fallback: Int): Int {
    val value = TypedValue()
    if (!theme.resolveAttribute(attribute, value, true)) return fallback
    if (value.type in TypedValue.TYPE_FIRST_COLOR_INT..TypedValue.TYPE_LAST_COLOR_INT) return value.data
    return if (value.resourceId != 0) getColorStateList(value.resourceId)?.defaultColor ?: fallback else fallback
}

internal fun Int.alpha(alpha: Int) = Color.argb(alpha, Color.red(this), Color.green(this), Color.blue(this))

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
internal class Chip(context: Context, private val ink: Int, private val accent: Int) : TextView(context) {
    init {
        textSize = 13f
        gravity = Gravity.CENTER
        setPadding(dp(12), 0, dp(12), 0)
        minHeight = dp(36)
        isClickable = true
        on(false)
    }

    fun on(on: Boolean) {
        isSelected = on
        setTextColor(ink)
        background = GradientDrawable().apply {
            cornerRadius = dp(18).toFloat()
            setColor(if (on) accent.alpha(90) else Color.TRANSPARENT)
            setStroke(dp(1), if (on) accent else ink.alpha(70))
        }
    }
}
