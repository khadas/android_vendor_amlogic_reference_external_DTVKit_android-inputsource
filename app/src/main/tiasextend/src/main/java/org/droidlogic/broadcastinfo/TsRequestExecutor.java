package com.droidlogic.broadcastinfo;

import android.media.tv.BroadcastInfoResponse;
import android.media.tv.BroadcastInfoRequest;
import android.media.tv.TsRequest;
import android.media.tv.TsResponse;
import android.media.tv.tuner.filter.FilterEvent;
import android.media.tv.tuner.filter.SharedFilterCallback;
import android.media.tv.tuner.filter.SectionSettingsWithTableInfo;
import android.media.tv.tuner.filter.Settings;
import android.media.tv.tuner.filter.SharedFilter;
import android.media.tv.tuner.filter.TsFilterConfiguration;
import android.media.tv.tuner.Tuner;
import android.os.Build;
import android.util.Log;

import android.media.tv.tuner.filter.Filter;
import com.droidlogic.broadcastinfo.BroadcastRequestExecutor;

public class TsRequestExecutor extends BroadcastRequestExecutor {
    private static final String TAG = "TsRequestExecutor1";

    private static final long BUFFER_SIZE_SECTION_DEFAULT = 1024 * 4L;
    private static final long BUFFER_SIZE_SECTION_LARGE = 1024 * 16L;

    private Filter mTsFilter = null;
    private String mShareFilterToken = null;

    public TsRequestExecutor(BroadcastInfoRequest request) {
        super(request);
    }

    @Override
    void onHandleRequest() {
        tsRequestResponseNotify(getShareFilterToken());
    }

    @Override
    void onRelease() {
        if (null != mTsFilter) {
        Log.d(TAG, "onRelease filter id : " + mTsFilter.getId() + " mShareFilterToken : " + mShareFilterToken);
            if (null != mShareFilterToken) {
                mTsFilter.freeSharedFilterToken(mShareFilterToken);
                mShareFilterToken = null;
            }
            mTsFilter.stop();
            mTsFilter.close();
            mTsFilter = null;
        } else {
            Log.e(TAG, "onRelease filter not open");
        }
        //TBD:need send failed response?
    }

    private String getShareFilterToken() {
        TsRequest tsRequest = (TsRequest)mRequest;
        int pid = tsRequest.getTsPid();

        Log.d(TAG, "getShareFilterToken request Pid : " + tsRequest.getTsPid());
        //Open Filter
        mTsFilter = mTuner.openFilter(Filter.TYPE_TS, Filter.SUBTYPE_TS, BUFFER_SIZE_SECTION_LARGE, null, null);
        if (null != mTsFilter) {
            Log.d(TAG, "getShareFilterToken tsFilter id : " + mTsFilter.getId());
/*
            Settings recordSettings = RecordSettings.builder(Filter.TYPE_TS)
                    .setTsIndexMask(0)
                    .setScIndexType(0)
                    .setScIndexMask(0)
                    .build();
*/
            mTsFilter.configure(TsFilterConfiguration.builder()
                    .setSettings(null)
                    .setTpid(pid)
                    .build());
            mShareFilterToken = mTsFilter.acquireSharedFilterToken();
//            testShareFilter();
            return mShareFilterToken;
        } else {
            Log.d(TAG, "getShareFilterToken error: can't get new filter");
            return null;
        }
    }

    private void tsRequestResponseNotify(String shareFilterToken) {
        TsResponse tsResponse = null;

        Log.d(TAG, "tsRequestResponseNotify shareFilterToken : " + shareFilterToken);
        if (null != shareFilterToken) {
            //response notify
            tsResponse = new TsResponse(mRequest.getRequestId(), 0, BroadcastInfoResponse.RESPONSE_RESULT_OK, shareFilterToken);
        } else {
            //response error
            tsResponse = new TsResponse(mRequest.getRequestId(), 0, BroadcastInfoResponse.RESPONSE_RESULT_ERROR, null);
        }
        if (null != mCallback) {
            mCallback.onResponse(tsResponse);
        }
    }
/*
    private void testShareFilter() {
        SharedFilter filter = Tuner.openSharedFilter(TIASRequestManager.mContext, mShareFilterToken, mHandlerExecutor, mFilterCallback);
        filter.start();
        Log.d(TAG, "testShareFilter filter : " + filter);
    }

    private SharedFilterCallback mFilterCallback = new SharedFilterCallback() {
        @Override
        public void onFilterEvent(SharedFilter filter, FilterEvent[] filterEvents) {
            Log.d(TAG, "onFilterEvent filter : " + filter + " filterEvents : " + filterEvents);
        }

        @Override
        public void onFilterStatusChanged(SharedFilter filter, int status) {
            Log.d(TAG, "onFilterStatusChanged filter : " + filter + " status : " + status);
        }
    };
*/
}
