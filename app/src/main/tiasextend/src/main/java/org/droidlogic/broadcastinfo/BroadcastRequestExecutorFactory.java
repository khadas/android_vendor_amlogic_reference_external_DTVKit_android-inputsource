package com.droidlogic.broadcastinfo;

import android.media.tv.BroadcastInfoRequest;
import android.media.tv.TvInputManager;
import android.os.Build;
import android.util.Log;

import com.droidlogic.broadcastinfo.BroadcastRequestExecutor;
import com.droidlogic.broadcastinfo.TsRequestExecutor;
import com.droidlogic.broadcastinfo.SectionRequestExecutor;
import com.droidlogic.broadcastinfo.TableRequestExecutor;
import com.droidlogic.broadcastinfo.CommandRequestExecutor;

public class BroadcastRequestExecutorFactory {
    private static final String TAG = "BroadcastRequestHandleFactory";

    public BroadcastRequestExecutorFactory() {}

    public static BroadcastRequestExecutor getRequestExecutor(BroadcastInfoRequest request) {
        if (null == request) {
            return null;
        }

        switch (request.getType()) {
            case TvInputManager.BROADCAST_INFO_TYPE_TS: {
                return new TsRequestExecutor(request);
            }
            case TvInputManager.BROADCAST_INFO_TYPE_SECTION: {
                return new SectionRequestExecutor(request);
            }
            case TvInputManager.BROADCAST_INFO_TYPE_TABLE: {
                return new TableRequestExecutor(request);
            }
            case TvInputManager.BROADCAST_INFO_TYPE_PES: {
                return new PesRequestExecutor(request);
            }
            case TvInputManager.BROADCAST_INFO_TYPE_DSMCC: {
                return new DsmccRequestExecutor(request);
            }
            case TvInputManager.BROADCAST_INFO_STREAM_EVENT: {
                return new StreamRequestExecutor(request);
            }
            case TvInputManager.BROADCAST_INFO_TYPE_COMMAND: {
                return new CommandRequestExecutor(request);
            }
            case TvInputManager.BROADCAST_INFO_TYPE_TIMELINE: {
                return new TimeLineRequestExecutor(request);
            }
            default:
                Log.e(TAG, "broadRequestHandle request type error");
                return null;
        }
    }
}
