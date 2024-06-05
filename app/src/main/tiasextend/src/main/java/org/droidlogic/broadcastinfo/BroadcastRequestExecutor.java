package com.droidlogic.broadcastinfo;

import android.media.tv.BroadcastInfoRequest;
import android.media.tv.BroadcastInfoResponse;
import android.media.tv.TvTrackInfo;
import android.media.tv.TvInputService;
import android.media.tv.tuner.Tuner;
import android.media.tv.tuner.filter.Filter;
import android.media.tv.tuner.filter.FilterCallback;
import android.media.tv.tuner.filter.FilterEvent;

import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;
import org.json.JSONObject;

public abstract class BroadcastRequestExecutor {
    private static final String TAG = "BroadcastRequestExecutor";

    Tuner mTuner;
    Executor mHandlerExecutor;
    Handler mExtractorHandler;
    BroadcastInfoRequest mRequest;
    RequestHandleCallback mCallback;

    public BroadcastRequestExecutor(BroadcastInfoRequest request) {
        mRequest = request;
    }

    public void prepare(Tuner tuner, Handler extractorHandler, Executor executor, RequestHandleCallback callback) {
        mTuner = tuner;
        mExtractorHandler = extractorHandler;
        mHandlerExecutor = executor;
        mCallback = callback;
    }

    public void handleRequest() {
        if (null != mRequest) {
            mExtractorHandler.post(()->onHandleRequest());
        } else {
            Log.e(TAG, "handleRequest error : Request is null");
        }
/*
        if (BroadcastInfoRequest.REQUEST_OPTION_REPEAT == mRequest.getOption()) {
            onHandleRepeatRequest();
        } else if (BroadcastInfoRequest.REQUEST_OPTION_AUTO_UPDATE == mRequest.getOption()) {
            onHandleAutoUpdateRequest();
        }
*/
    }

    public void releaseRequestResource() {
        if (null != mRequest) {
            mExtractorHandler.post(()->onRelease());
        } else {
            Log.e(TAG, "releaseRequestResource error : Request is null");
        }
    }

    public void onSignalHandler(String signal, JSONObject data) {

    }
/*
    void onHandleRepeatRequest() {
    };//always detected and handle this request until receive remove message

    void onHandleAutoUpdateRequest() {
    }//response once

    void onRemoveCurrentRequest() {

    }
*/

    void dumpBytes(byte[] buffer) {
        if (buffer == null) return;
        dumpBytes(buffer, buffer.length);
    }

    void dumpBytes(byte[] buffer, int len) {
        if (buffer == null) return;

        StringBuilder sb = new StringBuilder();
        for (int i=0; i<len; i++) {
            sb.append(String.format(" %02x", buffer[i]));
        }
        Log.d(TAG, "dump : " + sb.toString());
    }

    abstract void onHandleRequest();
    abstract void onRelease();

    public interface RequestHandleCallback {
        void onResponse(BroadcastInfoResponse response);
        void notifyTracksChanged(final List<TvTrackInfo> tracks);
        void notifyTrackSelected(final int type, final String trackId);
    }
}
