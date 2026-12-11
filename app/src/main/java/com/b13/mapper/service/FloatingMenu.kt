package com.b13.mapper.service

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.*
import android.widget.*
import com.b13.mapper.profile.ProfileStore
import com.b13.mapper.profile.ScreenSize

/** Menu flutuante: adiciona, arrasta e remove teclas e ajusta a visão FPS. */
class FloatingMenu(private val ctx: Context, private val onOpened: () -> Unit) {
    // key "WASD" = joystick, "MIRA" = ponto da visão FPS; extra guarda o resto da linha.
    private class Tap(var key: String, var x: Float, var y: Float, var size: Int = 110,
                      val extra: List<String> = emptyList(), var view: View? = null,
                      var delayMs: Int = 0)

    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val size = ScreenSize.landscape(ctx)
    private val taps = mutableListOf<Tap>()
    private var toggle = "F1"
    private val fps = floatArrayOf(1f, 1f, 0f) // sensi X, sensi Y, aceleração
    private var bubble: View? = null
    private var root: FrameLayout? = null
    private val actions = mutableListOf<View>() // botões X e engrenagem
    private var config: View? = null

    private var waiting: Runnable? = null
    private var prompt: View? = null

    fun show() {
        if (bubble != null) return
        val b = ImageView(ctx).apply {
            setImageResource(com.b13.mapper.R.drawable.dog)
            contentDescription = "Menu DOG MAUSE PRO"
            setOnClickListener { if (root == null) open() }
        }
        wm.addView(b, params(20, 120).apply { width = 110; height = 110 })
        bubble = b
    }

    fun hide() {
        val editing = root != null
        stopCapture()
        root?.let { wm.removeView(it) }
        root = null
        bubble?.let { wm.removeView(it) }
        bubble = null
        if (editing) applyProfile(ProfileStore.load(ctx))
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

    private fun card(color: Int) = GradientDrawable().apply {
        cornerRadius = 28f
        setColor(color)
        setStroke(2, Color.rgb(55, 65, 81))
    }

    /** Título de seção do painel lateral. */
    private fun section(box: LinearLayout, title: String) = box.addView(TextView(ctx).apply {
        text = title
        textSize = 13f
        setTextColor(Color.rgb(156, 163, 175))
        setPadding(4, 28, 4, 10)
    })

    private fun button(text: String, click: () -> Unit) = Button(ctx).apply {
        this.text = text
        isAllCaps = false
        setTextColor(Color.rgb(229, 231, 235))
        background = card(Color.rgb(59, 130, 166))
        setOnClickListener { click() }
    }

    /** Espera o próximo botão do mouse ou do teclado. Cancelar é pelo toque do dedo. */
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

    private fun capture(done: (String) -> Unit) {
        val layer = root ?: return
        stopCapture()
        try { ServiceHub.service?.captureKey(1) ?: return } catch (_: Throwable) { return }
        val ask = button("Aperte o botão do mouse ou a tecla\n(toque com o dedo aqui para cancelar)") { stopCapture() }
        layer.addView(ask, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        prompt = ask
        val poll = object : Runnable {
            override fun run() {
                val key = try { ServiceHub.service?.captureKey(0) ?: "" } catch (_: Throwable) { "" }
                if (key.isEmpty()) {
                    layer.postDelayed(this, 50)
                } else {
                    stopCapture()
                    done(key)
                }
            }
        }
        waiting = poll
        layer.postDelayed(poll, 50)
    }

    private fun stopCapture() {
        waiting?.let { root?.removeCallbacks(it) }
        waiting = null
        prompt?.let { root?.removeView(it) }
        prompt = null
        try { ServiceHub.service?.captureKey(2) } catch (_: Throwable) {}
    }

    private fun applyProfile(text: String): String = try {
        ServiceHub.service?.setProfile(text, size.first, size.second) ?: ""
    } catch (t: Throwable) {
        t.message ?: "erro"
    }

    private fun open() {
        load()
        // Durante a edição o motor fica sem toques, mira e joystick: o jogo não se mexe.
        applyProfile(ProfileStore.load(ctx).lines().filterNot { word(it) in listOf("TAP", "LOOK", "STICK") }.joinToString("\n"))
        // Camada de tela cheia que segura todos os toques enquanto o menu está aberto.
        val layer = FrameLayout(ctx).apply {
            setBackgroundColor(Color.argb(60, 0, 0, 0))
            isClickable = true
        }
        root = layer
        actions.clear()
        config = null
        taps.forEach { marker(it) }
        val bar = LinearLayout(ctx).apply {
            setPadding(10, 10, 10, 10)
            background = card(Color.rgb(31, 41, 55))
        }
        bar.addView(button("✕ Sair") { close() })
        bar.addView(button("＋ Adicionar componente") { components() })
        bar.addView(button("✓ Salvar") { save() })
        layer.addView(bar, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        wm.addView(layer, params(0, 0).apply { width = size.first; height = size.second })
        onOpened() // recoloca a seta do mouse por cima do menu
    }

    private fun components() {
        val layer = root ?: return
        clearActions()
        closeConfig()
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 24, 32, 24)
            isClickable = true
            background = card(Color.rgb(17, 24, 39))
        }
        section(box, "Escolha o que colocar na tela")
        val row = LinearLayout(ctx)
        fun item(icon: String, name: String, add: () -> Unit) {
            val cell = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(24, 24, 24, 24)
                background = card(Color.rgb(31, 41, 55))
                setOnClickListener { closeConfig(); add() }
            }
            cell.addView(Mark(Tap(icon, 0f, 0f)), LinearLayout.LayoutParams(120, 120))
            cell.addView(TextView(ctx).apply { text = name; setTextColor(Color.WHITE); gravity = Gravity.CENTER })
            row.addView(cell, LinearLayout.LayoutParams(220, -2).apply { setMargins(10, 0, 10, 0) })
        }
        fun put(t: Tap) { taps.add(t); marker(t); select(t) }
        item("●", "Toque") { capture { put(Tap(it, 0.5f, 0.5f)) } }
        item("WASD", "Joystick") {
            if (taps.none { it.key == "WASD" }) put(Tap("WASD", 0.2f, 0.65f, (0.4f * size.second).toInt(), listOf("W", "S", "A", "D")))
        }
        item("MIRA", "Visão FPS") {
            val mira = taps.firstOrNull { it.key == "MIRA" }
            if (mira != null) select(mira)
            else put(Tap("MIRA", 0.68f, 0.45f, extra = listOf("0.20", "1.0")))
        }
        box.addView(row)
        box.addView(button("Fechar") { closeConfig() })
        layer.addView(box, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        config = box
    }

    /** Desenho das keymaps: joystick com setas e alças, mira e botão de toque. */
    private inner class Mark(val t: Tap) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: Canvas) {
            val h = width / 2f
            val dot = width * 0.06f
            val r = h - dot
            fun paint(color: Int, stroke: Float = 0f) = p.apply {
                this.color = color
                style = if (stroke > 0) Paint.Style.STROKE else Paint.Style.FILL
                strokeWidth = stroke
            }
            val blue = Color.rgb(59, 130, 166)
            val light = Color.rgb(229, 231, 235)
            c.drawCircle(h, h, r, paint(Color.argb(120, 17, 24, 39)))
            c.drawCircle(h, h, r, paint(if (t.key == "WASD") light else blue, 4f))
            when (t.key) {
                "WASD" -> {
                    c.drawCircle(h, h, r * 0.12f, paint(blue, 5f))
                    for (i in 0..3) {
                        c.save()
                        c.rotate(i * 90f, h, h)
                        val tri = Path().apply {
                            moveTo(h, h - r * 0.68f); lineTo(h - r * 0.17f, h - r * 0.34f)
                            lineTo(h + r * 0.17f, h - r * 0.34f); close()
                        }
                        c.drawPath(tri, paint(blue, 5f))
                        c.drawCircle(h, h - r, dot, paint(blue))
                        c.restore()
                    }
                }
                "MIRA" -> {
                    c.drawCircle(h, h, r * 0.45f, paint(light, 4f))
                    c.drawLine(h - r * 0.75f, h, h + r * 0.75f, h, paint(light, 4f))
                    c.drawLine(h, h - r * 0.75f, h, h + r * 0.75f, paint(light, 4f))
                }
                else -> {
                    c.drawCircle(h, h, r * 0.78f, paint(blue, 2f))
                    paint(light).textAlign = Paint.Align.CENTER
                    p.textSize = width * 0.2f
                    c.drawText(t.key.removePrefix("MOUSE_"), h, h + p.textSize / 3, p)
                }
            }
        }
    }

    private fun word(line: String) = line.trim().split(Regex("\\s+"))[0].uppercase()

    private fun clearActions() {
        actions.forEach { root?.removeView(it) }
        actions.clear()
    }

    private fun closeConfig() {
        config?.let { root?.removeView(it) }
        config = null
    }

    /** Mostra os botõezinhos de excluir e configurar ao lado da tecla. */
    private fun select(t: Tap) {
        val layer = root ?: return
        clearActions()
        closeConfig()
        val d = 72
        val cx = (t.x * size.first).toInt()
        val cy = (t.y * size.second).toInt()
        val half = if (t.key == "MIRA") 55 else t.size / 2
        val top = (cy - half - d).coerceIn(0, size.second - d)
        fun mini(icon: String, color: Int, x: Int, click: () -> Unit) {
            val b = Button(ctx).apply {
                text = icon
                textSize = 14f
                setPadding(0, 0, 0, 0)
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }
                setOnClickListener { click() }
            }
            layer.addView(b, FrameLayout.LayoutParams(d, d).apply {
                leftMargin = x.coerceIn(0, size.first - d)
                topMargin = top
            })
            actions.add(b)
        }
        mini("✕", Color.rgb(214, 69, 69), cx - d - 8) {
            taps.remove(t)
            layer.removeView(t.view)
            clearActions()
        }
        mini("⚙", Color.rgb(90, 96, 160), cx + 8) { openConfig(t) }
    }

    private fun openConfig(t: Tap) {
        val layer = root ?: return
        clearActions()
        closeConfig()
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 24, 32, 24)
            isClickable = true
            background = card(Color.rgb(31, 41, 55))
        }
        val title = TextView(ctx).apply { setTextColor(Color.WHITE); textSize = 16f }
        box.addView(title)
        if (t.key == "MIRA") {
            title.text = "Visão FPS"
            box.addView(button("Tecla FPS: $toggle (trocar)") {
                closeConfig()
                capture { toggle = it; openConfig(t) }
            })
            slider(box, "Sensi X", 0, 3f)
            slider(box, "Sensi Y", 1, 3f)
            slider(box, "Aceleração", 2, 3f)
            box.addView(button("Remover visão FPS do keymap") {
                taps.remove(t)
                root?.removeView(t.view)
                closeConfig()
                clearActions()
            })
        } else {
            title.text = "${t.key} · tamanho ${t.size}"
            if (t.key != "WASD") box.addView(button("Trocar tecla") {
                closeConfig()
                capture { k ->
                    t.key = k
                    t.view?.invalidate()
                    openConfig(t)
                }
            })
            if (t.key != "WASD") {
                val delayLabel = TextView(ctx).apply {
                    setTextColor(Color.WHITE)
                    text = "Delay da tecla: ${t.delayMs} ms"
                }
                box.addView(delayLabel)
                box.addView(SeekBar(ctx).apply {
                    max = 100 // 0 a 500 ms, de 5 em 5
                    progress = t.delayMs / 5
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(s: SeekBar?, v: Int, user: Boolean) {
                            if (!user) return
                            t.delayMs = v * 5
                            delayLabel.text = "Delay da tecla: ${t.delayMs} ms"
                        }
                        override fun onStartTrackingTouch(s: SeekBar?) {}
                        override fun onStopTrackingTouch(s: SeekBar?) {}
                    })
                })
            }
            if (t.key != "WASD") box.addView(SeekBar(ctx).apply {
                max = 300
                progress = t.size - 60
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, v: Int, user: Boolean) {
                        if (!user) return
                        t.size = v + 60
                        title.text = "${t.key} · tamanho ${t.size}"
                        place(t)
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            })
        }
        box.addView(button("OK") { closeConfig() })
        val scroll = ScrollView(ctx).apply { addView(box) }
        layer.addView(scroll, FrameLayout.LayoutParams(size.first * 2 / 5, -2, Gravity.CENTER))
        config = scroll
    }

    /** Círculo arrastável; tocar nele abre o tamanho e a opção de remover. */
    private fun marker(t: Tap) {
        val v = Mark(t)
        var resizing = false
        v.setOnTouchListener { _, e ->
            val dist = kotlin.math.hypot(e.rawX - t.x * size.first, e.rawY - t.y * size.second)
            if (e.action == MotionEvent.ACTION_DOWN) {
                clearActions(); closeConfig()
                resizing = t.key == "WASD" && dist > t.size * 0.35f // pegou uma bolinha
            }
            if (e.action == MotionEvent.ACTION_MOVE) {
                if (resizing) {
                    t.size = (dist * 2).toInt().coerceIn(160, size.second * 9 / 10)
                } else {
                    t.x = (e.rawX / size.first).coerceIn(0f, 1f)
                    t.y = (e.rawY / size.second).coerceIn(0f, 1f)
                }
                place(t)
            }
            if (e.action == MotionEvent.ACTION_UP) select(t)
            true
        }
        t.view = v
        root?.addView(v, 0)
        place(t)
    }

    private fun place(t: Tap) {
        val v = t.view ?: return
        v.layoutParams = FrameLayout.LayoutParams(t.size, t.size).apply {
            leftMargin = (t.x * size.first).toInt() - t.size / 2
            topMargin = (t.y * size.second).toInt() - t.size / 2
        }
    }

    private fun close() {
        stopCapture()
        root?.let { wm.removeView(it) }
        root = null
        applyProfile(ProfileStore.load(ctx)) // devolve o perfil salvo ao motor
    }

    private fun load() {
        taps.clear()
        ProfileStore.load(ctx).lines().forEach { line ->
            val t = line.substringBefore('#').trim().split(Regex("\\s+"))
            fun n(i: Int) = t[i].toFloatOrNull() ?: 0.5f
            val px = line.substringAfter("#size=", "").trim().toIntOrNull() ?: 110
            when (t[0].uppercase()) {
                "TAP" -> if (t.size == 4 || t.size == 5)
                    taps.add(Tap(t[1], n(2), n(3), px, delayMs = if (t.size == 5) (n(4).toInt()) else 0))
                "STICK" -> if (t.size == 8)
                    taps.add(Tap("WASD", n(5), n(6), (n(7) * 2 * size.second).toInt(), t.subList(1, 5)))
                "LOOK" -> if (t.size == 5) taps.add(Tap("MIRA", n(1), n(2), extra = t.subList(3, 5)))
                "TOGGLE" -> if (t.size == 2) toggle = t[1]
                "FPS" -> if (t.size == 4) for (i in 0..2) fps[i] = t[i + 1].toFloatOrNull() ?: fps[i]
            }
        }
    }

    private fun save() {
        val kept = ProfileStore.load(ctx).lines().filterNot {
            word(it) in listOf("TAP", "STICK", "LOOK", "TOGGLE", "FPS")
        }
        val lines = taps.map {
            when (it.key) {
                "WASD" -> "STICK ${it.extra.joinToString(" ")} ${it.x} ${it.y} ${(it.size / 2f / size.second).coerceIn(0.01f, 1f)}"
                "MIRA" -> "LOOK ${it.x} ${it.y} ${it.extra[0]} 1.0"
                else -> "TAP ${it.key} ${it.x} ${it.y} ${it.delayMs} #size=${it.size}"
            }
        }
        val text = (kept + "TOGGLE $toggle" + "FPS ${fps[0]} ${fps[1]} ${fps[2]}" + lines).joinToString("\n")
        // Só grava se o motor aceitar o perfil (ex.: máximo de 24 teclas).
        val err = applyProfile(text)
        if (err.isEmpty()) ProfileStore.save(ctx, text)
        Toast.makeText(ctx, err.ifEmpty { "Salvo" }, Toast.LENGTH_SHORT).show()
        if (err.isEmpty()) close()
    }
}
