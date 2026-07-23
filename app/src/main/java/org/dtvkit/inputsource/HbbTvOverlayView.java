package com.droidlogic.dtvkit.inputsource;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.ViewGroup;
import android.content.Context;
import android.widget.FrameLayout;
import android.view.View;
import android.view.KeyEvent;
import android.util.Log;

import com.amlogic.wrapper.HbbTvManagerWrapper;
import org.droidlogic.dtvkit.SubtitleServerView;

public class HbbTvOverlayView extends FrameLayout {
    private static final String TAG = HbbTvOverlayView.class.getSimpleName();

    public static final int VIEW_TYPE_VIDEO = 1;
    public static final int VIEW_TYPE_HBBTV = 2;
    public static final int VIEW_TYPE_OPAPP = 3;
    public static final int VIEW_TYPE_ALL = 0;
    public static final int NO_PARENT_VIEW = -1;

    private static HbbTvOverlayView mInstance;
    HbbTvManagerWrapper mHbbTvManager = null;
    //View mHbbTvView = null;
    private View mOpAppVideoView = null;
    private View mHbbTvView = null;
    private View mOpAppMainView = null;
    // SWPL-267436: OITF-compliant subtitle surface. Rendered at setZOrderMediaOverlay
    // level (z=5, above TvView SIDEBAND z=4) and inserted at child index 0 so it
    // appears below HardwareWebView in the compositor regardless of attach timing.
    // Transparent HbbTV pixels allow subtitles to show through, per the OITF
    // Logical Plane Model. Creation is deferred via post() — see addHbbTvView().
    private SurfaceView mSubtitleSurface = null;
    private volatile SurfaceHolder mSubtitleHolder = null;
    private final Paint mSubtitlePaint = new Paint(Paint.FILTER_BITMAP_FLAG
            | Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);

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

    private static void clearSurface(SurfaceHolder h) {
        if (h == null) return;
        Canvas c = null;
        try {
            c = h.lockCanvas();
            if (c != null) c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
        } catch (Exception e) { /* ignore */ } finally {
            if (c != null) h.unlockCanvasAndPost(c);
        }
    }

    public static void resetInstance() {
        SubtitleServerView.setSurfaceRenderer(null);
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

        // SWPL-267436: Insert subtitle surface below HardwareWebView at the same
        // setZOrderMediaOverlay level. Both use TYPE_APPLICATION_MEDIA_OVERLAY;
        // index 0 keeps it below the WebView regardless of attach timing.
        //
        // SWPL-270066: creating this SurfaceView synchronously here — in the same
        // call as hbbTvManager.getHbbTvView(), which sets up the WebView's own
        // surface — was implicated in a device hang under HbbTV-restart reliability
        // stress testing: the captured logcat ran to completion through the
        // getOpAppVideoView/getHbbTvView/getOpAppMainView prefetch above, then the
        // device froze (log truncated to NUL) before the "SubtitleSurface created"
        // line ever printed. Deferring the creation by one main-thread loop
        // iteration (post) keeps it off that synchronous path.
        if (mSubtitleSurface == null) {
            Log.d(TAG, "SWPL-270066: posting deferred SubtitleSurface creation");
            post(() -> {
                if (mSubtitleSurface != null) return;
                Log.d(TAG, "SWPL-270066: deferred SubtitleSurface creation running");
                mSubtitleSurface = new SurfaceView(getContext());
                mSubtitleSurface.setZOrderMediaOverlay(true);
                mSubtitleSurface.getHolder().setFormat(PixelFormat.TRANSPARENT);
                mSubtitleSurface.getHolder().addCallback(new SurfaceHolder.Callback() {
                    @Override public void surfaceCreated(SurfaceHolder h) {
                        mSubtitleHolder = h;
                        clearSurface(h);
                    }
                    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int i) {}
                    @Override public void surfaceDestroyed(SurfaceHolder h) { mSubtitleHolder = null; }
                });
                addView(mSubtitleSurface, 0, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
                SubtitleServerView.setSurfaceRenderer(new SubtitleServerView.SubtitleSurfaceRenderer() {
                    @Override public void drawSubtitleBitmap(Bitmap bitmap, Rect dst) {
                        SurfaceHolder h = mSubtitleHolder;
                        if (h == null || bitmap == null) return;
                        Canvas c = null;
                        try {
                            c = h.lockCanvas();
                            if (c != null) {
                                c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
                                c.drawBitmap(bitmap,
                                        new Rect(0, 0, bitmap.getWidth(), bitmap.getHeight()),
                                        new RectF(dst), mSubtitlePaint);
                            }
                        } catch (Exception e) {
                            Log.e(TAG, "drawSubtitleBitmap: " + e);
                        } finally {
                            if (c != null) h.unlockCanvasAndPost(c);
                        }
                    }
                    @Override public void clearSubtitle() { clearSurface(mSubtitleHolder); }
                });
                Log.d(TAG, "SWPL-267436: SubtitleSurface created (deferred, setZOrderMediaOverlay=true, index 0)");
            });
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
