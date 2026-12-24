package de.niposch.immersion

import android.net.Uri
import com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle
import java.net.HttpURLConnection
import java.net.URL

/** Picks a video's caption tracks and downloads them whole. */
object CaptionLoader {
    class Source(val url: String, val language: String, val automatic: Boolean)

    /** Whether [language]'s automatic track is there: it's made from what's said, so that's the language spoken */
    private fun isSpoken(subtitles: List<MediaSubtitle>?, language: String) = subtitles.orEmpty().any { it.isAutomatic() && it.languageCode.isLanguage(language) }

    /** Which of the languages [learned] a video has lines in: the one it's spoken in first, as its automatic track says or else the video's title and description ([about]), then in their order */
    fun languages(subtitles: List<MediaSubtitle>?, learned: List<String>, about: String = ""): List<String> {
        val there = learned.filter { pick(subtitles, it) != null }
        if (there.size < 2) return there
        val spoken = there.firstOrNull { isSpoken(subtitles, it) } ?: TextLanguage.of(about, there) ?: return there
        return listOf(spoken) + (there - spoken)
    }

    /** [language]'s track, one written by people before an automatic one; null if the video has none */
    fun pick(subtitles: List<MediaSubtitle>?, language: String): Source? = subtitles.orEmpty()
        .filter { it.baseUrl != null && it.languageCode.isLanguage(language) && !it.baseUrl.contains("&tlang=") }
        .minByOrNull { if (it.isAutomatic()) 1 else 0 }
        ?.let { Source(it.baseUrl, it.languageCode, it.isAutomatic()) }

    /** [language]'s own track if people wrote one, else YouTube's translation of [original] */
    fun pickTranslation(subtitles: List<MediaSubtitle>?, original: Source, language: String): Source? {
        if (original.language.isLanguage(language)) return null
        pick(subtitles, language)?.takeUnless { it.automatic }?.let { return it }
        // It translates into Chinese only by its script
        return Source(original.url + "&tlang=" + (if (language == "zh") "zh-Hans" else language), language, original.automatic)
    }

    fun load(source: Source): Track {
        val connection = URL(json3(source.url)).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        try {
            if (connection.responseCode != 200) throw java.io.IOException("captions HTTP ${connection.responseCode}")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            // What YouTube says to a client it doesn't trust
            if (body.isBlank()) throw java.io.IOException("captions empty")
            return Track(Captions.parse(body, source.automatic), source.language, source.automatic)
        } finally {
            connection.disconnect()
        }
    }

    fun json3(url: String): String {
        val uri = Uri.parse(url)
        val out = uri.buildUpon().clearQuery()
        for (name in uri.queryParameterNames) if (name != "fmt") uri.getQueryParameters(name).forEach { out.appendQueryParameter(name, it) }
        return out.appendQueryParameter("fmt", "json3").build().toString()
    }

    private fun MediaSubtitle.isAutomatic() = type == "asr"

    private fun String?.isLanguage(language: String) = this != null && substringBefore('-').equals(language, ignoreCase = true)
}
