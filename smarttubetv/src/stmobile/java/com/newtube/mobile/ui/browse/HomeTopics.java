package com.newtube.mobile.ui.browse;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.BrowseSection;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * NEWTUBE(topics): the row of topic chips over Home, like YouTube's: All, then the
 * user's own topics and those YouTube picks for the account ({@link AccountTopics}), each a search,
 * then YouTube's topic pages. The pencil beside the row removes any of them, brings the removed
 * ones back and adds new ones ({@link TopicsSheet}).
 *
 * <p>A chip shows its topic as a section of {@link BrowsePresenter} on the Home tab, so loading,
 * paging, errors and the feed cache are the ones every section has.</p>
 */
final class HomeTopics {
    interface Host {
        void onTopicChosen(int sectionId);
    }

    private static final String PREFS_NAME = "newtube_topics";
    private static final String KEY_OWN = "own";
    /** Keys of the topics the user took out of the row ({@link Topic#key}). */
    private static final String KEY_REMOVED = "removed";
    private static final int MAX_OWN = 20;
    private static final int MAX_LENGTH = 60;
    /** Sections without an id of their own (MediaGroup's end at 22, Downloads is 200). */
    private static final int PODCASTS_ID = 210;
    private static final int SEARCH_ID_BASE = 1_000;

    private static final String BROWSE_PODCASTS = "FEtopics_podcasts";

    private final Activity mActivity;
    private final View mRow;
    private final HorizontalScrollView mScroll;
    private final LinearLayout mChips;
    private final Host mHost;
    private final Map<Integer, TextView> mViews = new LinkedHashMap<>();
    private final AccountTopics mAccountTopics;
    /** Whose topics the row shows; null when signed out. */
    private String mAccount;
    private final List<Topic> mShown = new ArrayList<>();
    private final List<Topic> mRemoved = new ArrayList<>();
    /** The user's own topics removed since the sheet opened: gone for good once it opens again. */
    private final List<String> mJustRemovedOwn = new ArrayList<>();
    private BrowsePresenter mPresenter;
    private int mSelectedId = MediaGroup.TYPE_HOME;

    /** A topic of the row, or one the user took out of it. */
    static final class Topic {
        /** Tells topics apart across app starts: the text of a search, or {@link #stockKey}. */
        final String key;
        final int id;
        final String title;

        Topic(String key, int id, String title) {
            this.key = key;
            this.id = id;
            this.title = title;
        }
    }

    HomeTopics(@NonNull Activity activity, @NonNull Host host) {
        mActivity = activity;
        mHost = host;
        mRow = activity.findViewById(R.id.mobile_topics);
        mAccountTopics = new AccountTopics(activity, PREFS_NAME);
        mScroll = activity.findViewById(R.id.mobile_topics_scroll);
        mChips = activity.findViewById(R.id.mobile_topic_chips);
        activity.findViewById(R.id.mobile_topics_edit).setOnClickListener(v -> {
            mJustRemovedOwn.clear();
            rebuild();
            TopicsSheet.show(mActivity, this);
        });
    }

    /** Hands the topics to the presenter and fills the row. */
    void setup(@NonNull BrowsePresenter presenter) {
        mPresenter = presenter;
        rebuild();
    }

    /** Home has fresh content: from this account, whose topics may be due. */
    void onHomeLoaded() {
        if (!Objects.equals(mAccount, AccountTopics.currentAccount())) {
            mJustRemovedOwn.clear();
            rebuild();
            leaveIfGone();
        }
        mAccountTopics.refreshIfStale(mAccount, () -> {
            if (!mActivity.isFinishing() && !mActivity.isDestroyed()) {
                rebuild();
                leaveIfGone();
            }
        });
    }

    /** The topic on screen left the row (another account's, or pushed out by newer ones). */
    private void leaveIfGone() {
        if (mRow.getVisibility() == View.VISIBLE && !mViews.containsKey(mSelectedId)) {
            mHost.onTopicChosen(MediaGroup.TYPE_HOME);
        }
    }

    /** Covered by the You panel, the row must not be read out behind it. */
    void setImportantForAccessibility(int mode) {
        mRow.setImportantForAccessibility(mode);
    }

    boolean contains(int sectionId) {
        return sectionId != MediaGroup.TYPE_HOME && mViews.containsKey(sectionId);
    }

    /** {@code visible}: Home's tab is showing Home or one of its topics. */
    void show(boolean visible, int sectionId) {
        mRow.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (!visible) {
            return;
        }
        boolean moved = mSelectedId != sectionId;
        mSelectedId = sectionId;
        for (Map.Entry<Integer, TextView> entry : mViews.entrySet()) {
            entry.getValue().setSelected(entry.getKey() == sectionId);
        }
        TextView selected = mViews.get(sectionId);
        if (moved && selected != null) {
            mScroll.post(() -> mScroll.smoothScrollTo(
                    selected.getLeft() - (mScroll.getWidth() - selected.getWidth()) / 2, 0));
        }
    }

    private void rebuild() {
        mShown.clear();
        mRemoved.clear();
        ContentService content = YouTubeServiceManager.instance().getContentService();
        mAccount = AccountTopics.currentAccount();
        List<String> own = stored(KEY_OWN);
        Set<String> searches = new LinkedHashSet<>(own);
        searches.addAll(mAccountTopics.topics(mAccount));
        for (String text : searches) {
            mPresenter.addTopic(searchId(text), text, content.getSearchObserve(text));
            mShown.add(new Topic(text, searchId(text), text));
        }
        Set<String> removed = new LinkedHashSet<>(stored(KEY_REMOVED));
        // Trending is gone from YouTube; Kids has an app and an account of its own.
        for (int id : new int[] {MediaGroup.TYPE_MUSIC, MediaGroup.TYPE_GAMING, MediaGroup.TYPE_NEWS,
                MediaGroup.TYPE_LIVE, MediaGroup.TYPE_SPORTS}) {
            BrowseSection section = mPresenter.addTopic(id);
            if (section != null) { // News is left out in some countries
                place(new Topic(stockKey(id), id, section.getTitle()), removed);
            }
        }
        // No Movies: YouTube's page for them (FEtopics_movies) is its film shop, with next to nothing
        // that plays here.
        String podcasts = mActivity.getString(R.string.mobile_topic_podcasts);
        mPresenter.addTopic(PODCASTS_ID, podcasts, content.getChannelObserve(BROWSE_PODCASTS));
        place(new Topic(stockKey(PODCASTS_ID), PODCASTS_ID, podcasts), removed);
        Set<String> removedSearches = new LinkedHashSet<>(mJustRemovedOwn);
        removedSearches.addAll(mAccountTopics.removed(mAccount));
        removedSearches.removeAll(searches);
        for (String text : removedSearches) {
            mRemoved.add(new Topic(text, searchId(text), text));
        }

        mChips.removeAllViews();
        mViews.clear();
        addChip(MediaGroup.TYPE_HOME, mActivity.getString(R.string.mobile_topic_all));
        for (Topic topic : mShown) {
            addChip(topic.id, topic.title).setOnLongClickListener(v -> {
                askToRemove(topic);
                return true;
            });
        }
    }

    private void place(Topic topic, Set<String> removed) {
        (removed.contains(topic.key) ? mRemoved : mShown).add(topic);
    }

    private TextView addChip(int id, String title) {
        TextView chip = createChip(title);
        chip.setSelected(id == mSelectedId);
        chip.setOnClickListener(v -> mHost.onTopicChosen(id));
        mChips.addView(chip);
        mViews.put(id, chip);
        return chip;
    }

    private TextView createChip(String title) {
        TextView chip = (TextView) mActivity.getLayoutInflater()
                .inflate(R.layout.item_mobile_topic_chip, mChips, false);
        chip.setText(title);
        return chip;
    }

    // ---------------------------------------------------------------------------------
    // Changing the row
    // ---------------------------------------------------------------------------------

    List<Topic> shown() {
        return new ArrayList<>(mShown);
    }

    List<Topic> removed() {
        return new ArrayList<>(mRemoved);
    }

    void remove(Topic topic) {
        if (topic.id < SEARCH_ID_BASE) {
            List<String> removed = stored(KEY_REMOVED);
            removed.add(topic.key);
            store(KEY_REMOVED, removed);
        } else {
            List<String> own = stored(KEY_OWN);
            if (own.remove(topic.key)) {
                mJustRemovedOwn.add(topic.key);
                store(KEY_OWN, own);
            }
            if (mAccountTopics.topics(mAccount).contains(topic.key)) {
                mAccountTopics.remove(mAccount, topic.key);
            }
        }
        rebuild();
        if (mSelectedId == topic.id) {
            mHost.onTopicChosen(MediaGroup.TYPE_HOME);
        }
    }

    void restore(Topic topic) {
        if (topic.id < SEARCH_ID_BASE) {
            List<String> removed = stored(KEY_REMOVED);
            removed.remove(topic.key);
            store(KEY_REMOVED, removed);
        } else {
            if (mAccountTopics.removed(mAccount).contains(topic.key)) {
                mAccountTopics.restore(mAccount, topic.key);
            }
            if (mJustRemovedOwn.contains(topic.key)) {
                addOwn(topic.key);
            }
        }
        rebuild();
    }

    /** Starts with a space, which no typed topic does ({@link #clean}). */
    private static String stockKey(int id) {
        return " " + id;
    }

    /** The same topic keeps its id, and with it its cached feed, wherever it stands in the row. */
    @VisibleForTesting
    static int searchId(String topic) {
        return SEARCH_ID_BASE + (topic.hashCode() & 0x3FFFFFFF);
    }

    private SharedPreferences prefs() {
        return mActivity.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private List<String> stored(String name) {
        String stored = prefs().getString(name, "");
        return TextUtils.isEmpty(stored) ? new ArrayList<>() : new ArrayList<>(Arrays.asList(stored.split("\n")));
    }

    private void store(String name, List<String> values) {
        prefs().edit().putString(name, TextUtils.join("\n", values)).apply();
    }

    /** One line, no stray spaces: topics are kept one to a line. */
    @VisibleForTesting
    static String clean(String typed) {
        return typed.replaceAll("\\s+", " ").trim();
    }

    /** {@code onAdded} runs once a topic was added. */
    void askForTopic(Runnable onAdded) {
        EditText input = new EditText(mActivity);
        input.setHint(R.string.mobile_topic_add_hint);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setFilters(new InputFilter[] {new InputFilter.LengthFilter(MAX_LENGTH)});
        FrameLayout frame = new FrameLayout(mActivity);
        int side = Math.round(20 * mActivity.getResources().getDisplayMetrics().density);
        frame.setPadding(side, side / 2, side, 0);
        frame.addView(input, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
        // The dialog with a text field; the plain one paints its positive button as a warning.
        AlertDialog dialog = new MaterialAlertDialogBuilder(mActivity, R.style.MobileCastCodeDialog)
                .setTitle(R.string.mobile_topic_add)
                .setMessage(R.string.mobile_topic_add_message)
                .setView(frame)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, which) -> add(input.getText().toString(), onAdded))
                .create();
        input.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) {
                return false;
            }
            add(input.getText().toString(), onAdded);
            dialog.dismiss();
            return true;
        });
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(
                    android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        }
        dialog.show();
        input.requestFocus();
    }

    private void add(String typed, Runnable onAdded) {
        String text = clean(typed);
        if (text.isEmpty()) {
            return;
        }
        addOwn(text);
        rebuild();
        onAdded.run();
        mHost.onTopicChosen(searchId(text));
    }

    private void addOwn(String text) {
        mJustRemovedOwn.remove(text);
        List<String> own = stored(KEY_OWN);
        if (!own.contains(text)) {
            own.add(text);
            while (own.size() > MAX_OWN) {
                own.remove(0);
            }
            store(KEY_OWN, own);
        }
    }

    private void askToRemove(Topic topic) {
        new MaterialAlertDialogBuilder(mActivity, R.style.MobileAlertDialog)
                .setMessage(mActivity.getString(R.string.mobile_topic_remove, topic.title))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.mobile_topic_remove_action, (d, which) -> remove(topic))
                .show();
    }
}
