package com.droidlogic.broadcastinfo;

import android.content.Context;
import android.media.tv.AdRequest;
import android.media.tv.AdResponse;
import android.media.tv.BroadcastInfoRequest;
import android.media.tv.BroadcastInfoResponse;
import android.media.tv.TvTrackInfo;
import android.media.tv.TvInputService;
import android.media.tv.tuner.Tuner;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;
import android.media.tv.interactive.TvInteractiveAppManager;
import android.media.tv.interactive.TvInteractiveAppService;
import android.media.tv.interactive.TvInteractiveAppServiceInfo;

import org.droidlogic.dtvkit.DtvkitGlueClient;

import java.util.concurrent.Executor;
import java.util.List;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

public class TIASRequestManager {
    private static final String TAG = "TIASRequestManager";

    private Context mContext;
    private Tuner mTuner;
    private TvInputService.Session mTvSession;
    private Map<Integer, BroadcastRequestExecutor> mRequestExecutorMap;
    private Map<Integer, AdRequestExecutor> mAdRequestExecutorMap;
    private HandlerThread mExtractorThread;
    private Handler mExtractorHandler;
    private Executor mHandlerExecutor;
    public static String mTiasId = null;
    BroadcastRequestExecutor.RequestHandleCallback mBroadcastCallback;
    AdRequestExecutor.AdRequestCallback mAdRequestCallback;
    private final DtvkitGlueClient.SignalHandler mSignalHandler = (signal, data) -> {
        Log.i(TAG, "TIASRequestMessageHandler onSignal: " + signal + " : " + data);
        if (mExtractorHandler != null) {
            mExtractorHandler.post(() -> {
                if (!mRequestExecutorMap.isEmpty()) {
                    mRequestExecutorMap.forEach((key, executor)->{
                        Log.d(TAG, "TIASRequestMessageHandler RequestId : " + key);
                        executor.onSignalHandler(signal, data);
                    });
                }
            });
        }
    };

    //TBD:AIT Update And AdRequest can be used this framework
    public TIASRequestManager(Context context, Tuner tuner, TvInputService.Session session) {
        mContext = context;
        mTuner = tuner;
        mTvSession = session;
        prepare();

        TvInteractiveAppManager tvInteractiveAppManager = (TvInteractiveAppManager) mContext.getSystemService(Context.TV_INTERACTIVE_APP_SERVICE);
        List<TvInteractiveAppServiceInfo> tvInteractiveAppServiceSupportList = tvInteractiveAppManager.getTvInteractiveAppServiceList();
        Log.d(TAG, "TvInteractiveAppServiceSupportList size  : " + tvInteractiveAppServiceSupportList.size());
        for (TvInteractiveAppServiceInfo info : tvInteractiveAppServiceSupportList) {
            if (null != info) {
                mTiasId = info.getId();
                Log.d(TAG, "TvInteractiveAppService ID  : " + mTiasId);
            }
        }
    }

    //handle broadcast request and save to map
    synchronized public void request(BroadcastInfoRequest request) {
        Log.d(TAG, "request id : " + request.getRequestId());
        if (null != mRequestExecutorMap.get(request.getRequestId())) {
            Log.e(TAG, "request error, same request has be received");
            return;
        }
        BroadcastRequestExecutor requestExecutor = BroadcastRequestExecutorFactory.getRequestExecutor(request);
        requestExecutor.prepare(mTuner, mExtractorHandler, mHandlerExecutor, mBroadcastCallback);
        requestExecutor.handleRequest();
        //TBD:need add synchronized lock? need modify save executor after handle success put in onResponse Method?
        if (mExtractorHandler != null) {
            mExtractorHandler.post(() -> {
                mRequestExecutorMap.put(request.getRequestId(), requestExecutor);
            });
        }
    }

    synchronized public void remove(int requestId) {
        Log.d(TAG, "remove id : " + requestId);
        BroadcastRequestExecutor requestExecutor = mRequestExecutorMap.get(requestId);
        if (null != requestExecutor) {
            requestExecutor.releaseRequestResource();
            if (mExtractorHandler != null) {
                mExtractorHandler.post(() -> {
                    mRequestExecutorMap.remove(requestId);
                });//add and remove request map need same thread
            }
        } else {
            Log.e(TAG, "remove error, can't get this Id request");
        }
    }

    public void releaseResource() {
        Log.d(TAG, "releaseResource--exit");
        DtvkitGlueClient.getInstance().unregisterSignalHandler(mSignalHandler);
        synchronized(this) {
            if (!mRequestExecutorMap.isEmpty()) {
                mRequestExecutorMap.forEach((key, executor)->{
                    executor.releaseRequestResource();
                });
                mRequestExecutorMap.clear();
            } else {
                Log.d(TAG, "RequestExecutorMap is empty, not need clear");
            }

            if (!mAdRequestExecutorMap.isEmpty()) {
                mAdRequestExecutorMap.clear();
            } else {
                Log.d(TAG, "AdRequestExecutorMap is empty, not need clear");
            }
            if (mExtractorHandler != null) {
                mExtractorHandler.removeCallbacksAndMessages(null);
                mExtractorHandler = null;
            }
            if (mHandlerExecutor != null) {
                mHandlerExecutor = null;
            }
            if (mExtractorThread != null) {
                mExtractorThread.quitSafely();
                mExtractorThread = null;
            }
//            Iterator<Map.Entry<Integer, BroadcastRequestExecutor>> it = mRequestExecutorMap.entrySet().iterator();
//            while (it.hasNext()) {
//                Map.Entry<Integer, BroadcastRequestExecutor> entry = it.next();
//                int requestId = entry.getKey();
//                BroadcastRequestExecutor requestExecutor = entry.getValue();
//                if (null != requestExecutor) {
//                    requestExecutor.releaseRequestResource();
//                }
//                Log.d(TAG, "releaseResource requestId : " + requestId);
//                it.remove();
//            }
//
//            mAdRequestExecutorMap.forEach((key, executor)->{
//                Log.d(TAG, "releaseResource AdRequestId : " + key);
//                executor.releaseAdRequest();
//            });

        }
    }

    public void adRequest(AdRequest request) {
        Log.d(TAG, "adRequest request : " + request);
        int requestId = request.getId();

        AdRequestExecutor adRequestExecutor = mAdRequestExecutorMap.get(requestId);
        if (null == adRequestExecutor) {
            adRequestExecutor = new AdRequestExecutor(request, mAdRequestCallback);
            mAdRequestExecutorMap.put(requestId, adRequestExecutor);
        }
        adRequestExecutor.handleAdRequest();
    }

    private void prepare() {
        Log.d(TAG, "prepare");
        mExtractorThread = new HandlerThread(getClass().getSimpleName());
        mExtractorThread.start();
        mExtractorHandler = new Handler(mExtractorThread.getLooper());
        mHandlerExecutor = new HandlerExecutor(mExtractorHandler);
        mRequestExecutorMap = new HashMap<>();
        mAdRequestExecutorMap = new HashMap<>();
        mBroadcastCallback = new BroadcastRequestExecutor.RequestHandleCallback() {
            @Override
            public void onResponse(BroadcastInfoResponse response) {
                mTvSession.notifyBroadcastInfoResponse(response);
            }

            @Override
            public void notifyTracksChanged(final List<TvTrackInfo> tracks) {
                mTvSession.notifyTracksChanged(tracks);
            }

            @Override
            public void notifyTrackSelected(final int type, final String trackId) {
                mTvSession.notifyTrackSelected(type, trackId);
            }
        };

        mAdRequestCallback = new AdRequestExecutor.AdRequestCallback() {
            @Override
            public void onResponse(AdResponse response) {
                if (AdResponse.RESPONSE_TYPE_PLAYING != response.getResponseType()) {
                    if (null != mAdRequestExecutorMap.get(response.getId())) {
                        mAdRequestExecutorMap.remove(response.getId());
                    } else {
                        Log.d(TAG, "this has remove Id : " + response.getId());
                    }
                }
            }

            @Override
            public void onBroadcastAvStateControl(int state) {
                //TBD:change AV State here?
            }
        };

        DtvkitGlueClient.getInstance().registerSignalHandler(mSignalHandler);
    }
}
