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

    /** The page's name beside a way back, as on the app's other settings pages */
    protected fun bar(title: String) = page.addView(LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(iconButton(context, R.drawable.immersion_back, R.string.immersion_back, colors.ink) { finish() }, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = -dp(8) })
        addView(TextView(context).apply {
            text = title
            textSize = 22f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(colors.ink)
            setPadding(dp(8), 0, 0, 0)
        })
    }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

    protected fun text(text: String, size: Float = 18f, top: Int = 16) = add(TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(colors.sub)
    }, top)

    /** One of the ways to go on: what it is, and its own button. The [main] one stands out */
    protected fun way(title: Int, about: Int, label: Int, main: Boolean, onClick: () -> Unit) = add(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(16), dp(20), dp(16))
        background = rounded(if (main) colors.now else colors.card, dp(20)).apply { if (main) setStroke(dp(2), this@PageActivity.colors.blue) }
        addView(TextView(context).apply { setText(title); textSize = 20f; setTypeface(typeface, Typeface.BOLD); setTextColor(colors.ink) })
        addView(TextView(context).apply { setText(about); textSize = 15f; setTextColor(colors.sub); setPadding(0, dp(4), 0, dp(12)) })
        addView(made(label, main, onClick), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }, top = 16)

    protected fun button(label: Int, main: Boolean, onClick: () -> Unit): Button = made(label, main, onClick).also { add(it, top = if (main) 32 else 8) }

    private fun made(label: Int, main: Boolean, onClick: () -> Unit) = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
        setText(label)
        isAllCaps = false
        textSize = 16f
        setTextColor(if (main) colors.onBlue else colors.blue)
        if (main) background = RippleDrawable(ColorStateList.valueOf(colors.onBlue.alpha(60)), rounded(colors.blue, dp(26)), null)
        minHeight = dp(52)
        setOnClickListener { onClick() }
    }

    protected fun add(view: View, top: Int) = page.addView(view, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = page.dp(top) })

    private companion object {
        const val MOST_WIDE = 560
    }
}
