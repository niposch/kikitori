package com.newtube.mobile.ui.playback;

import static org.junit.Assert.assertEquals;

import android.app.Application;
import android.graphics.Rect;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

/** NEWTUBE(precise-seek): where a picture lies on its storyboard sheet: row by row, left to right. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class StoryboardFramesTest {
    @Test
    public void picturesRunAlongTheRows() {
        assertEquals(new Rect(0, 0, 160, 90), place(0));
        assertEquals(new Rect(640, 0, 800, 90), place(4));
        assertEquals(new Rect(0, 90, 160, 180), place(5));
        assertEquals(new Rect(640, 360, 800, 450), place(24));
    }

    private static Rect place(int index) {
        Rect place = new Rect();
        StoryboardFrames.placeOf(index, 5, 160, 90, place);
        return place;
    }
}
