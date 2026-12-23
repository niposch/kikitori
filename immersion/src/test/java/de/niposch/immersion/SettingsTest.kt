package de.niposch.immersion

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsTest {
    @Test fun translatesToThePhonesLanguage() {
        assertEquals("de", Settings.translationFor("de", learning = "ja"))
        assertEquals("id", Settings.translationFor("in", learning = "ja"))
    }

    @Test fun orToEnglishIfThatsNoHelp() {
        assertEquals("en", Settings.translationFor("ja", learning = "ja"))
        assertEquals("en", Settings.translationFor("fi", learning = "ja"))
    }

    @Test fun everyLanguageHasASentenceToTry() = assertEquals(Settings.LANGUAGES.toSet(), FirstStartActivity.SENTENCES.keys)
}
