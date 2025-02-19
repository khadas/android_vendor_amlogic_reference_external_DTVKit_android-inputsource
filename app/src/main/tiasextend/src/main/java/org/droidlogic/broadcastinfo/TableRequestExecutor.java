package com.droidlogic.broadcastinfo;

import android.media.tv.BroadcastInfoRequest;
import android.media.tv.BroadcastInfoResponse;
import android.media.tv.TableRequest;
import android.media.tv.TableResponse;
import android.media.tv.tuner.filter.Filter;
import android.media.tv.tuner.filter.FilterCallback;
import android.media.tv.tuner.filter.FilterEvent;
import android.media.tv.tuner.filter.SectionEvent;
import android.media.tv.tuner.filter.SectionSettingsWithTableInfo;
import android.media.tv.tuner.filter.Settings;
import android.media.tv.tuner.filter.TsFilterConfiguration;
import android.net.Uri;
import android.os.Build;
import android.util.Log;
import com.droidlogic.broadcastinfo.BroadcastRequestExecutor;

public class TableRequestExecutor extends BroadcastRequestExecutor {
    private static final String TAG = "TableRequestExecutor";

    private static final long BUFFER_SIZE_SECTION_DEFAULT = 1024 * 4L;

    private Filter mTableFilter = null;

    public TableRequestExecutor(BroadcastInfoRequest request) {
        super(request);
    }

    @Override
    void onHandleRequest() {
        handleTableRequest();
    }

    @Override
    void onRelease() {
        if (null != mTableFilter) {
            try {
                Log.d(TAG, "onRelease filter id : " + mTableFilter.getId());
                mTableFilter.stop();
                mTableFilter.close();
            } catch (Exception e) {
                e.printStackTrace();
            }
            mTableFilter = null;
        } else {
            Log.e(TAG, "onRelease filter not open");
        }
        //TBD:need send failed response?
    }


    private void handleTableRequest() {
        TableRequest tableRequest = (TableRequest)mRequest;
        if (TableRequest.TABLE_NAME_PAT == tableRequest.getTableName()) {
            requestPatFilter(0, 0, new FilterCallback() {
                @Override
                public void onFilterEvent(Filter filter, FilterEvent[] filterEvents) {
                    Log.d(TAG, "onFilterEvent filter id : " + filter.getId());
                    for (FilterEvent event : filterEvents) {
                        if (event instanceof SectionEvent) {
                            SectionEvent sectionEvent = (SectionEvent) event;
                            patDataResponse(filter, sectionEvent);
                        }
                    }
                }

                @Override
                public void onFilterStatusChanged(Filter filter, int i) {

                }
            });
        } else if (TableRequest.TABLE_NAME_PMT == tableRequest.getTableName()) {
            //TBD:need parser PAT table and start PMT filter?
        }
    }


    private void requestPatFilter(int pid, int tableId, FilterCallback callback) {
        Log.d(TAG, "setRequestTableListener pid : " + pid + " table id : " + tableId);
        mTableFilter = mTuner.openFilter(Filter.TYPE_TS, Filter.SUBTYPE_SECTION, BUFFER_SIZE_SECTION_DEFAULT, mHandlerExecutor, callback);
        if (null == mTableFilter) {
            //TBD response error
            tableResponseNotify(0, BroadcastInfoResponse.RESPONSE_RESULT_ERROR, null, 0, 0);
            return;
        }
        Log.d(TAG, "filter id : " + mTableFilter.getId());
        Settings sectionSettings = SectionSettingsWithTableInfo.builder(Filter.TYPE_TS)
                .setTableId(tableId)
                .setCrcEnabled(false)
                .setRaw(false)
                .setRepeat(false)
                .build();
        mTableFilter.configure(TsFilterConfiguration.builder()
                .setSettings(sectionSettings)
                .setTpid(pid)
                .build());
        mTableFilter.start();
    }


    private void patDataResponse(Filter filter, SectionEvent sectionEvent) {
        Log.d(TAG, "patDataResponse tableId : " + sectionEvent.getTableId() + " version :" + sectionEvent.getVersion()
                + " data len : " + sectionEvent.getDataLength() + " sectionNum : " + sectionEvent.getSectionNumber());
        byte[] buffer = new byte[sectionEvent.getDataLength()];
        filter.read(buffer, 0, sectionEvent.getDataLength());
        //TBD:how to save pat data?

        tableResponseNotify(sectionEvent.getSectionNumber(), BroadcastInfoResponse.RESPONSE_RESULT_OK, null, sectionEvent.getVersion(), sectionEvent.getDataLength());
        //TBD: debug test
        dumpBytes(buffer);
    }

    private void tableResponseNotify(int sequence, int responseResult, Uri tableUri, int version, int size) {
        TableResponse response = new TableResponse(mRequest.getRequestId(), sequence, responseResult, tableUri, version, size);
        if (null != mCallback) {
            mCallback.onResponse(response);
        }
    }
}
