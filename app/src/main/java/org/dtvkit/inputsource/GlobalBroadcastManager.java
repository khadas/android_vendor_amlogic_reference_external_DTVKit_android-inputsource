package org.dtvkit.inputsource;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;

import com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService;
import com.droidlogic.dtvkit.inputsource.CiPowerMonitor;
import com.droidlogic.dtvkit.inputsource.DataManager;
import com.droidlogic.dtvkit.inputsource.DtvkitBackGroundSearch;
import com.droidlogic.dtvkit.inputsource.util.FeatureUtil;
import com.droidlogic.fragment.DvbsParameterManager;
import com.droidlogic.fragment.ParameterManager;
import com.droidlogic.settings.PropSettingManager;
import com.droidlogic.settings.SysSettingManager;

import org.droidlogic.dtvkit.DtvkitGlueClient;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Date;
import java.util.concurrent.TimeUnit;
import java.util.Locale;
import java.net.Inet4Address;
import java.net.InetAddress;
import android.net.InetAddresses;

/* manager global broadcast along with app lifecycle */
public class GlobalBroadcastManager {
    private final String TAG = "GlobalBroadcastManager";
    private final Context mContext;
    private ParameterManager mParameterManager;
    private DataManager mDataManager;
    private AutomaticSearchingReceiver mAutomaticSearchingReceiver = null;
    private int mCurSource = 0;

    public GlobalBroadcastManager(Context context) {
        mContext = context;
    }

    public void init() {
        mParameterManager = new ParameterManager(mContext, DtvkitGlueClient.getInstance());
        mDataManager = new DataManager(mContext);
        IntentFilter exportFilter = getExportedIntentFilter();
        mContext.registerReceiver(mExportedReceiver, exportFilter, Context.RECEIVER_EXPORTED);

        IntentFilter nonExportFilter = new IntentFilter();
        mAutomaticSearchingReceiver = new AutomaticSearchingReceiver();
        nonExportFilter.addAction(DtvkitBackGroundSearch.AUTOMATIC_SEARCHING_ACTION);
        mContext.registerReceiver(mAutomaticSearchingReceiver, nonExportFilter, Context.RECEIVER_EXPORTED);

        IntentFilter filter = new IntentFilter(Intent.ACTION_LOCALE_CHANGED);
        mContext.registerReceiver(mLocaleReceiver, filter);

        IntentFilter storage = new IntentFilter();
        storage.addAction(Intent.ACTION_MEDIA_MOUNTED);
        storage.addDataScheme(ContentResolver.SCHEME_FILE);
        mContext.registerReceiver(mStorageEventReceiver, storage);

        setDnsProp();
        updateTvSource();
    }

    @NonNull
    private static IntentFilter getExportedIntentFilter() {
        IntentFilter exportFilter = new IntentFilter();
        exportFilter.addAction(Intent.ACTION_LOCKED_BOOT_COMPLETED);
        exportFilter.addAction(Intent.ACTION_BOOT_COMPLETED);
        exportFilter.addAction(Intent.ACTION_SCREEN_ON);
        exportFilter.addAction(Intent.ACTION_SCREEN_OFF);
        exportFilter.addAction(ConnectivityManager.CONNECTIVITY_ACTION);
        return exportFilter;
    }

    private int updateTvSource() {
        if (mParameterManager != null) {
            mCurSource = mParameterManager.getCurrentDvbSource();
        }
        return mCurSource;
    }

    private final BroadcastReceiver mExportedReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) {
                return;
            }
            String action = intent.getAction();
            switch (action) {
                case Intent.ACTION_SCREEN_OFF:
                    updateTvSource();
                    updateAlarmTime();
                    if (mCurSource > 0 && mCurSource <= ParameterManager.SIGNAL_QAM) {
                        CiPowerMonitor.getInstance(context).onReceiveScreenOff();
                    }
                    break;
                case Intent.ACTION_SCREEN_ON:
                    if (mAutomaticSearchingReceiver != null) {
                        mAutomaticSearchingReceiver.onReceiveScreenOn();
                    }
                    updateTvSource();
                    if (mCurSource > 0 && mCurSource <= ParameterManager.SIGNAL_QAM) {
                        CiPowerMonitor.getInstance(context).onReceiveScreenOn();
                    }
                    break;
                case ConnectivityManager.CONNECTIVITY_ACTION:
                    setDnsProp();
                    break;
            }
        }
    };

    public class AutomaticSearchingReceiver extends BroadcastReceiver {
        private static final String TAG = "AutomaticSearchingReceiver";
        private DtvkitBackGroundSearch dtvkitBgSearch = null;
        @Override
        public void onReceive(Context context, Intent intent) {
            Log.d(TAG, "Automatic searching onReceive");
            if (intent == null) return;
            int dvbSource = updateTvSource();
            int recordingNum = recordingGetNumActiveRecordings();
            if (recordingNum > 0) {
                Log.i(TAG, "Recording in progress, give up channel search");
                return;
            }
            dtvkitBgSearch = new DtvkitBackGroundSearch(context, dvbSource, mParameterManager, mDataManager);
            dtvkitBgSearch.handleAlarm(intent);
        }

        public void onReceiveScreenOn() {
            if (dtvkitBgSearch != null) {
                dtvkitBgSearch.handleScreenOn();
                dtvkitBgSearch = null;
            }
        }
    }

    BroadcastReceiver mLocaleReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_LOCALE_CHANGED.equals(intent.getAction())) {
                String language = Locale.getDefault().getISO3Language();
                Log.d(TAG, "LocaleReceiver onReceive Language : " + language);
                dvbSetLocalLanguage(language);
            }
        }
    };

    protected final BroadcastReceiver mStorageEventReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) {
                return;
            }
            String action = intent.getAction();
            if (action.equals(Intent.ACTION_MEDIA_MOUNTED)) {
                String mountPath = intent.getData().getPath();
                Log.d(TAG, "mStorageEventReceiver mountPath = " + mountPath);
                if (FeatureUtil.getFeatureSupportNewTvApp() && SysSettingManager.isStoragePath(mountPath)) {
                    if (FeatureUtil.getFeatureSupportTunerFramework()) {
                        mountPath = mountPath + "/" + SysSettingManager.PVR_DEFAULT_FOLDER + "/";
                    } else {
                        mountPath = SysSettingManager.convertStoragePathToMediaPath(mountPath)
                                + "/" + SysSettingManager.PVR_DEFAULT_FOLDER;
                    }
                    recordingAddDiskPath(mountPath);
                    String pvrPath = mDataManager.getStringParameters(DataManager.KEY_PVR_RECORD_PATH);
                    if (TextUtils.isEmpty(pvrPath) || DataManager.PVR_DEFAULT_PATH.equals(pvrPath)) {
                        mDataManager.saveStringParameters(DataManager.KEY_PVR_RECORD_PATH, mountPath);
                        recordingSetDefaultDisk(mountPath);
                    }
                }
            } else {
                Log.d(TAG, "mStorageEventReceiver other action");
            }
        }
    };

    private void setDnsProp() {
        Log.d(TAG, "setDnsProp network change action");
        boolean found = false;
        LinkProperties defLinkProperties = null;
        ConnectivityManager connectivityManager = mContext.getSystemService(ConnectivityManager.class);
        Network defaultNetwork = connectivityManager.getActiveNetwork();
        if (defaultNetwork != null) {
            defLinkProperties = connectivityManager.getLinkProperties(defaultNetwork);
        }

        if (null != defLinkProperties) {
            Log.e(TAG, "setDnsProp dns size = " + defLinkProperties.getDnsServers().size());
            for (int i = 0; i < defLinkProperties.getDnsServers().size(); i++) {
                String dnsPropName = "";
                final InetAddress address = InetAddresses.parseNumericAddress(defLinkProperties.getDnsServers().get(i).getHostAddress());
                if (!found && address instanceof Inet4Address) {
                    dnsPropName = "vendor.tv.dtv.net.dns1";
                    found = true;
                } else {
                    if (!found && defLinkProperties.getDnsServers().size() > 1) {
                        dnsPropName = "vendor.tv.dtv.net.dns" + (i + 2);
                    } else {
                        dnsPropName = "vendor.tv.dtv.net.dns" + (i + 1);
                    }

                }
                Log.i(TAG, "setDnsProp, dnsPropName = " + dnsPropName + ", dns = "
                        + defLinkProperties.getDnsServers().get(i).getHostAddress());
                PropSettingManager.setProp(dnsPropName, defLinkProperties.getDnsServers().get(i).getHostAddress());
            }
        }
    }

    private int recordingGetNumActiveRecordings() {
        int numRecordings = 0;
        JSONArray activeRecordings = recordingGetActiveRecordings(recordingGetStatus());
        if (activeRecordings != null) {
            numRecordings = activeRecordings.length();
        }
        return numRecordings;
    }

    private JSONArray recordingGetActiveRecordings(JSONObject recordingStatus) {
        JSONArray activeRecordings = null;
        if (recordingStatus != null) {
            try {
                activeRecordings = recordingStatus.getJSONArray("activerecordings");
            } catch (JSONException e) {
                Log.e(TAG, e.getMessage());
            }
        }
        return activeRecordings;
    }

    private JSONObject recordingGetStatus() {
        JSONObject response = null;
        try {
            JSONArray args = new JSONArray();
            response = DtvkitGlueClient.getInstance()
                    .request("Recording.getStatus", args).getJSONObject("data");
        } catch (Exception e) {
            Log.e(TAG, e.getMessage());
        }
        return response;
    }

    private void updateAlarmTime() {
        boolean enable = false;
        long alarmTime = 0;

        int source = updateTvSource();
        if (FeatureUtil.isReferencePlusTv()) {
            boolean sEnable = mParameterManager.getBooleanParameters("dtv_automatic_update", true);
            if (source == ParameterManager.SIGNAL_COFDM || source == ParameterManager.SIGNAL_QAM) {
                enable = sEnable;
                alarmTime = 8000;
            }
        }
        String dvbsOpMode = mDataManager.getStringParameters(ParameterManager.DVBS_OPERATOR_MODE);
		if (source == ParameterManager.SIGNAL_QPSK && "TKGS".equals(dvbsOpMode)) {
            enable = true;
        }
        if (enable) {
            Intent intent = new Intent(DtvkitBackGroundSearch.AUTOMATIC_SEARCHING_ACTION);
            AlarmManager alarmManager = mContext.getSystemService(AlarmManager.class);
            PendingIntent mAlarmIntent = PendingIntent.getBroadcast(mContext, 0, intent, PendingIntent.FLAG_IMMUTABLE);
            if (mAlarmIntent != null) {
                alarmManager.cancel(mAlarmIntent);
                long current = System.currentTimeMillis();
                alarmTime = alarmTime == 0 ? current + TimeUnit.MINUTES.toMillis(5) : alarmTime;
                Log.d(TAG, "current =" + new Date(current) + "   alarmTime =" + new Date(alarmTime) + ", OpMode=" + dvbsOpMode);
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarmTime, mAlarmIntent);
            }
        }
    }

    private void dvbSetLocalLanguage(String language) {
        mParameterManager.dvbSetLocalLanguage(language);
        mParameterManager.setCIHostLanguageId(language);
    }

    private boolean recordingAddDiskPath(String diskPath) {
        try {
            Log.d(TAG, "addDiskPath: " + diskPath);
            JSONArray args = new JSONArray();
            args.put(diskPath);
            DtvkitGlueClient.getInstance().request("Recording.addDiskPath", args);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "recordingAddDiskPath = " + e.getMessage());
            return false;
        }
    }

    private boolean recordingSetDefaultDisk(String disk_path) {
        try {
            Log.d(TAG, "setDefaultDisk: " + disk_path);
            JSONArray args = new JSONArray();
            args.put(disk_path);
            DtvkitGlueClient.getInstance().request("Recording.setDefaultDisk", args);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "recordingSetDefaultDisk = " + e.getMessage());
            return false;
        }
    }
}
