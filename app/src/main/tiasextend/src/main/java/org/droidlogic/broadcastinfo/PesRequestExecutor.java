package com.droidlogic.broadcastinfo;

import android.media.tv.BroadcastInfoResponse;
import android.media.tv.BroadcastInfoRequest;
import android.media.tv.PesRequest;
import android.media.tv.PesResponse;
import android.media.tv.tuner.filter.Settings;
import android.media.tv.tuner.filter.PesSettings;
import android.media.tv.tuner.filter.TsFilterConfiguration;
import android.os.Build;
import android.util.Log;

import android.media.tv.tuner.filter.Filter;
import com.droidlogic.broadcastinfo.BroadcastRequestExecutor;

public class PesRequestExecutor extends BroadcastRequestExecutor {
    private static final String TAG = "PesRequestExecutor";

    private static final long BUFFER_SIZE_PES_DEFAULT = 1024 * 32L;

    private Filter mPesFilter = null;

    public PesRequestExecutor(BroadcastInfoRequest request) {
        super(request);
    }

    @Override
    void onHandleRequest() {
        pesRequestResponseNotify(getShareFilterToken());
    }

    @Override
    void onRelease() {
        if (null != mPesFilter) {
            try {
                Log.d(TAG, "onRelease filter id : " + mPesFilter.getId());
                mPesFilter.stop();
                mPesFilter.close();
            } catch (Exception e) {
                e.printStackTrace();
            }
            mPesFilter = null;
        } else {
            Log.e(TAG, "onRelease filter not open");
        }
    }

    private String getShareFilterToken() {
        PesRequest pesRequest = (PesRequest)mRequest;
        int pid = pesRequest.getTsPid();
        int streamId = pesRequest.getStreamId();

        Log.d(TAG, "getShareFilterToken request id : " + mRequest.getRequestId() + " pid :" + pid + " streamId : " + streamId);
        //Open Filter
        mPesFilter = mTuner.openFilter(Filter.TYPE_TS, Filter.SUBTYPE_PES, BUFFER_SIZE_PES_DEFAULT, null, null);
        if (null != mPesFilter) {
            Log.d(TAG, "getShareFilterToken pes filter id : " + mPesFilter.getId());
            Settings pesSettings = PesSettings.builder(Filter.TYPE_TS)
                    .setStreamId(streamId)//TBD need check
                    .build();
            mPesFilter.configure(TsFilterConfiguration.builder()
                    .setSettings(pesSettings)
                    .setTpid(pid)
                    .build());
            return mPesFilter.acquireSharedFilterToken();
        } else {
            Log.d(TAG, "getShareFilterToken error: can't get new filter");
            return null;
        }
    }

    private void pesRequestResponseNotify(String shareFilterToken) {
        PesResponse pesResponse = null;

        Log.d(TAG, "pesRequestResponseNotify shareFilterToken : " + shareFilterToken);
        if (null != shareFilterToken) {
            //response notify
            pesResponse = new PesResponse(mRequest.getRequestId(), 0, BroadcastInfoResponse.RESPONSE_RESULT_OK, shareFilterToken);
        } else {
            //response error
            pesResponse = new PesResponse(mRequest.getRequestId(), 0, BroadcastInfoResponse.RESPONSE_RESULT_ERROR, null);
        }
        if (null != mCallback) {
            mCallback.onResponse(pesResponse);
        }
    }
}
