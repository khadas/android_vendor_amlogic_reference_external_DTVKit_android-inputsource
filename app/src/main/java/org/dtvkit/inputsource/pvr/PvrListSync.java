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
 *   Provides a mechanism for pvr list sync
 */
 package org.dtvkit.inputsource.pvr;

import android.content.ContentProviderOperation;
import android.content.Context;
import android.database.Cursor;
import android.media.tv.TvContract;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.util.Log;

import androidx.annotation.GuardedBy;

import com.droidlogic.dtvkit.companionlibrary.model.RecordedProgram;
import com.droidlogic.dtvkit.inputsource.DataManager;
import com.droidlogic.dtvkit.inputsource.DtvkitEpgSync;
import com.google.common.collect.Lists;

import org.droidlogic.dtvkit.DtvkitGlueClient;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class PvrListSync {
    private static final String TAG = "PvrListSync";
    private static final int MSG_GET_RECORDING = 1;
    private static final int MSG_SYNC_RECORDING = 2;
    private final Object mLock = new Object();
    private final Handler mHandler;
    private final Context mContext;
    private final Map<Integer, String> mDiskIds = new HashMap<>();
    @GuardedBy("mLock")
    private final List<RecordedProgram> mUpdatedRecordings = new ArrayList<>();
    private int MAX_COUNT = 100;
    private int startIdx = 0;

    public PvrListSync(Context context, Looper workerLooper) {
        mContext = context;
        mHandler = new Handler(workerLooper, (msg) -> {
            switch (msg.what) {
                case MSG_SYNC_RECORDING:
                    JSONArray batchList = (JSONArray) msg.obj;
                    List<RecordedProgram> currentBatch = updateNewRecordings(batchList);
                    synchronized (mLock) {
                        mUpdatedRecordings.addAll(currentBatch);
                    }
                    Log.d(TAG, "data size:" + batchList.length() + "/" + mUpdatedRecordings.size());
                    if (batchList.length() == MAX_COUNT) {
                        getListOfRecordingsAsync(msg.arg1 + batchList.length());
                    } else {
                        List<RecordedProgram> updatedRecordings = Lists.newArrayList(mUpdatedRecordings);
                        List<RecordedProgram> recordingsInDB = cacheDatabaseRecordings();
                        if (recordingsInDB != null) {
                            syncRecordingProgramsWith(recordingsInDB, updatedRecordings);
                        }
                        startIdx = 0;
                    }
                    break;
                case MSG_GET_RECORDING:
                    if (startIdx != 0 && msg.arg1 == 0) {
                        // update Batch is going, delay
                        Log.d(TAG, "update Batch is going, delay");
                        sendGetRecordingListMsg(0, 3000);
                        return true;
                    }
                    synchronized (mLock) {
                        mUpdatedRecordings.clear();
                    }
                    getListOfRecordingsAsync(0);
                    break;
                default:
                    break;
            }
            return true;
        });
        sendGetRecordingListMsg(0, 3000);
    }

    public void handleListChange(String signal, JSONObject data) {
        MAX_COUNT = com.droidlogic.dtvkit.inputsource.util.FeatureUtil.getDvrNumber();
        switch (signal) {
            // confluence pageId=659862872
            case "RecordingListReady":
                String event = data.optString("evt");
                int remove = "disk_rm".equals(event) ? 1 : 0;
                mHandler.removeCallbacksAndMessages(null);
                sendGetRecordingListMsg(remove, 1000);
                break;
            case "ListOfRecordings":
                sendHandleRecordingListMsg(data);
                break;
            default:
                break;
        }
    }

    private void getListOfRecordingsAsync(int start) {
        try {
            startIdx = start;
            JSONArray args = new JSONArray();
            args.put(start);
            args.put(MAX_COUNT);
            DtvkitGlueClient.getInstance()
                    .request("Recording.getListOfRecordingsAsync", args);
        } catch (Exception e) {
            Log.e(TAG, "recordingGetListOfRecordingsAsync error: " + e.getMessage());
            startIdx = 0;
        }
    }

    private void sendGetRecordingListMsg(int remove, int delayMillis) {
        if (mHandler != null) {
            mHandler.removeMessages(MSG_GET_RECORDING);
            mHandler.sendMessageDelayed(mHandler.obtainMessage(MSG_GET_RECORDING, remove, 0), delayMillis);
        }
    }

    private void sendHandleRecordingListMsg(JSONObject object) {
        JSONArray data = null;
        try {
            data = object.optJSONArray("result");
        } finally {
            if (data == null) {
                data = new JSONArray();
            }
        }
        if (mHandler != null) {
            mHandler.removeMessages(MSG_SYNC_RECORDING);
            Message msg = mHandler.obtainMessage(MSG_SYNC_RECORDING, startIdx, 0, data);
            mHandler.sendMessage(msg);
        }
    }


    private void syncRecordingProgramsWith(List<RecordedProgram> cachedRecordings, List<RecordedProgram> updatedRecordings) {
        Log.d(TAG, "syncRecording size:" + cachedRecordings.size() + " => " + updatedRecordings.size());
        List<RecordedProgram> update = new ArrayList<>();
        List<RecordedProgram> insert = new ArrayList<>();
        List<RecordedProgram> delete = new ArrayList<>();
        List<RecordedProgram> keep = new ArrayList<>();

        // improve usb plug&unplug case
        if (cachedRecordings.isEmpty() && updatedRecordings.isEmpty()) {
            return;
        } else if (cachedRecordings.isEmpty()) {
            insert.addAll(updatedRecordings);
            updateRecordingPrograms(update, insert, delete, keep);
            return;
        } else if (updatedRecordings.isEmpty()) {
            delete.addAll(cachedRecordings);
            updateRecordingPrograms(update, insert, delete, keep);
            return;
        }
        Iterator<RecordedProgram> iterator = updatedRecordings.iterator();
        while (iterator.hasNext()) {
            RecordedProgram rp = iterator.next();
            for (int i = 0; i < cachedRecordings.size(); i++) {
                if (cachedRecordings.get(i).equals(rp)) {
                    if (rp.getRecordingDurationMillis() == 0) {
                        List<String> isRecordingUris = new ArrayList<>();
                        JSONArray activeRecordings = recordingGetActiveRecordings(recordingGetStatus());
                        if (activeRecordings != null) {
                            for (int j = 0; j < activeRecordings.length(); j++) {
                                try {
                                    isRecordingUris.add(activeRecordings.getJSONObject(j).getString("uri"));
                                } catch (JSONException ignored) {
                                }
                            }
                        }
                        if (isRecordingUris.contains(rp.getRecordingDataUri())) {
                            keep.add(rp);
                        }
                    } else if (rp.getRecordingDurationMillis() != cachedRecordings.get(i).getRecordingDurationMillis()
                            || rp.getRecordingDataBytes() != cachedRecordings.get(i).getRecordingDataBytes()) {
                        update.add(new RecordedProgram.Builder(rp,
                                    cachedRecordings.get(i).getId(),
                                    cachedRecordings.get(i).getChannelId())
                                .build());
                    } else {
                        keep.add(rp);
                    }
                    iterator.remove();
                    cachedRecordings.remove(i);
                    break;
                }
            }
        }
        // updatedRecordings left over is to insert
        insert.addAll(updatedRecordings.stream().filter(
                rp -> rp.getRecordingDurationMillis() != 0).collect(Collectors.toList()));
        // cachedRecordings left over is to delete
        delete.addAll(cachedRecordings);
        updateRecordingPrograms(update, insert, delete, keep);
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
        if (!com.droidlogic.dtvkit.inputsource.util.FeatureUtil.isReferencePlusTv()) {
            for (RecordedProgram item : delete) {
                ops.add(ContentProviderOperation.newDelete(
                                TvContract.buildRecordedProgramUri(item.getId()))
                        .build());
            }
        }
        applyRecordingBatch(ops);
        Log.i(TAG, "syncRecording to tv.db done!");
    }

    private List<RecordedProgram> updateNewRecordings(JSONArray batchList) {
        List<RecordedProgram> updateList = new ArrayList<>();
        for (int i = 0; i < batchList.length(); i++) {
            JSONObject object = batchList.optJSONObject(i);
            int diskId = object.optInt(RecordedProgram.RECORD_DISK_ID, -1);
            if (!mDiskIds.containsKey(diskId)) {
                mDiskIds.put(diskId, recordingGetMountPathById(diskId));
            }
            RecordedProgram p = RecordedProgram.fromJson(object, diskId, mDiskIds.get(diskId),
                    DtvkitEpgSync.getCurrentTvInputId(), -1, false);
            if (p != null) {
                updateList.add(p);
            }
        }
        return updateList;
    }

    private List<RecordedProgram> cacheDatabaseRecordings() {
        List<RecordedProgram> recordingsInDB = new ArrayList<>();
        try (Cursor cursor = mContext.getContentResolver().query(TvContract.RecordedPrograms.CONTENT_URI,
                RecordedProgram.PROJECTION, null, null, null)) {
            while (null != cursor && cursor.moveToNext()) {
                recordingsInDB.add(RecordedProgram.fromCursor(cursor));
            }
        } catch (Exception e) {
            Log.e(TAG, "cacheDatabaseRecordings Failed = " + e.getMessage());
            return null;
        }
        return recordingsInDB;
    }

    private void applyRecordingBatch(ArrayList<ContentProviderOperation> ops) {
        int from = 0;
        int to = 0;
        int BATCH_MAX_NUMBER = 100;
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
        } catch (Exception ignored) {
        }
        return response;
    }

    private String recordingGetMountPathById(int disk_id) {
        String result = "";
        try {
            JSONArray args = new JSONArray();
            args.put(disk_id);
            JSONObject recordings = DtvkitGlueClient.getInstance()
                    .request("Recording.getDiskInfo", args).getJSONObject("data");
            result = recordings.getString("mount_path");
        } catch (Exception ignored) {
        }
        return result;
    }
}
