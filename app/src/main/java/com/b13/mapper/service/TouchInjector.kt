package com.b13.mapper.service

import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import java.lang.reflect.Method

/**
 * Injeta toques multitoque via InputManager.injectInputEvent (API oculta).
 * Só funciona em processo com permissão INJECT_EVENTS (shell/root via Shizuku).
 */
class TouchInjector {
    private val target: Any
    private val method: Method
    private val threeArgs: Boolean

    private val pointers = LinkedHashMap<Int, FloatArray>()
    private var downTime = 0L

    init {
        var found: Triple<Any, Method, Boolean>? = null
        val errors = StringBuilder()
        for (cn in listOf("android.hardware.input.InputManagerGlobal", "android.hardware.input.InputManager")) {
            if (found != null) break
            try {
                val cls = Class.forName(cn)
                val get = cls.getDeclaredMethod("getInstance")
                get.isAccessible = true
                val inst = get.invoke(null) ?: continue
                try {
                    val m = cls.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
                    m.isAccessible = true
                    found = Triple(inst, m, false)
                } catch (e: NoSuchMethodException) {
                    val m = cls.getMethod(
                        "injectInputEvent", InputEvent::class.java,
                        Int::class.javaPrimitiveType, Int::class.javaPrimitiveType
                    )
                    m.isAccessible = true
                    found = Triple(inst, m, true)
                }
            } catch (t: Throwable) {
                errors.append(cn).append(": ").append(t.javaClass.simpleName).append(' ').append(t.message).append("; ")
            }
        }
        val f = found ?: throw IllegalStateException("injectInputEvent indisponível ($errors)")
        target = f.first
        method = f.second
        threeArgs = f.third
    }

    /** type: 0 = toque, 1 = move, 2 = solta. */
    fun apply(type: Int, id: Int, x: Float, y: Float) {
        when (type) {
            0 -> {
                if (pointers.containsKey(id)) {
                    pointers[id] = floatArrayOf(x, y)
                    send(MotionEvent.ACTION_MOVE)
                    return
                }
                val first = pointers.isEmpty()
                if (first) downTime = SystemClock.uptimeMillis()
                pointers[id] = floatArrayOf(x, y)
                val index = pointers.keys.indexOf(id)
                send(
                    if (first) MotionEvent.ACTION_DOWN
                    else MotionEvent.ACTION_POINTER_DOWN or (index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
                )
            }
            1 -> {
                if (!pointers.containsKey(id)) return
                pointers[id] = floatArrayOf(x, y)
                send(MotionEvent.ACTION_MOVE)
            }
            2 -> {
                if (!pointers.containsKey(id)) return
                val index = pointers.keys.indexOf(id)
                val last = pointers.size == 1
                send(
                    if (last) MotionEvent.ACTION_UP
                    else MotionEvent.ACTION_POINTER_UP or (index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
                )
                pointers.remove(id)
            }
        }
    }

    /** Segurança: solta qualquer dedo que tenha ficado preso. */
    fun releaseAll() {
        for (id in pointers.keys.toList()) apply(2, id, 0f, 0f)
    }

    private fun send(action: Int) {
        val n = pointers.size
        val props = arrayOfNulls<MotionEvent.PointerProperties>(n)
        val coords = arrayOfNulls<MotionEvent.PointerCoords>(n)
        var i = 0
        for ((id, p) in pointers) {
            props[i] = MotionEvent.PointerProperties().apply {
                this.id = id
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
            coords[i] = MotionEvent.PointerCoords().apply {
                x = p[0]
                y = p[1]
                pressure = 1f
                size = 1f
            }
            i++
        }
        val now = SystemClock.uptimeMillis()
        @Suppress("UNCHECKED_CAST")
        val ev = MotionEvent.obtain(
            downTime, now, action, n,
            props as Array<MotionEvent.PointerProperties>,
            coords as Array<MotionEvent.PointerCoords>,
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
        )
        try {
            if (threeArgs) method.invoke(target, ev, 0, -1) else method.invoke(target, ev, 0)
        } finally {
            ev.recycle()
        }
    }
}
