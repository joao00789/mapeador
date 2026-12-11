package com.b13.mapper.service

import android.os.Process
import android.os.SystemClock
import com.b13.mapper.IB13Callback
import com.b13.mapper.IB13Service

/**
 * Roda no processo do Shizuku (uid shell). Aqui ficam:
 *  - o motor C++ (lê /dev/input, mapeia, gera ações de toque);
 *  - a thread que injeta essas ações no Android.
 * Precisa de construtor sem argumentos (exigência do Shizuku).
 */
class B13UserService : IB13Service.Stub() {
    private val lock = Any()

    @Volatile private var running = false
    @Volatile private var stopInjector = false
    @Volatile private var callback: IB13Callback? = null
    @Volatile private var injected = 0L
    @Volatile private var failures = 0
    @Volatile private var lastError = ""

    private var thread: Thread? = null
    private var injector: TouchInjector? = null

    override fun destroy() {
        try {
            stopInternal()
        } catch (_: Throwable) {
        }
        System.exit(0)
    }

    override fun prepare(nativeLibDir: String?): String = MapperNative.load(nativeLibDir ?: "")

    override fun listDevices(): String =
        if (!MapperNative.loaded) "ERRO: motor nativo não carregado" else MapperNative.nativeListDevices()

    override fun start(profile: String?, screenW: Int, screenH: Int, cb: IB13Callback?): String =
        synchronized(lock) {
            if (!MapperNative.loaded) return@synchronized "Motor nativo não carregado."
            if (running) stopInternal()

            val inj = try {
                TouchInjector()
            } catch (t: Throwable) {
                return@synchronized "Não foi possível acessar o InputManager: ${t.message}"
            }
            val err = MapperNative.nativeStart(profile ?: "", screenW, screenH)
            if (err.isNotEmpty()) return@synchronized err

            injector = inj
            callback = cb
            injected = 0
            failures = 0
            lastError = ""
            stopInjector = false
            running = true
            thread = Thread({ injectLoop() }, "b13-injector").also { it.start() }
            ""
        }

    override fun stop() {
        synchronized(lock) { stopInternal() }
    }

    override fun setProfile(profile: String?, screenW: Int, screenH: Int): String {
        if (!MapperNative.loaded) return "Motor nativo não carregado."
        return MapperNative.nativeSetProfile(profile ?: "", screenW, screenH)
    }

    override fun diagnostics(): String {
        val native = if (MapperNative.loaded) MapperNative.nativeDiagnostics() else "motor nativo não carregado"
        val err = if (lastError.isEmpty()) "" else " · último erro: $lastError"
        return "toques injetados=$injected falhas=$failures$err · $native"
    }

    override fun captureKey(op: Int): String =
        if (op == 5) topPackage() else if (MapperNative.loaded) MapperNative.nativeCapture(op) else ""

    /** Pacote do app em primeiro plano ("" se não der para saber). */
    private fun topPackage(): String = try {
        val p = ProcessBuilder("sh", "-c", "dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity'").start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        Regex(" ([A-Za-z0-9_.]+)/").find(out)?.groupValues?.get(1) ?: ""
    } catch (_: Throwable) {
        ""
    }

    override fun isRunning(): Boolean = running

    override fun getUid(): Int = Process.myUid()

    private fun stopInternal() {
        if (!running) return
        running = false
        MapperNative.nativeStop() // para a leitura e enfileira o "soltar" de todos os dedos
        stopInjector = true
        try {
            thread?.join(1000)
        } catch (_: InterruptedException) {
        }
        thread = null
        try {
            injector?.releaseAll()
        } catch (_: Throwable) {
        }
        injector = null
        callback = null
    }

    private fun injectLoop() {
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY)
        } catch (_: Throwable) {
        }
        val max = 64
        val buf = FloatArray(max * 4)
        val st = FloatArray(5)
        var lastCb = 0L
        var sx = Float.NaN
        var sy = Float.NaN
        var sa = -1f
        var sp = -1f

        while (!stopInjector) {
            val n = MapperNative.nativePoll(buf, max, 16)
            applyBatch(buf, n)

            val now = SystemClock.uptimeMillis()
            if (now - lastCb >= 16) {
                MapperNative.nativeState(st)
                if (st[0] != sx || st[1] != sy || st[2] != sa || st[3] != sp) {
                    sx = st[0]; sy = st[1]; sa = st[2]; sp = st[3]
                    lastCb = now
                    try {
                        callback?.onState(sx, sy, sa > 0.5f, sp > 0.5f)
                    } catch (_: Throwable) {
                    }
                }
            }
        }
        // esvazia o que o motor enfileirou ao parar (soltar dedos)
        while (true) {
            val n = MapperNative.nativePoll(buf, max, 0)
            if (n <= 0) break
            applyBatch(buf, n)
        }
        try {
            callback?.onState(sx, sy, false, true)
        } catch (_: Throwable) {
        }
    }

    private fun applyBatch(buf: FloatArray, n: Int) {
        val inj = injector ?: return
        for (i in 0 until n) {
            try {
                inj.apply(buf[i * 4].toInt(), buf[i * 4 + 1].toInt(), buf[i * 4 + 2], buf[i * 4 + 3])
                injected++
            } catch (t: Throwable) {
                failures++
                lastError = (t.cause ?: t).let { "${it.javaClass.simpleName}: ${it.message}" }
            }
        }
    }
}
