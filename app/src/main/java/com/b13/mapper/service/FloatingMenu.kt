package com.b13.mapper.service

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.view.*
import android.widget.*
import com.b13.mapper.profile.ProfileStore
import com.b13.mapper.profile.ScreenSize
import kotlin.math.abs

/** Menu flutuante: adiciona, arrasta e remove teclas e ajusta a visão FPS. */
class FloatingMenu(private val ctx: Context) {
    private class Tap(val key: String, var x: Float, var y: Float, var view: View? = null)

    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val size = ScreenSize.landscape(ctx)
    private val taps = mutableListOf<Tap>()
    private var toggle = "F1"
    private val fps = floatArrayOf(1f, 1f, 0f) // sensi X, sensi Y, aceleração
    private var bubble: View? = null
    private var panel: View? = null

    private val keys = (listOf("MOUSE_LEFT", "MOUSE_RIGHT", "MOUSE_MIDDLE", "MOUSE_SIDE", "MOUSE_EXTRA",
        "SPACE", "LSHIFT", "LCTRL", "TAB") + ('A'..'Z').map { "$it" } + (0..9).map { "$it" } +
        (1..11).map { "F$it" }).toTypedArray()

    fun show() {
        if (bubble != null) return
        val b = button("B13") { if (panel == null) open() else close() }
        wm.addView(b, params(20, 120))
        bubble = b
    }

    fun hide() {
        close()
        bubble?.let { wm.removeView(it) }
        bubble = null
    }

    private fun params(x: Int, y: Int) = WindowManager.LayoutParams(
        -2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).also {
        it.gravity = Gravity.TOP or Gravity.START
        it.x = x
        it.y = y
        it.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }

    private fun button(text: String, click: () -> Unit) = Button(ctx).apply {
        this.text = text
        isAllCaps = false
        setTextColor(Color.rgb(20, 22, 43))
        setBackgroundColor(Color.rgb(255, 200, 61))
        setOnClickListener { click() }
    }

    private fun choose(title: String, done: (String) -> Unit) {
        val d = AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(title).setItems(keys) { _, i -> done(keys[i]) }.create()
        d.window?.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
        d.show()
    }

    private fun open() {
        load()
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 16, 24, 16)
            setBackgroundColor(Color.argb(235, 33, 37, 69))
        }
        box.addView(button("Adicionar tecla") {
            choose("Qual tecla?") { k -> Tap(k, 0.5f, 0.5f).also { taps.add(it); marker(it) } }
        })
        lateinit var fpsKey: Button
        fpsKey = button("Tecla FPS: $toggle") {
            choose("Tecla que liga a visão FPS") { toggle = it; fpsKey.text = "Tecla FPS: $it" }
        }
        box.addView(fpsKey)
        slider(box, "Sensi X", 0, 5f)
        slider(box, "Sensi Y", 1, 5f)
        slider(box, "Aceleração", 2, 3f)
        box.addView(button("Salvar e fechar") { save(); close() })
        val scroll = ScrollView(ctx).apply { addView(box) }
        taps.forEach { marker(it) }
        val p = params(20, 20).apply { width = size.first / 3; height = size.second * 3 / 4 }
        wm.addView(scroll, p)
        panel = scroll
    }

    private fun slider(box: LinearLayout, name: String, i: Int, max: Float) {
        val label = TextView(ctx).apply { setTextColor(Color.WHITE) }
        fun refresh() { label.text = "$name: %.2f".format(fps[i]) }
        refresh()
        box.addView(label)
        box.addView(SeekBar(ctx).apply {
            this.max = 100
            progress = (fps[i] / max * 100).toInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, v: Int, user: Boolean) {
                    if (!user) return
                    fps[i] = (v * max / 100).coerceAtLeast(if (i == 2) 0f else 0.1f)
                    refresh()
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })
    }

    /** Círculo arrastável; toque sem arrastar remove. */
    private fun marker(t: Tap) {
        val half = 55
        val v = button(t.key.removePrefix("MOUSE_")) {}
        v.textSize = 10f
        val p = params((t.x * size.first).toInt() - half, (t.y * size.second).toInt() - half)
        p.width = half * 2
        p.height = half * 2
        var moved = false
        var sx = 0f
        var sy = 0f
        v.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_DOWN) { moved = false; sx = e.rawX; sy = e.rawY }
            if (e.action == MotionEvent.ACTION_MOVE && (moved || abs(e.rawX - sx) + abs(e.rawY - sy) > 16)) {
                moved = true
                p.x = e.rawX.toInt() - half
                p.y = e.rawY.toInt() - half
                t.x = (e.rawX / size.first).coerceIn(0f, 1f)
                t.y = (e.rawY / size.second).coerceIn(0f, 1f)
                wm.updateViewLayout(v, p)
            }
            if (e.action == MotionEvent.ACTION_UP && !moved) { taps.remove(t); wm.removeView(v) }
            true
        }
        wm.addView(v, p)
        t.view = v
    }

    private fun close() {
        taps.forEach { t -> t.view?.let { if (it.isAttachedToWindow) wm.removeView(it) }; t.view = null }
        panel?.let { wm.removeView(it) }
        panel = null
    }

    private fun load() {
        taps.clear()
        ProfileStore.load(ctx).lines().forEach { line ->
            val t = line.substringBefore('#').trim().split(Regex("\\s+"))
            when (t[0].uppercase()) {
                "TAP" -> if (t.size == 4) taps.add(Tap(t[1], t[2].toFloatOrNull() ?: 0.5f, t[3].toFloatOrNull() ?: 0.5f))
                "TOGGLE" -> if (t.size == 2) toggle = t[1]
                "FPS" -> if (t.size == 4) for (i in 0..2) fps[i] = t[i + 1].toFloatOrNull() ?: fps[i]
            }
        }
    }

    private fun save() {
        val kept = ProfileStore.load(ctx).lines().filterNot {
            it.trim().split(Regex("\\s+"))[0].uppercase() in listOf("TAP", "TOGGLE", "FPS")
        }
        val text = (kept + "TOGGLE $toggle" + "FPS ${fps[0]} ${fps[1]} ${fps[2]}" +
            taps.map { "TAP ${it.key} ${it.x} ${it.y}" }).joinToString("\n")
        // Só grava se o motor aceitar o perfil (ex.: máximo de 24 teclas).
        val err = try { ServiceHub.service?.setProfile(text, size.first, size.second) ?: "" } catch (t: Throwable) { t.message ?: "erro" }
        if (err.isEmpty()) ProfileStore.save(ctx, text)
        Toast.makeText(ctx, err.ifEmpty { "Salvo" }, Toast.LENGTH_SHORT).show()
    }
}
