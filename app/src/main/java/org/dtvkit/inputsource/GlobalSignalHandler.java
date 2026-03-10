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
import android.content.ContentProviderOperation;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.media.tv.TvContract;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.Message;
import android.os.PowerManager;
import android.text.TextUtils;
import android.util.Log;

import com.droidlogic.app.SystemControlManager;
import com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService;
import com.droidlogic.dtvkit.companionlibrary.model.InternalProviderData;
import com.droidlogic.dtvkit.companionlibrary.model.RecordedProgram;
import com.droidlogic.dtvkit.inputsource.DataManager;
import com.droidlogic.dtvkit.inputsource.DtvkitEpgSync;
import com.droidlogic.dtvkit.inputsource.util.FeatureUtil;
import com.droidlogic.fragment.ParameterManager;
import com.droidlogic.settings.PropSettingManager;
import com.google.common.collect.Lists;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.List;

import org.droidlogic.dtvkit.DtvkitGlueClient;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class GlobalSignalHandler {
    private static final String TAG = GlobalSignalHandler.class.getSimpleName();
    private static final String DTVKIT_INPUT_ID = "com.droidlogic.dtvkit.inputsource/.DtvkitTvInput/HW19";
    private Context mContext;
    private ParameterManager mParameterManager = null;
    private HandlerThread mHandlerThread;
    private Handler mSignalThreadHandler;
    private DataManager mDataManager;
    private PowerManager.WakeLock mDTVKitWakeLock;

    public GlobalSignalHandler(Context context) {
        mContext = context;
    }

    public void init() {
        mHandlerThread = new HandlerThread("DtvkitInputWorker");
        mHandlerThread.start();
        initSignalThreadHandler();
        DtvkitGlueClient.getInstance().registerSignalHandler(mHandler);
    }

    private static final int MSG_UPDATE_RECORDING_FROM_DTVKIT = 101;
    private static final int MSG_HANDLE_RECORDING_FROM_DTVKIT = 102;
    private static final int MSG_HANDLE_UTC_TIME_UPDATE = 103;
    protected static final int MSG_HANDLE_RECORDING_PROGRAM_DELAY = 200;
    protected static final int MSG_UPDATE_RECORDING_PROGRAM_DELAY = 500;

    private void initSignalThreadHandler() {
        mSignalThreadHandler = new Handler(mHandlerThread.getLooper(), (msg) -> {
            long startSystemMills = System.currentTimeMillis();
            switch (msg.what) {
                case MSG_HANDLE_RECORDING_FROM_DTVKIT:
                    syncRecordingProgramsWith((JSONArray) msg.obj);
                    break;
                case MSG_UPDATE_RECORDING_FROM_DTVKIT:
                    recordingGetListOfRecordingsAsync(String.valueOf(msg.obj));
                    break;
                case MSG_HANDLE_UTC_TIME_UPDATE:
                    updateUtcTime();
                    break;
                default:
                    break;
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
            case "ListOfRecordings":
                Log.i(TAG, "Recording onSignal: " + signal);
                sendHandleRecordingListMsg(data);
                break;
            case "RecordingsDiskConnected":
            case "RecordingsDiskRm":
                sendGetRecordingListMsg(signal);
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

    private void sendHandleRecordingListMsg(JSONObject object) {
        JSONArray data = null;
        try {
            data = object.optJSONArray("result");
        } catch (Exception e) {
            Log.w(TAG, e.getMessage());
        } finally {
            if (data == null) {
                data = new JSONArray();
            }
        }
        if (mSignalThreadHandler != null) {
            mSignalThreadHandler.removeMessages(MSG_HANDLE_RECORDING_FROM_DTVKIT);
            Message msg = mSignalThreadHandler.obtainMessage(MSG_HANDLE_RECORDING_FROM_DTVKIT, 0, 0, data);
            mSignalThreadHandler.sendMessageDelayed(msg, MSG_HANDLE_RECORDING_PROGRAM_DELAY);
        }
    }

    private void sendGetRecordingListMsg(String fromWho) {
        if (mSignalThreadHandler != null) {
            mSignalThreadHandler.removeMessages(MSG_UPDATE_RECORDING_FROM_DTVKIT);
            Message msg = mSignalThreadHandler.obtainMessage(MSG_UPDATE_RECORDING_FROM_DTVKIT, 0, 0, fromWho);
            mSignalThreadHandler.sendMessageDelayed(msg, MSG_UPDATE_RECORDING_PROGRAM_DELAY);
        }
    }

    private void syncRecordingProgramsWith(JSONArray recordings) {
        List<RecordedProgram> recordingsInDB = new ArrayList<>();
        if (recordings == null) {
            return;
        }
        if (mDataManager == null) {
            mDataManager = new DataManager(mContext);
        }
        String pvrPath = mDataManager.getStringParameters(DataManager.KEY_PVR_RECORD_PATH);
        try (Cursor cursor = mContext.getContentResolver().query(TvContract.RecordedPrograms.CONTENT_URI,
                RecordedProgram.PROJECTION, null, null, null)) {
            while (null != cursor && cursor.moveToNext()) {
                recordingsInDB.add(RecordedProgram.fromCursor(cursor));
            }
        } catch (Exception e) {
            Log.e(TAG, "query Failed = " + e.getMessage());
        }
        Log.d(TAG, "syncRecording new size:" + recordings.length());
        Log.d(TAG, "syncRecording old size:" + recordingsInDB.size());
        Iterator<RecordedProgram> iterator = recordingsInDB.iterator();
        List<RecordedProgram> update = new ArrayList<>();
        List<RecordedProgram> keep = new ArrayList<>();
        Map<Integer, String> disk_ids = new HashMap<>();
        while (iterator.hasNext()) {
            RecordedProgram rp = iterator.next();
            for (int i = 0; i < recordings.length(); i++) {
                JSONObject obj = recordings.optJSONObject(i);
                if (obj == null) {
                    continue;
                }
                int diskId = obj.optInt(RecordedProgram.RECORD_DISK_ID, -1);
                if (!disk_ids.containsKey(diskId)) {
                    disk_ids.put(diskId, recordingGetMountPathById(diskId));
                }
                // fallback
                if (diskId < 0) {
                    disk_ids.put(diskId, pvrPath);
                }
                if (rp.getRecordingDataUri().equals(obj.optString("uri"))) {
                    if (obj.optLong("length") == 0) {
                        JSONArray activeRecordings = recordingGetActiveRecordings(recordingGetStatus());
                        boolean isActiveRecording = false;
                        if (activeRecordings != null) {
                            for (int j = 0; j < activeRecordings.length(); j++) {
                                try {
                                    if (TextUtils.equals(rp.getRecordingDataUri(), activeRecordings.getJSONObject(j).getString("uri"))) {
                                        isActiveRecording = true;
                                        break;
                                    }
                                } catch (JSONException e) {
                                    Log.e(TAG, e.getMessage());
                                }
                            }
                        }
                        if (!isActiveRecording) {
                            continue;
                        }
                        keep.add(rp);
                    } else if (rp.getRecordingDurationMillis() != obj.optLong("length") * 1000
                            || rp.getRecordingDataBytes() != obj.optLong("size")) {
                        InternalProviderData provider = rp.getInternalProviderData();
                        boolean isLocked = provider != null && provider.getInt("isLocked") == 1;
                        update.add(RecordedProgram.fromJson(obj, diskId,
                                disk_ids.get(diskId), rp.getInputId(), rp.getId(), isLocked));
                    } else {
                        keep.add(rp);
                    }
                    iterator.remove();
                    recordings.remove(i);
                    break;
                }
            }
        }
        List<RecordedProgram> insert = new ArrayList<>();
        for (int i = 0; i < recordings.length(); i++) {
            JSONObject object = recordings.optJSONObject(i);
            if (object == null) {
                continue;
            }
            int diskId = object.optInt(RecordedProgram.RECORD_DISK_ID, -1);
            if (!disk_ids.containsKey(diskId)) {
                disk_ids.put(diskId, recordingGetMountPathById(diskId));
            }
            // fallback
            if (diskId < 0) {
                disk_ids.put(diskId, pvrPath);
            }
            RecordedProgram p = RecordedProgram.fromJson(object, diskId, disk_ids.get(diskId), DtvkitEpgSync.getCurrentTvInputId(), -1, false);
            if (p != null) {
                insert.add(p);
            }
        }
        Log.i(TAG, "syncRecording disk_ids:" + disk_ids);
        updateRecordingPrograms(update, insert, recordingsInDB, keep);
    }

    private void updateRecordingPrograms(List<RecordedProgram> update,
                                         List<RecordedProgram> insert,
                                         List<RecordedProgram> delete,
                                         List<RecordedProgram> keep) {
        Log.i(TAG, "syncRecording updateRecordingPrograms"
                + ", update size:" + update.size()
                + ", insert size:" + insert.size()
                + ", delete size:" + delete.size()
                + ", keep size:" + keep.size());

        ArrayList<ContentProviderOperation> ops = new ArrayList<>();
        if (SystemControlManager.getInstance().getPropertyInt("ro.vendor.platform.is.gtv_tv_ref", 0) != 1) {
            for (RecordedProgram item : delete) {
                ops.add(ContentProviderOperation.newDelete(
                                TvContract.buildRecordedProgramUri(item.getId()))
                        .build());
            }
        }
        for (RecordedProgram item : update) {
            ops.add(ContentProviderOperation.newUpdate(
                            TvContract.buildRecordedProgramUri(item.getId()))
                    .withValues(item.toUpdateContentValues())
                    .build());
        }
        for (RecordedProgram item : insert) {
            ops.add(ContentProviderOperation.newInsert(
                            TvContract.RecordedPrograms.CONTENT_URI)
                    .withValues(item.toContentValues())
                    .build());
        }
        applyRecordingBatch(ops);
        if (delete.size() <= 20 && !delete.isEmpty()) {
            Log.i(TAG, "syncRecording delete:" + delete);
        }
        if (!update.isEmpty()) {
            Log.i(TAG, "syncRecording update:" + update);
        }
        if (insert.size() <= 20 && !insert.isEmpty()) {
            Log.i(TAG, "syncRecording insert:" + insert);
        }
        Log.i(TAG, "syncRecording to tv.db done!");
    }

    private void applyRecordingBatch(ArrayList<ContentProviderOperation> ops) {
        int from = 0;
        int to = 0;
        int BATCH_MAX_NUMBER = 60;
        try {
            while (to < ops.size()) {
                from = to;
                to += BATCH_MAX_NUMBER;
                if (to > ops.size()) {
                    to = ops.size();
                }
                ArrayList<ContentProviderOperation> sub = Lists.newArrayList(ops.subList(from, to));
                mContext.getContentResolver().applyBatch(TvContract.AUTHORITY, sub);
            }
        } catch (Exception e) {
            Log.e(TAG, "syncRecording DB update [" + from + ", " + to + ") failed:" + e.getCause());
        }
    }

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

    private void recordingGetListOfRecordingsAsync(String fromWho) {
        try {
            Log.d(TAG, "recordingGetListOfRecordingsAsync from " + fromWho);
            JSONArray args = new JSONArray();
            DtvkitGlueClient.getInstance().request("Recording.getListOfRecordingsAsync", args);
        } catch (Exception e) {
            Log.e(TAG, e.getMessage());
        }
    }

    private String recordingGetMountPathById(int disk_id) {
        String result = "";
        try {
            JSONArray args = new JSONArray();
            args.put(disk_id);
            JSONObject recordings = DtvkitGlueClient.getInstance()
                    .request("Recording.getDiskInfo", args).getJSONObject("data");
            result = recordings.getString("mount_path");
        } catch (Exception e) {
            Log.e(TAG, e.getMessage());
        }
        return result;
    }
}