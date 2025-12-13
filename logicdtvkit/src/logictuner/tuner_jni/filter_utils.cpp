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
#define LOG_TAG "tuner-jni-filter-utils"

#include "JNI_tuner.h"
#include "include/filter_utils.h"
#include "type_change_utils.h"

struct section_event_fields {
    jfieldID tableId;
    jfieldID version;
    jfieldID sectionNum;
    jfieldID dataLength;
};

struct pes_event_fields {
    jfieldID streamId;
    jfieldID dataLength;
    jfieldID mpuSequenceNumber;
};

struct ts_record_event_fields {
    jfieldID pid;
    jfieldID tsindexmask;
    jfieldID scindexmask;
    jfieldID datalength;
    jfieldID pts;
    jfieldID firstmbinslice;
};

static section_event_fields gSectionEventFields;

static pes_event_fields gPesEventFields;

static ts_record_event_fields gTsRecordEventFields;

static jclass gPesEventClass;

static jclass gTsRecordEventClass;

/*
static jbyteArray getByteArrayData(JNIEnv *env, char *data) {
    ALOGE("Start:%s", __FUNCTION__);
    int dataLength = 0;
    if (NULL == data) {
        ALOGE("input parameter error");
        return NULL;
    }

    dataLength = strlen(data);
    ALOGD("dataLength :%d", dataLength);
    jbyteArray byteArray = env->NewByteArray(dataLength);
    if (NULL == byteArray) {
        ALOGD("%s : fail, allocate byte array error", __FUNCTION__);
        return NULL;
    }
    env->SetByteArrayRegion(byteArray, 0, dataLength, (jbyte*)(data));
    return byteArray;
}
*/
jobject filter_utils_getSectionTsFilterConfiguration(JNIEnv *env, TS_Filter_Configuration tsFilterConfiguration) {
    ALOGE("Start:%s", __FUNCTION__);

    if (NULL == env) {
        ALOGD("%s : fail, env is null", __FUNCTION__);
        return NULL;
    }
    //get section object
    jclass sectionSettingClass = env->FindClass(SECTION_SETTING_CLASS);
    jmethodID sectionSettingClassInit;

    if (ANDROID_SDK_R < Am_tuner_getAndroidVersion()) {
        sectionSettingClassInit = env->GetMethodID(sectionSettingClass, "<init>", "(IZZZI[B[B[B)V");
    } else {
        sectionSettingClassInit = env->GetMethodID(sectionSettingClass, "<init>", "(IZZZ[B[B[B)V");
    }

    jbyteArray filterArray = TypeChangeUtils::getJNIArray(env, tsFilterConfiguration.setting.section_setting.filter, tsFilterConfiguration.setting.section_setting.filter_length);
    jbyteArray maskArray = TypeChangeUtils::getJNIArray(env, tsFilterConfiguration.setting.section_setting.mask, tsFilterConfiguration.setting.section_setting.mask_length);
    jbyteArray modeArray = TypeChangeUtils::getJNIArray(env, tsFilterConfiguration.setting.section_setting.mode, tsFilterConfiguration.setting.section_setting.mode_length);
    if ((NULL == filterArray) || (NULL == maskArray) || (NULL == modeArray)) {
        ALOGD("%s : section setting array allocate error", __FUNCTION__);
        return NULL;
    }

    jobject sectionSettingObject;
    if (ANDROID_SDK_R < Am_tuner_getAndroidVersion()) {
        sectionSettingObject = env->NewObject(sectionSettingClass, sectionSettingClassInit, tsFilterConfiguration.type,
                                                  tsFilterConfiguration.setting.section_setting.crc_enable,
                                                  tsFilterConfiguration.setting.section_setting.is_repeat,
                                                  tsFilterConfiguration.setting.section_setting.is_raw, 0,
                                                  filterArray, maskArray, modeArray);
    } else {
        sectionSettingObject = env->NewObject(sectionSettingClass, sectionSettingClassInit, tsFilterConfiguration.type,
                                                  tsFilterConfiguration.setting.section_setting.crc_enable,
                                                  tsFilterConfiguration.setting.section_setting.is_repeat,
                                                  tsFilterConfiguration.setting.section_setting.is_raw,
                                                  filterArray, maskArray, modeArray);
    }
    //release local ref
    env->DeleteLocalRef(filterArray);
    env->DeleteLocalRef(maskArray);
    env->DeleteLocalRef(modeArray);
    if (NULL == sectionSettingObject) {
        ALOGD("%s : section setting allocate error", __FUNCTION__);
        return NULL;
    }

    //get ts filter configuration object
    jclass tsFilterConfigurationClass = env->FindClass(TS_FILTER_CONFIGURATION_CLASS);
    jmethodID tsFilterConfigurationInit = env->GetMethodID(tsFilterConfigurationClass, "<init>", "(Landroid/media/tv/tuner/filter/Settings;I)V");
    jobject tsFilterConfigurationObject = env->NewObject(tsFilterConfigurationClass, tsFilterConfigurationInit, sectionSettingObject, tsFilterConfiguration.pid);
    env->DeleteLocalRef(sectionSettingObject);

    ALOGE("End:%s, %p", __FUNCTION__, tsFilterConfigurationObject);
    return tsFilterConfigurationObject;
}

bool filter_utils_getSectionEvent(JNIEnv *env, jobject sectionEventObject, Section_Event *pSectionEvent) {
    //ALOGE("Start:%s", __FUNCTION__);

    if ((NULL == env) || (NULL == sectionEventObject) || (NULL == pSectionEvent)) {
        ALOGE("input parameter error");
        return false;
    }
/*
    jclass sectionEventClass = env->FindClass(SECTION_EVENT_CLASS);
    if (JNI_TRUE != env->IsInstanceOf(sectionEventObject, sectionEventClass)) {
        ALOGD("%s : is not SectionEvent, doesn't handle", __FUNCTION__);
        return false;
    }
    //2.get data length
    jfieldID fTableId = env->GetFieldID(sectionEventClass, "mTableId", "I");
    jfieldID fVersion = env->GetFieldID(sectionEventClass, "mVersion", "I");
    jfieldID fSectionNum = env->GetFieldID(sectionEventClass, "mSectionNum", "I");
    jfieldID fDataLength;
    if (ANDROID_SDK_R < Am_tuner_getAndroidVersion()) {
        fDataLength = env->GetFieldID(sectionEventClass, "mDataLength", "J");
    } else {
        fDataLength = env->GetFieldID(sectionEventClass, "mDataLength", "I");
    }
*/
    //pSectionEvent->tableId = env->GetIntField(sectionEventObject, gSectionEventFields.tableId);
    //pSectionEvent->version = env->GetIntField(sectionEventObject, gSectionEventFields.version);
    //pSectionEvent->sectionNum = env->GetIntField(sectionEventObject, gSectionEventFields.sectionNum);
    //pSectionEvent->dataLength = env->GetIntField(sectionEventObject, fDataLength);
    if (ANDROID_SDK_R < Am_tuner_getAndroidVersion()) {
        pSectionEvent->dataLength = (int)env->GetLongField(sectionEventObject, gSectionEventFields.dataLength);
    } else {
        pSectionEvent->dataLength = env->GetIntField(sectionEventObject, gSectionEventFields.dataLength);
    }

    //ALOGE("End:%s", __FUNCTION__);
    return true;
}

jobject filter_utils_getAVTsFilterConfiguration(JNIEnv *env, TS_Filter_Configuration tsFilterConfiguration) {
    ALOGE("Start:%s", __FUNCTION__);

    if (NULL == env) {
        ALOGD("%s : fail, env is null", __FUNCTION__);
        return NULL;
    }
    //get AVSetting object
    jclass avSettingClass = env->FindClass(AV_SETTING_CLASS);
    jmethodID avSettingClassInit;
    jobject avSettingObject;
    if (ANDROID_SDK_R < Am_tuner_getAndroidVersion()) {
        avSettingClassInit = env->GetMethodID(avSettingClass, "<init>", "(IZZIIZ)V");
        avSettingObject = env->NewObject(avSettingClass, avSettingClassInit, tsFilterConfiguration.type,
                                                      tsFilterConfiguration.setting.av_setting.is_audio,
                                                      tsFilterConfiguration.setting.av_setting.is_passthrough,
                                                      tsFilterConfiguration.setting.av_setting.audio_strem_type,
                                                      tsFilterConfiguration.setting.av_setting.video_strem_type,
                                                      tsFilterConfiguration.setting.av_setting.is_use_secure_memory);
    } else {
        avSettingClassInit = env->GetMethodID(avSettingClass, "<init>", "(IZZ)V");
        avSettingObject = env->NewObject(avSettingClass, avSettingClassInit, tsFilterConfiguration.type,
                                                      tsFilterConfiguration.setting.av_setting.is_audio,
                                                      tsFilterConfiguration.setting.av_setting.is_passthrough);
    }

    if (NULL == avSettingObject) {
        ALOGD("%s : av setting allocate error", __FUNCTION__);
        return NULL;
    }

    //get av ts filter configuration object
    jclass tsFilterConfigurationClass = env->FindClass(TS_FILTER_CONFIGURATION_CLASS);
    jmethodID tsFilterConfigurationInit = env->GetMethodID(tsFilterConfigurationClass, "<init>", "(Landroid/media/tv/tuner/filter/Settings;I)V");
    jobject tsFilterConfigurationObject = env->NewObject(tsFilterConfigurationClass, tsFilterConfigurationInit, avSettingObject, tsFilterConfiguration.pid);
    env->DeleteLocalRef(avSettingObject);

    ALOGE("End:%s, %p", __FUNCTION__, tsFilterConfigurationObject);
    return tsFilterConfigurationObject;
}

jobject filter_utils_getTsFilterConfiguration(JNIEnv *env, int pid) {
    ALOGE("Start:%s", __FUNCTION__);

    if (NULL == env) {
        ALOGD("%s : fail, env is null", __FUNCTION__);
        return NULL;
    }

    //get ts filter configuration object
    jclass tsFilterConfigurationClass = env->FindClass(TS_FILTER_CONFIGURATION_CLASS);
    jmethodID tsFilterConfigurationInit = env->GetMethodID(tsFilterConfigurationClass, "<init>", "(Landroid/media/tv/tuner/filter/Settings;I)V");
    jobject tsFilterConfigurationObject = env->NewObject(tsFilterConfigurationClass, tsFilterConfigurationInit, nullptr, pid);

    ALOGE("End:%s, %p, %d", __FUNCTION__, tsFilterConfigurationObject, pid);
    return tsFilterConfigurationObject;
}

void filter_utils_init(JNIEnv *env) {
    jclass sectionEventClass = env->FindClass(SECTION_EVENT_CLASS);
    if (NULL != sectionEventClass) {
        gSectionEventFields.tableId = env->GetFieldID(sectionEventClass, "mTableId", "I");
        gSectionEventFields.version = env->GetFieldID(sectionEventClass, "mVersion", "I");
        gSectionEventFields.sectionNum = env->GetFieldID(sectionEventClass, "mSectionNum", "I");
        if (ANDROID_SDK_R < Am_tuner_getAndroidVersion()) {
            gSectionEventFields.dataLength = env->GetFieldID(sectionEventClass, "mDataLength", "J");
        } else {
            gSectionEventFields.dataLength = env->GetFieldID(sectionEventClass, "mDataLength", "I");
        }
    } else {
        ALOGE("ERROR: Section Event find class error\n");
    }

    jclass pesEventClass = env->FindClass(PES_EVENT_CLASS);

    if (NULL != pesEventClass) {
        gPesEventClass = (jclass) env->NewGlobalRef(pesEventClass);
    }
    env->DeleteLocalRef(pesEventClass);

    jclass tsRecordEventClass = env->FindClass(TS_RECORD_EVENT_CLASS);

    if (NULL != tsRecordEventClass) {
        gTsRecordEventClass = (jclass) env->NewGlobalRef(tsRecordEventClass);
    }
    env->DeleteLocalRef(tsRecordEventClass);

    if (NULL != gPesEventClass) {
        gPesEventFields.streamId = env->GetFieldID(gPesEventClass, "mStreamId", "I");
        gPesEventFields.dataLength = env->GetFieldID(gPesEventClass, "mDataLength", "I");
        gPesEventFields.mpuSequenceNumber = env->GetFieldID(gPesEventClass, "mMpuSequenceNumber", "I");
    } else {
        ALOGE("ERROR: PES Event find class error\n");
    }

    if (NULL != gTsRecordEventClass) {
        gTsRecordEventFields.pid = env->GetFieldID(gTsRecordEventClass, "mPid", "I");
        gTsRecordEventFields.tsindexmask = env->GetFieldID(gTsRecordEventClass, "mTsIndexMask", "I");
        gTsRecordEventFields.scindexmask = env->GetFieldID(gTsRecordEventClass, "mScIndexMask", "I");
        gTsRecordEventFields.datalength = env->GetFieldID(gTsRecordEventClass, "mDataLength", "J");
        gTsRecordEventFields.pts = env->GetFieldID(gTsRecordEventClass, "mPts", "J");
        gTsRecordEventFields.firstmbinslice = env->GetFieldID(gTsRecordEventClass, "mFirstMbInSlice", "I");
    } else {
        ALOGE("ERROR: PES Event find class error\n");
    }
}

jobject filter_utils_getPesTsFilterConfiguration(JNIEnv *env, TS_Filter_Configuration tsFilterConfiguration) {
    ALOGE("Start:%s", __FUNCTION__);

    if (NULL == env) {
        ALOGD("%s : fail, env is null", __FUNCTION__);
        return NULL;
    }
    //get AVSetting object
    jclass pesSettingClass = env->FindClass(PES_SETTING_CLASS);
    jmethodID pesSettingClassInit;
    jobject pesSettingObject;

    pesSettingClassInit = env->GetMethodID(pesSettingClass, "<init>", "(IIZ)V");
    pesSettingObject = env->NewObject(pesSettingClass, pesSettingClassInit, tsFilterConfiguration.type,
                                                  tsFilterConfiguration.setting.pes_setting.stream_id,
                                                  tsFilterConfiguration.setting.pes_setting.is_raw);
    if (NULL == pesSettingObject) {
        ALOGD("%s : pes setting allocate error", __FUNCTION__);
        return NULL;
    }

    //get av ts filter configuration object
    jclass tsFilterConfigurationClass = env->FindClass(TS_FILTER_CONFIGURATION_CLASS);
    jmethodID tsFilterConfigurationInit = env->GetMethodID(tsFilterConfigurationClass, "<init>", "(Landroid/media/tv/tuner/filter/Settings;I)V");
    jobject tsFilterConfigurationObject = env->NewObject(tsFilterConfigurationClass, tsFilterConfigurationInit, pesSettingObject, tsFilterConfiguration.pid);
    env->DeleteLocalRef(pesSettingObject);

    ALOGE("End:%s, %p", __FUNCTION__, tsFilterConfigurationObject);
    return tsFilterConfigurationObject;
}

bool filter_utils_getPesEvent(JNIEnv *env, jobject pesEventObject, Pes_Event *pPesEvent) {
    //ALOGE("Start:%s", __FUNCTION__);

    if ((NULL == env) || (NULL == pesEventObject) || (NULL == pPesEvent)) {
        ALOGE("input parameter error");
        return false;
    }

    if (false == isPesEvent(env, pesEventObject)) {
        return false;
    }
    //2.get data length
    //jfieldID fStreamId = env->GetFieldID(pesEventClass, "mStreamId", "I");
    //jfieldID fDataLength = env->GetFieldID(pesEventClass, "mDataLength", "I");
    //jfieldID fMpuSequenceNumber = env->GetFieldID(pesEventClass, "mMpuSequenceNumber", "I");

    pPesEvent->streamId = env->GetIntField(pesEventObject, gPesEventFields.streamId);
    pPesEvent->dataLength = env->GetIntField(pesEventObject, gPesEventFields.dataLength);
    pPesEvent->mpuSequenceNumber = env->GetIntField(pesEventObject, gPesEventFields.mpuSequenceNumber);

    //ALOGE("End:%s", __FUNCTION__);
    return true;
}

bool isPesEvent(JNIEnv *env, jobject pesEventObject) {
    if ((NULL == env) || (NULL == pesEventObject) || (NULL == gPesEventClass)) {
        ALOGE("input parameter error");
        return false;
    }

    if (JNI_TRUE != env->IsInstanceOf(pesEventObject, gPesEventClass)) {
        ALOGD("%s : is not PesEvent, doesn't handle", __FUNCTION__);
        return false;
    }
    return true;
}

jobject filter_utils_getDvrSetting(JNIEnv *env, Dvr_Setting dvrSettings) {
    ALOGE("Start:%s", __FUNCTION__);

    if (NULL == env) {
        ALOGD("%s : fail, env is null", __FUNCTION__);
        return NULL;
    }
    //get DvrSetting object
    jclass dvrSettingClass = env->FindClass(DVR_SETTING_CLASS);
    jmethodID dvrSettingClassInit;
    jobject dvrSettingObject;

    dvrSettingClassInit = env->GetMethodID(dvrSettingClass, "<init>", "(IJJJI)V");
    dvrSettingObject = env->NewObject(dvrSettingClass, dvrSettingClassInit, dvrSettings.status_mask,
                                                  dvrSettings.low_threshold, dvrSettings.high_threshold,
                                                  dvrSettings.packet_size, dvrSettings.data_format);
    if (NULL == dvrSettingObject) {
        ALOGD("%s : dvr setting allocate error", __FUNCTION__);
        return NULL;
    }

    ALOGE("End:%s, %p", __FUNCTION__, dvrSettingObject);
    return dvrSettingObject;
}
bool isTsRecordEvent(JNIEnv *env, jobject tsRecordEvent) {
    if ((NULL == env) || (NULL == tsRecordEvent) || (NULL == gTsRecordEventClass)) {
        ALOGE("input parameter error");
        return false;
    }

    if (JNI_TRUE != env->IsInstanceOf(tsRecordEvent, gTsRecordEventClass)) {
        ALOGD("%s : is not tsRecordEvent, doesn't handle", __FUNCTION__);
        return false;
    }
    return true;
}

jobject filter_utils_getTsFilterConfiguration(JNIEnv *env, TS_Filter_Configuration tsFilterConfiguration) {
    ALOGE("Start:%s", __FUNCTION__);

    if (NULL == env) {
        ALOGD("%s : fail, env is null", __FUNCTION__);
        return NULL;
    }
    jclass tsFilterConfigurationClass = env->FindClass(TS_FILTER_CONFIGURATION_CLASS);
    jmethodID tsFilterConfigurationInit = env->GetMethodID(tsFilterConfigurationClass, "<init>", "(Landroid/media/tv/tuner/filter/Settings;I)V");
    jobject tsFilterConfigurationObject = env->NewObject(tsFilterConfigurationClass, tsFilterConfigurationInit, NULL, tsFilterConfiguration.pid);

    ALOGE("End:%s, %p", __FUNCTION__, tsFilterConfigurationObject);
    return tsFilterConfigurationObject;
}

jobject filter_utils_getRecordTsFilterConfiguration(JNIEnv *env, TS_Filter_Configuration tsFilterConfiguration) {
    ALOGE("Start:%s", __FUNCTION__);

    if (NULL == env) {
        ALOGD("%s : fail, env is null", __FUNCTION__);
        return NULL;
    }
    //get RecordSetting object
    jclass recordSettingClass = env->FindClass(RECORD_SETTING_CLASS);
    jmethodID recordSettingClassInit;
    jobject recordSettingObject;
    recordSettingClassInit = env->GetMethodID(recordSettingClass, "<init>", "(IIII)V");
    recordSettingObject    = env->NewObject(recordSettingClass, recordSettingClassInit, tsFilterConfiguration.type,
                                                      tsFilterConfiguration.setting.record_setting.tsIndexType,
                                                      tsFilterConfiguration.setting.record_setting.scIndexType,
                                                      tsFilterConfiguration.setting.record_setting.scIndexMask);

    if (NULL == recordSettingObject) {
        ALOGD("%s : av setting allocate error", __FUNCTION__);
        return NULL;
    }

    //get record ts filter configuration object
    jclass tsFilterConfigurationClass = env->FindClass(TS_FILTER_CONFIGURATION_CLASS);
    jmethodID tsFilterConfigurationInit = env->GetMethodID(tsFilterConfigurationClass, "<init>", "(Landroid/media/tv/tuner/filter/Settings;I)V");
    jobject tsFilterConfigurationObject = env->NewObject(tsFilterConfigurationClass, tsFilterConfigurationInit, recordSettingObject, tsFilterConfiguration.pid);
    env->DeleteLocalRef(recordSettingObject);

    ALOGE("End:%s, %p", __FUNCTION__, tsFilterConfigurationObject);
    return tsFilterConfigurationObject;
}

bool filter_utils_getTsRecordEvent(JNIEnv *env, jobject tsRecordEvent, Ts_Record_Event *ptsEvent) {
    ALOGE("Start:%s", __FUNCTION__);

    if ((NULL == env) || (NULL == tsRecordEvent) || (NULL == ptsEvent)) {
        ALOGE("input parameter error");
        return false;
    }

    if (false == isTsRecordEvent(env, tsRecordEvent)) {
        return false;
    }

    ptsEvent->pid = env->GetIntField(tsRecordEvent, gTsRecordEventFields.pid);
    ptsEvent->ts_index_mask = env->GetIntField(tsRecordEvent, gTsRecordEventFields.tsindexmask);
    ptsEvent->sc_index_mask = env->GetIntField(tsRecordEvent, gTsRecordEventFields.scindexmask);
    ptsEvent->data_length = env->GetIntField(tsRecordEvent, gTsRecordEventFields.datalength);
    ptsEvent->pts = env->GetIntField(tsRecordEvent, gTsRecordEventFields.pts);
    ptsEvent->first_mb_in_slice = env->GetIntField(tsRecordEvent, gTsRecordEventFields.firstmbinslice);
    ALOGE("End:%s", __FUNCTION__);
    return true;
}
