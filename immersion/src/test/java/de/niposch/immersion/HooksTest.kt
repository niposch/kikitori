package de.niposch.immersion

import de.niposch.yomitori.Protocol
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

    @Test fun itsPageChangesColours() = assertEquals(1, hooks("$app/ui/playback/MobilePlaybackActivity.java", "Immersion.recolour("))

    @Test fun thePlayersPreviousAndNextGoByLines() = assertEquals(2, hooks("$app/ui/playback/MobilePlaybackActivity.java", "Immersion.step("))

    @Test fun soDoHeadphonesAndTheNotification() = assertEquals(2, hooks("$app/ui/playback/MobilePlaybackService.java", "Immersion.stepInFront("))

    /** How the session tells full screen, whichever way the screen is; the other place is picture-in-picture */
    @Test fun fullScreenIsAVideoAsHighAsTheScreen() = assertEquals(2, hooks("$app/ui/playback/MobilePlaybackActivity.java", "lp.height = LinearLayout.LayoutParams.MATCH_PARENT;"))

    /** Found by name, and what's missing is silently left alone */
    @Test fun thePlayersButtonsHaveTheirNames() {
        val layout = File(root, "smarttubetv/src/stmobile/res/layout/activity_mobile_playback.xml").readText()
        for (name in listOf("subtitles", "title", "transport", "play_pause", "previous", "next")) assertTrue(name, "@+id/mobile_player_$name\"" in layout)
    }

    @Test fun theHomeScreenHasItsBand() {
        assertEquals(1, hooks("$app/ui/browse/MobileBrowseActivity.java", "Immersion.colourStatusBar("))
        assertEquals(1, hooks("$app/ui/browse/BrowseTopBar.java", "R.id.kikitori_bird"))
        assertEquals(1, hooks("smarttubetv/src/stmobile/res/layout/activity_mobile_browse.xml", "@drawable/kikitori_band"))
    }

    @Test fun theHomeScreenLeadsToTheFirstStart() {
        assertEquals(1, hooks("$app/ui/browse/MobileBrowseActivity.java", "Immersion.firstStart("))
        assertEquals(1, hooks("$app/ui/browse/MobileBrowseActivity.java", "Immersion.firstStartDue("))
    }

    @Test fun theSettingsHaveTheirRow() = assertEquals(1, hooks("$app/ui/settings/SettingsPages.java", "Immersion.showSettings("))

    @Test fun soDoTheDictionaries() {
        assertEquals(1, hooks("$app/ui/settings/SettingsPages.java", "Immersion.dictionaries("))
        assertEquals(1, hooks("$app/ui/settings/SettingsPages.java", "Immersion.showDictionaries("))
    }

    /** The two manifests can't use the names both apps are built with, so they're compared here */
    @Test fun theManifestsSayWhatTheAppsAskFor() {
        val yomitori = File(root, "yomitori/app/src/main/AndroidManifest.xml").readText()
        for (name in listOf(Protocol.LOOK_UP, Protocol.TAKE_OVER, Protocol.CHECK_UPDATE, Protocol.Meta.VERSION, Protocol.Meta.MIN_VERSION, Protocol.Meta.LANGUAGES)) assertTrue(name, "\"$name\"" in yomitori)
        val languages = Regex("\"${Protocol.Meta.LANGUAGES}\"\\s+android:value=\"([^\"]*)\"").find(yomitori)!!.groupValues[1]
        assertEquals(Yomitori.NEWEST_KNOWS, Yomitori.languages(languages))
        val kikitori = File(root, "immersion/src/main/AndroidManifest.xml").readText()
        for (name in listOf(Protocol.LOOK_UP, Protocol.KIKITORI_DICTIONARIES, Protocol.CHECK_UPDATE)) assertTrue(name, "\"$name\"" in kikitori)
    }

    /** Made, shown at the start, and brought up to date by the updater and by the You panel */
    @Test fun theHomeScreenSaysThereIsAnUpdate() {
        assertEquals(1, hooks("$app/ui/browse/MobileBrowseActivity.java", "new UpdateHint(this)"))
        assertEquals(3, hooks("$app/ui/browse/MobileBrowseActivity.java", "mUpdateHint.show("))
        assertEquals(1, hooks("smarttubetv/src/stmobile/res/layout/activity_mobile_browse.xml", "layout_constraintTop_toBottomOf=\"@id/kikitori_update_hint\""))
    }

    @Test fun theUpdaterReadsKikitorisReleases() {
        assertEquals(1, hooks("$app/update/AppUpdates.java", "Immersion.releasePage("))
        // Opened by its name: the module can't see the app's classes
        assertEquals("com.newtube.mobile.ui.update.MobileUpdateActivity", Updates.SHEET)
        assertTrue(File(root, "$app/ui/update/MobileUpdateActivity.java").exists())
    }
}
