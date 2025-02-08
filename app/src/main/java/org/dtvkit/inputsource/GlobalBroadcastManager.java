package org.dtvkit.inputsource;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.util.Log;

import androidx.annotation.NonNull;

import com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService;
import com.droidlogic.dtvkit.inputsource.CiPowerMonitor;
import com.droidlogic.dtvkit.inputsource.DataManager;
import com.droidlogic.dtvkit.inputsource.DtvkitBackGroundSearch;
import com.droidlogic.fragment.ParameterManager;
import com.droidlogic.settings.PropSettingManager;

import org.droidlogic.dtvkit.DtvkitGlueClient;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Date;
import java.util.concurrent.TimeUnit;

/* manager global broadcast along with app lifecycle */
public class GlobalBroadcastManager {
    private final String TAG = "GlobalBroadcastManager";
    private final Context mContext;
    private ParameterManager mParameterManager;
    private DataManager mDataManager;
    private AutomaticSearchingReceiver mAutomaticSearchingReceiver = null;

    public GlobalBroadcastManager(Context context) {
        mContext = context;
    }

    public void init() {
        mParameterManager = new ParameterManager(mContext, null);
        mDataManager = new DataManager(mContext);
        IntentFilter exportFilter = getExportedIntentFilter();
        mContext.registerReceiver(mExportedReceiver, exportFilter, Context.RECEIVER_EXPORTED);

        IntentFilter nonExportFilter = new IntentFilter();
        mAutomaticSearchingReceiver = new AutomaticSearchingReceiver();
        nonExportFilter.addAction(DtvkitBackGroundSearch.AUTOMATIC_SEARCHING_ACTION);
        mContext.registerReceiver(mAutomaticSearchingReceiver, nonExportFilter, Context.RECEIVER_EXPORTED);
        setDnsProp();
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

    private final BroadcastReceiver mExportedReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) {
                return;
            }
            String action = intent.getAction();
            switch (action) {
                case Intent.ACTION_SCREEN_OFF:
                    updateTKGSAlarmTime();
                    CiPowerMonitor.getInstance(context).onReceiveScreenOff();
                    break;
                case Intent.ACTION_SCREEN_ON:
                    if (mAutomaticSearchingReceiver != null) {
                        mAutomaticSearchingReceiver.onReceiveScreenOn();
                    }
                    CiPowerMonitor.getInstance(context).onReceiveScreenOn();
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
            int dvbSource = mParameterManager.getCurrentDvbSource();
            int recordingNum = recordingGetNumActiveRecordings();
            if (recordingNum > 0) {
                Log.i(TAG, "Recording in progress, give up channel search");
                return;
            }
            dtvkitBgSearch = new DtvkitBackGroundSearch(context, dvbSource, EpgSyncJobService.DTVKIT_INPUTID, mDataManager, mParameterManager);
            dtvkitBgSearch.handleAlarm(intent);
        }

        public void onReceiveScreenOn() {
            if (dtvkitBgSearch != null) {
                dtvkitBgSearch.handleScreenOn();
                dtvkitBgSearch = null;
            }
        }
    }

    private void setDnsProp() {
        Log.d(TAG, "setDnsProp network change action");
        LinkProperties defLinkProperties = null;
        ConnectivityManager connectivityManager = mContext.getSystemService(ConnectivityManager.class);
        Network defaultNetwork = connectivityManager.getActiveNetwork();
        if (defaultNetwork != null) {
            defLinkProperties = connectivityManager.getLinkProperties(defaultNetwork);
        }

        if (null != defLinkProperties) {
            Log.e(TAG, "setDnsProp dns size = " + defLinkProperties.getDnsServers().size());
            for (int i = 0; i < defLinkProperties.getDnsServers().size(); i++) {
                String dnsPropName = "vendor.tv.dtv.net.dns" + (i + 1);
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

    private void updateTKGSAlarmTime() {
        if (mParameterManager.getCurrentDvbSource()== ParameterManager.SIGNAL_QPSK
                && "TKGS".equals(mDataManager.getStringParameters(ParameterManager.DVBS_OPERATOR_MODE))) {
            Intent intent = new Intent(DtvkitBackGroundSearch.AUTOMATIC_SEARCHING_ACTION);
            intent.putExtra("tkgs_standby_search", true);
            AlarmManager alarmManager = mContext.getSystemService(AlarmManager.class);
            PendingIntent mAlarmIntent = PendingIntent.getBroadcast(mContext, 0, intent, PendingIntent.FLAG_IMMUTABLE);
            if (mAlarmIntent != null) {
                alarmManager.cancel(mAlarmIntent);
                long current = System.currentTimeMillis();
                long alarmTime = current + TimeUnit.MINUTES.toMillis(5);
                Log.d(TAG, "current =" + new Date(current) + "   alarmTime =" + new Date(alarmTime));
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarmTime, mAlarmIntent);
            }
        }
    }
}
