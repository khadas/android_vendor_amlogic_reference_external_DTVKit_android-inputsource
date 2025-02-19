package com.droidlogic.broadcastinfo;

import android.media.tv.BroadcastInfoResponse;
import android.media.tv.BroadcastInfoRequest;
import android.media.tv.TimelineRequest;
import android.media.tv.TimelineResponse;
import android.media.tv.tuner.filter.Filter;
import android.media.tv.tuner.filter.FilterEvent;
import android.media.tv.tuner.filter.FilterCallback;
import android.media.tv.tuner.filter.TsFilterConfiguration;
import android.media.tv.tuner.filter.TemiEvent;
import android.media.tv.tuner.Tuner;
import android.os.Build;
import android.util.Log;

import com.droidlogic.broadcastinfo.BroadcastRequestExecutor;
import java.lang.Long;
import java.lang.Integer;
import java.util.Calendar;
import org.droidlogic.dtvkit.DtvkitGlueClient;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;


public class TimeLineRequestExecutor extends BroadcastRequestExecutor {
    private static final String TAG = "TimeLineRequestExecutor";
    private static final long BUFFER_SIZE_DEFAULT = 1024 * 4L;
    private static final int INVALID_ID = -1;
    private static final int DATA_LENGTH_DEFAULT = 20;
    private Filter mTemiFilter = null;
    private String mSelector = null;
    private int mTimeLineId = INVALID_ID;
    private FilterCallback mFilterCallback = new FilterCallback() {
        @Override
        public void onFilterEvent(Filter filter, FilterEvent[] filterEvents) {
            Log.d(TAG, "onFilterEvent filter id : " + filter.getId());
            for (FilterEvent event : filterEvents) {
                if (event instanceof TemiEvent) {
                    Log.d(TAG, "receive TemiEvent");
                    TemiEvent temiEvent = (TemiEvent) event;
                    parseTemiEvent(temiEvent.getPts(), temiEvent.getDescriptorTag(), temiEvent.getDescriptorData());
                }
            }
        }

        @Override
        public void onFilterStatusChanged(Filter filter, int status) {
            Log.d(TAG, "onFilterStatusChanged filter id : " + filter.getId() + " status : " + status);
        }
    };
    public TimeLineRequestExecutor(BroadcastInfoRequest request) {
        super(request);
    }

    @Override
    void onHandleRequest() {
        Log.d(TAG,"onHandleRequest");
        requestTemiFilter();
    }

    @Override
    void onRelease() {
        if (null != mTemiFilter) {
            try {
                Log.d(TAG, "onRelease filter id : " + mTemiFilter.getId());
                mTemiFilter.stop();
                mTemiFilter.close();
            } catch (Exception e) {
                e.printStackTrace();
            }
            mTemiFilter = null;
        } else {
            Log.e(TAG, "onRelease filter not open");
        }
    }

    private void requestTemiFilter() {
        TimelineRequest timeLineRequest = (TimelineRequest)mRequest;
        //mSelector = timeLineRequest.getSelector(); android T not have this method
        getTimeLineId(mSelector);
        Log.d(TAG, "TimelineRequest request id : " + timeLineRequest.getRequestId() + " selector :" + mSelector
                + " intervalMillis : " + timeLineRequest.getIntervalMillis() + " TimeLineId : " + mTimeLineId);
        try {
            JSONArray args = new JSONArray();
            args.put(mSelector);
            int pid = DtvkitGlueClient.getInstance().request("Hbbtv.HBBGetCurrentTimelinePid", args).getInt("data");
            mTemiFilter = mTuner.openFilter(Filter.TYPE_TS, Filter.SUBTYPE_TEMI, BUFFER_SIZE_DEFAULT, mHandlerExecutor, mFilterCallback);
            if (null == mTemiFilter) {
                timelineResponseNotify(BroadcastInfoResponse.RESPONSE_RESULT_ERROR, 0, 0, 0);
                return;
            }
            Log.d(TAG, "filter id : " + mTemiFilter.getId() + " pid :" + pid);
            mTemiFilter.configure(TsFilterConfiguration.builder()
                    .setSettings(null)
                    .setTpid(pid)
                    .build());
            mTemiFilter.start();
        } catch (Exception e) {
            Log.e(TAG, "requestTemiFilter = " + e.getMessage());
        }
    }

    private void getTimeLineId(String selector) {
        if ((null != selector) && (selector.contains(":"))) {
            String[] eventArgs = selector.split(":");
            try {
                mTimeLineId = Integer.parseInt(eventArgs[eventArgs.length - 1]);
            } catch (Exception e) {
                Log.e(TAG, "getTimeLineId error = " + e.getMessage());
            }
        }
    }

    private void timelineResponseNotify(int result, int unitsPerSecond, long ticks, long wallClock) {
        TimelineResponse response = new TimelineResponse(mRequest.getRequestId(), 0, result, mSelector, 1,
            unitsPerSecond, wallClock, ticks);
        if (null != mCallback) {
            mCallback.onResponse(response);
        }
    }

    private void parseTemiEvent(long pts, byte tag, byte[] data) {
        int dataLength = data.length;
        Log.d(TAG, "parseTemiEvent pts : " + pts + " tag :" + tag + " data length: " + dataLength);

        dumpBytes(data);
        int[] temiData = new int[dataLength];
        for (int i=0; i< dataLength; i++) {
            temiData[i] = Byte.toUnsignedInt(data[i]);
        }

        int timeLineId = temiData[2];
        Log.d(TAG,"parseTemiEvent timeLineId = " + timeLineId);
        if (timeLineId != mTimeLineId) {
            Log.d(TAG, "not need parse this event timeLineId : " + timeLineId + " mTimeLineId :" + mTimeLineId);
            return;
        }

        int has_timestamp = (data[0] >> 6) & 0x03;
        Log.d(TAG,"parseTemiEvent  has_timestamp = " + has_timestamp);
        int pos = 3;
        int unitsPerSecond = 0;
        long ticks = 0;
        long wallClock = 0;

        if (0 != has_timestamp) {
            unitsPerSecond = temiData[pos++] << 24;
            unitsPerSecond += temiData[pos++] << 16;
            unitsPerSecond += temiData[pos++] << 8;
            unitsPerSecond += temiData[pos++];
            if (1 == has_timestamp) {
                ticks = temiData[pos++] << 24;
                ticks += temiData[pos++] << 16;
                ticks += temiData[pos++] << 8;
                ticks += temiData[pos++];
            } else if (2 == has_timestamp) {
                ticks = temiData[pos++] << 24;
                ticks += temiData[pos++] << 16;
                ticks += temiData[pos++] << 8;
                ticks += temiData[pos++];
                ticks <<= 32;
                ticks += temiData[pos++] << 24;
                ticks += temiData[pos++] << 16;
                ticks += temiData[pos++] << 8;
                ticks += temiData[pos++];
            }
        }
        Calendar calendar = Calendar.getInstance();
        wallClock  = calendar.getTimeInMillis() + (calendar.getTimeZone().getRawOffset());

        Log.d(TAG, "parseTemiEvent : timeLineId : " + timeLineId + " unitsPerSecond : 0x" + Integer.toHexString(unitsPerSecond)
            + " ticks : 0x" + Long.toHexString(ticks) + " wallClock : 0x" + Long.toHexString(wallClock));
        timelineResponseNotify(BroadcastInfoResponse.RESPONSE_RESULT_OK, unitsPerSecond, ticks, wallClock);
    }
}
