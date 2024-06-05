package com.droidlogic.broadcastinfo;

import android.media.tv.BroadcastInfoRequest;
import android.media.tv.BroadcastInfoResponse;
import android.media.tv.SectionRequest;
import android.media.tv.SectionResponse;
import android.media.tv.TsRequest;
import android.media.tv.TsResponse;
import android.os.Bundle;
import android.util.Log;

public class RequestTestExecutor extends BroadcastRequestExecutor {
    private static final String TAG = "RequestTestExecutor";

    public RequestTestExecutor(BroadcastInfoRequest request) {
        super(request);
    }

    @Override
    void onHandleRequest() {
        Log.d(TAG, "onHandleRequest mRequest id  : " + mRequest.getRequestId());
        if (mRequest instanceof SectionRequest) {
            SectionRequest sectionRequest = (SectionRequest)mRequest;
            Log.d(TAG, "setSectionFilter request id : " + sectionRequest.getRequestId() + " tableId :" + sectionRequest.getTableId()
                    + " pid : " + sectionRequest.getTsPid() + " version :" + sectionRequest.getVersion());
            byte[] test = {0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77};
            Bundle testBundle = new Bundle();
            testBundle.putByteArray(null, test);
            SectionResponse response = new SectionResponse(mRequest.getRequestId(), 0, BroadcastInfoResponse.RESPONSE_RESULT_OK, 0, 0, testBundle);
            if (null != mCallback) {
                mCallback.onResponse(response);
                Log.d(TAG, "onHandleRequest send SectionResponse");
            }

        } else if (mRequest instanceof TsRequest) {
            TsRequest tsRequest = (TsRequest)mRequest;
            Log.d(TAG, "getShareFilterToken request Pid : " + tsRequest.getTsPid());
            String shareFilterToken = "this is TsResponse send shareFilterToken";
            TsResponse tsResponse = new TsResponse(mRequest.getRequestId(), 0, BroadcastInfoResponse.RESPONSE_RESULT_OK, shareFilterToken);
            if (null != mCallback) {
                mCallback.onResponse(tsResponse);
                Log.d(TAG, "onHandleRequest send TsResponse");
            }
        }
    }

    @Override
    void onRelease() {
        Log.d(TAG, "onRelease mRequest id  : " + mRequest.getRequestId());
    }
}
