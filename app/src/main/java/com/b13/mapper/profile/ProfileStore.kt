package com.b13.mapper.profile

import android.content.Context
import android.util.DisplayMetrics
import android.view.WindowManager
import java.io.File

data class KeyMapMarker(val label: String, val x: Float, val y: Float)

object ProfileStore {
    private const val FILE = "perfil_padrao.txt"

    val DEFAULT = """
# B13 MAPPER PRO - perfil de mapeamento
# Posicoes vao de 0 a 1: x da esquerda para a direita, y de cima para baixo.
# Os valores abaixo sao um ponto de partida. Ajuste para o HUD do seu jogo (em paisagem).
#
# Teclas: A-Z 0-9 F1-F12 SPACE ENTER ESC TAB LSHIFT LCTRL LALT UP DOWN LEFT RIGHT
# Mouse:  MOUSE_LEFT MOUSE_RIGHT MOUSE_MIDDLE MOUSE_SIDE MOUSE_EXTRA
# Controle: PAD_A PAD_B PAD_X PAD_Y PAD_L1 PAD_R1 PAD_L2 PAD_R2 PAD_START PAD_SELECT
#           PAD_THUMBL PAD_THUMBR PAD_UP PAD_DOWN PAD_LEFT PAD_RIGHT
#
# STICK cima baixo esquerda direita  cx cy raio    (analogico de movimento)
# LOOK  cx cy raio sensibilidade                   (area onde a mira gira)
# CURSOR sensibilidade aceleracao                  (cursor proprio)
# MOUSE hz suavizacao                              (taxa do mouse e suavizacao 0 a 0.95)
# FPS sensi_x sensi_y aceleracao                    (visao FPS)
# TOGGLE tecla    alterna MIRA <-> CURSOR
# PAUSE tecla     pausa/retoma e devolve teclado e mouse ao Android
# PAD zona_morta velocidade_da_mira                (analogicos do controle)
# TAP tecla x y [delay_ms modo duracao_ms]   HOLD (padrao), TAP, RELEASE ou BOTH
# HOLD mantém o toque enquanto a tecla estiver pressionada; TAP usa um toque curto
#                 (botoes do mouse so funcionam como TAP no modo MIRA)

STICK W S A D 0.14 0.70 0.12
LOOK 0.68 0.45 0.20 1.0
CURSOR 1.0 0.0
MOUSE 120 0.0
FPS 1.0 1.0 0.0
TOGGLE F1
PAUSE F12
PAD 0.15 900

TAP MOUSE_LEFT 0.86 0.66
TAP MOUSE_RIGHT 0.78 0.52
TAP SPACE 0.93 0.80
TAP C 0.90 0.90
TAP Z 0.84 0.90
TAP LSHIFT 0.30 0.62
TAP E 0.62 0.72
TAP R 0.72 0.88
TAP 1 0.40 0.92
TAP 2 0.46 0.92
TAP 3 0.52 0.92

TAP PAD_R2 0.86 0.66
TAP PAD_L2 0.78 0.52
TAP PAD_A 0.93 0.80
TAP PAD_B 0.90 0.90
TAP PAD_X 0.72 0.88
TAP PAD_Y 0.62 0.72
""".trimIndent() + "\n"

    private fun file(ctx: Context) = File(ctx.filesDir, FILE)

    fun load(ctx: Context): String = try {
        val f = file(ctx)
        if (f.exists()) f.readText() else DEFAULT
    } catch (_: Throwable) {
        DEFAULT
    }

    fun save(ctx: Context, text: String): Boolean = try {
        file(ctx).writeText(text)
        true
    } catch (_: Throwable) {
        false
    }

    fun keyMapMarkers(text: String): List<KeyMapMarker> = text.lineSequence().mapNotNull { line ->
        val fields = line.substringBefore('#').trim().split(Regex("\\s+"))
        if (fields.size < 4 || !fields[0].equals("TAP", ignoreCase = true)) return@mapNotNull null
        val x = fields[2].toFloatOrNull()?.takeIf { it in 0f..1f } ?: return@mapNotNull null
        val y = fields[3].toFloatOrNull()?.takeIf { it in 0f..1f } ?: return@mapNotNull null
        val label = when (fields[1].uppercase()) {
            "NONE" -> "?"
            "MOUSE_LEFT" -> "Mouse 1"
            "MOUSE_RIGHT" -> "Mouse 2"
            "MOUSE_MIDDLE" -> "Mouse 3"
            "MOUSE_SIDE" -> "Mouse 4"
            "MOUSE_EXTRA" -> "Mouse 5"
            else -> fields[1].uppercase()
        }
        KeyMapMarker(label, x, y)
    }.toList()
}

/** Tamanho da tela em paisagem (os jogos de mapeamento rodam deitados). */
object ScreenSize {
    fun landscape(ctx: Context): Pair<Int, Int> {
        val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(dm)
        return maxOf(dm.widthPixels, dm.heightPixels) to minOf(dm.widthPixels, dm.heightPixels)
    }
}
