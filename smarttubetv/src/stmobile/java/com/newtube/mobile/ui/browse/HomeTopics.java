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
import java.util.List;
import java.util.Map;

/**
 * NEWTUBE(topics): the row of topic chips over Home, like YouTube's: All, then YouTube's topic
 * pages, then the user's own topics, each a search. YouTube's own chips are personal and come only
 * with its web and app home feeds, which refuse this app's TV sign-in; the topic pages and search
 * work for everyone.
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
    private static final int MAX_OWN = 20;
    private static final int MAX_LENGTH = 60;
    /** Sections without an id of their own (MediaGroup's end at 22, Downloads is 200). */
    private static final int PODCASTS_ID = 210;
    private static final int OWN_ID_BASE = 1_000;

    private static final String BROWSE_MOVIES = "FEtopics_movies";
    private static final String BROWSE_PODCASTS = "FEtopics_podcasts";

    private final Activity mActivity;
    private final HorizontalScrollView mRow;
    private final LinearLayout mChips;
    private final Host mHost;
    private final Map<Integer, TextView> mViews = new LinkedHashMap<>();
    private BrowsePresenter mPresenter;
    private int mSelectedId = MediaGroup.TYPE_HOME;

    HomeTopics(@NonNull Activity activity, @NonNull Host host) {
        mActivity = activity;
        mHost = host;
        mRow = activity.findViewById(R.id.mobile_topics);
        mChips = activity.findViewById(R.id.mobile_topic_chips);
    }

    /** Hands the topics to the presenter and fills the row. */
    void setup(@NonNull BrowsePresenter presenter) {
        mPresenter = presenter;
        rebuild();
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
            mRow.post(() -> mRow.smoothScrollTo(
                    selected.getLeft() - (mRow.getWidth() - selected.getWidth()) / 2, 0));
        }
    }

    private void rebuild() {
        mChips.removeAllViews();
        mViews.clear();
        addChip(MediaGroup.TYPE_HOME, mActivity.getString(R.string.mobile_topic_all));
        // Trending is gone from YouTube; Kids has an app and an account of its own.
        for (int id : new int[] {MediaGroup.TYPE_MUSIC, MediaGroup.TYPE_GAMING, MediaGroup.TYPE_NEWS,
                MediaGroup.TYPE_LIVE, MediaGroup.TYPE_SPORTS}) {
            BrowseSection section = mPresenter.addTopic(id);
            if (section != null) { // News is left out in some countries
                addChip(id, section.getTitle());
            }
        }
        ContentService content = YouTubeServiceManager.instance().getContentService();
        addTopicPage(content, MediaGroup.TYPE_MOVIES, R.string.mobile_topic_movies, BROWSE_MOVIES);
        addTopicPage(content, PODCASTS_ID, R.string.mobile_topic_podcasts, BROWSE_PODCASTS);
        for (String topic : ownTopics()) {
            int id = ownId(topic);
            mPresenter.addTopic(id, topic, content.getSearchObserve(topic));
            TextView chip = addChip(id, topic);
            chip.setOnLongClickListener(v -> {
                askToRemove(topic);
                return true;
            });
        }
        TextView add = createChip("+");
        add.setContentDescription(mActivity.getString(R.string.mobile_topic_add));
        add.setOnClickListener(v -> askForTopic());
        mChips.addView(add);
    }

    private void addTopicPage(ContentService content, int id, int titleRes, String browseId) {
        String title = mActivity.getString(titleRes);
        mPresenter.addTopic(id, title, content.getChannelObserve(browseId));
        addChip(id, title);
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
    // The user's own topics
    // ---------------------------------------------------------------------------------

    /** The same topic keeps its id, and with it its cached feed, wherever it stands in the row. */
    @VisibleForTesting
    static int ownId(String topic) {
        return OWN_ID_BASE + (topic.hashCode() & 0x3FFFFFFF);
    }

    private SharedPreferences prefs() {
        return mActivity.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private List<String> ownTopics() {
        String stored = prefs().getString(KEY_OWN, "");
        return TextUtils.isEmpty(stored) ? new ArrayList<>() : new ArrayList<>(Arrays.asList(stored.split("\n")));
    }

    private void store(List<String> topics) {
        prefs().edit().putString(KEY_OWN, TextUtils.join("\n", topics)).apply();
        rebuild();
    }

    /** One line, no stray spaces: topics are kept one to a line. */
    @VisibleForTesting
    static String clean(String typed) {
        return typed.replaceAll("\\s+", " ").trim();
    }

    private void askForTopic() {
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
                .setPositiveButton(android.R.string.ok, (d, which) -> add(input.getText().toString()))
                .create();
        input.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) {
                return false;
            }
            add(input.getText().toString());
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

    private void add(String typed) {
        String topic = clean(typed);
        if (topic.isEmpty()) {
            return;
        }
        List<String> topics = ownTopics();
        if (!topics.contains(topic)) {
            topics.add(topic);
            while (topics.size() > MAX_OWN) {
                topics.remove(0);
            }
            store(topics);
        }
        mHost.onTopicChosen(ownId(topic));
    }

    private void askToRemove(String topic) {
        new MaterialAlertDialogBuilder(mActivity, R.style.MobileAlertDialog)
                .setMessage(mActivity.getString(R.string.mobile_topic_remove, topic))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.mobile_topic_remove_action, (d, which) -> {
                    List<String> topics = ownTopics();
                    topics.remove(topic);
                    boolean showing = mSelectedId == ownId(topic);
                    store(topics);
                    if (showing) {
                        mHost.onTopicChosen(MediaGroup.TYPE_HOME);
                    }
                })
                .show();
    }
}
