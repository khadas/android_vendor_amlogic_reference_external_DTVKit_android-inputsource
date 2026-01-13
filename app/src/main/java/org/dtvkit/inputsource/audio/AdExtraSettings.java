/*
 * Copyright (c) 2020 Amlogic, Inc. All rights reserved.
 *
 * This source code is subject to the terms and conditions defined in the
 * file 'LICENSE' which is part of this source code package.
 *
 * Description:
 */

package org.dtvkit.inputsource.audio;

import android.content.Context;
import android.media.AudioManager;

import androidx.annotation.NonNull;

import com.droidlogic.app.DataProviderManager;
import com.droidlogic.dtvkit.inputsource.DataManager;

import org.droidlogic.dtvkit.DtvkitGlueClient;
import org.json.JSONArray;

public class AdExtraSettings {
    private static AdExtraSettings mInstance;
    private static final String KEY_AD_SPEAKER_STATE = "AD_SPEAKER";
    private static final String KEY_AD_HEADPHONE_STATE = "AD_HEADPHONE";
    private static final String KEY_AD_FADE_PAN_STATE = "AD_FADE_PAN";
    private AudioManager audioManager = null;

    public static AdExtraSettings getInstance() {
        if (mInstance == null)
            mInstance = new AdExtraSettings();
        return mInstance;
    }

    public void startInit(@NonNull Context context) {
        int adVol = DataProviderManager.getIntValue(context, DataManager.TV_KEY_AD_VOLUME, 100);
        int adMixLevel = DataProviderManager.getIntValue(context, DataManager.TV_KEY_AD_MIX, 50);
        boolean adSpeakerState = DataProviderManager.getBooleanValue(context, KEY_AD_SPEAKER_STATE, true);
        boolean adHpState = DataProviderManager.getBooleanValue(context, KEY_AD_HEADPHONE_STATE, true);
        boolean fadePan = DataProviderManager.getBooleanValue(context, KEY_AD_FADE_PAN_STATE, true);

        audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        setAdVolume(context, adVol);
        setAdMixLevel(context, adMixLevel);
        setAdSpeakerState(context, adSpeakerState);
        setAdHpState(context, adHpState);
        setAdFadePanState(context, fadePan);
    }

    private void updateAudioParameter(@NonNull String parameter, int value) {
        if (audioManager != null) {
            audioManager.setParameters(parameter + "=" + value);
        }
    }

    public void setAdVolume(@NonNull Context context, int value) {
        DataProviderManager.putIntValue(context, DataManager.TV_KEY_AD_VOLUME, value);
        updateAudioParameter("hal_param_dtv_ad_volume", value);
    }

    public int getAdVolume(@NonNull Context context) {
        return DataProviderManager.getIntValue(context, DataManager.TV_KEY_AD_VOLUME, 100);
    }

    public void setAdMixLevel(@NonNull Context context, int mixLevel) {
        DataProviderManager.putIntValue(context, DataManager.TV_KEY_AD_MIX, mixLevel);
        try {
            JSONArray args = new JSONArray();
            args.put(0);
            args.put(mixLevel);
            DtvkitGlueClient.getInstance().request("Player.setADMixLevel", args);
        } catch (Exception e) {}
    }

    public boolean getAdSpeakerState(@NonNull Context context) {
        return DataProviderManager.getBooleanValue(context, KEY_AD_SPEAKER_STATE, true);
    }

    public void setAdSpeakerState(@NonNull Context context, boolean state) {
        DataProviderManager.putBooleanValue(context, KEY_AD_SPEAKER_STATE, state);
        updateAudioParameter("hal_param_dtv_speaker_ad_on", state ? 1:0);
    }

    public boolean getAdHpState(@NonNull Context context) {
        return DataProviderManager.getBooleanValue(context, KEY_AD_HEADPHONE_STATE, true);
    }

    public void setAdHpState(@NonNull Context context, boolean state) {
        DataProviderManager.putBooleanValue(context, KEY_AD_HEADPHONE_STATE, state);
        updateAudioParameter("hal_param_dtv_headphone_ad_on", state ? 1:0);
    }

    public boolean getAdFadePanState(@NonNull Context context) {
        return DataProviderManager.getBooleanValue(context, KEY_AD_FADE_PAN_STATE, true);
    }

    public void setAdFadePanState(@NonNull Context context, boolean state) {
        DataProviderManager.putBooleanValue(context, KEY_AD_FADE_PAN_STATE, state);
        updateAudioParameter("hal_param_dtv_fade_and_pan_on", state ? 1:0);
    }
}
