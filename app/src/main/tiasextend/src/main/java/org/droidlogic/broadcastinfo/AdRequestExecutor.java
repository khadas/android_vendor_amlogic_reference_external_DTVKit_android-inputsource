package com.droidlogic.broadcastinfo;

import android.media.tv.TvInputService;
import android.media.tv.AdRequest;
import android.media.tv.AdResponse;
import android.media.tv.tuner.Tuner;
import android.media.tv.tuner.filter.Filter;
import android.media.tv.tuner.filter.FilterCallback;
import android.media.tv.tuner.filter.FilterEvent;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.ParcelFileDescriptor;
import android.util.Log;

import java.util.Locale;
import java.util.concurrent.Executor;

public class AdRequestExecutor {
    private static final String TAG = "AdRequestExecutor";

    private Executor mHandlerExecutor;
    private Handler mExtractorHandler;
    private AdRequest mRequest;
    private AdRequestCallback mRequestCallback;
    private boolean mIsPlaying;

    public AdRequestExecutor(AdRequest request, AdRequestCallback callback) {
        mRequest = request;
        mRequestCallback = callback;
    }

    public void handleAdRequest() {
        Log.d(TAG, "onRequestAd: " + mRequest);
        if (AdRequest.REQUEST_TYPE_START == mRequest.getRequestType()) {
            playAdRequestMedia();
        } else if (AdRequest.REQUEST_TYPE_STOP == mRequest.getRequestType()) {
            stopAdRequestMedia();
        } else {
            Log.d(TAG, "handleAdRequest type error : " + mRequest.getRequestType());
            notifyAdRequest(mRequest.getId(), AdResponse.RESPONSE_TYPE_ERROR, 0);
        }
    }

    public void releaseAdRequest() {
        //TBD:
        //stopMediaPlay();
        notifyAdRequest(mRequest.getId(), AdResponse.RESPONSE_TYPE_STOPPED, 0);
    }

    private void playAdRequestMedia() {
        if (true == mIsPlaying) {
            //TBD:get elapsedTime,media has playing, send current playing state
            notifyAdRequest(mRequest.getId(), AdResponse.RESPONSE_TYPE_PLAYING, 0);
        } else {
            //TBD:how to play
            ParcelFileDescriptor pfd = mRequest.getFileDescriptor();
            String fileType = mRequest.getMediaFileType();
            long startTime = mRequest.getStartTimeMillis();
            long stopTime = mRequest.getStopTimeMillis();
            long echoInterval = mRequest.getEchoIntervalMillis();
            //startMediaPlaying();
            //stopBroadcastAvPlaying();
        }
    }

    private void stopAdRequestMedia() {
        if (true == mIsPlaying) {
            //TBD:stop media playing
            //stopMediaPlay();
            //resumeBroadcastAvPlaying();
            notifyAdRequest(mRequest.getId(), AdResponse.RESPONSE_TYPE_STOPPED, 0);
        } else {
            notifyAdRequest(mRequest.getId(), AdResponse.RESPONSE_TYPE_ERROR, 0);
        }
    }

    private void notifyAdRequest(int id, int responseType, long elapsedTime) {
        AdResponse response = new AdResponse(id, responseType, elapsedTime);

        Log.d(TAG, "notifyAdRequest id : " + id + " responseType: " + responseType + " elapsedTime : " + elapsedTime);
        if (null != mRequestCallback) {
            mRequestCallback.onResponse(response);
        }
    }

    public interface AdRequestCallback {
        void onResponse(AdResponse response);
        void onBroadcastAvStateControl(int state);
    }
}
