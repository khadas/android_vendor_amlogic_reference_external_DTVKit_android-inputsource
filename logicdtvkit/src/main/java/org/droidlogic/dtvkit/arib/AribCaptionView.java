/*
 * Copyright (C) 2025 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.droidlogic.dtvkit.arib;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.TextPaint;
import android.util.AttributeSet;
import android.util.Log;
import android.view.View;

import org.droidlogic.dtvkit.arib.AribCaption.CharData;

import java.util.ArrayList;
import java.util.List;

public class AribCaptionView extends View {

    private static final String TAG = "AribCaptionView";
    private static final long FLASH_INTERVAL = 500;
    private static final int DEBUG_GRID_DIVISIONS = 20;

    private AribCaption mCaption;
    private Bitmap mBgBitmap;
    private Canvas mBgCanvas;
    private final Paint mBackgroundPaint = new Paint();
    private final Paint mBitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint mEnclosurePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint mTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint mStrokePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mGridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint.FontMetrics mFontMetrics = new Paint.FontMetrics();
    private boolean mDebugMode = true;

    private boolean mFlashVisible = true;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Runnable mFlashRunnable;

    // Cached to avoid re-creating every frame
    private List<List<CharData>> mCachedGroups;
    private boolean mBgBitmapDirty = true;
    private boolean mHasFlashChar = false;
    private Typeface mCachedTypeface;
    private int mCachedTypefaceStyle = -1;

    public AribCaptionView(Context context) {
        super(context);
        mFlashRunnable = initFlashRunnable();
        init();
    }

    public AribCaptionView(Context context, AttributeSet attrs) {
        super(context, attrs);
        mFlashRunnable = initFlashRunnable();
        init();
    }

    public AribCaptionView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        mFlashRunnable = initFlashRunnable();
        init();
    }

    private Runnable initFlashRunnable() {
        return new Runnable() {
            @Override
            public void run() {
                mFlashVisible = !mFlashVisible;
                // Only bitmap needs redraw when flash state toggles (flash chars have backgrounds)
                mBgBitmapDirty = mHasFlashChar;
                invalidate();
                mHandler.postDelayed(this, FLASH_INTERVAL);
            }
        };
    }

    private void init() {
        mBackgroundPaint.setStyle(Paint.Style.FILL);
        mEnclosurePaint.setStyle(Paint.Style.STROKE);
        mEnclosurePaint.setStrokeWidth(2);
        mTextPaint.setStyle(Paint.Style.FILL);
        mTextPaint.setColor(0xFFFFFFFF);
        mTextPaint.setTextAlign(Paint.Align.CENTER);
        mTextPaint.setTypeface(Typeface.SANS_SERIF);
        mStrokePaint.setStyle(Paint.Style.STROKE);
        mStrokePaint.setTextAlign(Paint.Align.CENTER);
        mStrokePaint.setTypeface(Typeface.SANS_SERIF);
        mGridPaint.setStyle(Paint.Style.STROKE);
        mGridPaint.setColor(0x4000FF00);
        mGridPaint.setStrokeWidth(1);
    }

    public void setCaption(AribCaption caption) {
        mCaption = caption;
        mFlashVisible = true;
        mHandler.removeCallbacks(mFlashRunnable);
        mHasFlashChar = hasFlashChar(caption);
        if (mHasFlashChar) {
            mHandler.post(mFlashRunnable);
        }
        ensureBgBitmap(caption);
        // Pre-compute groups once, reuse every frame
        mCachedGroups = (caption != null && caption.chars != null)
                ? groupCharsByNewline(caption.chars) : null;
        mBgBitmapDirty = true;
        requestLayout();
        invalidate();
    }

    private void ensureBgBitmap(AribCaption caption) {
        if (caption == null) return;
        int w = caption.planeWidth;
        int h = caption.planeHeight;
        if (mBgBitmap == null || mBgBitmap.getWidth() != w || mBgBitmap.getHeight() != h) {
            if (mBgBitmap != null) mBgBitmap.recycle();
            mBgBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            mBgCanvas = new Canvas(mBgBitmap);
            mBgBitmapDirty = true;
        }
    }

    private boolean hasFlashChar(AribCaption caption) {
        if (caption == null || caption.chars == null) return false;
        for (CharData charData : caption.chars) {
            if (charData.isFlash()) return true;
        }
        return false;
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        mHandler.removeCallbacks(mFlashRunnable);
        if (mBgBitmap != null) {
            mBgBitmap.recycle();
            mBgBitmap = null;
        }
    }

    public void setDebugMode(boolean debug) {
        mDebugMode = debug;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = 720;
        int height = 480;
        if (mCaption != null) {
            width = mCaption.planeWidth;
            height = mCaption.planeHeight;
        }

        int widthMode = MeasureSpec.getMode(widthMeasureSpec);
        int widthSize = MeasureSpec.getSize(widthMeasureSpec);
        int heightMode = MeasureSpec.getMode(heightMeasureSpec);
        int heightSize = MeasureSpec.getSize(heightMeasureSpec);

        if (widthMode == MeasureSpec.EXACTLY) {
            width = widthSize;
        } else if (widthMode == MeasureSpec.AT_MOST) {
            width = Math.min(width, widthSize);
        }
        if (heightMode == MeasureSpec.EXACTLY) {
            height = heightSize;
        } else if (heightMode == MeasureSpec.AT_MOST) {
            height = Math.min(height, heightSize);
        }

        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(Color.TRANSPARENT);

        if (mCaption == null || mCachedGroups == null) return;

        if (mDebugMode) {
            logCaptionInfo();
        }

        int viewWidth = getWidth();
        int viewHeight = getHeight();
        float rawScaleX = viewWidth / (float) mCaption.planeWidth;
        float rawScaleY = viewHeight / (float) mCaption.planeHeight;
        float scale = Math.max(Math.min(rawScaleX, rawScaleY), 1.0f);

        float scaledPlaneWidth = mCaption.planeWidth * scale;
        float scaledPlaneHeight = mCaption.planeHeight * scale;
        float offsetX = Math.round((viewWidth - scaledPlaneWidth) / 2f);
        float offsetY = Math.round((viewHeight - scaledPlaneHeight) / 2f);

        canvas.save();
        canvas.translate(offsetX, offsetY);
        canvas.scale(scale, scale);

        // Draw backgrounds to offscreen bitmap only when dirty
        if (mBgBitmap != null) {
            if (mBgBitmapDirty) {
                mBgBitmap.eraseColor(Color.TRANSPARENT);
                for (List<CharData> group : mCachedGroups) {
                    drawBackgrounds(mBgCanvas, group);
                }
                mBgBitmapDirty = false;
            }
            canvas.drawBitmap(mBgBitmap, 0, 0, mBitmapPaint);
        }

        // Compensate stroke width for canvas scale to keep fixed screen-pixel width
        mEnclosurePaint.setStrokeWidth(2f / scale);

        for (List<CharData> group : mCachedGroups) {
            drawCharGroup(canvas, group);
        }

        canvas.restore();
    }

    private void logCaptionInfo() {
        StringBuilder sb = new StringBuilder();
        for (CharData cd : mCaption.chars) {
            if (cd.u8str != null && !cd.u8str.isEmpty()) {
                sb.append(cd.u8str);
            } else if (cd.newLine) {
                sb.append("[NL").append(cd.newLine).append("]");
            }
        }
        Log.d(TAG, "Characters: " + sb);
    }

    private void drawBackgrounds(Canvas bgCanvas, List<CharData> group) {
        for (CharData charData : group) {
            if (charData.isFlash() && !mFlashVisible) continue;
            int bgColor = charData.backColor;
            if ((bgColor & Color.BLACK) != 0) {
                mBackgroundPaint.setColor(bgColor);
                float x = charData.x;
                float y = charData.y;
                float sw = charData.sectionWidth;
                float sh = charData.sectionHeight;
                float advanceWidth = charData.charWidth * charData.charHorizontalScale;
                for (int i = 0; i < charData.charRepeatDisplayTimes; i++) {
                    float cx = x + i * advanceWidth;
                    float cw = (i == charData.charRepeatDisplayTimes - 1) ? sw : advanceWidth;
                    bgCanvas.drawRect(cx, y, cx + cw, y + sh, mBackgroundPaint);
                }
            }
        }
    }

    private void drawCharGroup(Canvas canvas, List<CharData> group) {
        if (group.isEmpty()) return;

        for (CharData charData : group) {
            if (charData.isFlash() && !mFlashVisible) continue;

            float x = charData.x;
            float y = charData.y;
            float charHeight = charData.charHeight;
            float sectionWidth = charData.sectionWidth;
            float sectionHeight = charData.sectionHeight;
            int textColor = charData.textColor;
            int enclosureStyle = charData.enclosureStyle;
            boolean isStroke = charData.isStroke();
            float strokeWidth = charData.strokeWidth;
            int strokeColor = charData.strokeColor;
            int repeatTimes = charData.charRepeatDisplayTimes;

            float targetTextSize = charHeight * charData.charVerticalScale;

            mTextPaint.setTextSize(targetTextSize);
            mTextPaint.setColor(textColor);
            applyCharStyle(mTextPaint, charData);

            // Reuse mFontMetrics to avoid allocation per character
            mTextPaint.getFontMetrics(mFontMetrics);
            float textCenter = (mFontMetrics.ascent + mFontMetrics.descent) / 2f;
            float adjustedBaselineY = y + (sectionHeight / 2f) - textCenter;

            float charAdvanceWidth = charData.charWidth * charData.charHorizontalScale;

            if (isStroke && strokeWidth > 0) {
                mStrokePaint.setTextSize(targetTextSize);
                mStrokePaint.setColor(strokeColor);
                mStrokePaint.setStrokeWidth(strokeWidth);
                applyCharStyle(mStrokePaint, charData);
            }

            for (int i = 0; i < repeatTimes; i++) {
                float currentX = x + i * charAdvanceWidth;
                float currentSectionWidth = (i == repeatTimes - 1) ? sectionWidth : charAdvanceWidth;

                if (enclosureStyle != 0) {
                    drawEnclosure(canvas, currentX, y, currentX + currentSectionWidth, y + sectionHeight,
                            textColor, enclosureStyle);
                }

                String text = (charData.drcsCode != 0) ? "\u25A1" : charData.u8str;
                float textX = currentX + currentSectionWidth / 2f;

                if (isStroke && strokeWidth > 0) {
                    canvas.drawText(text, textX, adjustedBaselineY, mStrokePaint);
                }
                canvas.drawText(text, textX, adjustedBaselineY, mTextPaint);

                if (charData.isUnderline()) {
                    float underlineY = y + sectionHeight;
                    float savedStrokeWidth = mTextPaint.getStrokeWidth();
                    mTextPaint.setStrokeWidth(Math.max(1f, charHeight * 0.05f));
                    canvas.drawLine(currentX, underlineY, currentX + currentSectionWidth, underlineY, mTextPaint);
                    mTextPaint.setStrokeWidth(savedStrokeWidth);
                }
            }
        }
    }

    private List<List<CharData>> groupCharsByNewline(List<CharData> chars) {
        List<List<CharData>> groups = new ArrayList<>();
        List<CharData> currentGroup = new ArrayList<>();
        boolean pendingNewLine = false;
        CharData prevChar = null;

        for (CharData charData : chars) {
            if (charData.u8str == null || charData.u8str.isEmpty()) {
                pendingNewLine = true;
                continue;
            }

            if (pendingNewLine && prevChar != null) {
                if (!(charData.x > prevChar.x && charData.y < prevChar.y)) {
                    groups.add(currentGroup);
                    currentGroup = new ArrayList<>();
                }
            }
            pendingNewLine = false;

            currentGroup.add(charData);
            prevChar = charData;
        }

        if (!currentGroup.isEmpty()) {
            groups.add(currentGroup);
        }

        return groups;
    }

    private void drawEnclosure(Canvas canvas, float left, float top, float right, float bottom,
                               int color, int style) {
        mEnclosurePaint.setColor(color);
        float hs = mEnclosurePaint.getStrokeWidth() / 2f;

        if ((style & 1) != 0) canvas.drawLine(left + hs, bottom - hs, right - hs, bottom - hs, mEnclosurePaint);
        if ((style & 2) != 0) canvas.drawLine(right - hs, top + hs, right - hs, bottom - hs, mEnclosurePaint);
        if ((style & 4) != 0) canvas.drawLine(left + hs, top + hs, right - hs, top + hs, mEnclosurePaint);
        if ((style & 8) != 0) canvas.drawLine(left + hs, top + hs, left + hs, bottom - hs, mEnclosurePaint);
    }

    private void applyCharStyle(TextPaint paint, CharData charData) {
        int style = charData.isBold() ? (charData.isItalic() ? Typeface.BOLD_ITALIC : Typeface.BOLD)
                : (charData.isItalic() ? Typeface.ITALIC : Typeface.NORMAL);
        if (style != mCachedTypefaceStyle) {
            mCachedTypeface = Typeface.create(Typeface.SANS_SERIF, style);
            mCachedTypefaceStyle = style;
        }
        paint.setTypeface(mCachedTypeface);
    }
}
