package com.droidlogic.dtvkit.inputsource.service;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Message;
import android.os.PowerManager;
import android.os.RemoteCallbackList;
import android.os.RemoteException;
import android.support.v4.content.LocalBroadcastManager;
import android.util.Log;

//import com.amlogic.wrapper.HbbTvUISettingWrapper;
//import com.amlogic.wrapper.JarWrapperFactory;
import com.droidlogic.app.SystemControlManager;
import com.droidlogic.dtvkit.IDtvKitCallbackListener;
import com.droidlogic.dtvkit.IDtvkitSetting;
import com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService;
import com.droidlogic.dtvkit.inputsource.DtvKitScheduleManager;
import com.droidlogic.dtvkit.inputsource.util.FeatureUtil;
import com.droidlogic.fragment.ParameterManager;
import com.droidlogic.settings.PropSettingManager;
import com.droidlogic.settings.SysSettingManager;

import org.droidlogic.dtvkit.DtvkitGlueClient;
import org.droidlogic.dtvkit.DtvkitHelper;
import org.droidlogic.dtvkit.ginga.GingaManager;
import org.droidlogic.dtvkit.ginga.GingaSettingInteractive;
import org.droidlogic.dtvkit.ginga.TIASGingaSetting;
import org.dtvkit.inputsource.utils.ChannelMgr;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import com.droidlogic.dtvkit.inputsource.HbbTvUISetting;
import com.droidlogic.dtvkit.inputsource.TIASHbbTvUISetting;
import com.droidlogic.dtvkit.inputsource.TISHbbTvUISetting;

import java.io.File;
import java.util.List;


public class DtvkitSettingService extends Service {
    private static final String TAG = "DtvkitSettingService";
    public static final String DTVKIT_INPUT_ID = EpgSyncJobService.DTVKIT_INPUTID;
    private static final int SYNC_FINISHED = 0x01;
    private static final int SYNC_RUNNING  = 0x02;
    private static final int SYNC_ON_SIGNAL = 0x03;
    public static final String EPG_SYNC_STOPPED = "EPG_SYNC_STOPPED";
    public static final String EPG_SYNC_RUNNING = "EPG_SYNC_RUNNING";
    public static final String ON_SIGNAL        = "ONSIGNAL";
    private static final String GINGA_IGNORE_AUTO_FLAG = "persist.vendor.tv.ginga_ignore_auto";
    private static final String GINGA_AUTH_FLAG = "persist.vendor.tv.ginga.auth";
    protected ParameterManager mParameterManager;
    protected HbbTvUISetting mHbbTvUISetting;
    protected DtvKitScheduleManager mDtvKitScheduleManager;
    protected GingaSettingInteractive mGingaSettingInteractive;
    public static final String SYS_TESTMODE_ENABLE = "persist.vendor.sys.testmode.enable";
    private PowerManager.WakeLock mRecordingWakeLock;
    private ChannelMgr mChannelMgr;

    @Override
    public void onCreate() {
        super.onCreate();
        mParameterManager = new ParameterManager(this, DtvkitGlueClient.getInstance());
        if (FeatureUtil.getFeatureSupportHbbTV() && DtvkitHelper.getDtvSystem() == DtvkitHelper.DTV_SYS_DVB) {
            if (FeatureUtil.getSupportTvInterActiveViewFramework()) {
                mHbbTvUISetting = new TIASHbbTvUISetting();
            } else {
                mHbbTvUISetting = new TISHbbTvUISetting();
            }
        }
        mDtvKitScheduleManager = new DtvKitScheduleManager(this, DtvkitGlueClient.getInstance(), false);
    }

    @Override
    public IBinder onBind(Intent intent) {
        Log.i(TAG, "onBind");
        startMonitoringSync();
        DtvkitGlueClient.getInstance().registerSignalHandler(mSignalHandler);
        return new DtvkitSettingBinder();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        Log.i(TAG, "onUnbind");
        stopMonitoringSync();
        DtvkitGlueClient.getInstance().unregisterSignalHandler(mSignalHandler);
        return super.onUnbind(intent);
    }

    private final DtvkitGlueClient.SignalHandler mSignalHandler = new DtvkitGlueClient.SignalHandler() {
        @Override
        public void onSignal(String signal, JSONObject data) {
            //Log.d(TAG,"signal:"+signal+",json:"+data.toString());
            if (SystemControlManager.getInstance().getPropertyBoolean(SYS_TESTMODE_ENABLE, false) || signal.startsWith("Oad")) {
                Message mess = mHandler.obtainMessage(SYNC_ON_SIGNAL, 0, 0, ON_SIGNAL);
                Bundle b = new Bundle();
                b.putString("signal", signal);
                b.putString("data", data.toString());
                mess.setData(b);
                boolean info = mHandler.sendMessage(mess);
            }
        }
    };

    private RemoteCallbackList<IDtvKitCallbackListener> mListenerList = new RemoteCallbackList<>();

    private Handler mHandler = new Handler() {
        @Override
        public void handleMessage(Message msg){
            super.handleMessage(msg);
            //MGRMessage message = new MGRMessage(msg.what, msg.arg1, (String)(msg.obj));
            String message = (String)(msg.obj);;
            String signal = null;
            String data   = null;
            if (msg.what == SYNC_ON_SIGNAL) {
                Bundle b = msg.getData();
                signal   = b.getString("signal");
                data     = b.getString("data");
            } else {
                message = (String)(msg.obj);
            }
            int count = mListenerList.beginBroadcast();
            try{
                for (int i = 0; i < count; i++) {
                    mListenerList.getBroadcastItem(i).onRespond(message, signal, data);
                }
            } catch (RemoteException e){
                e.printStackTrace();
            }
            mListenerList.finishBroadcast();
        }
    };

    private class DtvkitSettingBinder extends IDtvkitSetting.Stub {

        @Override
        public int getCurrentMainAudioLanguageId() throws RemoteException {
            return mParameterManager.getCurrentMainAudioLangId();
        }

        @Override
        public int getCurrentMainSubtitleLangId() throws RemoteException {
            return mParameterManager.getCurrentMainSubLangId();
        }

        @Override
        public int getCurrentSecondAudioLanguageId() throws RemoteException {
            return mParameterManager.getCurrentSecondAudioLangId();
        }

        @Override
        public int getSecondSubtitleLangId() throws RemoteException {
            return mParameterManager.getCurrentSecondSubLangId();
        }

        @Override
        public List<String> getCurrentLangNameList() throws RemoteException {
            return mParameterManager.getCurrentLangNameList();
        }

        @Override
        public List<String> getCurrentSecondLangNameList() throws RemoteException {
            return mParameterManager.getCurrentSecondLangNameList();
        }

        @Override
        public void setPrimaryAudioLangByPosition(int position) throws RemoteException {
            mParameterManager.clearUserAudioSelect();
            mParameterManager.setPrimaryAudioLangByPosition(position);
            updatingGuide();
        }

        @Override
        public void setPrimarySubtitleLangByPosition(int position) throws RemoteException {
            mParameterManager.setPrimaryTextLangByPosition(position);
            updatingGuide();
        }

        @Override
        public void setSecondaryAudioLangByPosition(int position) throws RemoteException {
            mParameterManager.clearUserAudioSelect();
            mParameterManager.setSecondaryAudioLangByPosition(position);
            updatingGuide();
        }

        @Override
        public void setSecondarySubtitleLangByPosition(int position) throws RemoteException {
            mParameterManager.setSecondaryTextLangByPosition(position);
            updatingGuide();
        }

        @Override
        public String getStoragePath() throws RemoteException {
            String savedPath = mParameterManager.getStringParameters(ParameterManager.KEY_PVR_RECORD_PATH);
            if (SysSettingManager.isMediaPath(savedPath)) {
                savedPath = SysSettingManager.toMountedPath(savedPath);
            }
            if (savedPath != null && savedPath.indexOf(SysSettingManager.PVR_DEFAULT_FOLDER) != -1) {
                savedPath = savedPath.substring(0, savedPath.indexOf(SysSettingManager.PVR_DEFAULT_FOLDER) - 1);
            }
            Log.d(TAG, "getStoragePath = " + savedPath);
            return savedPath;
        }

        @Override
        public void setStoragePath(String path) throws RemoteException {
            Log.d(TAG, "setStoragePath = " + path);
            if (false == FeatureUtil.getFeatureSupportTunerFramework()) {
                if (SysSettingManager.isStoragePath(path)) {
                    path = SysSettingManager.toMediaPath(path);
                }
            }
            if (path != null && !path.endsWith(SysSettingManager.PVR_DEFAULT_FOLDER)) {
                path += "/" + SysSettingManager.PVR_DEFAULT_FOLDER;
            }
            if (path != null) {
                mParameterManager.saveStringParameters(ParameterManager.KEY_PVR_RECORD_PATH, path);
            } else {
                Log.d(TAG, "setStoragePath invalid /storage path");
            }
        }

        @Override
        public boolean getHearingImpairedSwitchStatus() throws RemoteException {
            return mParameterManager.getHearingImpairedSwitchStatus();
        }

        @Override
        public void setHearingImpairedSwitchStatus(boolean on) throws RemoteException {
            mParameterManager.setHearingImpairedSwitchStatus(on);
        }

        @Override
        public String getCustomParameter(String key, String newJsonValue) throws RemoteException {
            return mParameterManager.getCustomParameter(key, newJsonValue);
        }

        @Override
        public void setCustomParameter(String key, String defaultJsonValue) throws RemoteException {
            mParameterManager.setCustomParameter(key, defaultJsonValue);
        }

        @Override
        public void registerListener(IDtvKitCallbackListener listener) throws RemoteException {
            mListenerList.register(listener);
        }

        @Override
        public void unregisterListener(IDtvKitCallbackListener listener) throws RemoteException {
            mListenerList.unregister(listener);
        }

        @Override
        public void updateChannelList() throws RemoteException {
            updateChannelListAndCheckLcn(false);
        }

        @Override
        public void syncDatabase() throws RemoteException {
            updatingGuide();
        }

        @Override
        public void setDVBChannelType(String channelType) throws RemoteException {
            setChannelTypeFilter(channelType);
        }

        @Override
        public boolean getHbbTvFeature() {
            if (mHbbTvUISetting != null) {
                return mHbbTvUISetting.getHbbTvFeature();
            }
            return false;
        }

        @Override
        public void setHbbTvFeature(boolean status) {
            if (mHbbTvUISetting != null) {
                mHbbTvUISetting.setHbbTvFeature(status);
            }
        }

        @Override
        public boolean getHbbTvServiceStatusForCurChannel() {
            if (mHbbTvUISetting != null) {
                return mHbbTvUISetting.getHbbTvServiceStatusForCurChannel();
            }
            return false;
        }

        @Override
        public void setHbbTvServiceStatusForCurChannel(boolean status) {
            if (mHbbTvUISetting != null) {
                mHbbTvUISetting.setHbbTvServiceStatusForCurChannel(status);
            }
        }

        @Override
        public boolean getHbbTvDistinctiveIdentifierStatus() {
            if (mHbbTvUISetting != null) {
                return mHbbTvUISetting.getHbbTvDistinctiveIdentifierStatus();
            }
            return false;
        }

        @Override
        public void setHbbTvDistinctiveIdentifierStatus(boolean status) {
            if (mHbbTvUISetting != null) {
                mHbbTvUISetting.setHbbTvDistinctiveIdentifierStatus(status);
            }
        }

        @Override
        public boolean getHbbtvCookiesStatus() {
            if (mHbbTvUISetting != null) {
                return mHbbTvUISetting.getHbbtvCookiesStatus();
            }
            return false;
        }

        @Override
        public void setHbbTvCookiesStatus(boolean status) {
            if (mHbbTvUISetting != null) {
                mHbbTvUISetting.setHbbTvCookiesStatus(status);
            }
        }

        @Override
        public boolean getHbbTvTrackingStatus() {
            if (mHbbTvUISetting != null) {
                return mHbbTvUISetting.getHbbTvTrackingStatus();
            }
            return false;
        }

        @Override
        public void setHbbTvTrackingStatus(boolean status) {
            if (mHbbTvUISetting != null) {
                mHbbTvUISetting.setHbbTvTrackingStatus(status);
            }
        }

        @Override
        public void clearHbbTvCookies() {
            if (mHbbTvUISetting != null) {
                mHbbTvUISetting.clearHbbTvCookies();
            }
        }

        @Override
        public void renameRecord(String name, String uri) throws RemoteException {
            mParameterManager.renameRecord(name, uri);
        }

        @Override
        public void acquireWakeLock() throws RemoteException {
            if (mRecordingWakeLock == null) {
                PowerManager pm = getSystemService(PowerManager.class);
                mRecordingWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TIS:Recording");
            }
            if (mRecordingWakeLock != null && !mRecordingWakeLock.isHeld()) {
                mRecordingWakeLock.acquire();
            }
        }

        @Override
        public void releaseWakeLock() throws RemoteException {
            if (mRecordingWakeLock != null && mRecordingWakeLock.isHeld()) {
                mRecordingWakeLock.release();
            }
            mRecordingWakeLock = null;
        }

        @Override
        public String request(String resource, String arguments) {
            if (resource.startsWith("Ext.")) {
                return requestExt(resource, arguments);
            }
            JSONObject obj = null;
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

        @Override
        public String bookingAction(String action, String data) throws RemoteException {
            return actionBooking(action, data);
        }

        @Override
        public void clearHbbtvWebviewCache() {
            if (mHbbTvUISetting != null) {
                mHbbTvUISetting.clearHbbTvWebviewCache();
            }
        }

        public String gingaAction(String action, Bundle data) throws RemoteException {
            return handleGingaAction(action, data);
        }

        @Override
        public boolean isHbbTvEnabled() {
            return mHbbTvUISetting.isHbbTvEnabled();
        }

         @Override
        public void setHbbTvEnabled(boolean enabled)  {
            mHbbTvUISetting.setHbbTvEnabled(enabled);
        }

        @Override
        public boolean isDNTEnabled() {
            return mHbbTvUISetting.isDNTEnabled();
        }

         @Override
        public void setDNTEnabled(boolean enabled)  {
            mHbbTvUISetting.setDNTEnabled(enabled);
        }

        @Override
        public boolean isCookiesTrackEnabled() {
            return mHbbTvUISetting.isCookiesTrackEnabled();
        }

         @Override
        public void setCookiesTrackEnabled(boolean enabled)  {
            mHbbTvUISetting.setCookiesTrackEnabled(enabled);
        }

        @Override
        public boolean isAvailabilityOfDistinctiveIdentifierEnabled() {
            return mHbbTvUISetting.isAvailabilityOfDistinctiveIdentifierEnabled();
        }

        @Override
        public void setAvailabilityOfDistinctiveIdentifierEnabled(boolean enabled)  {
            mHbbTvUISetting.setAvailabilityOfDistinctiveIdentifierEnabled(enabled);
        }

        @Override
        public void resetDistinctiveIdentifier() {
            mHbbTvUISetting.resetDistinctiveIdentifier();
        }

        @Override
        public int getHbbTvCookiesPosition() {
            return mHbbTvUISetting.getHbbTvCookiesPosition();
        }

        @Override
        public void setHbbTvCookiesPosition(int position) {
             mHbbTvUISetting.setHbbTvCookiesPosition(position);
        }

        @Override
        public boolean isHbbTvPersistentStorageEnabled() {
            return mHbbTvUISetting.isHbbTvPersistentStorageEnabled();
        }

        @Override
        public void setHbbTvPersistentStorageEnabled(boolean enabled) {
            mHbbTvUISetting.setHbbTvPersistentStorageEnabled(enabled);
        }

        @Override
        public boolean isHbbTvBlockingTrackingWebsitesEnabled() {
            return mHbbTvUISetting.isHbbTvBlockingTrackingWebsitesEnabled();
        }

        @Override
        public void setHbbTvBlockingTrackingWebsitesEnabled(boolean enabled){
            mHbbTvUISetting.setHbbTvBlockingTrackingWebsitesEnabled(enabled);
        }

        private String requestExt(String resource, String args) {
            if (resource.startsWith("Ext.ChanMgr.")) {
                if (mChannelMgr == null) {
                    mChannelMgr = new ChannelMgr(getApplicationContext());
                }
                mChannelMgr.channelMgr(resource.substring(12), args);
            }
            return getExtResult(null);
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
    }

    private void updatingGuide() {
        Intent intent = new Intent(this, com.droidlogic.dtvkit.inputsource.DtvkitEpgSync.class);
        intent.putExtra("inputId", DTVKIT_INPUT_ID);
        intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_FROM, TAG);
        startService(intent);
    }

    private boolean checkAndCreatPvrFolderInStorage(String storagePath) {
        boolean folderReady = false;
        try {
            File file = new File(storagePath);
            if (!file.exists()) {
                folderReady = file.mkdirs();
                Log.d(TAG, "checkAndCreatPvrFolderInStorage folderReady = " + folderReady + ", storagePath = " + storagePath);
            } else {
                folderReady = true;
            }
        } catch (Exception e) {
            folderReady = false;
            Log.d(TAG, "checkAndCreatPvrFolderInStorage Exception = " + e.getMessage());
        }
        return folderReady;
    }

    private final BroadcastReceiver mReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, final Intent intent) {
            String status = intent.getStringExtra(EpgSyncJobService.SYNC_STATUS);
            if (EpgSyncJobService.SYNC_FINISHED.equals(status) || EpgSyncJobService.SYNC_ERROR.equals(status)) {
                //mStartSync = false;
                Log.d(TAG,"EpgSyncJobService.SYNC_FINISHED");
                //MGRMessage message = new MGRMessage(SYNC_FINISHED, 0 , "SYNC_FINISHED");
                String message = EPG_SYNC_STOPPED;
                sendMGRMessage(SYNC_FINISHED,0,0,message);
            } else if (EpgSyncJobService.SYNC_STARTED.equals(status)) {
                Log.d(TAG,"EpgSyncJobService.SYNC_STARTED");
                String message = EPG_SYNC_RUNNING;
                sendMGRMessage(SYNC_RUNNING,0,0,message);
            }
        }
    };

    @Override
    public void onDestroy() {
        super.onDestroy();
    }

    private void setChannelTypeFilter(String channelType) {
        Log.i(TAG, "setChannelTypeFilter channelType = " + channelType);
        EpgSyncJobService.setChannelTypeFilter(channelType);
    }

    private void startMonitoringSync() {
        //mStartSync = true;
        LocalBroadcastManager.getInstance(this).registerReceiver(mReceiver,
                new IntentFilter(EpgSyncJobService.ACTION_SYNC_STATUS_CHANGED));
    }

    private void stopMonitoringSync() {
        //mStartSync = false;
        LocalBroadcastManager.getInstance(this).unregisterReceiver(mReceiver);
    }

    private void updateChannelListAndCheckLcn(boolean needCheckLcn){
        JSONArray mServiceList  = getServiceList();
        int mFoundServiceNumber = getFoundServiceNumber();
        if (mFoundServiceNumber == 0 && mServiceList != null && mServiceList.length() > 0) {
            Log.d(TAG, "mFoundServiceNumber erro use mServiceList length = " + mServiceList.length());
            mFoundServiceNumber = mServiceList.length();
        }

        Bundle parameters = new Bundle();
        if (needCheckLcn) {
            parameters.putBoolean(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_LCN_CONFLICT, false);
        }

        Intent intent = new Intent(this, com.droidlogic.dtvkit.inputsource.DtvkitEpgSync.class);
        intent.putExtra("inputId", DTVKIT_INPUT_ID);
        intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_FROM, TAG);
        intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_CHANNEL, (mFoundServiceNumber > 0));
        intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_PARAMETERS, parameters);
        startService(intent);
    }

    private int getFoundServiceNumber() {
        int found = 0;
        try {
            JSONObject obj = DtvkitGlueClient.getInstance().request("Dvb.getNumberOfServices", new JSONArray());
            found = obj.getInt("data");
            Log.i(TAG, "getFoundServiceNumber found = " + found);
        } catch (Exception ignore) {
            Log.e(TAG, "getFoundServiceNumber Exception = " + ignore.getMessage());
        }
        return found;
    }

    private JSONArray getServiceList() {
        JSONArray result = null;
        try {
            JSONObject obj = DtvkitGlueClient.getInstance().request("Dvb.getListOfServices", new JSONArray());
            JSONArray services = obj.getJSONArray("data");
            result = services;
            Log.i(TAG, "getServiceList services = " + services.length());
            /*for (int i = 0; i < services.length(); i++) {
                JSONObject service = services.getJSONObject(i);
                //Log.i(TAG, "getServiceList service = " + service.toString());
            }*/
        } catch (Exception e) {
            Log.e(TAG, "getServiceList Exception = " + e.getMessage());
        }
        return result;
    }

    private void sendMGRMessage(int what,int arg1,int arg2,Object message) {
        if (mHandler != null) {
            mHandler.removeMessages(what);
            Message mess = mHandler.obtainMessage(what, arg1, arg2, message);
            boolean info = mHandler.sendMessageDelayed(mess, 0);
            Log.d(TAG, "sendMGRMessage info= " + info);
        }
    }

    private String actionBooking (String action, String data) {
        String result = null;

        Log.d(TAG, "actionBooking action = " + action + "| data = " + data);
        switch (action) {
            case "ADD_BOOKING":
                result = mDtvKitScheduleManager.addBooking(data);
                break;
            case "DELETE_BOOKING":
                mDtvKitScheduleManager.deleteBooking(data);
                break;
            case "GET_BOOKING_LIST":
                result = mDtvKitScheduleManager.getListOfBookings(data);
                break;
            default:
                Log.d(TAG, "actionBooking action error " + action);
                break;
        }
        Log.d(TAG, "actionBooking result = " + result);
        return result;
    }

    private void setRemGingaIgnoreAutoFlag(boolean gingaProp) {
        if (gingaProp)
            PropSettingManager.setProp(GINGA_IGNORE_AUTO_FLAG, "true");
        else
            PropSettingManager.setProp(GINGA_IGNORE_AUTO_FLAG, "false");
    }

    private boolean isSupportGinga() {
        return FeatureUtil.getFeatureSupportGinga() &&
            PropSettingManager.getBoolean(GINGA_AUTH_FLAG, true);
    }

    private String handleGingaAction(String action, Bundle data) {
        JSONObject jsonObject = new JSONObject();
        Log.d(TAG, "handleGingaAction " + action + "| data = " + data);
        if (isSupportGinga() == false) {
             Log.d(TAG, "not support handleGingaAction!");
            return jsonObject.toString();
        } else {
            if (null == mGingaSettingInteractive) {
                if (FeatureUtil.getFeatureSupportTunerFramework()) {
                    mGingaSettingInteractive = (GingaSettingInteractive) TIASGingaSetting.getInstance();
                } else {
                    mGingaSettingInteractive = (GingaSettingInteractive) GingaManager.getInstance();
                }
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

}
