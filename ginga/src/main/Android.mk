LOCAL_PATH := $(call my-dir)

include $(CLEAR_VARS)
LOCAL_MODULE := dtvkit.ginga.module
LOCAL_LICENSE_KINDS := SPDX-license-identifier-Apache-2.0
LOCAL_LICENSE_CONDITIONS := notice

LOCAL_MODULE_CLASS := JAVA_LIBRARIES
LOCAL_AIDL_INCLUDES := $(LOCAL_PATH)/aidl
LOCAL_SRC_FILES := $(call all-subdir-java-files) $(call all-subdir-Iaidl-files)
LOCAL_STATIC_JAVA_LIBRARIES := dtvkit.ginga.astrotv-aidl companionlibrary
LOCAL_JAVA_LIBRARIES := droidlogic.dtvkit.software.core.tuner droidlogic.software.core
#LOCAL_USES_LIBRARIES := droidlogic.dtvkit.software.core.tuner droidlogic.software.core
LOCAL_VENDOR_MODULE := true
include $(BUILD_STATIC_JAVA_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE_CLASS := JAVA_LIBRARIES
LOCAL_MODULE := dtvkit.ginga.astrotv-aidl
LOCAL_LICENSE_KINDS := SPDX-license-identifier-Apache-2.0
LOCAL_LICENSE_CONDITIONS := notice
LOCAL_SDK_VERSION := current
#ifeq ($(PRODUCT_SUPPORT_TUNER_FRAMEWORK), true)
#LOCAL_SRC_FILES := ../../lib/astrotv-aidl-api33-v1.6-SNAPSHOT.aar
#else
LOCAL_SRC_FILES := ../../lib/astrotv-aidl-api34-v1.3-SNAPSHOT.aar
#endif
LOCAL_VENDOR_MODULE := true
LOCAL_UNINSTALLABLE_MODULE := true
include $(BUILD_PREBUILT)

