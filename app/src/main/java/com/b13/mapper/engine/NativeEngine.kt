package com.b13.mapper.engine

import android.util.Log

/** Ponte JNI para o motor C++ (libb13engine.so). Se a lib não carregar, usa valores brutos. */
object NativeEngine {
    private const val TAG = "NativeEngine"

    val loaded: Boolean = try {
        System.loadLibrary("b13engine")
        true
    } catch (t: Throwable) {
        Log.e(TAG, "Falha ao carregar libb13engine", t)
        false
    }

    private external fun nativeInit(w: Int, h: Int)
    private external fun nativeOnKey(deviceId: Int, keyCode: Int, down: Boolean): Boolean
    private external fun nativeOnDeviceRemoved(deviceId: Int): Int
    private external fun nativeKeysDown(): Int
    private external fun nativeProcessStick(x: Float, y: Float, deadzone: Float, sensitivity: Float): FloatArray?
    private external fun nativeMouseMove(dx: Float, dy: Float, sensitivity: Float, accel: Float): FloatArray?

    private external fun nativeValidateProfile(text: String): String

    /** "" se o texto do perfil estiver correto; senão a mensagem de erro (com o número da linha). */
    fun validateProfile(text: String): String =
        if (loaded) nativeValidateProfile(text) else "motor nativo indisponível"

    fun init(screenW: Int, screenH: Int) {
        if (loaded) nativeInit(screenW, screenH)
    }

    /** true se o estado da tecla mudou (repetições de "down" retornam false). */
    fun onKey(deviceId: Int, keyCode: Int, down: Boolean): Boolean =
        if (loaded) nativeOnKey(deviceId, keyCode, down) else down

    fun onDeviceRemoved(deviceId: Int): Int =
        if (loaded) nativeOnDeviceRemoved(deviceId) else 0

    fun keysDown(): Int = if (loaded) nativeKeysDown() else 0

    fun processStick(x: Float, y: Float, deadzone: Float, sensitivity: Float): Pair<Float, Float> {
        if (!loaded) return x to y
        val r = nativeProcessStick(x, y, deadzone, sensitivity) ?: return x to y
        return r[0] to r[1]
    }

    fun mouseMove(dx: Float, dy: Float, sensitivity: Float, accel: Float): Pair<Float, Float>? {
        if (!loaded) return null
        val r = nativeMouseMove(dx, dy, sensitivity, accel) ?: return null
        return r[0] to r[1]
    }
}
