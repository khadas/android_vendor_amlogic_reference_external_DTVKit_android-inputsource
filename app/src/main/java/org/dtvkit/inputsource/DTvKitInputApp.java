package org.dtvkit.inputsource;

import android.app.Application;
import android.util.Log;

public class DTvKitInputApp extends Application {
    private final String TAG = "DTvKitInputApp";
    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "onCreate");
        new GlobalBroadcastManager(this).init();
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        Log.d(TAG, "onTrimMemory " + level);
    }
}
