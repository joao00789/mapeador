package com.b13.mapper.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.b13.mapper.profile.ProfileStore

/**
 * Janela de sobreposição em tela cheia que desenha o cursor do B13 (seta feita por código,
 * sem imagem). Não recebe toques: eles passam direto para o jogo.
 */
class CursorOverlay(private val context: Context) {
    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val view = CursorView(context)
    private var shown = false

    fun show() {
        if (shown) return
        // Tamanho da seta escolhido na aba Mouse das configurações.
        val dp = context.getSharedPreferences("dog_mouse", Context.MODE_PRIVATE)
            .getFloat("cursor_dp", 22f)
        view.setSize(dp)
        val prefs = context.getSharedPreferences("dog_mouse", Context.MODE_PRIVATE)
        view.setKeyMap(ProfileStore.keyMapMarkers(ProfileStore.load(context)), prefs.getBoolean("show_keymap", true))
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        wm.addView(view, lp)
        shown = true
    }

    fun hide() {
        if (!shown) return
        try {
            wm.removeView(view)
        } catch (_: Throwable) {
        }
        shown = false
    }

    fun update(x: Float, y: Float, aim: Boolean, paused: Boolean) {
        view.set(x, y, aim, paused)
    }

    fun updateKeyMap(text: String) {
        val prefs = context.getSharedPreferences("dog_mouse", Context.MODE_PRIVATE)
        view.setKeyMap(ProfileStore.keyMapMarkers(text), prefs.getBoolean("show_keymap", true))
    }

    fun setKeyMapVisible(visible: Boolean) {
        view.setKeyMapVisible(visible)
    }

    private class CursorView(ctx: Context) : View(ctx) {
        private val density = ctx.resources.displayMetrics.density
        private var cx = 0f
        private var cy = 0f
        private var aim = false
        private var paused = false
        private var keyMapVisible = true
        private var keyMap = emptyList<com.b13.mapper.profile.KeyMapMarker>()

        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * density
            strokeJoin = Paint.Join.ROUND
        }
        private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(90, 0, 0, 0)
            style = Paint.Style.FILL
        }
        private val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(150, 20, 20, 20) }
        private val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 11f * density
            isFakeBoldText = true
        }
        private val keyFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 20, 42, 78)
            style = Paint.Style.FILL
        }
        private val keyStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(112, 151, 238)
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
        }
        private val keyText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 11f * density
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        private val path = Path()

        init {
            buildPath(22f)
        }

        fun setSize(dp: Float) {
            buildPath(dp.coerceIn(10f, 64f))
            postInvalidateOnAnimation()
        }

        private fun buildPath(dp: Float) {
            val s = dp * density
            path.reset()
            // Seta clássica desenhada ponto a ponto, com a ponta em (0,0).
            path.moveTo(0f, 0f)
            path.lineTo(0f, 1.00f * s)
            path.lineTo(0.25f * s, 0.78f * s)
            path.lineTo(0.42f * s, 1.18f * s)
            path.lineTo(0.56f * s, 1.12f * s)
            path.lineTo(0.40f * s, 0.73f * s)
            path.lineTo(0.72f * s, 0.72f * s)
            path.close()
        }

        fun set(x: Float, y: Float, aim: Boolean, paused: Boolean) {
            if (x == cx && y == cy && aim == this.aim && paused == this.paused) return
            cx = x
            cy = y
            this.aim = aim
            this.paused = paused
            postInvalidateOnAnimation()
        }

        fun setKeyMap(markers: List<com.b13.mapper.profile.KeyMapMarker>, visible: Boolean) {
            keyMap = markers
            keyMapVisible = visible
            postInvalidateOnAnimation()
        }

        fun setKeyMapVisible(visible: Boolean) {
            if (keyMapVisible == visible) return
            keyMapVisible = visible
            postInvalidateOnAnimation()
        }

        override fun onDraw(canvas: Canvas) {
            val label = when {
                paused -> "B13 · PAUSADO"
                aim -> "B13 · MIRA"
                else -> "B13 · CURSOR"
            }
            val pad = 6f * density
            val w = badgeText.measureText(label) + pad * 2
            val h = badgeText.textSize + pad
            canvas.drawRoundRect(8f * density, 8f * density, 8f * density + w, 8f * density + h, h / 2, h / 2, badgeBg)
            canvas.drawText(label, 8f * density + pad, 8f * density + h - pad * 0.8f, badgeText)

            if (keyMapVisible) {
                val radius = 20f * density
                keyMap.forEach { marker ->
                    val x = marker.x * width
                    val y = marker.y * height
                    canvas.drawCircle(x, y, radius, keyFill)
                    canvas.drawCircle(x, y, radius, keyStroke)
                    canvas.drawText(marker.label.take(9), x, y + keyText.textSize * 0.35f, keyText)
                }
            }

            if (aim || paused) return
            canvas.save()
            canvas.translate(cx + 1.5f * density, cy + 1.5f * density)
            canvas.drawPath(path, shadow)
            canvas.restore()
            canvas.save()
            canvas.translate(cx, cy)
            canvas.drawPath(path, fill)
            canvas.drawPath(path, stroke)
            canvas.restore()
        }
    }
}
