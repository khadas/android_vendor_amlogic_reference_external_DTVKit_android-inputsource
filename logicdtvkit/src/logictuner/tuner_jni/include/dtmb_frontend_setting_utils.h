/*
 * Copyright (C) 2010 The Android Open Source Project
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

#ifndef _DTMB_FRONTEND_SETTING_UTILS_
#define _DTMB_FRONTEND_SETTING_UTILS_
#include <jni.h>
#include <utils/Log.h>
#include <utils/RefBase.h>
#include <assert.h>
#include <string>

using namespace android;
using ::android::sp;
using ::android::RefBase;

enum DTMB_GUARD_INTERVAL {
    DTMB_GUARD_INTERVAL_UNDEFINED         = 0,
    DTMB_GUARD_INTERVAL_AUTO              = 1 << 0,
    DTMB_GUARD_INTERVAL_PN_420_VARIOUS    = 1 << 1,
    DTMB_GUARD_INTERVAL_PN_595_CONST      = 1 << 2,
    DTMB_GUARD_INTERVAL_PN_945_VARIOUS    = 1 << 3,
    DTMB_GUARD_INTERVAL_PN_420_CONST      = 1 << 4,
    DTMB_GUARD_INTERVAL_PN_945_CONST      = 1 << 5,
    DTMB_GUARD_GUARD_INTERVAL_PN_RESERVED = 1 << 6,
};

enum DTMB_MODULATION {
    DTMB_MODULATION_CONSTELLATION_UNDEFINED = 0,
    DTMB_MODULATION_CONSTELLATION_AUTO      = 1 << 0,
    DTMB_MODULATION_CONSTELLATION_4QAM      = 1 << 1,
    DTMB_MODULATION_CONSTELLATION_4QAM_NR   = 1 << 2,
    DTMB_MODULATION_CONSTELLATION_16QAM     = 1 << 3,
    DTMB_MODULATION_CONSTELLATION_32QAM     = 1 << 4,
    DTMB_MODULATION_CONSTELLATION_64QAM     = 1 << 5,
};

enum DTMB_BANDWIDTH {
    DTMB_BANDWIDTH_UNDEFINED = 0,
    DTMB_BANDWIDTH_AUTO = 1 << 0,
    DTMB_BANDWIDTH_6M = 1 << 1,
    DTMB_BANDWIDTH_8M = 1 << 2,
};

enum DTMB_CODE_RATE {
    DTMB_CODERATE_UNDEFINED = 0,
    DTMB_CODERATE_AUTO      = 1,
    DTMB_CODERATE_2_5       = 2,
    DTMB_CODERATE_3_5       = 4,
    DTMB_CODERATE_4_5       = 8,
};

enum DTMB_TRANSMISSION_MODE {
    DTMB_TRANSMISSION_MODE_UNDEFINED = 0,
    DTMB_TRANSMISSION_MODE_AUTO      = 1 << 0,
    DTMB_TRANSMISSION_MODE_C1        = 1 << 1,
    DTMB_TRANSMISSION_MODE_C3780     = 1 << 2,
};

enum DTMB_TIME_INTERLEAVE_MODE {
    DTMB_TIME_INTERLEAVE_MODE_UNDEFINED     = 0,
    DTMB_TIME_INTERLEAVE_MODE_AUTO          = 1,
    DTMB_TIME_INTERLEAVE_MODE_TIMER_INT_240 = 2,
    DTMB_TIME_INTERLEAVE_MODE_TIMER_INT_720 = 4,
};

typedef struct
{
    long frequency;
    int modulation;
    int codeRate;
    int transmissionMode;
    int guardInterval;
    int timeInterleaveMode;
    int bandwidth;
} dtmb_Frontend_Settings;

/**
 * get DTMB frontend settings jobject
 *
 * @param DTMB_Frontend_Settings java class DTMBFrontendSettings map structure DTMB_Frontend_Settings.
 * @return DTMB frontend settings jobject or null.
 */

jobject dtmb_utils_getDtmbFrontendSettingsObject(JNIEnv *env, dtmb_Frontend_Settings dtmbFrontendSettings);

#endif/*_DTMB_FRONTEND_SETTING_UTILS_*/

