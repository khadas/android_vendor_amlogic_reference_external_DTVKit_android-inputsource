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
import java.util.concurrent.Executor;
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
public class TIASGingaSetting implements GingaSettingInteractive, GingaModuleInteractive {
    private final static String TAG = "TIASGingaSetting";
    private static final boolean DEBUG = true;

    private static final int WAIT_MIRAKULO_PACKAGE_READY_COUNT = 80;
    private static final int WAIT_MIRAKULO_SERVICE_READY_COUNT_FOR_INITIAL = 40;
    private static final int WAIT_MIRAKULO_SERVICE_READY_COUNT = 10;

    private Context mContext = null;
    private ContentResolver mContentResolver = null;
    private Executor mExecutor = Runnable::run;
    private IAstrotvAllInterface mAstrotvService = null;
    private VendorFacadeImpl mVendorFacadeImpl = null;
    private GingaApplicationListCallbackImpl mGingaApplicationListCallback = null;
    private volatile boolean mIsRemoteBound = false;

    private static final class MInstanceHolder {
        static final TIASGingaSetting mInstance = new TIASGingaSetting();
    }

    protected TIASGingaSetting() {
        Application app = getApplication();
        if (app != null && app.getApplicationContext() != null) {
            mContext = app.getApplicationContext();
        }
        assert(mContext != null);
        mGingaApplicationListCallback = new GingaApplicationListCallbackImpl(this);
    }

    public static TIASGingaSetting getInstance() {
        return MInstanceHolder.mInstance;
    }

    public void bindService() {
        Log.d(TAG, "bindService()");
        Intent intent = new Intent("com.mirakulo.service.AstroTvPlugin");
        intent.setPackage("com.mirakulo.tias");
        try {
            if (null == mAstrotvService) {
                mIsRemoteBound = mContext.bindService(intent, Context.BIND_AUTO_CREATE, mExecutor, serConn);
                Log.d(TAG, "bindService isRemoteBound : " + mIsRemoteBound);
            } else {
                Log.d(TAG, "not need bind again ");
            }
        } catch (Exception e) {
            Log.e(TAG, "Exception : " + e);
        }
    }

    public void unBindService() {
        Log.d(TAG, "unBindService()");
        if (null != mAstrotvService) {
            mContext.unbindService(serConn);
            mAstrotvService = null;
            mIsRemoteBound = false;
        }
    }

    @Override
    public boolean getGingaAutoStartFlag() {
        boolean flag = false;
        if (null == mAstrotvService) {
            Log.e(TAG, "not bind ginga service");
            return flag;
        }
        try {
            flag =  mAstrotvService.gingaApplicationListGetIgnoreBroadcasterControlCodesFlag();
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
        if (DEBUG) Log.d(TAG, "get ignoreAutoStart : " + flag);
        return flag;
    }

    @Override
    public void setGingaAutoStartFlag(boolean ignoreAutoStart) {
        if (null == mAstrotvService) {
            Log.e(TAG, "not bind ginga service");
            return;
        }
        try {
            Log.d(TAG, "set ignoreAutoStart : " + ignoreAutoStart);
            mAstrotvService.gingaApplicationListSetIgnoreBroadcasterControlCodesFlag(ignoreAutoStart);
            getGingaAutoStartFlag();
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    @Override
    public List<Bundle> getGingaWebServicesRegistryList() {
        if (null == mAstrotvService) {
            Log.e(TAG, "not bind ginga service");
            return null;
        }
        List<Bundle> list = new ArrayList<>();
        try {
            GingaWebServicesClientData[] servicesClientData = mAstrotvService.gingaWebServicesRegistry_getEntries();
            if (servicesClientData != null) {
                for (GingaWebServicesClientData data : servicesClientData) {
                    Bundle bundle = new Bundle();
                    bundle.putInt("handle", data.handle);
                    bundle.putString("name", data.name);
                    bundle.putInt("status", data.status);
                    list.add(bundle);
                }
            }
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
        return list;
    }

    @Override
    public void removeGingaWebServicesRegistryEntry(int handle) {
        if (null == mAstrotvService) {
            Log.e(TAG, "not bind ginga service");
            return;
        }
        try {
            mAstrotvService.gingaWebServicesRegistry_removeEntry(handle);
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    @Override
    public void updateGingaWebServicesRegistryEntryStatus(int handle, int status) {
        if (null == mAstrotvService) {
            Log.e(TAG, "not bind ginga service");
            return;
        }
        try {
            mAstrotvService.gingaWebServicesRegistry_updateEntry(handle, status);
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
        if (null == mAstrotvService) {
            Log.e(TAG, "not bind ginga service");
            return;
        }
        try {
            Log.d(TAG, "startGingaAppByHandle : " + handle);
            if (mGingaApplicationListCallback.isValidHandle(handle)) {
                mAstrotvService.gingaApplicationListStartApplication(handle);
            }
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    @Override
    public void stopGingaAppByHandle(int handle) {
        if (null == mAstrotvService) {
            Log.e(TAG, "not bind ginga service");
            return;
        }
        try {
            Log.d(TAG, "stopGingaAppByHandle : " + handle);
            if (mGingaApplicationListCallback.isValidHandle(handle)) {
                mAstrotvService.gingaApplicationListStopApplication(handle);
            }
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    };

    @Override
    public void stopAllGingaApplications() {
        if (null == mAstrotvService) {
            Log.e(TAG, "not bind ginga service");
            return;
        }

        try {
            Log.d(TAG, "stopAllGingaApplications");
            mAstrotvService.gingaApplicationListStopAllApplications();
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    public void setWindowTokenToGinga(IBinder windowToken, Rect frame) {
        if (!checkAndWaitServiceForInitialize()) {
            Log.e(TAG, "bind ginga service failed");
        }

        if (null == mAstrotvService) {
            Log.e(TAG, "not bind ginga service");
            return;
        }
        try {
            Log.d(TAG, "setWindowTokenToGinga : " + windowToken);
            mAstrotvService.setGraphicView(windowToken, frame);
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    /**
     * @hide
     * wait for ginga Astrotv Service initialize need 40S
     */
    private boolean checkAndWaitServiceForInitialize() {
        int count = WAIT_MIRAKULO_SERVICE_READY_COUNT_FOR_INITIAL;
        if (false == mIsRemoteBound) {
            Log.e(TAG, "AstroTvPlugin is not bind");
            return false;
        }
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

    private final ServiceConnection serConn = new ServiceConnection() {
        public void onServiceDisconnected(ComponentName componentName) {
            Log.d(TAG, "disconnect " + componentName);
        }

        public void onServiceConnected(ComponentName componentName, IBinder service) {
            Log.d(TAG, "connect " + componentName);
            mAstrotvService = IAstrotvAllInterface.Stub.asInterface(service);
            try {
                mAstrotvService.gingaApplicationListRegisterEventCallback(mGingaApplicationListCallback);
            } catch (RemoteException e) {
                throw e.rethrowFromSystemServer();
            }
        }

        @Override
        public void onBindingDied(ComponentName name) {
            Log.w(TAG, "died " + name);
            mAstrotvService = null;
            bindService();
        }
    };
}
