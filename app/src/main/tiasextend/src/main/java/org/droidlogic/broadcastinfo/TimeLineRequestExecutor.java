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
    private Runnable mPtsRunnable = null;

    // Toggle block: Switch between native Android Tuner filter and DTVKit Middleware API
    private static final boolean USE_DTVKIT_FOR_TEMI = true;
    private Runnable mTemiRunnable = null;
    private int mDtvkitTemiFilterId = INVALID_ID;

    private int mTimeLineId = INVALID_ID;
    private long mLastNotifyTimeMs = 0;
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
        Log.d(TAG, "onHandleRequest selector = " + mSelector);
        if (mRequest instanceof TimelineRequest) {
            mSelector = ((TimelineRequest)mRequest).getSelector();
        }

        if ("urn:dvb:css:timeline:pts".equals(mSelector)) {
            requestPtsTimelineViaDtvkit();
        } else if (mSelector != null && mSelector.startsWith("urn:dvb:css:timeline:temi")) {
            requestTemiFilter();
        } else {
            Log.e(TAG, "Unsupported timeline selector: " + mSelector);
        }
    }

    @Override
    void onRelease() {
        if (mExtractorHandler != null && mPtsRunnable != null) {
            mExtractorHandler.removeCallbacks(mPtsRunnable);
            mPtsRunnable = null;
        }

        if (USE_DTVKIT_FOR_TEMI) {
            if (mExtractorHandler != null && mTemiRunnable != null) {
                mExtractorHandler.removeCallbacks(mTemiRunnable);
                mTemiRunnable = null;
            }
            if (mDtvkitTemiFilterId != INVALID_ID) {
                try {
                    JSONArray args = new JSONArray();
                    args.put(mDtvkitTemiFilterId);
                    DtvkitGlueClient.getInstance().request("Dvb.stopTEMITimelineMonitoring", args);
                } catch (Exception e) {
                    Log.e(TAG, "stopTEMITimelineMonitoring = " + e.getMessage());
                }
                mDtvkitTemiFilterId = INVALID_ID;
            }
        } else {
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
    }

    private void requestPtsTimelineViaDtvkit() {
        final TimelineRequest timeLineRequest = (TimelineRequest)mRequest;
        final int intervalMillis = timeLineRequest.getIntervalMillis();

        mPtsRunnable = new Runnable() {
            @Override
            public void run() {
                try {
                    JSONArray args = new JSONArray();
                    JSONObject response = DtvkitGlueClient.getInstance().request("Dvb.getCurrentPtsTimestamp", args);
                    if (response != null && response.optBoolean("accepted", false) && response.has("data")) {
                        JSONObject dataObj = response.getJSONObject("data");
                        long ptsTicks = dataObj.getLong("pts");
                        long wallClock = System.currentTimeMillis();
                        int unitsPerSecond = dataObj.optInt("timescale", 90000);
                        timelineResponseNotify(BroadcastInfoResponse.RESPONSE_RESULT_OK, unitsPerSecond, ptsTicks, wallClock);
                    }
                } catch (Exception e) {
                    Log.e(TAG, "requestPtsTimeline = " + e.getMessage());
                }

                if (intervalMillis > 0 && mExtractorHandler != null) {
                    mExtractorHandler.postDelayed(this, intervalMillis);
                }
            }
        };

        if (mExtractorHandler != null) {
            mExtractorHandler.post(mPtsRunnable);
        }
    }

    private void requestTemiFilter() {
        getTimeLineId(mSelector);
        int componentTag = getComponentTag(mSelector);

        if (USE_DTVKIT_FOR_TEMI) {
            requestTemiFilterViaDtvkit(componentTag, mTimeLineId);
        } else {
            requestTemiFilterViaTuner();
        }
    }

    private int getComponentTag(String selector) {
        if (selector != null && selector.contains(":")) {
            String[] eventArgs = selector.split(":");
            if (eventArgs.length >= 2) {
                try {
                    return Integer.parseInt(eventArgs[eventArgs.length - 2]);
                } catch (Exception e) {
                    Log.e(TAG, "getComponentTag error = " + e.getMessage());
                }
            }
        }
        return INVALID_ID;
    }

    private void requestTemiFilterViaDtvkit(int componentTag, int timelineId) {
        final TimelineRequest timeLineRequest = (TimelineRequest)mRequest;
        final int intervalMillis = timeLineRequest.getIntervalMillis();
        Log.d(TAG, "requestTemiFilterViaDtvkit componentTag: " + componentTag + ", timelineId: " + timelineId);

        try {
            JSONArray args = new JSONArray();
            args.put(componentTag);
            args.put(timelineId);
            JSONObject response = DtvkitGlueClient.getInstance().request("Dvb.startTEMITimelineMonitoring", args);
            if (response != null && response.optBoolean("accepted", false)) {
                mDtvkitTemiFilterId = response.getInt("data");
            } else {
                timelineResponseNotify(BroadcastInfoResponse.RESPONSE_RESULT_ERROR, 0, 0, 0);
                return;
            }
        } catch (Exception e) {
            Log.e(TAG, "startTEMITimelineMonitoring = " + e.getMessage());
            timelineResponseNotify(BroadcastInfoResponse.RESPONSE_RESULT_ERROR, 0, 0, 0);
            return;
        }

        /*mTemiRunnable = new Runnable() {
            @Override
            public void run() {
                try {
                    JSONArray args = new JSONArray();
                    args.put(mDtvkitTemiFilterId);
                    JSONObject response = DtvkitGlueClient.getInstance().request("Dvb.getCurrentTemiTimestamp", args);
                    if (response != null && response.optBoolean("accepted", false) && response.has("data")) {
                        JSONObject dataObj = response.getJSONObject("data");
                        long ptsTicks = dataObj.getLong("timestamp");
                        long wallClock = System.currentTimeMillis();
                        int unitsPerSecond = dataObj.optInt("timescale", 90000);
                        timelineResponseNotify(BroadcastInfoResponse.RESPONSE_RESULT_OK, unitsPerSecond, ptsTicks, wallClock);
                    }
                } catch (Exception e) {
                    Log.e(TAG, "getCurrentTemiTimestamp = " + e.getMessage());
                }

                if (intervalMillis > 0 && mExtractorHandler != null) {
                    mExtractorHandler.postDelayed(this, intervalMillis);
                }
            }
        };

        if (mExtractorHandler != null) {
            mExtractorHandler.post(mTemiRunnable);
        }*/
    }

    private void requestTemiFilterViaTuner() {
        TimelineRequest timeLineRequest = (TimelineRequest)mRequest;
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
            timelineResponseNotify(BroadcastInfoResponse.RESPONSE_RESULT_ERROR, 0, 0, 0);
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
        /*The unitsPerTick of the timeline shall be 1 and the
        unitsPerSecond of the timeline shall be equal to the
        value of the timescale field.*/
        int unitsPerSecond = 0;
        long ticks = 0;
        long wallClock = 0;

        if (0 != has_timestamp) {
            unitsPerSecond = (temiData[pos++] << 24) |
                             (temiData[pos++] << 16) |
                             (temiData[pos++] << 8)  |
                             (temiData[pos++]);

            if (1 == has_timestamp) {
                ticks = (((long)temiData[pos++]) << 24) |
                        (((long)temiData[pos++]) << 16) |
                        (((long)temiData[pos++]) << 8)  |
                        (((long)temiData[pos++]));
                // confirm not overflow
                ticks &= 0xFFFFFFFFL;
            } else if (2 == has_timestamp) {
                ticks = (((long)temiData[pos++]) << 56) |
                        (((long)temiData[pos++]) << 48) |
                        (((long)temiData[pos++]) << 40) |
                        (((long)temiData[pos++]) << 32) |
                        (((long)temiData[pos++]) << 24) |
                        (((long)temiData[pos++]) << 16) |
                        (((long)temiData[pos++]) << 8)  |
                        (((long)temiData[pos++]));
            }
        }
        Calendar calendar = Calendar.getInstance();
        wallClock  = calendar.getTimeInMillis() + (calendar.getTimeZone().getRawOffset());

        TimelineRequest timeLineRequest = (TimelineRequest)mRequest;
        int intervalMillis = timeLineRequest.getIntervalMillis();
        long currentTimeMs = System.currentTimeMillis();

        // control report frequency defined by intervalMillis
        if (intervalMillis > 0 && (currentTimeMs - mLastNotifyTimeMs) < intervalMillis) {
            Log.d(TAG, "parseTemiEvent: dropped due to intervalMillis throttling");
            return;
        }
        mLastNotifyTimeMs = currentTimeMs;

        Log.d(TAG, "parseTemiEvent : timeLineId : " + timeLineId + " unitsPerSecond : 0x" + Integer.toHexString(unitsPerSecond)
            + " ticks : 0x" + Long.toHexString(ticks) + " wallClock : 0x" + Long.toHexString(wallClock));
        timelineResponseNotify(BroadcastInfoResponse.RESPONSE_RESULT_OK, unitsPerSecond, ticks, wallClock);
    }
}
