package org.dtvkit.inputsource;

import android.app.Application;
import android.util.Log;
import com.droidlogic.dtvkit.inputsource.util.FeatureUtil;
import com.droidlogic.fragment.ParameterManager;
import org.droidlogic.dtvkit.DtvkitGlueClient;
import com.droidlogic.settings.PropSettingManager;

public class DTvKitInputApp extends Application {
    private final String TAG = "DTvKitInputApp";
    private ParameterManager mParameterManager = null;

    protected final DtvkitGlueClient.SignalHandler mHandler = (signal, data) -> {
        //Log.d(TAG, "onSignal: " + signal + " : " + data);
        if (signal.equals("UTC_TIME_CHANGED")) {
            if (FeatureUtil.getFeatureSupportTunerFramework()) {
                Log.d(TAG, "UTC_TIME_CHANGED");
                if (mParameterManager == null)
                    mParameterManager = new ParameterManager(this, DtvkitGlueClient.getInstance());
                PropSettingManager.updateStreamTime(mParameterManager.getDTVRealTime(), mParameterManager.getBroadcastTime(),
                    mParameterManager.getDTVOffsetChangeTime(), mParameterManager.getDTVNextTimeZone());
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "onCreate");
        new GlobalBroadcastManager(this).init();
        DtvkitGlueClient.getInstance().registerSignalHandler(mHandler);
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        Log.d(TAG, "onTrimMemory " + level);
    }


}
