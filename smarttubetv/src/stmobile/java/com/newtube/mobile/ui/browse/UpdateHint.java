package com.newtube.mobile.ui.browse;

import android.app.Activity;
import android.view.View;
import android.widget.TextView;

import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.update.MobileUpdateActivity;
import com.newtube.mobile.update.AppUpdates;

/**
 * IMMERSION: the slim line under the home screen's top bar that says there's a newer version, as the
 * dot on the You tab is easy to miss. A tap opens the update sheet. It's gone once that was opened
 * or the line was closed, until the next version; the You tab keeps its row.
 */
final class UpdateHint {
    private final Activity mActivity;
    private final View mHint;
    private final TextView mText;

    UpdateHint(Activity activity) {
        mActivity = activity;
        mHint = activity.findViewById(R.id.kikitori_update_hint);
        mText = activity.findViewById(R.id.kikitori_update_hint_text);
        mHint.setOnClickListener(v -> MobileUpdateActivity.start(activity));
        activity.findViewById(R.id.kikitori_update_hint_close)
                .setOnClickListener(v -> AppUpdates.instance(activity).markSeen());
    }

    /** @param covered by the You panel, which lies over it */
    void show(boolean covered) {
        AppUpdates updates = AppUpdates.instance(mActivity);
        boolean unseen = updates.hasUnseenUpdate();

        if (unseen) {
            mText.setText(mActivity.getString(R.string.mobile_update_row_available) + " · "
                    + mActivity.getString(R.string.mobile_update_app_version, updates.getUpdateVersionName()));
        }

        mHint.setVisibility(unseen ? View.VISIBLE : View.GONE);
        mHint.setImportantForAccessibility(covered
                ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS : View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
    }
}
