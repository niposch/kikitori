package com.newtube.mobile.ui.playback;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * NEWTUBE(gestures): the switches for the player's optional swipes (issue #12): up and down on the
 * sides of the fullscreen video set the brightness (left) and the volume (right), and sideways
 * anywhere on the video seeks. The brightness and volume swipes are off by default: they cover
 * three quarters of the screen, where YouTube's swipe down leaves fullscreen. The
 * fullscreen swipes (up into it, down out of it) and swipe down to minimize are YouTube's own and
 * always on.
 *
 * <p>A private preferences file, like the mobile flavor's other one-off stores (CastPrefs,
 * ThemeMode). The player reads the switches when a swipe starts, so a change applies to the next
 * swipe without a restart.</p>
 */
public final class PlayerGesturePrefs {

    private static final String PREFS_NAME = "newtube_gestures";
    private static final String KEY_LEVEL_SWIPES = "level_swipes";
    private static final String KEY_SEEK_SWIPE = "seek_swipe";
    private static final String KEY_PRECISE_HINTS = "precise_seek_hints";
    /** Nothing on the seek bar shows that it can be pulled up, so its first drags say it. */
    private static final int PRECISE_HINTS = 3;

    private PlayerGesturePrefs() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /** Swipe up and down on the left (brightness) and right (volume) of the fullscreen video. */
    public static boolean isLevelSwipesOn(Context context) {
        return prefs(context).getBoolean(KEY_LEVEL_SWIPES, false);
    }

    public static void setLevelSwipesOn(Context context, boolean on) {
        prefs(context).edit().putBoolean(KEY_LEVEL_SWIPES, on).apply();
    }

    /** Swipe sideways on the video to seek. */
    public static boolean isSeekSwipeOn(Context context) {
        return prefs(context).getBoolean(KEY_SEEK_SWIPE, true);
    }

    public static void setSeekSwipeOn(Context context, boolean on) {
        prefs(context).edit().putBoolean(KEY_SEEK_SWIPE, on).apply();
    }

    /** Whether this drag on the seek bar should say that pulling up seeks precisely; counts it. */
    static boolean takePreciseSeekHint(Context context) {
        int shown = prefs(context).getInt(KEY_PRECISE_HINTS, 0);
        if (shown >= PRECISE_HINTS) {
            return false;
        }
        prefs(context).edit().putInt(KEY_PRECISE_HINTS, shown + 1).apply();
        return true;
    }

    /** They found it: no more hints. */
    static void onPreciseSeekUsed(Context context) {
        prefs(context).edit().putInt(KEY_PRECISE_HINTS, PRECISE_HINTS).apply();
    }
}
