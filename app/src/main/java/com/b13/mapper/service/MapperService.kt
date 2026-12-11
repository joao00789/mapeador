package com.b13.mapper.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import com.b13.mapper.IB13Callback
import com.b13.mapper.IB13Service
import com.b13.mapper.MainActivity
import com.b13.mapper.profile.ProfileStore
import com.b13.mapper.profile.ScreenSize
import rikka.shizuku.Shizuku

/**
 * Serviço em primeiro plano: mantém o app vivo em segundo plano, mostra o cursor (overlay)
 * e comanda o serviço do Shizuku que lê os dispositivos e injeta os toques.
 */
class MapperService : Service() {
    companion object {
        const val ACTION_START = "com.b13.mapper.START"
        const val ACTION_STOP = "com.b13.mapper.STOP"
        const val ACTION_UPDATE_PROFILE = "com.b13.mapper.UPDATE_PROFILE"
        private const val CHANNEL = "b13_mapper"
        private const val NOTIF_ID = 1301
        private const val MAX_RETRIES = 3
    }

    private val handler = Handler(Looper.getMainLooper())
    private var overlay: CursorOverlay? = null
    private var menu: FloatingMenu? = null
    @Volatile private var target: String? = null
    private var watcher: Thread? = null

    /** Bolha, seta e captura do mouse só existem com o jogo escolhido na frente. */
    private fun watchGame() {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        watcher = Thread {
            var shown: Boolean? = null
            while (!Thread.currentThread().isInterrupted) {
                val top = try { ServiceHub.service?.captureKey(5) ?: "" } catch (_: Throwable) { "" }
                val inGame = top.isEmpty() || (if (target != null) top == target else top != packageName)
                val running = try { ServiceHub.service?.isRunning == true } catch (_: Throwable) { false }
                if (running && inGame != shown) {
                    shown = inGame
                    try { ServiceHub.service?.captureKey(if (inGame) 4 else 3) } catch (_: Throwable) {}
                    main.post {
                        if (menu != null) {
                            if (inGame) { overlay?.show(); menu?.show() } else { menu?.hide(); overlay?.hide() }
                        }
                    }
                }
                try { Thread.sleep(800) } catch (_: InterruptedException) { break }
            }
        }.also { it.start() }
    }
    private var active = false
    private var retries = 0

    private val callback = object : IB13Callback.Stub() {
        override fun onState(x: Float, y: Float, aim: Boolean, paused: Boolean) {
            handler.post {
                overlay?.update(x, y, aim, paused)
                if (MapperState.aim != aim) MapperState.aim = aim
                if (MapperState.paused != paused) MapperState.paused = paused
            }
        }
    }

    private val hubListener = object : ServiceHub.Listener {
        override fun onConnected(service: IB13Service) {
            if (active) beginSession(service)
        }

        override fun onDisconnected() {
            if (active) onLost()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopMapping()
                stopSelf()
            }
            ACTION_UPDATE_PROFILE -> updateProfile()
            else -> {
                target = intent?.getStringExtra("pkg") ?: target
                startMapping()
            }
        }
        return START_NOT_STICKY
    }

    private fun updateProfile() {
        val text = ProfileStore.load(this)
        overlay?.updateKeyMap(text)
        if (!active) return
        val service = ServiceHub.service ?: return
        val (w, h) = ScreenSize.landscape(this)
        Thread { try { service.setProfile(text, w, h) } catch (_: Throwable) {} }.start()
    }

    override fun onDestroy() {
        stopMapping()
        super.onDestroy()
    }

    private fun startMapping() {
        goForeground("Iniciando…")
        if (active) return

        val shizukuOk = try {
            Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }
        if (!shizukuOk) return fail("Shizuku não está conectado. Abra a aba Shizuku.")
        if (!Settings.canDrawOverlays(this)) return fail("Falta a permissão de sobreposição de tela.")

        active = true
        retries = 0
        MapperState.running = true
        MapperState.status = "Conectando ao serviço do Shizuku…"
        MapperState.aim = false
        MapperState.paused = false

        try {
            overlay = CursorOverlay(this)
            menu = FloatingMenu(this) { overlay?.hide(); overlay?.show() }
            watcher?.interrupt()
            watchGame()
        } catch (t: Throwable) {
            return fail("Não foi possível criar o cursor na tela: ${t.message}")
        }

        ServiceHub.addListener(hubListener)
        val s = ServiceHub.service
        if (s != null) beginSession(s) else ServiceHub.bind(this)
    }

    private fun beginSession(s: IB13Service) {
        val profile = ProfileStore.load(this)
        val (w, h) = ScreenSize.landscape(this)
        val err = try {
            s.start(profile, w, h, callback)
        } catch (t: Throwable) {
            t.message ?: "erro desconhecido"
        }
        if (err.isNotEmpty()) return fail("Falha ao iniciar: $err")
        retries = 0
        MapperState.status = "Mapeamento ativo"
        updateNotification("Ativo · F1 alterna mira/cursor · F12 pausa")
    }

    private fun onLost() {
        MapperState.status = "Conexão com o Shizuku perdida. Reconectando…"
        updateNotification("Reconectando ao Shizuku…")
        if (retries < MAX_RETRIES) {
            retries++
            handler.postDelayed({ if (active) ServiceHub.bind(this) }, 1500)
        } else {
            fail("Conexão com o Shizuku perdida. Inicie o mapeamento novamente.")
        }
    }

    private fun fail(message: String) {
        stopMapping()
        MapperState.status = message
        stopSelf()
    }

    private fun stopMapping() {
        handler.removeCallbacksAndMessages(null)
        val wasActive = active
        active = false
        ServiceHub.removeListener(hubListener)
        if (wasActive) {
            Thread {
                try {
                    ServiceHub.service?.stop()
                } catch (_: Throwable) {
                }
                ServiceHub.unbind()
            }.start()
        }
        watcher?.interrupt()
        watcher = null
        menu?.hide()
        menu = null
        overlay?.hide()
        overlay = null
        MapperState.running = false
        MapperState.aim = false
        MapperState.paused = false
        if (wasActive) MapperState.status = "Parado"
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    // ───────────── notificação ─────────────

    private fun goForeground(text: String) {
        val n = buildNotification(text)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIF_ID, buildNotification(text))
    }

    private fun buildNotification(text: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Mapeamento ativo", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, MapperService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setContentTitle("B13 MAPPER PRO")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "PARAR", stop).build())
            .build()
    }
}
