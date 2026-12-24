package de.niposch.immersion

import de.niposch.immersion.Yomitori.Companion.fit
import de.niposch.immersion.Yomitori.Fit.FITS
import de.niposch.immersion.Yomitori.Fit.KIKITORI_TOO_OLD
import de.niposch.immersion.Yomitori.Fit.YOMITORI_TOO_OLD
import org.junit.Assert.assertEquals
import org.junit.Test

class YomitoriTest {
    @Test fun theSameVersionFits() = assertEquals(FITS, fit(1, 1, 1..1))

    @Test fun aYomitoriThatDoesntSayIsTooOld() = assertEquals(YOMITORI_TOO_OLD, fit(null, null, 1..1))

    @Test fun aNewerYomitoriFitsWhileItKnowsTheOldVersion() {
        assertEquals(FITS, fit(3, 1, 1..1))
        assertEquals(FITS, fit(3, 2, 1..2))
        assertEquals(KIKITORI_TOO_OLD, fit(3, 2, 1..1))
    }

    @Test fun anOlderYomitoriFitsWhileThisAppCanSendItsVersion() {
        assertEquals(FITS, fit(1, 1, 1..2))
        assertEquals(YOMITORI_TOO_OLD, fit(1, 1, 2..3))
    }

    @Test fun aYomitoriThatDoesntSayKnowsJapanese() {
        assertEquals(setOf("ja"), Yomitori.languages(null))
        assertEquals(setOf("ja"), Yomitori.languages(" "))
        assertEquals(setOf("ja", "es", "de"), Yomitori.languages("ja, es,DE"))
    }

    @Test fun anUpdateHelpsWithALanguageOnlyTheNewestKnows() {
        val old = Yomitori(android.content.ComponentName("a", "b"), 1, 1)
        assertEquals(true, old.needsUpdateFor("fr"))
        assertEquals(true, old.needsUpdateFor("pt-BR"))
        assertEquals(false, old.needsUpdateFor("ja-JP"))
        assertEquals(false, old.needsUpdateFor("vi"))
    }

    @Test fun eachBuildLooksForItsOwnKindFirst() {
        assertEquals("de.niposch.yomitori.debug", Yomitori.preferred(debug = true).first())
        assertEquals("de.niposch.yomitori", Yomitori.preferred(debug = false).first())
    }
}
