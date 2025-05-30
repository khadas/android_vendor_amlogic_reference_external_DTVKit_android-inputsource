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
 *  - 1 dtvkit hidl client
 */

#ifndef _DTVKIT_AIDL_CLIENT_H_
#define _DTVKIT_AIDL_CLIENT_H_
//#include <android/binder_auto_utils.h>
//#include <android/binder_manager.h>
//#include <android/binder_process.h>
//#include <android/binder_status.h>
//#include <android/binder_parcel.h>

#include <assert.h>
#include <utils/RefBase.h>
#include <utils/Mutex.h>
#include <fmq/AidlMessageQueue.h>
#include <fmq/EventFlag.h>

//#include <vendor/amlogic/hardware/dtvkitserver/1.0/IDTVKitServer.h>
#include "aidl/vendor/amlogic/hardware/dtvkitserver/IDTVKitServer.h"
#include "aidl/vendor/amlogic/hardware/dtvkitserver/BnDTVKitServerCallback.h"
#include <aidl/android/hardware/common/Ashmem.h>

namespace android {
using ::aidl::android::hardware::common::Ashmem;
using ::aidl::vendor::amlogic::hardware::dtvkitserver::IDTVKitServer;
using ::aidl::vendor::amlogic::hardware::dtvkitserver::BnDTVKitServerCallback;
using ::aidl::vendor::amlogic::hardware::dtvkitserver::DTVKitHidlParcel;
using ::aidl::vendor::amlogic::hardware::dtvkitserver::DTVKitConnectType;

using ::android::sp;

using ::aidl::android::hardware::common::fmq::MQDescriptor;
using ::aidl::android::hardware::common::fmq::SynchronizedReadWrite;
using ::android::AidlMessageQueue;
using ::android::hardware::EventFlag;

using MessageQueueSync = MQDescriptor<int8_t, SynchronizedReadWrite>;


//typedef MessageQueue<uint8_t, kSynchronizedReadWrite> MessageQueueSync;
#define ASSERT(condition)     assert(condition);

enum EventFlagBits : uint32_t {
    kFmqNotEmpty = 1 << 0,
    kFmqNotFull = 1 << 1,
};


typedef struct s_dvb_subt_info
{
   int cpage;
   int apage;
} dvb_subtitle_info_t;

typedef struct s_teletext_subt
{
   int magazine;
   int page;
} teletext_info_t;

typedef struct parcel_s {
    int msgType;
    std::vector<int> bodyInt;
    std::vector<std::string> bodyString;
    Ashmem mem;

    //to subtitleserver subtitle info
    int funname;
    int is_dvb_subt;
    int pid;
    int subt_type;//1:dvb; 2: teletext; 3:scte27
    int demux_num;
    dvb_subtitle_info_t subt;
    teletext_info_t ttxt;
    int event_type; // teletext event type;
} parcel_t;

class DTVKitListener : virtual public RefBase {
public:
    virtual void notify(const parcel_t &parcel) = 0;
    virtual void notifyServerState(int diedOrReconnected) = 0;
};

class DTVKitAidlClient : virtual public RefBase {
public:
    typedef enum {
        CONNECT_TYPE_HAL            = 0,
        CONNECT_TYPE_EXTEND         = 1
    } connect_type_t;

    static sp<DTVKitAidlClient> connect(connect_type_t type);
    DTVKitAidlClient(connect_type_t type);
    ~DTVKitAidlClient();

    void reconnect();
    void disconnect();
    void setListener(const std::shared_ptr<DTVKitListener> &listener);
    std::string request(const std::string& resource, const std::string& json);
    void setAfd(int player, int afd);
    void setSubtitleFlag(int flag);
    void getQueue( MessageQueueSync *fmq);

private:
    class DTVKitAidlCallback : public BnDTVKitServerCallback {
    public:
        DTVKitAidlCallback(std::shared_ptr<DTVKitAidlClient> client): DtvKitClient(client) {};
        ::ndk::ScopedAStatus notifyCallback(const DTVKitHidlParcel& parcel) override;
    private:
        std::shared_ptr<DTVKitAidlClient> DtvKitClient;
    };

    class LinkUnlinkToDeath   {
    public:
        binder_status_t linkToDeath(AIBinder* binder, AIBinder_DeathRecipient* recipient,
            void* cookie);
        binder_status_t unlinkToDeath(AIBinder* binder, AIBinder_DeathRecipient* recipient,
            void* cookie);
    };

    std::unique_ptr<LinkUnlinkToDeath> mLinkUnlinkToDeath;
    ndk::ScopedAIBinder_DeathRecipient mDeathRecipient;

    static void onBinderDied(void* cookie);

    std::shared_ptr<IDTVKitServer> getDTVKitService();
    connect_type_t mType;

    static Mutex mLock;
    std::shared_ptr<DTVKitListener> mListener;
    std::shared_ptr<IDTVKitServer> mDTVKitServer;
    std::shared_ptr<DTVKitAidlCallback> mDTVKitAidlCallback = nullptr;
};
}

#endif

