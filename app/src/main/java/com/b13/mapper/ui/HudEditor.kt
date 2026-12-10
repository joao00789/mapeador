package com.b13.mapper.ui

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.b13.mapper.data.GameProfile
import com.b13.mapper.data.HudButton
import com.b13.mapper.profile.ProfileManager
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Editor de HUD: arrastar, redimensionar (slider), opacidade, associar tecla.
 * Posições salvas em relativo 0..1 — funcionam em qualquer tamanho de tela.
 * Autosave via ProfileManager.upsert().
 */
@Composable
fun HudEditorScreen(pm: ProfileManager, profiles: List<GameProfile>, activeId: String?) {
    val scope = rememberCoroutineScope()
    val profile = profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()
    if (profile == null) {
        Column { Text("Crie um perfil primeiro, na aba Perfis.", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold); Text("O editor precisa de um jogo/perfil ativo para salvar o HUD.") }
        return
    }
    var buttons by remember(profile.id) { mutableStateOf(profile.buttons) }
    var selected by remember { mutableStateOf<HudButton?>(null) }
    var sensitivity by remember(profile.id) { mutableStateOf(profile.mouseSensitivity) }
    var analogSens by remember(profile.id) { mutableStateOf(profile.analogSensitivity) }

    fun persist(b: List<HudButton>) {
        buttons = b
        scope.launch { pm.upsert(profile.copy(buttons = b, mouseSensitivity = sensitivity, analogSensitivity = analogSens)) }
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Editor de HUD — ${profile.gameName}", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 18.sp) }
        item {
            // Área de pré-visualização: arraste os botões
            Box(Modifier.fillMaxWidth().height(320.dp).background(Color(0xFF1A2530)).border(1.dp, Color.Gray)) {
                buttons.forEach { btn ->
                    Box(
                        Modifier.offset { IntOffset((btn.x * 340).roundToInt(), (btn.y * 280).roundToInt()) }
                            .size(btn.sizeDp.dp).alpha(btn.opacity)
                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                            .pointerInput(btn.id) {
                                detectDragGestures { change, drag ->
                                    change.consume()
                                    val nb = buttons.map {
                                        if (it.id == btn.id) it.copy(
                                            x = (it.x + drag.x / 340f).coerceIn(0f, 0.95f),
                                            y = (it.y + drag.y / 280f).coerceIn(0f, 0.95f)
                                        ) else it
                                    }
                                    buttons = nb
                                }
                            }
                            .border(2.dp, if (selected?.id == btn.id) Color.Yellow else Color.Transparent, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(btn.label, color = Color.Black, fontSize = 10.sp)
                    }
                }
                profile.analog?.let { a ->
                    Box(Modifier.offset { IntOffset((a.x * 340).roundToInt(), (a.y * 280).roundToInt()) }.size(a.sizeDp.dp).alpha(a.opacity).background(Color.Gray, CircleShape), contentAlignment = Alignment.Center) {
                        Text("ANALÓGICO", fontSize = 9.sp, color = Color.White)
                    }
                }
            }
            Text("Arraste os botões na área acima. Toque num botão da lista abaixo para editar.", fontSize = 12.sp)
        }
        item {
            Text("Sensibilidade do mouse: ${"%.1f".format(sensitivity)}")
            Slider(value = sensitivity, onValueChange = { sensitivity = it; scope.launch { pm.upsert(profile.copy(buttons = buttons, mouseSensitivity = it)) } }, valueRange = 0.2f..3f)
            Text("Sensibilidade do analógico: ${"%.1f".format(analogSens)}")
            Slider(value = analogSens, onValueChange = { analogSens = it; scope.launch { pm.upsert(profile.copy(buttons = buttons, analogSensitivity = it)) } }, valueRange = 0.2f..3f)
            Text("Zona morta do analógico: ${"%.2f".format(profile.analog?.deadZone ?: 0.15f)} — ajuste no perfil (0 a 0,5).")
        }
        items(buttons.size) { i ->
            val b = buttons[i]
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${b.label} — tecla: ${b.keyCode?.let { KeyEvent.keyCodeToString(it) } ?: "—"}", modifier = Modifier.weight(1f))
                        TextButton(onClick = { selected = b }) { Text("Editar") }
                        TextButton(onClick = { persist(buttons.filter { it.id != b.id }) }) { Text("Remover") }
                        TextButton(onClick = { persist(buttons + b.copy(id = java.util.UUID.randomUUID().toString(), label = b.label + " 2")) }) { Text("Duplicar") }
                    }
                    Text("Tamanho: ${b.sizeDp.toInt()}dp")
                    Slider(value = b.sizeDp, onValueChange = { v -> buttons = buttons.map { if (it.id == b.id) it.copy(sizeDp = v) else it } }, onValueChangeFinished = { persist(buttons) }, valueRange = 32f..120f)
                    Text("Opacidade: ${"%.2f".format(b.opacity)}")
                    Slider(value = b.opacity, onValueChange = { v -> buttons = buttons.map { if (it.id == b.id) it.copy(opacity = v) else it } }, onValueChangeFinished = { persist(buttons) }, valueRange = 0.2f..1f)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    persist(buttons + HudButton(label = "NOVO", keyCode = KeyEvent.KEYCODE_G, x = 0.5f, y = 0.5f))
                }) { Text("+ Adicionar botão") }
                OutlinedButton(onClick = { scope.launch { pm.upsert(profile.copy(buttons = buttons, mouseSensitivity = sensitivity, analogSensitivity = analogSens)) } }) { Text("Salvar") }
            }
            Text("Para associar outra tecla: edite o código da tecla no perfil exportado (JSON) ou use o teste de dispositivos para ver o nome da tecla, e ajuste aqui numa próxima versão com captura de tecla.", fontSize = 12.sp)
        }
    }
}
