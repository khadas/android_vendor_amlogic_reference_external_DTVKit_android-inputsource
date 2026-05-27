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

package com.droidlogic.dtvkit.inputsource;

import android.os.Bundle;
import android.util.Log;

import com.amlogic.tiasextension.TiasInteractionImpl;
import org.droidlogic.dtvkit.DtvkitGlueClient;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;




public class TIASHbbTvUISetting implements HbbTvUISetting {
    private TiasInteractionImpl mTiasInteractionImpl;
    private static final String TAG = TIASHbbTvUISetting.class.getSimpleName();

    public TIASHbbTvUISetting () {
        mTiasInteractionImpl = TiasInteractionProvider.getTiasInteractionInstance();
    }
    @Override
    public boolean getHbbTvFeature() {
        return getHbbTvSpecificData("Hbbtv.HBBGetHbbtvFeature");
    }

    @Override
    public void setHbbTvFeature(boolean status) {
        setHbbTvSpecificStatus("Hbbtv.HBBEnableHbbtvFeature",status);
        Bundle data = new Bundle();
        data.putBoolean("status",status);
        sendTisToTiasCommand("EnableHbbtvFeature",data);
    }

    @Override
    public boolean getHbbTvServiceStatusForCurChannel() {
        return getHbbTvSpecificData("Hbbtv.HBBGetHbbtvStatusForCurChannel");
    }

    @Override
    public void setHbbTvServiceStatusForCurChannel(boolean status) {
        setHbbTvSpecificStatus("Hbbtv.HBBSwitchHbbtvStatusForCurChannel",status);
        Bundle data = new Bundle();
        data.putBoolean("status",status);
        sendTisToTiasCommand("SwitchHbbtvStatusForCurChannel",data);
    }

    @Override
    public boolean getHbbTvDistinctiveIdentifierStatus() {
        return getHbbTvSpecificData("Hbbtv.HBBGetDeviceIDStatus");
    }

    @Override
    public void setHbbTvDistinctiveIdentifierStatus(boolean status) {
        setHbbTvSpecificStatus("Hbbtv.HBBEnableDeviceIDStatus",status);
        Bundle data = new Bundle();
        data.putBoolean("status",status);
        sendTisToTiasCommand("EnableDeviceIDStatus",data);
    }

    @Override
    public boolean getHbbtvCookiesStatus() {
        return getHbbTvSpecificData("Hbbtv.HBBGetCookiesStatus");
    }

    @Override
    public void setHbbTvCookiesStatus(boolean status) {
        setHbbTvSpecificStatus("Hbbtv.HBBEnableCookiesStatus",status);
        Bundle data = new Bundle();
        data.putBoolean("status",status);
        sendTisToTiasCommand("EnableCookiesStatus",data);
    }

    @Override
    public boolean getHbbTvTrackingStatus() {
        return getHbbTvSpecificData("Hbbtv.Hbbtv.HBBGetTrackingStatus");
    }

    @Override
    public void setHbbTvTrackingStatus(boolean status) {
        setHbbTvSpecificStatus("Hbbtv.HBBEnableTrackingStatus",status);
        Bundle data = new Bundle();
        data.putBoolean("status",status);
        sendTisToTiasCommand("EnableTrackingStatus",data);
    }

    @Override
    public void clearHbbTvCookies() {
        sendTisToTiasCommand("clearHbbTvCookies",null);
    }

    @Override
    public void clearHbbTvWebviewCache() {
        sendTisToTiasCommand("clearHbbtvWebviewCache",null);
    }

    @Override
    public boolean isHbbTvEnabled() {
        return getHbbTvFeature();
    }

    @Override
    public void setHbbTvEnabled(boolean enabled) {
        setHbbTvFeature(enabled);
    }

    @Override
    public boolean isAvailabilityOfDistinctiveIdentifierEnabled() {
        return getHbbTvDistinctiveIdentifierStatus();
    }

    @Override
    public void setAvailabilityOfDistinctiveIdentifierEnabled(boolean enabled) {
       setHbbTvDistinctiveIdentifierStatus(enabled);
    }

    @Override
    public boolean isCookiesTrackEnabled() {
        return getHbbtvCookiesStatus();
    }

    @Override
    public void setCookiesTrackEnabled(boolean enabled) {
        setHbbTvCookiesStatus(enabled);
    }

    @Override
    public boolean isDNTEnabled() {
        return getHbbTvTrackingStatus();
    }

    @Override
    public void setDNTEnabled(boolean enabled) {
        setHbbTvTrackingStatus(enabled);
    }

    @Override
    public void resetDistinctiveIdentifier() {
        sendTisToTiasCommand("resetDistinctiveIdentifier",null);
    }

    @Override
    public int getHbbTvCookiesPosition() {
        return getIntHbbTvData("Hbbtv.HBBGetCookieSettingsPosition");
    }

    @Override
    public void setHbbTvCookiesPosition(int position) {
        setHbbTvIntStatus("Hbbtv.HBBSetCookieSettingsPosition",position);
        Bundle data = new Bundle();
        data.putInt("position",position);
        sendTisToTiasCommand("SetCookieSettingsPosition",data);
    }

    @Override
    public boolean isHbbTvPersistentStorageEnabled() {
        return getHbbTvSpecificData("Hbbtv.HBBGetPersistentStorageStatus");
    }

    @Override
    public void setHbbTvPersistentStorageEnabled(boolean enabled) {
        setHbbTvSpecificStatus("Hbbtv.HBBEnablePersistentStorageStatus",enabled);
        Bundle data = new Bundle();
        data.putBoolean("status",enabled);
        sendTisToTiasCommand("EnablePersistentStorageStatus",data);
    }

    @Override
    public boolean isHbbTvBlockingTrackingWebsitesEnabled() {
        return getHbbTvSpecificData("Hbbtv.HBBGetBlockingTrackingWebsitesStatus");
    }

    @Override
    public void setHbbTvBlockingTrackingWebsitesEnabled(boolean enabled) {
        setHbbTvSpecificStatus("Hbbtv.HBBEnableBlockingTrackingWebsitesStatus",enabled);
        Bundle data = new Bundle();
        data.putBoolean("status",enabled);
        sendTisToTiasCommand("EnableBlockingTrackingWebsitesStatus",data);
    }
    private void sendTisToTiasCommand(String command,Bundle data) {
        sendTisToTiasCommand(command,null,data);
    }
    private void sendTisToTiasCommand(String command, String params,Bundle data) {
        mTiasInteractionImpl.executeTiasCommand(command, params, data);
        Log.d(TAG, "sendTisToTiasCommand done command=" + command);
    }

    private void setHbbTvSpecificStatus(String resource, boolean status) {
        Log.i(TAG,"setHbbTvSpecificStatus start");
        try {
            JSONArray args = new JSONArray();
            args.put(status);
            DtvkitGlueClient.getInstance().request(resource, args);
        } catch (Exception e) {
            Log.e(TAG, "setHbbTvSpecificStatus = " + e.getMessage());
        }
        Log.i(TAG,"setHbbTvSpecificStatus end");
        return;
    }

    private void setHbbTvIntStatus(String resource, int status) {
        Log.i(TAG,"setHbbTvSpecificStatus start");
        try {
            JSONArray args = new JSONArray();
            args.put(status);
            DtvkitGlueClient.getInstance().request(resource, args);
        } catch (Exception e) {
            Log.e(TAG, "setHbbTvSpecificStatus = " + e.getMessage());
        }
        Log.i(TAG,"setHbbTvSpecificStatus end");
        return;
    }

    private boolean getHbbTvSpecificData(String resource) {
        Log.i(TAG,"getHbbTvSpecificData start");
        boolean result = false;
        try {
            JSONArray args = new JSONArray();
            result = DtvkitGlueClient.getInstance().request(resource, args).getBoolean("data");
            Log.d(TAG,"getHbbTvSpecificData result = " + result );
        } catch (Exception e) {
            Log.e(TAG, "getHbbTvSpecificData = " + e.getMessage());
        }
        Log.i(TAG,"getHbbTvSpecificData end");
        return result;
    }

    private int getIntHbbTvData(String resource) {
        Log.i(TAG,"getHbbTvSpecificData start");
        int result = 0;
        try {
            JSONArray args = new JSONArray();
            result = DtvkitGlueClient.getInstance().request(resource, args).getInt("data");
            Log.d(TAG,"getHbbTvSpecificData result = " + result );
        } catch (Exception e) {
            Log.e(TAG, "getHbbTvSpecificData = " + e.getMessage());
        }
        Log.i(TAG,"getHbbTvSpecificData end");
        return result;
    }
}

