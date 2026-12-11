package com.b13.mapper.service

/**
 * JNI do motor de mapeamento. É carregado DENTRO do processo do Shizuku (uid shell),
 * por caminho absoluto, porque esse processo não conhece o diretório de libs do app.
 */
object MapperNative {
    @Volatile
    var loaded = false
        private set

    fun load(nativeLibDir: String): String {
        if (loaded) return ""
        return try {
            System.load("$nativeLibDir/libb13engine.so")
            loaded = true
            ""
        } catch (t: Throwable) {
            try {
                System.loadLibrary("b13engine")
                loaded = true
                ""
            } catch (t2: Throwable) {
                "Falha ao carregar libb13engine.so em '$nativeLibDir': ${t.message}"
            }
        }
    }

    external fun nativeListDevices(): String
    external fun nativeStart(profile: String, w: Int, h: Int): String
    external fun nativeStop()
    external fun nativeSetProfile(profile: String, w: Int, h: Int): String
    external fun nativePoll(out: FloatArray, maxActions: Int, timeoutMs: Int): Int
    external fun nativeState(out: FloatArray)
    external fun nativeDiagnostics(): String
    external fun nativeCapture(op: Int): String
}
