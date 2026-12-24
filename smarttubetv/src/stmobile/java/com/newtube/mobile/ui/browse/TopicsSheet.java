package com.newtube.mobile.ui.browse;

import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * NEWTUBE(topics): changes Home's topic chips. The topics in the row come first, each with a cross
 * that removes it; the removed ones follow, each with a plus that brings it back.
 */
final class TopicsSheet {
    private final Activity mActivity;
    private final HomeTopics mTopics;
    private final LinearLayout mList;

    static void show(@NonNull Activity activity, @NonNull HomeTopics topics) {
        BottomSheetDialog sheet = new BottomSheetDialog(activity);
        View content = LayoutInflater.from(activity).inflate(R.layout.sheet_mobile_topics, null);
        new TopicsSheet(activity, topics, content.findViewById(R.id.topics_sheet_list)).fill();
        sheet.setContentView(content);
        sheet.show();
    }

    private TopicsSheet(Activity activity, HomeTopics topics, LinearLayout list) {
        mActivity = activity;
        mTopics = topics;
        mList = list;
    }

    private void fill() {
        mList.removeAllViews();
        View add = LayoutInflater.from(mActivity).inflate(R.layout.item_mobile_you_row, mList, false);
        ((ImageView) add.findViewById(R.id.mobile_you_row_icon)).setImageResource(R.drawable.ic_mobile_add);
        ((TextView) add.findViewById(R.id.mobile_you_row_label)).setText(R.string.mobile_topic_add);
        add.setOnClickListener(v -> mTopics.askForTopic(this::fill));
        mList.addView(add);
        for (HomeTopics.Topic topic : mTopics.shown()) {
            addRow(topic, R.drawable.ic_sheet_close, R.string.mobile_topic_remove_named, () -> mTopics.remove(topic));
        }
        boolean first = true;
        for (HomeTopics.Topic topic : mTopics.removed()) {
            if (first) {
                addHeader();
                first = false;
            }
            addRow(topic, R.drawable.ic_mobile_add, R.string.mobile_topic_restore_named, () -> mTopics.restore(topic));
        }
    }

    private void addHeader() {
        TextView header = (TextView) LayoutInflater.from(mActivity)
                .inflate(R.layout.item_mobile_topic_header, mList, false);
        header.setText(R.string.mobile_topics_removed);
        mList.addView(header);
    }

    private void addRow(HomeTopics.Topic topic, int iconRes, int spokenRes, Runnable action) {
        View row = LayoutInflater.from(mActivity).inflate(R.layout.item_mobile_topic_row, mList, false);
        ((TextView) row.findViewById(R.id.mobile_topic_row_title)).setText(topic.title);
        ImageView button = row.findViewById(R.id.mobile_topic_row_action);
        button.setImageResource(iconRes);
        button.setContentDescription(mActivity.getString(spokenRes, topic.title));
        button.setOnClickListener(v -> {
            action.run();
            fill();
        });
        mList.addView(row);
    }
}
