package de.niposch.immersion

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle

/**
 * The Yomitori on this device, and whether the two apps understand each other. It says which versions
 * of the lookup intent it knows in the meta-data of the activity that takes it (its docs/lookup-intent.md);
 * the lookup is sent in the newest one both know. The version goes up only for a breaking change.
 */
internal class Yomitori(val component: ComponentName, newest: Int?, oldest: Int?, private val languages: Set<String> = SINCE_EVER) {
    enum class Fit { FITS, YOMITORI_TOO_OLD, KIKITORI_TOO_OLD }

    /** The version to send */
    val version = minOf(NEWEST, newest ?: 0)
    val fit = fit(newest, oldest)

    /** Whether it can look up words of [language] (ja, or ja-JP) */
    fun knows(language: String) = language.substringBefore('-').lowercase() in languages

    /** Whether it has other languages than Japanese to set up */
    val hasLanguages get() = languages != SINCE_EVER

    enum class Dictionary { THERE, COMING, MISSING }

    /**
     * Whether it has a dictionary for [language]; null if it doesn't say, as before 6.7.0. It may have
     * to be started for the answer, so not on the main thread.
     */
    fun dictionaryFor(context: Context, language: String): Dictionary? = ask(context, "status", null, null)?.let {
        when {
            it.getStringArray("READY").orEmpty().contains(language.substringBefore('-').lowercase()) -> Dictionary.THERE
            it.getBoolean("COMING") -> Dictionary.COMING
            else -> Dictionary.MISSING
        }
    }

    /** [lines] translated on the phone, if it has the models for that; not on the main thread, it takes a moment for each */
    fun translate(context: Context, lines: List<String>, from: String, to: String): List<String>? =
        ask(context, "translate", to, Bundle().apply {
            putString("LANGUAGE", from.substringBefore('-').lowercase())
            putStringArray("TEXTS", lines.toTypedArray())
        })?.getStringArray("TEXTS")?.toList()?.takeIf { it.size == lines.size }

    private fun ask(context: Context, what: String, about: String?, extras: Bundle?): Bundle? =
        runCatching { context.contentResolver.call(Uri.parse("content://${component.packageName}.status"), what, about, extras) }.getOrNull()

    companion object {
        /** The versions of the lookup intent this app can send */
        const val NEWEST = 1
        const val OLDEST = 1

        /** What a Yomitori knows that doesn't say, and what one still to be installed surely does */
        val SINCE_EVER = setOf("ja")

        /** What the newest one looks up, for who has none yet */
        val NEWEST_KNOWS = "ja,en,es,fr,de,it,ko,zh,pt,ru,nl,sv,tr,pl,el,uk,cs,id".split(',').toSet()

        fun languages(said: String?) = said?.split(',')?.map { it.trim().lowercase() }?.filter { it.isNotEmpty() }?.toSet()?.ifEmpty { null } ?: SINCE_EVER

        private const val META = "de.niposch.yomitori.lookup."
        private const val RELEASE = "de.niposch.yomitori"
        private const val DEBUG = "$RELEASE.debug"
        private const val LANGUAGES = "$RELEASE.languages"

        /** What [newest] and [oldest] of Yomitori's mean for an app that can send [ours]. None: from before it said so */
        fun fit(newest: Int?, oldest: Int?, ours: IntRange = OLDEST..NEWEST): Fit = when {
            newest == null || newest < ours.first -> Fit.YOMITORI_TOO_OLD
            ours.last < (oldest ?: 1) -> Fit.KIKITORI_TOO_OLD
            else -> Fit.FITS
        }

        /** This experiment's debug build looks for Yomitori's of the same first, then its debug build, a release for the release */
        fun preferred(debug: Boolean) = if (debug) listOf(LANGUAGES, DEBUG, RELEASE) else listOf(RELEASE, DEBUG)

        fun installed(context: Context): Yomitori? {
            val found = context.packageManager
                .queryIntentActivities(Intent(Lookup.ACTION).setType("text/plain"), PackageManager.GET_META_DATA)
                .map { it.activityInfo }.filter { it.exported }
            return preferred(isDebug(context)).firstNotNullOfOrNull { name -> found.firstOrNull { it.packageName == name } }?.let {
                fun number(key: String) = it.metaData?.getInt(META + key, 0)?.takeIf { value -> value > 0 }
                Yomitori(ComponentName(it.packageName, it.name), number("VERSION"), number("MIN_VERSION"), languages(it.metaData?.getString(META + "LANGUAGES")))
            }
        }

        fun isDebug(context: Context) = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    }
}
