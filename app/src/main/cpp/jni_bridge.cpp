#include <jni.h>

#include <string>

#include "engine.h"
#include "mapper_core.h"

extern "C" {

JNIEXPORT void JNICALL
Java_com_b13_mapper_engine_NativeEngine_nativeInit(JNIEnv*, jobject, jint w, jint h) {
    b13::engine().init(w, h);
}

JNIEXPORT jboolean JNICALL
Java_com_b13_mapper_engine_NativeEngine_nativeOnKey(JNIEnv*, jobject, jint deviceId,
                                                    jint keyCode, jboolean down) {
    return b13::engine().onKey(deviceId, keyCode, down == JNI_TRUE) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_b13_mapper_engine_NativeEngine_nativeOnDeviceRemoved(JNIEnv*, jobject, jint deviceId) {
    return b13::engine().onDeviceRemoved(deviceId);
}

JNIEXPORT jint JNICALL
Java_com_b13_mapper_engine_NativeEngine_nativeKeysDown(JNIEnv*, jobject) {
    return b13::engine().keysDown();
}

JNIEXPORT jfloatArray JNICALL
Java_com_b13_mapper_engine_NativeEngine_nativeProcessStick(JNIEnv* env, jobject, jfloat x,
                                                           jfloat y, jfloat deadzone,
                                                           jfloat sensitivity) {
    const b13::Vec2 v = b13::processStick(x, y, deadzone, sensitivity);
    jfloatArray out = env->NewFloatArray(2);
    if (out == nullptr) return nullptr;
    const jfloat data[2] = {v.x, v.y};
    env->SetFloatArrayRegion(out, 0, 2, data);
    return out;
}

JNIEXPORT jfloatArray JNICALL
Java_com_b13_mapper_engine_NativeEngine_nativeMouseMove(JNIEnv* env, jobject, jfloat dx,
                                                        jfloat dy, jfloat sensitivity,
                                                        jfloat accel) {
    const b13::Vec2 v = b13::engine().mouseMove(dx, dy, sensitivity, accel);
    jfloatArray out = env->NewFloatArray(2);
    if (out == nullptr) return nullptr;
    const jfloat data[2] = {v.x, v.y};
    env->SetFloatArrayRegion(out, 0, 2, data);
    return out;
}

// Valida o texto do perfil sem iniciar nada. Retorna "" se estiver correto.
JNIEXPORT jstring JNICALL
Java_com_b13_mapper_engine_NativeEngine_nativeValidateProfile(JNIEnv* env, jobject, jstring text) {
    std::string in;
    if (text != nullptr) {
        const char* c = env->GetStringUTFChars(text, nullptr);
        if (c != nullptr) {
            in = c;
            env->ReleaseStringUTFChars(text, c);
        }
    }
    b13::Profile p;
    std::string err;
    b13::parseProfile(in, p, err);
    std::string clean;
    for (unsigned char ch : err) clean += (ch < 0x80) ? static_cast<char>(ch) : '?';
    return env->NewStringUTF(clean.c_str());
}

}  // extern "C"
