package org.droidlogic.dtvkit.ginga;

import android.content.Context;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.RemoteException;
import android.util.Log;

import com.droidlogic.app.AudioEffectManager;
import com.droidlogic.app.SystemControlManager;
import com.mirakulo.astrotv.IVendorFacade;
import com.mirakulo.astrotv.TransportStream;

import org.droidlogic.dtvkit.DtvkitGlueClient;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Arrays;

/**
 * amlogic implement IVendorFacade interface
 */
public class VendorFacadeImpl extends IVendorFacade.Stub implements IVendorFacade {
    private final static String TAG = "VendorFacadeImpl";
    private final Context mContext;
    private final GingaModuleInteractive mInternalMediator;
    private static final int INDEX_FOR_MAIN = 0;
    private final AudioEffectManager mAudioEffectManager;

    public VendorFacadeImpl(Context context, GingaModuleInteractive internalMediator) {
        mContext = context;
        mInternalMediator = internalMediator;
        mAudioEffectManager = AudioEffectManager.getInstance(mContext);
    }

    @Override
    public String getSerialNumber() throws RemoteException {
        String serialNumber = SystemControlManager.getInstance().getBootenv("ubootenv.var.serial", "000000");
        Log.d(TAG, "getSerialNumber-" + serialNumber);
        return serialNumber;
    }

    @Override
    public String getMacAddress() throws RemoteException {
        String mac = SystemControlManager.getInstance().readSysFs("/sys/class/net/wlan0/address");
        Log.d(TAG, "getMacAddress " + mac);
        return mac;
    }

    @Override
    public void setMainAudioSoundBalanceLevel(double level) throws RemoteException {
        double value = level;
        if (level <= 1.0f && level >= 0.0f) {
            value = 100 * level;
            Log.d(TAG, "setMainAudioSoundBalanceLevel " + level + ", value " + value);
        } else {
            Log.d(TAG, "setMainAudioSoundBalanceLevel " + level);
        }
        try {
            mAudioEffectManager.setBalance((int) value);
        } catch (Exception e) {
            Log.d(TAG, "AudioEffectManager getInstance error :" + e.getMessage());
        }
    }

    @Override
    public void setMainAudioSoundLevel(double level) throws RemoteException {
        double value = level;
        if (level <= 1.0f && level >= 0.0f) {
            value = 100 * level;
            Log.d(TAG, "setMainAudioSoundLevel " + level + ", value " + value);
            try {
                JSONArray args = new JSONArray();
                args.put(INDEX_FOR_MAIN);
                args.put(value);
                DtvkitGlueClient.getInstance().request("Player.setVolume", args);
            } catch (Exception e) {
                Log.e(TAG, "playerSetVolume = " + e.getMessage());
            }
        } else {
            Log.e(TAG, "setMainAudioSoundLevel error, level=" + level);
        }
    }

    @Override
    public void setMainAudioSoundBassLevel(double level) throws RemoteException {
        double value = level;
        if (level <= 1.0f && level >= 0.0f) {
            value = 100 * level;
            Log.d(TAG, "setMainAudioSoundBassLevel " + level + ", value " + value);
        } else {
            Log.d(TAG, "setMainAudioSoundBassLevel " + level);
        }
        try {
            mAudioEffectManager.setBass((int) value);
        } catch (Exception e) {
            Log.d(TAG, "AudioEffectManager getInstance error :" + e.getMessage());
        }
    }

    @Override
    public void setMainAudioSoundTrebleLevel(double level) throws RemoteException {
        double value = level;
        if (level <= 1.0f && level >= 0.0f) {
            value = 100 * level;
            Log.d(TAG, "setMainAudioSoundTrebleLevel " + level + ", value " + value);
        } else {
            Log.d(TAG, "setMainAudioSoundTrebleLevel " + level);
        }
        try {
            mAudioEffectManager.setTreble((int) value);
        } catch (Exception e) {
            Log.d(TAG, "AudioEffectManager getInstance error :" + e.getMessage());
        }
    }

    @Override
    public void setMainAudioMute(boolean mute) throws RemoteException {
        try {
            JSONArray params = new JSONArray();
            params.put(0);
            params.put(mute);
            DtvkitGlueClient.getInstance().request("Player.setMute", params);
        } catch (Exception e) {
            Log.e(TAG, "setMainAudioMute failed:" + e.getMessage());
        }
    }

    @Override
    public TransportStream[] getTransportStreams() throws RemoteException {
        Log.d(TAG, "getTransportStreams");
        TransportStream[] streams = null;
        if (mInternalMediator !=null) {
            Bundle bundle = mInternalMediator.commandDispatch(GingaModuleInteractive.GET_TRANSFER_STREAMS, null);
            streams = (TransportStream[]) bundle.getParcelableArray("result");
        }
        return streams;
    }

    @Override
    public int selectTransportStream(TransportStream ts, int serviceId, boolean bSync, int timeout) throws RemoteException {
        if (mInternalMediator != null) {
            Bundle bundle = new Bundle();
            bundle.putParcelable("ts", ts);
            bundle.putInt("serviceId", serviceId);
            bundle.putBoolean("bSync", bSync);
            bundle.putInt("timeout", timeout);
            Log.d(TAG, "selectTransportStream " + bundle);
            mInternalMediator.commandDispatch(GingaModuleInteractive.SELECT_TS, bundle);
        }
        return 0;
    }

    @Override
    public int cancelTransportStreamSelection(TransportStream ts, int serviceId) throws RemoteException {
        if (mInternalMediator != null) {
            Bundle bundle = new Bundle();
            bundle.putParcelable("ts", ts);
            bundle.putInt("serviceId", serviceId);
            Log.d(TAG, "cancelTransportStream " + bundle);
            mInternalMediator.commandDispatch(GingaModuleInteractive.CANCEL_TS, bundle);
        }
        return 0;
    }

    @Override
    public int getActiveService() throws RemoteException {
        if (mInternalMediator != null) {
            Bundle bundle = mInternalMediator.commandDispatch(GingaModuleInteractive.GET_ACTIVE_SERVICE, null);
            return bundle.getInt("result");
        }
        return 0;
    }

    @Override
    public int[] getActiveComponents() throws RemoteException {
        if (mInternalMediator != null) {
            Bundle bundle = mInternalMediator.commandDispatch(GingaModuleInteractive.GET_ACTIVE_COMPONENTS, null);
            return bundle.getIntArray("result");
        }
        return null;
    }

    @Override
    public String getSystemCaptionLanguage() throws RemoteException {
        JSONArray args = new JSONArray();
        int text_language_id = 0;
        try {
            JSONObject resultObj = DtvkitGlueClient.getInstance().request("Dvb.getcurrentCountryInfos", args);
            if (resultObj.optBoolean("accepted")) {
                text_language_id = resultObj.optInt("t_pri_lang_id");
            }
            args.put(resultObj.getInt("country_code"));
            resultObj = DtvkitGlueClient.getInstance().request("Dvb.getCountryLangs", args);
            if (resultObj.optBoolean("accepted")) {
                JSONArray data = (JSONArray) resultObj.get("data");
                Log.i(TAG, "getSystemCaptionLanguage: " + data.get(text_language_id));
                return ((JSONObject) data.get(text_language_id)).get("lang_ids").toString();
            }
        } catch (Exception e) {
            Log.e(TAG, "getSystemCaptionLanguage Exception " + e.getMessage());
        }
        return "";
    }

    @Override
    public void onUpdateKeySet(int[] keyCodes) throws RemoteException {
        if (mInternalMediator != null) {
            Log.d(TAG, "onUpdateKeySet " + Arrays.toString(keyCodes));
            Bundle bundle = new Bundle();
            bundle.putIntArray("key_set", keyCodes);
            mInternalMediator.commandDispatch(GingaModuleInteractive.UPDATE_KEY_SETS, bundle);
        }
    }

    @Override
    public int showDialog(int type, int timeout, String appName, String textMessage) throws RemoteException {
        Log.e(TAG, "not available");
        return 0;
    }

    @Override
    public int hideDialog() throws RemoteException {
        Log.e(TAG, "not available");
        return 0;
    }
}
