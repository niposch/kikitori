package de.niposch.immersion

import com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Test

class CaptionLoaderTest {
    /** A track in [language], [automatic] or by people */
    private fun track(language: String, automatic: Boolean = false) = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(MediaSubtitle::class.java)) { _, method, _ ->
        when (method.name) {
            "getBaseUrl" -> "https://example.org/$language"
            "getLanguageCode" -> language
            "getType" -> if (automatic) "asr" else null
            else -> if (method.returnType == Boolean::class.javaPrimitiveType) false else null
        }
    } as MediaSubtitle

    @Test fun theLanguageSpokenComesFirst() {
        val video = listOf(track("ja"), track("es-419"), track("de"), track("es", automatic = true))
        assertEquals(listOf("es", "ja"), CaptionLoader.languages(video, listOf("ja", "es")))
        // Nothing says what's spoken: in the order learned
        assertEquals(listOf("ja", "de"), CaptionLoader.languages(video, listOf("ja", "de", "fr")))
        // Its title and description do, though not if they're in none of those learned
        val people = listOf(track("ja"), track("de"), track("es"))
        assertEquals(listOf("de", "ja", "es"), CaptionLoader.languages(people, listOf("ja", "es", "de"), "Nicos Weg – Der Film\nLerne mit Nico, wie man sich begrüßt und nicht verläuft.").let { listOf(it[0]) + it.drop(1) })
        assertEquals("es", CaptionLoader.languages(people, listOf("ja", "es", "de"), "Cómo hacer pan en casa\nCon esta receta es muy fácil para los niños")[0])
        assertEquals("ja", CaptionLoader.languages(people, listOf("de", "ja"), "【東京】一人で散歩してみた")[0])
        assertEquals("ja", CaptionLoader.languages(people, listOf("ja", "de"), "Learn what to say with this song and how you use it")[0])
        assertEquals(emptyList<String>(), CaptionLoader.languages(video, listOf("ko")))
        assertEquals(emptyList<String>(), CaptionLoader.languages(null, listOf("ja")))
    }
}
