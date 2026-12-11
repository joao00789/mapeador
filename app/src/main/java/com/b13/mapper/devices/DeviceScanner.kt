package com.b13.mapper.devices

import android.content.Context
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.runtime.mutableStateListOf
import com.b13.mapper.engine.NativeEngine

enum class DeviceKind(val label: String) {
    KEYBOARD("Teclado"),
    MOUSE("Mouse"),
    GAMEPAD("Controle"),
    JOYSTICK("Joystick")
}

data class AxisInfo(val name: String, val min: Float, val max: Float, val flat: Float)

data class PhysicalDevice(
    val id: Int,
    val name: String,
    val kinds: Set<DeviceKind>,
    val vendorId: Int,
    val productId: Int,
    val buttons: List<String>,
    val axes: List<AxisInfo>
)

/**
 * Lista os dispositivos de entrada físicos via InputDevice/InputManager e reage a
 * conexão/desconexão em tempo real.
 *
 * Observação: a API pública não informa se o dispositivo é USB ou Bluetooth.
 * Essa identificação será feita na fase 2 (leitura de /proc/bus/input/devices via Shizuku).
 */
class DeviceScanner(context: Context) : InputManager.InputDeviceListener {
    private val inputManager = context.getSystemService(Context.INPUT_SERVICE) as InputManager
    private val handler = Handler(Looper.getMainLooper())

    val devices = mutableStateListOf<PhysicalDevice>()

    fun start() {
        inputManager.registerInputDeviceListener(this, handler)
        rescan()
    }

    fun stop() {
        inputManager.unregisterInputDeviceListener(this)
    }

    fun rescan() {
        val found = InputDevice.getDeviceIds().toList().mapNotNull { id ->
            InputDevice.getDevice(id)?.let(::describe)
        }
        devices.clear()
        devices.addAll(found)
    }

    override fun onInputDeviceAdded(deviceId: Int) = rescan()

    override fun onInputDeviceRemoved(deviceId: Int) {
        // Solta teclas presas do dispositivo que sumiu (evita tecla "travada").
        NativeEngine.onDeviceRemoved(deviceId)
        rescan()
    }

    override fun onInputDeviceChanged(deviceId: Int) = rescan()

    private fun describe(d: InputDevice): PhysicalDevice? {
        if (d.isVirtual) return null
        val s = d.sources
        fun has(mask: Int) = (s and mask) == mask

        val kinds = linkedSetOf<DeviceKind>()
        if (has(InputDevice.SOURCE_KEYBOARD) && d.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC) {
            kinds += DeviceKind.KEYBOARD
        }
        if (has(InputDevice.SOURCE_MOUSE)) kinds += DeviceKind.MOUSE
        if (has(InputDevice.SOURCE_GAMEPAD)) kinds += DeviceKind.GAMEPAD
        if (has(InputDevice.SOURCE_JOYSTICK)) kinds += DeviceKind.JOYSTICK
        if (kinds.isEmpty()) return null

        val buttons = if (DeviceKind.GAMEPAD in kinds || DeviceKind.JOYSTICK in kinds) {
            val codes = GAMEPAD_KEYS.toIntArray()
            val present = d.hasKeys(*codes)
            codes.filterIndexed { i, _ -> present[i] }.map { KeyEvent.keyCodeToString(it).removePrefix("KEYCODE_") }
        } else {
            emptyList()
        }

        val axes = d.motionRanges
            .filter { (it.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK }
            .map { AxisInfo(MotionEvent.axisToString(it.axis).removePrefix("AXIS_"), it.min, it.max, it.flat) }

        return PhysicalDevice(d.id, d.name ?: "Dispositivo ${d.id}", kinds, d.vendorId, d.productId, buttons, axes)
    }

    companion object {
        private val GAMEPAD_KEYS = listOf(
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2,
            KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR,
            KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT,
            KeyEvent.KEYCODE_BUTTON_MODE,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT
        )
    }
}
