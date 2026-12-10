package com.b13.mapper

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.lifecycleScope
import com.b13.mapper.device.DeviceManager
import com.b13.mapper.engine.MapperService
import com.b13.mapper.overlay.OverlayService
import com.b13.mapper.profile.ProfileManager
import com.b13.mapper.shizuku.ShizukuManager
import com.b13.mapper.ui.*
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    lateinit var deviceManager: DeviceManager
    lateinit var profileManager: ProfileManager

    private val overlayPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
    private val importLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { lifecycleScope.launch { profileManager.importFromUri(it) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        deviceManager = DeviceManager(this)
        profileManager = ProfileManager(this)
        ShizukuManager.addListener { ShizukuManager.refresh(this) }
        ShizukuManager.refresh(this)
        lifecycleScope.launch { profileManager.load() }

        setContent {
            B13Theme {
                var screen by remember { mutableStateOf(Screen.Home) }
                var mappingOn by remember { mutableStateOf(false) }
                AppNav(
                    screen = screen, onScreen = { screen = it },
                    mappingOn = mappingOn,
                    onToggleMapping = { on ->
                        mappingOn = on
                        if (on) startMapping() else stopMapping()
                    },
                    onImport = { importLauncher.launch("application/json") },
                    onRequestOverlay = { requestOverlay() },
                    onRequestAccessibility = { openAccessibilitySettings() },
                    onConnectShizuku = { ShizukuManager.requestPermission(this, 1001) },
                    onRefreshShizuku = { ShizukuManager.refresh(this) },
                    deviceManager = deviceManager,
                    profileManager = profileManager,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        deviceManager.start(); deviceManager.refresh(); ShizukuManager.refresh(this)
    }
    override fun onPause() { deviceManager.stop(); super.onPause() }

    // Eventos físicos chegam aqui quando o app está em primeiro plano — teste real
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        deviceManager.onKeyEvent(event)
        return super.onKeyDown(keyCode, event)
    }
    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.source and android.view.InputDevice.SOURCE_JOYSTICK == android.view.InputDevice.SOURCE_JOYSTICK ||
            event.source and android.view.InputDevice.SOURCE_MOUSE == android.view.InputDevice.SOURCE_MOUSE) {
            deviceManager.onMotionEvent(event)
        }
        return super.onGenericMotionEvent(event)
    }

    private fun isAccessibilityOn(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        return enabled.contains(ComponentName(this, MapperService::class.java).flattenToString())
    }

    private fun openAccessibilitySettings() {
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun requestOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            overlayPermission.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
    }

    private fun startMapping() {
        if (!isAccessibilityOn()) { openAccessibilitySettings(); return }
        if (!Settings.canDrawOverlays(this)) { requestOverlay(); return }
        MapperService.instance?.setEnabled(true)
        startService(Intent(this, OverlayService::class.java))
    }

    private fun stopMapping() {
        MapperService.instance?.setEnabled(false)
        stopService(Intent(this, OverlayService::class.java))
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1001) ShizukuManager.refresh(this)
    }
}

enum class Screen { Home, Devices, HudEditor, Profiles, Settings, Help, Diagnostics }

@Composable
fun B13Theme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF00E5FF), secondary = Color(0xFF7C4DFF),
            background = Color(0xFF0B0F14), surface = Color(0xFF151B23),
            onBackground = Color.White, onSurface = Color.White,
        ),
        content = content
    )
}
