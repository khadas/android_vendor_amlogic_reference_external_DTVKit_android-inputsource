package org.droidlogic.dtvkit;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.icu.text.SimpleDateFormat;
import android.icu.util.Calendar;
import android.icu.util.GregorianCalendar;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.SystemProperties;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

import org.droidlogic.dtvkit.arib.AribCaption;
import org.droidlogic.dtvkit.arib.AribCaptionView;
import org.json.JSONException;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.util.Locale;

public class SubtitleServerView extends FrameLayout {
    private final String TAG = "SubtitleServerView";
    private final Paint mPaint = new Paint();
    private Rect displayRect;
    private final Handler mHandler;
    private final ImageView imageView;
    private AribCaptionView mAribCaptionView;
    int mPauseExDraw = 0;
    boolean mTtxTransparent = false;
    int mCcVisibility = View.VISIBLE;

    // SWPL-267436: OITF-compliant subtitle surface above broadcast video plane.
    // HbbTvOverlayView registers an implementation so that non-TTX subtitle
    // bitmaps are also rendered into a SurfaceView at setZOrderMediaOverlay(true)
    // level — above TvView SIDEBAND (z=4) and below HardwareWebView (z=5).
    public interface SubtitleSurfaceRenderer {
        void drawSubtitleBitmap(Bitmap bitmap, Rect dst);
        void clearSubtitle();
    }
    private static volatile SubtitleSurfaceRenderer sSurfaceRenderer = null;
    public static void setSurfaceRenderer(SubtitleSurfaceRenderer r) { sSurfaceRenderer = r; }

    //subtitle type defines, refer to aml_subtitle.h
    static final int SUBTITLE_SUB_TYPE_TTX_PAGE = 4; //TTX_PAGE:4, TTX_SUB:2
    static final int SUBTITLE_SUB_TYPE_TTX_SUB = 2;
    static final int SUBTITLE_SUB_TYPE_ARIB = 5;
    static final int MSG_SUBTITLE_SHOW_CLOSED_CAPTION = 5;
    protected static final int MSG_SET_TELETEXT_MIX_NORMAL = 6;
    protected static final int MSG_SET_TELETEXT_MIX_TRANSPARENT = 7;
    protected static final int MSG_SET_TELETEXT_MIX_SEPARATE = 8;

    private final AriBRunnable mAriBRunnable = new AriBRunnable();
    private final NormalRunnable mNormalRunnable = new NormalRunnable();
    private final Runnable mClearRunnable = new Runnable() {
        @Override
        public void run() {
            setBackgroundColor(Color.TRANSPARENT);
            imageView.setImageBitmap(null);
            if (mAribCaptionView != null) {
                mAribCaptionView.setCaption(null);
            }
            mPaint.setColor(Color.TRANSPARENT);
            if (sSurfaceRenderer != null) sSurfaceRenderer.clearSubtitle();
        }
    };

    private class AriBRunnable implements Runnable {
        String jsonText;
        boolean DEBUG;

        public AriBRunnable() {
            DEBUG = SystemProperties.getBoolean("vendor.dtv.subtitle_save", false);
        }

        public void setData(String data) {
            jsonText = data;
            if (DEBUG) {
                dumpFile(null, jsonText, getContext());
            }
        }
        @Override
        public void run() {
            try {
                AribCaption aribCaption = AribCaption.fromJson(jsonText);
                if (mAribCaptionView != null) {
                    mAribCaptionView.setCaption(aribCaption);
                }
            } catch (JSONException e) {
                Log.e(TAG, "Arib run error:" + e.getMessage());
            }
        }
    }

    private class NormalRunnable implements Runnable {
        int xStart;
        int yStart;
        int srcWidth;
        int srcHeight;
        int dstWidth;
        int dstHeight;
        int parserType;
        boolean teletextStarted;
        Bitmap region;

        public void setRegion(Bitmap region) {
            this.region = region;
        }

        public void setData(int parserType, int src_width, int src_height,
                            int dst_x, int dst_y, int dst_width, int dst_height,
                            boolean teletextStarted) {
            this.parserType = parserType;
            this.srcWidth = src_width;
            this.srcHeight = src_height;
            this.xStart = dst_x;
            this.yStart = dst_y;
            this.dstWidth = dst_width;
            this.dstHeight = dst_height;
            this.teletextStarted = teletextStarted;
        }
        @Override
        public void run() {
            if (srcWidth == 0 || srcHeight == 0) {
                return;
            }
            boolean ttxPageTmpTrans = (xStart == 1); // ttx use dst_x as transparent flag
            if (parserType == SUBTITLE_SUB_TYPE_TTX_PAGE
                    || parserType == SUBTITLE_SUB_TYPE_TTX_SUB) {
                xStart = 120;//ttx fixed with 480x525 shown in 720x480
                yStart = 0;
                srcWidth = 480;
                srcHeight = 525;
                dstWidth = 720;
                dstHeight = 480;
            }
            Rect overlay_dst = new Rect(0, 0, srcWidth, srcHeight);
            if ((dstWidth == 0)
                    || (dstHeight == 0)
                    || (dstWidth < (srcWidth + xStart))
                    || (dstHeight < (srcHeight + yStart))) {
                overlay_dst.left = xStart;
                overlay_dst.top = yStart;
                overlay_dst.right = displayRect.width() - overlay_dst.left;
                overlay_dst.bottom = displayRect.height() - overlay_dst.top;
            } else {
                float scaleX = (float) (displayRect.width()) / (float) (dstWidth);
                float scaleY = (float) (displayRect.height()) / (float) (dstHeight);
                overlay_dst.left = (int) (scaleX * xStart);
                overlay_dst.right = (int) (scaleX * (srcWidth + xStart));
                overlay_dst.top = (int) (scaleY * yStart);
                overlay_dst.bottom = (int) (scaleY * (srcHeight + yStart));
            }
            if (teletextStarted && !mTtxTransparent && !ttxPageTmpTrans) {
                mPaint.setColor(Color.BLACK);
            } else {
                mPaint.setColor(Color.TRANSPARENT);
            }
            if (overlay_dst.right > displayRect.right
                    || overlay_dst.bottom > displayRect.bottom) {
                Log.w(TAG, "Please check, overlay_dst " + overlay_dst);
            }
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(overlay_dst.width(), overlay_dst.height());
            imageView.setLayoutParams(lp);
            if (parserType == SUBTITLE_SUB_TYPE_TTX_PAGE
                    || parserType == SUBTITLE_SUB_TYPE_TTX_SUB) {
                imageView.setScaleType(ImageView.ScaleType.FIT_XY);
            } else {
                imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            }
            imageView.setX(overlay_dst.left + displayRect.left);
            imageView.setY(overlay_dst.top + displayRect.top);
            imageView.setImageBitmap(region);
            invalidate();
            // SWPL-267436: also render to OITF-compliant surface at media-overlay z-order
            if (sSurfaceRenderer != null) {
                Rect screenDst = new Rect(
                        overlay_dst.left + displayRect.left,
                        overlay_dst.top + displayRect.top,
                        overlay_dst.right + displayRect.left,
                        overlay_dst.bottom + displayRect.top);
                sSurfaceRenderer.drawSubtitleBitmap(region, screenDst);
            }
        }
    }

    public final DtvkitGlueClient.SubtitleListener mSubListener = new DtvkitGlueClient.SubtitleListener() {
        @Override
        public void drawEx(int parserType, int src_width, int src_height,
                           int dst_x, int dst_y, int dst_width, int dst_height, int[] data) {
            final boolean isViewVisible = mCcVisibility == View.VISIBLE;
            Log.i(TAG, "type= " + parserType + ", isViewVisible= " + isViewVisible + ", src_w= "
                    + src_width + ", src_h= " + src_height + ", x= " + dst_x + ", y= " + dst_y +
                    ", dst_w= " + dst_width + ", dst_h= " + dst_height + ", pause= " + mPauseExDraw +
                    ", mTtxTransparent= " + mTtxTransparent);
            if (mPauseExDraw > 0) {
                return;
            }
            if (src_width == 0 || src_height == 0) {
                if (dst_width == 9999) {
                    /* 9999 dst_width indicates the overlay should be cleared */
                    mHandler.removeCallbacks(mClearRunnable);
                    mHandler.post(mClearRunnable);
                }
            } else {
                Bitmap bitmap = getBitmap(src_width, src_height, data);
                if (SystemProperties.getBoolean("vendor.dtv.subtitle_save", false)) {
                    dumpFile(bitmap, null, getContext());
                }
                final boolean teletextStarted = (parserType == SUBTITLE_SUB_TYPE_TTX_PAGE);
                mHandler.removeCallbacks(mNormalRunnable);
                if (mCcVisibility == View.VISIBLE || teletextStarted) {
                    mHandler.post(() -> {
                        mNormalRunnable.setData(parserType, src_width, src_height,
                                dst_x, dst_y, dst_width, dst_height, teletextStarted);
                        mNormalRunnable.setRegion(bitmap);
                    });
                    mHandler.post(mNormalRunnable);
                }
            }
        }

        private Bitmap getBitmap(int width, int height, int[] data) {
            Drawable drawable = null;
            Bitmap bitmap;
            boolean reuse = false;
            if (imageView != null) {
                drawable = imageView.getDrawable();
            }
            if (drawable instanceof BitmapDrawable) {
                bitmap = ((BitmapDrawable) drawable).getBitmap();
                if (bitmap != null) {
                    if (!bitmap.isRecycled() && bitmap.getWidth() == width && bitmap.getHeight() == height) {
                        reuse = true;
                    }
                }
                if (!reuse) {
                    bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                }
            } else {
                bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            }
            bitmap.setPixels(data, 0, width, 0, 0, width, height);
            return bitmap;
        }

        @Override
        public void pauseEx(int pause) {
            mPauseExDraw = pause;
        }

        @Override
        public void drawCC(boolean bShow, String json, int type) {
            if (type == SUBTITLE_SUB_TYPE_ARIB) {
                if (bShow && mCcVisibility == View.VISIBLE) {
                    mHandler.removeCallbacks(mAriBRunnable);
                    mHandler.post(() -> mAriBRunnable.setData(json));
                    mHandler.post(mAriBRunnable);
                } else {
                    Log.i(TAG, "drawCC: " + bShow + ", visibility=" + mCcVisibility);
                    mHandler.post(mClearRunnable);
                }
            } else {
                Message msg = mHandler.obtainMessage();
                msg.what = MSG_SUBTITLE_SHOW_CLOSED_CAPTION;
                msg.obj = json;
                msg.arg1 = !bShow ? 0 : 1;
                mHandler.sendMessage(msg);
            }
        }

        private int eventToMsg(int event) {
            switch (event) {
                case 0:
                    return MSG_SET_TELETEXT_MIX_NORMAL;
                case 1:
                    return MSG_SET_TELETEXT_MIX_TRANSPARENT;
                case 2:
                    return MSG_SET_TELETEXT_MIX_SEPARATE;
            }
            return MSG_SET_TELETEXT_MIX_NORMAL;
        }

        @Override
        public void mixVideoEvent(int event) {
            Message msg = mHandler.obtainMessage();
            msg.what = eventToMsg(event);
            mHandler.sendMessage(msg);
        }
    };

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (displayRect != null) {
            canvas.drawRect(displayRect, mPaint);
        }
    }

    public SubtitleServerView(Context context) {
        this(context, new Handler(Looper.getMainLooper()));
    }

    public SubtitleServerView(Context context, Handler mainHandler) {
        super(context);
        if (mainHandler == null) {
            throw new NullPointerException("handler cannot be null");
        }
        if (mainHandler.getLooper() != Looper.getMainLooper()) {
            throw new SecurityException("Must be MainLooper handler");
        }
        mHandler = mainHandler;
        imageView = new ImageView(context);
        addView(imageView);
        mAribCaptionView = new AribCaptionView(context);
        addView(mAribCaptionView);
        setWillNotDraw(false);
        mPaint.setColor(Color.TRANSPARENT);
        DtvkitGlueClient.getInstance().setSubtileListener(mSubListener);
    }

    public void showTestSubtitle() {
        Log.i(TAG, "showTestSubtitle");
        mHandler.removeCallbacks(mNormalRunnable);
        Bitmap bitmap = Bitmap.createBitmap(320, 240, Bitmap.Config.RGB_565);
        bitmap.eraseColor(Color.GREEN);
        mHandler.post(() -> {
            mNormalRunnable.setData(5, 160, 120,
                    0, 0, 1920, 1080, false);
            mNormalRunnable.setRegion(bitmap);
        });
        mHandler.post(mNormalRunnable);
    }

    public void setSize(int width, int height) {
        displayRect = new Rect(0, 0, width, height);
        postInvalidate();
    }

    public void setSize(int left, int top, int right, int bottom) {
        displayRect = new Rect(left, top, right, bottom);
        postInvalidate();
    }

    public void setTeletextTransparent(boolean mode) {
        mTtxTransparent = mode;
    }

    public void clearSubtitle() {
        mNormalRunnable.setRegion(null);
        imageView.setImageBitmap(null);
        mHandler.removeCallbacks(mAriBRunnable);
        mHandler.removeCallbacks(mNormalRunnable);
        mHandler.post(mClearRunnable);
    }

    public void setCcVisibility(int ccVisibility) {
        mCcVisibility = ccVisibility;
    }

    public void setOverlaySubtitleListener(DtvkitGlueClient.SubtitleListener listener) {
        DtvkitGlueClient.getInstance().setSubtileListener(listener);
    }

    public void destroy() {
        DtvkitGlueClient.getInstance().removeSubtileListener(mSubListener);
        mNormalRunnable.setRegion(null);
        imageView.setImageBitmap(null);
        mHandler.removeCallbacks(mAriBRunnable);
        mHandler.removeCallbacks(mNormalRunnable);
        mHandler.removeCallbacks(mClearRunnable);
    }

    private void dumpFile(Bitmap bitmap, String content, Context ct) {
        Calendar now = new GregorianCalendar();
        SimpleDateFormat simpleDate = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault());
        String savePath;
        if (bitmap != null) {
            savePath = ct.getExternalFilesDir(null) + "/" + simpleDate.format(now.getTime()) + ".png";
        } else if (!TextUtils.isEmpty(content)) {
            savePath = ct.getExternalFilesDir(null) + "/" + simpleDate.format(now.getTime()) + ".cc.log";
        } else {
            return;
        }
        try {
            File file = new File(savePath);
            FileOutputStream fos = new FileOutputStream(file);
            if (bitmap != null) {
                Log.i(TAG, "debug: dump subtitle: " + savePath);
                bitmap.compress(Bitmap.CompressFormat.PNG, 30, fos);
            } else if (content != null) {
                Log.d(TAG, "debug: dump file:" + savePath + ", size: " + content.length());
                FileWriter fw =new FileWriter(file);
                fw.write(content);
                fw.close();
            }
            fos.flush();
            fos.close();
        } catch (Exception e) {
            Log.e(TAG, "Failed to Dump: " + e.getMessage());
        }
    }

    @Override
    public String toString() {
        return super.toString() + "\n" +
                "displayRect=" + displayRect +
                ", aribView=" + mAribCaptionView +
                ", ccVisibility=" + mCcVisibility +
                '}';
    }
}
