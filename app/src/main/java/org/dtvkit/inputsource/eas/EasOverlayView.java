package org.dtvkit.inputsource.eas;

import android.content.Context;
import android.graphics.Color;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.Log;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.view.animation.LinearInterpolator;
import android.view.animation.Animation;
import android.animation.ObjectAnimator;
import android.widget.TextView;
import android.widget.HorizontalScrollView;
import android.view.animation.TranslateAnimation;

public class EasOverlayView extends FrameLayout {
    private static final String TAG = "EasOverlayView";
    private static final float SCROLL_V = 0.5f;
    private TextView textView;
    private ObjectAnimator animator;
    protected HorizontalScrollView mEasScrollView;
    protected TranslateAnimation mRightToLeftAnim;

    public EasOverlayView(Context context) {
        this(context, null);
    }

    public EasOverlayView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public EasOverlayView(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        init(context);
    }

    private void init(Context context) {
        mEasScrollView = new HorizontalScrollView(context);
        FrameLayout.LayoutParams params = new LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT);
        params.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        mEasScrollView.setLayoutParams(params);
        textView = new TextView(context);
        textView.setSingleLine();
        textView.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        textView.setMarqueeRepeatLimit(-1);
        textView.setTextSize(30.0f);
        textView.setTextColor(Color.WHITE);
        mEasScrollView.addView(textView);
        addView(mEasScrollView);
        setVisibility(GONE);
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
    }

    public void updateEasText(String text) {
        if (TextUtils.isEmpty(text)) {
            textView.setText(text);
            setVisibility(GONE);
            return;
        }
        if (TextUtils.equals(text, textView.getText()))
            return;

        textView.setText(text);
        setVisibility(VISIBLE);
        if (animator != null) {
            animator.end();
            animator = null;
        }
        post(new Runnable() {
            @Override
            public void run() {
                mEasScrollView.setBackgroundColor(Color.BLACK);
                if (mEasScrollView.getWidth() < textView.getWidth()) {
                    startEasAnimation(true);
                }else {
                    startEasAnimation(false);
                }
            }
        });
    }

    private void startEasAnimation(boolean isScroll) {
        if (isScroll) {
            mRightToLeftAnim = new TranslateAnimation(mEasScrollView.getWidth(), -textView.getWidth(), 0, 0);
        } else {
            mRightToLeftAnim = new TranslateAnimation(
            (mEasScrollView.getWidth() - textView.getWidth()) / 2, (mEasScrollView.getWidth() - textView.getWidth()) / 2,
            0, 0
        );
        }
        mRightToLeftAnim.setRepeatCount(Animation.INFINITE);
        mRightToLeftAnim.setInterpolator(new LinearInterpolator());
        mRightToLeftAnim.setDuration((long) ((mEasScrollView.getWidth() + textView.getWidth()) / SCROLL_V));
        textView.startAnimation(mRightToLeftAnim);
    }

    @Override
    public boolean isFocused() {
        return false;
    }
}
