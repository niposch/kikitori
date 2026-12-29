package de.niposch.immersion

import android.app.Activity
import android.app.AlertDialog
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.AdapterView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView

/** The immersion mode's settings, over the player or the app's own settings. */
internal object ImmersionMenu {
    /** [after] is what comes after a line, which only a player has; [here]: the languages learned that its video has lines in, [language] the one shown */
    fun show(activity: Activity, settings: Settings, video: String?, after: After? = null, onAfter: (After) -> Unit = {}, here: List<String> = emptyList(), language: String? = null, onLanguage: (String) -> Unit = {}, onLanguages: () -> Unit = {}, onLook: () -> Unit = {}, onOffset: () -> Unit = {}) {
        val colors = Colors(activity)
        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(12), dp(24), 0) }
        fun label(text: Int) = box.addView(TextView(activity).apply { setText(text); textSize = 13f; setPadding(0, box.dp(14), 0, box.dp(2)) })
        fun switch(text: Int, on: Boolean, set: (Boolean) -> Unit) = box.addView(Switch(activity).apply {
            setText(text)
            textSize = 16f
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
                        if (language != chosen) { chosen = language; set(language); onLanguages() }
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
            val shown = TextView(activity).apply { this.text = value(); textSize = 16f; gravity = Gravity.CENTER }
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

        switch(R.string.immersion_enabled, settings.enabled) { settings.enabled = it; onLanguages() }
        // The video has lines in several of the languages learned: which of them
        if (here.size > 1) choice(R.string.immersion_language_here, here.map(Settings::nameOf), here.indexOf(language)) { onLanguage(here[it]) }
        if (after != null) words(R.string.immersion_after, listOf(R.string.immersion_after_play_short, R.string.immersion_after_pause_short, R.string.immersion_after_repeat_short), after.ordinal) { onAfter(After.entries[it]) }
        words(R.string.immersion_second, listOf(R.string.immersion_second_off_short, R.string.immersion_second_blurred_short, R.string.immersion_second_shown_short), settings.second.ordinal) { settings.second = Second.entries[it]; onLook() }
        label(R.string.immersion_learning)
        box.addView(TextView(activity).apply {
            fun name() { this.text = settings.learned.joinToString(", ", transform = Settings::nameOf) }
            name()
            textSize = 16f
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(48)
            setTextColor(colors.blue)
            setOnClickListener { chooseLearned(activity, settings) { name(); onLanguages() } }
        })
        language(R.string.immersion_translation_language, settings.translation) { settings.translation = it }
        label(R.string.dictionaries_title)
        box.addView(TextView(activity).apply {
            text = Dictionaries.summary(activity)
            textSize = 16f
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(48)
            setTextColor(colors.blue)
            setOnClickListener { DictionariesActivity.open(activity) }
        })
        switch(R.string.immersion_resume, settings.resume) { settings.resume = it }
        words(R.string.immersion_gaps, listOf(R.string.immersion_gaps_play, R.string.immersion_gaps_fast, R.string.immersion_gaps_skip), settings.gaps.ordinal) { settings.gaps = Gaps.entries[it]; onLook() }
        fun size(by: Float): () -> Unit = { settings.textScale = (settings.textScale + by).coerceIn(0.7f, 2f); onLook() }
        stepper(R.string.immersion_text_size, listOf("−" to size(-0.1f), "+" to size(0.1f))) { "%d %%".format(Math.round(settings.textScale * 100)) }
        if (video != null) {
            fun move(by: Long): () -> Unit = { settings.setOffset(video, settings.offset(video) + by); onOffset() }
            stepper(R.string.immersion_timing, listOf("−0.5" to move(-500), "−0.1" to move(-100), "+0.1" to move(100), "+0.5" to move(500))) { "%+.1f s".format(settings.offset(video) / 1000f) }
        }
        AlertDialog.Builder(activity)
            .setTitle(R.string.immersion_title)
            .setView(ScrollView(activity).apply { addView(box) })
            .setPositiveButton(R.string.immersion_done, null)
            .apply { if (video == null) setNeutralButton(R.string.immersion_set_up_again) { _, _ -> FirstStartActivity.open(activity) } }
            .showRounded(activity)
    }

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
