LOCAL_PATH := $(call my-dir)

# BORINGSSL is a folder with include/, libssl.a and libcrypto.a.
include $(CLEAR_VARS)
LOCAL_CFLAGS := -D__ANDROID__ -DJNI_JARJAR_PREFIX=com/android/ -fvisibility=hidden -Os
LOCAL_CPP_EXTENSION := .cc
LOCAL_SRC_FILES := \
    src/main/native/conscrypt/bouncycastle_aes_cbc.cc \
    src/main/native/conscrypt/compatibility_close_monitor.cc \
    src/main/native/conscrypt/jniload.cc \
    src/main/native/conscrypt/jniutil.cc \
    src/main/native/conscrypt/native_crypto.cc \
    src/main/native/conscrypt/netutil.cc \
    src/main/native/conscrypt/trace.cc
LOCAL_C_INCLUDES := $(BORINGSSL)/include $(LOCAL_PATH)/src/main/native/include
LOCAL_LDLIBS := $(BORINGSSL)/libssl.a $(BORINGSSL)/libcrypto.a -Wl,--exclude-libs,ALL -ldl -lpthread
LOCAL_SHARED_LIBRARIES := liblog libnativehelper
LOCAL_MODULE_TAGS := optional
LOCAL_MODULE := libjavacrypto
LOCAL_ADDITIONAL_DEPENDENCIES := $(LOCAL_PATH)/Android.mk
include $(BUILD_HOST_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_SRC_FILES := $(call all-java-files-under,src/main/java)
LOCAL_JAVACFLAGS := -encoding UTF-8
LOCAL_MODULE_TAGS := optional
LOCAL_MODULE := conscrypt-hostdex
LOCAL_REQUIRED_MODULES := libjavacrypto
LOCAL_ADDITIONAL_DEPENDENCIES := $(LOCAL_PATH)/Android.mk
LOCAL_JAVA_LIBRARIES := core-libart-hostdex
include $(BUILD_HOST_DALVIK_JAVA_LIBRARY)
