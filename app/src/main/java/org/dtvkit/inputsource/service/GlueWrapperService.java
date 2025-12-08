package com.droidlogic.dtvkit.inputsource.service;

import static org.droidlogic.dtvkit.DtvkitGlueClient.INDEX_FOR_MAIN;
import static org.droidlogic.dtvkit.DtvkitGlueClient.INDEX_FOR_PIP;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.ContentProviderOperation;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.media.tv.TvContract;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.RemoteCallbackList;
import android.os.RemoteException;
import android.preference.PreferenceManager;
import android.support.v4.content.LocalBroadcastManager;
import android.text.TextUtils;
import android.util.Log;

import com.amlogic.wrapper.HbbTvUISettingWrapper;
import com.amlogic.wrapper.JarWrapperFactory;
import com.droidlogic.app.DataProviderManager;
import com.droidlogic.app.SystemControlManager;
import com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService;
import com.droidlogic.dtvkit.companionlibrary.model.Channel;
import com.droidlogic.dtvkit.companionlibrary.model.InternalProviderData;
import com.droidlogic.dtvkit.companionlibrary.model.Program;
import com.droidlogic.dtvkit.companionlibrary.utils.TvContractUtils;
import com.droidlogic.dtvkit.inputsource.DtvkitEpgSync;
import com.droidlogic.dtvkit.inputsource.util.FeatureUtil;
import com.droidlogic.fragment.ParameterManager;
import com.droidlogic.settings.SysSettingManager;
import com.droidlogic.settings.PropSettingManager;

import org.droidlogic.dtvkit.DtvkitGlueClient;
import org.droidlogic.dtvkit.DtvkitHelper;
import org.droidlogic.dtvkit.IATFBroadCastReceiver;
import org.droidlogic.dtvkit.IATFGlueOverlayTarget;
import org.droidlogic.dtvkit.IATFGluePidFilterListener;
import org.droidlogic.dtvkit.IATFGlueSectionFilterListener;
import org.droidlogic.dtvkit.IATFGluePesFilterListener;
import org.droidlogic.dtvkit.IATFGlueSignalHandler;
import org.droidlogic.dtvkit.IATFGlueSubtitleListener;
import org.droidlogic.dtvkit.IATFGlueWrapper;
import org.droidlogic.dtvkit.IntegerBlock;
import org.droidlogic.dtvkit.ParceledListSlice;
import org.droidlogic.dtvkit.ginga.GingaManager;
import org.droidlogic.dtvkit.ginga.GingaSettingInteractive;
import org.droidlogic.dtvkit.ginga.TIASGingaSetting;

import org.dtvkit.inputsource.audio.AdExtraSettings;
import org.dtvkit.inputsource.caption.CaptionTool;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

public class GlueWrapperService extends Service {
    private static final String TAG = "GlueWrapperService";
    private static final String GINGA_IGNORE_AUTO_FLAG = "persist.vendor.tv.ginga_ignore_auto";
    private static final String GINGA_AUTH_FLAG = "persist.vendor.tv.ginga.auth";

    private final RemoteCallbackList<IATFGlueSignalHandler> mMainListenerList = new RemoteCallbackList<>();
    private final RemoteCallbackList<IATFGlueSignalHandler> mPipListenerList = new RemoteCallbackList<>();
    private final RemoteCallbackList<IATFBroadCastReceiver> mBroadCastReceiverList = new RemoteCallbackList<>();
    private IATFBroadCastReceiver mBroadCastReceiver;
    private int mLastOadDownloadProcess;
    private int mLastOadDownloadErrorStatus;
    private GingaSettingInteractive mGingaSettingInteractive;
    protected HbbTvUISettingWrapper mHbbTvUISetting;

    private final DtvkitGlueClient.SignalHandler mMainSignalHandler = (signal, data) -> {
        //Log.d(TAG,"signal:"+signal+",json:"+data.toString());
        if ("OadSwDownloadStatus".equals(signal)) {
            int progress = data.optInt("progress");
            int error = data.optInt("error");
            if (mLastOadDownloadProcess == progress && error == mLastOadDownloadErrorStatus) {
                return;
            }
            mLastOadDownloadProcess = progress;
            mLastOadDownloadErrorStatus = error;
        }
        int count = mMainListenerList.beginBroadcast();
        for (int i = 0; i < count; i++) {
            try {
                mMainListenerList.getBroadcastItem(i).onRespond(INDEX_FOR_MAIN, signal, data.toString());
            } catch (RemoteException ex) {
                Log.e(TAG, "onRespond:" + mMainListenerList.getBroadcastItem(i)
                        + " :" + i + "/" + count + ",signal:" + signal);
            }
        }
        mMainListenerList.finishBroadcast();
    };
    private final DtvkitGlueClient.SignalHandler mPipSignalHandler = (signal, data) -> {
//        Log.d(TAG, "pip signal:" + signal + ",json:" + data.toString());
        int count = mPipListenerList.beginBroadcast();
        try {
            for (int i = 0; i < count; i++) {
                mPipListenerList.getBroadcastItem(i).onRespond(INDEX_FOR_PIP, signal, data.toString());
            }
        } catch (Exception e) {
            Log.e(TAG, "onRespond:" + e.getMessage());
        }
        mPipListenerList.finishBroadcast();
    };
    private IATFGluePidFilterListener mIPidFilterListener;
    private final DtvkitGlueClient.PidFilterListener mPidFilterListener = new DtvkitGlueClient.PidFilterListener() {
        @Override
        public void onPidFilterData(ByteBuffer data) {
            if (mIPidFilterListener != null) {
                try {
                    mIPidFilterListener.onPidFilterResponse(data.array());
                } catch (Exception e) {
                    Log.e(TAG, "onPidFilterData:" + e.getMessage());
                }
            }
        }
    };
    private IATFGlueSectionFilterListener mISectionFilterListener;
    private final DtvkitGlueClient.SectionFilterListener mSectionFilterListener = new DtvkitGlueClient.SectionFilterListener() {
        @Override
        public void onSectionFilterData(int handle, byte[] data) {
            if (mISectionFilterListener != null) {
                try {
                    mISectionFilterListener.onSectionFilterResponse(handle, data);
                } catch (Exception e) {
                    Log.e(TAG, "onSectionFilterData:" + e.getMessage());
                }
            }
        }
    };
    private IATFGluePesFilterListener mIPesFilterListener;
    private final DtvkitGlueClient.PesFilterListener mPesFilterListener = new DtvkitGlueClient.PesFilterListener() {
        @Override
        public void onPesFilterData(byte[] data, int pid) {
            if (mIPesFilterListener != null) {
                try {
                    mIPesFilterListener.onPesFilterResponse(data, pid);
                } catch (Exception e) {
                    Log.e(TAG, "onPesFilterData:" + e.getMessage());
                }
            }
        }
    };
    private IATFGlueOverlayTarget mITarget;
    private final DtvkitGlueClient.OverlayTarget mTarget = new DtvkitGlueClient.OverlayTarget() {
        @Override
        public void draw(int src_width, int src_height, int dst_x, int dst_y,
                         int dst_width, int dst_height, int[] data) {
            if (mITarget != null) {
                try {
                    mITarget.draw(src_width, src_height, dst_x, dst_y, dst_width, dst_height,
                            getParceledListSlice(src_width * src_height, data));
                } catch (Exception e) {
                    Log.e(TAG, "draw:" + e.getMessage());
                }
            }
        }
    };

    final int MAX_INT_SIZE = 100 * 1000;
    private ParceledListSlice<IntegerBlock> getParceledListSlice(int length, int[] data) {
        List<IntegerBlock> list = new ArrayList<>();
        int transfer;
        int left = length;
        while (left > 0) {
            transfer = Math.min(left, MAX_INT_SIZE);
            int[] array = new int[transfer];
            System.arraycopy(data, length - left, array, 0, transfer);
            IntegerBlock block = new IntegerBlock();
            block.c = array;
            list.add(block);
            left -= transfer;
        }
        return new ParceledListSlice<>(list);
    }

    private IATFGlueSubtitleListener mISubListener;
    private final DtvkitGlueClient.SubtitleListener mListener = new DtvkitGlueClient.SubtitleListener() {
        @Override
        public void drawEx(int parserType, int src_width, int src_height,
                           int dst_x, int dst_y, int dst_width, int dst_height, int[] data) {
            if (mISubListener != null) {
                try {
                    mISubListener.drawEx(parserType, src_width, src_height,
                            dst_x, dst_y, dst_width, dst_height, getParceledListSlice(src_width * src_height, data));
                } catch (Exception e) {
                    Log.e(TAG, "drawEx:" + e.getMessage());
                }
            }
        }

        @Override
        public void pauseEx(int pause) {
            if (mISubListener != null) {
                try {
                    mISubListener.pauseEx(pause);
                } catch (Exception e) {
                    Log.e(TAG, "pauseEx:" + e.getMessage());
                }
            }
        }

        @Override
        public void drawCC(boolean bShow, String json, int type) {
            if (mISubListener != null) {
                try {
                    mISubListener.drawCC(bShow, json, type);
                } catch (Exception e) {
                    Log.e(TAG, "drawCC:" + e.getMessage());
                }

            }
        }

        @Override
        public void mixVideoEvent(int event) {
            if (mISubListener != null) {
                try {
                    mISubListener.mixVideoEvent(event);
                } catch (Exception e) {
                    Log.e(TAG, "mixVideoEvent:" + e.getMessage());
                }
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        Log.i(TAG, "onCreate");
        try {
            boolean automaticUpdate = DataProviderManager.getBooleanValue(
                    getApplicationContext(), "dtv_automatic_update", true);
            JSONArray array = new JSONArray();
            array.put(automaticUpdate);
            DtvkitGlueClient.getInstance().request("Dvb.setAutomaticUpdateAllowed", array);
            if (FeatureUtil.getFeatureSupportHbbTV() && DtvkitHelper.getDtvSystem() == DtvkitHelper.DTV_SYS_DVB) {
                mHbbTvUISetting = JarWrapperFactory.getInstance().getWrapper(HbbTvUISettingWrapper.class);
            }
        } catch (Exception ignored) {}
    }

    @Override
    public IBinder onBind(Intent intent) {
        Log.i(TAG, "onBind");
        DtvkitGlueClient.getInstance().registerSignalHandler(mMainSignalHandler, INDEX_FOR_MAIN);
        DtvkitGlueClient.getInstance().registerSignalHandler(mPipSignalHandler, INDEX_FOR_PIP);
        LocalBroadcastManager.getInstance(this).registerReceiver(mReceiver,
                new IntentFilter(EpgSyncJobService.ACTION_SYNC_STATUS_CHANGED));
        return new GlueWrapperSetting();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        Log.i(TAG, "onUnbind");
        LocalBroadcastManager.getInstance(this).unregisterReceiver(mReceiver);
        DtvkitGlueClient.getInstance().unregisterSignalHandler(mMainSignalHandler);
        DtvkitGlueClient.getInstance().unregisterSignalHandler(mPipSignalHandler);
        DtvkitGlueClient.getInstance().removeSubtileListener(mListener);
        DtvkitGlueClient.getInstance().removeOverlayTarget(mTarget);
        DtvkitGlueClient.getInstance().setPidFilterListener(null);
        return false;
    }

    private final BroadcastReceiver mReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, final Intent intent) {
            int count = mBroadCastReceiverList.beginBroadcast();
            for (int i = 0; i < count; i++) {
                try {
                    mBroadCastReceiverList.getBroadcastItem(i).onReceive(intent);
                } catch (RemoteException ex) {
                    Log.e(TAG, "onReceive:" + mBroadCastReceiverList.getBroadcastItem(i)
                            + " :" + i + "/" + count + "," + intent);
                }
            }
            mBroadCastReceiverList.finishBroadcast();
        }
    };

    private boolean swapChannelInDB(long  a1, long b1) {
        Channel first = TvContractUtils.getChannelById(getContentResolver(), a1);
        Channel second = TvContractUtils.getChannelById(getContentResolver(), b1);
        if (first == null || second == null) {
            return false;
        }
        String firstNumber = first.getDisplayNumber();
        String secondNumber = second.getDisplayNumber();
        ContentValues cv1 = first.toContentValues();
        cv1.remove(TvContract.Channels._ID);
        cv1.put(TvContract.Channels.COLUMN_DISPLAY_NUMBER, secondNumber);
        ContentValues cv2 = second.toContentValues();
        cv2.remove(TvContract.Channels._ID);
        cv2.put(TvContract.Channels.COLUMN_DISPLAY_NUMBER, firstNumber);
        ArrayList<ContentProviderOperation> updateOps = new ArrayList<>();
        Uri firstUri = ContentUris.withAppendedId(TvContract.Channels.CONTENT_URI, a1);
        Uri secondUri = ContentUris.withAppendedId(TvContract.Channels.CONTENT_URI, b1);
        updateOps.add(ContentProviderOperation.newUpdate(firstUri)
                .withValues(cv2)
                .build());
        updateOps.add(ContentProviderOperation.newUpdate(secondUri)
                .withValues(cv1)
                .build());
        // update programs
        List<Program> oldAPrograms = TvContractUtils.getPrograms(getApplicationContext().getContentResolver(), firstUri);
        ContentValues valuesA = new ContentValues();
        valuesA.put(TvContract.Programs.COLUMN_CHANNEL_ID, b1);
        for (Program program: oldAPrograms) {
            updateOps.add(ContentProviderOperation.newUpdate(
                        TvContract.buildProgramUri(program.getId()))
                    .withValues(valuesA)
                    .build());
        }
        List<Program> oldBPrograms = TvContractUtils.getPrograms(getApplicationContext().getContentResolver(), secondUri);
        ContentValues valuesB = new ContentValues();
        valuesB.put(TvContract.Programs.COLUMN_CHANNEL_ID, a1);
        for (Program program: oldBPrograms) {
            updateOps.add(ContentProviderOperation.newUpdate(
                        TvContract.buildProgramUri(program.getId()))
                    .withValues(valuesB)
                    .build());
        }
        TvContractUtils.syncToDb(updateOps, getApplicationContext());
        return true;
    }

    private void editChannelInDB(JSONArray array) {
        ArrayList<ContentProviderOperation> updateOps = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            try {
                JSONObject obj = new JSONObject(array.get(i).toString());
                int _id = obj.getInt("idx");
                Channel one = TvContractUtils.getChannelById(getContentResolver(), _id);
                if (one != null) {
                    InternalProviderData data = one.getInternalProviderData();
                    boolean dataChanged = false;
                    ContentValues cv = one.toContentValues();
                    if (obj.has("locked")) {
                        cv.put(TvContract.Channels.COLUMN_LOCKED, obj.optBoolean("locked") ? "1" : "0");
                        if (data != null) {
                            data.put(Channel.KEY_SET_LOCKED, obj.optBoolean("locked"));
                            dataChanged = true;
                        }
                        //updateLockedChannelsStatus(one,
                        //        obj.optBoolean("locked"));
                    }
                    if (obj.has("skipped")) {
                        if (data != null) {
                            data.put(Channel.KEY_SET_SKIPPED, obj.optBoolean("skipped"));
                            dataChanged = true;
                        }
                    }
                    if (obj.has("name")) {
                        cv.put(TvContract.Channels.COLUMN_DISPLAY_NAME, obj.optString("name"));
                        if (data != null) {
                            data.put(Channel.KEY_SET_DISPLAYNAME, obj.optString("name"));
                            dataChanged = true;
                        }
                    }
                    if (obj.has("fav_groups")) {
                        if (data != null) {
                            data.put(Channel.KEY_SET_FAV_GROUPS, obj.optInt("fav_groups"));
                            dataChanged = true;
                        }
                    }
                    if (obj.has("deleted")) {
                        if (data != null) {
                            data.put(Channel.KEY_SET_DELETE, obj.optBoolean("deleted") ? "1" : "0");
                            dataChanged = true;
                        }
                    }
                    if (dataChanged) {
                        byte[] dataByte = data.toString().getBytes();
                        cv.put(TvContract.Channels.COLUMN_INTERNAL_PROVIDER_DATA, dataByte);
                    }
                    updateOps.add(ContentProviderOperation.newUpdate(
                                    ContentUris.withAppendedId(TvContract.Channels.CONTENT_URI, _id))
                            .withValues(cv).build());
                }
            } catch (JSONException e) {
                Log.e(TAG, "error:" + e.getMessage());
            }
        }
        TvContractUtils.syncToDb(updateOps, getApplicationContext());
    }

    private class GlueWrapperSetting extends IATFGlueWrapper.Stub {
        @Override
        public String request(String resource, String arguments) {
            JSONObject obj = null;
            if (!TextUtils.isEmpty(resource) && resource.startsWith("Ext.")) {
                return requestExt(resource, arguments);
            }
            try {
                JSONArray args = new JSONArray(arguments);
                obj = DtvkitGlueClient.getInstance().request(resource, args);
            } catch (Exception e) {
                Log.e(TAG, "request:" + e.getMessage());
            }
            if (obj != null) {
                return obj.toString();
            } else {
                return "";
            }
        }

        private String getExtResult(Object ret) {
            JSONObject o = new JSONObject();
            try {
                o.put("accepted", true);
                if (ret != null) {
                    o.put("ret", ret);
                }
            } catch (Exception ignore) {}
            return o.toString();
        }

        private String requestExt(String resource, String args) {
            switch (resource) {
                case "Ext.getTvDisplayMode": {
                    int mode = getTvDisplayMode();
                    return getExtResult(mode);
                }
                case "Ext.setTvDisplayMode": {
                    try {
                        JSONArray o = new JSONArray(args);
                        setTvDisplayMode(o.getInt(0));
                    } catch (Exception ignore) {
                    }
                    return getExtResult(null);
                }
                case "Ext.audio.setAdVolume": {
                    try {
                        JSONArray o = new JSONArray(args);
                        AdExtraSettings.getInstance().setAdVolume(getApplicationContext(), o.getInt(0));
                    } catch (Exception ignore) {}
                    return getExtResult(null);
                }
                case "Ext.audio.getAdVolume": {
                    return getExtResult(AdExtraSettings.getInstance().getAdVolume(getApplicationContext()));
                }
                case "Ext.audio.getAdSpeakerState": {
                    return getExtResult(AdExtraSettings.getInstance().getAdSpeakerState(getApplicationContext()));
                }
                case "Ext.audio.setAdSpeakerState": {
                    try {
                        JSONArray o = new JSONArray(args);
                        AdExtraSettings.getInstance().setAdSpeakerState(getApplicationContext(), o.getBoolean(0));
                    } catch (Exception ignore) {}
                    return getExtResult(null);
                }
                case "Ext.audio.getAdHpState": {
                    return getExtResult(AdExtraSettings.getInstance().getAdHpState(getApplicationContext()));
                }
                case "Ext.audio.setAdHpState": {
                    try {
                        JSONArray o = new JSONArray(args);
                        AdExtraSettings.getInstance().setAdHpState(getApplicationContext(), o.getBoolean(0));
                    } catch (Exception ignore) {}
                    return getExtResult(null);
                }
                case "Ext.audio.getAdFadePanState": {
                    return getExtResult(AdExtraSettings.getInstance().getAdFadePanState(getApplicationContext()));
                }
                case "Ext.audio.setAdFadePanState": {
                    try {
                        JSONArray o = new JSONArray(args);
                        AdExtraSettings.getInstance().setAdFadePanState(getApplicationContext(), o.getBoolean(0));
                    } catch (Exception ignore) {}
                    return getExtResult(null);
                }
                case "Ext.audio.getCurrentAdTrack": {
                    try {
                        JSONArray as = DtvkitGlueClient.getInstance().request(
                                "Player.getListOfAudioStreams", new JSONArray()).getJSONArray("data");
                        int adIndex = -1;
                        for (int i = 0; i < as.length(); i++) {
                            JSONObject a = as.getJSONObject(i);
                            boolean audioAd = a.optBoolean("ad");
                            boolean selected = a.optBoolean("selected");
                            if (audioAd) {
                                adIndex ++;
                                if (selected) {
                                    return getExtResult(adIndex);
                                }
                            }
                        }
                    } catch (Exception ignore) {}
                    return getExtResult(0);
                }
                case "Ext.audio.setCurrentAdTrack": {
                    try {
                        JSONArray o = new JSONArray(args);
                        int arg = o.getInt(0);

                        JSONArray as = DtvkitGlueClient.getInstance().request(
                                "Player.getListOfAudioStreams", new JSONArray()).getJSONArray("data");
                        int adIndex = -1;
                        int trackIndex = 0;
                        for (int i = 0; i < as.length(); i++) {
                            JSONObject a = as.getJSONObject(i);
                            boolean audioAd = a.optBoolean("ad");
                            if (audioAd) {
                                adIndex ++;
                                if (adIndex == arg) {
                                    JSONArray requestArgs = new JSONArray();
                                    requestArgs.put(0);
                                    requestArgs.put(trackIndex);
                                    DtvkitGlueClient.getInstance().request("Player.setAudioStream", requestArgs);
                                    break;
                                }
                            }
                            trackIndex ++;
                        }
                    } catch (Exception ignore) {}
                    return getExtResult(null);
                }
            }
            return null;
        }

        @Override
        public void registerSignalHandler(int id, IATFGlueSignalHandler handler) {
            int pid = Binder.getCallingPid();
            int uid = Binder.getCallingUid();
            Log.i(TAG, "Caller PID: " + pid + ", UID: " + uid + " registerSignalHandler " + handler);
            if (id == 0) {
                mMainListenerList.register(handler);
            } else {
                mPipListenerList.register(handler);
            }
        }

        @Override
        public void unregisterSignalHandler(int id, IATFGlueSignalHandler handler) {
            int pid = Binder.getCallingPid();
            int uid = Binder.getCallingUid();
            Log.i(TAG, "Caller PID: " + pid + ", UID: " + uid + " unregisterSignalHandler " + handler);
            if (id == 0) {
                mMainListenerList.unregister(handler);
            } else {
                mPipListenerList.unregister(handler);
            }
        }

        @Override
        public void setPidFilterListener(IATFGluePidFilterListener listener) {
            DtvkitGlueClient.getInstance().setPidFilterListener(mPidFilterListener);
            Log.d(TAG, "setPidFilterListener " + mPidFilterListener);
            mIPidFilterListener = listener;
        }

        @Override
        public void enablePidListener(boolean enable) {
			Log.d(TAG, "enablePidListener " + enable);
            DtvkitGlueClient.getInstance().enablePidListener(enable);
        }

        @Override
        public void setSectionFilterListener(IATFGlueSectionFilterListener listener) {
            Log.d(TAG, "setPidFilterListener " + mSectionFilterListener);
            DtvkitGlueClient.getInstance().setSectionFilterListener(mSectionFilterListener);
            mISectionFilterListener = listener;
        }

        @Override
        public void setPesFilterListener(IATFGluePesFilterListener listener) {
            Log.d(TAG, "setPesFilterListener " + mPesFilterListener);
            DtvkitGlueClient.getInstance().setPesFilterListener(mPesFilterListener);
            mIPesFilterListener = listener;
        }

        @Override
        public int createPESFilter(int pid) {
            Log.d(TAG, "createPesFilter pid : " + pid);
            return DtvkitGlueClient.getInstance().createPESFilter(pid);
        }

        @Override
        public boolean destroyPESFilter(int pid) {
            Log.d(TAG, "destroyPESFilter pid : " + pid);
            return DtvkitGlueClient.getInstance().destroyPESFilter(pid);
        }

        @Override
        public void setOverlayTarget(IATFGlueOverlayTarget target) {
            DtvkitGlueClient.getInstance().setOverlayTarget(mTarget);
            Log.d(TAG, "setOverlayTarget " + mTarget);
            mITarget = target;
        }

        @Override
        public void removeOverlayTarget(IATFGlueOverlayTarget target) {
            Log.d(TAG, "removeOverlayTarget " + mTarget);
            DtvkitGlueClient.getInstance().removeOverlayTarget(mTarget);
            mITarget = null;
        }

        @Override
        public void setSubtitleListener(IATFGlueSubtitleListener listener) {
            Log.d(TAG, "setSubtitleListener " + mListener);
            DtvkitGlueClient.getInstance().setSubtileListener(mListener);
            mISubListener = listener;
        }

        @Override
        public void removeSubtitleListener(IATFGlueSubtitleListener listener) {
            Log.d(TAG, "removeSubtitleListener " + mListener);
            DtvkitGlueClient.getInstance().removeSubtileListener(mListener);
            mISubListener = null;
        }

        @Override
        public void attachSubtitleCtl(int flag) {
            Log.d(TAG, "attachSubtitleCtl " + flag);
            DtvkitGlueClient.getInstance().attachSubtitleCtl(flag);
        }

        @Override
        public void destroySubtitleCtl() {
            Log.d(TAG, "destroySubtitleCtl");
            DtvkitGlueClient.getInstance().destroySubtitleCtl();
        }

        @Override
        public void setBroadCastReceiver(IATFBroadCastReceiver receiver) {
            int pid = Binder.getCallingPid();
            int uid = Binder.getCallingUid();
            Log.i(TAG, "Caller PID: " + pid + ", UID: " + uid + " setBroadCastReceiver " + receiver);
            mBroadCastReceiverList.register(receiver);
        }

        @Override
        public void startSync(Intent intent) {
            Log.d(TAG, "startSync");
            Intent it = new Intent(intent);
            if (!it.hasExtra("inputId")) {
                it.putExtra("inputId", EpgSyncJobService.DTVKIT_INPUTID);
            }
            Bundle syncExtra = it.getBundleExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_PARAMETERS);
            if (syncExtra != null) {
                int source = syncExtra.getInt("sync_source", -1);
                if (source > 0) {
                    EpgSyncJobService.setChannelTypeFilter(TvContractUtils.dvbSourceToChannelTypeString(source));
                }
            }
            ComponentName component = new ComponentName(GlueWrapperService.this, DtvkitEpgSync.class);
            it.setComponent(component);
            startService(it);
        }

        @Override
        public synchronized boolean channelMgr(String cmd, String arguments) {
            Log.d(TAG, "channelMgr:"+ cmd + "," + arguments);
            try {
                if ("editChannel".equals(cmd)) {
                    JSONArray args = new JSONArray(arguments);
                    if (DtvkitHelper.getDtvSystem() == DtvkitHelper.DTV_SYS_DVB) {
                        DtvkitGlueClient.getInstance().request("ChanMgr." + cmd, args);
                    }
                    editChannelInDB(args);
                } else if ("swapChannel".equals(cmd)) {
                    JSONArray args = new JSONArray(arguments);
                    if (args.length() != 4) {
                        Log.e(TAG, "invalid length:" + args.length());
                        return false;
                    }
                    DtvkitGlueClient.getInstance().request("ChanMgr." + cmd, args);
                    swapChannelInDB(args.optLong(2), args.optLong(3));
                } else if ("moveChannel".equals(cmd)
                        || "resortChannels".equals(cmd)) {
                    JSONArray args = new JSONArray(arguments);
                    int source = 0;
                    try {
                        source = args.getInt(0);
                        if ("moveChannel".equals(cmd)) {
                            args.remove(0);
                        }
                    } catch (JSONException e) {
                        Log.w(TAG, "error:" + e.getMessage());
                    }
                    DtvkitGlueClient.getInstance().request("ChanMgr." + cmd, args);
                    Intent it = new Intent();
                    it.putExtra("inputId", EpgSyncJobService.DTVKIT_INPUTID);
                    it.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_FROM, cmd);
                    Bundle parameters = new Bundle();
                    if (0 == source) {
                        parameters.putInt(EpgSyncJobService.BUNDLE_KEY_SYNC_HYBRID_MODE, 2);
                    } else if (ParameterManager.SIGNAL_ANALOG == source) {
                        parameters.putInt(EpgSyncJobService.BUNDLE_KEY_SYNC_HYBRID_MODE, 1);
                    } else {
                        parameters.putInt(EpgSyncJobService.BUNDLE_KEY_SYNC_HYBRID_MODE, 0);
                    }
                    it.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_PARAMETERS, parameters);
                    ComponentName component = new ComponentName(GlueWrapperService.this, DtvkitEpgSync.class);
                    it.setComponent(component);
                    startService(it);
                } else if ("removeChannels".equals(cmd)) {
                    JSONArray args = new JSONArray(arguments);
                    DtvkitGlueClient.getInstance().request("ChanMgr." + cmd, args);
                    getApplicationContext().getContentResolver().delete(
                            TvContract.Programs.CONTENT_URI, null, null);
                    getApplicationContext().getContentResolver().delete(
                            TvContract.Channels.CONTENT_URI, null, null);
                } else {
                    Log.e(TAG, "un-support cmd:" + cmd + ", " + arguments);
                    return false;
                }
            } catch (Exception e) {
                Log.e(TAG, "error:" + e.getMessage());
                return false;
            }
            return true;
        }

        @Override
        public String systemControl(String cmd, String[] args) {
            Log.d(TAG, "systemControl," + cmd +"," + Arrays.toString(args));
            if ("formatUsb".equals(cmd)) {
                SysSettingManager sysSettingManager = new SysSettingManager(getApplicationContext());
                String deviceId = sysSettingManager.getStorageDeviceId(args[0]);
                if (sysSettingManager.formatStorageByDiskId(deviceId)) {
                    return "ok";
                }
            } else if ("setScreenColorForSignalChange".equals(cmd)) {
                SystemControlManager.getInstance().setScreenColorForSignalChange(
                        Integer.parseInt(args[0]), Integer.parseInt(args[1]));
            } else if ("disableVideo".equals(cmd)) {
                if (args.length == 1) {
                    try {
                        int disable = Integer.parseInt(args[0]);
                        SystemControlManager.getInstance()
                                .writeSysFs("/sys/class/video/video_global_output",
                                        disable > 0 ? "0" : "1");
                    } catch (Exception ignore) {}
                }
            } else if ("setCiServiceReady".equals(cmd)) {
                SystemControlManager.getInstance().setProperty("vendor.tv.dtv.ciservice.ready", "true");
            }
            return "";
        }

        @Override
        public String gingaAction(String action, Bundle data) throws RemoteException {
            return handleGingaAction(action, data);
        }

        @Override
        public Bundle hbbtvAction(String action, Bundle data) throws RemoteException {
            return handleHbbtvAction(action, data);
        }

        @Override
        public void setSubtitleDefaultStatus(int enable) {
             CaptionTool.getInstance().setSubtitleDefaultStatus(enable);
        }

        @Override
        public int getSubtitleDefaultStatus() {
            return  CaptionTool.getInstance().getSubtitleDefaultStatus();
        }
    }

    private int getTvDisplayMode() {
        Log.d(TAG, "getTvDisplayMode");
        return SystemControlManager.getInstance().GetDisplayMode(
                SystemControlManager.SourceInput.DTV.toInt());
    }

    private void setTvDisplayMode(int mode) {
        Log.d(TAG, "setTvDisplayMode:" + mode);
        SystemControlManager.getInstance().SetDisplayMode(
                SystemControlManager.SourceInput.DTV.toInt(),
                SystemControlManager.Display_Mode.values()[mode], 1);
        SystemControlManager.getInstance().SetDisplayMode(
                SystemControlManager.SourceInput.TV.toInt(),
                SystemControlManager.Display_Mode.values()[mode], 1);
    }

    private void updateLockedChannelsStatus(Channel one, boolean locked) {
        if (DtvkitHelper.getDtvSystem() != DtvkitHelper.DTV_SYS_DVB) {
            return;
        }
        String uniqueId;
        String sp_name;
        if (Channel.isATV(one)) {
            uniqueId = String.valueOf(one.getFrequency() / 1000);
            sp_name = "cltv_atv_locked_channel";
        } else {
            uniqueId = one.getOriginalNetworkId()
                    + "_" + one.getTransportStreamId()
                    + "_" + one.getServiceId();
            sp_name = "cltv_dtv_locked_channel";
        }
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(this);
        SharedPreferences.Editor editor = sp.edit();
        String lockedChannels = sp.getString(sp_name, "");

        if (TextUtils.isEmpty(lockedChannels)) {
            if (locked) {
                editor.putString(sp_name, uniqueId + ",");
            }
        } else {
            String[] lockedChannelsList = lockedChannels.split(",");
            HashSet<String> lockedSet = new HashSet<>(Arrays.asList(lockedChannelsList));
            lockedSet.remove(uniqueId);
            if (locked) {
                lockedSet.add(uniqueId);
            }
            StringBuilder newContent = new StringBuilder();
            for (String item: lockedSet) {
                if (!TextUtils.isEmpty(item)) {
                    newContent.append(item).append(",");
                }
            }
            editor.putString(sp_name, newContent.toString());
        }
        editor.apply();
    }

    private boolean isSupportGinga() {
        return FeatureUtil.getFeatureSupportGinga() &&
            PropSettingManager.getBoolean(GINGA_AUTH_FLAG, true);
    }

    private void setRemGingaIgnoreAutoFlag(boolean gingaProp) {
        if (gingaProp)
            PropSettingManager.setProp(GINGA_IGNORE_AUTO_FLAG, "true");
        else
            PropSettingManager.setProp(GINGA_IGNORE_AUTO_FLAG, "false");
    }

    private String handleGingaAction(String action, Bundle data) {
        JSONObject jsonObject = new JSONObject();
        Log.d(TAG, "handleGingaAction " + action + "| data = " + data);
        if (action.equals("GET_GINGA_ENABLE_FLAG")) {
            try {
                boolean value = false;
                if (DtvkitHelper.getDtvSystem() == DtvkitHelper.DTV_SYS_ISDB) {
                    value = PropSettingManager.getBoolean(GINGA_AUTH_FLAG, true);
                }
                jsonObject.put("result", value);
                Log.d(TAG, "GET_GINGA_ENABLE_FLAG value :" + value);
            } catch (JSONException e) {
                Log.e(TAG, "GET_GINGA_ENABLE_FLAG failed:" + e.getMessage());
            }
            return jsonObject.toString();
        } else if (action.equals("SET_GINGA_ENABLE_FLAG")) {
            if (null != data) {
                if (data.getBoolean("flag")) {
                    PropSettingManager.setProp(GINGA_AUTH_FLAG, "true");
                } else {
                    PropSettingManager.setProp(GINGA_AUTH_FLAG, "false");
                }
            }
            return jsonObject.toString();
        }
        if (isSupportGinga() == false) {
            Log.d(TAG, "not support handleGingaAction!");
            return jsonObject.toString();
        } else {
            if (null == mGingaSettingInteractive) {
                mGingaSettingInteractive = (GingaSettingInteractive) GingaManager.getInstance();
            }
        }

        try {
            switch (action) {
                case "GET_GINGA_AUTOSTART_FLAG": {
                    boolean value = mGingaSettingInteractive.getGingaAutoStartFlag();
                    jsonObject.put("result", value);
                } break;
                case "SET_GINGA_AUTOSTART_FLAG":
                    mGingaSettingInteractive.setGingaAutoStartFlag(data.getBoolean("flag"));
                    setRemGingaIgnoreAutoFlag(data.getBoolean("flag"));
                    break;
                case "GET_GINGA_APP_LIST_INFO": {
                    List<Bundle> list = mGingaSettingInteractive.getGingaAppListInfo();
                    JSONArray array = new JSONArray();
                    if (list.size() > 0) {
                        for (Bundle bundle: list) {
                            JSONObject object = new JSONObject();
                            object.put("handle", bundle.getInt("handle"));
                            object.put("type", bundle.getInt("type"));
                            object.put("name", bundle.getString("name"));
                            object.put("state", bundle.getInt("state"));
                            object.put("serviceBound", bundle.getBoolean("serviceBound"));
                            array.put(object);
                        }
                    }
                    jsonObject.put("result", array);
                } break;
                case "START_GINGA_APP_BY_HANDLE":
                    mGingaSettingInteractive.startGingaAppByHandle(data.getInt("handle"));
                    break;
                case "STOP_GINGA_APP_BY_HANDLE":
                    mGingaSettingInteractive.stopGingaAppByHandle(data.getInt("handle"));
                    break;
                case "STOP_ALL_GINGA_APP":
                    mGingaSettingInteractive.stopAllGingaApplications();
                    break;
                case "SERVICE_UNSELECT":
                    mGingaSettingInteractive.gingaNotifySignalLost();
                    break;
                case "GET_GINGA_WEBSERVICES_REGISTRY_LIST": {
                    List<Bundle> list = mGingaSettingInteractive.getGingaWebServicesRegistryList();
                    JSONArray array = new JSONArray();
                    if (list.size() > 0) {
                        for (Bundle clientData: list) {
                            JSONObject object = new JSONObject();
                            object.put("handle", clientData.getInt("handle"));
                            object.put("name", clientData.getString("name"));
                            object.put("status", clientData.getInt("status"));
                            array.put(object);
                        }
                    }
                    jsonObject.put("result", array);
                } break;
                case "REMOVE_GINGA_WEBSERVICES_REGISTRY_ENTRY":
                    mGingaSettingInteractive.removeGingaWebServicesRegistryEntry(data.getInt("handle"));
                    break;
                case "UPDATE_GINGA_WEBSERVICES_REGISTRY_ENTRY_STATUS":
                    mGingaSettingInteractive.updateGingaWebServicesRegistryEntryStatus(
                            data.getInt("handle"), data.getInt("status"));
                    break;
                case "GINGA_SCAN_SYNC_FINISHED":
                    mGingaSettingInteractive.gingaNotifyChannelUpdate();
                    break;
                case "GINGA_SET_VISIBLE":
                    mGingaSettingInteractive.setGingaVisible(data.getBoolean("flag", false));
                    break;
                default:
                    Log.d(TAG, "handleGingaAction error " + action);
                    break;
            }
        } catch (JSONException e) {
            Log.e(TAG, "handleGingaAction failed:" + e.getMessage());
        }
        Log.d(TAG, "handleGingaAction result = " + jsonObject.toString());
        return jsonObject.toString();
    }

    private Bundle handleHbbtvAction(String action, Bundle data) {
        Bundle result = new Bundle();
        Log.d(TAG, "handleHbbtvAction " + action + "| data = " + data);
        Log.d(TAG, "mHbbTvUISetting is: " + mHbbTvUISetting);
        if (null == mHbbTvUISetting) {
            Log.d(TAG, "not support HBBTV!");
            return null;
        } else {
            switch (action) {
                case "GET_HBBTV_FEATURE": {
                    boolean value = mHbbTvUISetting.getHbbTvFeature();
                    result.putBoolean("hbbtv_feature", value);
                } break;
                case "SET_HBBTV_FEATURE": {
                    if (null != data) {
                        boolean status = data.getBoolean("hbbtv_feature");
                        mHbbTvUISetting.setHbbTvFeature(status);
                    }
                } break;
                case "GET_HBBTV_SERVICE_STATUS_FOR_CURRENT_CHANNEL": {
                    boolean value = mHbbTvUISetting.getHbbTvServiceStatusForCurChannel();
                    result.putBoolean("hbbtv_service_status", value);
                } break;
                case "SET_HBBTV_SERVICE_STATUS_FOR_CURRENT_CHANNEL": {
                    if (null != data) {
                        boolean status = data.getBoolean("hbbtv_service_status");
                        mHbbTvUISetting.setHbbTvServiceStatusForCurChannel(status);
                    }
                } break;
                case "GET_HBBTV_DISTINCTIVE_IDENTIFIER_STATUS": {
                    boolean value = mHbbTvUISetting.getHbbTvDistinctiveIdentifierStatus();
                    result.putBoolean("hbbtv_distinctive_identifier_status", value);
                } break;
                case "SET_HBBTV_DISTINCTIVE_IDENTIFIER_STATUS": {
                    if (null != data) {
                        boolean status = data.getBoolean("hbbtv_distinctive_identifier_status");
                        mHbbTvUISetting.setHbbTvDistinctiveIdentifierStatus(status);
                    }
                } break;
                case "IS_AVAILABILITY_DISTINCTIVE_IDENTIFIER_ENABLE": {
                    boolean value = mHbbTvUISetting.isAvailabilityOfDistinctiveIdentifierEnabled();
                    result.putBoolean("is_availability_distinctive_identifier_enable", value);
                } break;
                case "SET_AVAILABILITY_DISTINCTIVE_IDENTIFIER_ENABLE": {
                    if (null != data) {
                        boolean status = data.getBoolean("is_availability_distinctive_identifier_enable");
                        mHbbTvUISetting.setAvailabilityOfDistinctiveIdentifierEnabled(status);
                    }
                } break;
                case "GET_HBBTV_COOKIES_STATUS": {
                    boolean value = mHbbTvUISetting.getHbbtvCookiesStatus();
                    result.putBoolean("hbbtv_cookies_status", value);
                } break;
                case "SET_HBBTV_COOKIES_STATUS": {
                    if (null != data) {
                        boolean status = data.getBoolean("hbbtv_cookies_status");
                        mHbbTvUISetting.setHbbTvCookiesStatus(status);
                    }
                } break;
                case "CLEAR_HBBTV_COOKIES": {
                    mHbbTvUISetting.clearHbbTvCookies();
                } break;
                case "IS_COOKIES_TRACK_ENABLE": {
                    boolean value = mHbbTvUISetting.isCookiesTrackEnabled();
                    result.putBoolean("is_cookies_track_enable", value);
                } break;
                case "SET_COOKIES_TRACK_ENABLE": {
                    if (null != data) {
                        boolean status = data.getBoolean("is_cookies_track_enable");
                        mHbbTvUISetting.setCookiesTrackEnabled(status);
                    }
                } break;
                case "GET_HBBTV_TRACKING_STATUS": {
                    boolean value = mHbbTvUISetting.getHbbTvTrackingStatus();
                    result.putBoolean("hbbtv_tracking_status", value);
                } break;
                case "SET_HBBTV_TRACKING_STATUS": {
                    if (null != data) {
                        boolean status = data.getBoolean("hbbtv_tracking_status");
                        mHbbTvUISetting.setHbbTvTrackingStatus(status);
                    }
                } break;
                case "CLEAR_HBBTV_WEBVIEW_CACHE": {
                    mHbbTvUISetting.clearHbbTvWebviewCache();
                } break;
                case "IS_HBBTV_ENABLE": {
                    boolean value = mHbbTvUISetting.isHbbTvEnabled();
                    result.putBoolean("is_hbbtv_enable", value);
                } break;
                case "SET_HBBTV_ENABLE": {
                    if (null != data) {
                        boolean status = data.getBoolean("is_hbbtv_enable");
                        Log.d(TAG, "mHbbTvUISetting is: " + mHbbTvUISetting);
                        mHbbTvUISetting.setHbbTvEnabled(status);
                    }
                } break;
                case "IS_DNT_ENABLE": {
                    boolean value = mHbbTvUISetting.isDNTEnabled();
                    result.putBoolean("is_dnt_enable", value);
                } break;
                case "SET_DNT_ENABLE": {
                    if (null != data) {
                        boolean status = data.getBoolean("is_dnt_enable");
                        mHbbTvUISetting.setDNTEnabled(status);
                    }
                } break;
                default:
                    Log.d(TAG, "handleHbbtvAction error atcion: " + action);
                    break;
            }
        }
        return result;
    }
}
