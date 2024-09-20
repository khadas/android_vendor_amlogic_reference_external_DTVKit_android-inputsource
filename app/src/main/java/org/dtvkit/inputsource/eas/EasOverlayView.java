package org.dtvkit.inputsource.eas;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.Log;
import android.view.Gravity;
import android.widget.FrameLayout;

import java.lang.reflect.Field;

public class EasOverlayView extends android.support.v7.widget.AppCompatTextView {
    private static final String TAG = "EasOverlayView";

    public EasOverlayView(Context context) {
        this(context, null);
        init();
    }

    public EasOverlayView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
        init();
    }

    public EasOverlayView(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        init();
    }

    private void init() {
        setSingleLine();
        setEllipsize(TextUtils.TruncateAt.MARQUEE);
        setMarqueeRepeatLimit(-1);
        setTextSize(30.0f);
        setTextColor(Color.WHITE);
        setTextAlignment(TEXT_ALIGNMENT_CENTER);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        params.gravity = Gravity.BOTTOM;
        setLayoutParams(params);
        setVisibility(GONE);
    }

    public void updateEasText(String text) {
        if (TextUtils.isEmpty(text)) {
            setText(text);
            setVisibility(GONE);
            setBackgroundColor(Color.TRANSPARENT);
            return;
        }
        if (TextUtils.equals(text, getText()))
            return;

        setText(text);
        setVisibility(VISIBLE);
        setBackgroundColor(Color.BLACK);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        final float density = this.getContext().getResources().getDisplayMetrics().density;
        int MARQUEE_DP_PER_SECOND = 60;
        float newSpeed = MARQUEE_DP_PER_SECOND * density / 1000f;;
        setMarqueeSpeed(newSpeed);
    }

    @SuppressLint("DiscouragedPrivateApi")
    private void setMarqueeSpeed(float newSpeed) {
        try {
            Class<?> tvClass = Class.forName("android.widget.TextView");
            Field marqueeField = tvClass.getDeclaredField("mMarquee");
            marqueeField.setAccessible(true);
            Object marquee = marqueeField.get(this);
            if (marquee == null) {
                return;
            }

            Class<?> marqueeClass = marquee.getClass();
            Field speedField = marqueeClass.getDeclaredField("mPixelsPerMs");
            speedField.setAccessible(true);
            speedField.set(marquee, newSpeed);
        } catch (Exception e) {
            Log.e(TAG, "Error in reflect marquee for EasOverlayView");
        }
    }

    @Override
    public boolean isFocused() {
        return true;
    }

}
