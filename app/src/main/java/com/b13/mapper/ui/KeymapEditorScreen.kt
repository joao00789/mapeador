package com.b13.mapper.ui

import android.content.Context
import android.content.Intent
import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.nativeKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.b13.mapper.engine.NativeEngine
import com.b13.mapper.profile.ProfileStore
import com.b13.mapper.service.MapperService
import com.b13.mapper.service.MapperState
import java.util.Locale
import kotlin.math.roundToInt

private data class EditableBinding(
    val key: String,
    val x: Float,
    val y: Float,
    val delayMs: Int = 0,
    val mode: String = "HOLD",
    val durationMs: Int = 90
)

private val KeymapModes = listOf(
    "HOLD" to "Manter pressionado",
    "TAP" to "Só toque",
    "RELEASE" to "Ao soltar",
    "BOTH" to "Pressionar e soltar"
)

@Composable
fun KeymapEditorScreen(onExit: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("dog_mouse", Context.MODE_PRIVATE) }
    var profileText by remember { mutableStateOf(ProfileStore.load(context)) }
    var selected by remember { mutableIntStateOf(-1) }
    var showKeymap by remember { mutableStateOf(prefs.getBoolean("show_keymap", true)) }
    var capturing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val compact = LocalConfiguration.current.screenWidthDp < 480
    val bindings = remember(profileText) { parseBindings(profileText) }
    val current = bindings.getOrNull(selected)
    val latestBindings = rememberUpdatedState(bindings)
    val latestProfileText = rememberUpdatedState(profileText)

    fun saveText(text: String, applyToRunning: Boolean = true): Boolean {
        val error = if (NativeEngine.loaded) NativeEngine.validateProfile(text) else ""
        if (error.isNotEmpty()) {
            message = "Perfil inválido: $error"
            return false
        }
        if (!ProfileStore.save(context, text)) {
            message = "Não foi possível salvar o keymap."
            return false
        }
        profileText = text
        message = "Keymap salvo."
        if (applyToRunning && MapperState.running) {
            context.startService(Intent(context, MapperService::class.java).setAction(MapperService.ACTION_UPDATE_PROFILE))
        }
        return true
    }

    fun updateBindings(next: List<EditableBinding>, save: Boolean = false) {
        val rewritten = writeBindings(latestProfileText.value, next)
        profileText = rewritten
        if (save) saveText(rewritten)
    }

    fun addBlank(x: Float = 0.5f, y: Float = 0.5f) {
        val next = latestBindings.value + EditableBinding("NONE", x.coerceIn(0.03f, 0.97f), y.coerceIn(0.04f, 0.96f))
        selected = next.lastIndex
        updateBindings(next, save = true)
        message = "Keymap vazio criado. Capture uma tecla para associá-lo."
    }

    fun captureAndroidKey(event: AndroidKeyEvent) {
        if (event.action != AndroidKeyEvent.ACTION_DOWN || event.repeatCount > 0 || current == null) return
        val key = linuxKeyName(event)
        val next = bindings.toMutableList().also { it[selected] = current.copy(key = key) }
        capturing = false
        updateBindings(next, save = true)
        message = "Tecla $key associada."
    }

    val rootModifier = Modifier
        .focusRequester(focusRequester)
        .onPreviewKeyEvent { event ->
            if (capturing && event.type == KeyEventType.KeyDown) {
                captureAndroidKey(event.nativeKeyEvent)
                true
            } else false
        }
        .focusable()

    Column(rootModifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (compact) {
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onExit) { Text("‹ Configurações") }
                    TextButton(onClick = { saveText(profileText) }) { Text("Salvar") }
                }
                Text("Editar keymap", fontSize = 21.sp, fontWeight = FontWeight.Bold)
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onExit) { Text("‹ Configurações") }
                Text("Editar keymap", fontSize = 21.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = { saveText(profileText) }) { Text("Salvar") }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Mostrar teclas no jogo", fontWeight = FontWeight.SemiBold)
                    Text("Exibe os pontos mapeados sobre a tela. Desative para esconder.", fontSize = 12.sp)
                }
                Switch(checked = showKeymap, onCheckedChange = { visible ->
                    showKeymap = visible
                    prefs.edit().putBoolean("show_keymap", visible).apply()
                    if (MapperState.running) context.startService(
                        Intent(context, MapperService::class.java).setAction(MapperService.ACTION_UPDATE_PROFILE)
                    )
                })
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Prévia do keymap", fontWeight = FontWeight.Bold)
                    TextButton(onClick = { addBlank() }) { Text("＋ Tecla") }
                }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val previewWidth = maxWidth
                    val previewHeight = (maxOf(220.dp, maxWidth * 0.56f)).coerceAtMost(360.dp)
                    val density = LocalDensity.current.density
                    Box(
                        Modifier.fillMaxWidth().height(previewHeight)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF101722))
                            .border(1.dp, Color(0xFF3C5272), RoundedCornerShape(12.dp))
                            .pointerInput(Unit) {
                                detectTapGestures(onDoubleTap = { offset ->
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                    val hit = latestBindings.value.indexOfFirst { binding ->
                                        val dx = binding.x * w - offset.x
                                        val dy = binding.y * h - offset.y
                                        dx * dx + dy * dy < (42f * density).let { it * it }
                                    }
                                    if (hit >= 0) selected = hit
                                    else addBlank(offset.x / w, offset.y / h)
                                })
                            }
                    ) {
                        Text("Toque duas vezes em um espaço vazio para criar uma tecla", Modifier.align(Alignment.Center), color = Color(0xFF8798B0), fontSize = 12.sp)
                        bindings.forEachIndexed { index, binding ->
                            val markerSize = 46.dp
                            Box(
                                Modifier.offset(
                                    x = previewWidth * binding.x - markerSize / 2,
                                    y = previewHeight * binding.y - markerSize / 2
                                ).size(markerSize)
                                    .clip(CircleShape)
                                    .background(if (index == selected) Color(0xFF4D70C8).copy(alpha = 0.85f) else Color(0xFF263A56).copy(alpha = 0.88f))
                                    .border(2.dp, if (index == selected) Color(0xFFAEC5FF) else Color(0xFF7194E7), CircleShape)
                                    .clickable { selected = index }
                                    .pointerInput(index, previewWidth, previewHeight) {
                                        detectDragGestures(onDragEnd = { updateBindings(latestBindings.value, save = true) }) { change, drag ->
                                            change.consume()
                                            val w = (previewWidth.value * density).coerceAtLeast(1f)
                                            val h = (previewHeight.value * density).coerceAtLeast(1f)
                                            val next = latestBindings.value.toMutableList()
                                            val b = next[index]
                                            next[index] = b.copy(
                                                x = (b.x + drag.x / w).coerceIn(0.02f, 0.98f),
                                                y = (b.y + drag.y / h).coerceIn(0.03f, 0.97f)
                                            )
                                            updateBindings(next)
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(binding.shortLabel(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }
                Text("Arraste os círculos para posicionar. O botão de visibilidade controla os marcadores durante o jogo.", fontSize = 12.sp)
            }
        }

        if (current != null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Configuração da tecla", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        TextButton(onClick = {
                            val next = bindings.toMutableList().also { it.removeAt(selected) }
                            selected = (selected - 1).coerceAtLeast(-1)
                            updateBindings(next, save = true)
                        }) { Text("Remover") }
                    }
                    Text("Tecla: ${current.key.takeUnless { it == "NONE" } ?: "Vazia"}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { capturing = true; focusRequester.requestFocus() }) {
                            Text(if (capturing) "Pressione a tecla..." else "Capturar tecla")
                        }
                        if (capturing) TextButton(onClick = { capturing = false }) { Text("Cancelar") }
                    }
                    Text("Tipo de acionamento", fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KeymapModes.forEach { (mode, label) ->
                            if (current.mode == mode) Button(onClick = {}) { Text(label, maxLines = 1) }
                            else OutlinedButton(onClick = {
                                val next = bindings.toMutableList().also { it[selected] = current.copy(mode = mode) }
                                updateBindings(next, save = true)
                            }) { Text(label, maxLines = 1) }
                        }
                    }
                    Text("Atraso de resposta: ${current.delayMs} ms")
                    Slider(value = current.delayMs.toFloat(), onValueChange = { value ->
                        val next = bindings.toMutableList().also { it[selected] = current.copy(delayMs = value.roundToInt()) }
                        updateBindings(next)
                    }, onValueChangeFinished = { saveText(profileText) }, valueRange = 0f..500f)
                    if (current.mode != "HOLD") {
                        Text("Duração do toque: ${current.durationMs} ms")
                        Slider(value = current.durationMs.toFloat(), onValueChange = { value ->
                            val next = bindings.toMutableList().also { it[selected] = current.copy(durationMs = value.roundToInt().coerceAtLeast(20)) }
                            updateBindings(next)
                        }, onValueChangeFinished = { saveText(profileText) }, valueRange = 20f..500f)
                    } else {
                        Text("Manter pressionado mantém o toque ativo enquanto a tecla física estiver apertada.", fontSize = 12.sp)
                    }
                }
            }
        } else {
            Text("Selecione um círculo para editar ou crie uma tecla tocando duas vezes na prévia.", fontSize = 13.sp)
        }
        if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
    }
}

private fun parseBindings(text: String): List<EditableBinding> = text.lineSequence().mapNotNull { line ->
    val f = line.substringBefore('#').trim().split(Regex("\\s+"))
    if (f.size < 4 || !f[0].equals("TAP", true)) return@mapNotNull null
    val x = f[2].toFloatOrNull()?.coerceIn(0f, 1f) ?: return@mapNotNull null
    val y = f[3].toFloatOrNull()?.coerceIn(0f, 1f) ?: return@mapNotNull null
    val legacyDelay = if (f.size == 5) f[4].toIntOrNull() ?: 0 else 0
    val modeIndex = f.getOrNull(5)?.uppercase(Locale.ROOT)
    EditableBinding(
        key = f[1].uppercase(Locale.ROOT), x = x, y = y,
        delayMs = f.getOrNull(4)?.toIntOrNull()?.takeIf { f.size >= 7 } ?: legacyDelay,
        mode = KeymapModes.firstOrNull { it.first == modeIndex }?.first ?: "HOLD",
        durationMs = f.getOrNull(6)?.toIntOrNull()?.coerceIn(20, 1000) ?: 90
    )
}.toList()

private fun writeBindings(original: String, bindings: List<EditableBinding>): String {
    val keep = original.lineSequence().filter { line ->
        val first = line.substringBefore('#').trim().split(Regex("\\s+")).firstOrNull()
        !first.equals("TAP", ignoreCase = true)
    }.joinToString("\n").trimEnd()
    val maps = bindings.map { binding ->
        "TAP ${binding.key} ${binding.x.fmt()} ${binding.y.fmt()} ${binding.delayMs} ${binding.mode} ${binding.durationMs}"
    }.joinToString("\n")
    return listOf(keep, maps).filter { it.isNotBlank() }.joinToString("\n\n") + "\n"
}

private fun Float.fmt() = String.format(Locale.ROOT, "%.4f", this)

private fun EditableBinding.shortLabel() = when (key) {
    "NONE" -> "?"
    "MOUSE_LEFT" -> "M1"
    "MOUSE_RIGHT" -> "M2"
    "MOUSE_MIDDLE" -> "M3"
    "MOUSE_SIDE" -> "M4"
    "MOUSE_EXTRA" -> "M5"
    else -> key.removePrefix("PAD_").take(7)
}

private fun linuxKeyName(event: AndroidKeyEvent): String {
    val code = when (event.keyCode) {
        AndroidKeyEvent.KEYCODE_SHIFT_LEFT -> "LSHIFT"
        AndroidKeyEvent.KEYCODE_SHIFT_RIGHT -> "RSHIFT"
        AndroidKeyEvent.KEYCODE_CTRL_LEFT -> "LCTRL"
        AndroidKeyEvent.KEYCODE_CTRL_RIGHT -> "RCTRL"
        AndroidKeyEvent.KEYCODE_ALT_LEFT -> "LALT"
        AndroidKeyEvent.KEYCODE_ALT_RIGHT -> "RALT"
        AndroidKeyEvent.KEYCODE_DEL -> "BACKSPACE"
        AndroidKeyEvent.KEYCODE_ESCAPE, AndroidKeyEvent.KEYCODE_BACK -> "ESC"
        AndroidKeyEvent.KEYCODE_PERIOD -> "DOT"
        AndroidKeyEvent.KEYCODE_EQUALS -> "EQUAL"
        AndroidKeyEvent.KEYCODE_NUMPAD_ENTER -> "ENTER"
        AndroidKeyEvent.KEYCODE_DPAD_UP -> "UP"
        AndroidKeyEvent.KEYCODE_DPAD_DOWN -> "DOWN"
        AndroidKeyEvent.KEYCODE_DPAD_LEFT -> "LEFT"
        AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> "RIGHT"
        AndroidKeyEvent.KEYCODE_BUTTON_A -> "PAD_A"
        AndroidKeyEvent.KEYCODE_BUTTON_B -> "PAD_B"
        AndroidKeyEvent.KEYCODE_BUTTON_X -> "PAD_X"
        AndroidKeyEvent.KEYCODE_BUTTON_Y -> "PAD_Y"
        AndroidKeyEvent.KEYCODE_BUTTON_L1 -> "PAD_L1"
        AndroidKeyEvent.KEYCODE_BUTTON_R1 -> "PAD_R1"
        AndroidKeyEvent.KEYCODE_BUTTON_L2 -> "PAD_L2"
        AndroidKeyEvent.KEYCODE_BUTTON_R2 -> "PAD_R2"
        AndroidKeyEvent.KEYCODE_BUTTON_START -> "PAD_START"
        AndroidKeyEvent.KEYCODE_BUTTON_SELECT -> "PAD_SELECT"
        AndroidKeyEvent.KEYCODE_BUTTON_THUMBL -> "PAD_THUMBL"
        AndroidKeyEvent.KEYCODE_BUTTON_THUMBR -> "PAD_THUMBR"
        AndroidKeyEvent.KEYCODE_BUTTON_MODE -> "PAD_MODE"
        AndroidKeyEvent.KEYCODE_UNKNOWN -> "NONE"
        else -> AndroidKeyEvent.keyCodeToString(event.keyCode).removePrefix("KEYCODE_")
    }
    return code.uppercase(Locale.ROOT)
}
