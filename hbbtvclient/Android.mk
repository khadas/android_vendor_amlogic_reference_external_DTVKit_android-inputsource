LOCAL_PATH:= $(call my-dir)

ifeq (1, $(strip $(shell expr $(PLATFORM_SDK_VERSION) \< 36)))

ifeq ($(PRODUCT_SUPPORT_HBBTV_204), false)
$(info "PRODUCT_SUPPORT_HBBTV_203")

# release opapp jar
include $(CLEAR_VARS)
LOCAL_MODULE_CLASS := JAVA_LIBRARIES
LOCAL_MODULE := com.amlogic.hbbtv.opapp
LOCAL_LICENSE_KINDS := SPDX-license-identifier-Apache-2.0
LOCAL_LICENSE_CONDITIONS := notice
LOCAL_SDK_VERSION := current
LOCAL_SRC_FILES := libs/com.amlogic.hbbtv.opapp.jar
LOCAL_UNINSTALLABLE_MODULE := true
include $(BUILD_PREBUILT)

ifeq (,$(wildcard $(LOCAL_PATH)/./src/main))

include $(CLEAR_VARS)
LOCAL_MODULE_CLASS := ETC
LOCAL_MODULE := com.amlogic.hbbtvclient
LOCAL_MODULE_SUFFIX := .jar
LOCAL_LICENSE_KINDS := SPDX-license-identifier-Apache-2.0
LOCAL_LICENSE_CONDITIONS := notice
LOCAL_SDK_VERSION := current
LOCAL_SRC_FILES := libs/com.amlogic.hbbtvclient.jar
LOCAL_VENDOR_MODULE := true
LOCAL_MODULE_PATH := $(TARGET_OUT_VENDOR)/framework
include $(BUILD_PREBUILT)

include $(CLEAR_VARS)
LOCAL_MODULE_CLASS := JAVA_LIBRARIES
LOCAL_MODULE := com.amlogic.wrapper
LOCAL_LICENSE_KINDS := SPDX-license-identifier-Apache-2.0
LOCAL_LICENSE_CONDITIONS := notice
LOCAL_SDK_VERSION := current
LOCAL_SRC_FILES := libs/com.amlogic.wrapper.jar
LOCAL_UNINSTALLABLE_MODULE := true
include $(BUILD_PREBUILT)

include $(CLEAR_VARS)
LOCAL_MODULE_CLASS := ETC
LOCAL_MODULE := org.orbtv.orblibrary
LOCAL_LICENSE_KINDS := SPDX-license-identifier-Apache-2.0
LOCAL_MODULE_SUFFIX := .jar
LOCAL_LICENSE_CONDITIONS := notice
LOCAL_SDK_VERSION := current
LOCAL_SRC_FILES := libs/org.orbtv.orblibrary.jar
LOCAL_VENDOR_MODULE := true
LOCAL_MODULE_PATH := $(TARGET_OUT_VENDOR)/framework
include $(BUILD_PREBUILT)

include $(CLEAR_VARS)
LOCAL_MODULE_CLASS := SHARED_LIBRARIES
LOCAL_MODULE := liborg.orbtv.orblibrary.native
LOCAL_LICENSE_KINDS := SPDX-license-identifier-Apache-2.0
LOCAL_LICENSE_CONDITIONS := notice
LOCAL_MULTILIB := both
LOCAL_SDK_VERSION := current
LOCAL_SRC_FILES_32 := libs/armeabi-v7a/liborg.orbtv.orblibrary.native.so
LOCAL_SRC_FILES_64 := libs/arm64-v8a/liborg.orbtv.orblibrary.native.so
LOCAL_MODULE_SUFFIX := .so
LOCAL_VENDOR_MODULE := true
#LOCAL_SHARED_LIBRARIES :=liblog libcutils libbase libutils
LOCAL_CHECK_ELF_FILES := false
include $(BUILD_PREBUILT)

else

ORB_VENDOR := true
ORB_HBBTV_VERSION ?= 203
ifeq ($(shell test $(PLATFORM_SDK_VERSION) -gt 30 && echo OK),OK)
USE_JSONCPP_ORB = 0
endif

include $(CLEAR_VARS)

include $(LOCAL_PATH)/orb/android/orblibrary/src/main/Android.mk \
    $(LOCAL_PATH)/orb/android/orbpolyfill/src/main/Android.mk \
    $(LOCAL_PATH)/src/main/Android.mk \
    $(LOCAL_PATH)/wrapper/Android.mk

endif

else
$(info "USE_STANDALONE_WEBVIEW=$(USE_STANDALONE_WEBVIEW)")
ifeq ($(USE_STANDALONE_WEBVIEW), true)
include $(LOCAL_PATH)/hbbtv_204_standalone.mk
else
include $(LOCAL_PATH)/hbbtv_204.mk
endif

endif

endif
