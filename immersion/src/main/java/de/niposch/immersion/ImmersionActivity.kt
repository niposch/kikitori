package de.niposch.immersion

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView

/** What the player does as its settings are changed, while the page with them is over it */
internal class PlayerSettings(
    val video: String?,
    /** What comes after a line; null if the video has none */
    val after: () -> After?,
    val onAfter: (After) -> Unit,
    /** The languages learned that the video has lines in, and the one shown */
    val here: () -> List<String>,
    val language: () -> String?,
    val onLanguage: (String) -> Unit,
    val onLanguages: () -> Unit,
    val onLook: () -> Unit,
    val onOffset: () -> Unit,
)

/** The immersion mode's settings, from the app's own or from the player, which adds those of its video. */
class ImmersionActivity : PageActivity() {
    private val settings by lazy { Settings(this) }
    /** Null too if the player went while this was open */
    private val player get() = over.takeIf { intent.getBooleanExtra(PLAYER, false) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        page.gravity = Gravity.TOP
        page.setPadding(page.paddingLeft, page.dp(12), page.paddingRight, page.paddingBottom)
        page.clipToPadding = false
    }

    /** Anew each time, as the dictionaries may have been changed on their page */
    override fun onResume() {
        super.onResume()
        show()
    }

    private fun show() {
        val activity = this
        val box = page
        box.removeAllViews()
        fun label(text: Int) = box.addView(TextView(activity).apply { setText(text); textSize = 14f; setTextColor(colors.sub); setPadding(0, box.dp(14), 0, box.dp(4)) })
        fun header(text: Int) = box.addView(TextView(activity).apply {
            setText(text)
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(colors.ink)
            setPadding(0, box.dp(28), 0, 0)
            if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
        })
        fun switch(text: Int, on: Boolean, set: (Boolean) -> Unit) = box.addView(Switch(activity).apply {
            setText(text)
            textSize = 16f
            setTextColor(colors.ink)
            isChecked = on
            minHeight = dp(48)
            setOnCheckedChangeListener { _, checked -> set(checked) }
        })
        fun language(text: Int, now: String, set: (String) -> Unit) {
            label(text)
            box.addView(Spinner(activity).apply {
                adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, Settings.LANGUAGES.map(Settings::nameOf))
                setSelection(Settings.LANGUAGES.indexOf(now).coerceAtLeast(0))
                minimumHeight = dp(48)
                onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                    private var chosen = now
                    override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                        val language = Settings.LANGUAGES[position]
                        if (language != chosen) { chosen = language; set(language); player?.onLanguages?.invoke() }
                    }
                    override fun onNothingSelected(parent: AdapterView<*>?) {}
                }
            })
        }
        /** One of a few, all to be seen */
        fun choice(text: Int, names: List<String>, now: Int, set: (Int) -> Unit) {
            label(text)
            val chips = names.map { Chip(activity, colors).apply { this.text = it } }
            chips.forEachIndexed { i, chip ->
                chip.on(i == now)
                chip.setOnClickListener { set(i); chips.forEach { it.on(it === chip) } }
            }
            box.addView(LinearLayout(activity).apply {
                for (chip in chips) addView(chip, LinearLayout.LayoutParams(0, box.dp(40), 1f).apply { marginEnd = box.dp(8) })
            })
        }
        fun words(text: Int, names: List<Int>, now: Int, set: (Int) -> Unit) = choice(text, names.map(activity::getString), now, set)
        /** A value with a button on either side */
        fun stepper(text: Int, steps: List<Pair<String, () -> Unit>>, value: () -> String) {
            label(text)
            val shown = TextView(activity).apply { this.text = value(); textSize = 16f; setTextColor(colors.ink); gravity = Gravity.CENTER }
            box.addView(LinearLayout(activity).apply {
                gravity = Gravity.CENTER_VERTICAL
                fun button(name: String, action: () -> Unit) = addView(TextView(activity).apply {
                    this.text = name
                    textSize = 16f
                    gravity = Gravity.CENTER
                    setTextColor(colors.blue)
                    setOnClickListener { action(); shown.text = value() }
                }, LinearLayout.LayoutParams(0, box.dp(48), 1f))
                steps.take(steps.size / 2).forEach { button(it.first, it.second) }
                addView(shown, LinearLayout.LayoutParams(0, box.dp(48), 1.4f))
                steps.drop(steps.size / 2).forEach { button(it.first, it.second) }
            })
        }

        bar(getString(R.string.immersion_title))
        mode()
        switch(R.string.immersion_enabled, settings.enabled) { settings.enabled = it; player?.onLanguages?.invoke() }

        val video = player?.video
        val after = player?.after?.invoke()
        val here = player?.here?.invoke().orEmpty()
        if (video != null) {
            header(R.string.immersion_this_video)
            // It has lines in several of the languages learned: which of them
            if (here.size > 1) choice(R.string.immersion_language_here, here.map(Settings::nameOf), here.indexOf(player?.language?.invoke())) { player?.onLanguage?.invoke(here[it]) }
            fun move(by: Long): () -> Unit = { settings.setOffset(video, settings.offset(video) + by); player?.onOffset?.invoke() }
            stepper(R.string.immersion_timing, listOf("−0.5" to move(-500), "−0.1" to move(-100), "+0.1" to move(100), "+0.5" to move(500))) { "%+.1f s".format(settings.offset(video) / 1000f) }
        }

        header(R.string.immersion_languages)
        label(R.string.immersion_learning)
        box.addView(TextView(activity).apply {
            fun name() { this.text = settings.learned.joinToString(", ", transform = Settings::nameOf) }
            name()
            textSize = 16f
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(48)
            setTextColor(colors.blue)
            setOnClickListener { ImmersionMenu.chooseLearned(activity, settings) { name(); player?.onLanguages?.invoke() } }
        })
        language(R.string.immersion_translation_language, settings.translation) { settings.translation = it }

        header(R.string.immersion_lines)
        if (after != null) words(R.string.immersion_after, listOf(R.string.immersion_after_play_short, R.string.immersion_after_pause_short, R.string.immersion_after_repeat_short), after.ordinal) { player?.onAfter?.invoke(After.entries[it]) }
        words(R.string.immersion_second, listOf(R.string.immersion_second_off_short, R.string.immersion_second_blurred_short, R.string.immersion_second_shown_short), settings.second.ordinal) { settings.second = Second.entries[it]; player?.onLook?.invoke() }
        words(R.string.immersion_gaps, listOf(R.string.immersion_gaps_play, R.string.immersion_gaps_fast, R.string.immersion_gaps_skip), settings.gaps.ordinal) { settings.gaps = Gaps.entries[it]; player?.onLook?.invoke() }
        fun size(by: Float): () -> Unit = { settings.textScale = (settings.textScale + by).coerceIn(0.7f, 2f); player?.onLook?.invoke() }
        stepper(R.string.immersion_text_size, listOf("−" to size(-0.1f), "+" to size(0.1f))) { "%d %%".format(Math.round(settings.textScale * 100)) }
        switch(R.string.immersion_resume, settings.resume) { settings.resume = it }

        if (player == null) button(R.string.immersion_set_up_again, main = false) { FirstStartActivity.open(activity) }
    }

    /** Whether Yomitori is used, in a card to be seen first; a tap leads to the page that changes it */
    private fun mode() = add(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(14), dp(20), dp(16))
        background = RippleDrawable(ColorStateList.valueOf(colors.ink.alpha(40)), rounded(colors.now, dp(20)), null)
        fun line(text: String, size: Float, color: Int) = TextView(context).also { it.text = text; it.textSize = size; it.setTextColor(color); addView(it) }
        line(getString(R.string.dictionaries_title), 14f, colors.sub)
        line(getString(Dictionaries.mode(context)), 20f, colors.ink).apply { setTypeface(typeface, Typeface.BOLD) }
        line(getString(Dictionaries.about(context)), 14f, colors.sub)
        line(getString(R.string.dictionaries_change), 16f, colors.blue).setPadding(0, dp(8), 0, 0)
        setOnClickListener { DictionariesActivity.open(this@ImmersionActivity) }
    }, top = 8)

    internal companion object {
        private const val PLAYER = "player"
        /** The player this is over; it's in the same process, and lets go of it when it closes */
        var over: PlayerSettings? = null

        fun open(activity: Activity, player: PlayerSettings? = null) {
            if (player != null) over = player
            // Not left for another app: no picture-in-picture
            activity.startActivity(Intent(activity, ImmersionActivity::class.java).putExtra(PLAYER, player != null).addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION))
        }
    }
}

internal object ImmersionMenu {
    /** The languages learned, to tick; at least one. Those ticked before stay in front */
    fun chooseLearned(activity: Activity, settings: Settings, then: () -> Unit) {
        val before = if (settings.learningPicked) settings.learned else emptyList()
        val ticked = before.toMutableList()
        val all = before + (Settings.LANGUAGES - before.toSet())
        val dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.immersion_learning)
            .setMultiChoiceItems(all.map(Settings::nameOf).toTypedArray(), BooleanArray(all.size) { all[it] in ticked }) { dialog, which, on ->
                if (on) ticked += all[which] else ticked -= all[which]
                (dialog as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).apply {
                    isEnabled = ticked.isNotEmpty()
                    alpha = if (isEnabled) 1f else 0.4f
                }
            }
            .setPositiveButton(R.string.immersion_done) { _, _ ->
                if (ticked.isEmpty() || ticked == before) return@setPositiveButton
                settings.learned = ticked
                // Not translated into the only one learned
                if (ticked.size == 1 && settings.translation == ticked[0]) settings.translation = Settings.translationFor(java.util.Locale.getDefault().language, ticked[0])
                then()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .showRounded(activity)
        dialog.listView.isScrollbarFadingEnabled = false
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).apply {
            isEnabled = ticked.isNotEmpty()
            alpha = if (isEnabled) 1f else 0.4f
        }
    }
}
