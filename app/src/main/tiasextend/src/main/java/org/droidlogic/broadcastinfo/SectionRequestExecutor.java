package com.droidlogic.broadcastinfo;

import android.media.tv.BroadcastInfoRequest;
import android.media.tv.BroadcastInfoResponse;
import android.media.tv.SectionRequest;
import android.media.tv.SectionResponse;
import android.media.tv.tuner.filter.Filter;
import android.media.tv.tuner.filter.FilterCallback;
import android.media.tv.tuner.filter.FilterEvent;
import android.media.tv.tuner.filter.SectionEvent;
import android.media.tv.tuner.filter.SectionSettingsWithTableInfo;
import android.media.tv.tuner.filter.Settings;
import android.media.tv.tuner.filter.TsFilterConfiguration;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import java.util.ArrayList;
import java.util.List;

import com.droidlogic.broadcastinfo.BroadcastRequestExecutor;

public class SectionRequestExecutor extends BroadcastRequestExecutor {
    private static final String TAG = "SectionRequestExecutor1";

    private static final long BUFFER_SIZE_SECTION_DEFAULT = 1024 * 32L;
    private Filter mSectionFilter = null;
    private SectionEvent mOldSectionEvent = null;

    private FilterCallback mFilterCallback = new FilterCallback() {
        @Override
        public void onFilterEvent(Filter filter, FilterEvent[] filterEvents) {
            Log.d(TAG, "onFilterEvent filter id : " + filter.getId() + "event length : " + filterEvents.length);
            for (FilterEvent event : filterEvents) {
                if (event instanceof SectionEvent) {
                    SectionEvent sectionEvent = (SectionEvent) event;
                    if (BroadcastInfoRequest.REQUEST_OPTION_AUTO_UPDATE == mRequest.getOption()) {
                        if (false == isOldSectionEvent(sectionEvent)) {
                            onSectionFilterListener(filter, sectionEvent);
                        } else {
                            byte[] buffer = new byte[sectionEvent.getDataLength()];
                            filter.read(buffer, 0, sectionEvent.getDataLength());//need consume the data
                            Log.d(TAG, "old section for request option auto update, not need send");
                        }
                    } else {
                        onSectionFilterListener(filter, sectionEvent);
                    }
                } else {
                    Log.d(TAG, "it is not section event");
                }
            }
        }

        @Override
        public void onFilterStatusChanged(Filter filter, int status) {
            //Log.d(TAG, "onFilterStatusChanged filter id : " + filter.getId() + " status : " + status);
        }
    };

    public SectionRequestExecutor(BroadcastInfoRequest request) {
        super(request);
    }

    @Override
    void onHandleRequest() {
        requestSectionFilter();
    }

    @Override
    void onRelease() {
        if (null != mSectionFilter) {
            try {
                Log.d(TAG, "onRelease filter id : " + mSectionFilter.getId() + " requestId : " + mRequest.getRequestId());
                mSectionFilter.stop();
                mSectionFilter.flush();
                mSectionFilter.close();
            } catch (Exception e) {
                e.printStackTrace();
            }
            mSectionFilter = null;
        } else {
            Log.e(TAG, "onRelease filter not open");
        }
        //TBD:need send failed response?
    }

    private boolean isOldSectionEvent(SectionEvent sectionEvent) {
        if (null == mOldSectionEvent) {
            mOldSectionEvent = sectionEvent;
            return false;
        }
        Log.d(TAG, "sectionEvent : " + sectionEvent.getVersion() + " mOldSectionEvent : " + mOldSectionEvent.getVersion());
        if ((sectionEvent.getVersion() == mOldSectionEvent.getVersion())
            && (sectionEvent.getSectionNumber() == mOldSectionEvent.getSectionNumber())
            && (sectionEvent.getDataLength() == mOldSectionEvent.getDataLength())
            && (sectionEvent.getTableId() == mOldSectionEvent.getTableId())) {
            return true;
        } else {
            mOldSectionEvent = sectionEvent;
        }
        return false;
    }

    private void requestSectionFilter() {
        SectionRequest sectionRequest = (SectionRequest)mRequest;

        Log.d(TAG, "setSectionFilter request id : " + sectionRequest.getRequestId() + " tableId :" + sectionRequest.getTableId()
                + " pid : " + sectionRequest.getTsPid() + " version :" + sectionRequest.getVersion() + "requestOption :" + mRequest.getOption());

        //if (BroadcastInfoRequest.REQUEST_OPTION_AUTO_UPDATE == mRequest.getOption()) {
        //    mOldSectionEventList = new ArrayList<SectionEvent>();
        //}

        mSectionFilter = mTuner.openFilter(Filter.TYPE_TS, Filter.SUBTYPE_SECTION, BUFFER_SIZE_SECTION_DEFAULT, mHandlerExecutor, mFilterCallback);
        if (null == mSectionFilter) {
            sectionResponseNotify(0, BroadcastInfoResponse.RESPONSE_RESULT_ERROR, 0, 0, null);
            return;
        }
        Log.d(TAG, "filter id : " + mSectionFilter.getId());
        Settings sectionSettings = SectionSettingsWithTableInfo.builder(Filter.TYPE_TS)
                .setTableId(sectionRequest.getTableId())
                .setCrcEnabled(true)
                .setRaw(false)
                .setRepeat(true)
                .build();

        mSectionFilter.configure(TsFilterConfiguration.builder()
                .setSettings(sectionSettings)
                .setTpid(sectionRequest.getTsPid())
                .build());
        mSectionFilter.start();
    }

    private void onSectionFilterListener(Filter filter, SectionEvent sectionEvent) {
        Log.d(TAG, "onSectionFilterListener filter id :" + filter.getId() + "tableId : " + sectionEvent.getTableId() + " version :" + sectionEvent.getVersion()
                + " data len : " + sectionEvent.getDataLength() + " sectionNum : " + sectionEvent.getSectionNumber());
        byte[] buffer = new byte[sectionEvent.getDataLength()];
        filter.read(buffer, 0, sectionEvent.getDataLength());
        Bundle data = new Bundle();
        data.putByteArray(null, buffer);//For seraphic the key need "SessionData"
        sectionResponseNotify(sectionEvent.getSectionNumber(), BroadcastInfoResponse.RESPONSE_RESULT_OK, 0, sectionEvent.getVersion(), data);
        //TBD: debug test
        //dumpBytes(buffer);
    }


    private void sectionResponseNotify(int sequence, int responseResult, int sessionId, int version, Bundle sessionData) {
        SectionResponse response = new SectionResponse(mRequest.getRequestId(), sequence, responseResult, sessionId, version, sessionData);
        if (null != mCallback) {
            mCallback.onResponse(response);
        }
    }
}
