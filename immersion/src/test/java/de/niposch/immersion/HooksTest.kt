package de.niposch.immersion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The few lines in NewTube's own files that start all this: a merge from upstream can drop one without breaking the build */
class HooksTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle").exists() && File(it, "smarttubetv").exists() }
    private val app = "smarttubetv/src/stmobile/java/com/newtube/mobile"

    private fun hooks(path: String, call: String) = File(root, path).readLines().count { call in it }

    @Test fun theBuildHasTheModule() {
        assertEquals(1, hooks("settings.gradle", "immersion/settings.gradle"))
        assertEquals(1, hooks("smarttubetv/build.gradle", "immersion/app.gradle"))
    }

    @Test fun everyWayAVideoOpensTellsWhichItIs() = assertEquals(4, hooks("$app/player/Media3PlayerController.java", "Immersion.open("))

    @Test fun theSoundPassesThroughTheTap() = assertEquals(1, hooks("$app/player/Media3PlayerInitializer.java", "Immersion.tap("))

    @Test fun thePlayerScreenStartsAndEndsIt() {
        assertEquals(1, hooks("$app/ui/playback/MobilePlaybackActivity.java", "Immersion.attach("))
        assertEquals(1, hooks("$app/ui/playback/MobilePlaybackActivity.java", "Immersion.detach("))
    }

    @Test fun theSettingsHaveTheirRow() = assertEquals(1, hooks("$app/ui/settings/SettingsPages.java", "Immersion.showSettings("))

    @Test fun theUpdaterReadsKikitorisReleases() {
        assertEquals(1, hooks("$app/update/AppUpdates.java", "Immersion.releasePage("))
        // Opened by its name: the module can't see the app's classes
        assertEquals("com.newtube.mobile.ui.update.MobileUpdateActivity", Updates.SHEET)
        assertTrue(File(root, "$app/ui/update/MobileUpdateActivity.java").exists())
    }
}
