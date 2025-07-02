package com.droidlogic.dtvkit.inputsource.service;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.ResultReceiver;
import android.os.RemoteCallbackList;
import android.os.RemoteException;
import android.util.Log;

import com.amlogic.hbbtv.opapp.OpAppManager;
import com.amlogic.hbbtv.opapp.OpAppManager.DiscoveryCallback;
import com.amlogic.hbbtv.opapp.OpAppManager.InstallCallback;
import com.amlogic.hbbtv.opapp.OpAppManager.UninstallCallback;
import com.droidlogic.dtvkit.IOpAppServiceBinder;

import java.util.List;

import org.droidlogic.dtvkit.DtvkitGlueClient;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class OpAppService extends Service {
    private static final String TAG = "OpAppService";

    private static final int OPAPP_RESULT_CODE_SET_CONFIG        = 0;
    private static final int OPAPP_RESULT_CODE_GET_INSTALL_OPAPP = 1;
    private static final int OPAPP_RESULT_CODE_DISCOVER          = 2;
    private static final int OPAPP_RESULT_CODE_INSTALL           = 3;
    private static final int OPAPP_RESULT_CODE_UNINSTALL         = 4;
    private static final String OPAPP_URI_PREFIEX = "hbbtv-package://";

//    private HandlerThread mWorkHandlerThread = null;
//    private Handler mWorkHandle = null;
    private OpAppManager mOpAppManager = null;

    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "onCreate");
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.d(TAG, "onDestroy");
    }

    @Override
    public IBinder onBind(Intent intent) {
        Log.d(TAG, "onBind");
        if (null == mOpAppManager) {
           mOpAppManager = OpAppManager.getInstance(this);
        }
        return new OpAppServiceBinder();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        Log.d(TAG, "onUnbind");
        if (null != mOpAppManager) {
            mOpAppManager = null;
        }
        return super.onUnbind(intent);
    }

    private class OpAppServiceBinder extends IOpAppServiceBinder.Stub {

        @Override
        public void setConfig(Bundle config, ResultReceiver receiver) throws RemoteException {
            Log.d(TAG, "setConfig");

            if ((null == config) || (null == receiver)) {
                Log.e(TAG, "input parameter error");
                return;
            }
            boolean opAppFlag = config.getBoolean("enable", false);
            String countryCode = config.getString("country", null);
            Bundle[] appArray = (Bundle[])config.getParcelableArray("supportedOpApps");

            if ((null != appArray) && (0 != appArray.length)) {
                try {
                    JSONArray jsonAppArray = new JSONArray();
                    for (Bundle data : appArray) {
                        JSONObject appInfo = new JSONObject();
                        appInfo.put("orgId", data.getInt("orgId"));
                        appInfo.put("appId", data.getInt("appId"));
                        appInfo.put("protocol", data.getString("protocol"));
                        jsonAppArray.put(appInfo);
                    }
                    Log.d(TAG, "setConfig app info : " + jsonAppArray);
                    mOpAppManager.setConfig(jsonAppArray.toString(), result->{
                        Log.d(TAG, "setConfig result : " + result);
                        commonResponse(receiver, result.toString(), OPAPP_RESULT_CODE_SET_CONFIG);
                    });

                } catch (Exception e) {
                    Log.e(TAG, "setConfig Exception : " + e.getMessage());
                }
            }
        }

        @Override
        public void getInstalledOpApps(ResultReceiver receiver) throws RemoteException {
            Log.d(TAG, "getInstalledOpApps");

            if (null == receiver) {
                Log.e(TAG, "input parameter error");
                return;
            }
            mOpAppManager.getInstalledOpApps(result->{
                Log.d(TAG, "OpApp get Installed OpApps result : " + result);
                appArrayResponse(receiver, result.toString(), OPAPP_RESULT_CODE_GET_INSTALL_OPAPP);
            });
        }

        @Override
        public void discover(ResultReceiver receiver) throws RemoteException {
            int resultCode = 0;
            Bundle resultData = new Bundle();
            Log.d(TAG, "discover :" + receiver);

            if (null == receiver) {
                Log.e(TAG, "input parameter error");
                return;
            }
            mOpAppManager.discovery(result->{
                Log.d(TAG, "OpApp discover result : " + result);
                appArrayResponse(receiver, result.toString(), OPAPP_RESULT_CODE_DISCOVER);
            });
        }

        @Override
        public void install(Bundle opApp, ResultReceiver receiver) throws RemoteException {
            Log.d(TAG, "install");

            if ((null == opApp) || (null == receiver)) {
                Log.e(TAG, "input parameter error");
                return;
            }

            //hbbtv-package://appid.orgid
            int orgId = opApp.getInt("orgId");
            int appId = opApp.getInt("appId");
            String protocol = opApp.getString("protocol");
            Log.d(TAG, "install orgId : " + orgId + " appId : " + appId + " protocol : " + protocol);
            try {
                JSONObject installOpappJson = new JSONObject();
                installOpappJson.put("orgId", orgId);
                installOpappJson.put("appId", appId);
                installOpappJson.put("protocol", protocol);
                mOpAppManager.install(installOpappJson.toString(), result->{
                    Log.d(TAG, "install result :" + result);
                    commonResponse(receiver, result.toString(), OPAPP_RESULT_CODE_INSTALL);
                });
            } catch (Exception e) {
                Log.e(TAG, "install Exception : " + e.getMessage());
            }
        }

        @Override
        public void uninstall(Bundle opApp, ResultReceiver receiver) throws RemoteException {
            Log.d(TAG, "uninstall");

            if ((null == opApp) || (null == receiver)) {
                Log.e(TAG, "input parameter error");
                return;
            }
            //hbbtv-package://appid.orgid
            int orgId = opApp.getInt("orgId");
            int appId = opApp.getInt("appId");
            String protocol = opApp.getString("protocol");
            Log.d(TAG, "uninstall orgId : " + orgId + " appId : " + appId + " protocol : " + protocol);
            try {
                JSONObject uninstallOpAppJson = new JSONObject();
                uninstallOpAppJson.put("orgId", orgId);
                uninstallOpAppJson.put("appId", appId);
                uninstallOpAppJson.put("protocol", protocol);
                mOpAppManager.uninstall(uninstallOpAppJson.toString(), result->{
                    Log.d(TAG, "uninstall result :" + result);
                    commonResponse(receiver, result.toString(), OPAPP_RESULT_CODE_UNINSTALL);
                });
            } catch (Exception e) {
                Log.e(TAG, "install Exception : " + e.getMessage());
            }
        }
    }
/*
    private void initWorkThread() {
        mWorkHandlerThread = new HandlerThread("OpAppServiceWorkThread");
        mWorkHandlerThread.start();
        mWorkHandle = new Handler(mWorkHandlerThread.getLooper());
    }
*/
    private Bundle[] parserOpApp(String payload) {
        if ((null == payload)) {
            Log.e(TAG, "parserDiscoverOpApp not have payload");
            return null;
        }
        try {
            JSONArray appArray = new JSONArray(payload);
            int appLength = appArray.length();
            Log.d(TAG, "discover opapp length : " + appLength);
            Bundle[] appDataArray = new Bundle[appLength];
            for (int i = 0; i < appLength; i++) {
                JSONObject app = appArray.optJSONObject(i);
                Bundle data = new Bundle();
                int orgId = app.optInt("orgId");
                int appId = app.optInt("appId");
                String protocol = app.optString("protocol");
                data.putInt("orgId", orgId);
                data.putInt("appId", appId);
                data.putString("protocol", protocol);
                appDataArray[i] = data;
                Log.d(TAG, "OpApp Info orgId: " + orgId + " appId: " + appId + " protocol :" + protocol);
            }
            return appDataArray;
        } catch (Exception e) {
            Log.e(TAG, "parserDiscoverOpApp Exception : " + e.getMessage());
        }
        return null;
    }

    private void commonResponse(ResultReceiver receiver, String result, int resultCode) {
        Bundle resultData = new Bundle();

        if (null != result) {
            try {
                JSONObject jsonResult = new JSONObject(result);
                String status = jsonResult.optString("status");
                String payload = jsonResult.optString("payload");

                resultData.putString("status", status);
                resultData.putString("payload", payload);
                receiver.send(resultCode, resultData);
            } catch (Exception e) {
                Log.e(TAG, "install Exception : " + e.getMessage());
            }
        }
    }

    private void appArrayResponse(ResultReceiver receiver, String result, int resultCode) {
        Bundle resultData = new Bundle();

        try {
            JSONObject jsonResult = new JSONObject(result);
            String status = jsonResult.optString("status");
            String payload = jsonResult.optString("payload");

            Bundle[] appArray;
            if (status.equals("success")) {
                appArray = parserOpApp(payload);
                if (null != appArray) {
                    resultData.putString("status", status);
                    resultData.putParcelableArray("payload", appArray);
                } else {
                    resultData.putString("status", "failure");
                    resultData.putString("payload", "not have OpApp");
                }
            } else {
                resultData.putString("status", status);
                resultData.putString("payload", payload);
            }
            receiver.send(resultCode, resultData);
        } catch (Exception e) {
            Log.e(TAG, "discover Exception : " + e.getMessage());
        }
    }
}
