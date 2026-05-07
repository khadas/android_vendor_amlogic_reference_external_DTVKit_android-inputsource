package org.droidlogic.dtvkit.ginga;

import android.app.Application;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.BroadcastReceiver;
import android.content.IntentFilter;
import android.graphics.Rect;
import android.graphics.Point;
import android.hardware.display.DisplayManager;
import android.media.tv.TvContract;
import android.media.tv.TvInputService.Session;
import android.media.tv.TvTrackInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Message;
import android.os.IBinder;
import android.os.RemoteException;
import android.support.v4.content.LocalBroadcastManager;
import android.text.TextUtils;
import android.util.Log;
import android.view.KeyEvent;
import android.view.Display;
import android.view.InputDevice;
import android.view.WindowManager;

import com.droidlogic.dtvkit.companionlibrary.model.Channel;
import com.droidlogic.dtvkit.companionlibrary.model.InternalProviderData;
import com.droidlogic.dtvkit.companionlibrary.utils.TvContractUtils;
import com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService;
import com.mirakulo.astrotv.ApplicationData;
import com.mirakulo.astrotv.GingaWebServicesClientData;
import com.mirakulo.astrotv.IAstrotvAllInterface;
import com.mirakulo.astrotv.IGingaApplicationListCallback;
import com.mirakulo.astrotv.IGingaWebServicesRegistryEventCallback;
import com.mirakulo.astrotv.TransportStream;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.droidlogic.dtvkit.DtvkitGlueClient;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Ginga manager astrotv aidl function
 */
public class GingaManager implements GingaModuleInteractive, GingaSettingInteractive {
    private final static String TAG = "GingaManager";
    private static final boolean DEBUG = true;
    private static final int GINGA_AUTH = 2;
    private static final int INDEX_FOR_MAIN = 0;
    private static final int GINGA_HANDLE_KEY = 1;
    private static final int INVALID_VALUE = -1;
    private static final int WAIT_MIRAKULO_PACKAGE_READY_COUNT = 40;
    private static final int WAIT_MIRAKULO_SERVICE_READY_COUNT_FOR_INITIAL = 40;
    private static final int WAIT_MIRAKULO_SERVICE_READY_COUNT = 10;
    private static final int MSG_GINGA_NOTIFY_SIGNAL_LOST    = 1;
    private static final int MSG_GINGA_NOTIFY_SIGNAL_RECOVER = 2;

    private static final  String GINGA_WATERMARK = "Amlogic-Ginga-Evaluation-Version";
    private static final String DTVKIT_INPUTID = "com.droidlogic.dtvkit.inputsource/.DtvkitTvInput/HW19";
    public static final String EVENT_GINGA_WEB_SERVICE_CHANGED = "event_ginga_web_service_changed";

    private Context mContext = null;
    private ContentResolver mContentResolver = null;
    private IAstrotvAllInterface mAstrotvService = null;
    private VendorFacadeImpl mVendorFacadeImpl = null;
    private GingaApplicationListCallbackImpl mGingaApplicationListCallback = null;
    private Channel mCurrentChannel = null;
    private Session mSession = null;
    //private Set mKeySets;
    private Set<Integer> mKeySets = new HashSet<>();
    //private TvTrackInfo mCurrentAudioTrack = null;
    //private TvTrackInfo mCurrentVideoTrack = null;
    private final Map<String, Channel> mCachedChannel = new HashMap<>();
    private final Map<Integer, GingaWebServicesClientData> mGingaWebServicesClientList = new HashMap<>();
    private HandlerThread mGingaWorkThread = null;
    private Handler mGingaWorkHandle = null;
    private boolean mServiceTuned = false;
    private boolean mGingaAuthority = false;
    private boolean longKeyPressed = false;

    private static final class MInstanceHolder {
        static final GingaManager mInstance = new GingaManager();
    }

    protected GingaManager() {
        Application app = getApplication();
        if (app != null && app.getApplicationContext() != null) {
            mContext = app.getApplicationContext();
        }
        assert(mContext != null);

        mVendorFacadeImpl = new VendorFacadeImpl(mContext, this);
        mGingaApplicationListCallback = new GingaApplicationListCallbackImpl(this);
        mContentResolver = mContext.getContentResolver();
        LocalBroadcastManager.getInstance(mContext).registerReceiver(mReceiver,
            new IntentFilter(EpgSyncJobService.ACTION_SYNC_STATUS_CHANGED));
        if (null == mAstrotvService) {
            if (false == bindService()) {
                Log.e(TAG, "create ginga manager and bindService failed, need try bind when launch ginga");
            }
        }
    }

    public static GingaManager getInstance() {
        return MInstanceHolder.mInstance;
    }

    public void gingaLaunch(Session session, IBinder windowToken, Rect frame, boolean ignoreAutoFlag) {
        Log.d(TAG, "initGingaManager ginga_ignore_auto=" + ignoreAutoFlag);
        if (null == mAstrotvService) {
            if (false == bindService()) {
                Log.e(TAG, "bindService failed, so can't launch ginga");
                return;
            }
        }
        if (!checkAndWaitServiceForInitialize()) {
            Log.e(TAG, "initGingaManager failed");
            return;
        }
        mCurrentChannel = null;
        try {
            initWorkThread();
            adaptScreenSize(frame);
            mGingaWebServicesClientList.clear();
            mAstrotvService.gingaTerminate();//add for small window and main window switch
            mSession = session;
            mGingaApplicationListCallback.setSession(session);
            mAstrotvService.setGraphicView(windowToken, frame);
            mAstrotvService.setVendorFacade(mVendorFacadeImpl);
            mAstrotvService.gingaLaunch();
            mAstrotvService.gingaWebServicesRegistry_setEventCallback(servicesRegistryEventCallback);
            mAstrotvService.gingaApplicationListRegisterEventCallback(mGingaApplicationListCallback);
            mAstrotvService.gingaDTVServiceTSListChange();
            mAstrotvService.gingaApplicationListSetIgnoreBroadcasterControlCodesFlag(ignoreAutoFlag);
            Log.d(TAG, "Ginga size width : " + frame.width() + " height : " + frame.height());
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    public void gingaTerminate() {
        Log.d(TAG, "gingaTerminate");
        if (!checkAndWaitService()) {
            return;
        }
        try {
            commandDispatch(GingaModuleInteractive.WATERMARK_HIDE, null);
            finalReleaseWorkThread();
            mSession = null;
            mGingaApplicationListCallback.setSession(null);
            mAstrotvService.gingaTerminate();
            //mCurrentAudioTrack = null;
            //mCurrentVideoTrack = null;
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    //call after tune channel success
    public void gingaServiceTuned(Channel tunedChannel) {
        Log.d(TAG, "gingaServiceTuned channelUri : " + tunedChannel);
        if (!checkAndWaitService()) {
            return;
        }

        mCurrentChannel = tunedChannel;
        TransportStream transportStream = changeChannelInfoToTransportStream(mCurrentChannel);
        try {
            if (null != mCurrentChannel) {
                mServiceTuned = true;
                mAstrotvService.gingaDTVServiceSelect(transportStream, mCurrentChannel.getServiceId());
            }
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    //call before tune channel
    public void gingaServiceUnTuned(Channel unTunedChannel, Channel tunedChannel) {
        if (DEBUG) Log.d(TAG, "gingaServiceUnselect gingaServiceUnselect : " + unTunedChannel +
            " tunedChannel : " + tunedChannel);
        if (!checkAndWaitService()) {
            return;
        }

        boolean tuneFlag = true;
        if (null != tunedChannel) {
            TransportStream unTuneTransportStream = changeChannelInfoToTransportStream(unTunedChannel);
            TransportStream tuneTransportStream = changeChannelInfoToTransportStream(tunedChannel);
            if ((null != unTuneTransportStream) && (null != tuneTransportStream)) {
                if (unTuneTransportStream.channelNumber == tuneTransportStream.channelNumber) {
                    tuneFlag = false;
                }
            }
        }

        try {
            mServiceTuned = false;
            mAstrotvService.gingaDTVServiceUnselect(tuneFlag, tuneFlag);
            commandDispatch(GingaModuleInteractive.WATERMARK_HIDE, null);//unTune channel clear watermark
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
        //mKeySets.clear(); //only rely on mirakulo to update keyset
    }

    // work around for AML remoter
    // Back in remoter, KeyCode is KEYCODE_CLEAR, mapping to KEYCODE_BACK
    // Exit in remoter, KeyCode is KEYCODE_BACK , mapping to KEYCODE_ESCAPE
    private int refactorKeyCode(int keyCode, KeyEvent event) {
        int code = keyCode;
        if (KeyEvent.KEYCODE_CLEAR == keyCode) {
            code = KeyEvent.KEYCODE_BACK;
        } else if (KeyEvent.KEYCODE_BACK == keyCode) {
            code = KeyEvent.KEYCODE_ESCAPE;
        }
        return code;
    }

    public boolean gingaOnKeyDown(int keyCode, KeyEvent event) {
        Log.d(TAG, "gingaOnKeyDown keyCode : " + keyCode + "mKeySets : " + mKeySets);
        if (!checkAndWaitService()) {
            return false;
        }
        if (mKeySets.contains(keyCode)
                || (!mKeySets.isEmpty() && KeyEvent.KEYCODE_CLEAR == keyCode)) {
            int refactorCode = keyCode;
            InputDevice device = InputDevice.getDevice(event.getDeviceId());
            if (device != null && device.getVendorId() == 1 && device.getProductId() == 1) {
                refactorCode = refactorKeyCode(keyCode, event);
            } else {
                if (KeyEvent.KEYCODE_BACK == keyCode) {
                    longKeyPressed = event.getRepeatCount() > 3;
                    // we need to diff long press or short press
                    return true;
                }
            }
            try {
                if (GINGA_HANDLE_KEY == mAstrotvService.gingaKeyPressed(refactorCode)) {
                    return true;
                }
            } catch (RemoteException e) {
                throw e.rethrowFromSystemServer();
            }
        }
        return false;
    }

    public boolean gingaOnKeyUp(int keyCode, KeyEvent event) {
        Log.d(TAG, "gingaOnKeyUp keyCode : " + keyCode);
        if (!checkAndWaitService()) {
            return false;
        }
        boolean doPressed = false;
        if (mKeySets.contains(keyCode)
                || (!mKeySets.isEmpty() && KeyEvent.KEYCODE_CLEAR == keyCode)) {
            int refactorCode = keyCode;
            InputDevice device = InputDevice.getDevice(event.getDeviceId());
            if (device != null && device.getVendorId() == 1 && device.getProductId() == 1) {
                refactorCode = refactorKeyCode(keyCode, event);
            } else {
                if (KeyEvent.KEYCODE_BACK == keyCode) {
                    doPressed = true;
                    if (longKeyPressed) {
                        refactorCode = KeyEvent.KEYCODE_ESCAPE;
                    }
                }
            }
            longKeyPressed = false;
            try {
                if (doPressed) {
                    Log.d(TAG, "gingaOnKeyUp doPressed : " + keyCode + "=>" + refactorCode);
                    mAstrotvService.gingaKeyPressed(refactorCode);
                }
                if (GINGA_HANDLE_KEY == mAstrotvService.gingaKeyReleased(refactorCode)) {
                    return true;
                }
            } catch (RemoteException e) {
                throw e.rethrowFromSystemServer();
            }
        }
        return false;

    }

    public void gingaNotifyTrackSelect(int type, TvTrackInfo track) {
        Log.d(TAG, "gingaNotifyTrackSelect type : " + type + " track : " + track);
        if (!checkAndWaitService()) {
            return;
        }

        int component_tag = INVALID_VALUE;
        if (null != track) {
            Bundle data = track.getExtra();
            component_tag = data.getInt("component_tag");
        }
/* GingaManager not save track info, only get track info from dtvkit
        if (TvTrackInfo.TYPE_AUDIO == type) {
            mCurrentAudioTrack = track;
        } else if (TvTrackInfo.TYPE_VIDEO == type) {
            mCurrentVideoTrack = track;
        }
*/
        Log.d(TAG, "gingaNotifyTrackSelect component_tag : " + component_tag + " type : " + type);
        try {
            if (INVALID_VALUE != component_tag) {
                mAstrotvService.gingaDTVServiceComponentSelect(component_tag);
            }
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    public void gingaNotifyTrackUnselect(int type) {
        Log.d(TAG, "gingaNotifyTrackUnselect type : " + type);
        if (!checkAndWaitService()) {
            return;
        }

        int component_tag = INVALID_VALUE;
        if (TvTrackInfo.TYPE_AUDIO == type) {
            component_tag = getCurrentSelectAudioComponentTag();
        } else if (TvTrackInfo.TYPE_VIDEO == type) {
            component_tag = getCurrentSelectVideoComponentTag();
        }
        Log.d(TAG, "gingaNotifyTrackUnselect component_tag : " + component_tag + " type : " + type);
        try {
            if (INVALID_VALUE != component_tag) {
                mAstrotvService.gingaDTVServiceComponentUnselect(component_tag);//do not call gingaDTVServiceComponentUnselect() as a result of AstroTV's own actions
            }
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    @Override
    public void gingaNotifyChannelUpdate() {
        Log.d(TAG, "gingaNotifyChannelUpdate start");

        if (!checkAndWaitService()) {
            return;
        }

        try {
            mAstrotvService.gingaDTVServiceTSListChange();
            Log.d(TAG, "gingaNotifyChannelUpdate end");
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    public void gingaSetServicesRegistryEventCallback(IGingaWebServicesRegistryEventCallback callback) {
        Log.d(TAG, "gingaSetServicesRegistryEventCallback");

        if (!checkAndWaitService()) {
            return;
        }
        try {
            mAstrotvService.gingaWebServicesRegistry_setEventCallback(callback);
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    @Override
    public boolean getGingaAutoStartFlag() {
        if (!checkAndWaitService()) {
            return false;
        }
        try {
            return mAstrotvService.gingaApplicationListGetIgnoreBroadcasterControlCodesFlag();
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    @Override
    public void setGingaAutoStartFlag(boolean ignoreAutoStart) {
        if (!checkAndWaitService()) {
            return;
        }
        try {
            Log.d(TAG, "setGingaAutoStartFlag ignoreAutoStart=" + ignoreAutoStart + "mServiceTuned =" + mServiceTuned);
            mAstrotvService.gingaApplicationListSetIgnoreBroadcasterControlCodesFlag(ignoreAutoStart);
            if (ignoreAutoStart) {
                if (mServiceTuned) {
                    //Stop running ginga app
                    gingaNotifySignalLost();
                }
            } else {
                if (mServiceTuned) {
                    //Restore ginga app running
                    gingaNotifySignalRecover();
                }
            }
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    @Override
    public List<Bundle> getGingaAppListInfo() {
        return mGingaApplicationListCallback.getGingaAppListInfo();
    }

    @Override
    public void startGingaAppByHandle(int handle) {
        if (!checkAndWaitService()) {
            return;
        }
        try {
            if (mGingaApplicationListCallback.isValidHandle(handle)) {
                mAstrotvService.gingaApplicationListStartApplication(handle);
            }
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    @Override
    public void stopGingaAppByHandle(int handle) {
        if (!checkAndWaitService()) {
            return;
        }
        try {
            if (mGingaApplicationListCallback.isValidHandle(handle)) {
                mAstrotvService.gingaApplicationListStopApplication(handle);
            }
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    @Override
    public void stopAllGingaApplications() {
        if (!checkAndWaitService()) {
            return;
        }
        try {
            mAstrotvService.gingaApplicationListStopAllApplications();
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    @Override
    public List<Bundle> getGingaWebServicesRegistryList() {
        List<Bundle> list = new ArrayList<>();
        if (!checkAndWaitService()) {
            return list;
        }
        try {
            mGingaWebServicesClientList.clear();
            GingaWebServicesClientData[] servicesClientData = mAstrotvService.gingaWebServicesRegistry_getEntries();
            if (servicesClientData != null) {
                for (GingaWebServicesClientData data : servicesClientData) {
                    Bundle bundle = new Bundle();
                    bundle.putInt("handle", data.handle);
                    bundle.putString("name", data.name);
                    bundle.putInt("status", data.status);
                    list.add(bundle);
                    mGingaWebServicesClientList.put(data.handle, data);
                }
            }
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
        return list;
    }

    @Override
    public void removeGingaWebServicesRegistryEntry(int handle) {
        if (!checkAndWaitService()) {
            return;
        }
        try {
            mAstrotvService.gingaWebServicesRegistry_removeEntry(handle);
            mGingaWebServicesClientList.remove(handle);
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    @Override
    public void updateGingaWebServicesRegistryEntryStatus(int handle, int status) {
        if (!checkAndWaitService()) {
            return;
        }
        try {
            mAstrotvService.gingaWebServicesRegistry_updateEntry(handle, status);
            if (mGingaWebServicesClientList.containsKey(handle)) {
                GingaWebServicesClientData g = mGingaWebServicesClientList.get(handle);
                g.status = status;
                mGingaWebServicesClientList.replace(handle, g);
            }
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    @Override
    public void gingaNotifySignalLost() {
        if (null != mGingaWorkHandle) {
            if (mGingaWorkHandle.hasMessages(MSG_GINGA_NOTIFY_SIGNAL_RECOVER)) {
                mGingaWorkHandle.removeMessages(MSG_GINGA_NOTIFY_SIGNAL_RECOVER);
            }
            mGingaWorkHandle.removeMessages(MSG_GINGA_NOTIFY_SIGNAL_LOST);
            mGingaWorkHandle.sendEmptyMessageDelayed(MSG_GINGA_NOTIFY_SIGNAL_LOST, 1000);
        }
    }

    @Override
    public void setGingaVisible(boolean flag) {
        if (DEBUG) Log.d(TAG, "setGingaVisible flag : " + flag);
        if (!checkAndWaitService()) {
            return;
        }
        try {
            mAstrotvService.gingaSetVisible(flag);
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    public void gingaNotifySignalRecover() {
        if (null != mGingaWorkHandle) {
            if (mGingaWorkHandle.hasMessages(MSG_GINGA_NOTIFY_SIGNAL_LOST)) {
                mGingaWorkHandle.removeMessages(MSG_GINGA_NOTIFY_SIGNAL_LOST);
            }
            mGingaWorkHandle.removeMessages(MSG_GINGA_NOTIFY_SIGNAL_RECOVER);
            mGingaWorkHandle.sendEmptyMessageDelayed(MSG_GINGA_NOTIFY_SIGNAL_RECOVER, 1000);
        }
    }

    public Bundle commandDispatch(int action, Bundle data) {
        if (DEBUG) Log.d(TAG, "commandDispatch action : " + action);
        Bundle bundle = new Bundle();
        switch (action) {
            case GingaModuleInteractive.GET_TRANSFER_STREAMS:
                bundle.putParcelableArray("result", getISDBTransportStreamArray());
                break;
            case GingaModuleInteractive.UPDATE_KEY_SETS:{
                    mKeySets.clear();
                    int[] keySetsArray = data.getIntArray("key_set");
                    for (int keyCode : keySetsArray) {
                        mKeySets.add(keyCode);
                    }
                }
                //mKeySets = Collections.singleton(data.getIntArray("key_set"));
                break;
            case GingaModuleInteractive.GET_ACTIVE_SERVICE:
                if (mCurrentChannel != null) {
                    bundle.putInt("result", mCurrentChannel.getServiceId());
                } else {
                    bundle.putInt("result", INVALID_VALUE);
                }
                break;
            case GingaModuleInteractive.GET_ACTIVE_COMPONENTS:
                int[] tags = new int[2];
                tags[0] = getCurrentSelectAudioComponentTag();
                tags[1] = getCurrentSelectVideoComponentTag();
                bundle.putIntArray("result", tags);
                break;
            case GingaModuleInteractive.SELECT_TS:
                if (mSession != null) {
                    data.putBoolean("from_ginga", true);
                    TransportStream ts = data.getParcelable("ts");
                    if (ts == null) {
                        Log.e(TAG, "Null TransportStream");
                        return bundle;
                    }
                    String unique = ts.networkId + "-" + data.getInt("serviceId");
                    Channel channel = mCachedChannel.get(unique);
                    Log.d(TAG, "tune unique :" + unique + " channel :" + channel);
                    if (channel == null) {
                        Log.e(TAG, "cannot find " + unique);
                        return bundle;
                    }
                    mSession.onTune(TvContract.buildChannelUri(channel.getId()), data);
                }
                break;
            case GingaModuleInteractive.CANCEL_TS:
                if (mSession != null) {
                    data.putBoolean("cancel", true);
                    data.putBoolean("from_ginga", true);
                    TransportStream ts = data.getParcelable("ts");
                    if (ts == null) {
                        Log.e(TAG, "Null TransportStream");
                        return bundle;
                    }
                    String unique = ts.networkId + "-" + data.getInt("serviceId");
                    Channel channel = mCachedChannel.get(unique);
                    if (channel == null) {
                        Log.e(TAG, "cannot find " + unique);
                        return bundle;
                    }
                    mSession.onTune(TvContract.buildChannelUri(channel.getId()), data);
                }
                break;
            case GingaModuleInteractive.WATERMARK_HIDE://every tune channel clear watermark
                try {
                    if ((!mGingaAuthority) && (null != mAstrotvService)) {
                        mAstrotvService.setWatermark(null);
                    }
                } catch (RemoteException e) {
                    throw e.rethrowFromSystemServer();
                }
                break;
            case GingaModuleInteractive.WATERMARK_SHOW://load ginga app show watermark
                try {
                    if ((!mGingaAuthority) && (null != mAstrotvService)) {
                        mAstrotvService.setWatermark(GINGA_WATERMARK);
                    }
                } catch (RemoteException e) {
                    throw e.rethrowFromSystemServer();
                }
                break;
            default:
                break;
        }
        return bundle;
    }

    private void sendGingaWebServicesChgEvent() {
        if (mSession != null) {
            Bundle b = new Bundle();
            b.putInt("size", mGingaWebServicesClientList.size());
            mSession.notifySessionEvent(EVENT_GINGA_WEB_SERVICE_CHANGED, b);
        }
    }

    private final IGingaWebServicesRegistryEventCallback servicesRegistryEventCallback = new IGingaWebServicesRegistryEventCallback.Stub() {
        @Override
        public void callback(int event, GingaWebServicesClientData gwsc) throws RemoteException {
            if (gwsc == null) {
                Log.d(TAG, "servicesRegistryEvent:" + event + " gwsc=null, return!");
                return;
            } else {
                Log.d(TAG, "servicesRegistryEvent:" + event);
            }
            if (event == IGingaWebServicesRegistryEventCallback.GINGA_WEB_SERVICES_REGISTRY_EVENT_ADDED) {
                mGingaWebServicesClientList.put(gwsc.handle, gwsc);
                sendGingaWebServicesChgEvent();
            } else if (event == IGingaWebServicesRegistryEventCallback.GINGA_WEB_SERVICES_REGISTRY_EVENT_UPDATED) {
                if (mGingaWebServicesClientList.containsKey(gwsc.handle)) {
                    mGingaWebServicesClientList.replace(gwsc.handle, gwsc);
                    sendGingaWebServicesChgEvent();
                 }
            } else if (event == IGingaWebServicesRegistryEventCallback.GINGA_WEB_SERVICES_REGISTRY_EVENT_REMOVED) {
                mGingaWebServicesClientList.remove(gwsc.handle);
                sendGingaWebServicesChgEvent();
            }
        }
    };

    private boolean checkAndWaitPackageManager(Intent intent) {
        int count = WAIT_MIRAKULO_PACKAGE_READY_COUNT;
        String target_package = "com.mirakulo.astrotv.service";
        PackageManager packageManager = mContext.getPackageManager();
        ResolveInfo info;

        synchronized (this) {
            do {
                info = packageManager.resolveService(intent, 0);
                if (null != info) {
                    Log.w(TAG,"wait " + (WAIT_MIRAKULO_PACKAGE_READY_COUNT - count) * 100  + "ms found " + target_package);
                    return true;
                } else {
                    try {
                        Thread.sleep(100L);
                    } catch (InterruptedException ignored) {
                    }
                }
                count--;
            } while (count > 0);
        }
        Log.w(TAG,"wait " + (WAIT_MIRAKULO_PACKAGE_READY_COUNT - count) * 100  + "ms not found " + target_package);
        return false;
    }

    /**
     * @hide
     */
    private boolean bindService() {
        Log.d(TAG, "bindService()");
        String target_package = "com.mirakulo.astrotv.service";
        String target_component = target_package + ".AstroTVService";
        Intent intent = new Intent();
        intent.setClassName(target_package, target_component);

        if (checkAndWaitPackageManager(intent) == false) {
            Log.e(TAG, "Can't find " + "AstroTVService");
            return false;
        }
        boolean isRemoteBound = mContext.bindService(intent, Context.BIND_AUTO_CREATE, Runnable::run, serConn);
        Log.d(TAG, "bindService isRemoteBound : " + isRemoteBound);
        if (isRemoteBound) {
            checkAndWaitServiceForInitialize();
        }
        return isRemoteBound;
    }

    /**
     * @hide
     */
    private Application getApplication() {
        try {
            return (Application) Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication").invoke(null, (Object[]) null);
        } catch (Exception e) {
            Log.e(TAG, "get Application failed");
        }
        return null;
    }

    /**
     * @hide
     * wait for ginga Astrotv Service initialize need 40S
     */
    private boolean checkAndWaitServiceForInitialize() {
        int count = WAIT_MIRAKULO_SERVICE_READY_COUNT_FOR_INITIAL;
        synchronized (this) {
            do {
                if (null != mAstrotvService) {
                    if (count != WAIT_MIRAKULO_SERVICE_READY_COUNT_FOR_INITIAL)
                        Log.w(TAG, "wait initialize " + (WAIT_MIRAKULO_SERVICE_READY_COUNT_FOR_INITIAL - count) * 100  + "ms Ginga Service available");
                    return true;
                } else {
                    try {
                        Thread.sleep(100L);
                    } catch (InterruptedException ignored) {
                    }
                }
                count--;
            } while (count > 0);
        }
        Log.e(TAG,"wait initialize " + (WAIT_MIRAKULO_SERVICE_READY_COUNT_FOR_INITIAL - count) * 100  + "ms Ginga Service not available");
        return false;
    }

    /**
     * @hide
     * protect to call ginga function only need wait for 10s, because UI call this in main thread.
     */
    private boolean checkAndWaitService() {
        int count = WAIT_MIRAKULO_SERVICE_READY_COUNT;
        synchronized (this) {
            do {
                if (null != mAstrotvService) {
                    if (count != WAIT_MIRAKULO_SERVICE_READY_COUNT)
                        Log.w(TAG, "wait " + (WAIT_MIRAKULO_SERVICE_READY_COUNT - count) * 100  + "ms Ginga Service available");
                    return true;
                } else {
                    try {
                        Thread.sleep(100L);
                    } catch (InterruptedException ignored) {
                    }
                }
                count--;
            } while (count > 0);
        }
        Log.e(TAG, "wait " + (WAIT_MIRAKULO_SERVICE_READY_COUNT - count) * 100  + "ms Ginga Service not available");
        return false;
    }

    private TransportStream changeChannelInfoToTransportStream(Channel channel) {
        if (null == channel) {
            return null;
        }
        TransportStream transportStream = new TransportStream();
        transportStream.privateId = (int)channel.getId();
        transportStream.tsId = channel.getTransportStreamId();
        transportStream.networkId = channel.getOriginalNetworkId();
        transportStream.channelNumber = freq2pcn(channel);
        /*
        if (null != channel.getInternalProviderData()) {
            try {
                String displayNumber = (String)channel.getInternalProviderData().get("raw_displaynumber");
                transportStream.channelNumber = Integer.parseInt(displayNumber);
            } catch (Exception e) {
                Log.e(TAG, "transportStream get display number error e : " + e);
            }
        }*/
        if (DEBUG) Log.d(TAG, "transportStream privateId : " + transportStream.privateId
                + " tsId :  " + transportStream.tsId
                + " networkId : " + transportStream.networkId
                + " channelNumber : " + transportStream.channelNumber);
        return transportStream;
    }

    private TransportStream[] getISDBTransportStreamArray() {
        Log.d(TAG, "getISDBTransportStreamArray");

        Map<Integer, TransportStream> isdbTransportMap = new HashMap<>();
        List<Channel> channelList = TvContractUtils.getChannels(mContentResolver, DTVKIT_INPUTID);
        mCachedChannel.clear();
        for (Channel channel : channelList) {
            if (channel.getType().contains(TvContract.Channels.TYPE_ISDB_T)) {
                TransportStream ts = changeChannelInfoToTransportStream(channel);
                if ((null != ts) && (!isdbTransportMap.containsKey(ts.channelNumber))) {
                    isdbTransportMap.put(ts.channelNumber, ts);
                } else {
                    Log.d(TAG, "same frequency channel only need one ts instance");
                }
                String key = ts.networkId + "-" + channel.getServiceId();
                Log.d(TAG, "save channel key : " + key + " channel : " + channel);
                mCachedChannel.put(ts.networkId + "-" + channel.getServiceId(), channel);
            }
        }
        int size = isdbTransportMap.size();
        //TransportStream[] transportStreams = new TransportStream[size];
        Collection<TransportStream> transportStreamValues = isdbTransportMap.values();
        TransportStream[] transportStreams = transportStreamValues.toArray(new TransportStream[size]);
        Log.d(TAG, "gingaNotifyChannelUpdate transportStream size = " + size + " CachedChannel size :" + mCachedChannel.size());
        return transportStreams;
    }

    private int getChannelFreq(Channel channel) {
        int freq = 0;
        if (channel != null && channel.getInternalProviderData() != null) {
            freq = channel.getInternalProviderData().getInt("frequency");
        }
        return freq;
    }

    private int freq2pcn(Channel channel) {
        int freq = getChannelFreq(channel);
        int channelNumber = 0;
        Log.d(TAG, "freq : " + freq);
        if (0 != freq) {
            int mhz = (int) freq/1000000;
            if (mhz >= 57 && mhz <= 69) { // 2-4
                channelNumber =  2 + (mhz - 57) / 6;
            } else if (mhz >= 79 && mhz <= 85) { // 5,6
                channelNumber =  2 + (mhz - 57) / 6;
            } else if (mhz >= 177 && mhz <= 213) { // 7-13
                channelNumber =  7 + (mhz - 177) / 6;
            } else if (mhz >= 473 && mhz <= 803) { // 14-69
                channelNumber =  14 + (mhz - 473) / 6;
            }
        }
        Log.d(TAG, "channelNumber : " + channelNumber);
        return channelNumber;
    }

    private int getCurrentSelectVideoComponentTag() {
        int component_tag = INVALID_VALUE;;
        try {
            JSONArray args = new JSONArray();
            args.put(INDEX_FOR_MAIN);
            JSONArray videoStreams = DtvkitGlueClient.getInstance().request("Player.getListOfVideoStreams", args).getJSONArray("data");
            for (int i = 0; i < videoStreams.length(); i++) {
                JSONObject videoStream = videoStreams.getJSONObject(i);
                if (videoStream.optBoolean("selected")) {
                    component_tag = videoStream.optInt("ComponentTag");
                    if (DEBUG) Log.d(TAG, "getCurrentSelectVideo component_tag = " + component_tag);
                    break;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "getCurrentSelectVideoComponentTag Exception = " + e.getMessage());
        }
        return component_tag;
    }

    private int getCurrentSelectAudioComponentTag() {
        int component_tag = INVALID_VALUE;
        try {
            JSONArray args = new JSONArray();
            args.put(INDEX_FOR_MAIN);
            JSONArray audioStreams = DtvkitGlueClient.getInstance().request("Player.getListOfAudioStreams", args).getJSONArray("data");
            for (int i = 0; i < audioStreams.length(); i++) {
                JSONObject audioStream = audioStreams.getJSONObject(i);
                if (audioStream.optBoolean("selected")) {
                    component_tag = audioStream.optInt("ComponentTag");
                    if (DEBUG) Log.d(TAG, "getCurrentSelectAudio component_tag = " + component_tag);
                    break;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "getCurrentSelectAudioComponentTag Exception = " + e.getMessage());
        }
        return component_tag;
    }

    private int getDefaultVideoComponentTag() {
        int component_tag = INVALID_VALUE;;
        try {
            JSONArray args = new JSONArray();
            args.put(INDEX_FOR_MAIN);
            JSONArray videoStreams = DtvkitGlueClient.getInstance().request("Player.getListOfVideoStreams", args).getJSONArray("data");
            if (0 < videoStreams.length()) {
                JSONObject videoStream = videoStreams.getJSONObject(0);
                if (null != videoStream) {
                    component_tag = videoStream.optInt("ComponentTag");
                    if (DEBUG) Log.d(TAG, "getDefaultVideoComponentTag component_tag = " + component_tag);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "getDefaultVideoComponentTag Exception = " + e.getMessage());
        }
        return component_tag;
    }

    private void notifyGingaSignalLost() {
        if (!checkAndWaitService()) {
            return;
        }
        try {
            mAstrotvService.gingaDTVServiceUnselect(true, true);
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    private void notifyGingaSignalRecover() {
        if (!checkAndWaitService()) {
            return;
        }
        if (null == mCurrentChannel) {
            Log.e(TAG, "notifyGingaSignalRecover error CurrentChannel is null");
            return;
        }
        TransportStream transportStream = changeChannelInfoToTransportStream(mCurrentChannel);
        try {
            if (null != mCurrentChannel) {
                mAstrotvService.gingaDTVServiceSelect(transportStream, mCurrentChannel.getServiceId());
            }
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    private void initWorkThread() {
        mGingaWorkThread = new HandlerThread("GingaManagerThread");
        mGingaWorkThread.start();
        mGingaWorkHandle = new Handler(mGingaWorkThread.getLooper(), (msg) -> {
            Log.d(TAG, "mGingaWorkHandle [[[:" + msg.what);
            if (mGingaWorkThread == null || !mGingaWorkThread.isAlive()) {
                Log.w(TAG, "GingaManagerThread not work-");
                return true;
            }
            switch (msg.what) {
                case MSG_GINGA_NOTIFY_SIGNAL_LOST: {
                    notifyGingaSignalLost();
                    break;
                }
                case MSG_GINGA_NOTIFY_SIGNAL_RECOVER:{
                    notifyGingaSignalRecover();
                    break;
                }
                default:
                    Log.d(TAG, "GingaWorkHandle message error : " + msg.what);
            }
            Log.d(TAG, "mGingaWorkHandle " + msg.what + " done]]]");
            return true;
        });
    }

    private void adaptScreenSize(Rect frame) {
        if ((null != mContext) && (null != frame)) {
            DisplayManager displayManager = (DisplayManager) mContext.getSystemService(Context.DISPLAY_SERVICE);
            Display display = displayManager.getDisplay(Display.DEFAULT_DISPLAY);
            Point size = new Point();
            display.getSize(size);
            Log.d(TAG, "display size.x :" + size.x + " size.y : " + size.y +
                " Rect width : " + frame.width() + " height : " + frame.height());
            int gingaWidth = frame.width() >= size.x ? frame.width() : size.x;
            int gingaHeight = frame.height() >= size.y ? frame.height() : size.y;
            frame.set(0, 0, gingaWidth, gingaHeight);
        } else {
            Log.d(TAG, "adaptScreenSize error context or frame is null");
        }
    }

    private synchronized void finalReleaseWorkThread() {
        Log.d(TAG, "finalReleaseWorkThread");
        if (mGingaWorkHandle != null) {
            mGingaWorkHandle.removeCallbacksAndMessages(null);
            mGingaWorkHandle = null;
        }
        if (null != mGingaWorkThread) {
            mGingaWorkThread.quitSafely();
            mGingaWorkThread = null;
        }
    }

    private final ServiceConnection serConn = new ServiceConnection() {
        public void onServiceDisconnected(ComponentName componentName) {
            Log.d(TAG, "disconnect " + componentName);
        }

        public void onServiceConnected(ComponentName componentName, IBinder service) {
            mAstrotvService = IAstrotvAllInterface.Stub.asInterface(service);
            getGingaAuthority();
            Log.d(TAG, "connect " + componentName);
        }

        @Override
        public void onBindingDied(ComponentName name) {
            Log.w(TAG, "died " + name);
            mAstrotvService = null;
            bindService();
        }
    };

    private void getGingaAuthority() {
        int gingaAuth = 0;
        try {
            JSONArray args = new JSONArray();
            args.put(GINGA_AUTH);
            JSONObject result = DtvkitGlueClient.getInstance().request("Isdbt.gingaAuthority", args);
            gingaAuth = result.getInt("data");
        } catch (Exception e) {
            Log.e(TAG, "getGingaAuthority = " + e.getMessage());
        }
        mGingaAuthority = (gingaAuth == 2 ? true : false);
    }

    private final BroadcastReceiver mReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, final Intent intent) {
            if (intent == null) {
                return;
            }
            String status = intent.getStringExtra(EpgSyncJobService.SYNC_STATUS);
            Log.d(TAG, "EpgSyncJobService status:  " + status);
            if ((EpgSyncJobService.SYNC_FINISHED.equals(status)) || (EpgSyncJobService.SYNC_ERROR.equals(status))) {
                String from = intent.getStringExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_FROM);
                Log.d(TAG, "EpgSyncJobService from:  " + from);
                if (TextUtils.equals("DvbUpdatedChannel", from)
                    || TextUtils.equals("TVStatusChanged", from)) {
                    if (TvContract.Channels.TYPE_ISDB_T.equals(EpgSyncJobService.getChannelTypeFilter()) && (null != mAstrotvService)) {
                        try{
                            gingaNotifyChannelUpdate();
                        } catch (Exception e) {
                            Log.e(TAG, "gingaDTVServiceTSListChange error e : " + e);
                        }
                    } else {
                        Log.d(TAG, "EpgSyncJobService SYNC_FINISHED but not send gingaDTVServiceTSListChange");
                    }
                }
            }
        }
    };
}
