package com.droidlogic.dtvkit.cas.nagra;

import android.content.Context;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Handler;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.droidlogic.dtvkit.cas.CasHandler;
import com.droidlogic.dtvkit.cas.CasProvider;
import com.droidlogic.dtvkit.cas.CasProviderManager;
import com.droidlogic.dtvkit.cas.CasUtils;

import org.json.JSONObject;

import java.util.Locale;

public class NagraHandler extends CasHandler {
    private static final String TAG = "NagraHandler";
    private final Context mContext;
    private final Handler mThreadHandler;
    private ContentObserver mCasActionObserver;
    protected CasProviderManager mCasProviderManager;

    //0~99 Reserved for ccl, 100-199  reserved for cak, 200~299  reserved for common
    private static final int CAS_MSG_ERROR_BANNER = 0;
    private static final int CAS_MSG_PROVISION_STATUS = 3;
    private static final int CAS_MSG_KEY_STATUS = 4;
    private static final int CAS_CAK_EVENT_CA_POPUP = 100;
    private static final int CAS_CAK_EVENT_ACCESS_STATUS = 101;
    private static final int CAS_COMMON_EVENT_IRD_COMMAND = 200;
    private static final int CAS_COMMON_EVENT_STOP_RECORDING = 201;

    private static final int CAS_REQUEST_INVOKE_SYSTEM_INFO = 3000;
    private static final int CAS_REQUEST_INVOKE_FACTORY_RESET = 3001;
    private static final int CAS_REQUEST_INVOKE_PROVISION_STATUS = 3002;
    private static final int CAS_REQUEST_INVOKE_ENABLE_CONSUMPTION = 3005;

    //internal use, not real invoke id defined in cas hal
    private static final int CAS_REQUEST_START_BACKGROUND_TUNING = 9001;
    private static final int CAS_REQUEST_STOP_BACKGROUND_TUNING = 9002;

    private static final String NAGRA_FAC_RESET_ACTION = "action.nagra.reset";
    private static final String NAGRA_ENABLE_CONSUMPTION_ACTION = "action.nagra.enable_consumption";
    private static final String NAGRA_START_BACKGROUND_TUNING_ACTION = "action.nagra.start_background_tuning";
    private static final String NAGRA_STOP_BACKGROUND_TUNING_ACTION = "action.nagra.stop_background_tuning";

    public NagraHandler(@NonNull Context context,
                      @NonNull Handler handler) {
        mContext = context;
        mThreadHandler = handler;
        mCasProviderManager = new CasProviderManager();
        mCasActionObserver = new ContentObserver(mThreadHandler) {
            @Override
            public void onChange(boolean selfChange, @Nullable Uri uri) {
                if (uri != null) {
                    String fragment = uri.getFragment();
                    String updatedId = null;
                    String value = null;
                    if (fragment != null) {
                        String[] update = fragment.split(" value=");
                        if (update.length > 0) {
                            updatedId = update[0].replace("_id=", "");
                        }
                        if (update.length > 1) {
                            value = update[1];
                        }
                        if (updatedId != null) {
                            Log.d(TAG, "Cas action changed, id = " + updatedId + ", value = " + value);
                        }
                    }
                    if (NAGRA_FAC_RESET_ACTION.equals(updatedId)) {
                        mThreadHandler.postDelayed(() -> {
                            JSONObject ret = casRequest(CAS_REQUEST_INVOKE_FACTORY_RESET);
                            if (ret != null) {
                                handleCasProvider(ret);
                            }
                        }, 50);
                    } else if (NAGRA_ENABLE_CONSUMPTION_ACTION.equals(updatedId)) {
                        mThreadHandler.postDelayed(() -> {
                            JSONObject ret = casRequest(CAS_REQUEST_INVOKE_ENABLE_CONSUMPTION);
                            if (ret != null) {
                                handleCasProvider(ret);
                            }
                        }, 50);
                    } else if (NAGRA_START_BACKGROUND_TUNING_ACTION.equals(updatedId)) {
                        final String parameter = value;
                        mThreadHandler.postDelayed(() -> {
                            JSONObject ret = casRequest(CAS_REQUEST_START_BACKGROUND_TUNING, parameter);
                            if (ret != null) {
                                handleCasProvider(ret);
                            }
                        }, 50);
                    } else if (NAGRA_STOP_BACKGROUND_TUNING_ACTION.equals(updatedId)) {
                        mThreadHandler.postDelayed(() -> {
                            JSONObject ret = casRequest(CAS_REQUEST_STOP_BACKGROUND_TUNING);
                            if (ret != null) {
                                handleCasProvider(ret);
                            }
                        }, 50);
                    }
                }
            }
        };
        context.getContentResolver().registerContentObserver(
                Uri.parse(CasProvider.CONTENT_URI + CasProvider.TABLE_ACTIONS),
                true, mCasActionObserver);
        getCasInitialStatus();
    }

    @Override
    public void destroy(@NonNull Context context) {
        if (mCasActionObserver != null) {
            context.getContentResolver().unregisterContentObserver(mCasActionObserver);
            mCasActionObserver = null;
        }
    }

    @Override
    public void handleCasProvider(@NonNull JSONObject casEvent) {
        Log.d(TAG, "handleCasProvider: " + casEvent);
        if (mThreadHandler == null || mCasProviderManager == null)
            return;

        int type = casEvent.optInt("msg_type", 0);

        //valid cas info, set ca system id to nagra
        if (mCasSystem != CAS_SYSTEM_NAGRA) {
            mCasSystem = CAS_SYSTEM_NAGRA;
            mThreadHandler.postDelayed(() ->
                            mCasProviderManager.putCasSettingsValue(mContext,
                                    "cas.system.id", "" + CAS_SYSTEM_NAGRA),
                    0);
        }
        switch (type) {
            case CAS_MSG_ERROR_BANNER: {
                String id = "cas.nagra.info.banner_msg";
                String value = casEvent.optString("content", "");
                if (!TextUtils.isEmpty(value)) {
                    mThreadHandler.postDelayed(() ->
                            mCasProviderManager.putCasSettingsValue(mContext, id, value),
                            50);
                }
                break;
            }
            case CAS_MSG_PROVISION_STATUS: {
                String id = "cas.nagra.info.provision_status";
                JSONObject value = casEvent.optJSONObject("content");
                if (value != null) {
                    mThreadHandler.postDelayed(() ->
                                    mCasProviderManager
                                            .putCasSettingsValue(mContext, id, value.toString()),
                            50);

                    mThreadHandler.postDelayed(() -> {
                        JSONObject ret = casRequest(CAS_REQUEST_INVOKE_SYSTEM_INFO);
                        if (ret != null) {
                            handleCasProvider(ret);
                        }
                    }, 50);
                }
                break;
            }
            case CAS_MSG_KEY_STATUS: {
                String id = "cas.nagra.info.key_status";
                JSONObject value = casEvent.optJSONObject("content");
                if (value != null) {
                    mThreadHandler.postDelayed(() ->
                            mCasProviderManager.putCasSettingsValue(mContext, id, value.toString()),
                            50);
                }
                break;
            }
            case CAS_CAK_EVENT_CA_POPUP: {
                String id = "cas.nagra.info.ca_popup";
                String value = casEvent.optString("content");
                if (value != null) {
                    mThreadHandler.postDelayed(() ->
                            mCasProviderManager.putCasSettingsValue(mContext, id, value), 50);
                }
            }
            case CAS_CAK_EVENT_ACCESS_STATUS: {
                String id = "cas.nagra.info.access_status";
                JSONObject value = casEvent.optJSONObject("content");
                if (value != null) {
                    mThreadHandler.postDelayed(() ->
                            mCasProviderManager.putCasSettingsValue(mContext, id, value.toString()),
                            50);
                }
                break;
            }
            case CAS_COMMON_EVENT_IRD_COMMAND: {
                String id = "cas.nagra.info.ird_command";
                JSONObject value = casEvent.optJSONObject("content");
                if (value != null) {
                    mThreadHandler.postDelayed(() ->
                            mCasProviderManager.putCasSettingsValue(mContext, id, value.toString()),
                            50);
                }
                break;
            }
            case CAS_COMMON_EVENT_STOP_RECORDING: {
                String id = "cas.nagra.info.stop_recording";
                mThreadHandler.postDelayed(() ->
                        mCasProviderManager.putCasSettingsValue(mContext, id, "1"),
                        50);
                break;
            }
            case CAS_REQUEST_INVOKE_SYSTEM_INFO: {
                String id = "cas.nagra.info.system";
                JSONObject value = null;
                //first try if from cas hal
                JSONObject casRequestValue = casEvent.optJSONObject("status");
                if (casRequestValue != null) {
                    String casRequestResult = casRequestValue.optString("Status", "fail");
                    if ("OK".equalsIgnoreCase(casRequestResult)) {
                        value = casRequestValue.optJSONObject("Result");
                    }
                }
                //then try if from jCas
                if (value == null ) {
                    value = casEvent.optJSONObject("system_info");
                }
                if (value != null) {
                    JSONObject finalValue = value;
                    mThreadHandler.postDelayed(() ->
                                    mCasProviderManager.putCasSettingsValue(mContext,
                                            id, finalValue.toString()),
                            50);
                }
                break;
            }
            case CAS_REQUEST_INVOKE_PROVISION_STATUS: {
                String id = "cas.nagra.info.provision_status";
                JSONObject value = null;
                //first try if from cas hal
                JSONObject casRequestValue = casEvent.optJSONObject("status");
                if (casRequestValue != null) {
                    String casRequestResult = casRequestValue.optString("Status", "fail");
                    if ("OK".equalsIgnoreCase(casRequestResult)) {
                        value = casRequestValue.optJSONObject("Result");
                    }
                }
                //then try if from jCas
                if (value == null ) {
                    value = casEvent.optJSONObject("provision_status");
                }
                if (value != null) {
                    JSONObject finalValue = value;
                    mThreadHandler.postDelayed(() ->
                                    mCasProviderManager.putCasSettingsValue(mContext,
                                            id, finalValue.toString()),
                            50);
                }
                break;
            }
            case CAS_REQUEST_INVOKE_FACTORY_RESET: {
                String id = "cas.nagra.info.reset_ret";
                int ret = -1;
                //first try if from cas hal
                JSONObject casRequestValue = casEvent.optJSONObject("status");
                if (casRequestValue != null) {
                    String casRequestResult = casRequestValue.optString("Status", "fail");
                    if ("OK".equalsIgnoreCase(casRequestResult)) {
                        ret = 1;
                    } else {
                        ret = 0;
                    }
                }
                //then try if from jCas
                if (ret == -1 && casEvent.has("result")) {
                    ret = casEvent.optBoolean("result") ? 1 :0;
                }
                if (ret != -1) {
                    boolean finalValue = ret == 1;
                    mThreadHandler.postDelayed(() ->
                                    mCasProviderManager.putCasSettingsValue(mContext,
                                            id, String.valueOf(finalValue)),
                            50);
                }
                break;
            }
            case CAS_REQUEST_INVOKE_ENABLE_CONSUMPTION: {
                String id = "cas.nagra.info.enable_consumption_ret";
                int ret = -1;
                //first try if from cas hal
                JSONObject casRequestValue = casEvent.optJSONObject("status");
                if (casRequestValue != null) {
                    String casRequestResult = casRequestValue.optString("Status", "fail");
                    if ("OK".equalsIgnoreCase(casRequestResult)) {
                        ret = 1;
                    } else {
                        ret = 0;
                    }
                }
                //then try if from jCas
                if (ret == -1 && casEvent.has("result")) {
                    ret = casEvent.optBoolean("result") ? 1 :0;
                }
                if (ret != -1) {
                    boolean finalValue = ret == 1;
                    mThreadHandler.postDelayed(() ->
                                    mCasProviderManager.putCasSettingsValue(mContext,
                                            id, String.valueOf(finalValue)),
                            50);
                }
                break;
            }
        }
    }

    @Override
    public void onPlayStatusStart(@NonNull String uri) {
    }

    @Override
    public void onPlayingStopped() {
    }

    @Override
    public void onRecordingStatusChanged() {
    }

    @Override
    public void getCasInitialStatus() {
        mThreadHandler.postDelayed(() -> {
            JSONObject ret = casRequest(CAS_REQUEST_INVOKE_SYSTEM_INFO);
            if (ret != null) {
                handleCasProvider(ret);
            }
        }, 200);
        mThreadHandler.postDelayed(() -> {
            JSONObject ret = casRequest(CAS_REQUEST_INVOKE_PROVISION_STATUS);
            if (ret != null) {
                handleCasProvider(ret);
            }
        }, 200);
    }

    private JSONObject casRequest(int invoke) {
        String request = String.format(Locale.getDefault(),"{\"InvokeID\":%d}", invoke);
        String casRet = CasUtils.getInstance().casSessionRequest(0, request);
        Log.d(TAG, "Cas request in " + invoke + ", out " + casRet);
        try {
            if (!TextUtils.isEmpty(casRet)) {
                JSONObject ret = new JSONObject();
                JSONObject casRequestResult = new JSONObject(casRet);
                String status = casRequestResult.optString("Status");
                if (!"Fail".equalsIgnoreCase(status)) {
                    ret.put("msg_type", invoke);
                    ret.put("status", casRequestResult);
                    return ret;
                }
            }
        } catch (Exception ignore) {
        }
        return null;
    }

    private JSONObject casRequest(int invoke, String parameter) {
        String request = String.format(Locale.getDefault(),"{\"InvokeID\":%d,\"Parameter\":\"%s\"}", invoke, parameter);
        String casRet = CasUtils.getInstance().casSessionRequest(0, request);
        Log.d(TAG, "Cas request in " + invoke + ", out " + casRet);
        try {
            if (!TextUtils.isEmpty(casRet)) {
                JSONObject ret = new JSONObject();
                JSONObject casRequestResult = new JSONObject(casRet);
                String status = casRequestResult.optString("Status");
                if (!"Fail".equalsIgnoreCase(status)) {
                    ret.put("msg_type", invoke);
                    ret.put("status", casRequestResult);
                    return ret;
                }
            }
        } catch (Exception ignore) {
        }
        return null;
    }
}
