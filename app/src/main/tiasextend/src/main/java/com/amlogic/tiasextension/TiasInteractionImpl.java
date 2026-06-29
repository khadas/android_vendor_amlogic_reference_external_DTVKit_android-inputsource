/*
 * Copyright (C) 2022 Amlogic, Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.amlogic.tiasextension;

import android.os.IBinder;
import android.os.Bundle;
import android.os.RemoteException;
import android.util.Log;

import com.amlogic.extension.tias.ITiasInteraction;
import com.amlogic.extension.tias.ITiasCallback;

import org.droidlogic.dtvkit.DtvkitGlueClient;

public class TiasInteractionImpl extends ITiasInteraction.Stub implements ITiasInteraction {
    private static final String TAG = TiasInteractionImpl.class.getSimpleName();
    private static final boolean DEBUG = true;
    private ITiasCallback mTiasCallback;
    private CommandDispatcher mTisCommandDispatcher;

    private final DtvkitGlueClient.SignalHandler mSignalHandler = (signal, data) -> {
        Log.i(TAG, "onSendMessageToTias onSignal: " + signal + " : " + data);
        if (null != mTiasCallback) {
            try {
                /*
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
                        mTiasCallback.onSendMessageToTias(signal, data.toString());
                        break;
                    default:
                        break;
                }
                */
                mTiasCallback.onSendMessageToTias(signal, data != null ? data.toString() : null);
            } catch (Exception e) {
                Log.d(TAG, "onSignal error: " + e);
            }
        }
    };

    private final IBinder.DeathRecipient mTiasRecipient = () -> {
        Log.w(TAG, "DeathRecipient triggered, tias callback binder died.");
        mTiasCallback = null;
        DtvkitGlueClient.getInstance().unregisterSignalHandler(mSignalHandler);
    };

    public TiasInteractionImpl() {
        Log.d(TAG,"create TiasInteractionImpl");
    }

    public void setCommandDispatcher(CommandDispatcher tisCommandDispatcher) {
         mTisCommandDispatcher = tisCommandDispatcher;
    }

    @Override
    public void registerCallback(ITiasCallback callback) {
        if (DEBUG) Log.d(TAG, "registerCallback: " + callback);
        if (null != callback) {
            mTiasCallback = callback;
            DtvkitGlueClient.getInstance().registerSignalHandler(mSignalHandler);
            try {
                mTiasCallback.asBinder().linkToDeath(mTiasRecipient, 0);
            } catch (RemoteException e) {
                Log.w(TAG, "mTiasCallback: linkToDeath on already dead Binde : " + e.getMessage());
            }
        } else {
            Log.e(TAG, "registerCallback error callback is null");
        }
    }

    @Override
    public void unregisterCallback() {
        if (DEBUG) Log.d(TAG, "unregisterCallback");
        if (null != mTiasCallback) {
            DtvkitGlueClient.getInstance().unregisterSignalHandler(mSignalHandler);
            mTiasCallback.asBinder().unlinkToDeath(mTiasRecipient, 0);
        }
        mTiasCallback = null;
    }

    @Override
    public void onSendMessageToTis(String messageType, String messageData, Bundle data) {
        if (DEBUG) Log.d(TAG, "onSendMessageToTis: " + messageType + ", " + messageData);
        //TBD: handle TIAS message
    }

    @Override
    public String tisExecuteCommand(String command, String params, Bundle data) {
        if (DEBUG) Log.d(TAG, "tisExecuteCommand: " + command + ", " + params);
        String result = "";
        try {
            if (null != mTisCommandDispatcher) {
                result = mTisCommandDispatcher.handleTiasCommand(command, params, data);
            } else {
                Log.e(TAG, "not register CommandDispatcher");
            }
        } catch (Exception e) {
            Log.d(TAG, "tisExecuteCommand error: " + e);
        }
        return result;
    }

    public String executeTiasCommand(String command, String params, Bundle data) {
        if (DEBUG) Log.d(TAG, "executeTiasCommand: " + command + ", " + params + ", " + data);
        if (mTiasCallback == null) {
            Log.e(TAG, "executeTiasCommand failed: mTiasCallback is null");
            return null;
        }
        try {
            return mTiasCallback.tiasExecuteCommand(command, params, data);
        } catch (Exception e) {
            Log.d(TAG, "executeTiasCommand error: " + e);
            return null;
        }
    }

    public void release() {
        if (DEBUG) Log.d(TAG, "release");
        mTisCommandDispatcher = null;
        if (null != mTiasCallback) {
            mTiasCallback.asBinder().unlinkToDeath(mTiasRecipient, 0);
            DtvkitGlueClient.getInstance().unregisterSignalHandler(mSignalHandler);
        }
        mTiasCallback = null;
        //TBD:need to release other resources if needed
    }

    public interface CommandDispatcher {
        default String handleTiasCommand(String command, String params, Bundle data) {return "";}
    }
}
