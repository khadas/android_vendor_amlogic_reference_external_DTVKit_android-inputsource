package com.droidlogic.broadcastinfo;

import android.media.tv.BroadcastInfoResponse;
import android.media.tv.BroadcastInfoRequest;
import android.media.tv.CommandRequest;
import android.media.tv.CommandResponse;
import android.media.tv.TvTrackInfo;
import android.media.tv.tuner.Tuner;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.View;

import com.amlogic.wrapper.HbbTvManagerWrapper;
import com.amlogic.wrapper.JarWrapperFactory;
import com.droidlogic.broadcastinfo.BroadcastRequestExecutor;
import org.droidlogic.dtvkit.DtvkitGlueClient;
import com.droidlogic.fragment.ParameterManager;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class CommandRequestExecutor extends BroadcastRequestExecutor {
    private static final String TAG = "CommandRequestExecutor";
    private static final int onSignalRequestId = Integer.MAX_VALUE;
    private static final int TRACK_VIDEO_TYPE  = 1;
    private static final int TRACK_AUDIO_TYPE  = 2;
    private static final int TRACK_SUBTITLE_TYPE = 4;
    private static final String signalKey = "onSignal";
    private HbbTvManagerWrapper mHbbTvManager;
    //private static final String glueKey = "requestDataKey";

    public CommandRequestExecutor(BroadcastInfoRequest request) {
        super(request);
    }

    @Override
    void onHandleRequest() {
        //TBD:Requires a specific command parameter
        Log.d(TAG,"onHandleRequest");
        CommandRequest request = (CommandRequest)mRequest;
        String namespace = request.getNamespace();
        String name = request.getName();
        String args = request.getArguments();
        //String command = namespace+"."+name;
        mHbbTvManager = JarWrapperFactory.getInstance().getWrapper(HbbTvManagerWrapper.class);
        Log.d(TAG,"onHandleRequest namespace = " + namespace + ",name = " + name + ",args = " + args + ",requestId = " + mRequest.getRequestId());

        if (namespace == null || namespace.isEmpty() || !namespace.contains("Amlogic") || null == name) {
            Log.d(TAG,"onHandleRequest  do nothing");
            return;
        }

        switch (name) {
            case "ChangedBroadbandTracks":
                notifyBroadbandTrackChange(args, name);
                break;
            case "SelectedBroadbandTracks":
                notifyBroadbandTrackSelected(args, name);
                break;
            case "Hbbtv.HBBGetGetCurCountryCode":
            case "Dvb.getParentalControlAge":
            case "Hbbtv.HBBSendAitData":
            case "Hbbtv.HBBSetHbbtvEnable":
            case "Hbbtv.HBBSetChannelByDsd":
            case "CIPlus.sasConnectRqst":
            case "CIPlus.sasSendMsg":
            case "Player.getSiDescriptors":
                try {
                    JSONArray arguments = new JSONArray(args);
                    JSONObject returnData = DtvkitGlueClient.getInstance().request(name, arguments);
                    commandRequestResponseNotify(BroadcastInfoResponse.RESPONSE_RESULT_OK, returnData.toString(), CommandResponse.RESPONSE_TYPE_JSON);
                }catch(Exception e){
                    Log.e(TAG, "returnData = " + e.getMessage());
                }
                break;
            case "Hbbtv.Application_Start":
                if (!ParameterManager.getCurrentCountryIso3Name().equals("gbr")) {
                    enableHbbtv();
                }
                break;
            case "Hbbtv.Set_Application_Visibility":
                setHbbtvVisibility(args, name);
                break;
            case "Hbbtv.Set_Teletext_App_Enabled":
                setTeletextAppEnabled(args,name);
                break;
            default:
                Log.d(TAG, "this commandRequest not need handle");
                break;
        }
    }

    @Override
    void onRelease() {

    }

    @Override
    public void onSignalHandler(String signal, JSONObject data) {
        Log.d(TAG, "onSignalHandler request Id = " + mRequest.getRequestId());
        if (mRequest.getRequestId() == onSignalRequestId) {
            try {
                switch (signal) {
                     case "hbbNotifyAitUpdated":
                     case "hbbNotifyChannelChange":
                     case "hbbNotifyProgramChange":
                     case "hbbNotifyParentalRatingChange":
                     case "hbbNotifyStreamsChange":
                     case "hbbNotifyPmtUpdated":
                     case "CIPLUS_CA_SAS_CONNECT_CNF":
                     case "CIPLUS_SAS_REPLY_MSG":
                     case "CIPLUS_CA_SYSTEM_ID_UPDATE":
                     case "CIPLUS_CARD_REMOVE":
                     case "CIPLUS_CARD_INSERT":
                        JSONObject responseData = new JSONObject(data.toString());
                        responseData.put(signalKey, signal);
                        CommandResponse commandResponse = new CommandResponse(onSignalRequestId,0,BroadcastInfoResponse.RESPONSE_RESULT_OK,
                        responseData.toString(), CommandResponse.RESPONSE_TYPE_JSON);
                        mCallback.onResponse(commandResponse);
                        break;
                }
            } catch(Exception e) {
                  Log.e(TAG, "onSignal = " + e.getMessage());
            }
        } else {
            Log.d(TAG, "onSignal not request Id = " + mRequest.getRequestId());
        }
    }

    private void notifyBroadbandTrackChange(String args, String name) {
        if (null == args) {
            commandRequestResponseNotify(BroadcastInfoResponse.RESPONSE_RESULT_ERROR, null, name);
            return;
        }

        try {
            JSONArray mediaInfos = new JSONArray(args);
            List<TvTrackInfo> trackInfoList = new ArrayList<>();
            int infoNumber = mediaInfos.length();

            Log.d(TAG, "media info number : " + infoNumber);
            for (int index = 0; index < infoNumber; index++) {
                String mediaInfo = mediaInfos.getString(index);
                if ((null != mediaInfo) && (0 != mediaInfo.length())) {
                    TvTrackInfo track = parseMediaInfoToTrack(mediaInfo);
                    if (null != track) {
                        trackInfoList.add(track);
                    }
                }
            }
            if (null != mCallback) {
                mCallback.notifyTracksChanged(trackInfoList);
                commandRequestResponseNotify(BroadcastInfoResponse.RESPONSE_RESULT_OK, null, name);
            }
            return;
        } catch(Exception e) {
            Log.e(TAG, "notifyBroadbandTrackChange error : " + e.getMessage());
        }
        commandRequestResponseNotify(BroadcastInfoResponse.RESPONSE_RESULT_ERROR, null, name);
    }

    private TvTrackInfo parseMediaInfoToTrack(String mediaInfo) {
        Log.d(TAG, "parseMediaInfoToTrack : " + mediaInfo);
        String[]data = mediaInfo.split(";");

        if ((null == data[0]) || (null == data[1])) {
            return null;
        }

        try {
            TvTrackInfo trackInfo = null;
            TvTrackInfo.Builder trackBuilder = null;
            JSONObject trackJson = new JSONObject(data[0]);
            int trackType = Integer.parseInt(data[1]);
            if ((null == trackJson) || (0 == trackJson.length())) {
                return trackInfo;
            }
            String label = trackJson.getString("label");
            if (TRACK_VIDEO_TYPE == trackType) {
                trackBuilder = new TvTrackInfo.Builder(TvTrackInfo.TYPE_VIDEO, trackJson.getString("id"));
                trackBuilder.setLanguage(trackJson.getString("language"));
                trackBuilder.setEncrypted(trackJson.getBoolean("encrypted"));
                Bundle bundle = new Bundle();
                bundle.putString("label", label.isEmpty() ? "" : label);
                bundle.putBoolean("selected", trackJson.getBoolean("selected") ? true : false);
                bundle.putInt("index", trackJson.getInt("index"));
                bundle.putString("kind", trackJson.getString("kind"));
                bundle.putString("sourceBuffer", trackJson.getString("sourceBuffer"));
                trackBuilder.setExtra(bundle);
                trackInfo = trackBuilder.build();
            } else if (TRACK_AUDIO_TYPE == trackType) {
                trackBuilder = new TvTrackInfo.Builder(TvTrackInfo.TYPE_AUDIO, trackJson.getString("id"));
                trackBuilder.setLanguage(trackJson.getString("language"));
                trackBuilder.setEncrypted(trackJson.getBoolean("encrypted"));
                Bundle bundle = new Bundle();
                bundle.putString("label", label.isEmpty() ? "" : label);
                bundle.putBoolean("selected", trackJson.getBoolean("enabled") ? true : false);
                bundle.putInt("index", trackJson.getInt("index"));
                bundle.putString("kind", trackJson.getString("kind"));
                bundle.putString("sourceBuffer", trackJson.getString("sourceBuffer"));
                bundle.putInt("numChannels", trackJson.getInt("numChannels"));
                trackBuilder.setExtra(bundle);
                trackInfo = trackBuilder.build();
            } else if (TRACK_SUBTITLE_TYPE == trackType) {
                trackBuilder = new TvTrackInfo.Builder(TvTrackInfo.TYPE_SUBTITLE, trackJson.getString("id"));
                trackBuilder.setLanguage(trackJson.getString("language"));
                Bundle bundle = new Bundle();
                bundle.putString("label", label.isEmpty() ? "" : label);
                bundle.putString("mode", trackJson.getString("mode"));
                bundle.putBoolean("selected", trackJson.getString("mode").equals("showing") ? true : false);
                bundle.putString("kind", trackJson.getString("kind"));
                bundle.putBoolean("activeCues", trackJson.getBoolean("activeCues"));
                bundle.putString("cues", trackJson.getString("cues"));
                bundle.putBoolean("isTTML", trackJson.getBoolean("isTTML"));
                bundle.putBoolean("isEmbedded", trackJson.getBoolean("isEmbedded"));
                bundle.putString("inBandMetadataTrackDispatchType", trackJson.getString("inBandMetadataTrackDispatchType"));
                bundle.putString("renderingType", trackJson.getString("renderingType"));
                trackBuilder.setExtra(bundle);
                trackInfo = trackBuilder.build();
            } else {
                Log.d(TAG, "Invalid track type : " + trackType);
            }
            return trackInfo;
        } catch(Exception e) {
            Log.e(TAG, "parseMediaInfoToTrack error : " + e.getMessage());
        }
        return null;
    }

    private void notifyBroadbandTrackSelected(String args, String name) {
        if (null == args) {
            commandRequestResponseNotify(BroadcastInfoResponse.RESPONSE_RESULT_ERROR, null, name);
            return;
        }
        try {
            JSONArray tvTrackInfo = new JSONArray(args);
            if (2 <= tvTrackInfo.length()) {
                int trackType = tvTrackInfo.getInt(0);
                String trackId = tvTrackInfo.getString(1);
                if (null != mCallback) {
                    mCallback.notifyTrackSelected(trackType, trackId);
                    commandRequestResponseNotify(BroadcastInfoResponse.RESPONSE_RESULT_OK, null, name);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "notifyBroadbandTrackSelected error : " + e.getMessage());
        }
        commandRequestResponseNotify(BroadcastInfoResponse.RESPONSE_RESULT_ERROR, null, name);
    }

    private void enableHbbtv() {
        CommandRequest request = (CommandRequest)mRequest;
        String args = request.getArguments();
        String type = request.getArgumentType();
        Log.d(TAG, "enableHbbtv args : " + args+ " type : " + type);
        mHbbTvManager.setHbbTvFeatureEnabled(Boolean.valueOf(args));
        String status = String.valueOf(mHbbTvManager.isHbbTvApplicationRunning());
        commandRequestResponseNotify(BroadcastInfoResponse.RESPONSE_RESULT_OK, status, type);
    }

    private void setHbbtvVisibility(String args, String name) {
        //View view = (View)HbbTvManager.getInstance().getHbbTvView();
        try {
            JSONObject arguments = new JSONObject(args);
            boolean flag = arguments.optBoolean("visibility");
            if (flag) {
                mHbbTvManager.showHbbTvApplication();
            } else {
                mHbbTvManager.hideHbbTvApplication();
            }
        } catch (Exception e) {
            Log.e(TAG, "returnData = " + e.getMessage());
        }
        commandRequestResponseNotify(BroadcastInfoResponse.RESPONSE_RESULT_OK, args, name);
    }

    private void setTeletextAppEnabled(String args, String name) {
        try {
            JSONObject arguments = new JSONObject(args);
            boolean enable = arguments.optBoolean("enable");
            Log.d(TAG," setTeletextAppEnabled enable = " + enable);
            mHbbTvManager.setTeleTextAppEnabled(enable);
        } catch (Exception e) {
            Log.e(TAG, "returnData = " + e.getMessage());
        }
        commandRequestResponseNotify(BroadcastInfoResponse.RESPONSE_RESULT_OK, args, name);
    }

    private void commandRequestResponseNotify(int result, String response, String responseType) {
        Log.d(TAG, "commandRequestResponseNotify requestId id : " + mRequest.getRequestId()
            + " result : " + result + " responseType : " + responseType + " response : " + response);
        CommandResponse commandResponse = new CommandResponse(mRequest.getRequestId(), 0, result, response, responseType);
        if (null != mCallback) {
            mCallback.onResponse(commandResponse);
        }
    }
}
