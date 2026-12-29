package de.niposch.immersion

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors

/** A screen of text, cards and buttons one below the other, in the app's own theme */
abstract class PageActivity : Activity() {
    internal val colors by lazy { Colors(this) }
    protected val worker = Executors.newSingleThreadExecutor()
    protected lateinit var page: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(colors.paper)
            addView(page)
        }
        setContentView(scroll)
        val side = maxOf(scroll.dp(32), (resources.displayMetrics.widthPixels - scroll.dp(MOST_WIDE)) / 2)
        page.setPadding(side, page.dp(32), side, page.dp(32))
        scroll.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= 30) insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()).let { view.setPadding(it.left, it.top, it.right, it.bottom) }
            else @Suppress("DEPRECATION") view.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            insets
        }
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    /** An empty page, with the bird, what's [above] the title if anything, and [title] */
    protected fun start(title: String, above: String?) {
        page.removeAllViews()
        page.addView(ImageView(this).apply {
            setImageResource(R.drawable.kikitori_bird)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(page.dp(72), page.dp(64)).apply { bottomMargin = page.dp(16) })
        if (above != null) text(above, size = 14f, top = 0)
        add(TextView(this).apply {
            text = title
            textSize = 28f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(colors.ink)
        }, top = 8)
    }

    protected fun text(text: String, size: Float = 18f, top: Int = 16) = add(TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(colors.sub)
    }, top)

    protected fun button(label: Int, main: Boolean, onClick: () -> Unit): Button = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
        setText(label)
        isAllCaps = false
        textSize = 16f
        setTextColor(if (main) colors.onBlue else colors.blue)
        if (main) background = RippleDrawable(ColorStateList.valueOf(colors.onBlue.alpha(60)), rounded(colors.blue, dp(26)), null)
        minHeight = dp(52)
        setOnClickListener { onClick() }
        add(this, top = if (main) 32 else 8)
    }

    protected fun add(view: View, top: Int) = page.addView(view, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = page.dp(top) })

    private companion object {
        const val MOST_WIDE = 560
    }
}
