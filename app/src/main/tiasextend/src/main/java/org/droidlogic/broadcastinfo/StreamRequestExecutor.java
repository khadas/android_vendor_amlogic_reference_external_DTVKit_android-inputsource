package com.droidlogic.broadcastinfo;

import android.media.tv.BroadcastInfoResponse;
import android.media.tv.BroadcastInfoRequest;
import android.media.tv.StreamEventRequest;
import android.media.tv.StreamEventResponse;
import android.os.Build;
import android.util.Log;
import android.net.Uri;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import android.media.tv.tuner.filter.Filter;
import com.droidlogic.broadcastinfo.BroadcastRequestExecutor;
import com.droidlogic.dtvkit.inputsource.util.FeatureUtil;
import java.lang.Integer;
import org.droidlogic.dtvkit.DtvkitGlueClient;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class StreamRequestExecutor extends BroadcastRequestExecutor {
    private static final String TAG = "StreamRequestExecutor";

    public StreamRequestExecutor(BroadcastInfoRequest request) {
        super(request);
    }

    @Override
    void onHandleRequest() {
        streamEventRequestHandle();
    }

    @Override
    void onRelease() {
        removeStreamEventRequest();
    }

    @Override
    public void onSignalHandler(String signal, JSONObject data) {
        Log.i(TAG, "onSignalHandler onSignal: " + signal + " : " + data);
        if (signal.equals("hbbDSMCCStatusCallback")) {
            try {
                int requestId = data.getInt ("refid");
                String stringData = data.toString();
                if (FeatureUtil.getFeatureSupportTunerFramework()) {
                    if (TIASRequestManager.mTiasId.contains("seraphic")) {
                        streamEventResponseNotifyForNonATF(requestId, stringData);
                    } else {
                        streamEventResponseNotify(requestId, stringData);
                    }
                } else {
                    streamEventResponseNotifyForNonATF(requestId, stringData);
                }
            } catch (JSONException e) {
                Log.e(TAG, e.getMessage());
            }
        }
    }

    private void streamEventRequestHandle() {
        StreamEventRequest streamEventRequest = (StreamEventRequest)mRequest;
        Uri uri = streamEventRequest.getTargetUri();
        String eventName = streamEventRequest.getEventName();
        Log.d(TAG, "streamEventRequestHandle request id : " + streamEventRequest.getRequestId() + " Uri :" + uri + " Event name :" + eventName);
        if (null != uri) {
            String url = uri.toString();
            int firstSlash = url.indexOf("/");
            int secondSlash = url.indexOf("/", firstSlash + 1);
            int thirdSlash = url.indexOf("/", secondSlash + 1);
            int firstDot = url.indexOf(".");
            int secondDot = url.indexOf(".", firstDot + 1);
            int thirdDot = url.indexOf(".", secondDot + 1);
            Log.d(TAG, "DsmccRequest firstSlash : " + firstSlash + " secondSlash :" + secondSlash + " thirdSlash :" + thirdSlash);
            Log.d(TAG, "DsmccRequest firstDot : " + firstDot + " secondDot :" + secondDot + " thirdDot :" + thirdDot);
            try {
                JSONArray args = new JSONArray();
                if (thirdSlash == -1)
                {
                    String eventId = url.substring(secondSlash + 1, firstDot);
                    String astag   = url.substring(thirdDot+1);
                    Log.d(TAG, "DsmccRequest eventId : " + eventId + " astag :" + astag);
                    int a = Integer.parseInt(eventId, 16);
                    int b = Integer.parseInt(astag  , 16);
                    args.put(streamEventRequest.getRequestId());
                    args.put(eventName);
                    args.put(b);
                    args.put(a);
                    DtvkitGlueClient.getInstance().request("Hbbtv.HBBDsmccSubscribeEventId", args);
                } else {
                    args.put(streamEventRequest.getRequestId());
                    args.put(streamEventRequest.getTargetUri());
                    args.put(streamEventRequest.getEventName());
                    DtvkitGlueClient.getInstance().request("Hbbtv.HBBDsmccSubscribeEventName", args);
                }
            } catch (Exception e) {
                Log.e(TAG, "Hbbtv.HBBDsmccRequestFile = " + e.getMessage());
            }
        } else {
            if (null != eventName) {
                String[]eventArgs = eventName.split(":");
                Log.d(TAG, "name = " + eventArgs[0] + "componentTag = " + eventArgs[1] + "eventId  = " + eventArgs[2]);
                int componentTag = Integer.parseInt(eventArgs[1]);
                int eventId = Integer.parseInt(eventArgs[2]);
                try {
                    JSONArray args = new JSONArray();
                    args.put(streamEventRequest.getRequestId());
                    args.put(eventArgs[0]);
                    args.put(componentTag);
                    args.put(eventId);
                    DtvkitGlueClient.getInstance().request("Hbbtv.HBBDsmccSubscribeEventId", args);
                } catch (Exception e) {
                    Log.e(TAG, "Hbbtv.HBBDsmccRequestFile = " + e.getMessage());
                }
            }
        }
    }

    private void removeStreamEventRequest() {
        Log.d(TAG, "removeStreamEventRequest request id : " + mRequest.getRequestId());
        try {
            JSONArray args = new JSONArray();
            args.put(mRequest.getRequestId());
            DtvkitGlueClient.getInstance().request("Hbbtv.HBBDsmccUnsubscribe", args);
        } catch (Exception e) {
            Log.e(TAG, "Hbbtv.HBBDsmccUnsubscribe = " + e.getMessage());
        }
    }

    private void streamEventResponseNotify(int requestId, String data) {
        Log.d(TAG, "streamEventResponseNotify requestId id : " + requestId + " data : " + data);
        byte[] responseData = null;
        if (requestId == mRequest.getRequestId()) {
            if ((null != data) && (0 != data.length()))  {
                responseData = data.getBytes();
            }
            StreamEventResponse response = new StreamEventResponse(requestId, 0, BroadcastInfoResponse.RESPONSE_RESULT_OK, 0, 0, responseData);
            if (null != mCallback) {
                mCallback.onResponse(response);
            }
        }
    }

    private void streamEventResponseNotifyForNonATF(int requestId, String data) {
        Log.d(TAG, "streamEventResponseNotifyForNonATF requestId id : " + requestId + " data : " + data);
        byte[] responseData = null;
        if (requestId == mRequest.getRequestId()) {
            if ((null != data) && (0 != data.length()))  {
                //responseData = data.getBytes();
                //For seraphic only need data load
                try {
                    JSONObject args = new JSONObject(data);
                    int dlen = args.getInt("dlen");
                    String dptr = args.getString("dptr");
                    responseData = hexStringToByteArray(dptr, dlen);
                } catch (Exception e) {
                    Log.e(TAG, "Hbbtv.HBBDsmccUnsubscribe = " + e.getMessage());
                }
            }
            StreamEventResponse response = new StreamEventResponse(requestId, 0, BroadcastInfoResponse.RESPONSE_RESULT_OK, 0, 0, responseData);
            if (null != mCallback) {
                mCallback.onResponse(response);
            }
        }
    }

    private static byte[] hexStringToByteArray(String hex, int length) {
        int l = hex.length() / 2;
        if ((length != -1) && (l != length)) {
            Log.e(TAG, "Lengths do not match " + length + " " + l);
            l = Math.min(l, length);
        }
        byte[] data = new byte[l];
        for (int i = 0; i < l; i++) {
            data[i] = (byte) ((Character.digit(hex.charAt(i*2), 16) << 4) +
                    Character.digit(hex.charAt(i*2 + 1), 16));
//            String.format(" %02x", data[i]);
        }
        return data;
    }
}
