package org.dtvkit.inputsource;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class EWBSAlarmOverlayView extends View {
    private final static String TAG = EWBSAlarmOverlayView.class.getSimpleName();

    private int mScreenWidth;
    private int mScreenHeight;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<TextLine> mTextLines = new ArrayList<>();

    @SuppressLint("RtlHardcoded")
    public enum EnclosureStyle {
        ENCLOSURE_STYLE_NONE(0, Gravity.NO_GRAVITY),
        ENCLOSURE_STYLE_BOTTOM(1, Gravity.BOTTOM),
        ENCLOSURE_STYLE_RIGHT(1 << 1, Gravity.RIGHT),
        ENCLOSURE_STYLE_TOP(1 << 2, Gravity.TOP),
        ENCLOSURE_STYLE_LEFT(1 << 3, Gravity.LEFT);

        private final int key;
        private final int value;
        private static final Map<Integer, EnclosureStyle> map = new HashMap<>();

        static {
            for (EnclosureStyle style : EnclosureStyle.values()) {
                map.put(style.key, style);
            }
        }

        EnclosureStyle(int key, int value) {
            this.key = key;
            this.value = value;
        }

        public int getValue() {
            return value;
        }

        public static EnclosureStyle getEnclosureStyleByKey(int key) {
            return map.get(key);
        }
    }

    public enum CharStyle {
        CHAR_STYLE_NORMAL(0, Typeface.NORMAL),
        CHAR_STYLE_BOLD(1, Typeface.BOLD),
        CHAR_STYLE_ITALIC(1 << 1, Typeface.ITALIC);

        private final int key;
        private final int value;
        private static final Map<Integer, CharStyle> map = new HashMap<>();

        static {
            for (CharStyle style : CharStyle.values()) {
                map.put(style.key, style);
            }
        }

        CharStyle(int key, int value) {
            this.key = key;
            this.value = value;
        }

        public int getValue() {
            return value;
        }

        public static CharStyle getCharStyleByKey(int key) {
            return map.get(key);
        }
    }

    private static class TextChar {
        String text;
        float x;
        float y;
        float width;
        float height;
        int strokeColor;
        int textColor;
        int backgroundColor;
        int style;
        float fontSize;
        int enclosureStyle;

        // New parameters
        int charHeight;
        int charHorizontalScale;
        int charHorizontalSpacing;
        int charVerticalScale;
        int charVerticalSpacing;
        int charWidth;
        int codepoint;
        int drcsCode;
        int puaCodepoint;
        int type;
        float textScaleX;

        public TextChar(String text, float x, float y, float width, float height, int strokeColor, int textColor,
                        int backgroundColor, int style, float fontSize, int enclosureStyle,
                        int charHeight, int charHorizontalScale, int charHorizontalSpacing, int charVerticalScale,
                        int charVerticalSpacing, int charWidth, int codepoint, int drcsCode, int puaCodepoint, int type,
                        float textScaleX) {
            this.text = text;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.strokeColor = strokeColor;
            this.textColor = textColor;
            this.backgroundColor = backgroundColor;
            this.style = style;
            this.fontSize = fontSize;
            this.enclosureStyle = enclosureStyle;

            this.charHeight = charHeight;
            this.charHorizontalScale = charHorizontalScale;
            this.charHorizontalSpacing = charHorizontalSpacing;
            this.charVerticalScale = charVerticalScale;
            this.charVerticalSpacing = charVerticalSpacing;
            this.charWidth = charWidth;
            this.codepoint = codepoint;
            this.drcsCode = drcsCode;
            this.puaCodepoint = puaCodepoint;
            this.type = type;
            this.textScaleX = textScaleX;
        }
    }

    private static class TextLine {
        List<TextChar> chars = new ArrayList<>();
    }

    public EWBSAlarmOverlayView(@NonNull Context context) {
        super(context);
    }

    public void setSize(int width, int height) {
        mScreenWidth = width;
        mScreenHeight = height;
    }

    public void showEWBSJsonMsg(JSONObject data) {
        try {
            // flags=1 clear screen
            if (data.optInt("flags") == 1) {
                mTextLines.clear();
                invalidate();
            }

            // Set screen width and height
            int plane_height = data.getInt("plane_height");
            int plane_width = data.getInt("plane_width");

            if (plane_width <= 0)
                plane_width = (mScreenWidth > 0) ? mScreenWidth : 1920;
            if (plane_height <= 0)
                plane_height = (mScreenHeight > 0) ? mScreenHeight : 1080;

            // Use float scales - default to 1.0 as we resize View to match plane
            float scaleX = 1.0f;
            float scaleY = 1.0f;

            float viewScaleX = 1.0f;
            float viewScaleY = 1.0f;

            if (mScreenWidth > 0 && plane_width > mScreenWidth) {
                viewScaleX = (float) mScreenWidth / plane_width;
            }
            if (mScreenHeight > 0 && plane_height > mScreenHeight) {
                viewScaleY = (float) mScreenHeight / plane_height;
            }
            setPivotX(0);
            setPivotY(0);
            setScaleX(viewScaleX);
            setScaleY(viewScaleY);

            ViewGroup.LayoutParams layoutParams = getLayoutParams();
            if (layoutParams == null) {
                layoutParams = new ViewGroup.LayoutParams(Math.round(plane_width * viewScaleX),
                        Math.round(plane_height * viewScaleY));
            } else {
                layoutParams.width = Math.round(plane_width * viewScaleX);
                layoutParams.height = Math.round(plane_height * viewScaleY);
            }
            if (layoutParams instanceof FrameLayout.LayoutParams) {
                ((FrameLayout.LayoutParams) layoutParams).gravity = Gravity.TOP | Gravity.START;
            }
            setLayoutParams(layoutParams);

            if (!data.has("regions"))
                return;

            int region_count = data.getInt("region_count");
            JSONArray regions = data.getJSONArray("regions");

            if (region_count == 0)
                return;

            // Initialize global cursor and metrics from the VERY FIRST character of the
            // FIRST region
            float startX = 0;
            float startY = 0;
            float scaledH = 0;
            float scaledSpaceY = 0;
            boolean isFirstCharGlobal = true;

            float cursorX = 0;
            float cursorY = 0;

            TextLine currentLine = null;

            for (int i = 0; i < region_count; i++) {
                JSONObject regionObject = regions.getJSONObject(i);
                int char_count = regionObject.getInt("char_count");
                JSONArray charInfoArray = regionObject.getJSONArray("char_infos");

                if (char_count == 0)
                    continue;

                for (int j = 0; j < char_count; j++) {
                    JSONObject charInfo = charInfoArray.getJSONObject(j);
                    String textContent = charInfo.getString("char");

                    if (isFirstCharGlobal) {
                        int rawH = charInfo.getInt("char_height");
                        int rawSpaceY = charInfo.getInt("char_vertical_spacing");
                        int rawX = charInfo.getInt("x");
                        int rawY = charInfo.getInt("y");

                        startX = rawX * scaleX;
                        startY = rawY * scaleY;
                        scaledH = rawH * scaleY;
                        scaledSpaceY = rawSpaceY * scaleY;

                        cursorX = startX;
                        cursorY = startY;

                        currentLine = new TextLine();
                        mTextLines.add(currentLine);
                        isFirstCharGlobal = false;
                    }

                    // Layout Styling
                    int enclosureStyle = charInfo.getInt("enclosure_style");
                    int textStyle = charInfo.getInt("style");
                    int strokeColor = charInfo.getInt("stroke_color");
                    int textColor = charInfo.getInt("text_color");
                    int backgroundColor = charInfo.getInt("back_color");
                    int char_width = charInfo.getInt("char_width");

                    int charHeight = charInfo.optInt("char_height");
                    int charHorizontalScale = charInfo.optInt("char_horizontal_scale");
                    int charHorizontalSpacing = charInfo.optInt("char_horizontal_spacing");
                    int charVerticalScale = charInfo.optInt("char_vertical_scale");
                    int charVerticalSpacing = charInfo.optInt("char_vertical_spacing");
                    int codepoint = charInfo.optInt("codepoint");
                    int drcsCode = charInfo.optInt("drcs_code");
                    int puaCodepoint = charInfo.optInt("pua_codepoint");
                    int type = charInfo.optInt("type");

                    // Codepoint 65279 (BOM) should not display or occupy position.
                    // By setting width and spacing to 0, it acts as a zero-width anchor.
                    if (codepoint == 65279) {
                        char_width = 0;
                        charHorizontalSpacing = 0;
                    }

                    float vScale = (charVerticalScale > 0) ? charVerticalScale / 10.0f : 1.0f;
                    float hScale = (charHorizontalScale > 0) ? charHorizontalScale / 10.0f : 1.0f;

                    // Use vertical scale to adjust the font size directly.
                    float textSizePx = charHeight * getResources().getDisplayMetrics().scaledDensity   // sp → px
                            * vScale
                            * (viewScaleY < 1.0f ? viewScaleY : 1.0f);

                    // Measure text for compact display
                    mPaint.setTextSize(textSizePx);
                    // Set Typeface for accurate measurement
                    CharStyle style = CharStyle.getCharStyleByKey(textStyle);
                    int styleValue = Typeface.NORMAL;
                    if (style != null) {
                        styleValue = style.getValue();
                    }
                    Typeface tf = Typeface.create(Typeface.SANS_SERIF, styleValue);
                    mPaint.setTypeface(tf);

                    float minScaleX = 0.7f;
                    float correctedScaleX = Math.max(hScale, minScaleX);
                    mPaint.setTextScaleX(correctedScaleX);

                    float measuredWidth = mPaint.measureText(textContent);

                    float visualCharWidth;
                    if (textContent != null && textContent.trim().length() > 0) {
                        // visible text: measuredWidth already includes textScaleX
                        visualCharWidth = measuredWidth;
                    } else {
                        // Space or Empty: scale the raw JSON width
                        visualCharWidth = (char_width > 0) ? char_width * hScale : measuredWidth;
                    }

                    // Spacing is from JSON (unscaled), so scale it
                    float visualSpacing = charHorizontalSpacing * hScale;

                    // Stride includes spacing.
                    float itemStride = visualCharWidth + visualSpacing;

                    // Check for wrap using only the character width (ignore trailing spacing).
                    // Rule: If char fits, draw it. Spacing can hang off edge.
                    // Rule: Next line starts flush (startX), no indent.
                    if (cursorX + visualCharWidth > plane_width) {
                        cursorX = startX;
                        cursorY += scaledH + scaledSpaceY;
                        currentLine = new TextLine();
                        mTextLines.add(currentLine);
                    }
                    if (currentLine != null) {
                        TextChar textChar = new TextChar(
                                textContent,
                                cursorX,
                                cursorY,
                                itemStride, // Background includes spacing
                                scaledH + scaledSpaceY,
                                getABGRbyARGB(strokeColor),
                                getABGRbyARGB(textColor),
                                getABGRbyARGB(backgroundColor),
                                textStyle,
                                textSizePx,
                                enclosureStyle,
                                charHeight,
                                charHorizontalScale,
                                charHorizontalSpacing,
                                charVerticalScale,
                                charVerticalSpacing,
                                char_width,
                                codepoint,
                                drcsCode,
                                puaCodepoint,
                                type,
                                correctedScaleX);

                        currentLine.chars.add(textChar);
                    }

                    // Advance cursor by full stride
                    cursorX += itemStride;
                }
            }

            if (mScreenWidth < plane_width) {
                // Post-layout global scaling to ensure no line exceeds plane_width
                // (Shrink-to-fit)
                float maxReachedX = 0;
                for (TextLine line : mTextLines) {
                    for (TextChar c : line.chars) {
                        float rightEdge = c.x + c.width;
                        if (rightEdge > maxReachedX) {
                            maxReachedX = rightEdge;
                        }
                    }
                }

                // If the text layout overflows the plane width
                if (maxReachedX > plane_width && plane_width > 0) {
                    float fitScale = (float) plane_width / maxReachedX;
                    for (TextLine line : mTextLines) {
                        for (TextChar c : line.chars) {
                            c.x *= fitScale;
                            c.width *= fitScale;
                            c.textScaleX *= fitScale;
                        }
                    }
                }
            }

            invalidate();
        } catch (JSONException e) {
            Log.i(TAG, "showEWBSJsonMsg error ");
            e.printStackTrace();
        }
    }

    public void hideEWBSAlarmView() {
        mTextLines.clear();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        for (TextLine line : mTextLines) {
            if (line.chars.isEmpty())
                continue;

            // 1. Draw Backgrounds (Merged by line)
            int startIndex = 0;
            while (startIndex < line.chars.size()) {
                TextChar startChar = line.chars.get(startIndex);
                int currentColor = startChar.backgroundColor;

                int endIndex = startIndex + 1;
                while (endIndex < line.chars.size()) {
                    if (line.chars.get(endIndex).backgroundColor != currentColor) {
                        break;
                    }
                    endIndex++;
                }

                if (currentColor != 0 && endIndex > startIndex) {
                    TextChar endChar = line.chars.get(endIndex - 1);
                    mPaint.setStyle(Paint.Style.FILL);
                    mPaint.setColor(currentColor);
                    // Union: Start X to End Char's X + Width
                    // Height: Use startChar.height which is now Measured Height.
                    // c.y is Top of line (cursorY).
                    canvas.drawRect(startChar.x, startChar.y, endChar.x + endChar.width, startChar.y + startChar.height,
                            mPaint);
                }

                startIndex = endIndex;
            }

            // 2. Draw Text
            for (TextChar c : line.chars) {
                if (!TextUtils.isEmpty(c.text)) {
                    mPaint.setTextSize(c.fontSize);
                    CharStyle style = CharStyle.getCharStyleByKey(c.style);
                    int styleValue = Typeface.NORMAL;
                    if (style != null) {
                        styleValue = style.getValue();
                    }
                    Typeface tf = Typeface.create("sans-serif-condensed", styleValue);
                    mPaint.setTypeface(tf);
                    mPaint.setUnderlineText(c.style == 4);

                    EnclosureStyle es = EnclosureStyle.getEnclosureStyleByKey(c.enclosureStyle);
                    int gravity = es != null ? es.getValue() : Gravity.NO_GRAVITY;
                    Paint.FontMetrics metrics = mPaint.getFontMetrics();

                    // Baseline Calculation
                    // If c.y is Top of glyph box (approx), then Baseline = Top - ascent.
                    // (Ascent is negative, so Top - (-Val) = Top + Val).
                    float drawY = c.y - metrics.ascent;

                    // Center the text in the character cell
                    mPaint.setTextAlign(Paint.Align.CENTER);
                    float drawX = c.x + (c.width / 2);

                    mPaint.setTextScaleX(c.textScaleX);

                    // Stroke
                    if (c.style == 8) {
                        mPaint.setStyle(Paint.Style.STROKE);
                        mPaint.setStrokeWidth(2);
                        mPaint.setColor(c.strokeColor);
                        canvas.drawText(c.text, drawX, drawY, mPaint);

                        mPaint.setStyle(Paint.Style.FILL);
                        mPaint.setColor(c.textColor);
                        canvas.drawText(c.text, drawX, drawY, mPaint);
                    } else {
                        mPaint.setColor(c.textColor);
                        canvas.drawText(c.text, drawX, drawY, mPaint);
                    }
                    mPaint.setTextAlign(Paint.Align.LEFT);
                }
            }
        }
    }

    private int getABGRbyARGB(int argbColor) {
        int alpha = (argbColor >> 24) & 0xFF;
        int red = (argbColor >> 16) & 0xFF;
        int green = (argbColor >> 8) & 0xFF;
        int blue = argbColor & 0xFF;
        return (alpha << 24) | (blue << 16) | (green << 8) | red;
    }
}
