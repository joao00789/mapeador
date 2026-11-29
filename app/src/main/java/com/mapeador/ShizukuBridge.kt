package com.mapeador

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.util.Log
import rikka.shizuku.Shizuku

/**
 * Binder client for [EngineUserService]. This is pure Android IPC plumbing
 * (binding to a Shizuku user service, building/reading [Parcel]s) — it holds
 * no mapper logic at all, which now lives entirely in the native engine.
 */
object ShizukuBridge {
    private const val TAG = "MapeadorShizuku"
    private val mainHandler = Handler(Looper.getMainLooper())
    private val bindTimeoutToken = Any()

    @Volatile private var remote: IBinder? = null
    private var connection: ServiceConnection? = null
    private var serviceArgs: Shizuku.UserServiceArgs? = null
    private var bindingInProgress = false
    private val pendingCallbacks = mutableListOf<(Boolean, String) -> Unit>()
    @Volatile var lastError: String = ""
        private set

    val isBound: Boolean get() = remote?.isBinderAlive == true

    fun bind(context: Context, callback: (Boolean, String) -> Unit) {
        if (!Shizuku.pingBinder()) {
            lastError = "Shizuku não está em execução"
            callback(false, lastError)
            return
        }
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            lastError = "B13 MAUSE PRO ainda não foi autorizado no Shizuku"
            callback(false, lastError)
            return
        }
        remote?.takeIf { it.isBinderAlive }?.let { callback(true, ""); return }
        remote = null
        if (connection != null && bindingInProgress) {
            pendingCallbacks += callback
            return
        }
        connection?.let { staleConnection ->
            val staleArgs = serviceArgs
            connection = null
            serviceArgs = null
            if (staleArgs != null) {
                runCatching { Shizuku.unbindUserService(staleArgs, staleConnection, true) }
                    .onFailure { Log.w(TAG, "Não foi possível remover o vínculo Shizuku obsoleto", it) }
            }
        }
        pendingCallbacks += callback

        val args = Shizuku.UserServiceArgs(ComponentName(context.applicationContext, EngineUserService::class.java))
            .daemon(false)
            .processNameSuffix("engine")
            .tag("mapeador-engine")
            .version(4)

        val serviceConnection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                remote = binder
                bindingInProgress = false
                if (binder != null && binder.isBinderAlive) {
                    try {
                        binder.linkToDeath({
                            mainHandler.post {
                                if (remote === binder) {
                                    remote = null
                                    connection = null
                                    serviceArgs = null
                                    lastError = "O processo do serviço Shizuku foi encerrado"
                                    val callbacks = pendingCallbacks.toList()
                                    pendingCallbacks.clear()
                                    callbacks.forEach { it(false, lastError) }
                                }
                            }
                        }, 0)
                    } catch (error: Throwable) {
                        Log.w(TAG, "Não foi possível monitorar a conexão Shizuku", error)
                    }
                }
                mainHandler.post {
                    mainHandler.removeCallbacksAndMessages(bindTimeoutToken)
                    val callbacks = pendingCallbacks.toList()
                    pendingCallbacks.clear()
                    if (binder == null || !binder.isBinderAlive) {
                        remote = null
                        connection = null
                        serviceArgs = null
                        lastError = "O serviço Shizuku não respondeu"
                        callbacks.forEach { it(false, lastError) }
                    } else {
                        lastError = ""
                        callbacks.forEach { it(true, "") }
                    }
                }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                remote = null
                connection = null
                serviceArgs = null
                bindingInProgress = false
                mainHandler.post {
                    val callbacks = pendingCallbacks.toList()
                    pendingCallbacks.clear()
                    lastError = "A conexão com o serviço Shizuku foi encerrada"
                    callbacks.forEach { it(false, lastError) }
                }
            }

            override fun onBindingDied(name: ComponentName?) {
                remote = null
                connection = null
                serviceArgs = null
                bindingInProgress = false
                mainHandler.post {
                    lastError = "O vínculo do serviço Shizuku foi encerrado; tente novamente"
                    val callbacks = pendingCallbacks.toList()
                    pendingCallbacks.clear()
                    callbacks.forEach { it(false, lastError) }
                }
            }

            override fun onNullBinding(name: ComponentName?) {
                remote = null
                connection = null
                serviceArgs = null
                bindingInProgress = false
                mainHandler.post {
                    lastError = "O Shizuku iniciou, mas não forneceu o serviço do mapeador"
                    val callbacks = pendingCallbacks.toList()
                    pendingCallbacks.clear()
                    callbacks.forEach { it(false, lastError) }
                }
            }
        }
        connection = serviceConnection
        serviceArgs = args
        bindingInProgress = true
        try {
            Shizuku.bindUserService(args, serviceConnection)
        } catch (error: Throwable) {
            connection = null
            serviceArgs = null
            bindingInProgress = false
            lastError = error.message ?: "Não foi possível iniciar o serviço"
            Log.e(TAG, "bindUserService falhou", error)
            val callbacks = pendingCallbacks.toList()
            pendingCallbacks.clear()
            callbacks.forEach { it(false, lastError) }
            return
        }
        mainHandler.postDelayed({
            if (remote == null && connection === serviceConnection) {
                val callbacks = pendingCallbacks.toList()
                pendingCallbacks.clear()
                connection = null
                serviceArgs = null
                bindingInProgress = false
                lastError = "Tempo esgotado ao iniciar o serviço Shizuku"
                runCatching { Shizuku.unbindUserService(args, serviceConnection, true) }
                    .onFailure { Log.w(TAG, "Não foi possível cancelar o vínculo Shizuku expirado", it) }
                callbacks.forEach { it(false, lastError) }
            }
        }, bindTimeoutToken, 8000L)
    }

    private fun transact(code: Int, fill: (Parcel) -> Unit = {}, read: (Parcel) -> Unit = {}): Boolean {
        val binder = remote?.takeIf { it.isBinderAlive } ?: return false
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(EngineUserService.DESCRIPTOR)
            fill(data)
            if (!binder.transact(code, data, reply, 0)) {
                lastError = "O serviço Shizuku não reconheceu a operação $code"
                Log.e(TAG, lastError)
                return false
            }
            read(reply)
            true
        } catch (error: Throwable) {
            Log.e(TAG, "Transação $code falhou", error)
            false
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    fun start(
        packageName: String,
        screenWidth: Int,
        screenHeight: Int,
        screenOriginX: Int,
        screenOriginY: Int,
        keymapJson: String,
    ): Boolean =
        transact(EngineUserService.TRANSACTION_START, fill = {
            it.writeString(packageName)
            it.writeInt(screenWidth)
            it.writeInt(screenHeight)
            it.writeInt(screenOriginX)
            it.writeInt(screenOriginY)
            it.writeString(keymapJson)
        })

    fun stop(): Boolean = transact(EngineUserService.TRANSACTION_STOP)

    fun updateKeymap(keymapJson: String): Boolean =
        transact(EngineUserService.TRANSACTION_UPDATE_KEYMAP, fill = { it.writeString(keymapJson) })

    fun setForeground(foreground: Boolean): Boolean =
        transact(EngineUserService.TRANSACTION_SET_FOREGROUND, fill = { it.writeInt(if (foreground) 1 else 0) })

    fun setEditorMode(enabled: Boolean): Boolean =
        transact(EngineUserService.TRANSACTION_SET_EDITOR_MODE, fill = { it.writeInt(if (enabled) 1 else 0) })

    fun setScreenGeometry(width: Int, height: Int, originX: Int, originY: Int): Boolean =
        transact(EngineUserService.TRANSACTION_SET_SCREEN_GEOMETRY, fill = {
            it.writeInt(width)
            it.writeInt(height)
            it.writeInt(originX)
            it.writeInt(originY)
        })

    fun diagnostics(): String {
        var result = "{}"
        transact(EngineUserService.TRANSACTION_DIAGNOSTICS, read = { result = it.readString().orEmpty() })
        return result
    }

    fun setKeyCapture(enabled: Boolean): Boolean =
        transact(EngineUserService.TRANSACTION_SET_KEY_CAPTURE, fill = { it.writeInt(if (enabled) 1 else 0) })

    /** Empty string (not null) if nothing was captured yet, or if the service isn't bound. */
    fun consumeCapturedKey(): String {
        var result = ""
        transact(EngineUserService.TRANSACTION_CONSUME_CAPTURED_KEY, read = { result = it.readString().orEmpty() })
        return result
    }

    /** [x, y, aimMode(0/1)] in screen pixels, or null if the service is not bound. */
    fun cursorPosition(): FloatArray? {
        var result: FloatArray? = null
        transact(EngineUserService.TRANSACTION_CURSOR, read = { result = it.createFloatArray() })
        return result
    }
}
