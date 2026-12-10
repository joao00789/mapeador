package com.b13.mapper.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.b13.mapper.MainActivity
import com.b13.mapper.data.GameProfile
import com.b13.mapper.engine.MapperService
import com.b13.mapper.profile.ProfileManager
import kotlinx.coroutines.runBlocking
import kotlin.math.abs

/**
 * Flutuante sobre o jogo, como no app de referência:
 * - bola "B13" arrastável no topo da tela (tocar abre o menu)
 * - menu lateral com Editar keymap / Configurações / Parar / Minimizar
 * - botões do HUD do perfil ativo desenhados sobre o jogo (só visual;
 *   o toque neles é do jogo, o mapeamento é feito pelo MapperService)
 */
class OverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var ball: View? = null
    private var ballParams: WindowManager.LayoutParams? = null
    private var menu: View? = null
    private val hudViews = mutableListOf<View>()
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(1, notification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") { removeAll(); stopSelf(); return START_NOT_STICKY }
        showAll()
        return START_STICKY
    }

    private fun notification(): Notification {
        val channelId = "b13_mapper"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(channelId, "B13 Mapper", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("B13 MAUSE PRO ativo")
            .setContentText("Mapeamento em execução — toque na bola B13 para abrir o menu")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .build()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun overlayParams(w: Int, h: Int, flags: Int): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            w, h,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE,
            flags,
            PixelFormat.TRANSLUCENT
        )

    private fun showAll() {
        if (ball != null) return
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        try {
            showBall()
            loadHudAsync()
        } catch (_: Exception) {
            // Sem permissão de overlay: não há como desenhar o flutuante
            stopSelf()
        }
    }

    private fun circleDrawable(color: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
            setStroke(dp(2), Color.WHITE)
        }

    private fun showBall() {
        val wm = windowManager ?: return
        val text = TextView(this).apply {
            text = "B13"
            setTextColor(Color.WHITE)
            textSize = 15f
            gravity = Gravity.CENTER
            setTypeface(null, android.graphics.Typeface.BOLD)
            background = circleDrawable(Color.argb(230, 0x7B, 0x12, 0x26))
        }
        val size = dp(56)
        val params = overlayParams(size, size, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE).apply {
            gravity = Gravity.TOP or Gravity.START
            x = resources.displayMetrics.widthPixels / 2 - size / 2
            y = dp(8)
        }
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        text.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> { downX = event.rawX; downY = event.rawY; startX = params.x; startY = params.y; moved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).toInt(); val dy = (event.rawY - downY).toInt()
                    if (abs(dx) > 12 || abs(dy) > 12) moved = true
                    params.x = startX + dx; params.y = startY + dy
                    wm.updateViewLayout(text, params)
                    true
                }
                MotionEvent.ACTION_UP -> { if (!moved) toggleMenu(); true }
                else -> false
            }
        }
        ball = text; ballParams = params
        wm.addView(text, params)
    }

    private fun toggleMenu() {
        if (menu != null) removeMenu() else showMenu()
    }

    private fun showMenu() {
        val wm = windowManager ?: return
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Color.argb(240, 0x7B, 0x12, 0x26))
                cornerRadius = dp(16).toFloat()
            }
        }
        fun item(label: String, onClick: () -> Unit) {
            layout.addView(Button(this).apply {
                text = label
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.TRANSPARENT)
                setOnClickListener { onClick() }
            })
        }
        item("Editar keymap") { openApp("editor") }
        item("Configurações") { openApp(null) }
        item("Parar mapeamento") { MapperService.instance?.setEnabled(false); removeAll(); stopSelf() }
        item("Minimizar") { removeMenu() }
        val params = overlayParams(dp(220), WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (ballParams?.x ?: 0).coerceAtMost(resources.displayMetrics.widthPixels - dp(230))
            y = (ballParams?.y ?: 0) + dp(64)
        }
        menu = layout
        wm.addView(layout, params)
    }

    private fun openApp(open: String?) {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            if (open != null) putExtra("open", open)
        }
        startActivity(intent)
    }

    private fun loadHudAsync() {
        Thread {
            val active = try {
                val pm = ProfileManager(this)
                runBlocking { pm.loadActive() }
            } catch (_: Exception) { null }
            handler.post { active?.let { drawHud(it) } }
        }.start()
    }

    private fun drawHud(profile: GameProfile) {
        val wm = windowManager ?: return
        val metrics = resources.displayMetrics
        val w = metrics.widthPixels; val h = metrics.heightPixels
        fun addCircle(label: String, xRel: Float, yRel: Float, sizeDp: Float, opacity: Float) {
            val size = dp(sizeDp.toInt())
            val tv = TextView(this).apply {
                text = label
                setTextColor(Color.WHITE)
                textSize = 10f
                gravity = Gravity.CENTER
                background = circleDrawable(Color.argb((opacity * 255).toInt(), 0x7B, 0x12, 0x26))
            }
            val params = overlayParams(
                size, size,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = (xRel * w).toInt() - size / 2
                y = (yRel * h).toInt() - size / 2
            }
            hudViews.add(tv)
            try { wm.addView(tv, params) } catch (_: Exception) {}
        }
        profile.buttons.forEach { b -> addCircle(b.label, b.x, b.y, b.sizeDp, b.opacity) }
        profile.analog?.let { a -> addCircle(a.label, a.x, a.y, a.sizeDp, a.opacity) }
    }

    private fun removeMenu() {
        try { menu?.let { windowManager?.removeView(it) } } catch (_: Exception) {}
        menu = null
    }

    private fun removeAll() {
        removeMenu()
        hudViews.forEach { try { windowManager?.removeView(it) } catch (_: Exception) {} }
        hudViews.clear()
        try { ball?.let { windowManager?.removeView(it) } } catch (_: Exception) {}
        ball = null; ballParams = null
    }

    override fun onDestroy() { removeAll(); super.onDestroy() }
}
