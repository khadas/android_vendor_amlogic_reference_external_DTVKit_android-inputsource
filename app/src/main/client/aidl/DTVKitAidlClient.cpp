/*
 * Copyright (C) 2016 The Android Open Source Project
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
 *  @author   JC.yuan@amlogic.com
 *  @version  1.0
 *  @date     2024/7/29
 *  @par function description:
 *  - 1 share memory hwbinder client
 */
#define LOG_TAG "DTVKitAidlClient"
#include <utils/Log.h>
#include <android/binder_manager.h>

#include "DTVKitAidlClient.h"
namespace android {

using ::ndk::ScopedAIBinder_DeathRecipient;
using ::ndk::SpAIBinder;

//use for hbbtv fmq
/*
namespace hardware {
namespace details {
    void __attribute__((weak)) check(bool exp, const char* message) {
        //CHECK(exp) << message;
    }
}
}
*/
static std::shared_ptr<DTVKitAidlClient> mDTVKitAidlClient = nullptr;

Mutex DTVKitAidlClient::mLock;

std::shared_ptr<IDTVKitServer> DTVKitAidlClient::getDTVKitService() {
    //Mutex::Autolock _l(mLock);
    std::shared_ptr<IDTVKitServer> DtvkitService = nullptr;

     const std::string instance = std::string() + IDTVKitServer::descriptor + "/default";;
     if (AServiceManager_isDeclared(instance.c_str())) {
         ::ndk::SpAIBinder binder(AServiceManager_waitForService(instance.c_str()));
         DtvkitService = IDTVKitServer::fromBinder(binder);
         mDeathRecipient = ScopedAIBinder_DeathRecipient(AIBinder_DeathRecipient_new(&DTVKitAidlClient::onBinderDied));
         binder_status_t status =
             mLinkUnlinkToDeath->linkToDeath(DtvkitService->asBinder().get(), mDeathRecipient.get(),
             /*cookie*/0);
         if (status != STATUS_OK) {
             ALOGE("failed to link to dtvkitserver aidl death, status: %d", static_cast<int32_t>(status));
         }
     } else {
         ALOGE("failed to get dtvkitserver %s, hasn't Declared?", instance.c_str());
     }

    return DtvkitService ;
}

DTVKitAidlClient::DTVKitAidlClient(connect_type_t type): mType(type)
{
    mDTVKitServer = getDTVKitService();
    if (mDTVKitServer != nullptr) {
        mDTVKitAidlCallback = ::ndk::SharedRefBase::make<DTVKitAidlCallback>(std::shared_ptr<DTVKitAidlClient>(this));
        ALOGD("mDTVKitAidlCallback = %p", mDTVKitAidlCallback.get());
        if (mDTVKitAidlCallback.get() != nullptr) {
            ::ndk::ScopedAStatus status = mDTVKitServer->setCallback(mDTVKitAidlCallback, static_cast<DTVKitConnectType>(type));
            if (!status.isOk()) {
                ALOGE("Failed to setCallback.");
                return;
            }
        } else {
            ALOGE("mDTVKitAidlCallback is null");
        }
        mDTVKitAidlClient = std::shared_ptr<DTVKitAidlClient>(this);
    } else {
        ALOGE("mDTVKitServer is null");
    }
}

DTVKitAidlClient::~DTVKitAidlClient()
{
    disconnect();
}

sp<DTVKitAidlClient> DTVKitAidlClient::connect(connect_type_t type)
{
    return new DTVKitAidlClient(type);
}

void DTVKitAidlClient::reconnect()
{
    mDTVKitServer = nullptr;
    ALOGI("dtvkit client reconnect");
    //reconnect to server
    mDTVKitServer = getDTVKitService();
    mDTVKitAidlCallback = ::ndk::SharedRefBase::make<DTVKitAidlCallback>(std::shared_ptr<DTVKitAidlClient>(this));
    ::ndk::ScopedAStatus status = mDTVKitServer->setCallback(mDTVKitAidlCallback, static_cast<DTVKitConnectType>(mType));
    if (!status.isOk()) {
        ALOGE("Failed to reconnect setCallback.");
        return;
    }
    if (mListener != NULL) {
        mListener->notifyServerState(1);
    }
}

void DTVKitAidlClient::disconnect()
{
    ALOGD("disconnect");
}

void DTVKitAidlClient::setListener(const std::shared_ptr<DTVKitListener> &listener)
{
    mListener = listener;
}

std::string DTVKitAidlClient::request(const std::string& resource, const std::string& json) {
    std::string result;
    if (mDTVKitServer == nullptr) {
        ALOGE("can't find dtvkit");
        return "";
    }
    ::ndk::ScopedAStatus status = mDTVKitServer->request(resource, json, &result);
    if (!status.isOk()) {
        ALOGE("Failed to request.");
        return result;
    }
    return result;
}

void DTVKitAidlClient::setAfd(int player, int afd) {
    if (mDTVKitServer == nullptr) {
        ALOGE("can't find dtvkit");
        return;
    }
    ::ndk::ScopedAStatus status = mDTVKitServer->setAfd(player, afd);
    if (!status.isOk()) {
        ALOGE("Failed to setAfd.");
    }
}

void DTVKitAidlClient::setSubtitleFlag(int flag) {
    if (mDTVKitServer == nullptr) {
        ALOGE("can't find dtvkit");
        return;
    }
    ::ndk::ScopedAStatus status = mDTVKitServer->setSubtitleFlag(flag);
    if (!status.isOk()) {
        ALOGE("Failed to setSubtitleFlag.");
    }
}

void DTVKitAidlClient::getQueue(MessageQueueSync *fmq) {
    if (mDTVKitServer == nullptr) {
        ALOGE("can't find dtvkit");
        return;
    }
    ::ndk::ScopedAStatus status = mDTVKitServer->getQueue(fmq);

    if (!status.isOk()) {
        ALOGE("Failed to getQueue.");
        return;
    }

    ALOGD("getQueue Success.");
    //return fmq;
}



::ndk::ScopedAStatus DTVKitAidlClient::DTVKitAidlCallback::notifyCallback(const DTVKitHidlParcel& hidlParcel) {
    ALOGD("[%s] notifyCallback msgType = %d", __FUNCTION__, hidlParcel.msgType);
    std::shared_ptr<DTVKitListener> listener;
    {
        Mutex::Autolock _l(mLock);
        listener = DtvKitClient->mListener;
    }

    parcel_t parcel;
    parcel.msgType = hidlParcel.msgType;
    for (int i = 0; i < hidlParcel.bodyInt.size(); i++) {
        parcel.bodyInt.push_back(hidlParcel.bodyInt[i]);
    }

    for (int i = 0; i < hidlParcel.bodyString.size(); i++) {
        parcel.bodyString.push_back(hidlParcel.bodyString[i]);
    }

    parcel.mem.fd = ndk::ScopedFileDescriptor(dup(hidlParcel.mem.fd.get()));
    parcel.mem.size = hidlParcel.mem.size;

    //to subtitleserver subtitle info
    parcel.funname = hidlParcel.funname;
    parcel.is_dvb_subt = hidlParcel.isDvbSubt;
    parcel.pid         = hidlParcel.pid;
    parcel.subt_type   = hidlParcel.subt_type;
    parcel.demux_num   = hidlParcel.demux_num;
    if (parcel.is_dvb_subt) {
        parcel.subt.cpage = hidlParcel.subt.cpage;
        parcel.subt.apage = hidlParcel.subt.apage;
    } else {
        parcel.ttxt.magazine = (uint8_t)hidlParcel.ttxt.magazine;
        parcel.ttxt.page     = (uint8_t)hidlParcel.ttxt.page;
    }
    parcel.event_type = hidlParcel.event_type;

    if (listener != NULL) {
        listener->notify(parcel);
    }
    return ::ndk::ScopedAStatus::ok();
}

binder_status_t DTVKitAidlClient::LinkUnlinkToDeath::linkToDeath(
    AIBinder* binder, AIBinder_DeathRecipient* recipient, void* cookie) {
 return AIBinder_linkToDeath(binder, recipient, cookie);
}

binder_status_t DTVKitAidlClient::LinkUnlinkToDeath::unlinkToDeath(
    AIBinder* binder, AIBinder_DeathRecipient* recipient, void* cookie) {
return AIBinder_unlinkToDeath(binder, recipient, cookie);
}

void DTVKitAidlClient::onBinderDied(void* cookie) {
    int Cookie = static_cast<int>(reinterpret_cast<std::intptr_t>(cookie));;
    ALOGE("%s: cookie:%d", __FUNCTION__, Cookie);
    std::shared_ptr<DTVKitListener> listener = mDTVKitAidlClient->mListener;
    if (listener != NULL) {
      listener->notifyServerState(-1);
    }
    mDTVKitAidlClient -> reconnect();
}
}


