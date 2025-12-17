package org.dtvkit.inputsource;

import android.app.Application;
import android.util.Log;
import com.droidlogic.dtvkit.inputsource.util.FeatureUtil;
import com.droidlogic.fragment.ParameterManager;
import org.droidlogic.dtvkit.DtvkitGlueClient;
import com.droidlogic.settings.PropSettingManager;
import com.amlogic.wrapper.JarWrapperFactory;
import org.droidlogic.dtvkit.DtvkitHelper;

public class DTvKitInputApp extends Application {
    private final String TAG = "DTvKitInputApp";
    private static String JAR_PATH = "/vendor/framework/com.amlogic.hbbtvclient.jar:" +
                                    "/vendor/framework/org.orbtv.dvbiclient.jar:" +
                                    "/vendor/framework/com.amlogic.hbbtv.opapp.jar:" +
                                    "/vendor/framework/org.orbtv.orblibrary.jar";

    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "onCreate");
        if (FeatureUtil.getFeatureSupportHbbTV() && DtvkitHelper.getDtvSystem() == DtvkitHelper.DTV_SYS_DVB) {
            JarWrapperFactory.getInstance().init(JAR_PATH, getApplicationContext());
        }
        new GlobalBroadcastManager(this).init();
        new GlobalSignalHandler(this).init();
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        Log.d(TAG, "onTrimMemory " + level);
    }
}
