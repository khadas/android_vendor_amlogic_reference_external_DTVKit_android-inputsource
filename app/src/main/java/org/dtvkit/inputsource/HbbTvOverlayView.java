package com.droidlogic.dtvkit.inputsource;

import android.graphics.Color;
import android.view.ViewGroup;
import android.content.Context;
import android.widget.FrameLayout;
import android.view.View;
import android.view.KeyEvent;
import android.util.Log;

import com.amlogic.wrapper.HbbTvManagerWrapper;

public class HbbTvOverlayView extends FrameLayout {
    private static final String TAG = HbbTvOverlayView.class.getSimpleName();

    HbbTvManagerWrapper mHbbTvManager = null;
    //View mHbbTvView = null;

    public HbbTvOverlayView(Context context) {
        super(context);
    }

    public void addHbbTvView (HbbTvManagerWrapper hbbTvManager) {
        Log.d(TAG,"addHbbTvView3 start");
        //According to spec, video view is on the bottom layer, hbbtv view is in the middle
        //and opapp view is on the top layer.

        if (null != hbbTvManager.getOpAppVideoView()) {
            addView(hbbTvManager.getOpAppVideoView());
        } else {
            Log.d(TAG,"not need add video view");
        }
        addView(hbbTvManager.getHbbTvView());
        if (null != hbbTvManager.getOpAppMainView()) {
            addView(hbbTvManager.getOpAppMainView());
        } else {
            Log.d(TAG,"not need add main view");
        }
        mHbbTvManager = hbbTvManager;
        Log.d(TAG,"addHbbTvView3 end");
    }

    public boolean handleKeyDown(int keyCode, KeyEvent event) {
        if (null != mHbbTvManager) {
            return mHbbTvManager.handleKeyDown(keyCode, event);
        }
        return false;
    }

    public boolean handleKeyUp(int keyCode, KeyEvent event) {
        if (null != mHbbTvManager) {
            return mHbbTvManager.handleKeyUp(keyCode, event);
        }
        return false;
    }
}
