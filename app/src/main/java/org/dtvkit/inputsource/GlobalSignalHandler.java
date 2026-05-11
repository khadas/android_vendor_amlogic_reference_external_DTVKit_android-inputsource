/*
 * Copyright (C) 2025 Amlogic
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Description:
 *   Provides a centralized mechanism for global signal interception,
 *   processing, and response within the system.
 */
package org.dtvkit.inputsource;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.PowerManager;
import android.util.Log;

import com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService;
import com.droidlogic.dtvkit.companionlibrary.utils.TvContractUtils;
import com.droidlogic.dtvkit.inputsource.DtvkitEpgSync;
import com.droidlogic.dtvkit.inputsource.util.FeatureUtil;
import com.droidlogic.fragment.ParameterManager;
import com.droidlogic.settings.PropSettingManager;

import org.droidlogic.dtvkit.DtvkitGlueClient;
import org.dtvkit.inputsource.pvr.PvrListSync;
import org.json.JSONArray;
import org.json.JSONObject;

public class GlobalSignalHandler {
    private static final String TAG = GlobalSignalHandler.class.getSimpleName();
    private Context mContext;
    private ParameterManager mParameterManager = null;
    private HandlerThread mHandlerThread;
    private Handler mSignalThreadHandler;
    private PvrListSync mRecordingSync;
    private PowerManager.WakeLock mDTVKitWakeLock;

    public GlobalSignalHandler(Context context) {
        mContext = context;
    }

    public void init() {
        mHandlerThread = new HandlerThread("DtvkitInputWorker");
        mHandlerThread.start();
        initSignalThreadHandler();
        mRecordingSync = new PvrListSync(mContext, mHandlerThread.getLooper());
        DtvkitGlueClient.getInstance().registerSignalHandler(mHandler);
    }

    private static final int MSG_HANDLE_UTC_TIME_UPDATE = 103;

    private void initSignalThreadHandler() {
        mSignalThreadHandler = new Handler(mHandlerThread.getLooper(), (msg) -> {
            if (msg.what == MSG_HANDLE_UTC_TIME_UPDATE) {
                updateUtcTime();
            }
            return true;
        });
    }

    private final DtvkitGlueClient.SignalHandler mHandler = (signal, data) -> {
        switch (signal) {
            case "UTC_TIME_CHANGED":
                if (mSignalThreadHandler != null) {
                    mSignalThreadHandler.removeMessages(MSG_HANDLE_UTC_TIME_UPDATE);
                    mSignalThreadHandler.sendEmptyMessage(MSG_HANDLE_UTC_TIME_UPDATE);
                }
                break;
            case "acquireWakeLock":
                PowerManager pm = mContext.getSystemService(PowerManager.class);
                mDTVKitWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DTVKit_0");
                if (mDTVKitWakeLock != null) {
                    Log.d(TAG, "acquireWakeLock " + mDTVKitWakeLock);
                    mDTVKitWakeLock.acquire();
                }
                break;
            case "releaseWakeLock":
                if (mDTVKitWakeLock != null) {
                    Log.d(TAG, "releaseWakeLock " + mDTVKitWakeLock.isHeld());
                    if (mDTVKitWakeLock.isHeld()) {
                        mDTVKitWakeLock.release();
                    }
                    mDTVKitWakeLock = null;
                }
                break;
            case "setExactAlarm":
                long pendingTime = data.optLong("time"); // milliseconds
                AlarmManager alarm = mContext.getSystemService(AlarmManager.class);
                PendingIntent pendingIntent = buildPendingIntent();
                alarm.setExact(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + pendingTime, pendingIntent);
                break;
            case "DvbUpdatedChannel":
                Log.i(TAG, "DvbUpdatedChannel");
                checkAndUpdateLcn();
                int dvbSource = getCurrentDvbSource();
                EpgSyncJobService.setChannelTypeFilter(TvContractUtils.dvbSourceToChannelTypeString(dvbSource));
                Bundle parameters = new Bundle();
                parameters.putString(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_MODE,
                        EpgSyncJobService.BUNDLE_VALUE_SYNC_SEARCHED_MODE_MANUAL);
                /* freq=-1 for special stream trigger update when play */
                parameters.putInt(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_FREQUENCY, -1);
                Intent intent = new Intent(mContext, DtvkitEpgSync.class);
                intent.putExtra("inputId", DtvkitEpgSync.getCurrentTvInputId());
                intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_FROM, signal);
                intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_PARAMETERS, parameters);
                mContext.startService(intent);
                break;
            case "CiplusUpdateService":
                //update CiOpSearchRequest search result
                Log.i(TAG, "CiplusUpdateService");
                Bundle ciplusParameters = new Bundle();
                ciplusParameters.putString(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_SIGNAL_TYPE, "full");
                Intent ciplusIntent = new Intent(mContext, DtvkitEpgSync.class);
                ciplusIntent.putExtra("inputId", DtvkitEpgSync.getCurrentTvInputId());
                ciplusIntent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_FROM, signal);
                ciplusIntent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_PARAMETERS, ciplusParameters);
                mContext.startService(ciplusIntent);
                break;
            // confluence pageId=659862872
            case "RecordingListReady":
            case "ListOfRecordings":
                mRecordingSync.handleListChange(signal, data);
                break;
            case "CIPLUS_CARD_INSERT":
                PropSettingManager.setProp(PropSettingManager.CIPLUS_CARD_INSERTED_STATE, "insert");
                break;
            case "CIPLUS_CARD_REMOVE":
                PropSettingManager.setProp(PropSettingManager.CIPLUS_CARD_INSERTED_STATE, "remove");
                break;
            default:
                break;
        }
    };

    private void checkAndUpdateLcn() {
        Log.d(TAG, "checkAndUpdateLcn");
        if (mParameterManager == null) {
            mParameterManager = new ParameterManager(mContext, DtvkitGlueClient.getInstance());
        }
        JSONArray array = mParameterManager.getConflictLcn();
        if (mParameterManager.needConfirmLcnInformation(array)) {
            Log.d(TAG, "checkAndUpdateLcn elect all default lcn");
            //select default for all conflict items
            mParameterManager.dealRestLcnConflictAsDefault(array, 0);
        }
    }

    private void updateUtcTime() {
        if (FeatureUtil.getFeatureSupportTunerFramework()) {
            if (mParameterManager == null)
                mParameterManager = new ParameterManager(mContext, DtvkitGlueClient.getInstance());
            PropSettingManager.updateStreamTime(mParameterManager.getDTVRealTime(), mParameterManager.getBroadcastTime(),
                    mParameterManager.getDTVOffsetChangeTime(), mParameterManager.getDTVNextTimeZone());
        }
    }

    private PendingIntent buildPendingIntent() {
        Intent intent = new Intent("DTVKit_Alarm");
        intent.addFlags(0x01000000/*Intent.FLAG_RECEIVER_INCLUDE_BACKGROUND*/);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                mContext, 0, intent, PendingIntent.FLAG_IMMUTABLE);
        Log.d(TAG, "buildPendingIntent = " + pendingIntent);
        return pendingIntent;
    }

    private int getCurrentDvbSource() {
        int source = ParameterManager.SIGNAL_COFDM;
        try {
            JSONObject sourceReq = DtvkitGlueClient.getInstance().request("Dvb.GetDvbSource", new JSONArray());
            if (sourceReq != null) {
                source = sourceReq.optInt("data");
            }
        } catch (Exception ignored) {}
        return source;
    }
}
