package org.dtvkit.inputsource;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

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

    public EWBSAlarmOverlayView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public EWBSAlarmOverlayView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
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

            // Ensure screen dimensions are initialized
            if (mScreenWidth <= 0 || mScreenHeight <= 0) {
                android.util.DisplayMetrics metrics = getResources().getDisplayMetrics();
                mScreenWidth = metrics.widthPixels;
                mScreenHeight = metrics.heightPixels;
                if (mScreenWidth <= 0) mScreenWidth = 1920;
                if (mScreenHeight <= 0) mScreenHeight = 1080;
                Log.i(TAG, "Initialized screen dimensions: " + mScreenWidth + "x" + mScreenHeight);
            }

            // Scale factors based on 1280x720.
            float scaleX = (float) mScreenWidth / 1280.0f;
            float scaleY = (float) mScreenHeight / 720.0f;

            // Reset View scaling since we handle coordinate scaling manually
            setScaleX(1.0f);
            setScaleY(1.0f);
            setPivotX(0);
            setPivotY(0);

            ViewGroup.LayoutParams layoutParams = getLayoutParams();
            if (layoutParams == null) {
                layoutParams = new ViewGroup.LayoutParams(mScreenWidth, mScreenHeight);
            } else {
                layoutParams.width = mScreenWidth;
                layoutParams.height = mScreenHeight;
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

            mTextLines.clear();

            for (int i = 0; i < region_count; i++) {
                JSONObject regionObject = regions.getJSONObject(i);
                int char_count = regionObject.getInt("char_count");
                JSONArray charInfoArray = regionObject.getJSONArray("char_infos");

                if (char_count == 0)
                    continue;

                // Region Start Position
                // Get region bounds if available (for wrapping limits)
                // Defaulting region width to screen width if not specified, to be safe.
                // Assuming region coords are relative to 1280x720.
                int regionRawX = regionObject.optInt("x", 0);
                int regionRawY = regionObject.optInt("y", 0);
                int regionRawWidth = regionObject.optInt("width", 1280);
                int regionRawHeight = regionObject.optInt("height", 720);

                // Scale region parameters
                float regionX = regionRawX * scaleX;
                float regionY = regionRawY * scaleY;
                float regionWidth = regionRawWidth * scaleX;

                // Initialize cursor for this region
                // If regionRawX/Y are 0 (or missing), we might update them from the first char.
                // But for now, let's start with regionX/Y.
                float cursorX = regionX;
                float cursorY = regionY;

                // Keep track of the start X for this specific region for line wrapping
                float regionStartX = regionX;

                // We need to track if we've initialized the cursor from the first char
                boolean isFirstCharOfRegion = true;

                // Track current line. Since we clear lines at start, we add a new line for each region
                // or just rely on the loop to add lines as needed.
                // Let's create a new line container for this region's text.
                TextLine currentLine = new TextLine();
                mTextLines.add(currentLine);

                // These will be set by the first char
                float scaledCharHeight = 0;
                float scaledVSpacing = 0;

                for (int j = 0; j < char_count; j++) {
                    JSONObject charInfo = charInfoArray.getJSONObject(j);
                    String textContent = charInfo.getString("char");

                    // Raw attributes
                    int rawCharX = charInfo.optInt("x", 0);
                    int rawCharY = charInfo.optInt("y", 0);
                    int rawCharWidth = charInfo.getInt("char_width");
                    int rawCharHeight = charInfo.getInt("char_height");
                    int rawHSpacing = charInfo.optInt("char_horizontal_spacing", 0);
                    int rawVSpacing = charInfo.optInt("char_vertical_spacing", 0);

                    // Style attributes
                    int enclosureStyle = charInfo.optInt("enclosure_style", 0);
                    int textStyle = charInfo.optInt("style", 0);
                    int strokeColor = charInfo.optInt("stroke_color", 0);
                    int textColor = charInfo.optInt("text_color", 0);
                    int backgroundColor = charInfo.optInt("back_color", 0);

                    int charHorizontalScale = charInfo.optInt("char_horizontal_scale", 0);
                    int charVerticalScale = charInfo.optInt("char_vertical_scale", 0);

                    int codepoint = charInfo.optInt("codepoint", 0);
                    int drcsCode = charInfo.optInt("drcs_code", 0);
                    int puaCodepoint = charInfo.optInt("pua_codepoint", 0);
                    int type = charInfo.optInt("type", 0);

                    // Handle BOM
                    if (codepoint == 65279) {
                        rawCharWidth = 0;
                        rawHSpacing = 0;
                    }

                    if (textContent.equals("\ufffd") || codepoint == 65533) {
                        textContent = "\u3000";
                    }

                    // Convert half-width ASCII to Full-Width
                    if (rawCharWidth >= rawCharHeight && textContent.length() == 1) {
                        char c = textContent.charAt(0);
                        if (c == 0x20) {
                            textContent = "\u3000";
                        } else if (c >= 0x21 && c <= 0x7E) {
                            textContent = String.valueOf((char) (c + 0xFEE0));
                        }
                    }

                    // Scaling
                    float sCharWidth = rawCharWidth * scaleX;
                    float sCharHeight = rawCharHeight * scaleY;
                    float sHSpacing = rawHSpacing * scaleX;
                    float sVSpacing = rawVSpacing * scaleY;

                    // Multi-char Region Start
                    // 1st char: use char_info x/y
                    if (isFirstCharOfRegion) {
                        cursorX = rawCharX * scaleX;
                        cursorY = rawCharY * scaleY;

                        // Capture height/spacing from first char for line wrapping calculations
                        scaledCharHeight = sCharHeight;
                        scaledVSpacing = sVSpacing;

                        if (regionRawX == 0 && rawCharX != 0) {
                            regionStartX = cursorX;
                        }

                        isFirstCharOfRegion = false;
                    }

                    // Calculate scales for text drawing
                    float vScale = (charVerticalScale > 0) ? charVerticalScale / 10.0f : 1.0f;
                    float hScale = (charHorizontalScale > 0) ? charHorizontalScale / 10.0f : 1.0f;

                    // Text size (pixels)
                    float textSizePx = sCharHeight * vScale;

                    // Prepare Paint for measurement
                    mPaint.setTextSize(textSizePx);
                    CharStyle style = CharStyle.getCharStyleByKey(textStyle);
                    int styleValue = Typeface.NORMAL;
                    if (style != null) styleValue = style.getValue();
                    // Sync Typeface with onDraw: use sans-serif-condensed
                    Typeface tf = Typeface.create("sans-serif-condensed", styleValue);
                    mPaint.setTypeface(tf);

                    float minScaleX = 0.7f;
                    float correctedScaleX = Math.max(hScale, minScaleX);
                    mPaint.setTextScaleX(correctedScaleX);

                    float measuredWidth = mPaint.measureText(textContent);

                    // Visual Char Width logic:
                    // Use scaled JSON width (sCharWidth * hScale) as the authoritative layout width.
                    // This ensures:
                    // 1. Correct wrapping (based on protocol width).
                    // 2. Correct spacing (no huge gaps if char is narrow).
                    // 3. Consistency with original logic.

                    float visualCharWidth;
                    if (rawCharWidth > 0) {
                        visualCharWidth = sCharWidth * hScale;
                    } else {
                        visualCharWidth = measuredWidth;
                    }

                    // Stride for cursor
                    // nextX = previousX + previousCharWidth + spacing
                    // Apply hScale to spacing as well.
                    float effectiveSpacing = sHSpacing * hScale;
                    float effectiveVSpacing = sVSpacing * vScale;

                    // height = sCharHeight + sVSpacing.

                    float itemStride = visualCharWidth + effectiveSpacing;
                    float itemHeight = sCharHeight * vScale+ effectiveVSpacing;

                    // Auto Line Wrapping
                    // Check: currentX + charWidth > region displayable width
                    // We check against regionStartX + regionWidth
                    // If regionWidth is effectively "infinite" (default 1280 scaled), this wraps at screen edge.
                    float rightEdge = regionStartX + regionWidth;

                    // If visualCharWidth is 0 (BOM), don't wrap.
                    if (visualCharWidth > 0 && cursorX + visualCharWidth > rightEdge && j > 0) {
                        cursorX = regionStartX;
                        cursorY += itemHeight; // Use full item height for line advance

                        // Create new line for drawing organization
                        currentLine = new TextLine();
                        mTextLines.add(currentLine);
                    }

                    int finalBgColor = getABGRbyARGB(backgroundColor);
                    if (finalBgColor == 0 || (finalBgColor & 0xFF000000) == 0) {
                        finalBgColor = 0xFFFF0000;
                    }

                    TextChar textChar = new TextChar(
                            textContent,
                            cursorX,
                            cursorY,
                            itemStride, // Width for background includes horizontal spacing
                            itemHeight, // Height for background includes vertical spacing
                            getABGRbyARGB(strokeColor),
                            getABGRbyARGB(textColor),
                            finalBgColor,
                            textStyle,
                            textSizePx,
                            enclosureStyle,
                            (int)sCharHeight,
                            charHorizontalScale,
                            (int)sHSpacing,
                            charVerticalScale,
                            (int)sVSpacing,
                            (int)sCharWidth,
                            codepoint,
                            drcsCode,
                            puaCodepoint,
                            type,
                            correctedScaleX);

                    currentLine.chars.add(textChar);

                    // Advance cursor
                    cursorX += itemStride;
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
            // Restore original merging logic for continuous background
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
                    // Note: c.width now stores itemStride (visualWidth + spacing) as per restoration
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