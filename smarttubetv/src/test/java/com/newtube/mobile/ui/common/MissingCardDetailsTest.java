package com.newtube.mobile.ui.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;

import org.json.JSONException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

/** Cards that YouTube's home feed sends without a title. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class MissingCardDetailsTest {
    private static final long DAY_MS = 24L * 60 * 60 * 1000;
    /** 2026-12-17T17:00:08Z, the answer's publishDate. */
    private static final long PUBLISHED_MS = 1_797_526_808_000L;
    /** The web player's answer, shortened: refused for playback, and still names the video. */
    private static final String ANSWER = "{\"playabilityStatus\":{\"status\":\"UNPLAYABLE\"},"
            + "\"videoDetails\":{\"videoId\":\"Cqj7raivnKI\",\"title\":\"A song\",\"lengthSeconds\":\"191\","
            + "\"viewCount\":\"1818107\",\"author\":\"MEDA\"},"
            + "\"microformat\":{\"playerMicroformatRenderer\":{\"publishDate\":\"2026-12-17T09:00:08-08:00\"}}}";

    private final Context mContext = RuntimeEnvironment.getApplication();

    @Test
    public void aCardWithNothingButItsIdIsCompleted() throws Exception {
        Video video = video();
        assertTrue(MissingCardDetails.apply(mContext, video, MissingCardDetails.parse(ANSWER), PUBLISHED_MS + 9 * DAY_MS));
        assertEquals("A song", video.getTitle());
        assertEquals("MEDA • 1.8M views • 9 days ago", video.secondTitle.toString());
        assertEquals("MEDA", video.getAuthor());
        assertEquals("3:11", video.badge);
        assertFalse(MissingCardDetails.isMissing(video));
    }

    @Test
    public void whatTheFeedSaidStays() throws Exception {
        Video video = video();
        video.secondTitle = "From the feed";
        video.badge = "3:12";
        MissingCardDetails.apply(mContext, video, MissingCardDetails.parse(ANSWER), PUBLISHED_MS);
        assertEquals("From the feed", video.secondTitle.toString());
        assertEquals("3:12", video.badge);
    }

    @Test
    public void theCardStaysTheSameItemOfTheList() throws Exception {
        Video video = video();
        Video before = video();
        MissingCardDetails.apply(mContext, video, MissingCardDetails.parse(ANSWER), PUBLISHED_MS);
        assertEquals(before, video);
    }

    @Test
    public void lengthsReadLikeYouTubes() throws Exception {
        assertEquals("0:42", badge(42));
        assertEquals("15:32", badge(932));
        assertEquals("1:00:05", badge(3605));
    }

    @Test
    public void aLiveStreamGetsNoLength() throws Exception {
        Video video = video();
        MissingCardDetails.Details details = MissingCardDetails.parse(ANSWER);
        details.live = true;
        MissingCardDetails.apply(mContext, video, details, PUBLISHED_MS);
        assertTrue(video.isLive);
        assertNull(video.badge);
    }

    @Test
    public void onlySingleVideosWithoutATitleAreAskedFor() {
        assertTrue(MissingCardDetails.isMissing(video()));
        Video titled = video();
        titled.title = "Title";
        assertFalse(MissingCardDetails.isMissing(titled));
        Video mix = video();
        mix.playlistId = "RDCqj7raivnKI";
        mix.badge = "Mix";
        assertFalse(MissingCardDetails.isMissing(mix));
        Video channel = new Video();
        channel.channelId = "UC";
        assertFalse(MissingCardDetails.isMissing(channel));
    }

    @Test
    public void aRemovedVideoIsAnAnswerAndARefusalIsNot() throws Exception {
        assertNull(MissingCardDetails.parse("{\"playabilityStatus\":{\"status\":\"ERROR\"}}").title);
        assertThrows(JSONException.class,
                () -> MissingCardDetails.parse("{\"playabilityStatus\":{\"status\":\"LOGIN_REQUIRED\"}}"));
    }

    private String badge(long seconds) throws Exception {
        Video video = video();
        MissingCardDetails.Details details = MissingCardDetails.parse(ANSWER);
        details.lengthSeconds = seconds;
        MissingCardDetails.apply(mContext, video, details, PUBLISHED_MS);
        return video.badge;
    }

    private static Video video() {
        Video video = new Video();
        video.videoId = "Cqj7raivnKI";
        return video;
    }
}
