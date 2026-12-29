package de.niposch.immersion

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The first start, in two steps: the languages, then what a tapped word is looked up in: Yomitori if
 * it's there, else that or dictionaries of Kikitori's own, whichever is picked. The
 * second looks again each time it's in front, as what's missing is put right on another screen. It
 * also comes alone, when nothing looks words up any more or yet, as after Yomitori was uninstalled.
 */
class FirstStartActivity : PageActivity() {
    private val settings by lazy { Settings(this) }
    private var step = 0
    /** Only what words are looked up in */
    private val alone get() = intent.getBooleanExtra(ALONE, false)
    private var asked = 0 // tells an answer of Yomitori's from an older one's

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings.started = true
        step = savedInstanceState?.getInt(STEP) ?: if (alone) 1 else 0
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

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (step > 0 && !alone) go(0) else @Suppress("DEPRECATION") super.onBackPressed()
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
        val yomitori = Yomitori.inUse(this)
        // Of several, those it doesn't know open elsewhere, which the first tap says
        val languages = settings.learned.filter { yomitori?.knows(it) ?: (it in Yomitori.NEWEST_KNOWS) }
        val newer = settings.learned.filter { yomitori?.needsUpdateFor(it) == true }
        when {
            newer.isNotEmpty() -> missing(R.string.immersion_yomitori_old_title, getString(R.string.immersion_yomitori_old_language, newer.joinToString(", ", transform = Settings::nameOf)), R.string.immersion_update_yomitori) {
                Updates.openYomitori(this, yomitori)
            }
            languages.isEmpty() -> elsewhere(getString(R.string.first_other, settings.learned.joinToString(", ", transform = Settings::nameOf)), getString(R.string.first_other_text))
            yomitori == null && Build.VERSION.SDK_INT < 30 -> elsewhere(getString(R.string.first_old_android), getString(R.string.first_old_android_text))
            yomitori == null -> chooseDictionaries(languages)
            yomitori.fit == Yomitori.Fit.YOMITORI_TOO_OLD ->
                missing(R.string.immersion_yomitori_old_title, R.string.immersion_yomitori_old, R.string.immersion_update_yomitori) { Updates.openYomitori(this, yomitori) }
            yomitori.fit == Yomitori.Fit.KIKITORI_TOO_OLD ->
                missing(R.string.immersion_kikitori_old_title, R.string.immersion_kikitori_old, R.string.immersion_update_kikitori) { Updates.openKikitori(this) }
            else -> askYomitori(yomitori, languages)
        }
    }

    /** Nothing looks words up yet: Kikitori's own dictionaries, or Yomitori */
    private fun chooseDictionaries(languages: List<String>) {
        val gone = Dictionaries.gone(this)
        start(getString(if (gone) R.string.dictionaries_gone else R.string.dictionaries_choose))
        text(getString(if (gone) UpdateDialog.goneText(this) else R.string.first_choose_text), size = 16f, top = 8)
        if (gone) way(R.string.first_alone, R.string.first_alone_gone, R.string.dictionaries_gone_download, main = true) {
            // Asked already: the same ones, without another question
            if (Dictionaries.remembers(this)) { Dictionaries.downloadSame(this); show() } else Dictionaries.manageHere(this, settings, languages)
        } else way(R.string.first_alone, R.string.first_alone_text, R.string.dictionaries_here, main = true) { Dictionaries.manageHere(this, settings, languages) }
        way(R.string.first_with, R.string.first_with_text, if (gone) R.string.dictionaries_gone_again else R.string.immersion_get_yomitori, main = false) { Updates.openYomitori(this, null) }
        button(R.string.immersion_not_now, main = false) { finishSetup() }
        text(getString(R.string.first_later), size = 14f, top = 8)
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
                        start(getString(if (yomitori.own) R.string.first_coming_here else R.string.first_coming))
                        text(getString(R.string.first_coming_text))
                        button(R.string.immersion_done, main = true) { finishSetup() }
                    }
                    page.postDelayed({ if (question == asked) askYomitori(yomitori, languages, again = true) }, AGAIN_MS)
                } else if (Yomitori.Dictionary.MISSING in dictionaries.values) {
                    val without = languages.filter { dictionaries[it] == Yomitori.Dictionary.MISSING }
                    val names = without.joinToString(", ", transform = Settings::nameOf)
                    if (yomitori.own) missing(R.string.first_empty_here, getString(R.string.first_empty_here_text, names), R.string.first_choose_dictionaries) { Dictionaries.manageHere(this, settings, without) }
                    else {
                        start(getString(R.string.first_empty))
                        text(getString(R.string.first_found), size = 16f, top = 8)
                        way(R.string.first_with, R.string.first_empty_with, R.string.first_open_yomitori, main = true) { Lookup.setUp(this, yomitori, without, settings.translation) }
                        way(R.string.first_alone, R.string.first_alone_text, R.string.dictionaries_here, main = false) { Dictionaries.manageHere(this, settings, languages) }
                        button(R.string.immersion_not_now, main = false) { finishSetup() }
                    }
                } else {
                    start(getString(if (yomitori.own) R.string.first_ready_here else if (dictionaries.values.all { it == Yomitori.Dictionary.THERE }) R.string.first_ready else R.string.first_installed))
                    if (!yomitori.own) text(getString(R.string.first_found_ready))
                    text(getString(R.string.first_try))
                    for (language in languages.take(MOST_SENTENCES)) sentence(yomitori, language)
                    button(R.string.immersion_done, main = true) { finishSetup() }
                    if (!yomitori.own && Yomitori.own(this) != null) button(R.string.first_alone_instead, main = false) { DictionariesActivity.open(this) }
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
        Dictionaries.asked(this)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), LAST)
        else finish()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) { if (requestCode == LAST) finish() }

    private fun start(title: String) = start(title, above = if (alone) null else getString(R.string.first_step, step + 1, 2))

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

    internal companion object {
        private const val STEP = "step"
        private const val ALONE = "alone"
        private const val LAST = 71
        private const val MOST_SENTENCES = 3
        private const val AGAIN_MS = 2000L

        /** With [dictionaries], it only asks what words are looked up in */
        fun open(activity: Activity, dictionaries: Boolean = false) = activity.startActivity(Intent(activity as Context, FirstStartActivity::class.java).putExtra(ALONE, dictionaries))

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
