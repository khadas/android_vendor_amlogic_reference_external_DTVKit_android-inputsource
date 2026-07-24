package org.dtvkit.inputsource;

import android.app.Application;
import android.content.pm.PackageManager;
import android.media.tv.tuner.Tuner;
import android.media.tv.TvInputService;
import android.os.UserHandle;
import android.os.Process;
import android.os.Trace;
import android.util.Log;

import com.droidlogic.dtvkit.inputsource.DtvkitTvInput;
import com.droidlogic.dtvkit.inputsource.util.FeatureUtil;
import com.amlogic.wrapper.JarWrapperFactory;
import com.amlogic.wrapper.HbbTvManagerWrapper;
import com.amlogic.wrapper.OpAppManagerWrapper;

import com.droidlogic.app.SystemControlManager;
import com.droidlogic.app.tv.DroidLogicTvUtils;
import org.droidlogic.dtvkit.DtvkitHelper;
import org.dtvkit.inputsource.cas.CasHelper;
import org.dtvkit.inputsource.utils.UserHandleDataSync;

import droidlogic.dtvkit.tuner.TunerAdapter;


public class DTvKitInputApp extends Application {
    private static final String TAG = "DTvKitInputApp";

    private static volatile HbbTvManagerWrapper sHbbTvManager = null;

    public static HbbTvManagerWrapper getHbbTvManager() {
        return sHbbTvManager;
    }

    public static void setHbbTvManager(HbbTvManagerWrapper wrapper) {
        sHbbTvManager = wrapper;
    }

    private static final String JAR_PATH = "/vendor/framework/com.amlogic.hbbtvclient.jar:" +
                                           "/vendor/framework/org.orbtv.dvbiclient.jar:" +
                                           "/vendor/framework/com.amlogic.hbbtv.opapp.jar:" +
                                           "/vendor/framework/org.orbtv.orblibrary.jar";


    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "onCreate: Launching Optimized Initialization");

        // Core Data Sync MUST happen synchronously before DroidLogicTvUtils is called
        UserHandleDataSync.moveDtvDataForCurrentUser(getApplicationContext());

        // 1. Thread for DTVKit Native Backend
        Thread dtvThread = new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_FOREGROUND);
            Trace.beginSection("DTvKit_native_Init");
            Log.i(TAG, "loading dtvkitGlueClient start");
            int dtvSystem = DtvkitHelper.getDtvSystem();
            Log.i(TAG, "loading dtvkitGlueClient end " + dtvSystem);

            CasHelper.getInstance().init(DTvKitInputApp.this);
            Log.i(TAG, "CasHelper initialized");

            Trace.endSection();
        });
        dtvThread.start();

        // 2. Thread for HbbTV Jars
        Thread jarThread = new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_FOREGROUND);
            Trace.beginSection("DTvKit_jar_Init");
            if (FeatureUtil.getFeatureSupportHbbTV()) {
                Log.i(TAG, "loading HbbTV Jars start");
                long jarInitStart = System.currentTimeMillis();
                JarWrapperFactory.getInstance().init(JAR_PATH, getApplicationContext());
                Log.i(TAG, "loading HbbTV Jars end, cost: " + (System.currentTimeMillis() - jarInitStart) + "ms");

                long startTime = System.currentTimeMillis();
                try {
                    Log.i(TAG, "preloading interactive managers start");
                    long opAppStart = System.currentTimeMillis();
                    OpAppManagerWrapper opAppManager = JarWrapperFactory.getInstance().getWrapper(OpAppManagerWrapper.class);
                    Log.i(TAG, "preloading OpAppManagerWrapper end, cost: " + (System.currentTimeMillis() - opAppStart) + "ms");
                    if (opAppManager != null) {
                        opAppManager.setUserAgentToJson("none", "none");
                    }
                    long hbbTvStart = System.currentTimeMillis();
                    sHbbTvManager = JarWrapperFactory.getInstance().getWrapper(HbbTvManagerWrapper.class);
                    Log.i(TAG, "preloading HbbTvManagerWrapper end, cost: " + (System.currentTimeMillis() - hbbTvStart) + "ms");
                    if (sHbbTvManager != null) {
                        Log.i(TAG, "preloaded HbbTvManagerWrapper successfully");
                    } else {
                        Log.e(TAG, "failed to preload HbbTvManagerWrapper");
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Exception during interactive managers preloading: " + e.getMessage());
                }
                Log.i(TAG, "preloading interactive managers end, cost: " + (System.currentTimeMillis() - startTime) + "ms");
            }
            Trace.endSection();
        });
        jarThread.start();

        // 3. Thread for Tuner HAL Binder IPC
        Thread tunerThread = new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_FOREGROUND);

            Trace.beginSection("DTvKit_tuner_Init");
            if (checkSelfPermission("android.permission.TUNER_RESOURCE_ACCESS") == PackageManager.PERMISSION_GRANTED) {
                if (DtvkitTvInput.gBackgroundTuner == null && FeatureUtil.getFeatureSupportTunerFramework()) {
                    Log.i(TAG, "loading Tuner HAL start");
                    Tuner tuner = new Tuner(DTvKitInputApp.this, null, TvInputService.PRIORITY_HINT_USE_CASE_TYPE_BACKGROUND);
                    DtvkitTvInput.gBackgroundTuner = new TunerAdapter(tuner, TunerAdapter.TUNER_TYPE_BACKGROUND);
                    Log.i(TAG, "loading Tuner HAL end");
                }
            }
            Trace.endSection();
        });
        tunerThread.start();

        if (UserHandle.myUserId() == 0) {
            new GlobalBroadcastManager(this).init();
            new GlobalSignalHandler(this).init();
        }
        SystemControlManager.getInstance().writeSysFs("/sys/class/input_filter/filter_mode", "0");
        DroidLogicTvUtils.resetSearchStatus(getApplicationContext());
        Log.i(TAG, "waiting for background init start");
        Trace.beginSection("DTvKit_mainWait_bg");
        // We join tunerThread and jarThread explicitly to guarantee that DtvkitTvInput
        // does not start until both the Binder IPC, DTVKit Native backend, and HbbTV managers are fully loaded.
        try {
            tunerThread.join();
        } catch (InterruptedException e) {
            Log.w(TAG, "Interrupted while waiting for background initialization");
        }
        try {
            jarThread.join();
        } catch (InterruptedException e) {
            Log.w(TAG, "Interrupted while waiting for background jar initialization");
        }
        Trace.endSection();

        Log.i(TAG, "onCreate done");
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        Log.d(TAG, "onTrimMemory " + level);
    }
}
