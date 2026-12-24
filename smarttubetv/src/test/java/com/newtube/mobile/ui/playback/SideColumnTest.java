package com.newtube.mobile.ui.playback;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** NEWTUBE(tablet-page): which windows put Up next beside the video, and how wide. */
public class SideColumnTest {
    @Test
    public void onlyALargeScreenOnItsSide() {
        assertEquals(0f, MobilePlaybackActivity.sideColumnWidthDp(false, 915, 411), 0f); // a phone on its side
        assertEquals(0f, MobilePlaybackActivity.sideColumnWidthDp(true, 800, 1280), 0f); // a tablet upright
        assertEquals(0f, MobilePlaybackActivity.sideColumnWidthDp(true, 900, 1300), 0f); // a big one upright
        assertEquals(0f, MobilePlaybackActivity.sideColumnWidthDp(true, 640, 600), 0f); // half of a split screen
    }

    @Test
    public void aThirdOfTheWindowWithinReason() {
        assertEquals(320f, MobilePlaybackActivity.sideColumnWidthDp(true, 900, 600), 0f);
        assertEquals(408f, MobilePlaybackActivity.sideColumnWidthDp(true, 1200, 800), 0.1f);
        assertEquals(420f, MobilePlaybackActivity.sideColumnWidthDp(true, 1600, 1000), 0f);
    }
}
