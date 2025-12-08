package org.dtvkit.inputsource.eas;

import android.content.Context;
import android.media.tv.TvContract;
import android.net.Uri;
import android.os.Handler;
import android.util.Log;

import androidx.annotation.NonNull;

import org.json.JSONObject;

import com.droidlogic.dtvkit.companionlibrary.model.Channel;
import com.droidlogic.dtvkit.companionlibrary.utils.TvContractUtils;

public class AtscEasHandler {
    private static final String TAG = "AtscEasHandler";
    private final Handler handler;
    private final EasContext eas;
    private AtscEasCallback callback;

    public static final String SIG_INFO_EAS_EVENT = "dtv_eas_event";
    public static final String SIG_INFO_EAS_STATUS = "eas_status";

    public AtscEasHandler(@NonNull Handler handler) {
        this.handler = handler;
        eas = new EasContext();
    }

    public void setCallback(AtscEasCallback callback) {
        this.callback = callback;
    }

    public void onEasEvent(@NonNull Context context,
                           @NonNull JSONObject event, Channel channel) {
        Log.d(TAG, "onEasEvent:" + event);
        handler.removeCallbacks(updateEas);
        handler.removeCallbacks(stopEas);

        boolean targetUpdate = false;
        synchronized (this) {
            eas.duration = event.optInt("remainSeconds") * 1000L;
            if (eas.duration == 0) {
                eas.duration = 60 * 1000;
            } else {
                eas.duration += 2000;//delay 2s to stop
            }
            eas.text = event.optString("string");
            if (eas.originUri == null) {
                eas.originUri = TvContract.buildChannelUri(channel.getId());
            }
            int major = event.optInt("majorChannelNum");
            int minor = event.optInt("minorChannelNum");
            if (eas.majorNumber != major) {
                eas.majorNumber = major;
                targetUpdate = true;
            }
            if (eas.minorNumber != minor) {
                eas.minorNumber = minor;
                targetUpdate = true;
            }
        }
        if (targetUpdate) {
            prepareEasTarget(context);
        } else {
            handler.post(updateEas);
        }
    }

    private void prepareEasTarget(@NonNull Context context) {
        new Thread(() -> {
            Channel channel = TvContractUtils.getAtscChannelByDisplayNumber(
                    eas.inputId, context.getContentResolver(), eas.majorNumber, eas.minorNumber);
            if (channel != null) {
                synchronized (this) {
                    eas.targetUri = TvContract.buildChannelUri(channel.getId());
                    Log.d(TAG, "update eas target channel uri to: " + eas.targetUri);
                }
            }
            handler.post(updateEas);
        }).start();
    }

    private final Runnable updateEas = new Runnable() {
        @Override
        public void run() {
            synchronized (this) {
                if (eas.currentUri != eas.targetUri && eas.targetUri != null) {
                    callback.onEasState(true, eas.targetUri, eas.text);
                    eas.currentUri = eas.targetUri;
                }
            }
            callback.onUpdateEasText(eas.text);
            handler.removeCallbacks(stopEas);
            handler.postDelayed(stopEas, eas.duration);
        }
    };

    private final Runnable stopEas = new Runnable() {
        @Override
        public void run() {
            synchronized (this) {
                if (callback != null) {
                    callback.onEasState(false, eas.originUri, null);
                    callback.onUpdateEasText("");
                }
                eas.originUri = null;
                eas.targetUri = null;
                eas.currentUri = null;
                eas.majorNumber = 0;
                eas.minorNumber = 0;
            }
        }
    };

    public static class EasContext {
        int majorNumber;
        int minorNumber;
        long duration;
        String text = null;
        String inputId = null;
        Uri originUri = null;
        Uri targetUri = null;
        Uri currentUri = null;
    }

    public abstract static class AtscEasCallback {
        public void onEasState(boolean start, Uri uri, String text) {
            Log.d(TAG, "onEasState, start " + start + ", uri:" + uri);
        }
        public void onUpdateEasText(String text) {
            Log.d(TAG, "onUpdateEasText:" + text);
        }
    }
}
