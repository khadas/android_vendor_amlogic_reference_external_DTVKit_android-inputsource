/*
 * Copyright 2014 The Android Open Source Project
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
 */

package org.droidlogic.dtvkit;

import android.util.Log;
import android.os.Handler;
import android.os.HandlerThread;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Map;
import java.util.HashMap;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.droidlogic.dtvkit.DtvkitGlueClient.SectionFilterListener;
import org.droidlogic.dtvkit.DtvkitGlueClient.PidFilterListener;
import org.droidlogic.dtvkit.DtvkitGlueClient.PesFilterListener;

public class GingaWrapper implements SectionFilterListener, PidFilterListener, PesFilterListener {
    private static final String TAG = "GingaWrapper";
    private static final boolean DEBUG = Log.isLoggable(TAG, Log.DEBUG) | true;
    private static final int INVALID_VALUE = -1;
    private static final int INDEX_FOR_MAIN = 0;
    private static final int INVALID_AV_INDEX = 0xFFFF;
    private static final int AUDIO_TYPE = 0;
    private static final int VIDEO_TYPE = 1;

    private static GingaWrapper mSingleton = null;
    private DtvkitGlueClient mDtvkitGlueClient = null;
    private Map<Integer, SectionFilterCallback> mSectionMap = new HashMap<>();
    private TSFilterCallback mTsFilterCallback = null;
    private PESFilterCallback mPesFilterCallback = null;
    private Handler mSectionCallbackHandle = null;
    private int mMainVideoIndex = INVALID_AV_INDEX;
    private int mMainAudioIndex = INVALID_AV_INDEX;

    protected GingaWrapper() {
        mDtvkitGlueClient = DtvkitGlueClient.getInstance();
        mDtvkitGlueClient.enablePidListener(true);
        mDtvkitGlueClient.setPidFilterListener(this);
        mDtvkitGlueClient.setSectionFilterListener(this);
        mDtvkitGlueClient.setPesFilterListener(this);
        //section callback thread
        HandlerThread thread = new HandlerThread("SectionCallback");
        thread.start();
        mSectionCallbackHandle = new Handler(thread.getLooper());
    }

    public synchronized static GingaWrapper getInstance() {
        if (mSingleton == null) {
            mSingleton = new GingaWrapper();
        }
        return mSingleton;
    }

    // Start audio with specific PID
    public boolean startAltAudio(int pid) {
        if (DEBUG) Log.d(TAG, "startAltAudio pid = " + pid);
        boolean ret = false;
        int audioIndex = getAudioIndexByPid(pid);
        int privateStreamIndex = getPrivateStreamIndexByPid(pid);

        if (INVALID_AV_INDEX != audioIndex) {
            if (DEBUG) Log.d(TAG, "startAltAudio audioIndex = " + audioIndex);
            ret = selectAudioByIndex(audioIndex);
        }
        if (INVALID_AV_INDEX != privateStreamIndex) {
            setPrivateStream(AUDIO_TYPE, pid, privateStreamIndex);
        }
        return ret;
    }

    // Start video with specific PID
    public boolean startAltVideo(int pid) {
        if (DEBUG) Log.d(TAG, "startAltVideo pid = " + pid);
        boolean ret = false;
        int videoIndex = getVideoIndexByPid(pid);
        int privateStreamIndex = getPrivateStreamIndexByPid(pid);

        if (INVALID_AV_INDEX != videoIndex) {
            if (DEBUG) Log.d(TAG, "startAltVideo videoIndex = " + videoIndex);
            ret = selectVideoByIndex(videoIndex);
        }
        if (INVALID_AV_INDEX != privateStreamIndex) {
            setPrivateStream(VIDEO_TYPE, pid, privateStreamIndex);
        }
        return ret;
    }

    // Stop audio with specific PID
    public boolean stopSpecificAudioByPid(int pid) {
        if (DEBUG) Log.d(TAG, "stopSpecificAudioByPid pid = " + pid);
        boolean ret = false;
        int audioIndex = getAudioIndexByPid(pid);
        int privateStreamIndex = getPrivateStreamIndexByPid(pid);

        if (INVALID_AV_INDEX != audioIndex) {
            ret = selectAudioByIndex(INVALID_AV_INDEX);
        }
        if (INVALID_AV_INDEX != privateStreamIndex) {
            setPrivateStream(AUDIO_TYPE, pid, INVALID_AV_INDEX);
        }
        return ret;
    }

    // Stop main audio
    public boolean stopMainAudio() {
        if (DEBUG) Log.d(TAG, "stopMainAudio");
        boolean ret = false;
        int currentAudioIndex = getCurrentSelectAudioIndex();

        if (INVALID_AV_INDEX != currentAudioIndex) {
            ret = selectAudioByIndex(INVALID_AV_INDEX);
            mMainAudioIndex = currentAudioIndex;
            Log.d(TAG, "stopMainAudio mMainAudioIndex : " + mMainAudioIndex);
        }
        return ret;
    }

    // Stop video with specific PID
    public boolean stopSpecificVideoByPid(int pid) {
        if (DEBUG) Log.d(TAG, "stopSpecificVideoByPid pid = " + pid);
        boolean ret = false;
        int videoIndex = getVideoIndexByPid(pid);
        int privateStreamIndex = getPrivateStreamIndexByPid(pid);

        if (INVALID_AV_INDEX != videoIndex) {
            ret = selectVideoByIndex(INVALID_AV_INDEX);
        }
        if (INVALID_AV_INDEX != privateStreamIndex) {
            setPrivateStream(VIDEO_TYPE, pid, INVALID_AV_INDEX);
        }

        return ret;
    }

    // Stop main video
    public boolean stopMainVideo() {
        if (DEBUG) Log.d(TAG, "stopMainVideo");
        boolean ret = false;
        int currentVideoIndex = getCurrentSelectVideoIndex();

        if (INVALID_AV_INDEX != currentVideoIndex) {
            ret = selectVideoByIndex(INVALID_AV_INDEX);
            mMainVideoIndex = currentVideoIndex;
            Log.d(TAG, "stopMainVideo mMainVideoIndex : " + mMainVideoIndex);
        }
        return ret;
    }

    // Recover the main audio
    public boolean recoverMainAudio() {
        if (DEBUG) Log.d(TAG, "recoverMainAudio mMainAudioIndex : " + mMainAudioIndex);

        if (INVALID_AV_INDEX != mMainAudioIndex) {
            return selectAudioByIndex(mMainAudioIndex);
        }

        return false;
    }

    // Recover the main video
    public boolean recoverMainVideo() {
        if (DEBUG) Log.d(TAG, "recoverMainVideo mMainVideoIndex : " + mMainVideoIndex);

        if (INVALID_AV_INDEX != mMainVideoIndex) {
            return selectVideoByIndex(mMainVideoIndex);
        }

        return false;
    }

    // Set the bounds (left, top, width and height) of the main video
    public boolean setMainVideoBounds(int left, int top, int width, int height) {
        if (DEBUG) Log.d(TAG, "setMainVideoBounds left : " + left + " top : " + top +
            "width : " + width + "height : " + height);
        try {
            JSONArray args = new JSONArray();
            args.put(INDEX_FOR_MAIN);
            args.put(left);
            args.put(top);
            args.put(width);
            args.put(height);
            mDtvkitGlueClient.request("Player.setRectangle", args);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "playerSetRectangle = " + e.getMessage());
        }
        return false;
    }

    // Create and start a section filter. The expected return is the handle, or 0 for failure.
    public int createSectionFilter(int pid, int tableId, int timeoutMS, SectionFilterCallback filterNotify) {
        if (DEBUG) Log.d(TAG, "createSectionFilter pId : " + pid + " tableId : " + tableId +
            "timeoutMS : " + timeoutMS + "filterNotify : " + filterNotify);
        int sectionHandle = INVALID_VALUE;
        try {
            JSONArray args = new JSONArray();
            args.put(pid);
            args.put(tableId);
            sectionHandle = mDtvkitGlueClient.request("Filter.startFilter", args).getInt("data");
            //sectionHandle = pid;
        } catch (Exception e) {
            Log.e(TAG, "createSectionFilter = " + e.getMessage());
        }
        if (DEBUG) Log.d(TAG, "sectionHandle = " + sectionHandle);
        if ((INVALID_VALUE != sectionHandle) && (false == mSectionMap.containsKey(sectionHandle) && (null != filterNotify))) {
            mSectionMap.put(sectionHandle, filterNotify);
        } else {
            Log.d(TAG, "createSectionFilter open filter failed or sectionHandle failed ");
        }
        return sectionHandle;
    }

    // Stops and destroys the previously created section filter by handle
    public boolean destroySectionFilter(int handle) {
        if (DEBUG) Log.d(TAG, "destroySectionFilter handle = " + handle);
        boolean ret = false;
        if (mSectionMap.containsKey(handle)) {
            mSectionMap.remove(handle);
            try {
                JSONArray args = new JSONArray();
                args.put(handle);
                mDtvkitGlueClient.request("Filter.stopFilter", args);
                ret = true;
            } catch (Exception e) {
                Log.e(TAG, "destroySectionFilter = " + e.getMessage());
            }
        }
        return ret;
    }

    // Create and start a TS packet filter. The expected return is the handle, or 0 for failure.
    public int createTSFilter(int pid, TSFilterCallback filterNotify) {
        if (DEBUG) Log.d(TAG, "createTSFilter pid = " + pid + " TSFilterCallback : " + filterNotify);
        int tsHandle = INVALID_VALUE;
        if (startPidFilter(pid)) {
            tsHandle = pid;
            if (mTsFilterCallback != filterNotify) {
                mTsFilterCallback = filterNotify;
            }
        }
        if (DEBUG) Log.d(TAG, "tsHandle = " + tsHandle);
        return tsHandle;
    }

    // Stops and destroys the previously created TS packet filter by handle
    public boolean destroyTSFilter(int handle) {
        if (DEBUG) Log.d(TAG, "destroyTSFilter handle = " + handle);
        boolean ret = stopPidFilter(handle);
        return ret;
    }

    // Create and start a PES filter. The expected return is the handle, or 0 for failure.
    public int createPESFilter(int pid, PESFilterCallback filterNotify) {
        if (DEBUG) Log.d(TAG, "createPESFilter pid = " + pid + " filterNotify :" + filterNotify);
        int pesHandle = INVALID_VALUE;;
        if (startPidFilter(pid)) {
            pesHandle = mDtvkitGlueClient.createPESFilter(pid);
            if (mPesFilterCallback != filterNotify) {
                mPesFilterCallback = filterNotify;
            }
        }
        if (DEBUG) Log.d(TAG, "pesHandle = " + pesHandle);
        return pesHandle;
    }

    // Stops and destroys the previously created PES filter by handle
    public boolean destroyPESFilter(int handle) {
        if (DEBUG) Log.d(TAG, "destroyPESFilter handle = " + handle);
        stopPidFilter(handle);
        return mDtvkitGlueClient.destroyPESFilter(handle);
    }

    //Section Filter Callback
    @Override
    public void onSectionFilterData(int handle, byte[] data) {
        if (DEBUG) Log.d(TAG, "onSectionFilterData handle = " + handle);
        //dumpByte(data);
        if (null != mSectionCallbackHandle) {
            mSectionCallbackHandle.post(()->{
                if (mSectionMap.containsKey(handle)) {
                    SectionFilterCallback callback = (SectionFilterCallback)mSectionMap.get(handle);
                    callback.newData(data);
                }
            });
        }
    }

    //TS Filter Callback
    @Override
    public void onPidFilterData(ByteBuffer data) {
        if (null != mTsFilterCallback) {
            Log.d(TAG, "onPidFilterData data : " + data);
            //data.flip();
            byte[] tsBytes = new byte[DtvkitGlueClient.DIRECT_BUFFER_SIZE];
            Log.d(TAG, "data remaining : " + data.remaining());
            try {
                data.get(tsBytes);
                mTsFilterCallback.newData(tsBytes);
/*
                if (null != tsBytes) {
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < 188; i ++) {
                         sb.append(String.format(" %02x", tsBytes[i]));
                    }
                    Log.d(TAG, "dump : " + sb.toString());
                }
*/
            } catch (Exception e) {
                Log.d(TAG, "onPidFilterData error : " + e.getMessage());
            }
        }
    }

    @Override
    public void onPesFilterData(byte[] data, int pid) {
        if (null != mPesFilterCallback) {
            mPesFilterCallback.newData(data, pid);
        }
    }

    private boolean selectVideoByIndex(int videoIndex) {
        boolean ret = true;
        try {
            JSONArray args = new JSONArray();
            args.put(INDEX_FOR_MAIN);
            args.put(videoIndex);
            mDtvkitGlueClient.request("Player.setVideoStream", args);
        } catch (Exception e) {
            Log.e(TAG, "selectVideoByIndex = " + e.getMessage());
            ret = false;
        }
        return ret;
    }

    private int getVideoIndexByPid(int pid) {
        int videoIndex = INVALID_AV_INDEX;
        try {
            JSONArray args = new JSONArray();
            args.put(INDEX_FOR_MAIN);
            JSONArray videoStreams = mDtvkitGlueClient.request("Player.getListOfVideoStreams", args).getJSONArray("data");
            for (int i = 0; i < videoStreams.length(); i++) {
                JSONObject videoStream = videoStreams.getJSONObject(i);
                if (pid == videoStream.getInt("pid")) {
                    videoIndex = videoStream.getInt("index");
                    if (DEBUG) Log.d(TAG, "getVideoIndexByPid videoIndex = " + videoIndex);
                    break;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "getVideoIndexByPid Exception = " + e.getMessage());
        }
        return videoIndex;
    }

    private int getCurrentSelectVideoIndex() {
        int videoIndex = INVALID_AV_INDEX;
        try {
            JSONArray args = new JSONArray();
            args.put(INDEX_FOR_MAIN);
            JSONArray videoStreams = mDtvkitGlueClient.request("Player.getListOfVideoStreams", args).getJSONArray("data");
            for (int i = 0; i < videoStreams.length(); i++) {
                JSONObject videoStream = videoStreams.getJSONObject(i);
                if (videoStream.optBoolean("selected")) {
                    videoIndex = videoStream.getInt("index");
                    if (DEBUG) Log.d(TAG, "getCurrentSelectVideo videoIndex = " + videoIndex);
                    break;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "getVideoIndexByPid Exception = " + e.getMessage());
        }
        return videoIndex;
    }

    private boolean selectAudioByIndex(int audioIndex) {
        boolean ret = true;
        try {
            JSONArray args = new JSONArray();
            args.put(INDEX_FOR_MAIN);
            args.put(audioIndex);
            mDtvkitGlueClient.request("Player.setAudioStream", args);
        } catch (Exception e) {
            Log.e(TAG, "selectAudioByIndex = " + e.getMessage());
            ret = false;
        }
        return ret;
    }

    private int getAudioIndexByPid(int pid) {
        int audioIndex = INVALID_AV_INDEX;
        try {
            JSONArray args = new JSONArray();
            args.put(INDEX_FOR_MAIN);
            JSONArray audioStreams = mDtvkitGlueClient.request("Player.getListOfAudioStreams", args).getJSONArray("data");
            for (int i = 0; i < audioStreams.length(); i++) {
                JSONObject audioStream = audioStreams.getJSONObject(i);
                if (pid == audioStream.getInt("pid")) {
                    audioIndex = audioStream.getInt("index");
                    if (DEBUG) Log.d(TAG, "getAudioIndexByPid audioIndex = " + audioIndex);
                    break;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "getAudioIndexByPid Exception = " + e.getMessage());
        }
        return audioIndex;
    }

    private int getCurrentSelectAudioIndex() {
        int audioIndex = INVALID_AV_INDEX;
        try {
            JSONArray args = new JSONArray();
            args.put(INDEX_FOR_MAIN);
            JSONArray audioStreams = mDtvkitGlueClient.request("Player.getListOfAudioStreams", args).getJSONArray("data");
            for (int i = 0; i < audioStreams.length(); i++) {
                JSONObject audioStream = audioStreams.getJSONObject(i);
                if (audioStream.optBoolean("selected")) {
                    audioIndex = audioStream.getInt("index");
                    if (DEBUG) Log.d(TAG, "getAudioIndexByPid audioIndex = " + audioIndex);
                    break;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "getAudioIndexByPid Exception = " + e.getMessage());
        }
        return audioIndex;
    }

    private void setPrivateStream(int type, int pid, int index) {
        if (DEBUG) Log.d(TAG, "setPrivateStream type = " + type + " pid = " + pid + " index = " + index);
        try {
            JSONArray args = new JSONArray();
            args.put(INDEX_FOR_MAIN);
            args.put(index);
            if (INVALID_AV_INDEX != index) {
                args.put(type);
                args.put(pid);
            }
            mDtvkitGlueClient.request("Player.setPrivateStream", args);
        } catch (Exception e) {
            Log.e(TAG, "setPrivateStream Exception = " + e.getMessage());
        }
    }

    private int getPrivateStreamIndexByPid(int pid) {
        int privateStreamIndex = INVALID_AV_INDEX;
        try {
            JSONArray args = new JSONArray();
            args.put(INDEX_FOR_MAIN);
            JSONArray privateStreams = mDtvkitGlueClient.request("Player.getListOfPrivateStreams", args).getJSONArray("data");
            for (int i = 0; i < privateStreams.length(); i++) {
                JSONObject privateStream = privateStreams.getJSONObject(i);
                if (pid == privateStream.getInt("pid")) {
                    privateStreamIndex = privateStream.getInt("index");
                    if (DEBUG) Log.d(TAG, "getPrivateStreamIndexByPid privateStreamIndex = " + privateStreamIndex);
                    break;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "getPrivateStreamIndexByPid Exception = " + e.getMessage());
        }
        return privateStreamIndex;
    }

    private boolean startPidFilter(int pid) {
        boolean ret = false;
        try {
            JSONArray args = new JSONArray();
            args.put(pid);
            ret = mDtvkitGlueClient.request("Filter.startTSFilter", args).getBoolean("data");
        } catch (Exception e) {
            Log.e(TAG, "startPidFilter error = " + e.getMessage());
        }
        return ret;
    }

    private boolean stopPidFilter(int pid) {
        boolean ret = false;
        try {
            JSONArray args = new JSONArray();
            args.put(pid);
            ret = mDtvkitGlueClient.request("Filter.stopTSFilter", args).getBoolean("data");
        } catch (Exception e) {
            Log.e(TAG, "stopPidFilter error = " + e.getMessage());
        }
        return ret;
    }

    private void dumpByte(byte[] buffer) {
        if (null != buffer) {
            int size = buffer.length;
            Log.d(TAG, "dumpByte size : " + size);
            StringBuilder sb = new StringBuilder();
            for (int i = 0 ; i < size; i++) {
                sb.append(String.format(" %02x", buffer[i]));
            }
            Log.d(TAG, "dump : " + sb.toString());
        }
    }

    public interface SectionFilterCallback {
        // Called when there is data to receive
        int newData(byte[] bArr);

        // Called when timeout is reached
        void timeout();
    }

    public interface TSFilterCallback {
        int newData(byte[] bArr);
    }

    public interface PESFilterCallback {
        int newData(byte[] bArr, int pid);
    }
}
