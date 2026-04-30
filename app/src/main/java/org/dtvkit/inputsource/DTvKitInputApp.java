package org.dtvkit.inputsource;

import android.app.Application;
import android.content.pm.PackageManager;
import android.media.tv.tuner.Tuner;
import android.media.tv.TvInputService;
import android.os.UserHandle;
import android.util.Log;

import com.droidlogic.dtvkit.inputsource.DtvkitTvInput;
import com.droidlogic.dtvkit.inputsource.util.FeatureUtil;
import com.amlogic.wrapper.JarWrapperFactory;

import com.droidlogic.app.SystemControlManager;
import com.droidlogic.app.tv.DroidLogicTvUtils;
import org.droidlogic.dtvkit.DtvkitHelper;
import org.dtvkit.inputsource.utils.UserHandleDataSync;

import droidlogic.dtvkit.tuner.TunerAdapter;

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
        //if is kids mode, copy mw files to new user
        UserHandleDataSync.moveDtvDataForCurrentUser(getApplicationContext());
        if (FeatureUtil.getFeatureSupportHbbTV() && DtvkitHelper.getDtvSystem() == DtvkitHelper.DTV_SYS_DVB) {
            JarWrapperFactory.getInstance().init(JAR_PATH, getApplicationContext());
        }
        if (checkSelfPermission("android.permission.TUNER_RESOURCE_ACCESS")
                == PackageManager.PERMISSION_GRANTED) {
            if (DtvkitTvInput.gBackgroundTuner == null && FeatureUtil.getFeatureSupportTunerFramework()) {
                Tuner tuner = new Tuner(this, null, TvInputService.PRIORITY_HINT_USE_CASE_TYPE_BACKGROUND);
                DtvkitTvInput.gBackgroundTuner = new TunerAdapter(tuner, TunerAdapter.TUNER_TYPE_BACKGROUND);
            }
        }
        if (UserHandle.myUserId() == 0) {
            //TODO: kids mode must disable many channel related functions
            //we may need to handle case by case in signal handler
            new GlobalBroadcastManager(this).init();
            new GlobalSignalHandler(this).init();
        }
        SystemControlManager.getInstance().writeSysFs("/sys/class/input_filter/filter_mode", "0");
        DroidLogicTvUtils.resetSearchStatus(getApplicationContext());
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        Log.d(TAG, "onTrimMemory " + level);
    }
}
