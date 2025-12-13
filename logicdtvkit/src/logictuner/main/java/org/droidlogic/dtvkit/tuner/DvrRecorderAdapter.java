/*
 * Copyright 2012, The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package droidlogic.dtvkit.tuner;

import android.media.tv.tuner.Tuner;
import android.media.tv.tuner.dvr.DvrRecorder;
import android.media.tv.tuner.dvr.DvrSettings;
import android.media.tv.tuner.dvr.OnRecordStatusChangedListener;
import android.media.tv.tuner.filter.Filter;
import android.util.Log;
import android.os.ParcelFileDescriptor;

import java.lang.Long;
import java.util.concurrent.Executor;

public class DvrRecorderAdapter {
    private static final String TAG = "DvrRecorderAdapter";
    private static final boolean DEBUG = true;

    private DvrRecorder mDvrRecorder;
    private int mTunerClientId;
    private long mNativeCallbackContext;

    private native void nativeRecordStatusCallback(int status);

    public DvrRecorderAdapter(DvrRecorder dvrRecorder, int tunerClientId, long nativeCallbackContext) {
        mDvrRecorder = dvrRecorder;
        mTunerClientId = tunerClientId;
        mNativeCallbackContext = nativeCallbackContext;
        Log.d(TAG, "DvrRecorderAdapter dvrRecorder : " + dvrRecorder + " tunerClientId : " + tunerClientId +
            " NativeCallbackContext : " + Long.toHexString(mNativeCallbackContext));
    }

    private int attachFilter(FilterAdapter filterAdapter) {
        int result = Tuner.RESULT_UNAVAILABLE;
        if (null != mDvrRecorder) {
            if ((null != filterAdapter) && (null != filterAdapter.getFilter())) {
                result = mDvrRecorder.attachFilter(filterAdapter.getFilter());
            } else {
                Log.e(TAG, "attachFilter filter has close");
            }
        } else {
            Log.e(TAG, "attachFilter Recorder has close");
        }
        Log.d(TAG, "attachFilter filterAdapter : " + filterAdapter + " result : " + result);
        return result;
    }

    private int detachFilter(FilterAdapter filterAdapter) {
        int result = Tuner.RESULT_UNAVAILABLE;
        if (null != mDvrRecorder) {
            if ((null != filterAdapter) && (null != filterAdapter.getFilter())) {
                result = mDvrRecorder.detachFilter(filterAdapter.getFilter());
            } else {
                Log.e(TAG, "detachFilter filter has close");
            }
        } else {
            Log.e(TAG, "detachFilter Recorder has close");
        }
        Log.d(TAG, "detachFilter filterAdapter : " + filterAdapter + " result : " + result);
        return result;
    }

    private int configure(DvrSettings settings) {
        int result = Tuner.RESULT_UNAVAILABLE;
        if ((null != mDvrRecorder) && (null != settings)) {
            result = mDvrRecorder.configure(settings);
        } else {
            Log.e(TAG, "configure Recorder has close");
        }
        Log.d(TAG, "configure settings : " + settings + " result : " + result);
        return result;
    }

    private int setRecordBufferStatusCheckIntervalHint(long durationInMs) {
        int result = Tuner.RESULT_UNAVAILABLE;
        if (null != mDvrRecorder) {
            result = mDvrRecorder.setRecordBufferStatusCheckIntervalHint(durationInMs);
        } else {
            Log.e(TAG, "Recorder has close");
        }
        Log.d(TAG, "setRecordBufferStatusCheckIntervalHint durationInMs : " + durationInMs + " result : " + result);
        return result;
    }

    private int start() {
        int result = Tuner.RESULT_UNAVAILABLE;
        if (null != mDvrRecorder) {
            result = mDvrRecorder.start();
        } else {
            Log.e(TAG, "Recorder has close");
        }
        Log.d(TAG, "start result : " + result);
        return result;
    }

    private int stop() {
        int result = Tuner.RESULT_UNAVAILABLE;
        if (null != mDvrRecorder) {
            result = mDvrRecorder.stop();
        } else {
            Log.e(TAG, "Recorder has close");
        }
        Log.d(TAG, "stop result : " + result);
        return result;
    }

    private int flush() {
        int result = Tuner.RESULT_UNAVAILABLE;
        if (null != mDvrRecorder) {
            result = mDvrRecorder.flush();
        } else {
            Log.e(TAG, "Recorder has close");
        }
        Log.d(TAG, "flush result : " + result);
        return result;
    }

    private void close() {
        Log.d(TAG, "close mDvrRecorder : " + mDvrRecorder + " mTunerClientId : " + mTunerClientId);
        if (null != mDvrRecorder) {
            mDvrRecorder.close();
        } else {
            Log.e(TAG, "Recorder has close");
        }
        mDvrRecorder = null;
        mTunerClientId = 0xFFFF;
        return;
    }

    private void setFileDescriptor(ParcelFileDescriptor fd) {
        Log.d(TAG, "setFileDescriptor : " + fd);
        if (null != mDvrRecorder) {
            mDvrRecorder.setFileDescriptor(fd);
        } else {
            Log.e(TAG, "Recorder has close");
        }
        return;
    }

    private long write(long size) {
        long result = 0;

        Log.d(TAG, "write size : " + size);
        if (null != mDvrRecorder) {
            result = mDvrRecorder.write(size);
        } else {
            Log.e(TAG, "Recorder has close");
        }
        Log.d(TAG, "write result : " + result);
        return result;
    }

    private long write(byte[] buffer, long offset, long size) {
        long result = 0;

        Log.d(TAG, "write Array length=" + buffer.length + ", offset=" + offset + ", size=" + size);
        if (null != mDvrRecorder) {
            result = mDvrRecorder.write(buffer, offset, size);
        } else {
            Log.e(TAG, "Recorder has close");
        }
        Log.d(TAG, "write result : " + result);
        return result;
    }

    public static class RecordStatusCallback implements OnRecordStatusChangedListener {
        private DvrRecorderAdapter mDvrRecorderAdapter;

        public RecordStatusCallback() {}

        public void setCallbackDvrRecorderAdapter(DvrRecorderAdapter dvrRecorderAdapter) {
            mDvrRecorderAdapter = dvrRecorderAdapter;
        }

        @Override
        public void onRecordStatusChanged(int status) {
            Log.d(TAG, "onRecordStatusChanged status : " + status);
            mDvrRecorderAdapter.nativeRecordStatusCallback(status);
        }
    }
}
