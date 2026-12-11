package com.b13.mapper

import android.os.Bundle
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.b13.mapper.devices.DeviceScanner
import com.b13.mapper.engine.NativeEngine
import com.b13.mapper.input.TestState
import com.b13.mapper.service.MapperState
import com.b13.mapper.shizuku.ShizukuManager
import com.b13.mapper.ui.B13App
import com.b13.mapper.ui.B13Theme

class MainActivity : ComponentActivity() {
    private lateinit var shizuku: ShizukuManager
    private lateinit var scanner: DeviceScanner
    private val test = TestState()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val dm = resources.displayMetrics
        NativeEngine.init(dm.widthPixels, dm.heightPixels)

        shizuku = ShizukuManager(this)
        scanner = DeviceScanner(this)

        setContent {
            B13Theme {
                B13App(shizuku = shizuku, scanner = scanner, test = test)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        shizuku.start()
        scanner.start()
    }

    override fun onResume() {
        super.onResume()
        shizuku.refresh() // usuário pode ter voltado do app Shizuku
        MapperState.resumeTick++ // reavalia permissões (sobreposição/notificação)
    }

    override fun onStop() {
        test.active = false
        scanner.stop()
        shizuku.stop()
        super.onStop()
    }

    private fun isPhysical(e: InputEvent): Boolean = e.device?.isVirtual == false

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (test.active && e.keyCode != KeyEvent.KEYCODE_BACK && isPhysical(e)) {
            test.onKey(e)
            return true
        }
        return super.dispatchKeyEvent(e)
    }

    override fun dispatchGenericMotionEvent(e: MotionEvent): Boolean {
        if (test.active && isPhysical(e) && test.onMotion(e)) return true
        return super.dispatchGenericMotionEvent(e)
    }

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (test.active && (e.source and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE) {
            test.onTouchObserve(e)
        }
        return super.dispatchTouchEvent(e)
    }
}
