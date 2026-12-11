package com.b13.mapper.data

import java.util.UUID

enum class DeviceType { MOUSE_USB, MOUSE_BT, KEYBOARD_USB, KEYBOARD_BT, GAMEPAD_BT, GAMEPAD_USB, JOYSTICK, UNKNOWN }
enum class InputKind { KEY, MOUSE_BUTTON, GAMEPAD_BUTTON, ANALOG }
enum class ActionType { TAP, HOLD, SWIPE, ANALOG_MOVE }

/** Componentes do editor de keymap, como no editor do vídeo de referência. */
enum class ComponentType {
    TOQUE, DESLIZAR, ROLAR_MOUSE, MACRO, JOYSTICK, VISAO_FPS, OLHAR_LIVRE, SELECAO_MOUSE
}

data class DeviceInfo(
    val id: Int,
    val name: String,
    val type: DeviceType,
    val vendorId: Int = 0,
    val productId: Int = 0,
    val connected: Boolean = true,
    val sources: Int = 0,
    val lastSeenButtons: List<String> = emptyList(),
    val analogX: Float = 0f,
    val analogY: Float = 0f,
)

data class HudButton(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val keyCode: Int? = null,          // KeyEvent.KEYCODE_*
    val mouseButton: Int? = null,      // MotionEvent.BUTTON_PRIMARY etc
    val gamepadButton: Int? = null,
    val x: Float,                      // 0..1 relativo à tela
    val y: Float,
    val sizeDp: Float = 64f,
    val opacity: Float = 0.8f,
    val action: ActionType = ActionType.HOLD,
    val holdMs: Long = 0L,
    val componentType: ComponentType = ComponentType.TOQUE,
)

data class AnalogStick(
    val id: String = UUID.randomUUID().toString(),
    val label: String = "Analógico",
    val x: Float,
    val y: Float,
    val sizeDp: Float = 120f,
    val sensitivity: Float = 1.0f,     // 0.2 .. 3.0
    val deadZone: Float = 0.15f,       // 0 .. 0.5
    val opacity: Float = 0.8f,
    val axisX: Int = 0, // MotionEvent.AXIS_X
    val axisY: Int = 1, // MotionEvent.AXIS_Y
)

data class GameProfile(
    val id: String = UUID.randomUUID().toString(),
    val gameName: String,
    val packageName: String,
    val buttons: List<HudButton> = defaultButtons(),
    val analog: AnalogStick? = AnalogStick(x = 0.15f, y = 0.75f),
    val mouseSensitivity: Float = 1.0f,
    val analogSensitivity: Float = 1.0f,
    val globalOpacity: Float = 0.85f,
    val vibration: Boolean = false,
    // Visão FPS (mira com o mouse), como no editor do vídeo
    val fpsSensH: Float = 350f,
    val fpsSensV: Float = 350f,
    val fpsAccel: Float = 0f,
    val fpsAntiFreeze: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    companion object {
        fun defaultButtons() = listOf(
            HudButton(label = "TIRO", keyCode = android.view.KeyEvent.KEYCODE_F, x = 0.82f, y = 0.72f, sizeDp = 72f, action = ActionType.HOLD, componentType = ComponentType.TOQUE),
            HudButton(label = "PULO", keyCode = android.view.KeyEvent.KEYCODE_SPACE, x = 0.88f, y = 0.55f),
            HudButton(label = "AGACHAR", keyCode = android.view.KeyEvent.KEYCODE_C, x = 0.72f, y = 0.82f),
            HudButton(label = "CORRER", keyCode = android.view.KeyEvent.KEYCODE_SHIFT_LEFT, x = 0.30f, y = 0.55f),
            HudButton(label = "INTERAGIR", keyCode = android.view.KeyEvent.KEYCODE_E, x = 0.68f, y = 0.62f),
            HudButton(label = "RECARREGAR", keyCode = android.view.KeyEvent.KEYCODE_R, x = 0.82f, y = 0.38f, sizeDp = 56f),
            HudButton(label = "VISÃO FPS", keyCode = null, x = 0.5f, y = 0.5f, sizeDp = 96f, componentType = ComponentType.VISAO_FPS),
        )
    }
}

data class GameInfo(val name: String, val packageName: String, val iconLabel: String = "")
