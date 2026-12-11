#include <jni.h>

#include <algorithm>
#include <string>
#include <vector>

#include "evdev_reader.h"
#include "mapper_core.h"

namespace {

b13::ActionQueue gQueue;
b13::MapperCore gCore(gQueue);
b13::EvdevReader gReader(gCore);

std::string toStd(JNIEnv* env, jstring s) {
    if (s == nullptr) return "";
    const char* c = env->GetStringUTFChars(s, nullptr);
    if (c == nullptr) return "";
    std::string out(c);
    env->ReleaseStringUTFChars(s, c);
    return out;
}

// Mensagens de erro podem conter bytes não-ASCII; mantém só o que a JNI aceita com segurança.
jstring toJava(JNIEnv* env, const std::string& s) {
    std::string clean;
    for (unsigned char c : s) clean += (c < 0x80) ? static_cast<char>(c) : '?';
    return env->NewStringUTF(clean.c_str());
}

}  // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_b13_mapper_service_MapperNative_nativeListDevices(JNIEnv* env, jobject) {
    return toJava(env, b13::describeDevices());
}

JNIEXPORT jstring JNICALL
Java_com_b13_mapper_service_MapperNative_nativeStart(JNIEnv* env, jobject, jstring profile,
                                                     jint w, jint h) {
    b13::Profile p;
    std::string err;
    if (!b13::parseProfile(toStd(env, profile), p, err)) return toJava(env, err);
    gCore.setScreen(w, h);
    gCore.setProfile(p);
    gReader.start();
    return toJava(env, "");
}

JNIEXPORT void JNICALL
Java_com_b13_mapper_service_MapperNative_nativeStop(JNIEnv*, jobject) {
    gReader.stop();
}

JNIEXPORT jstring JNICALL
Java_com_b13_mapper_service_MapperNative_nativeSetProfile(JNIEnv* env, jobject, jstring profile,
                                                          jint w, jint h) {
    b13::Profile p;
    std::string err;
    if (!b13::parseProfile(toStd(env, profile), p, err)) return toJava(env, err);
    gCore.setScreen(w, h);
    gCore.setProfile(p);
    return toJava(env, "");
}

JNIEXPORT jint JNICALL
Java_com_b13_mapper_service_MapperNative_nativePoll(JNIEnv* env, jobject, jfloatArray out,
                                                    jint maxActions, jint timeoutMs) {
    if (out == nullptr || maxActions <= 0) return 0;
    const jsize len = env->GetArrayLength(out);
    const int cap = std::min<int>(maxActions, len / 4);
    if (cap <= 0) return 0;
    std::vector<b13::TouchAction> tmp(static_cast<size_t>(cap));
    const int n = gQueue.waitPop(tmp.data(), cap, timeoutMs);
    if (n > 0) {
        std::vector<jfloat> buf(static_cast<size_t>(n) * 4);
        for (int i = 0; i < n; ++i) {
            buf[i * 4 + 0] = static_cast<jfloat>(tmp[i].type);
            buf[i * 4 + 1] = static_cast<jfloat>(tmp[i].pointer);
            buf[i * 4 + 2] = tmp[i].x;
            buf[i * 4 + 3] = tmp[i].y;
        }
        env->SetFloatArrayRegion(out, 0, n * 4, buf.data());
    }
    return n;
}

// out[0]=cursorX out[1]=cursorY out[2]=mira(0/1) out[3]=pausado(0/1) out[4]=teclas
JNIEXPORT void JNICALL
Java_com_b13_mapper_service_MapperNative_nativeState(JNIEnv* env, jobject, jfloatArray out) {
    if (out == nullptr || env->GetArrayLength(out) < 5) return;
    const b13::MapperCore::State s = gCore.state();
    const jfloat v[5] = {s.cx, s.cy, s.aim ? 1.0f : 0.0f, s.paused ? 1.0f : 0.0f,
                         static_cast<jfloat>(gCore.keysDown())};
    env->SetFloatArrayRegion(out, 0, 5, v);
}

JNIEXPORT jstring JNICALL
Java_com_b13_mapper_service_MapperNative_nativeDiagnostics(JNIEnv* env, jobject) {
    return toJava(env, gReader.diagnostics());
}

JNIEXPORT jstring JNICALL
Java_com_b13_mapper_service_MapperNative_nativeCapture(JNIEnv* env, jobject, jint op) {
    return toJava(env, gCore.capture(op));
}

}  // extern "C"
