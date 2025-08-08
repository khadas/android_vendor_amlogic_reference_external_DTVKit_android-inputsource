package org.dtvkit.inputsource;

import android.app.Application;
import android.util.Log;
import com.droidlogic.dtvkit.inputsource.util.FeatureUtil;
import com.droidlogic.fragment.ParameterManager;
import org.droidlogic.dtvkit.DtvkitGlueClient;
import com.droidlogic.settings.PropSettingManager;

public class DTvKitInputApp extends Application {
    private final String TAG = "DTvKitInputApp";

    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "onCreate");
        new GlobalBroadcastManager(this).init();
        new GlobalSignalHandler(this).init();
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        Log.d(TAG, "onTrimMemory " + level);
    }
}
