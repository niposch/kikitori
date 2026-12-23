package de.niposch.immersion

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Rect
import android.text.Spannable
import android.text.SpannableString
import android.text.style.BackgroundColorSpan
import android.view.GestureDetector
import android.view.MotionEvent
import android.widget.TextView

/** A subtitle line as ordinary text, so screen readers (and Yomitori) can read it, that says which character was tapped. */
@SuppressLint("AppCompatCustomView", "ClickableViewAccessibility")
class CueTextView(context: Context) : TextView(context) {
    var onCharacter: ((Int) -> Unit)? = null
    var onHold: (() -> Unit)? = null
    var onFling: ((next: Boolean) -> Unit)? = null

    private val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = onCharacter != null || onHold != null
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            val at = characterAt(e.x, e.y)
            if (at != null) onCharacter?.invoke(at) else performClick()
            return true
        }
        override fun onLongPress(e: MotionEvent) { onHold?.invoke() }
        override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
            val fling = onFling ?: return false
            if (kotlin.math.abs(velocityX) < 2 * kotlin.math.abs(velocityY)) return false
            fling(velocityX < 0)
            return true
        }
    })

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (onCharacter == null && onHold == null) return super.onTouchEvent(event)
        return detector.onTouchEvent(event) || event.actionMasked != MotionEvent.ACTION_DOWN
    }

    /** The character under a point of this view; null beside the text */
    fun characterAt(x: Float, y: Float): Int? {
        val layout = layout ?: return null
        val inX = x - totalPaddingLeft + scrollX
        val inY = (y - totalPaddingTop + scrollY).toInt()
        if (inY < 0 || inY >= layout.height) return null
        val line = layout.getLineForVertical(inY)
        // A finger's width beside the line's ends still means the character there
        val slack = textSize / 2
        if (inX < layout.getLineLeft(line) - slack || inX > layout.getLineRight(line) + slack) return null
        val start = layout.getLineStart(line)
        val end = layout.getLineVisibleEnd(line)
        return (start until end).minByOrNull { i ->
            val (left, right) = edges(i, line)
            if (inX in left..right) 0f else minOf(kotlin.math.abs(inX - left), kotlin.math.abs(inX - right))
        }
    }

    private fun edges(i: Int, line: Int): Pair<Float, Float> {
        val a = layout.getPrimaryHorizontal(i)
        val b = if (i + 1 < layout.getLineEnd(line)) layout.getPrimaryHorizontal(i + 1) else layout.getLineRight(line)
        return minOf(a, b) to maxOf(a, b)
    }

    /** Where each character is on the screen, four numbers each (left, top, right, bottom) */
    fun characterBounds(): IntArray? {
        val layout = layout ?: return null
        val at = IntArray(2).also(::getLocationOnScreen)
        val x = at[0] + totalPaddingLeft - scrollX
        val y = at[1] + totalPaddingTop - scrollY
        val out = IntArray(text.length * 4)
        for (i in text.indices) {
            if (text[i] == '\n') continue
            val line = layout.getLineForOffset(i)
            val (left, right) = edges(i, line)
            out[i * 4] = x + left.toInt()
            out[i * 4 + 1] = y + layout.getLineTop(line)
            out[i * 4 + 2] = x + right.toInt()
            out[i * 4 + 3] = y + layout.getLineBottom(line)
        }
        return out
    }

    fun screenBounds(): Rect = Rect().also { r ->
        val at = IntArray(2).also(::getLocationOnScreen)
        r.set(at[0], at[1], at[0] + width, at[1] + height)
    }

    /** Where its words are on the screen, as far as they aren't scrolled away; null if none are */
    fun visibleBounds(): Rect? {
        val layout = layout ?: return null
        val r = Rect()
        if (!getGlobalVisibleRect(r)) return null
        // In the window, which in split screen isn't all of the screen
        val inWindow = IntArray(2).also(::getLocationInWindow)
        val onScreen = IntArray(2).also(::getLocationOnScreen)
        r.offset(onScreen[0] - inWindow[0], onScreen[1] - inWindow[1])
        // Not the empty rest of its row, with as much slack as [characterAt] has
        val slack = (textSize / 2).toInt()
        val x = onScreen[0] + totalPaddingLeft - scrollX
        val lines = 0 until layout.lineCount
        return r.takeIf { it.intersect(x + lines.minOf { layout.getLineLeft(it) }.toInt() - slack, r.top, x + lines.maxOf { layout.getLineRight(it) }.toInt() + slack, r.bottom) }
    }

    fun mark(range: IntRange?, color: Int) {
        val plain = text.toString()
        text = if (range == null) plain else SpannableString(plain).apply {
            setSpan(BackgroundColorSpan(color), range.first, minOf(range.last + 1, length), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    fun blur(on: Boolean) {
        // Blurred text needs drawing in software, and shouldn't be read out either
        setLayerType(if (on) LAYER_TYPE_SOFTWARE else LAYER_TYPE_NONE, null)
        paint.maskFilter = if (on) BlurMaskFilter(textSize / 1.6f, BlurMaskFilter.Blur.NORMAL) else null
        importantForAccessibility = if (on) IMPORTANT_FOR_ACCESSIBILITY_NO else IMPORTANT_FOR_ACCESSIBILITY_AUTO
        invalidate()
    }
}
