package com.b13.mapper.engine

import android.view.KeyEvent
import android.view.MotionEvent
import com.b13.mapper.data.GameProfile
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Motor de entrada: tecla/botão físico -> ação na tela.
 * - Anti-duplicata: ignora ACTION_DOWN repetido (repeatCount > 0) e rastreia teclas pressionadas.
 * - Zona morta: analógico abaixo do limiar é ignorado.
 * - Desconexão: clearPressed() solta tudo quando o dispositivo some.
 */
class InputEngine {

    private val pressedKeys = mutableSetOf<Int>()
    private val pressedMouse = mutableSetOf<Int>()

    var activeProfile: GameProfile? = null
    var mappingEnabled: Boolean = false

    /** Retorna o botão do HUD correspondente à tecla, ou null. */
    fun buttonForKey(keyCode: Int) =
        activeProfile?.buttons?.firstOrNull { it.keyCode == keyCode }

    fun buttonForMouse(button: Int) =
        activeProfile?.buttons?.firstOrNull { it.mouseButton == button }

    fun buttonForGamepad(button: Int) =
        activeProfile?.buttons?.firstOrNull { it.gamepadButton == button }

    /** true se este DOWN deve gerar ação (não é repetição). */
    fun onKeyDown(keyCode: Int): Boolean {
        if (!mappingEnabled) return false
        if (pressedKeys.contains(keyCode)) return false // anti-duplicata
        pressedKeys.add(keyCode)
        return buttonForKey(keyCode) != null
    }
    fun onKeyUp(keyCode: Int): Boolean {
        val was = pressedKeys.remove(keyCode)
        return was && buttonForKey(keyCode) != null
    }

    fun onMouseDown(button: Int): Boolean {
        if (!mappingEnabled || pressedMouse.contains(button)) return false
        pressedMouse.add(button); return buttonForMouse(button) != null
    }
    fun onMouseUp(button: Int): Boolean = pressedMouse.remove(button)

    /** Analógico físico -> vetor normalizado, com zona morta e sensibilidade. */
    fun analogVector(rawX: Float, rawY: Float, deadZone: Float, sensitivity: Float): Pair<Float, Float>? {
        val mag = hypot(rawX, rawY)
        if (mag < deadZone) return null
        val scale = ((mag - deadZone) / (1f - deadZone)).coerceIn(0f, 1f) * sensitivity
        return (rawX / mag * scale) to (rawY / mag * scale)
    }

    fun isKeyMapped(keyCode: Int) = buttonForKey(keyCode) != null
    fun clearPressed() { pressedKeys.clear(); pressedMouse.clear() }

    companion object {
        fun keyName(code: Int): String = try { KeyEvent.keyCodeToString(code) } catch (_: Exception) { "KEY_$code" }
        fun mouseName(button: Int): String = when (button) {
            MotionEvent.BUTTON_PRIMARY -> "Clique esquerdo"
            MotionEvent.BUTTON_SECONDARY -> "Clique direito"
            MotionEvent.BUTTON_TERTIARY -> "Clique do meio"
            MotionEvent.BUTTON_BACK -> "Botão voltar"
            MotionEvent.BUTTON_FORWARD -> "Botão avançar"
            else -> "Botão $button"
        }
    }
}
