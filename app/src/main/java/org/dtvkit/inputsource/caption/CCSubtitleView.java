package org.dtvkit.inputsource.caption;

import android.content.Context;
import android.database.ContentObserver;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.Log;
import android.view.ViewGroup;
import android.view.accessibility.CaptioningManager;

import androidx.annotation.NonNull;

import com.droidlogic.app.SystemControlManager;

import java.util.Locale;

/**
 * CCSubtitleView for caption close display
 */
public class CCSubtitleView extends ViewGroup {
    private static final String TAG = "CCSubtitleView";
    private static CaptioningManager mCaptioningManager = null;
    private CcImplement mCcImplement = null; //mCcImplement = null;
    private CcImplement.CaptionWindow mCaptionWindow = null;
    private static SystemControlManager mSystemControlManager;
    private static final Object lock = new Object();
    private static String mJsonStr;
    private static boolean mUpdateViewByJson;
    public static final int JSON_MSG_NORMAL = 0;
    public static final int SUB_VIEW_SHOW = 1;
    public static final int SUB_VIEW_CLEAN = 2;
    public static final int SUB_VIEW_FLASH = 3;

    private void init(Context context) {
        synchronized (lock) {
            {
                mSystemControlManager = SystemControlManager.getInstance();
                CcSubtitleFonts mCcSubtitleFont = new CcSubtitleFonts(context);
                mCcImplement    = new CcImplement(context, mCcSubtitleFont);
                mCaptionWindow  = mCcImplement.new CaptionWindow(context, CCSubtitleView.this);
                mCaptioningManager = (CaptioningManager) context.getSystemService(Context.CAPTIONING_SERVICE);
                mCaptioningManager.addCaptioningChangeListener(new CaptioningManager.CaptioningChangeListener() {
                    @Override
                    public void onEnabledChanged(boolean enabled) {
                        super.onEnabledChanged(enabled);
                        Log.e(TAG, "onEnabledChanged from " + mCcImplement.cc_setting.is_enabled + " to " + mCaptioningManager.isEnabled());
                        mCcImplement.cc_setting.is_enabled = mCaptioningManager.isEnabled();
                        if (enabled) {
                            mCcImplement.use_default = mCcImplement.cc_setting.isDefaultSetting();
                        }
                    }

                    @Override
                    public void onFontScaleChanged(float fontScale) {
                        super.onFontScaleChanged(fontScale);
                        Log.e(TAG, "onFontScaleChanged");
                        mCcImplement.cc_setting.font_scale = mCaptioningManager.getFontScale();
                        if (mCcImplement.cc_setting.is_enabled) {
                            mCcImplement.use_default = mCcImplement.cc_setting.isDefaultSetting();
                        }
                    }

                    @Override
                    public void onLocaleChanged(Locale locale) {
                        super.onLocaleChanged(locale);
                        Log.e(TAG, "onLocaleChanged");
                        mCcImplement.cc_setting.cc_locale = mCaptioningManager.getLocale();
                        if (mCcImplement.cc_setting.is_enabled) {
                            mCcImplement.use_default = mCcImplement.cc_setting.isDefaultSetting();
                        }
                    }

                    @Override
                    public void onUserStyleChanged(@NonNull CaptioningManager.CaptionStyle userStyle) {
                        super.onUserStyleChanged(userStyle);
                        Log.e(TAG, "onUserStyleChange");
                        mCcImplement.cc_setting.has_foreground_color = userStyle.hasForegroundColor();
                        mCcImplement.cc_setting.has_background_color = userStyle.hasBackgroundColor();
                        mCcImplement.cc_setting.has_window_color = userStyle.hasWindowColor();
                        mCcImplement.cc_setting.has_edge_color = userStyle.hasEdgeColor();
                        mCcImplement.cc_setting.has_edge_type = userStyle.hasEdgeType();
                        mCcImplement.cc_setting.edge_type = userStyle.edgeType;
                        mCcImplement.cc_setting.edge_color = userStyle.edgeColor;
                        mCcImplement.cc_setting.foreground_color = userStyle.foregroundColor;
                        mCcImplement.cc_setting.foreground_opacity = userStyle.foregroundColor >>> 24;
                        mCcImplement.cc_setting.background_color = userStyle.backgroundColor;
                        mCcImplement.cc_setting.background_opacity = userStyle.backgroundColor >>> 24;
                        mCcImplement.cc_setting.window_color = userStyle.windowColor;
                        mCcImplement.cc_setting.window_opacity = userStyle.windowColor >>> 24;
                        /* Typeface is obsolete, we use local font */
                        mCcImplement.cc_setting.type_face = userStyle.getTypeface();
                        if (mCcImplement.cc_setting.is_enabled) {
                            mCcImplement.use_default = mCcImplement.cc_setting.isDefaultSetting();
                        }

                    }
                });
                mCcImplement.cc_setting.UpdateCcSetting(mCaptioningManager);
                mCcImplement.use_default = mCcImplement.cc_setting.isDefaultSetting();

                mCcImplement.cc_setting.foreground_flashing = Settings.Secure.getInt(
                        context.getContentResolver(),
                        "accessibility_captioning_foreground_flashing",
                        0) != 0;
                mCcImplement.cc_setting.background_flashing = Settings.Secure.getInt(
                        context.getContentResolver(),
                        "accessibility_captioning_background_flashing",
                        0) != 0;
            }
            Log.d(TAG, "subtitle view init");
        }
    }

    private void registerObserver(Context context) {
        context.getContentResolver().registerContentObserver(
                Settings.Secure.getUriFor("accessibility_captioning_foreground_flashing"),
                false, mCaptioningChangeObserver);
        context.getContentResolver().registerContentObserver(
                Settings.Secure.getUriFor("accessibility_captioning_background_flashing"),
                false, mCaptioningChangeObserver);
    }

    private void unregisterObserver(Context context) {
        context.getContentResolver().unregisterContentObserver(mCaptioningChangeObserver);
    }

    public CCSubtitleView(Context context) {
        super(context);
        init(context);
    }

    public CCSubtitleView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public CCSubtitleView(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        init(context);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        registerObserver(getContext());
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        unregisterObserver(getContext());
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {

    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        String screen_mode;
        String video_status;
        String ratio;
        String video_frame_width;
        String video_frame_height;
        synchronized(lock) {
            Log.v(TAG, "dispatchDraw mUpdateViewByJson = " + mUpdateViewByJson);
            if (mUpdateViewByJson & !TextUtils.isEmpty(mJsonStr)) {
                /* For atsc */
                screen_mode = mSystemControlManager.readSysFs("/sys/class/video/screen_mode");
                video_status = mSystemControlManager.readSysFs("/sys/class/video/video_state");
                //ratio = mSystemControlManager.readSysFs("/sys/class/video/frame_aspect_ratio");
                video_frame_width = mSystemControlManager.readSysFs("/sys/class/video/frame_width");
                video_frame_height = mSystemControlManager.readSysFs("/sys/class/video/frame_height");
                if (("NA".equals(video_frame_width) || "NA".equals(video_frame_height))
                    || video_frame_width.isEmpty() || video_frame_height.isEmpty()) {
                    ratio = "0x90";
                } else {
                    int frame_width = Integer.parseInt(video_frame_width);
                    int frame_height = Integer.parseInt(video_frame_height);
                    if (frame_width * 9 >= frame_height * 16) {
                        ratio = "0x90";
                    } else {
                        ratio = "0x01";
                    }
                }
                mCaptionWindow.UpdatePositioning(ratio, screen_mode, video_status);
                mCcImplement.caption_screen.updateCaptionScreen(canvas.getWidth(), canvas.getHeight());
                mCaptionWindow.style_use_broadcast = mCcImplement.isStyle_use_broadcast();
                if (!mCaptionWindow.getViewParent().equals(CCSubtitleView.this)) {
                    Log.d(TAG, "View Changed");
                    mCaptionWindow.updateParent(CCSubtitleView.this);
                }
                mCaptionWindow.updateCaptionWindow(mJsonStr);
                if (mCaptionWindow.init_flag) {
                    mCaptionWindow.draw(canvas);
                }
                mUpdateViewByJson = false;
            } else {
                mCaptionWindow.draw(canvas);
            }
        }
        super.dispatchDraw(canvas);
    }

    final Handler mHandler = new Handler(Looper.getMainLooper()) {
        public void handleMessage(@NonNull Message msg) {
            //Log.d(TAG, "msg.what =" + msg.what);
            switch (msg.what) {
                case JSON_MSG_NORMAL:
                    mJsonStr = (String)msg.obj;
                    mUpdateViewByJson = true;
                    //postInvalidate();
                    break;
                case SUB_VIEW_SHOW:
                    boolean visible = (Boolean) msg.obj;
                    Log.d(TAG, "Visible =" + visible);
                    mCaptionWindow.updateVisible(visible, CCSubtitleView.this);
                    if (!visible) {
                        mJsonStr = null;
                    }
                    postInvalidate();
                    break;
                case SUB_VIEW_CLEAN:
                    mJsonStr = null;
                    postInvalidate();
                    break;
                case SUB_VIEW_FLASH:
                    if (doFlash()) {
                        mHandler.removeMessages(SUB_VIEW_FLASH);
                        mHandler.sendEmptyMessageDelayed(SUB_VIEW_FLASH, 500);
                    }
                    break;
            }
        }
    };

    private boolean doFlash() {
        if (TextUtils.isEmpty(mJsonStr)) {
            return false;
        }
        if (mCcImplement.cc_setting.foreground_flashing
                && mCcImplement.cc_setting.background_flashing) {
            if (mCcImplement.cc_setting.user_flash_type
                    == CcImplement.CcFlashType.FOREGROUND) {
                mCcImplement.cc_setting.user_flash_type =
                        CcImplement.CcFlashType.BACKGROUND;
            } else {
                mCcImplement.cc_setting.user_flash_type =
                        CcImplement.CcFlashType.FOREGROUND;
            }
        } else if (mCcImplement.cc_setting.background_flashing) {
            if (mCcImplement.cc_setting.user_flash_type
                    == CcImplement.CcFlashType.NORMAL) {
                mCcImplement.cc_setting.user_flash_type =
                        CcImplement.CcFlashType.BACKGROUND;
            } else {
                mCcImplement.cc_setting.user_flash_type =
                        CcImplement.CcFlashType.NORMAL;
            }
        } else if (mCcImplement.cc_setting.foreground_flashing) {
            if (mCcImplement.cc_setting.user_flash_type
                    == CcImplement.CcFlashType.NORMAL) {
                mCcImplement.cc_setting.user_flash_type =
                        CcImplement.CcFlashType.FOREGROUND;
            } else {
                mCcImplement.cc_setting.user_flash_type =
                        CcImplement.CcFlashType.NORMAL;
            }
        } else {
            return false;
        }
        mHandler.removeMessages(JSON_MSG_NORMAL);
        mHandler.obtainMessage(JSON_MSG_NORMAL, mJsonStr).sendToTarget();
        mHandler.removeMessages(SUB_VIEW_SHOW);
        mHandler.obtainMessage(SUB_VIEW_SHOW, true).sendToTarget();
        return true;
    }

    public void showJsonStr(String str) {
        if (!TextUtils.isEmpty(str) && (!str.equals(mJsonStr))) {
            Log.d(TAG, "[showJsonStr] length=" + str.length());
            mHandler.removeMessages(JSON_MSG_NORMAL);
            mHandler.obtainMessage(JSON_MSG_NORMAL, str).sendToTarget();
            mHandler.removeMessages(SUB_VIEW_SHOW);
            mHandler.obtainMessage(SUB_VIEW_SHOW, true).sendToTarget();
            mCcImplement.cc_setting.user_flash_type = CcImplement.CcFlashType.NORMAL;
            if (mCcImplement.cc_setting.foreground_flashing
                    || mCcImplement.cc_setting.background_flashing) {
                mHandler.removeMessages(SUB_VIEW_FLASH);
                mHandler.sendEmptyMessageDelayed(SUB_VIEW_FLASH, 500);
            }
        }
    }

    public void clearContent() {
        Log.d(TAG, "clearContent");
        mHandler.removeMessages(JSON_MSG_NORMAL);
        mHandler.removeMessages(SUB_VIEW_SHOW);
        mHandler.removeMessages(SUB_VIEW_FLASH);
        mHandler.obtainMessage(SUB_VIEW_SHOW, false).sendToTarget();
    }

    private final ContentObserver mCaptioningChangeObserver = new ContentObserver(mHandler) {
        @Override
        public void onChange(boolean selfChange, Uri uri) {
            final String uriPath = uri.getPath();
            final String name = uriPath.substring(uriPath.lastIndexOf('/') + 1);
            if (name.equals("accessibility_captioning_foreground_flashing")) {
                mCcImplement.cc_setting.foreground_flashing =
                        Settings.Secure.getInt(
                                getContext().getContentResolver(),
                                "accessibility_captioning_foreground_flashing", 0) == 1;
                Log.i(TAG, "foreground_flashing = " + mCcImplement.cc_setting.foreground_flashing);
            } else if (name.equals("accessibility_captioning_background_flashing")) {
                mCcImplement.cc_setting.background_flashing =
                        Settings.Secure.getInt(
                                getContext().getContentResolver(),
                                "accessibility_captioning_background_flashing", 0) == 1;
                Log.i(TAG, "background_flashing = " + mCcImplement.cc_setting.background_flashing);
            }
        }
    };
}