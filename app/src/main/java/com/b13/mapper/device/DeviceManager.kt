package com.b13.mapper.device

import android.content.Context
import android.hardware.input.InputManager
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.b13.mapper.data.DeviceInfo
import com.b13.mapper.data.DeviceType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Reconhecimento REAL via InputDevice / InputManager.
 * Nada aqui é simulado: se o dispositivo não estiver em InputDevice.getDeviceIds(),
 * ele não aparece na lista.
 */
class DeviceManager(private val context: Context) : InputManager.InputDeviceListener {

    private val inputManager = context.getSystemService(Context.INPUT_SERVICE) as InputManager
    private val _devices = MutableStateFlow<List<DeviceInfo>>(emptyList())
    val devices: StateFlow<List<DeviceInfo>> = _devices

    private val _lastEvent = MutableStateFlow("Nenhum evento ainda. Pressione uma tecla ou botão.")
    val lastEvent: StateFlow<String> = _lastEvent

    // Estado dos analógicos por deviceId
    private val analogState = mutableMapOf<Int, Pair<Float, Float>>()

    fun start() {
        inputManager.registerInputDeviceListener(this, null)
        refresh()
    }
    fun stop() { inputManager.unregisterInputDeviceListener(this) }

    fun refresh() {
        // IntArray NÃO tem mapNotNull no stdlib do Kotlin — converter para List<Int> primeiro.
        _devices.value = InputDevice.getDeviceIds().toList().mapNotNull { id ->
            InputDevice.getDevice(id)?.let { toInfo(it) }
        }.sortedBy { it.name }
    }

    private fun toInfo(d: InputDevice): DeviceInfo {
        val src = d.sources
        val isMouse = src and InputDevice.SOURCE_MOUSE == InputDevice.SOURCE_MOUSE
        val isKeyboard = src and InputDevice.SOURCE_KEYBOARD == InputDevice.SOURCE_KEYBOARD
        val isGamepad = src and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD
        val isJoystick = src and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK
        val isBt = d.name.contains("bluetooth", true) || d.descriptor.contains("bluetooth", true)
        val type = when {
            isGamepad || isJoystick -> if (isBt) DeviceType.GAMEPAD_BT else DeviceType.GAMEPAD_USB
            isMouse -> if (isBt) DeviceType.MOUSE_BT else DeviceType.MOUSE_USB
            isKeyboard -> if (isBt) DeviceType.KEYBOARD_BT else DeviceType.KEYBOARD_USB
            else -> DeviceType.UNKNOWN
        }
        val (ax, ay) = analogState[d.id] ?: (0f to 0f)
        return DeviceInfo(
            id = d.id, name = d.name.ifBlank { "Dispositivo ${d.id}" },
            type = type, vendorId = d.vendorId, productId = d.productId,
            sources = src, analogX = ax, analogY = ay,
            lastSeenButtons = d.motionRanges.map { it.axis.toString() }
        )
    }

    /** Chamado pela Activity/Service quando chega KeyEvent de um dispositivo físico. */
    fun onKeyEvent(event: KeyEvent): String {
        val label = KeyEvent.keyCodeToString(event.keyCode)
        _lastEvent.value = "${event.device?.name ?: "?"} · $label · ${if (event.action == KeyEvent.ACTION_DOWN) "pressionado" else "solto"}"
        refresh()
        return label
    }

    fun onMotionEvent(event: MotionEvent): String {
        val x = event.getAxisValue(MotionEvent.AXIS_X)
        val y = event.getAxisValue(MotionEvent.AXIS_Y)
        analogState[event.deviceId] = x to y
        _lastEvent.value = "${event.device?.name ?: "?"} · analógico X=${"%.2f".format(x)} Y=${"%.2f".format(y)}"
        refresh()
        return _lastEvent.value
    }

    override fun onInputDeviceAdded(deviceId: Int) = refresh()
    override fun onInputDeviceRemoved(deviceId: Int) { analogState.remove(deviceId); refresh() }
    override fun onInputDeviceChanged(deviceId: Int) = refresh()
}
