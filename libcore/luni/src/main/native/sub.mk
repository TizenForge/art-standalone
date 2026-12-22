# -*- mode: makefile -*-
# This file is included by the top-level libcore Android.mk.
# It's not a normal makefile, so we don't include CLEAR_VARS
# or BUILD_*_LIBRARY.

LOCAL_SRC_FILES := \
    ExecStrings.cpp \
    IcuUtilities.cpp \
    JniException.cpp \
    MatcherState.cpp \
    NetworkUtilities.cpp \
    Register.cpp \
    ZipUtilities.cpp \
    android_system_OsConstants.cpp \
    cbigint.cpp \
    java_lang_StringToReal.cpp \
    java_lang_invoke_MethodHandle.cpp \
    libcore_icu_ICU.cpp \
    com_android_icu_charset_NativeConverter.cpp \
    com_android_icu_text_TimeZoneNamesNative.cpp \
    com_android_icu_util_CaseMapperNative.cpp \
    com_android_icu_util_ICU4CMetadata.cpp \
    com_android_icu_util_LocaleNative.cpp \
    com_android_icu_util_regex_MatcherNative.cpp \
    com_android_icu_util_regex_PatternNative.cpp \
    libcore_io_AsynchronousCloseMonitor.cpp \
    libcore_io_Linux.cpp \
    libcore_io_Memory.cpp \
    libcore_util_NativeAllocationRegistry.cpp \
    org_apache_harmony_xml_ExpatParser.cpp \
    sun_misc_Unsafe.cpp \
    valueOf.cpp \

LOCAL_STATIC_LIBRARIES += \
    libbase \
    libfdlibm \

LOCAL_SHARED_LIBRARIES += \
    liblog \
    libnativehelper \

LOCAL_LDLIBS += \
    -l:libssl.so.3 \
