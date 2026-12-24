package com.newtube.mobile.ui.playback;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestManager;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.target.Target;
import com.bumptech.glide.request.transition.Transition;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemStoryboard;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * NEWTUBE(precise-seek): the little pictures of a video's timeline. YouTube serves them as sheets
 * of rows x columns, one picture every few seconds; a sheet is fetched when the strip first draws
 * a picture on it, and the few used last are kept.
 */
final class StoryboardFrames {
    /** 5 x 5 pictures of 160 x 90 are ~1.4 MB; the strip shows two or three sheets at most. */
    private static final int MAX_SHEETS = 6;

    private final RequestManager mGlide;
    private final MediaItemStoryboard mStoryboard;
    private final Runnable mOnLoaded;
    private final int mWidth;
    private final int mHeight;
    private final int mColumns;
    private final int mPerSheet;
    private final int mEachMs;
    /** By sheet number, the one used last at the end. */
    private final LinkedHashMap<Integer, Sheet> mSheets = new LinkedHashMap<>(8, 0.75f, true);

    /** Null when the storyboard says nothing usable (a live one, one without times). */
    @Nullable
    static StoryboardFrames from(@NonNull android.app.Activity activity, @Nullable MediaItemStoryboard storyboard,
            @NonNull Runnable onLoaded) {
        // Its size first: YouTubeMediaItemStoryboard.getGroupUrl needs it read once.
        MediaItemStoryboard.Size size = storyboard != null ? storyboard.getGroupSize() : null;
        if (size == null || size.getDurationEachMS() <= 0 || size.getWidth() <= 0 || size.getHeight() <= 0
                || size.getColCount() <= 0 || size.getRowCount() <= 0) {
            return null;
        }
        return new StoryboardFrames(Glide.with(activity), storyboard, size, onLoaded);
    }

    private StoryboardFrames(RequestManager glide, MediaItemStoryboard storyboard, MediaItemStoryboard.Size size,
            Runnable onLoaded) {
        mGlide = glide;
        mStoryboard = storyboard;
        mOnLoaded = onLoaded;
        mWidth = size.getWidth();
        mHeight = size.getHeight();
        mColumns = size.getColCount();
        mPerSheet = size.getColCount() * size.getRowCount();
        mEachMs = size.getDurationEachMS();
    }

    float aspect() {
        return mWidth / (float) mHeight;
    }

    /**
     * The sheet with the picture for {@code timeMs}, its place on it in {@code place}; null while it
     * is on its way (the callback runs when it is there) or where there is none.
     */
    @Nullable
    Bitmap frameAt(long timeMs, @NonNull Rect place) {
        int frame = (int) Math.max(0, timeMs / mEachMs);
        int number = frame / mPerSheet;
        placeOf(frame % mPerSheet, mColumns, mWidth, mHeight, place);
        Sheet sheet = mSheets.get(number);
        if (sheet == null) {
            sheet = new Sheet();
            mSheets.put(number, sheet);
            trim();
            mGlide.asBitmap().load(mStoryboard.getGroupUrl(number))
                    .diskCacheStrategy(DiskCacheStrategy.DATA).into(sheet);
        }
        Bitmap bitmap = sheet.mBitmap;
        // The last sheet is cut off after its last picture.
        return bitmap != null && place.right <= bitmap.getWidth() && place.bottom <= bitmap.getHeight()
                ? bitmap : null;
    }

    @VisibleForTesting
    static void placeOf(int index, int columns, int width, int height, @NonNull Rect place) {
        int left = index % columns * width;
        int top = index / columns * height;
        place.set(left, top, left + width, top + height);
    }

    private void trim() {
        while (mSheets.size() > MAX_SHEETS) {
            Map.Entry<Integer, Sheet> oldest = mSheets.entrySet().iterator().next();
            mSheets.remove(oldest.getKey());
            mGlide.clear(oldest.getValue());
        }
    }

    void release() {
        for (Sheet sheet : mSheets.values()) {
            mGlide.clear(sheet);
        }
        mSheets.clear();
    }

    private final class Sheet extends CustomTarget<Bitmap> {
        @Nullable
        private Bitmap mBitmap;

        Sheet() {
            super(Target.SIZE_ORIGINAL, Target.SIZE_ORIGINAL);
        }

        @Override
        public void onResourceReady(@NonNull Bitmap resource, @Nullable Transition<? super Bitmap> transition) {
            mBitmap = resource;
            mOnLoaded.run();
        }

        @Override
        public void onLoadCleared(@Nullable Drawable placeholder) {
            mBitmap = null;
        }
    }
}
