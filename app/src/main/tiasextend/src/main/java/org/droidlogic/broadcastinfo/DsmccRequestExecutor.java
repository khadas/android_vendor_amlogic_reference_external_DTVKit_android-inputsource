package com.droidlogic.broadcastinfo;

import android.media.tv.BroadcastInfoResponse;
import android.media.tv.BroadcastInfoRequest;
import android.media.tv.DsmccRequest;
import android.media.tv.DsmccResponse;
import android.os.Build;
import java.io.BufferedReader;
import android.os.ParcelFileDescriptor;
import android.util.Log;
import java.io.FileReader;

import android.media.tv.tuner.filter.Filter;
import com.droidlogic.broadcastinfo.BroadcastRequestExecutor;
import java.io.File;
import java.io.FileWriter;
import org.droidlogic.dtvkit.DtvkitGlueClient;
import java.io.IOException;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class DsmccRequestExecutor extends BroadcastRequestExecutor {
    private static final String TAG = "DsmccRequestExecutor";

    private static class RequestState {
        String fileData = "";
        int fileNbytes = 0;
        int fileFlag = 0;
    }

    private static Map<Integer, RequestState> requestStateMap = new ConcurrentHashMap<>();
    public DsmccRequestExecutor(BroadcastInfoRequest request) {
        super(request);
    }

    @Override
    void onHandleRequest() {
        dsmccRequestHandle();
    }

    @Override
    void onRelease() {
        removeDsmccRequest();
    }

    @Override
    public void onSignalHandler(String signal, JSONObject data) {
        Log.i(TAG, "onSignalHandler onSignal: " + signal + " : " + data);
        if (signal.equals("hbbDSMCCFileRequestCallback")) {
            try {
                int total  = data.getInt("total");
                int result = data.getInt("result");
                int flag   = data.getInt("flag");
                int id = data.getInt("refid");
                int length = data.getInt("nbytes");
                String fileData = data.getString("data");
                Log.d(TAG,"hbbDSMCCFileRequestCallback total=" + total + " result=" + result + " flag=" + flag + " id=" + id + " length=" + length + " map_size= "+requestStateMap.size());
                String filePath = "/data/data/com.droidlogic.dtvkit.inputsource/"+ Integer.toString(id) +"dsmcc_file.json";
                if (result == 5) {
                    File file = new File(filePath);
                    try {
                    FileWriter writer = new FileWriter(file);
                    writer.write("");
                    writer.close();
                    } catch (IOException e) {
                        Log.e(TAG, "Unable to write DSMCC file " + e.getMessage());
                    }
                    requestStateMap.remove(id);
                    dsmccResponseNotify(id, filePath);
                } else {
                    if (total == 1) {
                        File file = new File(filePath);
                        try {
                        FileWriter writer = new FileWriter(file);
                        writer.write(fileData);
                        writer.close();
                        } catch (IOException e) {
                            Log.e(TAG, "Unable to write DSMCC file " + e.getMessage());
                        }
                        dsmccResponseNotify(id, filePath);
                    } else {
                        RequestState state = requestStateMap.get(id);
                        if (state == null) {
                            if (flag == 1) {
                                state = new RequestState();
                                requestStateMap.put(id, state);
                            } else {
                                Log.e(TAG, "hbbDSMCCFileRequestCallback Ignore this processing and the IDs(" + id + ") that have already been processed.");
                                return;
                            }
                        }

                        Log.d(TAG, "hbbDSMCCFileRequestCallback " + id + " state fileFlag is " + state.fileFlag + " and flag is " + flag + " current length is " + state.fileData.length() + " and current nbytes is " + state.fileNbytes);
                        if (state.fileFlag == (flag - 1)) {
                            state.fileFlag = flag;
                            state.fileData = state.fileData + fileData;
                            state.fileNbytes = state.fileNbytes + length;
                        }
                        if (flag == total) {
                            File file = new File(filePath);
                            try {
                            FileWriter writer = new FileWriter(file);
                            writer.write(state.fileData);
                            writer.close();
                            } catch (IOException e) {
                                Log.e(TAG, "Unable to write DSMCC file " + e.getMessage());
                            }
                            dsmccResponseNotify(id, filePath);
                        }
                    }
                }
            } catch (JSONException e) {
                Log.e(TAG, "Unable to parse DSMCC file request " + e.getMessage());
            }
        }
    }

    private void dsmccRequestHandle() {
        DsmccRequest dsmccRequest = (DsmccRequest)mRequest;
        Log.d(TAG, "DsmccRequest request id : " + dsmccRequest.getRequestId() + " Uri :" + dsmccRequest.getUri());
        try {
            JSONArray args = new JSONArray();
            args.put(dsmccRequest.getRequestId());
            args.put(dsmccRequest.getUri());
            DtvkitGlueClient.getInstance().request("Hbbtv.HBBDsmccRequestFile", args);
        } catch (Exception e) {
            Log.e(TAG, "Hbbtv.HBBDsmccRequestFile = " + e.getMessage());
        }
    }

    private void removeDsmccRequest() {
        Log.d(TAG, "removeDsmccRequest request id : " + mRequest.getRequestId());
        try {
            JSONArray args = new JSONArray();
            args.put(mRequest.getRequestId());
            DtvkitGlueClient.getInstance().request("Hbbtv.HBBDsmccCloseFile", args);
            File file = new File("/data/data/com.droidlogic.dtvkit.inputsource/"+ Integer.toString(mRequest.getRequestId()) +"dsmcc_file.json");
            boolean deleted = false;
            if (file.exists()) {
                 deleted = file.delete();
            }
            requestStateMap.remove(mRequest.getRequestId());
            Log.d(TAG, "removeDsmccRequest request deleted : " + deleted);
            } catch (Exception e) {
            Log.e(TAG, "Hbbtv.HBBDsmccCloseFile = " + e.getMessage());
        }
    }

    private void dsmccResponseNotify(int requestId, String filePath) {
        Log.d(TAG, "dsmccResponseNotify request id : " + requestId + " filePath : " + filePath);
        boolean  result = false;
        DsmccResponse response = null;
        ParcelFileDescriptor dsmccFd = null;
        if (requestId == mRequest.getRequestId()) {
            if (null != filePath) {
                try {
                    File file = new File(filePath);
                    dsmccFd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_WRITE);
                    result = true;
                } catch (Exception e) {
                    Log.e(TAG, "dsmccResponseNotify error = " + e.getMessage());
                }
            } else {
                Log.e(TAG, "dsmccResponseNotify file path is null");
            }

            if (true == result) {
                response = new DsmccResponse(mRequest.getRequestId(), 0,
                    BroadcastInfoResponse.RESPONSE_RESULT_OK, dsmccFd);

            } else {
                response = new DsmccResponse(mRequest.getRequestId(), 0,
                    BroadcastInfoResponse.RESPONSE_RESULT_ERROR, null, null);
                Log.d(TAG, "dsmccResponseNotify error, response ParcelFileDescriptor can't be null, so use other response");
            }
            if (null != mCallback) {
                mCallback.onResponse(response);
            }
        } else {
            Log.d(TAG, "dsmccResponseNotify response id is not matching");
        }
    }

    private static byte[] hexStringToByteArray(String hex, int length) {
        int l = hex.length() / 2;
        if ((length != -1) && (l != length)) {
            Log.e(TAG, "Lengths do not match " + length + " " + l);
            l = Math.min(l, length);
        }
        byte[] data = new byte[l];
        for (int i = 0; i < l; i++) {
            data[i] = (byte) ((Character.digit(hex.charAt(i*2), 16) << 4) + Character.digit(hex.charAt(i*2 + 1), 16));
            //data[i] = (byte) Integer.parseInt(hex.charAt(i*2) + hex.charAt(i*2 + 1));
            //String.format(" %02x", data[i]);
        }
        return data;
    }
}
