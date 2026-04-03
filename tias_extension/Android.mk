LOCAL_PATH := $(call my-dir)
include $(CLEAR_VARS)

$(info "Building com.amlogic.extension.tias AIDL interface")

LOCAL_MODULE := com.amlogic.extension.tias

LOCAL_SRC_FILES := \
    src/main/aidl/com/amlogic/extension/tias/ITiasCallback.aidl \
    src/main/aidl/com/amlogic/extension/tias/ITiasInteraction.aidl

LOCAL_AIDL_INCLUDES := $(LOCAL_PATH)/src/main/aidl

LOCAL_UNINSTALLABLE_MODULE := true

LOCAL_LICENSE_KINDS := SPDX-license-identifier-Apache-2.0
LOCAL_LICENSE_CONDITIONS := notice
LOCAL_VENDOR_MODULE := true

include $(BUILD_STATIC_JAVA_LIBRARY)

