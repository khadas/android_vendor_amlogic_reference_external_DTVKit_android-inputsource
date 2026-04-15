LOCAL_PATH:= $(call my-dir)
$(info "PRODUCT_SUPPORT_HBBTV_204")
$(info "hbbtv_204_standalone")
ifneq ($(PRODUCT_SUPPORT_TIAF), true)
    include $(CLEAR_VARS)
    LOCAL_MODULE := libstandalonewebview_droidlogic
    LOCAL_MODULE_CLASS := SHARED_LIBRARIES
    LOCAL_MODULE_SUFFIX := .so
    LOCAL_LICENSE_KINDS := SPDX-license-identifier-Apache-2.0
    LOCAL_SRC_FILES_32 := lib204standalone/armeabi-v7a/libstandalonewebview_droidlogic.so
    LOCAL_LICENSE_CONDITIONS := notice
    LOCAL_SDK_VERSION := current
    LOCAL_MODULE_TAGS := optional
    LOCAL_SYSTEM_EXT_MODULE := true
    LOCAL_MULTILIB := 32
    LOCAL_CHECK_ELF_FILES := false
    include $(BUILD_PREBUILT)
endif
ifeq (,$(wildcard $(LOCAL_PATH)/./src/main))

include $(CLEAR_VARS)
LOCAL_MODULE_CLASS := JAVA_LIBRARIES
LOCAL_MODULE := com.amlogic.wrapper
LOCAL_LICENSE_KINDS := SPDX-license-identifier-Apache-2.0
LOCAL_LICENSE_CONDITIONS := notice
LOCAL_SDK_VERSION := current
LOCAL_SRC_FILES := lib204standalone/com.amlogic.wrapper.jar
LOCAL_UNINSTALLABLE_MODULE := true
include $(BUILD_PREBUILT)

ifneq ($(PRODUCT_SUPPORT_TIAF), true)
    include $(CLEAR_VARS)
    LOCAL_MODULE_CLASS := ETC
    LOCAL_MODULE := com.amlogic.hbbtvclient
    LOCAL_MODULE_SUFFIX := .jar
    LOCAL_LICENSE_KINDS := SPDX-license-identifier-Apache-2.0
    LOCAL_LICENSE_CONDITIONS := notice
    LOCAL_SDK_VERSION := current
    LOCAL_SRC_FILES := lib204standalone/com.amlogic.hbbtvclient.jar
    LOCAL_VENDOR_MODULE := true
    LOCAL_MODULE_PATH := $(TARGET_OUT_VENDOR)/framework
    include $(BUILD_PREBUILT)

    include $(CLEAR_VARS)
    LOCAL_MODULE_CLASS := ETC
    LOCAL_MODULE := org.orbtv.orblibrary
    LOCAL_MODULE_SUFFIX := .jar
    LOCAL_LICENSE_KINDS := SPDX-license-identifier-Apache-2.0
    LOCAL_LICENSE_CONDITIONS := notice
    LOCAL_SDK_VERSION := current
    LOCAL_SRC_FILES := lib204standalone/org.orbtv.orblibrary.jar
    LOCAL_VENDOR_MODULE := true
    LOCAL_MODULE_PATH := $(TARGET_OUT_VENDOR)/framework
    include $(BUILD_PREBUILT)

    include $(CLEAR_VARS)
    LOCAL_MODULE_CLASS := ETC
    LOCAL_MODULE := org.orbtv.dvbiclient
    LOCAL_MODULE_SUFFIX := .jar
    LOCAL_LICENSE_KINDS := SPDX-license-identifier-Apache-2.0
    LOCAL_LICENSE_CONDITIONS := notice
    LOCAL_SDK_VERSION := current
    LOCAL_SRC_FILES := lib204standalone/org.orbtv.dvbiclient.jar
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
    LOCAL_SRC_FILES_32 := lib204standalone/armeabi-v7a/liborg.orbtv.orblibrary.native.so
    LOCAL_SRC_FILES_64 := lib204standalone/arm64-v8a/liborg.orbtv.orblibrary.native.so
    LOCAL_MODULE_SUFFIX := .so
    LOCAL_VENDOR_MODULE := true
    #LOCAL_SHARED_LIBRARIES :=liblog libcutils libbase libutils
    LOCAL_CHECK_ELF_FILES := false
    include $(BUILD_PREBUILT)

    include $(CLEAR_VARS)
    LOCAL_MODULE_CLASS := SHARED_LIBRARIES
    LOCAL_MODULE := libopapp_security_jni
    LOCAL_LICENSE_KINDS := SPDX-license-identifier-Apache-2.0
    LOCAL_LICENSE_CONDITIONS := notice
    LOCAL_MULTILIB := both
    LOCAL_SDK_VERSION := current
    LOCAL_SRC_FILES_32 := lib204standalone/armeabi-v7a/libopapp_security_jni.so
    LOCAL_SRC_FILES_64 := lib204standalone/arm64-v8a/libopapp_security_jni.so
    LOCAL_MODULE_SUFFIX := .so
    LOCAL_VENDOR_MODULE := true
    LOCAL_CHECK_ELF_FILES := false
    include $(BUILD_PREBUILT)

    include $(CLEAR_VARS)
    LOCAL_MODULE_CLASS := SHARED_LIBRARIES
    LOCAL_MODULE := liborblib_security_jni
    LOCAL_LICENSE_KINDS := SPDX-license-identifier-Apache-2.0
    LOCAL_LICENSE_CONDITIONS := notice
    LOCAL_MULTILIB := both
    LOCAL_SDK_VERSION := current
    LOCAL_SRC_FILES_32 := lib204standalone/armeabi-v7a/liborblib_security_jni.so
    LOCAL_SRC_FILES_64 := lib204standalone/arm64-v8a/liborblib_security_jni.so
    LOCAL_MODULE_SUFFIX := .so
    LOCAL_VENDOR_MODULE := true
    LOCAL_CHECK_ELF_FILES := false
    include $(BUILD_PREBUILT)

    include $(CLEAR_VARS)
    LOCAL_MODULE_CLASS := ETC
    LOCAL_MODULE := com.amlogic.hbbtv.opapp
    LOCAL_MODULE_SUFFIX := .jar
    LOCAL_LICENSE_KINDS := SPDX-license-identifier-Apache-2.0
    LOCAL_LICENSE_CONDITIONS := notice
    LOCAL_SDK_VERSION := current
    LOCAL_SRC_FILES := lib204standalone/com.amlogic.hbbtv.opapp.jar
    LOCAL_VENDOR_MODULE := true
    LOCAL_MODULE_PATH := $(TARGET_OUT_VENDOR)/framework
    include $(BUILD_PREBUILT)
endif
else

ORB_VENDOR := true
ORB_HBBTV_VERSION ?= 204
ifeq ($(shell test $(PLATFORM_SDK_VERSION) -gt 30 && echo OK),OK)
USE_JSONCPP_ORB = 0
endif

include $(CLEAR_VARS)
include $(LOCAL_PATH)/orb/android/orblibrary/src/main/Android.mk \
    $(LOCAL_PATH)/orb/android/orbpolyfill/src/main/Android.mk \
    $(LOCAL_PATH)/DVBI-main/src/main/Android.mk \
    $(LOCAL_PATH)/opapp/Android.mk \
    $(LOCAL_PATH)/src/main/Android.mk \
    $(LOCAL_PATH)/wrapper/Android.mk
endif
