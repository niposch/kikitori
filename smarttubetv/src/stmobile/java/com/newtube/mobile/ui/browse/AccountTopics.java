package com.newtube.mobile.ui.browse;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.misc.NetPath;
import com.liskovsoft.youtubeapi.browse.v2.BrowseService2;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import kotlin.Pair;

/**
 * NEWTUBE(topics): the topics YouTube picks for the signed-in account, kept per account.
 *
 * <p>YouTube's own chips come only with its web and app home feeds, which answer this app's TV
 * sign-in with HTTP 400 (checked 2026-12-24 with web, mobile web, Android and iOS). The TV home feed
 * has no chips, but near its end - its sixth page - a shelf "Explore more topics": tiles that search
 * for a topic, about five at a time and not always the same ones. Home itself is read a page ahead of
 * the reader and rarely gets that far, so once a day this reads on to that shelf by itself.</p>
 */
final class AccountTopics {
    private static final String TAG = AccountTopics.class.getSimpleName();
    private static final String KEY_TOPICS = "account_topics_";
    private static final String KEY_REMOVED = "account_removed_";
    private static final String KEY_TIME = "account_time_";
    /** Newest first; older ones stay until newer ones push them out. */
    private static final int MAX_TOPICS = 12;
    private static final int MAX_REMOVED = 100;
    private static final int MAX_LENGTH = 60;
    private static final int MAX_HOME_PAGES = 9;
    private static final int MAX_SHELF_PAGES = 2;
    private static final long REFRESH_MS = 24 * 60 * 60 * 1_000L;
    /** After a failed or empty read: soon enough for the evening, too late for a request loop. */
    private static final long RETRY_MS = 60 * 60 * 1_000L;
    /** Home's own images and the first-run warmup go first. */
    private static final long START_DELAY_MS = 4_000;

    private static boolean sReading;

    private final SharedPreferences mPrefs;
    private final Handler mHandler = new Handler(Looper.getMainLooper());

    AccountTopics(@NonNull Context context, @NonNull String prefsName) {
        mPrefs = context.getApplicationContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE);
    }

    /** Null when signed out. Says nothing about whose account it is. */
    @Nullable
    static String currentAccount() {
        Account account = null;
        try {
            account = MediaServiceManager.instance().getSelectedAccount();
        } catch (RuntimeException e) {
            // No sign-in service: treated as signed out.
        }
        return account == null ? null
                : Integer.toHexString((account.getName() + "\n" + account.getEmail()).hashCode());
    }

    List<String> topics(@Nullable String account) {
        return stored(KEY_TOPICS, account);
    }

    /** What the user took out of the row: YouTube may offer it again, the row doesn't. */
    List<String> removed(@Nullable String account) {
        return stored(KEY_REMOVED, account);
    }

    void remove(String account, String topic) {
        List<String> topics = topics(account);
        topics.remove(topic);
        store(KEY_TOPICS, account, topics);
        List<String> removed = removed(account);
        removed.remove(topic);
        removed.add(0, topic);
        store(KEY_REMOVED, account, removed.subList(0, Math.min(removed.size(), MAX_REMOVED)));
    }

    void restore(String account, String topic) {
        List<String> removed = removed(account);
        removed.remove(topic);
        store(KEY_REMOVED, account, removed);
        store(KEY_TOPICS, account, merge(Collections.singletonList(topic), topics(account), removed));
    }

    /** Reads the topics again when they are a day old; {@code onChanged} runs on the main thread. */
    void refreshIfStale(@Nullable String account, @NonNull Runnable onChanged) {
        if (account == null || sReading || System.currentTimeMillis() < mPrefs.getLong(KEY_TIME + account, 0)) {
            return;
        }
        sReading = true;
        mHandler.postDelayed(() -> {
            Thread thread = new Thread(() -> {
                Set<String> found = new LinkedHashSet<>();
                try {
                    read(found, account);
                } catch (Exception e) {
                    Log.e(TAG, "account topics: %s", e.getMessage());
                }
                mHandler.post(() -> finish(account, found, onChanged));
            }, "account-topics");
            thread.setPriority(Thread.MIN_PRIORITY);
            thread.start();
        }, START_DELAY_MS);
    }

    private void finish(String account, Set<String> found, Runnable onChanged) {
        sReading = false;
        mPrefs.edit().putLong(KEY_TIME + account,
                System.currentTimeMillis() + (found.isEmpty() ? RETRY_MS : REFRESH_MS)).apply();
        // The account may have changed meanwhile, and part of the pages be another one's.
        if (found.isEmpty() || !account.equals(currentAccount())) {
            return;
        }
        List<String> before = topics(account);
        List<String> after = merge(found, before, removed(account));
        if (!after.equals(before)) {
            store(KEY_TOPICS, account, after);
            onChanged.run();
        }
    }

    /** Walks Home's pages beside Home's own walk, which waits for the reader to scroll. */
    private static void read(Set<String> found, String account) {
        BrowseService2 service = new BrowseService2();
        Pair<List<MediaGroup>, String> page = service.getHome();
        int pages = 1;
        while (page != null && page.getFirst() != null) {
            for (MediaGroup shelf : page.getFirst()) {
                List<String> topics = searchTopics(shelf);
                for (int more = 0; !topics.isEmpty() && more <= MAX_SHELF_PAGES; more++) {
                    found.addAll(topics);
                    shelf = more < MAX_SHELF_PAGES && shelf.getNextPageKey() != null
                            ? YouTubeServiceManager.instance().getContentService().continueGroup(shelf) : null;
                    topics = searchTopics(shelf);
                }
            }
            if (!found.isEmpty() || page.getSecond() == null || pages >= MAX_HOME_PAGES
                    || !account.equals(currentAccount())) {
                break;
            }
            page = service.continueSectionList(page.getSecond(), MediaGroup.TYPE_HOME);
            pages++;
        }
        // Counts only: what the topics are is the account's business.
        NetPath.log("account-topics pages=" + pages + " found=" + found.size());
    }

    /** The searches among a shelf's tiles; a video or a channel is none. */
    @VisibleForTesting
    static List<String> searchTopics(@Nullable MediaGroup shelf) {
        List<String> topics = new ArrayList<>();
        if (shelf == null || shelf.getMediaItems() == null) {
            return topics;
        }
        for (MediaItem item : shelf.getMediaItems()) {
            if (item == null || item.getSearchQuery() == null
                    || item.getVideoId() != null || item.getPlaylistId() != null || item.getChannelId() != null) {
                continue;
            }
            String topic = HomeTopics.clean(item.getSearchQuery());
            if (!topic.isEmpty() && topic.length() <= MAX_LENGTH) {
                topics.add(topic);
            }
        }
        return topics;
    }

    @VisibleForTesting
    static List<String> merge(Collection<String> newer, Collection<String> older, Collection<String> removed) {
        Set<String> merged = new LinkedHashSet<>(newer);
        merged.addAll(older);
        merged.removeAll(removed);
        List<String> result = new ArrayList<>(merged);
        return new ArrayList<>(result.subList(0, Math.min(result.size(), MAX_TOPICS)));
    }

    private List<String> stored(String name, @Nullable String account) {
        String stored = account != null ? mPrefs.getString(name + account, "") : "";
        return TextUtils.isEmpty(stored) ? new ArrayList<>() : new ArrayList<>(Arrays.asList(stored.split("\n")));
    }

    private void store(String name, String account, List<String> values) {
        mPrefs.edit().putString(name + account, TextUtils.join("\n", values)).apply();
    }
}
