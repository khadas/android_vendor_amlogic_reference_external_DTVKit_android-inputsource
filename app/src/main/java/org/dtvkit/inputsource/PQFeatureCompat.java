package com.droidlogic.dtvkit.inputsource;

import android.content.Context;
import android.os.Build;

import com.droidlogic.app.DroidPqManager;
import com.droidlogic.app.SystemControlManager;


public class PQFeatureCompat {
    private static volatile PQFeatureCompat mInstance;
    private final Context mContext;

    public static PQFeatureCompat getInstance(Context context) {
        if (mInstance == null) {
            synchronized (PQFeatureCompat.class) {
                if (mInstance == null) {
                    mInstance = new PQFeatureCompat(context);
                }
            }
        }
        return mInstance;
    }

    public PQFeatureCompat(Context context) {
        mContext = context.getApplicationContext();
    }

    public int getDisplayMode(int inputtSrc) {
        int displayMode = -1;
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            displayMode = DroidPqManager.getInstance(mContext).getDisplayMode();
        } else {
            displayMode = SystemControlManager.getInstance().GetDisplayMode(inputtSrc);
        }
        return displayMode;
    }

    public void setDisplayMode(int inputtSrc, SystemControlManager.Display_Mode mode, int isSave) {
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            DroidPqManager.getInstance(mContext).setDisplayMode(DroidPqManager.display_mode.values()[mode.toInt()], isSave);
        } else {
            SystemControlManager.getInstance().SetDisplayMode(inputtSrc, mode, isSave);
        }
    }

    public void setDtvKitSourceEnable(boolean isEnable) {
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            DroidPqManager.getInstance(mContext).setDtvKitSourceEnable(isEnable);
        } else {
            SystemControlManager.getInstance().SetDtvKitSourceEnable(isEnable ? 1 : 0);
        }
    }

    public void setCurrentSourceInfo(SystemControlManager.SourceInput source, int sig_fmt, int trans_fmt) {
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            DroidPqManager manager = DroidPqManager.getInstance(mContext);
            DroidPqManager.source_input_params params = manager.new source_input_params();
            params.input_src = DroidPqManager.input_source.values()[source.toInt()];
            params.sig_fmt = DroidPqManager.signal_format.values()[sig_fmt];
            params.trans_fmt = DroidPqManager.trans_format.values()[trans_fmt];
            manager.setCurrentSourceInfo(params, 0/* hdr_infor_unused */);
        } else {
            SystemControlManager.getInstance().SetCurrentSourceInfo(source, sig_fmt, trans_fmt);
        }
    }
}