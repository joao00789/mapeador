package com.b13.mapper.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import androidx.core.app.NotificationCompat
import com.b13.mapper.engine.MapperService

/**
 * Painel flutuante sobre o jogo (SYSTEM_ALERT_WINDOW).
 * Minimizar / parar / reabrir editor. O HUD em si é desenhado pelo
 * MapperService via overlay do editor — aqui fica só o painel de controle.
 */
class OverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var panel: View? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(1, notification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") { removePanel(); stopSelf(); return START_NOT_STICKY }
        showPanel()
        return START_STICKY
    }

    private fun notification(): Notification {
        val channelId = "b13_mapper"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(channelId, "B13 Mapper", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("B13 MAPPER PRO ativo")
            .setContentText("Mapeamento em execução — toque no painel para parar")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .build()
    }

    private fun showPanel() {
        if (panel != null) return
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val layout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val stop = Button(this).apply { text = "■ Parar"; setOnClickListener { MapperService.instance?.setEnabled(false); removePanel(); stopSelf() } }
        val hide = Button(this).apply { text = "— Minimizar"; setOnClickListener { removePanel() } }
        layout.addView(stop); layout.addView(hide)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; y = 120 }
        panel = layout
        windowManager?.addView(layout, params)
    }

    private fun removePanel() {
        try { panel?.let { windowManager?.removeView(it) } } catch (_: Exception) {}
        panel = null
    }

    override fun onDestroy() { removePanel(); super.onDestroy() }
}
