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

    public static final int VIEW_TYPE_VIDEO = 1;
    public static final int VIEW_TYPE_HBBTV = 2;
    public static final int VIEW_TYPE_OPAPP = 3;
    public static final int VIEW_TYPE_ALL = 0;
    public static final int MEDIA_SESSION_DEFAULT = 0;
    public static final int MEDIA_STATUS_START = 1;
    public static final int MEDIA_STATUS_PLAYING = 2;
    public static final int MEDIA_STATUS_STOPPED = 3;
    public static final int MEDIA_ERROR_NONE = 0;
    public static final int MEDIA_ERROR_LOCK = 3;
    public static final int MEDIA_ERROR_INSUFFICIENT_RESOURCES = 11;
    public static final int MEDIA_ERROR_UNIDENTIFIED = 100;
    public static final int NO_PARENT_VIEW = -1;

    private static HbbTvOverlayView mInstance;
    HbbTvManagerWrapper mHbbTvManager = null;
    //View mHbbTvView = null;
    private View mOpAppVideoView = null;
    private View mHbbTvView = null;
    private View mOpAppMainView = null;

    private HbbTvOverlayView(Context context) {
        super(context);
    }

    public static HbbTvOverlayView getInstance(Context context) {
        if (mInstance == null) {
            synchronized (HbbTvOverlayView.class) {
                if (mInstance == null) {
                    mInstance = new HbbTvOverlayView(context);
                }
            }
        }
        return mInstance;
    }

    public static void resetInstance() {
        mInstance = null;
    }

    public void addHbbTvView (HbbTvManagerWrapper hbbTvManager) {
        Log.d(TAG,"addHbbTvView3 start");
        //According to spec, video view is on the bottom layer, hbbtv view is in the middle
        //and opapp view is on the top layer.
        mOpAppVideoView = hbbTvManager.getOpAppVideoView();
        mHbbTvView = hbbTvManager.getHbbTvView();
        mOpAppMainView = hbbTvManager.getOpAppMainView();

        if (null != mOpAppVideoView) {
            if (NO_PARENT_VIEW == indexOfChild(mOpAppVideoView)) {
                addView(mOpAppVideoView);
            } else {
                Log.d(TAG,"OpAppVideoView has add not need add again");
            }
        } else {
            Log.d(TAG,"not need add video view");
        }
        if (null != mHbbTvView) {
            if (NO_PARENT_VIEW == indexOfChild(mHbbTvView)) {
                addView(mHbbTvView);
            } else {
                Log.d(TAG,"hbbtv view has add not need add again");
            }
        } else {
            Log.d(TAG,"not need add hbbtv view");
        }

        if (null != mOpAppMainView) {
            if (NO_PARENT_VIEW == indexOfChild(mOpAppMainView)) {
                addView(mOpAppMainView);
            } else {
                Log.d(TAG,"opapp main view has add not need add again");
            }
        } else {
            Log.d(TAG,"not need add opapp main view");
        }

        mHbbTvManager = hbbTvManager;
        Log.d(TAG,"addHbbTvView3 end");
    }

    public void setViewVisibility(int viewType, boolean visible) {
        int visibility = visible ? View.VISIBLE : View.GONE;

        switch (viewType) {
            case VIEW_TYPE_VIDEO:
                if (mOpAppVideoView != null) {
                    mOpAppVideoView.setVisibility(visibility);
                    Log.d(TAG, "Set video view visibility to: " + visibility);
                }
                break;

            case VIEW_TYPE_HBBTV:
                if (mHbbTvView != null) {
                    mHbbTvView.setVisibility(visibility);
                    Log.d(TAG, "Set HbbTV view visibility to: " + visibility);
                }
                break;

            case VIEW_TYPE_OPAPP:
                if (mOpAppMainView != null) {
                    mOpAppMainView.setVisibility(visibility);
                    Log.d(TAG, "Set op app view visibility to: " + visibility);
                }
                break;

            case VIEW_TYPE_ALL:

                if (mOpAppVideoView != null) {
                    mOpAppVideoView.setVisibility(visibility);
                }
                if (mHbbTvView != null) {
                    mHbbTvView.setVisibility(visibility);
                }
                if (mOpAppMainView != null) {
                    mOpAppMainView.setVisibility(visibility);
                }
                Log.d(TAG, "Set all views visibility to: " + visibility);
                break;

            default:
                Log.w(TAG, "Unknown view type: " + viewType);
        }
    }

    public void notifyMediaStatusUpdate(int sessionId, int status, int error) {
        if (null != mHbbTvManager) {
            mHbbTvManager.onOpappNotifyMediaStatusUpdate(sessionId, status, error);
        }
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
