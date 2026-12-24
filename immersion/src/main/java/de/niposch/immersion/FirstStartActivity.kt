package de.niposch.immersion

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import java.util.Locale
import java.util.concurrent.Executors

/**
 * The first start, in two steps: the languages, then whether a tapped word will be looked up. The
 * second looks again each time it's in front, as what's missing is put right in another app.
 */
class FirstStartActivity : Activity() {
    private val settings by lazy { Settings(this) }
    private val colors by lazy { Colors(this) }
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var page: LinearLayout
    private var step = 0
    private var asked = 0 // tells an answer of Yomitori's from an older one's

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings.started = true
        step = savedInstanceState?.getInt(STEP) ?: 0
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

    override fun onResume() {
        super.onResume()
        show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STEP, step)
    }

    override fun onPause() {
        super.onPause()
        asked++ // no more questions until it's back
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (step > 0) go(0) else @Suppress("DEPRECATION") super.onBackPressed()
    }

    private fun go(to: Int) {
        step = to
        show()
    }

    private fun show() {
        asked++
        if (step == 0) showLanguages() else checkYomitori()
    }

    private fun showLanguages() {
        start(getString(R.string.first_languages))
        val learned = settings.learned.takeIf { settings.learningPicked }
        card(R.string.first_learning, learned?.joinToString(", ", transform = Settings::nameOf)) { ImmersionMenu.chooseLearned(this, settings, ::show) }
        // Not translated into itself, but one of several learned may be
        val main = settings.translation.takeIf { listOf(it) != learned }
        choice(R.string.first_main, main, without = learned?.singleOrNull()) { settings.translation = it }
        button(R.string.first_next, main = true) { go(1) }.apply {
            isEnabled = learned != null && main != null
            alpha = if (isEnabled) 1f else 0.4f
        }
    }

    /** What Yomitori can do for the languages learned, and what's missing */
    private fun checkYomitori() {
        val yomitori = Yomitori.installed(this)
        // Of several, those it doesn't know open elsewhere, which the first tap says
        val languages = settings.learned.filter { yomitori?.knows(it) ?: (it in Yomitori.NEWEST_KNOWS) }
        val newer = settings.learned.filter { yomitori?.needsUpdateFor(it) == true }
        when {
            newer.isNotEmpty() -> missing(R.string.immersion_yomitori_old_title, getString(R.string.immersion_yomitori_old_language, newer.joinToString(", ", transform = Settings::nameOf)), R.string.immersion_update_yomitori) {
                Updates.openYomitori(this, yomitori)
            }
            languages.isEmpty() -> elsewhere(getString(R.string.first_other, settings.learned.joinToString(", ", transform = Settings::nameOf)), getString(R.string.first_other_text))
            yomitori == null && Build.VERSION.SDK_INT < 30 -> elsewhere(getString(R.string.first_old_android), getString(R.string.first_old_android_text))
            yomitori == null -> missing(R.string.first_missing, R.string.first_missing_text, R.string.immersion_get_yomitori) { Updates.openYomitori(this, null) }
            yomitori.fit == Yomitori.Fit.YOMITORI_TOO_OLD ->
                missing(R.string.immersion_yomitori_old_title, R.string.immersion_yomitori_old, R.string.immersion_update_yomitori) { Updates.openYomitori(this, yomitori) }
            yomitori.fit == Yomitori.Fit.KIKITORI_TOO_OLD ->
                missing(R.string.immersion_kikitori_old_title, R.string.immersion_kikitori_old, R.string.immersion_update_kikitori) { Updates.openKikitori(this) }
            else -> askYomitori(yomitori, languages)
        }
    }

    /** [again]: what's on the page stays until there's an answer */
    private fun askYomitori(yomitori: Yomitori, languages: List<String>, again: Boolean = false) {
        if (!again) start(getString(R.string.first_checking))
        val question = ++asked
        worker.execute {
            val dictionaries = languages.associateWith { yomitori.dictionaryFor(applicationContext, it) }
            runOnUiThread {
                if (question != asked || isDestroyed) return@runOnUiThread
                if (Yomitori.Dictionary.COMING in dictionaries.values) {
                    if (!again) {
                        start(getString(R.string.first_coming))
                        text(getString(R.string.first_coming_text))
                        button(R.string.immersion_done, main = true) { finishSetup() }
                    }
                    page.postDelayed({ if (question == asked) askYomitori(yomitori, languages, again = true) }, AGAIN_MS)
                } else if (Yomitori.Dictionary.MISSING in dictionaries.values) {
                    val without = languages.filter { dictionaries[it] == Yomitori.Dictionary.MISSING }
                    missing(R.string.first_empty, getString(R.string.first_empty_text, without.joinToString(", ", transform = Settings::nameOf)), R.string.first_open_yomitori) {
                        Lookup.setUp(this, yomitori, without, settings.translation)
                    }
                } else {
                    start(getString(if (dictionaries.values.all { it == Yomitori.Dictionary.THERE }) R.string.first_ready else R.string.first_installed))
                    text(getString(R.string.first_try))
                    for (language in languages.take(MOST_SENTENCES)) sentence(yomitori, language)
                    button(R.string.immersion_done, main = true) { finishSetup() }
                }
            }
        }
    }

    private fun missing(title: Int, text: Int, button: Int, open: () -> Unit) = missing(title, getString(text), button, open)

    private fun missing(title: Int, text: String, button: Int, open: () -> Unit) {
        start(getString(title))
        text(text)
        button(button, main = true, open)
        button(R.string.immersion_not_now, main = false) { finishSetup() }
    }

    /** Words go to another app than Yomitori, if there's one */
    private fun elsewhere(title: String, text: String) {
        start(title)
        if (Lookup.hasOtherApp(this)) {
            text(text)
            sentence(null, settings.learning)
        } else text(getString(R.string.first_no_app))
        button(R.string.immersion_done, main = true) { finishSetup() }
    }

    /** Looks words up just as a line in a video does */
    private fun sentence(yomitori: Yomitori?, language: String) {
        add(CueTextView(this).apply {
            text = SENTENCES.getValue(language)
            textSize = 28f
            setTextColor(colors.ink)
            onCharacter = { at ->
                val moment = Moment(text.toString(), at, language, null, "", "", screenBounds(), characterBounds(), null, null)
                if (!Lookup.send(this@FirstStartActivity, moment, yomitori)) UpdateDialog.show(this@FirstStartActivity, null, {}, language)
            }
        }, top = 32)
    }

    /** The home screen would have asked for notifications, which the player's buttons there need */
    private fun finishSetup() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        else finish()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) = finish()

    /** An empty page, with the bird and [title] */
    private fun start(title: String) {
        page.removeAllViews()
        page.addView(ImageView(this).apply {
            setImageResource(R.drawable.kikitori_bird)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(page.dp(72), page.dp(64)).apply { bottomMargin = page.dp(16) })
        text(getString(R.string.first_step, step + 1, 2), size = 14f, top = 0)
        add(TextView(this).apply {
            text = title
            textSize = 28f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(colors.ink)
        }, top = 8)
    }

    private fun text(text: String, size: Float = 18f, top: Int = 16) = add(TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(colors.sub)
    }, top)

    /** A card with a language to pick, among all but [without] */
    private fun choice(label: Int, now: String?, without: String? = null, set: (String) -> Unit) {
        val languages = Settings.LANGUAGES.filter { it != without }
        card(label, now?.let(Settings::nameOf)) {
            AlertDialog.Builder(this)
                .setTitle(label)
                .setSingleChoiceItems(languages.map(Settings::nameOf).toTypedArray(), languages.indexOf(now)) { dialog, which ->
                    set(languages[which])
                    dialog.dismiss()
                    show()
                }
                .showRounded(this)
        }
    }

    /** A card with a [label] and what's picked, if anything is; a tap picks */
    private fun card(label: Int, now: String?, pick: () -> Unit) {
        add(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(14))
            background = RippleDrawable(ColorStateList.valueOf(colors.ink.alpha(40)), rounded(colors.card, dp(20)), null)
            addView(TextView(context).apply { setText(label); textSize = 14f; setTextColor(colors.sub) })
            addView(TextView(context).apply {
                text = now ?: getString(R.string.first_choose)
                textSize = 20f
                setTextColor(if (now == null) colors.blue else colors.ink)
            })
            setOnClickListener { pick() }
        }, top = 16)
    }

    private fun button(label: Int, main: Boolean, onClick: () -> Unit): Button = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
        setText(label)
        isAllCaps = false
        textSize = 16f
        setTextColor(if (main) colors.onBlue else colors.blue)
        if (main) background = RippleDrawable(ColorStateList.valueOf(colors.onBlue.alpha(60)), rounded(colors.blue, dp(26)), null)
        minHeight = dp(52)
        setOnClickListener { onClick() }
        add(this, top = if (main) 32 else 8)
    }

    private fun add(view: View, top: Int) = page.addView(view, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = page.dp(top) })

    internal companion object {
        private const val STEP = "step"
        private const val MOST_SENTENCES = 3
        private const val MOST_WIDE = 560
        private const val AGAIN_MS = 2000L

        fun open(activity: Activity) = activity.startActivity(Intent(activity as Context, FirstStartActivity::class.java))

        /** "I study the language every day", or nearly */
        val SENTENCES = mapOf(
            "ja" to "毎日、日本語を勉強しています。",
            "en" to "I learn a little English every day.",
            "de" to "Ich lerne jeden Tag ein bisschen Deutsch.",
            "es" to "Aprendo un poco de español todos los días.",
            "fr" to "J'apprends un peu de français chaque jour.",
            "it" to "Imparo un po' di italiano ogni giorno.",
            "pt" to "Aprendo um pouco de português todos os dias.",
            "nl" to "Ik leer elke dag een beetje Nederlands.",
            "pl" to "Codziennie uczę się trochę polskiego.",
            "ru" to "Каждый день я немного учу русский язык.",
            "ko" to "저는 매일 한국어를 조금씩 공부해요.",
            "zh" to "我每天都学一点中文。",
            "vi" to "Mỗi ngày tôi học một chút tiếng Việt.",
            "id" to "Saya belajar sedikit bahasa Indonesia setiap hari.",
            "tr" to "Her gün biraz Türkçe öğreniyorum.",
            "ar" to "أتعلم القليل من العربية كل يوم.",
            "hi" to "मैं हर दिन थोड़ी हिंदी सीखता हूँ।",
            "sv" to "Jag lär mig lite svenska varje dag.",
            "el" to "Μαθαίνω λίγα ελληνικά κάθε μέρα.",
            "uk" to "Щодня я трохи вивчаю українську мову.",
            "cs" to "Každý den se učím trochu česky.",
        )
    }
}
