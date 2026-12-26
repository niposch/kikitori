package com.newtube.mobile.ui.common;

import android.content.Context;
import android.icu.text.CompactDecimalFormat;
import android.icu.text.RelativeDateTimeFormatter;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.format.DateUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import com.liskovsoft.googlecommon.common.locale.LocaleManager;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.okhttp.OkHttpManager;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.misc.NetPath;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.youtubeapi.common.helpers.AppClient;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * NEWTUBE(card-details): the title, channel, views, date and duration of a video card whose feed
 * came without them. Some rows of the signed-in TV home feed describe their videos in a shape the
 * parser finds no title in (yuliskov/SmartTube#6314), and the card was a bare thumbnail.
 *
 * <p>Whatever the row's shape, the card has its video id, so the details are asked for by that:
 * one small request (~8 KB) to YouTube's web player endpoint, without the account's token, and only
 * for a card being shown. That endpoint names the video even when it won't play it.</p>
 */
public final class MissingCardDetails {
    private static final String TAG = MissingCardDetails.class.getSimpleName();

    /** Told on the main thread that {@link #fill} can now complete this video. Held weakly. */
    public interface Listener {
        void onCardDetails(String videoId);
    }

    /** What the player endpoint says about a video. A null title: it knows no such video. */
    static final class Details {
        String title;
        String author;
        long lengthSeconds;
        long views = -1;
        long publishedMs = -1;
        boolean live;
    }

    private static final String URL = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false";
    private static final int MAX_KEPT = 500;
    private static final long RETRY_AFTER_MS = 60_000;

    private static final Map<String, Details> sDetails = new LinkedHashMap<String, Details>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Details> eldest) {
            return size() > MAX_KEPT;
        }
    };
    private static final Set<String> sInFlight = new HashSet<>();
    private static final Map<String, Long> sFailedAtMs = new HashMap<>();
    private static final CopyOnWriteArrayList<WeakReference<Listener>> sListeners = new CopyOnWriteArrayList<>();
    private static final Handler sMain = new Handler(Looper.getMainLooper());
    private static final ExecutorService sLookups = Executors.newFixedThreadPool(2, r -> {
        Thread thread = new Thread(r, "MissingCardDetails");
        thread.setDaemon(true);
        return thread;
    });

    private MissingCardDetails() {
    }

    public static void addListener(@NonNull Listener listener) {
        for (WeakReference<Listener> ref : sListeners) {
            Listener registered = ref.get();
            if (registered == null) {
                sListeners.remove(ref);
            } else if (registered == listener) {
                return;
            }
        }
        sListeners.add(new WeakReference<>(listener));
    }

    /** A single video without a title. A mix or playlist card isn't named after its first video. */
    public static boolean isMissing(@NonNull Video video) {
        String title = video.getTitle();
        return (title == null || title.trim().isEmpty())
                && video.videoId != null && !video.isMix() && !video.isPlaylistCard();
    }

    /**
     * Completes the card if its details are known, else asks for them (listeners hear when they
     * arrive). True when the video changed.
     */
    public static boolean fill(@NonNull Context context, @NonNull Video video) {
        if (!isMissing(video)) {
            return false;
        }
        Details details;
        synchronized (MissingCardDetails.class) {
            details = sDetails.get(video.videoId);
            if (details == null) {
                request(video.videoId);
                return false;
            }
        }
        return apply(context, video, details, System.currentTimeMillis());
    }

    /** Keeps whatever the feed did say. */
    @VisibleForTesting
    static boolean apply(Context context, Video video, Details details, long nowMs) {
        if (details.title == null) {
            return false;
        }
        video.title = details.title;
        if (video.secondTitle == null || video.secondTitle.toString().trim().isEmpty()) {
            video.secondTitle = metaLine(context, details, nowMs);
        }
        if (video.author == null) {
            video.author = details.author;
        }
        // The channel's id stays out: it is part of Video's identity, and ChannelAvatars finds it.
        if (details.live) {
            video.isLive = true;
        } else if ((video.badge == null || video.badge.isEmpty()) && details.lengthSeconds > 0) {
            video.badge = DateUtils.formatElapsedTime(details.lengthSeconds).replaceFirst("^0(\\d:)", "$1");
        }
        return true;
    }

    /** "Channel • 10K views • 2 days ago", like the lines YouTube writes itself. */
    private static String metaLine(Context context, Details details, long nowMs) {
        Locale locale = context.getResources().getConfiguration().getLocales().get(0);
        StringBuilder line = new StringBuilder(details.author != null ? details.author : "");
        if (details.views >= 0) {
            append(line, context.getString(R.string.mobile_card_views,
                    CompactDecimalFormat.getInstance(locale, CompactDecimalFormat.CompactStyle.SHORT).format(details.views)));
        }
        if (details.publishedMs > 0 && !details.live) {
            append(line, age(locale, nowMs - details.publishedMs));
        }
        return line.toString();
    }

    private static void append(StringBuilder line, String part) {
        if (line.length() > 0) {
            line.append(MetaSeparator.DOT);
        }
        line.append(part);
    }

    private static String age(Locale locale, long ageMs) {
        long minutes = Math.max(1, ageMs / DateUtils.MINUTE_IN_MILLIS);
        long hours = minutes / 60;
        long days = hours / 24;
        RelativeDateTimeFormatter.RelativeUnit unit;
        long count;
        if (hours < 1) {
            unit = RelativeDateTimeFormatter.RelativeUnit.MINUTES;
            count = minutes;
        } else if (days < 1) {
            unit = RelativeDateTimeFormatter.RelativeUnit.HOURS;
            count = hours;
        } else if (days < 14) {
            unit = RelativeDateTimeFormatter.RelativeUnit.DAYS;
            count = days;
        } else if (days < 30) {
            unit = RelativeDateTimeFormatter.RelativeUnit.WEEKS;
            count = days / 7;
        } else if (days < 365) {
            unit = RelativeDateTimeFormatter.RelativeUnit.MONTHS;
            count = days / 30;
        } else {
            unit = RelativeDateTimeFormatter.RelativeUnit.YEARS;
            count = days / 365;
        }
        return RelativeDateTimeFormatter.getInstance(locale)
                .format(count, RelativeDateTimeFormatter.Direction.LAST, unit);
    }

    /** Call with the class lock held. */
    private static void request(String videoId) {
        Long failedAt = sFailedAtMs.get(videoId);
        if (failedAt != null && SystemClock.uptimeMillis() - failedAt < RETRY_AFTER_MS || !sInFlight.add(videoId)) {
            return;
        }
        sLookups.execute(() -> lookup(videoId));
    }

    private static void lookup(String videoId) {
        long startMs = SystemClock.uptimeMillis();
        Details details = null;
        try {
            details = fetch(videoId);
        } catch (IOException | JSONException | RuntimeException e) {
            Log.d(TAG, "Details of %s failed: %s", videoId, e.getMessage());
        }
        synchronized (MissingCardDetails.class) {
            sInFlight.remove(videoId);
            if (details == null) {
                sFailedAtMs.put(videoId, SystemClock.uptimeMillis());
            } else {
                sFailedAtMs.remove(videoId);
                sDetails.put(videoId, details);
            }
        }
        NetPath.log("card-details video=" + videoId + " ms=" + (SystemClock.uptimeMillis() - startMs)
                + (details == null ? " failed" : details.title == null ? " none" : " found"));
        if (details != null && details.title != null) {
            sMain.post(() -> notifyListeners(videoId));
        }
    }

    private static void notifyListeners(String videoId) {
        for (WeakReference<Listener> ref : sListeners) {
            Listener listener = ref.get();
            if (listener == null) {
                sListeners.remove(ref);
            } else {
                listener.onCardDetails(videoId);
            }
        }
    }

    private static Details fetch(String videoId) throws IOException, JSONException {
        LocaleManager locale = LocaleManager.instance();
        JSONObject client = new JSONObject()
                .put("clientName", AppClient.WEB.getClientName())
                .put("clientVersion", AppClient.WEB.getClientVersion())
                .put("hl", locale.getLanguage())
                .put("gl", locale.getCountry());
        String body = new JSONObject()
                .put("context", new JSONObject().put("client", client))
                .put("videoId", videoId).toString();
        Request request = new Request.Builder().url(URL)
                .header("User-Agent", AppClient.WEB.getUserAgent())
                .post(RequestBody.create(MediaType.parse("application/json"), body))
                .build();
        try (Response response = OkHttpManager.instance().getClient().newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                throw new IOException("HTTP " + response.code());
            }
            return parse(response.body().string());
        }
    }

    @VisibleForTesting
    static Details parse(String json) throws JSONException {
        JSONObject root = new JSONObject(json);
        Details result = new Details();
        JSONObject video = root.optJSONObject("videoDetails");
        if (video == null) {
            // Only ERROR means there's no such video. Any other refusal may pass.
            JSONObject status = root.optJSONObject("playabilityStatus");
            if (status == null || !"ERROR".equals(status.optString("status"))) {
                throw new JSONException("no videoDetails");
            }
            return result;
        }
        result.title = textOrNull(video, "title");
        result.author = textOrNull(video, "author");
        result.lengthSeconds = video.optLong("lengthSeconds");
        result.views = video.optLong("viewCount", -1);
        result.live = video.optBoolean("isLive");
        JSONObject microformat = root.optJSONObject("microformat");
        JSONObject renderer = microformat != null ? microformat.optJSONObject("playerMicroformatRenderer") : null;
        if (renderer != null) {
            result.publishedMs = parseDate(textOrNull(renderer, "publishDate"));
        }
        return result;
    }

    @Nullable
    private static String textOrNull(JSONObject object, String key) {
        String text = object.optString(key);
        return text.trim().isEmpty() ? null : text;
    }

    /** "2026-12-17T09:00:08-08:00", or only the day. */
    private static long parseDate(@Nullable String date) {
        if (date == null) {
            return -1;
        }
        try {
            boolean hasTime = date.length() > 10;
            SimpleDateFormat format = new SimpleDateFormat(hasTime ? "yyyy-MM-dd'T'HH:mm:ssXXX" : "yyyy-MM-dd", Locale.US);
            format.setTimeZone(TimeZone.getTimeZone("UTC"));
            java.util.Date parsed = format.parse(date);
            return parsed != null ? parsed.getTime() : -1;
        } catch (ParseException e) {
            return -1;
        }
    }
}
