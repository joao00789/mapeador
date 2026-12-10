package com.b13.mapper.engine

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.accessibility.AccessibilityEvent
import com.b13.mapper.data.GameProfile
import com.b13.mapper.profile.ProfileManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Serviço de acessibilidade — o coração do mapeamento.
 * onKeyEvent: intercepta teclado/controle (com flag de requestFilterKeyEvents no XML).
 * dispatchGesture: converte a tecla mapeada num toque real no ponto do HUD.
 * Sem este serviço ativo, NADA é mapeado — a UI mostra isso, não finge.
 */
class MapperService : AccessibilityService() {

    companion object {
        var instance: MapperService? = null
            private set
        var isRunning = false
    }

    private val engine = InputEngine()
    private val scope = CoroutineScope(Dispatchers.Main)
    private lateinit var profiles: ProfileManager

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this; isRunning = true
        profiles = ProfileManager(applicationContext)
        scope.launch { profiles.loadActive()?.let { engine.activeProfile = it } }
    }

    override fun onDestroy() { isRunning = false; instance = null; engine.clearPressed(); super.onDestroy() }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() { engine.clearPressed() }

    fun setProfile(p: GameProfile?) { engine.activeProfile = p }
    fun setEnabled(enabled: Boolean) { engine.mappingEnabled = enabled; if (!enabled) engine.clearPressed() }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val profile = engine.activeProfile ?: return false
        if (!engine.mappingEnabled) return false
        // Ignora teclas do próprio sistema / volume etc. se não mapeadas
        val button = engine.buttonForKey(event.keyCode) ?: return false
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount > 0) return true
                if (!engine.onKeyDown(event.keyCode)) return true
                tapAt(button.x, button.y, button.holdMs)
                return true // consome: não deixa a tecla vazar para o jogo/sistema
            }
            KeyEvent.ACTION_UP -> { engine.onKeyUp(event.keyCode); return true }
        }
        return false
    }

    /** Toque real via Accessibility — ponto em coordenadas relativas 0..1. */
    fun tapAt(relX: Float, relY: Float, holdMs: Long = 0L) {
        val metrics = resources.displayMetrics
        val x = relX * metrics.widthPixels
        val y = relY * metrics.heightPixels
        val path = Path().apply { moveTo(x, y) }
        val duration = if (holdMs > 0) holdMs else 80L
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, duration))
            .build()
        dispatchGesture(gesture, null, null)
    }

    /** Arrastar do analógico virtual: do centro até o vetor. */
    fun analogDrag(centerX: Float, centerY: Float, vecX: Float, vecY: Float) {
        val metrics = resources.displayMetrics
        val cx = centerX * metrics.widthPixels; val cy = centerY * metrics.heightPixels
        val path = Path().apply {
            moveTo(cx, cy)
            lineTo(cx + vecX * 120f, cy + vecY * 120f)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 300))
            .build()
        dispatchGesture(gesture, null, null)
    }

    /** Movimento do mouse físico -> toque/arrastar na tela (quando há botão mapeado). */
    fun onMouseMotion(event: MotionEvent) {
        // Mouse move gera MotionEvent ACTION_HOVER_MOVE; o mapeamento de mira
        // usa o botão do mouse mapeado como "toque e arrasta" — ver HudEditor.
    }
}
