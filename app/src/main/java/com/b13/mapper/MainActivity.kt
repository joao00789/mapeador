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
import com.b13.mapper.data.GameProfile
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
    private val mappingOnState = mutableStateOf(false)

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
                val initial = if (intent.getStringExtra("open") == "editor") Screen.Editor else Screen.Jogos
                var screen by remember { mutableStateOf(initial) }
                var mappingOn by mappingOnState
                AppNav(
                    screen = screen, onScreen = { screen = it },
                    mappingOn = mappingOn,
                    onToggleMapping = { on ->
                        if (on) mappingOn = startMapping() else { stopMapping(); mappingOn = false }
                    },
                    onStartGame = { profile -> startGame(profile) },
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

    // Retorna true só quando o flutuante realmente foi iniciado.
    // Antes retornava cedo sem avisar e o estado ficava "ligado" sem nada na tela.
    private fun startMapping(): Boolean {
        if (!isAccessibilityOn()) { openAccessibilitySettings(); return false }
        if (!Settings.canDrawOverlays(this)) { requestOverlay(); return false }
        MapperService.instance?.setEnabled(true)
        startService(Intent(this, OverlayService::class.java))
        return true
    }

    // Iniciar jogo: só abre o jogo quando o flutuante pode aparecer.
    // Se faltar Acessibilidade ou Overlay, abre a tela de permissão em vez
    // de abrir o jogo sem a bola B13.
    private fun startGame(profile: GameProfile) {
        if (!startMapping()) return
        mappingOnState.value = true
        packageManager.getLaunchIntentForPackage(profile.packageName)?.let { startActivity(it) }
    }

    private fun stopMapping() {
        MapperService.instance?.setEnabled(false)
        stopService(Intent(this, OverlayService::class.java))
    }

    // Sem override de onRequestPermissionsResult: o resultado da permissão
    // do Shizuku já é tratado por ShizukuManager.addRequestPermissionResultListener.
    // (O override estava gerando erro de compilação no Kotlin 2.0.)
}

enum class Screen { Jogos, AddGame, Conta, Configuracoes, Shizuku, Editor, Dispositivos, Perfis, Ajuda, Diagnostico }

@Composable
fun B13Theme(content: @Composable () -> Unit) {
    // B13 MAUSE PRO — vinho tinto, fundo claro como no app de referência
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Color(0xFF7B1226), secondary = Color(0xFFA6192E),
            tertiary = Color(0xFF5C0A18),
            background = Color(0xFFF6EDEF), surface = Color.White,
            onBackground = Color(0xFF2B0A12), onSurface = Color(0xFF2B0A12),
            onPrimary = Color.White,
        ),
        content = content
    )
}
