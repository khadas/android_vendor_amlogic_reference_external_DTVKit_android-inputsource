package com.droidlogic.dtvkit.inputsource;

import android.os.Handler;
import android.content.Context;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.Color;
import android.graphics.Typeface;

import android.util.Log;
import android.util.TypedValue;

import androidx.annotation.NonNull;

import com.amlogic.wrapper.HbbTvManagerWrapper;
//import com.droidlogic.app.CCSubtitleView;
import org.droidlogic.dtvkit.DtvkitHelper;
import org.dtvkit.inputsource.caption.CCSubtitleView;

import org.dtvkit.inputsource.EWBSAlarmOverlayView;
import org.dtvkit.inputsource.eas.EasOverlayView;
import org.json.JSONArray;

import org.droidlogic.dtvkit.SubtitleServerView;
import org.droidlogic.dtvkit.MhegOverlayView;
import org.droidlogic.dtvkit.DtvkitGlueClient;
import org.json.JSONObject;

import com.droidlogic.dtvkit.inputsource.util.FeatureUtil;
import com.droidlogic.dtvkit.inputsource.utils.Constant;
import com.droidlogic.fragment.ParameterManager;

public class DtvkitOverlayView extends FrameLayout {
    private static final String TAG = "DtvkitOverlayView";
    private static final boolean DEBUG = true;

    private MhegOverlayView nativeOverlayView;
    private CiMenuView ciOverlayView;
    private TextView mText;
    private ImageView mTuningImage;
    private RelativeLayout mRelativeLayout;
    private CCSubtitleView mCCSubView = null;
    private SubtitleServerView mSubServerView;
    private TextView mCasOsm;
    private int w;
    private int h;
    //private HbbTvOverlayView mHbbTvFrameLayout = null;
    private EWBSAlarmOverlayView mEwbsAlarmOverlayView = null;
    private EasOverlayView mEasOverlayView = null;

    private boolean mhegTookKey = false;
    private KeyEvent lastMhegKey = null;
    final private static int MHEG_KEY_INTERVAL = 65;
    private int mCasOsmDisplayMode = 0;
    private final boolean isReferencePlusTv;

    public static final int COMPONENT_SUBTITLE = 1;
    public static final int COMPONENT_MHEG = 2;
    public static final int COMPONENT_CI_MENU = 3;
    public static final int COMPONENT_CC_SUBTITLE = 4;
    public static final int COMPONENT_CAS_OSD = 5;
    public static final int COMPONENT_EWBS_ALARM = 6;
    public static final int COMPONENT_EAS = 7;
    public static final int COMPONENT_RELATIVE_LAYOUT = 8;
    public static final int COMPONENT_ALL = 0;

    public DtvkitOverlayView(Context context, Handler mainHandler, boolean enableCC) {
        super(context);
        Log.i(TAG, "Created" + this);
        isReferencePlusTv = FeatureUtil.isReferencePlusTv();
        int dtvSystem = DtvkitHelper.getDtvSystem();

        mSubServerView = new SubtitleServerView(getContext(), mainHandler);
        addView(mSubServerView);

        if (dtvSystem == DtvkitHelper.DTV_SYS_DVB) {
            nativeOverlayView = new MhegOverlayView(getContext(), mainHandler);
            addView(nativeOverlayView);
        }

        if (enableCC) {
            mCCSubView = new CCSubtitleView(getContext());
            addView(mCCSubView);
        }

        initRelativeLayout();

        if (dtvSystem == DtvkitHelper.DTV_SYS_ISDB) {
            mEwbsAlarmOverlayView = new EWBSAlarmOverlayView(getContext());
            addView(mEwbsAlarmOverlayView);
        }

        if (dtvSystem == DtvkitHelper.DTV_SYS_ATSC) {
            mEasOverlayView = new EasOverlayView(getContext());
            addView(mEasOverlayView);
        } else {
            //mHbbTvFrameLayout = new HbbTvOverlayView(getContext());
            addView(HbbTvOverlayView.getInstance(getContext()));
        }

        if (dtvSystem == DtvkitHelper.DTV_SYS_DVB) {
            mCasOsm = new TextView(getContext());
            addView(mCasOsm);
            mCasOsm.setVisibility(View.GONE);
            if (!isReferencePlusTv) {
                ciOverlayView = new CiMenuView(getContext());
                addView(ciOverlayView);
            }
        }
    }

    public void destroy() {
        Log.i(TAG, "Destroy " + this);
        if (mSubServerView != null) {
            mSubServerView.destroy();
            removeView(mSubServerView);
            mSubServerView = null;
        }
        if (nativeOverlayView != null) {
            nativeOverlayView.destroy();
            removeView(nativeOverlayView);
            nativeOverlayView = null;
        }
        if (ciOverlayView != null) {
            ciOverlayView.destroy();
            removeView(ciOverlayView);
            ciOverlayView = null;
        }
        if (mRelativeLayout != null) {
            removeView(mRelativeLayout);
            mText = null;
            mTuningImage = null;
            mRelativeLayout = null;
        }
        if (mCCSubView != null) {
            removeView(mCCSubView);
            mCCSubView = null;
        }
        if (mCasOsm != null) {
            removeView(mCasOsm);
            mCasOsm = null;
        }
        if (mEwbsAlarmOverlayView != null) {
            removeView(mEwbsAlarmOverlayView);
            mEwbsAlarmOverlayView = null;
        }
        if (mEasOverlayView != null) {
            removeView(mEasOverlayView);
            mEasOverlayView = null;
        }

        /*if (mHbbTvFrameLayout != null) {
            removeView(mHbbTvFrameLayout);
            //mHbbTvFrameLayout = null;
        }*/
        removeView(HbbTvOverlayView.getInstance(getContext()));
        if (!ParameterManager.getCurrentCountryIso3Name().equals("GBR")) {
            HbbTvOverlayView.resetInstance();
        }
    }

    public void hideOverLay() {
        //setVisibility(View.GONE);
        if (!ParameterManager.getCurrentCountryIso3Name().equals("gbr")) {
            HbbTvOverlayView.getInstance(getContext()).setViewVisibility(HbbTvOverlayView.VIEW_TYPE_HBBTV, false);
        }
        else {
            //HbbTvOverlayView.getInstance(getContext()).setViewVisibility(HbbTvOverlayView.VIEW_TYPE_VIDEO, false);
            HbbTvOverlayView.getInstance(getContext()).setViewVisibility(HbbTvOverlayView.VIEW_TYPE_HBBTV, false);
            HbbTvOverlayView.getInstance(getContext()).notifyMediaStatusUpdate(HbbTvOverlayView.MEDIA_SESSION_DEFAULT,
                                                                               HbbTvOverlayView.MEDIA_STATUS_START,
                                                                               HbbTvOverlayView.MEDIA_ERROR_LOCK);
        }

        setComponentVisibility(COMPONENT_SUBTITLE, false);
        setComponentVisibility(COMPONENT_MHEG, false);
        setComponentVisibility(COMPONENT_CI_MENU, false);
        setComponentVisibility(COMPONENT_CC_SUBTITLE, false);
        setComponentVisibility(COMPONENT_EWBS_ALARM, false);
        setComponentVisibility(COMPONENT_EAS, false);
        setComponentVisibility(COMPONENT_RELATIVE_LAYOUT, false);

        Log.d(TAG, "hideOverLay");
    }

    public void showOverLay() {
        //setVisibility(View.VISIBLE);
        if (!ParameterManager.getCurrentCountryIso3Name().equals("gbr")) {
            HbbTvOverlayView.getInstance(getContext()).setViewVisibility(HbbTvOverlayView.VIEW_TYPE_HBBTV, true);
        }
        else {
            //HbbTvOverlayView.getInstance(getContext()).setViewVisibility(HbbTvOverlayView.VIEW_TYPE_VIDEO, true);
            HbbTvOverlayView.getInstance(getContext()).setViewVisibility(HbbTvOverlayView.VIEW_TYPE_HBBTV, true);
            HbbTvOverlayView.getInstance(getContext()).notifyMediaStatusUpdate(HbbTvOverlayView.MEDIA_SESSION_DEFAULT,
                                                                               HbbTvOverlayView.MEDIA_STATUS_PLAYING,
                                                                               HbbTvOverlayView.MEDIA_ERROR_NONE);
        }

        setComponentVisibility(COMPONENT_SUBTITLE, true);
        setComponentVisibility(COMPONENT_MHEG, true);
        setComponentVisibility(COMPONENT_CI_MENU, true);
        setComponentVisibility(COMPONENT_CC_SUBTITLE, true);
        setComponentVisibility(COMPONENT_EWBS_ALARM, true);
        setComponentVisibility(COMPONENT_EAS, true);
        setComponentVisibility(COMPONENT_RELATIVE_LAYOUT, true);

        Log.d(TAG, "showOverLay");
    }

    public void setComponentVisibility(int componentType, boolean visible) {
        int visibility = visible ? View.VISIBLE : View.GONE;

        switch (componentType) {
            case COMPONENT_SUBTITLE:
                if (mSubServerView != null) {
                    mSubServerView.setVisibility(visibility);
                    Log.d(TAG, "Set subtitle visibility to: " + visibility);
                }
                break;

            case COMPONENT_MHEG:
                if (nativeOverlayView != null) {
                    nativeOverlayView.setVisibility(visibility);
                    Log.d(TAG, "Set MHEG visibility to: " + visibility);
                }
                break;

            case COMPONENT_CI_MENU:
                if (ciOverlayView != null) {
                    ciOverlayView.setVisibility(visibility);
                    Log.d(TAG, "Set CI menu visibility to: " + visibility);
                }
                break;

            case COMPONENT_CC_SUBTITLE:
                if (mCCSubView != null) {
                    mCCSubView.setVisibility(visibility);
                    Log.d(TAG, "Set CC subtitle visibility to: " + visibility);
                }
                break;

            case COMPONENT_CAS_OSD:
                if (mCasOsm != null) {
                    mCasOsm.setVisibility(visibility);
                    Log.d(TAG, "Set CAS OSD visibility to: " + visibility);
                }
                break;

            case COMPONENT_EWBS_ALARM:
                if (mEwbsAlarmOverlayView != null) {
                    mEwbsAlarmOverlayView.setVisibility(visibility);
                    Log.d(TAG, "Set EWBS alarm visibility to: " + visibility);
                }
                break;

            case COMPONENT_EAS:
                if (mEasOverlayView != null) {
                    mEasOverlayView.setVisibility(visibility);
                    Log.d(TAG, "Set EAS visibility to: " + visibility);
                }
                break;

            case COMPONENT_RELATIVE_LAYOUT:
                if (mRelativeLayout != null) {
                    mRelativeLayout.setVisibility(visibility);
                    Log.d(TAG, "Set relative layout visibility to: " + visibility);
                }
                break;

            case COMPONENT_ALL:
                setComponentVisibility(COMPONENT_SUBTITLE, visible);
                setComponentVisibility(COMPONENT_MHEG, visible);
                setComponentVisibility(COMPONENT_CI_MENU, visible);
                setComponentVisibility(COMPONENT_CC_SUBTITLE, visible);
                // setComponentVisibility(COMPONENT_CAS_OSD, visible);
                setComponentVisibility(COMPONENT_EWBS_ALARM, visible);
                setComponentVisibility(COMPONENT_EAS, visible);
                setComponentVisibility(COMPONENT_RELATIVE_LAYOUT, visible);
                Log.d(TAG, "Set all components visibility to: " + visibility);
                break;

            default:
                Log.w(TAG, "Unknown component type: " + componentType);
        }
    }

    public void showCcOverLay() {
        if (mSubServerView != null) {
            mSubServerView.setCcVisibility(View.VISIBLE);
            Log.d(TAG, "mSubServerView showCcOverLay");
        }

        if (mCCSubView != null) {
            mCCSubView.setVisibility(View.VISIBLE);
            Log.d(TAG, "mCCSubView showCcOverLay");
        }
    }

    public void hideCcOverLay() {
        if (mSubServerView != null) {
            mSubServerView.setCcVisibility(View.INVISIBLE);
            Log.d(TAG, "mSubServerView hideCcOverLay");
        }

        if (mCCSubView != null) {
            mCCSubView.setVisibility(View.INVISIBLE);
            Log.d(TAG, "mCCSubView hideCcOverLay");
        }

    }

    private void initRelativeLayout() {
        if (mText == null && mRelativeLayout == null) {
            Log.d(TAG, "initRelativeLayout");
            mRelativeLayout = new RelativeLayout(getContext());
            mText = new TextView(getContext());
            mTuningImage = new ImageView(getContext());
            ViewGroup.LayoutParams linearLayoutParams = new ViewGroup.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT);
            mRelativeLayout.setLayoutParams(linearLayoutParams);
            mRelativeLayout.setBackgroundColor(Color.TRANSPARENT);

            //add scrambled text
            RelativeLayout.LayoutParams textLayoutParams = new RelativeLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            textLayoutParams.addRule(RelativeLayout.CENTER_IN_PARENT, RelativeLayout.TRUE);
            mText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
            mText.setGravity(Gravity.CENTER);
            mText.setTypeface(Typeface.DEFAULT_BOLD);
            mText.setTextColor(Color.WHITE);
            //mText.setText("RelativeLayout");
            mText.setVisibility(View.GONE);
            //add tuning view
            RelativeLayout.LayoutParams imageLayoutParams = new RelativeLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT);
            ColorDrawable colorDrawable = new ColorDrawable();
            colorDrawable.setColor(Color.argb(255, 0, 0, 0));
            mTuningImage.setImageDrawable(colorDrawable);
            mTuningImage.setVisibility(View.GONE);

            mRelativeLayout.addView(mTuningImage, imageLayoutParams);
            mRelativeLayout.addView(mText, textLayoutParams);
            this.addView(mRelativeLayout);
        } else {
            Log.d(TAG, "initRelativeLayout already");
        }
    }

    public void setTeletextMix(int status, boolean subFlag) {
        if (DEBUG) Log.d(TAG, "status:" + status + "|subFlag = " + subFlag);

        if (subFlag) {
            if (mSubServerView != null) {
                mSubServerView.setTeletextTransparent(status == Constant.TTX_MODE_TRANSPARENT);
                if (status == Constant.TTX_MODE_SEPARATE) {
                    mSubServerView.setSize(w / 2, 0, w, h);
                } else {
                    mSubServerView.setSize(0, 0, w, h);
                }
            }
        } else if (status == Constant.TTX_MODE_SEPARATE) {
            if (nativeOverlayView != null) {
                nativeOverlayView.setSize(w / 2, 0, w, h);
            }
        } else {
            if (nativeOverlayView != null) {
                nativeOverlayView.setSize(0, 0, w, h);
            }
        }
    }

    public void showBlockedText(String text, boolean isPip, boolean blackColor) {
        if (DEBUG) Log.d(TAG, "text:" + text + "|isPip = " + isPip + "|blackColor = " + blackColor);

        if (mText != null && mRelativeLayout != null) {
            Log.d(TAG, "showText:" + text);

            mText.setText(text);
            if (mText.getVisibility() != View.VISIBLE) {
                mText.setVisibility(View.VISIBLE);
            }
            //display black background
            ColorDrawable colorDrawable = new ColorDrawable();
            int color = Color.argb(255, 0, 0, 0);

            if (blackColor) {
                color = Color.argb(255, 0, 0, 0); //black
            } else {
                color = Color.argb(255, 3, 0, 247); //blue
            }
            colorDrawable.setColor(color);
            showTuningImage(colorDrawable);
        }
    }

    //Need double check clear subtitle
    public void hideBlockedText() {
        if (DEBUG) Log.d(TAG, "hideBlockedText:");
        try {
            mSubServerView.clearSubtitle();
        } catch (Exception e) {
            Log.e(TAG, e.getMessage());
        }
        if (mText != null && mRelativeLayout != null) {
            Log.d(TAG, "hideText");
            mText.setText("");
            if (mText.getVisibility() != View.GONE) {
                mText.setVisibility(View.GONE);
                //hide black background
                hideTuningImage();
            }
        }
    }

    //Need check HBBTV View
    public void addHbbTvView(HbbTvManagerWrapper hbbTvManager) {
       /* if (mHbbTvFrameLayout != null) {
            mHbbTvFrameLayout.addHbbTvView(hbbTvManager);
        }*/

        HbbTvOverlayView.getInstance(getContext()).addHbbTvView(hbbTvManager);
        if (hbbTvManager != null) {
            HbbTvManagerWrapper.HbbTvWindowSizeChangeCallback hbbTvWindowSizeChangeCallback= new HbbTvManagerWrapper.HbbTvWindowSizeChangeCallback() {
                public void onHbbTvWindowSizeChange(boolean isFullScreen) {
                    Log.d(TAG,"the isFullScreen = " + isFullScreen);
                    if (mSubServerView != null) {
                        if (isFullScreen) {
                            mSubServerView.setVisibility(View.VISIBLE);
                        } else {
                            mSubServerView.setVisibility(View.INVISIBLE);
                        }
                    } else {
                        Log.d(TAG,"mSubServerView is null");
                    }
                }
           };
           hbbTvManager.registerHbbTvWindowSizeChangeCallback(hbbTvWindowSizeChangeCallback);
        }
    }

    public void showTuningImage(Drawable drawable) {
        if (mTuningImage != null && mRelativeLayout != null) {
            if (drawable != null) {
                Log.d(TAG, "showTuningImage");
                mTuningImage.setImageDrawable(drawable);
            }
            if (mTuningImage.getVisibility() != View.VISIBLE) {
                mTuningImage.setVisibility(View.VISIBLE);
            }
        }
        if (nativeOverlayView != null) {
            nativeOverlayView.clear();
        }
        if (mSubServerView != null) {
            mSubServerView.clearSubtitle();
        }
    }

    //Need check hideTuningImage View
    public void hideTuningImage() {
        if (mSubServerView != null) {
            mSubServerView.clearSubtitle();
        }
        if (mTuningImage != null && mRelativeLayout != null) {
            Log.d(TAG, "hideTuningImage");
            if (mTuningImage.getVisibility() != View.GONE) {
                mTuningImage.setVisibility(View.GONE);
            }
        }
    }

    public void test(String[] args) {
        boolean showSubtitle = false;
        if (args != null && args.length > 0) {
            for (String opt : args) {
                if (opt.equals("testSubtitle")) {
                    showSubtitle = true;
                    break;
                }
            }
        }
        if (showSubtitle) {
            if (mSubServerView != null) {
                mSubServerView.showTestSubtitle();
            }
        }
    }

    public void setSize(int width, int height) {
        w = width;
        h = height;
        if (nativeOverlayView != null) {
            nativeOverlayView.setSize(width, height);
        }
        if (mSubServerView != null) {
            mSubServerView.setSize(width, height);
        }
        if (mEwbsAlarmOverlayView != null) {
            mEwbsAlarmOverlayView.setSize(width, height);
        }
    }

    public void setSize(int x, int y, int width, int height) {
        Log.i(TAG, "setSize for hbbtv in");
        w = width;
        h = height;
        if (nativeOverlayView != null) {
            nativeOverlayView.setSize(x, y, width, height);
        }
        if (mSubServerView != null) {
            mSubServerView.setSize(x, y, width, height);
        }
        Log.i(TAG, "setSize for hbbtv out");
    }

    public void showCCSubtitle(String json) {
        if (mCCSubView != null) {
            mCCSubView.showJsonStr(json);
        }
    }

    public void hideCCSubtitle() {
        if (mCCSubView != null) {
            mCCSubView.clearContent();
        }
    }

    public void prepareCasWindow(String msg, int osdMode, int anchor_x,
                                 int anchor_y, int w, int h, int bg, int alpah, int fg) {
        if (mCasOsm != null) {
            LayoutParams layoutParams = (LayoutParams) mCasOsm.getLayoutParams();
            if (osdMode == 8 || w == 0 || h == 0) {
                layoutParams.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                layoutParams.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            } else {
                layoutParams.width = w;
                layoutParams.height = h;
            }
            layoutParams.gravity = Gravity.NO_GRAVITY;
            float ax = (float) (anchor_x);
            float ay = (float) (anchor_y);
            float tx = (float) (this.w);
            float ty = (float) (this.h);
            if (ax / tx > 0.3 && ax / tx < 0.7) {
                layoutParams.gravity |= Gravity.CENTER_HORIZONTAL;
            } else if (ax / tx <= 0.3) {
                layoutParams.gravity |= Gravity.LEFT;
            } else if (ax / tx >= 0.7) {
                layoutParams.gravity |= Gravity.RIGHT;
            }
            if (ay / ty > 0.3 && ay / ty < 0.7) {
                layoutParams.gravity |= Gravity.CENTER_VERTICAL;
            } else if (ay / ty <= 0.3) {
                layoutParams.gravity |= Gravity.TOP;
            } else if (ay / ty >= 0.7) {
                layoutParams.gravity |= Gravity.BOTTOM;
            }
            mCasOsm.setLayoutParams(layoutParams);

            mCasOsm.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
            mCasOsm.setTypeface(Typeface.DEFAULT_BOLD);
            mCasOsm.setTextColor(Color.WHITE);

            mCasOsm.setText(msg);
            mCasOsm.setVisibility(View.GONE);
        }
    }

    public void showCasMessage(int displayMode) {
        if (mCasOsm != null) {
            mCasOsm.setVisibility(View.VISIBLE);
            mCasOsmDisplayMode = displayMode;
        }
    }

    public void clearCasView() {
        if (mCasOsm != null) {
            mCasOsm.setText("");
            mCasOsm.setVisibility(View.GONE);
            mCasOsmDisplayMode = 0;
        }
    }

    public int getCasOsmDisplayMode() {
        return mCasOsmDisplayMode;
    }

    public void showEWBSAlarmView(JSONObject EWBSData) {
        if (mEwbsAlarmOverlayView != null) {
            mEwbsAlarmOverlayView.showEWBSJsonMsg(EWBSData);
            mEwbsAlarmOverlayView.setVisibility(View.VISIBLE);
        }
    }

    public void hideEWBSAlarmView() {
        if (mEwbsAlarmOverlayView != null) {
            mEwbsAlarmOverlayView.hideEWBSAlarmView();
            mEwbsAlarmOverlayView.setVisibility(View.GONE);
        }
    }

    public boolean checkMhegKeyLimit(KeyEvent event) {
        if (DEBUG) Log.d(TAG, "checkMhegKeyLimit: event + " + event);

        if (lastMhegKey == null)
            return false;
        if (lastMhegKey.getKeyCode() != event.getKeyCode())
            return false;
        if (event.getEventTime() - lastMhegKey.getEventTime() > MHEG_KEY_INTERVAL)
            return false;
        return true;
    }

    //Need double check Key handle
    public boolean handleKeyDown(int keyCode, KeyEvent event, boolean mhegAppStarted) {
        int result;
        if (ciOverlayView != null && ciOverlayView.handleKeyDown(keyCode, event)) {
            mhegTookKey = false;
            result = 1;
        } else if (!(checkMhegKeyLimit(event)) && mhegAppStarted && mhegKeypress(keyCode)) {
            mhegTookKey = true;
            result = 2;
            lastMhegKey = event;
        } else if (mCasOsm != null && mCasOsm.getVisibility() == View.VISIBLE && ((mCasOsmDisplayMode & 0x1) == 0)) {
            clearCasView();
            result = 3;
        } else if (HbbTvOverlayView.getInstance(getContext()).handleKeyDown(keyCode, event)) {
            result = 4;
            mhegTookKey = false;
            Log.d(TAG, "hbbtv manager the handle key down result = " + result);
        } else {
            mhegTookKey = false;
            result = 0;
        }
        if (DEBUG) Log.d(TAG, "handleKeyDown: keyCode + " + keyCode + "|result = " + result);
        return result != 0;
    }

    public boolean handleKeyUp(int keyCode, KeyEvent event) {
        boolean result;
        if (ciOverlayView != null && ciOverlayView.handleKeyUp(keyCode, event) || mhegTookKey) {
            result = true;
        } else if (HbbTvOverlayView.getInstance(getContext()).handleKeyUp(keyCode, event)) {
            result = true;
            Log.d(TAG, "hbbtv manager the handle key up result = " + result);
        } else {
            result = false;
        }
        mhegTookKey = false;
        lastMhegKey = null;

        if (DEBUG) Log.d(TAG, "handleKeyUp: keyCode + " + keyCode + "|result = " + result);
        return result;
    }

    public void setOverlayTarget() {
        if (DEBUG) Log.d(TAG, "setOverlayTarget:");
        if (null != nativeOverlayView) {
            nativeOverlayView.setOverlayTarget(nativeOverlayView.mTarget);
        }
    }

    public void setOverlaySubtitleListener() {
        if (DEBUG) Log.d(TAG, "setOverlaySubtitleListener:");
        if (null != mSubServerView) {
            mSubServerView.setOverlaySubtitleListener(mSubServerView.mSubListener);
        }
    }

    public void clearSubtitle() {
        if (DEBUG) Log.d(TAG, "clearSubtitle:");
        if (null != mSubServerView) {
            mSubServerView.clearSubtitle();
        }
    }

    public void updateEasText(String text) {
        if (mEasOverlayView != null) {
            mEasOverlayView.updateEasText(text);
        }
    }

    private boolean mhegKeypress(int keyCode) {
        boolean used = false;
        if (isReferencePlusTv && keyCode == KeyEvent.KEYCODE_INFO) {
            return false;
        }
        try {
            JSONArray args = new JSONArray();
            args.put(keyCode);
            used = DtvkitGlueClient.getInstance().request("Mheg.notifyKeypress", args)
                    .getBoolean("data");
            Log.i(TAG, "Mheg keypress, used:" + used);
        } catch (Exception e) {
            Log.e(TAG, e.getMessage());
        }
        return used;
    }

    @NonNull
    @Override
    public String toString() {
        StringBuilder result = new StringBuilder();
        if (mSubServerView != null) {
            result.append(mSubServerView).append('\n');
        }
        if (nativeOverlayView != null) {
            result.append(nativeOverlayView).append('\n');
        }
        if (ciOverlayView != null) {
            result.append(ciOverlayView).append('\n');
        }
        if (mRelativeLayout != null) {
            result.append(mRelativeLayout).append('\n');
        }
        if (mCCSubView != null) {
            result.append(mCCSubView).append('\n');
        }
        if (mCasOsm != null) {
            result.append("CasOsm:").append(mCasOsm).append('\n');
        }
        if (mEwbsAlarmOverlayView != null) {
            result.append(mEwbsAlarmOverlayView).append('\n');
        }
        if (mEasOverlayView != null) {
            result.append(mEasOverlayView).append('\n');
        }
        /*if (mHbbTvFrameLayout != null) {
            result.append(mHbbTvFrameLayout).append('\n');
        }*/
        result.append(HbbTvOverlayView.getInstance(getContext())).append('\n');
        return result.toString();
    }

}
