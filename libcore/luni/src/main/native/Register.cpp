/*
 * Copyright (C) 2010 The Android Open Source Project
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
 */

#define LOG_TAG "libcore" // We'll be next to "dalvikvm" in the log; make the distinction clear.

#include <stdlib.h>

#include "log/log.h"

#include <nativehelper/JniConstants.h>
#include <nativehelper/ScopedLocalFrame.h>

// DalvikVM calls this on startup, so we can statically register all our native methods.
jint JNI_OnLoad(JavaVM* vm, void*) {
    JNIEnv* env;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) {
        ALOGE("JavaVM::GetEnv() failed");
        abort();
    }

    ScopedLocalFrame localFrame(env);
    JniConstants::init(env);

#define REGISTER(FN) extern void FN(JNIEnv*); FN(env)
    REGISTER(register_android_system_OsConstants);
    //    REGISTER(register_java_lang_StringToReal);
    REGISTER(register_java_lang_invoke_MethodHandle);
    REGISTER(register_libcore_icu_ICU);
    REGISTER(register_com_android_icu_util_charset_NativeConverter);
    REGISTER(register_com_android_icu_util_CaseMapperNative);
    REGISTER(register_com_android_icu_util_Icu4cMetadata);
    REGISTER(register_com_android_icu_text_TimeZoneNamesNative);
    REGISTER(register_com_android_icu_util_LocaleNative);
    REGISTER(register_com_android_icu_util_regex_MatcherNative);
    REGISTER(register_com_android_icu_util_regex_PatternNative);
    REGISTER(register_libcore_io_AsynchronousCloseMonitor);
    REGISTER(register_libcore_io_Linux);
    REGISTER(register_libcore_io_Memory);
    REGISTER(register_libcore_util_NativeAllocationRegistry);
    REGISTER(register_org_apache_harmony_dalvik_NativeTestTarget);
    REGISTER(register_org_apache_harmony_xml_ExpatParser);
    REGISTER(register_sun_misc_Unsafe);
#undef REGISTER

    return JNI_VERSION_1_6;
}

// DalvikVM calls this on shutdown, do any global cleanup here.
// -- Very important if we restart multiple DalvikVMs in the same process to reset the state.
void JNI_OnUnload(JavaVM* vm, void*) {
    JNIEnv* env;
    // DestroyJavaVM unloads the boot libraries after the last thread has gone, so no JNIEnv exists.
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) {
        return;
    }
    ALOGV("libjavacore JNI_OnUnload");

    ScopedLocalFrame localFrame(env);

#define UNREGISTER(FN) extern void FN(JNIEnv*); FN(env)
    UNREGISTER(unregister_libcore_icu_ICU);
#undef UNREGISTER
}
