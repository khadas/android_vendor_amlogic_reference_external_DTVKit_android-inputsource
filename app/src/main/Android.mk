LOCAL_PATH := $(call my-dir)
include $(CLEAR_VARS)

LOCAL_PACKAGE_NAME := inputsource
LOCAL_AAPT_FLAGS := --auto-add-overlay \
   --extra-packages android.support.v17.leanback \
   --extra-packages com.google.android.exoplayer2

ifneq (0, $(shell expr $(PLATFORM_SDK_VERSION) \<= 28))
LOCAL_AAPT_FLAGS += --extra-packages android.support.constraint

LOCAL_STATIC_ANDROID_LIBRARIES:= \
    android-support-constraint-layout

LOCAL_STATIC_JAVA_LIBRARIES += android-support-constraint-layout-solver

LOCAL_USE_AAPT2 := true
endif

LOCAL_RESOURCE_DIR := frameworks/support/leanback/src/main/res \
   $(LOCAL_PATH)/res \
   $(LOCAL_PATH)/droidlogic/res

LOCAL_UNCOMPRESSED_EXTENSIONS := dat,pak,so,bin,arsc
LOCAL_AAPT_FLAGS := -0 dat -0 pak -0 so -0 bin -0 arsc
LOCAL_STATIC_JAVA_LIBRARIES += \
   androidx.annotation_annotation \
   companionlibrary \
   android-support-v17-leanback \
   guava-android-31 \
   com.amlogic.wrapper \
   com.amlogic.extension.tias


# $(warning "LOCAL_STATIC_JAVA_LIBRARIES com.amlogic.hbbtv.opapp")
# LOCAL_STATIC_JAVA_LIBRARIES += \
#     com.amlogic.hbbtv.opapp

# LOCAL_STATIC_JAVA_LIBRARIES += \
#     org.orbtv.dvbiclient

# ifeq ($(PRODUCT_SUPPORT_HBBTV), true)
#     LOCAL_STATIC_JAVA_LIBRARIES += \
#         org.orbtv.orblibrary
# endif

ifeq ($(PRODUCT_SUPPORT_TUNER_FRAMEWORK), true)
    LOCAL_MULTILIB := 32
    LOCAL_REQUIRED_MODULES += droidlogic.dtvkit.atf.wrapper
else
    LOCAL_MULTILIB := both
endif
LOCAL_STATIC_JAVA_LIBRARIES += droidlogic.dtvkit.atf.aidl


ifeq (1, $(shell expr $(PLATFORM_VERSION) \>= 14))
    LOCAL_STATIC_JAVA_LIBRARIES += exoplayer-mediaprovider-core
else
    LOCAL_STATIC_JAVA_AAR_LIBRARIES += exo-player
endif

LOCAL_STATIC_JAVA_LIBRARIES += dtvkit.ginga.module


ifneq (0, $(shell expr $(PLATFORM_SDK_VERSION) \>= 29))
LOCAL_STATIC_JAVA_LIBRARIES += android-support-constraint-layout
endif

LOCAL_AIDL_INCLUDES := $(LOCAL_PATH)/aidl

LOCAL_SRC_FILES := $(call all-subdir-java-files) $(call all-subdir-Iaidl-files)

#TARGET_BUILD_APPS := inputsource # for normal app (embedded ndk jni)
#LOCAL_JNI_SHARED_LIBRARIES := libplatform
#LOCAL_REQUIRED_MODULES := libplatform
LOCAL_CERTIFICATE := platform
LOCAL_PROGUARD_ENABLED := disabled

LOCAL_JNI_SHARED_LIBRARIES := libdtvkit_jni

ifeq (1, $(strip $(shell expr $(PLATFORM_VERSION) \< 12)))
LOCAL_JAVA_LIBRARIES += droidlogic droidlogic.dtvkit.software.core
LOCAL_REQUIRED_MODULES += droidlogic droidlogic.dtvkit.software.core
LOCAL_FULL_LIBS_MANIFEST_FILES := \
  $(LOCAL_PATH)/AndroidManifest.xml
else
LOCAL_REQUIRED_MODULES += droidlogic.software.core droidlogic.tv.software.core droidlogic.dtvkit.software.core.tuner
LOCAL_JAVA_LIBRARIES += droidlogic.software.core droidlogic.tv.software.core droidlogic.dtvkit.software.core.tuner droidlogic.jniasplayer JDvrLib jcas-builder-library
LOCAL_USES_LIBRARIES := droidlogic.software.core droidlogic.tv.software.core droidlogic.dtvkit.software.core.tuner
LOCAL_OPTIONAL_USES_LIBRARIES := droidlogic.jniasplayer JDvrLib jcas-builder-library
LOCAL_FULL_LIBS_MANIFEST_FILES := \
  $(LOCAL_PATH)/AndroidManifest.xml \
  $(LOCAL_PATH)/AndroidManifest-alarm-permissions.xml
endif

ifeq (1, $(strip $(shell expr $(PLATFORM_SDK_VERSION) \< 36)))
ifneq ($(PRODUCT_SUPPORT_TIAF), true)
    ifeq ($(PRODUCT_SUPPORT_HBBTV), true)
        LOCAL_JNI_SHARED_LIBRARIES += liborg.orbtv.orblibrary.native
        ifeq ($(PRODUCT_SUPPORT_HBBTV_204),true)
            LOCAL_JNI_SHARED_LIBRARIES += libopapp_security_jni
            LOCAL_JNI_SHARED_LIBRARIES += liborblib_security_jni
        endif
        HBBTV_RELEASE_PATH := $(LOCAL_PATH)/../../../../../../prebuilt/hbbtv-service-release
        ifneq (,$(wildcard $(HBBTV_RELEASE_PATH)))
            ifeq ($(USE_STANDALONE_WEBVIEW), false)
                $(info "import amlwebview module")
                LOCAL_REQUIRED_MODULES += AmlogicWebView
            endif
        endif
    endif
endif
endif

LOCAL_DEX_PREOPT := true
LOCAL_VENDOR_MODULE := true

ifneq (,$(findstring cas,$(TARGET_PRODUCT)))
LOCAL_FULL_LIBS_MANIFEST_FILES += \
    $(LOCAL_PATH)/AndroidManifest_cas_provider.xml
LOCAL_STATIC_JAVA_LIBRARIES += CasProviderLib
endif

ifeq (1, $(strip $(shell expr $(PLATFORM_VERSION) \< 13)))
LOCAL_JAVA_LIBRARIES += android_t_tv
endif

#LOCAL_PRIVATE_PLATFORM_APIS := true
include $(BUILD_PACKAGE)

include $(call all-makefiles-under, $(LOCAL_PATH))

