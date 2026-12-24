package com.newtube.mobile.ui.playback;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.SeekParameters;

import com.liskovsoft.mediaserviceinterfaces.data.MediaItemStoryboard;
import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * NEWTUBE(precise-seek): YouTube's precise seeking - pull a seek bar drag up and the video stops
 * under a strip of its timeline ({@link PreciseSeekStrip}), with the exact frame under the strip's
 * line on the screen. Play, or a tap on the picture, plays from there; the cross (or Back) goes
 * back to where playback was.
 *
 * <p>The frame comes from the player itself, one exact seek at a time: while one is under way only
 * the newest place is remembered, so a quick drag costs a few seeks, not one per pixel.</p>
 */
final class PreciseSeek {
    interface Host {
        @Nullable
        ExoPlayer player();

        String formatTime(long timeMs);

        /**
         * The mode is over. {@code positionMs}: where playback should be now, {@code play}: whether it
         * should run.
         */
        void onPreciseSeekDone(long positionMs, boolean play);
    }

    /** An exact seek that shows no frame in this long (a slow link) no longer holds up the next. */
    private static final long SEEK_WAIT_MS = 2_000;

    private final Activity mActivity;
    private final Host mHost;
    private final FrameLayout mOverlay;
    private final PreciseSeekStrip mStrip;
    private final TextView mTime;
    private final ImageButton mCancel;
    private final ImageButton mPlay;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Runnable mSeekTimeout = this::onSeekSettled;
    private final Runnable mDismiss = () -> dismiss(true);
    private final int[] mInsets = new int[4];

    @Nullable
    private StoryboardFrames mFrames;
    @Nullable
    private ExoPlayer mPlayer;
    @Nullable
    private SeekParameters mSeekParametersBefore;
    private boolean mOpen;
    private boolean mWasPlaying;
    private long mOriginMs;
    private long mSoughtMs;
    private boolean mSeeking;

    private final Player.Listener mPlayerListener = new Player.Listener() {
        @Override
        public void onRenderedFirstFrame() {
            onSeekSettled();
        }

        @Override
        public void onPlaybackStateChanged(int state) {
            if (state == Player.STATE_READY || state == Player.STATE_ENDED) {
                onSeekSettled();
            }
        }

        @Override
        public void onPositionDiscontinuity(@NonNull Player.PositionInfo oldPosition,
                @NonNull Player.PositionInfo newPosition, int reason) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK
                    && Math.abs(newPosition.positionMs - mSoughtMs) > 1) {
                onMovedOutside();
            }
        }

        @Override
        public void onPlayWhenReadyChanged(boolean playWhenReady, int reason) {
            if (playWhenReady) {
                onMovedOutside();
            }
        }
    };

    PreciseSeek(@NonNull Activity activity, @NonNull ViewGroup videoArea, @NonNull Host host) {
        mActivity = activity;
        mHost = host;
        mOverlay = new FrameLayout(videoArea.getContext()) {
            @Override
            protected void onSizeChanged(int w, int h, int oldw, int oldh) {
                super.onSizeChanged(w, h, oldw, oldh);
                post(PreciseSeek.this::layOut);
            }
        };
        mOverlay.setBackgroundColor(0x33000000);
        mOverlay.setVisibility(View.GONE);
        mOverlay.setOnClickListener(v -> finish(true));
        mOverlay.setContentDescription(activity.getString(R.string.mobile_player_precise_play));

        mStrip = new PreciseSeekStrip(videoArea.getContext());
        mStrip.setContentDescription(activity.getString(R.string.mobile_player_precise_strip));
        mStrip.setListener(this::onMoved);
        mOverlay.addView(mStrip, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, Gravity.BOTTOM));

        mTime = new TextView(videoArea.getContext(), null, 0, R.style.MobilePlayerPill);
        mTime.setBackgroundResource(R.drawable.bg_mobile_player_pill);
        mOverlay.addView(mTime, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));

        mPlay = button(videoArea, R.drawable.ic_player_play, R.string.mobile_player_precise_play);
        mPlay.setBackgroundResource(R.drawable.mobile_player_center_button_bg);
        mPlay.setOnClickListener(v -> finish(true));
        int playSize = activity.getResources().getDimensionPixelSize(R.dimen.mobile_player_center_button);
        mOverlay.addView(mPlay, new FrameLayout.LayoutParams(playSize, playSize, Gravity.CENTER_HORIZONTAL));

        mCancel = button(videoArea, R.drawable.ic_sheet_close, R.string.mobile_player_precise_cancel);
        android.util.TypedValue ripple = new android.util.TypedValue();
        activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true);
        mCancel.setBackgroundResource(ripple.resourceId);
        mCancel.setColorFilter(android.graphics.Color.WHITE);
        mCancel.setOnClickListener(v -> cancel());
        mOverlay.addView(mCancel, new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP | Gravity.END));

        videoArea.addView(mOverlay, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private static ImageButton button(ViewGroup parent, int icon, int description) {
        ImageButton button = new ImageButton(parent.getContext());
        button.setImageResource(icon);
        button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        button.setContentDescription(parent.getContext().getString(description));
        return button;
    }

    boolean isOpen() {
        return mOpen;
    }

    /**
     * Opens with the line on {@code positionMs}; cancelling goes back to {@code originMs}. False when
     * there is nothing to look through (no player, no length).
     */
    boolean open(long positionMs, long originMs, long durationMs) {
        ExoPlayer player = mHost.player();
        if (mOpen || player == null || durationMs <= 0) {
            return false;
        }
        mOpen = true;
        mPlayer = player;
        mOriginMs = originMs;
        mWasPlaying = player.getPlayWhenReady() && player.getPlaybackState() != Player.STATE_ENDED;
        player.setPlayWhenReady(false);
        mSeekParametersBefore = player.getSeekParameters();
        player.setSeekParameters(SeekParameters.EXACT);
        player.addListener(mPlayerListener);
        mSoughtMs = originMs;
        mSeeking = false;
        // The very last instant has no frame to show, and playing from there would just end.
        mStrip.show(positionMs, Math.max(1, durationMs - 1));
        mOverlay.bringToFront(); // over whatever else lies on the video, subtitles above all
        mOverlay.animate().cancel();
        mOverlay.setAlpha(0f);
        mOverlay.setVisibility(View.VISIBLE);
        mOverlay.animate().alpha(1f).setDuration(120).start();
        layOut();
        onMoved(mStrip.getPosition());
        return true;
    }

    /** The timeline's pictures, whenever they arrive; null: there are none (the ruler stays). */
    void setStoryboard(@Nullable MediaItemStoryboard storyboard) {
        releaseFrames();
        if (mOpen) {
            mFrames = StoryboardFrames.from(mActivity, storyboard, mStrip::invalidate);
            mStrip.setFrames(mFrames);
        }
    }

    /** The finger that opened the mode is still down: it moves on through the video, finely now. */
    void dragBy(float dx) {
        if (mOpen) {
            mStrip.moveBy(dx);
        }
    }

    /** Room the fullscreen controls keep free on each side. */
    void setInsets(int left, int top, int right, int bottom) {
        mInsets[0] = left;
        mInsets[1] = top;
        mInsets[2] = right;
        mInsets[3] = bottom;
        layOut();
    }

    private void layOut() {
        int height = mOverlay.getHeight();
        if (!mOpen || height <= 0) {
            return;
        }
        int strip = Math.max(dp(44), Math.min(dp(88), Math.round(height * 0.22f)));
        int bottom = mInsets[3] + dp(12);
        FrameLayout.LayoutParams stripParams = (FrameLayout.LayoutParams) mStrip.getLayoutParams();
        stripParams.height = strip;
        stripParams.bottomMargin = bottom;
        mStrip.setLayoutParams(stripParams);
        FrameLayout.LayoutParams timeParams = (FrameLayout.LayoutParams) mTime.getLayoutParams();
        timeParams.bottomMargin = bottom + strip + dp(6);
        mTime.setLayoutParams(timeParams);
        // In the middle of what the strip and its time leave free.
        FrameLayout.LayoutParams playParams = (FrameLayout.LayoutParams) mPlay.getLayoutParams();
        int free = height - bottom - strip - dp(40);
        playParams.topMargin = Math.max(mInsets[1], (free - playParams.height) / 2);
        mPlay.setLayoutParams(playParams);
        FrameLayout.LayoutParams cancelParams = (FrameLayout.LayoutParams) mCancel.getLayoutParams();
        cancelParams.setMargins(mInsets[0] + dp(8), mInsets[1] + dp(8), mInsets[2] + dp(8), 0);
        mCancel.setLayoutParams(cancelParams);
    }

    private void onMoved(long positionMs) {
        mTime.setText(mHost.formatTime(positionMs) + "." + positionMs % 1000 / 100);
        seekOn();
    }

    /** Asks the player for the frame under the line, unless it is still busy with the last one. */
    private void seekOn() {
        long wanted = mStrip.getPosition();
        if (!mOpen || mSeeking || mPlayer == null || wanted == mSoughtMs) {
            return;
        }
        mSeeking = true;
        mSoughtMs = wanted;
        mPlayer.seekTo(wanted);
        mHandler.postDelayed(mSeekTimeout, SEEK_WAIT_MS);
    }

    private void onSeekSettled() {
        mHandler.removeCallbacks(mSeekTimeout);
        mSeeking = false;
        seekOn();
    }

    /**
     * Someone else moved or started the video (a notification button, a chapter): it is theirs now, and
     * the strip would go on showing its old time. Closed only once their call is through: whoever
     * seeks may put back the seek parameters it found, which are this mode's while it is open.
     */
    private void onMovedOutside() {
        mStrip.stop();
        mSoughtMs = mStrip.getPosition(); // no look of ours goes over their seek
        mHandler.post(mDismiss);
    }

    /** Play from the frame under the line. */
    void finish(boolean play) {
        if (mOpen) {
            // Still exact here: the host's own seek lands on this frame, not on a key frame near it.
            long position = mStrip.getPosition();
            if (mPlayer != null && position != mSoughtMs) {
                mSoughtMs = position;
                mPlayer.seekTo(position);
            }
            close();
            mHost.onPreciseSeekDone(position, play);
        }
    }

    /** Back to where playback was, playing on if it was. */
    void cancel() {
        if (mOpen) {
            if (mPlayer != null && mSoughtMs != mOriginMs) {
                mSoughtMs = mOriginMs;
                mPlayer.seekTo(mOriginMs);
            }
            boolean play = mWasPlaying;
            close();
            mHost.onPreciseSeekDone(mOriginMs, play);
        }
    }

    /**
     * The mode ends without a say in where playback is: another video, a new player, the end of the
     * screen. {@code resume}: play on if it did before (not for a screen that is going away).
     */
    void dismiss(boolean resume) {
        if (mOpen) {
            boolean play = resume && mWasPlaying;
            ExoPlayer player = mPlayer;
            close();
            if (player != null && play) {
                player.setPlayWhenReady(true);
            }
        }
    }

    private void close() {
        mOpen = false;
        mHandler.removeCallbacks(mSeekTimeout);
        mHandler.removeCallbacks(mDismiss);
        mSeeking = false;
        mStrip.stop();
        if (mPlayer != null) {
            mPlayer.removeListener(mPlayerListener);
            if (mSeekParametersBefore != null) {
                mPlayer.setSeekParameters(mSeekParametersBefore);
            }
        }
        mPlayer = null;
        releaseFrames();
        mOverlay.animate().cancel();
        mOverlay.setVisibility(View.GONE);
    }

    private void releaseFrames() {
        mStrip.setFrames(null);
        if (mFrames != null) {
            mFrames.release();
            mFrames = null;
        }
    }

    private int dp(int value) {
        return Math.round(value * mActivity.getResources().getDisplayMetrics().density);
    }
}
