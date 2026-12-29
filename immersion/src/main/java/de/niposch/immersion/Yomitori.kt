package de.niposch.immersion

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import de.niposch.yomitori.LookUpTextActivity
import de.niposch.yomitori.Protocol
import de.niposch.yomitori.dictionary.DictionaryDb
import de.niposch.yomitori.dictionary.get
import de.niposch.yomitori.handover.Sharing
import de.niposch.yomitori.language.Language

/**
 * The Yomitori that looks words up: the app on this device, or [own], the part of it in this app, which is
 * asked in the same way (docs/immersion/dictionaries.md). And whether the two apps understand each other. It says which versions
 * of the lookup intent it knows in the meta-data of the activity that takes it (its docs/lookup-intent.md);
 * the lookup is sent in the newest one both know. The version goes up only for a breaking change.
 */
internal class Yomitori(val component: ComponentName, newest: Int?, oldest: Int?, private val languages: Set<String> = SINCE_EVER, val own: Boolean = false) {
    enum class Fit { FITS, YOMITORI_TOO_OLD, KIKITORI_TOO_OLD }

    /** The version to send */
    val version = minOf(NEWEST, newest ?: 0)
    val fit = fit(newest, oldest)

    /** Whether it can look up words of [language] (ja, or ja-JP) */
    fun knows(language: String) = language.substringBefore('-').lowercase() in languages

    /** Whether a newer one looks up [language], which this one doesn't */
    fun needsUpdateFor(language: String) = !knows(language) && language.substringBefore('-').lowercase() in NEWEST_KNOWS

    /** Whether it has other languages than Japanese to set up */
    val hasLanguages get() = languages != SINCE_EVER

    enum class Dictionary { THERE, COMING, MISSING }

    /**
     * Whether it has a dictionary for [language]; null if it doesn't say, as before 6.7.0. It may have
     * to be started for the answer, so not on the main thread.
     */
    fun dictionaryFor(context: Context, language: String): Dictionary? = ask(context, Protocol.Ask.STATUS, null, null)?.let {
        when {
            it.getStringArray(Protocol.Key.READY).orEmpty().contains(language.substringBefore('-').lowercase()) -> Dictionary.THERE
            it.getBoolean(Protocol.Key.COMING) -> Dictionary.COMING
            else -> Dictionary.MISSING
        }
    }

    /** [lines] translated on the phone, if it has the models for that; not on the main thread, it takes a moment for each */
    fun translate(context: Context, lines: List<String>, from: String, to: String): List<String>? =
        ask(context, Protocol.Ask.TRANSLATE, to, Bundle().apply {
            putString(Protocol.Key.LANGUAGE, from.substringBefore('-').lowercase())
            putStringArray(Protocol.Key.TEXTS, lines.toTypedArray())
        })?.getStringArray(Protocol.Key.TEXTS)?.toList()?.takeIf { it.size == lines.size }

    /** The words in [lines]; null if it can't say, being too old for that or without dictionaries. Not on the main thread, as the next two */
    fun words(context: Context, lines: List<String>, language: String): LineWords? {
        val answer = askAll(context, Protocol.Ask.WORDS, lines, language) ?: return null
        val all = answer.flatMap { (first, said) ->
            val words = said.getStringArray(Protocol.Key.WORDS).orEmpty()
            val readings = said.getStringArray(Protocol.Key.READINGS).orEmpty()
            val numbers = listOf(Protocol.Key.LINES, Protocol.Key.STARTS, Protocol.Key.ENDS, Protocol.Key.RANKS, Protocol.Key.STATES).map { said.getIntArray(it) ?: IntArray(0) }
            if (readings.size != words.size || numbers.any { it.size != words.size }) return null
            val (at, starts, ends, ranks, states) = numbers
            words.indices.map { LineWord(first + at[it], starts[it], ends[it], words[it], readings[it], ranks[it], states[it]) }
        }
        return LineWords(all, answer.any { it.second.getBoolean(Protocol.Key.ANKI) })
    }

    /** [previews] with what they mean, without those it has no meaning for */
    fun withMeanings(context: Context, previews: List<Preview>, language: String): List<Preview>? {
        val meanings = ask(context, Protocol.Ask.MEANINGS, null, Bundle().apply {
            putString(Protocol.Key.LANGUAGE, language.substringBefore('-').lowercase())
            putStringArray(Protocol.Key.WORDS, previews.map { it.key }.toTypedArray())
            putStringArray(Protocol.Key.READINGS, previews.map { it.reading ?: it.title }.toTypedArray())
        })?.getStringArray(Protocol.Key.MEANINGS)?.takeIf { it.size == previews.size } ?: return null
        return previews.zip(meanings) { it, meaning -> Preview(it.key, it.title, it.reading, meaning, it.times, it.line, it.start, it.end) }.filter { it.meaning.isNotEmpty() }
    }

    /** The grammar in [lines]; none if it doesn't have its download for that */
    fun grammar(context: Context, lines: List<String>, language: String): List<LineGrammar> = askAll(context, Protocol.Ask.GRAMMAR, lines, language).orEmpty().flatMap { (first, said) ->
        val texts = listOf(Protocol.Key.IDS, Protocol.Key.NAMES, Protocol.Key.MEANINGS).map { said.getStringArray(it).orEmpty() }
        val numbers = listOf(Protocol.Key.LINES, Protocol.Key.STARTS, Protocol.Key.ENDS, Protocol.Key.LEVELS).map { said.getIntArray(it) ?: IntArray(0) }
        val size = texts[0].size
        if (texts.any { it.size != size } || numbers.any { it.size != size }) return emptyList()
        (0 until size).map { LineGrammar(first + numbers[0][it], numbers[1][it], numbers[2][it], texts[0][it], texts[1][it], texts[2][it], numbers[3][it]) }
    }

    /** [what] of [lines], as many at a time as it takes, each answer with its first line's index; null if it fails once */
    private fun askAll(context: Context, what: String, lines: List<String>, language: String): List<Pair<Int, Bundle>>? =
        (if (lines.isEmpty()) listOf(lines) else lines.chunked(Protocol.Ask.MOST_TEXTS)).mapIndexed { i, some ->
            i * Protocol.Ask.MOST_TEXTS to (ask(context, what, null, Bundle().apply {
                putString(Protocol.Key.LANGUAGE, language.substringBefore('-').lowercase())
                putStringArray(Protocol.Key.TEXTS, some.toTypedArray())
            }) ?: return null)
        }

    private fun ask(context: Context, what: String, about: String?, extras: Bundle?): Bundle? =
        runCatching { context.contentResolver.call(Uri.parse("content://${component.packageName}.status"), what, about, extras) }.getOrNull()

    companion object {
        /** The versions of the lookup intent this app can send */
        const val NEWEST = Protocol.NEWEST
        const val OLDEST = Protocol.OLDEST

        /** What a Yomitori knows that doesn't say, and what one still to be installed surely does */
        val SINCE_EVER = setOf("ja")

        /** What the newest one looks up, for who has none yet */
        val NEWEST_KNOWS = Language.ALL.mapTo(HashSet()) { it.code }

        fun languages(said: String?) = said?.split(',')?.map { it.trim().lowercase() }?.filter { it.isNotEmpty() }?.toSet()?.ifEmpty { null } ?: SINCE_EVER

        private const val RELEASE = Protocol.YOMITORI
        private const val DEBUG = RELEASE + Protocol.DEBUG

        /** What [newest] and [oldest] of Yomitori's mean for an app that can send [ours]. None: from before it said so */
        fun fit(newest: Int?, oldest: Int?, ours: IntRange = OLDEST..NEWEST): Fit = when {
            newest == null || newest < ours.first -> Fit.YOMITORI_TOO_OLD
            ours.last < (oldest ?: 1) -> Fit.KIKITORI_TOO_OLD
            else -> Fit.FITS
        }

        /** A debug build looks for Yomitori's debug build first, a release for the release */
        fun preferred(debug: Boolean) = if (debug) listOf(DEBUG, RELEASE) else listOf(RELEASE, DEBUG)

        fun installed(context: Context): Yomitori? {
            val found = context.packageManager
                .queryIntentActivities(Intent(Protocol.LOOK_UP).setType("text/plain"), PackageManager.GET_META_DATA)
                .map { it.activityInfo }.filter { it.exported }
            return preferred(isDebug(context)).firstNotNullOfOrNull { name -> found.firstOrNull { it.packageName == name } }?.let {
                fun number(key: String) = it.metaData?.getInt(key, 0)?.takeIf { value -> value > 0 }
                Yomitori(ComponentName(it.packageName, it.name), number(Protocol.Meta.VERSION), number(Protocol.Meta.MIN_VERSION), languages(it.metaData?.getString(Protocol.Meta.LANGUAGES)))
            }
        }

        /** The part of Yomitori in this app; null before Android 11, which it needs */
        fun own(context: Context): Yomitori? = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) null else Yomitori(
            ComponentName(context.packageName, LookUpTextActivity::class.java.name), Protocol.NEWEST, Protocol.OLDEST, NEWEST_KNOWS, own = true,
        )

        /** Whether the part in this app has dictionaries */
        fun ownSetUp(context: Context) = own(context) != null && DictionaryDb.get(context).dictionaries().isNotEmpty()

        /** The one that looks words up now; null if there's none, or it's still to be set up */
        fun inUse(context: Context): Yomitori? = pick(Sharing.chosen(context), installed(context), own(context)) { ownSetUp(context) }

        /**
         * [own] if the two were separated. Else the [installed] one, and without it [own] if it has dictionaries: those
         * kept when the two began to share, or while Yomitori was uninstalled.
         */
        fun <T : Any> pick(shared: Boolean?, installed: T?, own: T?, ownSetUp: () -> Boolean): T? = when {
            shared == false && own != null -> own
            installed != null -> installed
            else -> own?.takeIf { ownSetUp() }
        }

        fun isDebug(context: Context) = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    }
}
