package de.niposch.immersion

import android.content.Context
import java.util.Locale

/** How the translation under a line shows */
enum class Second(internal val icon: Int, internal val label: Int) {
    OFF(R.drawable.immersion_second_off, R.string.immersion_second_off),
    BLURRED(R.drawable.immersion_second_blurred, R.string.immersion_second_blurred),
    SHOWN(R.drawable.immersion_second_shown, R.string.immersion_second_shown),
}

/** What the video does once a line has been said */
internal enum class After(val icon: Int, val label: Int) {
    PLAY(R.drawable.immersion_after_play, R.string.immersion_after_play),
    PAUSE(R.drawable.immersion_after_pause, R.string.immersion_auto_pause),
    REPEAT(R.drawable.immersion_after_repeat, R.string.immersion_repeat),
}

/** What the immersion mode is set to; its own file, apart from the app's preferences. */
class Settings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("immersion", Context.MODE_PRIVATE)

    var enabled by flag("enabled", true)
    /** The first start was shown */
    var started by flag("started", false)
    /** What the home screen last had to say about the dictionaries ([Dictionaries.Notice]) */
    internal var noticed by text("noticed") { "NOTHING" }
    /** Words were last looked up in the Yomitori app, which is missed if it goes */
    var withYomitori by flag("with_yomitori", false)
    /** Words go to another dictionary app, picked when there was neither Yomitori nor a dictionary here */
    var otherApp by flag("other_app", false)
    /** Whether the language learned was picked, rather than taken for granted */
    val learningPicked get() = prefs.contains("learning")
    var autoPause by flag("auto_pause", false)
    var resume by flag("resume_after_lookup", true)
    /** The transcript beside the video in full screen */
    var sidePanelOpen by flag("side_panel_open", false)
    /** The language learned, the first of them if there are several */
    var learning by text("learning") { "ja" }
    /** All the languages learned, [learning] first */
    var learned: List<String>
        get() = (listOf(learning) + prefs.getString("learned", null).orEmpty().split(',').filter { it in LANGUAGES }).distinct()
        set(value) {
            if (value.isEmpty()) return
            prefs.edit().putString("learned", value.joinToString(",")).putString("learning", value.first()).apply()
        }
    /** The phone's language until another is picked */
    var translation by text("translation") { translationFor(Locale.getDefault().language, learning) }
    var textScale: Float
        get() = prefs.getFloat("text_scale", 1f)
        set(value) = prefs.edit().putFloat("text_scale", value).apply()
    var gaps: Gaps
        get() = Gaps.entries.firstOrNull { it.name == prefs.getString("gaps", null) } ?: Gaps.PLAY
        set(value) = prefs.edit().putString("gaps", value.name).apply()
    var second: Second
        get() = Second.entries.firstOrNull { it.name == prefs.getString("second", null) } ?: Second.BLURRED
        set(value) = prefs.edit().putString("second", value.name).apply()

    /** How much later than their own time [video]'s lines show */
    fun offset(video: String) = prefs.getLong("offset_$video", 0)
    fun setOffset(video: String, ms: Long) = prefs.edit().apply { if (ms == 0L) remove("offset_$video") else putLong("offset_$video", ms) }.apply()

    /** What "I know this" was tapped on before a video: words, and constructions by their id */
    fun known(grammar: Boolean): Set<String> = prefs.getStringSet(if (grammar) "known_grammar" else "known_words", null)?.toSet().orEmpty()
    fun addKnown(key: String, grammar: Boolean) = prefs.edit().putStringSet(if (grammar) "known_grammar" else "known_words", known(grammar) + key).apply()

    private fun flag(key: String, default: Boolean) = object : kotlin.properties.ReadWriteProperty<Settings, Boolean> {
        override fun getValue(thisRef: Settings, property: kotlin.reflect.KProperty<*>) = prefs.getBoolean(key, default)
        override fun setValue(thisRef: Settings, property: kotlin.reflect.KProperty<*>, value: Boolean) = prefs.edit().putBoolean(key, value).apply()
    }

    private fun text(key: String, default: () -> String) = object : kotlin.properties.ReadWriteProperty<Settings, String> {
        override fun getValue(thisRef: Settings, property: kotlin.reflect.KProperty<*>) = prefs.getString(key, null) ?: default()
        override fun setValue(thisRef: Settings, property: kotlin.reflect.KProperty<*>, value: String) = prefs.edit().putString(key, value).apply()
    }

    companion object {
        val LANGUAGES = listOf("ja", "en", "de", "es", "fr", "it", "pt", "nl", "pl", "ru", "ko", "zh", "vi", "id", "tr", "ar", "hi", "sv", "el", "uk", "cs")

        fun nameOf(language: String): String = Locale(language.substringBefore('-')).run { getDisplayLanguage(Locale.getDefault()).replaceFirstChar { it.titlecase(Locale.getDefault()) } }

        /** What to translate [learning] to on a phone in the language [phone]: English if that's no help */
        internal fun translationFor(phone: String, learning: String): String {
            val language = if (phone == "in") "id" else phone // Java's old code for Indonesian
            return if (language in LANGUAGES && language != learning) language else "en"
        }
    }
}
