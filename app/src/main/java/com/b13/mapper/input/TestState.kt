package com.b13.mapper.input

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.b13.mapper.engine.NativeEngine
import kotlin.math.abs

/** Estado da tela "Teste": recebe eventos reais da Activity e passa pelo motor C++. */
class TestState {
    var active by mutableStateOf(false)

    var deadzone by mutableFloatStateOf(0.15f)
    var sensitivity by mutableFloatStateOf(1.0f)

    var leftRaw by mutableStateOf(Offset.Zero)
    var leftOut by mutableStateOf(Offset.Zero)
    var rightRaw by mutableStateOf(Offset.Zero)
    var rightOut by mutableStateOf(Offset.Zero)

    var keysDown by mutableIntStateOf(0)
    var repeatsIgnored by mutableIntStateOf(0)
    var mousePos by mutableStateOf(Offset.Zero)

    val lines = mutableStateListOf<String>()

    fun log(text: String) {
        lines.add(0, text)
        while (lines.size > MAX_LINES) lines.removeAt(lines.lastIndex)
    }

    fun clear() {
        lines.clear()
        repeatsIgnored = 0
    }

    fun onKey(e: KeyEvent) {
        if (e.action == KeyEvent.ACTION_MULTIPLE) return
        val down = e.action == KeyEvent.ACTION_DOWN
        val changed = NativeEngine.onKey(e.deviceId, e.keyCode, down)
        keysDown = NativeEngine.keysDown()
        if (!changed) {
            if (down) repeatsIgnored++
            return
        }
        val name = KeyEvent.keyCodeToString(e.keyCode).removePrefix("KEYCODE_")
        log("${if (down) "↓" else "↑"} $name · ${e.device?.name ?: "?"}")
    }

    /** Retorna true se o evento foi consumido. */
    fun onMotion(e: MotionEvent): Boolean {
        val joystick = (e.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
        if (joystick && e.action == MotionEvent.ACTION_MOVE) {
            val dev = e.device
            val lx = e.getAxisValue(MotionEvent.AXIS_X)
            val ly = e.getAxisValue(MotionEvent.AXIS_Y)
            val useZ = dev?.getMotionRange(MotionEvent.AXIS_Z, e.source) != null
            val rx = e.getAxisValue(if (useZ) MotionEvent.AXIS_Z else MotionEvent.AXIS_RX)
            val ry = e.getAxisValue(if (useZ) MotionEvent.AXIS_RZ else MotionEvent.AXIS_RY)
            leftRaw = Offset(lx, ly)
            rightRaw = Offset(rx, ry)
            val l = NativeEngine.processStick(lx, ly, deadzone, sensitivity)
            val r = NativeEngine.processStick(rx, ry, deadzone, sensitivity)
            leftOut = Offset(l.first, l.second)
            rightOut = Offset(r.first, r.second)
            return true
        }

        val mouse = (e.source and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE
        if (mouse) {
            when (e.actionMasked) {
                MotionEvent.ACTION_SCROLL -> {
                    val v = e.getAxisValue(MotionEvent.AXIS_VSCROLL)
                    val h = e.getAxisValue(MotionEvent.AXIS_HSCROLL)
                    if (abs(v) > 0f) log("Rolagem vertical ${if (v > 0) "↑" else "↓"} (${v})")
                    if (abs(h) > 0f) log("Rolagem horizontal (${h})")
                    return true
                }
                MotionEvent.ACTION_HOVER_MOVE -> {
                    mousePos = Offset(e.x, e.y)
                    return true
                }
            }
        }
        return false
    }

    /** Apenas observa (não consome) toques vindos de mouse para registrar os botões. */
    fun onTouchObserve(e: MotionEvent) {
        if (e.pointerCount == 0 || e.getToolType(0) != MotionEvent.TOOL_TYPE_MOUSE) return
        mousePos = Offset(e.x, e.y)
        val names = buildList {
            if (e.buttonState and MotionEvent.BUTTON_PRIMARY != 0) add("esquerdo")
            if (e.buttonState and MotionEvent.BUTTON_SECONDARY != 0) add("direito")
            if (e.buttonState and MotionEvent.BUTTON_TERTIARY != 0) add("meio")
        }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> log("↓ Mouse botão ${names.joinToString("+").ifEmpty { "?" }}")
            MotionEvent.ACTION_UP -> log("↑ Mouse botão solto")
        }
    }

    companion object {
        private const val MAX_LINES = 60
    }
}
