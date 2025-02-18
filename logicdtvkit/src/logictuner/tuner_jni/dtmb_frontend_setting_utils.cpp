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
#define LOG_TAG "dtmb-frontend-setting-utils"

#include "JNI_tuner.h"
#include "include/dtmb_frontend_setting_utils.h"

#define DTMB_FRONTEND_SETTING_CLASS "android/media/tv/tuner/frontend/DtmbFrontendSettings"

jobject dtmb_utils_getDtmbFrontendSettingsObject(JNIEnv *env, dtmb_Frontend_Settings dtmbFrontendSettings) {
    ALOGD("start:%s", __FUNCTION__);

    if (NULL == env) {
        ALOGE("%s : test fail, env is null", __FUNCTION__);
        return NULL;
    }

    long frequency = dtmbFrontendSettings.frequency;
    int modulation = dtmbFrontendSettings.modulation;
    int codeRate = dtmbFrontendSettings.codeRate;
    int transmissionMode = dtmbFrontendSettings.transmissionMode;
    int guardInterval = dtmbFrontendSettings.guardInterval;
    int timeInterleaveMode = dtmbFrontendSettings.timeInterleaveMode;
    int bandwidth = dtmbFrontendSettings.bandwidth;

    jclass dtmbSettingClass = env->FindClass(DTMB_FRONTEND_SETTING_CLASS);
    jobject dtmbSettingObject;

    if (ANDROID_SDK_S < Am_tuner_getAndroidVersion()) {
        jmethodID dtmbSettingInit = env->GetMethodID(dtmbSettingClass, "<init>", "(JIIIIII)V");
        dtmbSettingObject = env->NewObject(dtmbSettingClass, dtmbSettingInit, (jlong) frequency, modulation, codeRate,
                                           transmissionMode, guardInterval, timeInterleaveMode, bandwidth);
    } else {
        jmethodID dtmbSettingInit = env->GetMethodID(dtmbSettingClass, "<init>", "(IIIIIII)V");
        dtmbSettingObject = env->NewObject(dtmbSettingClass, dtmbSettingInit, (jint) frequency, modulation, codeRate,
                                           transmissionMode, guardInterval, timeInterleaveMode, bandwidth);
    }

    if (NULL == dtmbSettingObject) {
        ALOGE("%s : test fail, dtmb frontend setting not create", __FUNCTION__);
    }

    ALOGD("end:%s", __FUNCTION__);
    return dtmbSettingObject;
}
