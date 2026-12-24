package com.newtube.mobile.ui.playback;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.OverScroller;

import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

/**
 * NEWTUBE(precise-seek): a strip of the video's timeline under a fixed line, a couple of
 * centimetres to the second whatever the video's length: dragging it moves through single frames,
 * where the seek bar's whole width is the whole video. The pictures are the video's storyboard;
 * without one it is a ruler of seconds.
 */
final class PreciseSeekStrip extends View {
    interface Listener {
        /** The line now stands on {@code positionMs}, moved by a finger, a fling or a key. */
        void onStripMoved(long positionMs);
    }

    /** A frame of a 30 fps video is about 2 px on a phone: a finger can stop on it. */
    @VisibleForTesting
    static final float DP_PER_SECOND = 24f;
    /** One accessibility step. */
    private static final long STEP_MS = 100;

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Rect mSource = new Rect();
    private final RectF mTarget = new RectF();
    private final OverScroller mScroller;
    private final int mTouchSlop;
    private final float mDensity;
    private final float mPxPerMs;

    @Nullable
    private Listener mListener;
    @Nullable
    private StoryboardFrames mFrames;
    private long mDurationMs;
    /** The time under the line; finer than a ms, or slow drags would lose their remainders. */
    private double mPosition;

    private int mPointerId = MotionEvent.INVALID_POINTER_ID;
    private float mLastX;
    private float mDownX;
    private boolean mDragging;
    @Nullable
    private VelocityTracker mVelocity;

    PreciseSeekStrip(Context context) {
        super(context);
        mScroller = new OverScroller(context);
        ViewConfiguration configuration = ViewConfiguration.get(context);
        mTouchSlop = configuration.getScaledTouchSlop();
        mDensity = getResources().getDisplayMetrics().density;
        mPxPerMs = DP_PER_SECOND * mDensity / 1000f;
        mPaint.setTextAlign(Paint.Align.CENTER);
        mPaint.setTextSize(11f * getResources().getDisplayMetrics().scaledDensity);
        setFocusable(true);
    }

    void setListener(@Nullable Listener listener) {
        mListener = listener;
    }

    void setFrames(@Nullable StoryboardFrames frames) {
        mFrames = frames;
        invalidate();
    }

    void show(long positionMs, long durationMs) {
        mScroller.forceFinished(true);
        mDurationMs = durationMs;
        mPosition = clamp(positionMs);
        invalidate();
    }

    long getPosition() {
        return Math.round(mPosition);
    }

    void stop() {
        mScroller.forceFinished(true);
        mDragging = false;
        mPointerId = MotionEvent.INVALID_POINTER_ID;
        recycleVelocity();
    }

    /** Moves the line {@code dx} px along the timeline (positive = later). */
    void moveBy(float dx) {
        mScroller.forceFinished(true);
        moveTo(mPosition + dx / mPxPerMs);
    }

    private void moveTo(double positionMs) {
        double position = clamp(positionMs);
        if (position == mPosition) {
            return;
        }
        mPosition = position;
        invalidate();
        if (mListener != null) {
            mListener.onStripMoved(Math.round(position));
        }
    }

    private double clamp(double positionMs) {
        return Math.max(0d, Math.min(mDurationMs, positionMs));
    }

    // ---------------------------------------------------------------------------------
    // Touch: the strip goes with the finger, so right is back in time
    // ---------------------------------------------------------------------------------

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (mVelocity == null) {
            mVelocity = VelocityTracker.obtain();
        }
        mVelocity.addMovement(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mScroller.forceFinished(true);
                mPointerId = event.getPointerId(0);
                mDownX = mLastX = event.getX();
                mDragging = false;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                return true;
            case MotionEvent.ACTION_MOVE: {
                int index = event.findPointerIndex(mPointerId);
                if (index < 0) {
                    return true;
                }
                float x = event.getX(index);
                if (!mDragging && Math.abs(x - mDownX) > mTouchSlop) {
                    mDragging = true;
                    mLastX = x > mDownX ? mDownX + mTouchSlop : mDownX - mTouchSlop;
                }
                if (mDragging) {
                    moveBy(mLastX - x);
                    mLastX = x;
                }
                return true;
            }
            case MotionEvent.ACTION_POINTER_UP:
                if (event.getPointerId(event.getActionIndex()) == mPointerId) {
                    mPointerId = MotionEvent.INVALID_POINTER_ID; // the rest of the touch moves nothing
                    recycleVelocity();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (mDragging && mPointerId != MotionEvent.INVALID_POINTER_ID) {
                    mVelocity.computeCurrentVelocity(1000);
                    fling(-mVelocity.getXVelocity(mPointerId));
                } else if (mPointerId != MotionEvent.INVALID_POINTER_ID) {
                    // A tap brings the picture under the finger to the line.
                    glideBy(event.getX() - getWidth() / 2f);
                    performClick();
                }
                stopTouch();
                return true;
            case MotionEvent.ACTION_CANCEL:
                stopTouch();
                return true;
            default:
                return true;
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private void stopTouch() {
        mDragging = false;
        mPointerId = MotionEvent.INVALID_POINTER_ID;
        recycleVelocity();
    }

    private void recycleVelocity() {
        if (mVelocity != null) {
            mVelocity.recycle();
            mVelocity = null;
        }
    }

    /** {@code velocity}: px/s along the timeline. */
    private void fling(float velocity) {
        if (Math.abs(velocity) < ViewConfiguration.get(getContext()).getScaledMinimumFlingVelocity()) {
            return;
        }
        // The scroller counts from here: a long video in px would lose the pixel in a float anyway.
        mScrollBase = mPosition;
        mScroller.fling(0, 0, Math.round(velocity), 0, Integer.MIN_VALUE, Integer.MAX_VALUE, 0, 0);
        postInvalidateOnAnimation();
    }

    private void glideBy(float dx) {
        mScrollBase = mPosition;
        mScroller.startScroll(0, 0, Math.round(dx), 0, 200);
        postInvalidateOnAnimation();
    }

    private double mScrollBase;

    @Override
    public void computeScroll() {
        if (mScroller.computeScrollOffset()) {
            double target = mScrollBase + mScroller.getCurrX() / mPxPerMs;
            moveTo(target);
            if (target != clamp(target)) {
                mScroller.forceFinished(true); // the start or the end
            } else {
                postInvalidateOnAnimation();
            }
        }
    }

    // ---------------------------------------------------------------------------------
    // Drawing
    // ---------------------------------------------------------------------------------

    @Override
    protected void onDraw(Canvas canvas) {
        float center = getWidth() / 2f;
        float height = getHeight();
        float cell = Math.max(24f * mDensity, height * (mFrames != null ? mFrames.aspect() : 16f / 9f));
        double cellMs = cell / mPxPerMs;
        double startMs = mPosition - center / mPxPerMs;
        long first = Math.max(0, (long) Math.floor(startMs / cellMs));
        float end = (float) (center + (mDurationMs - mPosition) * mPxPerMs);
        for (long i = first; ; i++) {
            float left = (float) (center + (i * cellMs - mPosition) * mPxPerMs);
            if (left >= getWidth() || left >= end) {
                break;
            }
            int save = canvas.save();
            canvas.clipRect(left, 0f, Math.min(left + cell, end), height);
            // What shows in the middle of the cell, but never past the end of the video.
            long middle = Math.round(Math.min(mDurationMs - 1, (i + 0.5d) * cellMs));
            Bitmap sheet = mFrames != null ? mFrames.frameAt(middle, mSource) : null;
            if (sheet != null) {
                mTarget.set(left, 0f, left + cell, height);
                mPaint.setColor(Color.BLACK);
                canvas.drawBitmap(sheet, mSource, mTarget, mPaint);
            } else {
                mPaint.setColor(i % 2 == 0 ? 0xFF2A2A2A : 0xFF333333);
                canvas.drawRect(left, 0f, left + cell, height, mPaint);
            }
            canvas.restoreToCount(save);
        }
        if (mFrames == null) {
            drawRuler(canvas, center, startMs, end);
        }
        mPaint.setColor(Color.WHITE);
        float half = 1.5f * mDensity;
        mTarget.set(center - half, 0f, center + half, height);
        canvas.drawRoundRect(mTarget, half, half, mPaint);
    }

    /** A tick every second, every fifth one longer and with its time. */
    private void drawRuler(Canvas canvas, float center, double startMs, float end) {
        mPaint.setColor(0xB3FFFFFF);
        float stroke = mDensity;
        for (long second = Math.max(0, (long) Math.ceil(startMs / 1000d)); ; second++) {
            float x = (float) (center + (second * 1000d - mPosition) * mPxPerMs);
            if (x > getWidth() || x > end) {
                break;
            }
            boolean major = second % 5 == 0;
            canvas.drawRect(x - stroke / 2f, 0f, x + stroke / 2f, getHeight() * (major ? 0.4f : 0.2f), mPaint);
            if (major) {
                canvas.drawText(android.text.format.DateUtils.formatElapsedTime(second), x,
                        getHeight() * 0.8f, mPaint);
            }
        }
    }

    // ---------------------------------------------------------------------------------
    // Accessibility
    // ---------------------------------------------------------------------------------

    @Override
    public CharSequence getAccessibilityClassName() {
        return android.widget.SeekBar.class.getName();
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }

    @Override
    public boolean performAccessibilityAction(int action, @Nullable Bundle arguments) {
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                || action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            moveTo(mPosition + (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? STEP_MS : -STEP_MS));
            return true;
        }
        return super.performAccessibilityAction(action, arguments);
    }
}
