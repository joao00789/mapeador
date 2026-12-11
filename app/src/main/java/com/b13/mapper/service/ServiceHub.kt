package com.b13.mapper.service

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.os.IBinder
import com.b13.mapper.IB13Service
import rikka.shizuku.Shizuku
import java.util.concurrent.CopyOnWriteArrayList

/** Liga o app ao serviço que roda no processo do Shizuku. Callbacks chegam na thread principal. */
object ServiceHub {
    interface Listener {
        fun onConnected(service: IB13Service)
        fun onDisconnected()
    }

    private const val SERVICE_VERSION = 4

    @Volatile
    var service: IB13Service? = null
        private set

    @Volatile
    var lastError: String = ""
        private set

    private val listeners = CopyOnWriteArrayList<Listener>()
    private val pending = CopyOnWriteArrayList<(IB13Service) -> Unit>()
    private var args: Shizuku.UserServiceArgs? = null
    private var appContext: Context? = null
    private var binding = false

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            binding = false
            if (binder == null || !binder.pingBinder()) {
                lastError = "Serviço do Shizuku não respondeu."
                return
            }
            val s = IB13Service.Stub.asInterface(binder)
            val dir = appContext?.applicationInfo?.nativeLibraryDir ?: ""
            lastError = try {
                s.prepare(dir)
            } catch (t: Throwable) {
                t.message ?: "erro ao preparar serviço"
            }
            service = s
            for (l in listeners) l.onConnected(s)
            val todo = pending.toList()
            pending.clear()
            for (block in todo) Thread { block(s) }.start()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            binding = false
            service = null
            for (l in listeners) l.onDisconnected()
        }
    }

    fun addListener(l: Listener) {
        listeners.addIfAbsent(l)
    }

    fun removeListener(l: Listener) {
        listeners.remove(l)
    }

    fun bind(ctx: Context) {
        if (service != null || binding) return
        val c = ctx.applicationContext
        appContext = c
        if (!Shizuku.pingBinder()) {
            lastError = "Shizuku não está ativo."
            return
        }
        val a = args ?: Shizuku.UserServiceArgs(ComponentName(c.packageName, B13UserService::class.java.name))
            .daemon(false)
            .processNameSuffix("engine")
            .version(SERVICE_VERSION)
            .also { args = it }
        try {
            binding = true
            Shizuku.bindUserService(a, conn)
        } catch (t: Throwable) {
            binding = false
            lastError = t.message ?: "falha ao conectar ao serviço"
        }
    }

    fun unbind() {
        val a = args ?: return
        try {
            Shizuku.unbindUserService(a, conn, true)
        } catch (_: Throwable) {
        }
        service = null
        binding = false
    }

    /** Executa [block] (em thread própria) assim que o serviço estiver conectado. */
    fun runWhenBound(ctx: Context, block: (IB13Service) -> Unit) {
        val s = service
        if (s != null) {
            Thread { block(s) }.start()
            return
        }
        pending.add(block)
        bind(ctx)
    }
}
