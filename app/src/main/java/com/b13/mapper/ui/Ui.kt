package com.b13.mapper.ui

import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.b13.mapper.service.MapperState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.b13.mapper.devices.DeviceScanner
import com.b13.mapper.devices.PhysicalDevice
import com.b13.mapper.engine.NativeEngine
import com.b13.mapper.input.TestState
import android.content.Context
import android.content.Intent
import com.b13.mapper.profile.ProfileStore
import com.b13.mapper.profile.ScreenSize
import com.b13.mapper.service.ServiceHub
import com.b13.mapper.shizuku.ShizukuManager
import com.b13.mapper.shizuku.ShizukuState
import com.b13.mapper.R
import java.util.Locale

private val Ambar = Color(0xFF6388DB)
private val Noite = Color(0xFF111923)
private val Painel = Color(0xFF1B2635)
private val Nevoa = Color(0xFFE6EDF7)
private val Green = Color(0xFF55C59A)
private val Red = Color(0xFFCE7184)
private val Azul = Color(0xFF4D70C8)

@Composable
fun B13Theme(content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = Azul, onPrimary = Color.White,
        outline = Color(0xFF40516B), outlineVariant = Color(0xFF40516B),
        secondaryContainer = Painel, onSecondaryContainer = Color.White,
        background = Noite, onBackground = Nevoa,
        surface = Noite, onSurface = Nevoa,
        surfaceVariant = Color(0xFF27364A), onSurfaceVariant = Color(0xFFB7C3D4),
        surfaceContainer = Painel, surfaceContainerHighest = Painel
    )
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun B13App(shizuku: ShizukuManager, scanner: DeviceScanner, test: TestState) {
    var tab by remember { mutableIntStateOf(0) }
    val connected = shizuku.state == ShizukuState.CONNECTED

    LaunchedEffect(tab) { if (tab != 3) test.active = false }

    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = Painel) {
                val entries = listOf(
                    Triple(0, "Iniciar jogo", R.drawable.nav_gamepad),
                    Triple(1, "Conta", R.drawable.nav_account),
                    Triple(2, "Loteria", R.drawable.nav_keyboard),
                    Triple(3, "Configurações", R.drawable.nav_settings)
                )
                entries.forEach { (i, name, icon) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { androidx.compose.foundation.Image(
                            painterResource(icon), name, Modifier.size(24.dp)
                        ) },
                        label = { Text(name) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.White,
                            selectedTextColor = Color.White,
                            unselectedIconColor = Color.White,
                            unselectedTextColor = Color.White.copy(alpha = .8f),
                            indicatorColor = Azul
                        )
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> LibraryScreen(connected, onActivation = { tab = 4 })
                1 -> SimpleInfoScreen("Conta", "A área da conta aparecerá aqui.")
                2 -> SimpleInfoScreen("Loteria", "A área de loteria aparecerá aqui.")
                3 -> SettingsScreen(shizuku, onShizuku = { tab = 4 }, onKeymap = { tab = 5 }, onMouse = { tab = 6 })
                4 -> ShizukuScreen(shizuku, onClose = { tab = 0 })
                5 -> KeymapEditorScreen(onExit = { tab = 3 })
                6 -> MouseScreen(onBack = { tab = 3 })
                else -> LibraryScreen(connected, onActivation = { tab = 4 })
            }
        }
    }
}

// ───────────────────────── Shizuku ─────────────────────────

@Composable
private fun ShizukuScreen(shizuku: ShizukuManager, onClose: () -> Unit) {
    val state = shizuku.state
    val connected = state == ShizukuState.CONNECTED

    LazyColumn(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text("Shizuku", fontSize = 24.sp, fontWeight = FontWeight.Black)
                TextButton(onClick = onClose) { Text("Fechar") }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (connected) "CONECTADO" else "DESCONECTADO",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (connected) Green else Red
                    )
                    Text(stateDescription(state))
                    if (connected) {
                        Text(
                            when (shizuku.uid) {
                                0 -> "Modo: root"
                                2000 -> "Modo: ADB (shell)"
                                else -> "UID: ${shizuku.uid}"
                            }
                        )
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { shizuku.connect() }, enabled = !connected) {
                    Text("CONECTAR SHIZUKU")
                }
                OutlinedButton(onClick = { shizuku.refresh() }) { Text("Verificar novamente") }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("O que cada recurso precisa", fontWeight = FontWeight.Bold)
                    Capability("Listar dispositivos e testar comandos", true, "não requer Shizuku")
                    Capability(
                        "Identificar se o dispositivo é USB ou Bluetooth",
                        connected,
                        "requer Shizuku (aba Dispositivos → Ler via Shizuku)"
                    )
                    Capability(
                        "Capturar mouse/teclado/controle e injetar toques no jogo",
                        connected,
                        "requer Shizuku (aba Mapear)"
                    )
                    Text(
                        "O Shizuku apenas concede as permissões elevadas. O mapeamento é feito " +
                            "pelo motor próprio do B13 MAPPER PRO. Alguns jogos com antitrapaça " +
                            "podem detectar entrada injetada; o app não tenta contornar isso.",
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun Capability(name: String, available: Boolean, note: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (available) "✔" else "✖", color = if (available) Green else Red)
        Column {
            Text(name)
            Text(note, fontSize = 12.sp)
        }
    }
}

private fun stateDescription(state: ShizukuState) = when (state) {
    ShizukuState.NOT_INSTALLED -> "O app Shizuku não está instalado. Toque em CONECTAR SHIZUKU para abrir a página de download."
    ShizukuState.NOT_RUNNING -> "O Shizuku está instalado, mas o serviço não está iniciado. Abra o Shizuku e inicie-o (depuração sem fio ou root)."
    ShizukuState.UNSUPPORTED_VERSION -> "A versão do Shizuku é antiga demais. Atualize o app Shizuku."
    ShizukuState.NO_PERMISSION -> "Serviço ativo. Falta autorizar o B13 MAPPER PRO. Toque em CONECTAR SHIZUKU."
    ShizukuState.CONNECTED -> "Serviço ativo e autorizado."
}

@Composable
private fun SettingsScreen(shizuku: ShizukuManager, onShizuku: () -> Unit, onKeymap: () -> Unit, onMouse: () -> Unit) {
    val context = LocalContext.current
    var help by remember { mutableStateOf<String?>(null) }
    var resetConfirm by remember { mutableStateOf(false) }
    val version = remember {
        try { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "—" }
        catch (_: Exception) { "—" }
    }
    LazyColumn(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Configurações", fontSize = 25.sp, fontWeight = FontWeight.Black) }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Mapeamento", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    OutlinedButton(onClick = onKeymap, modifier = Modifier.fillMaxWidth()) { Text("Editar keymap e teclas visíveis") }
                    OutlinedButton(onClick = onMouse, modifier = Modifier.fillMaxWidth()) { Text("Mouse, sensibilidade e polling") }
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Forma de ativação", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    ActivationRow("Via Shizuku", "Conectar o serviço Shizuku", onShizuku)
                    ActivationRow("Via computador com fio", "Ativação ADB por USB", { help = "Conecte o celular ao computador por USB, habilite a depuração USB nas opções do desenvolvedor e inicie o serviço Shizuku usando as instruções do próprio Shizuku." })
                    ActivationRow("Ativação sem fio", "Depuração sem fio", { help = "Na mesma rede Wi-Fi, habilite Depuração sem fio nas opções do desenvolvedor e siga o pareamento e início do serviço no aplicativo Shizuku." })
                    ActivationRow("Via root", "Iniciar Shizuku com acesso root", { help = "Abra o Shizuku e escolha iniciar pelo root. O aparelho precisa ter acesso root configurado." })
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Gerenciamento de permissões", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("Sobreposição: ${if (android.provider.Settings.canDrawOverlays(context)) "permitida" else "não permitida"}")
                    OutlinedButton(onClick = {
                        context.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            android.net.Uri.parse("package:${context.packageName}")))
                    }) { Text("Permissão de sobreposição") }
                    OutlinedButton(onClick = {
                        val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.fromParts("package", context.packageName, null))
                        context.startActivity(intent)
                    }) { Text("Abrir permissões do app") }
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Versão", fontWeight = FontWeight.Bold)
                    Text(version)
                    OutlinedButton(onClick = { resetConfirm = true }) { Text("Redefinir configurações") }
                }
            }
        }
    }
    help?.let { message ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { help = null },
            title = { Text("Ativação") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { help = null }) { Text("Entendi") } }
        )
    }
    if (resetConfirm) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { resetConfirm = false },
            title = { Text("Redefinir configurações?") },
            text = { Text("Os jogos adicionados e as preferências locais serão redefinidos, incluindo o perfil de mapeamento.") },
            confirmButton = {
                TextButton(onClick = {
                    context.getSharedPreferences("library", Context.MODE_PRIVATE).edit().clear().apply()
                    context.getSharedPreferences("dog_mouse", Context.MODE_PRIVATE).edit().clear().apply()
                    ProfileStore.save(context, ProfileStore.DEFAULT)
                    resetConfirm = false
                }) { Text("Redefinir") }
            },
            dismissButton = { TextButton(onClick = { resetConfirm = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun ActivationRow(title: String, subtitle: String, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(subtitle, fontSize = 12.sp, color = Color(0xFFB7C3D4))
            }
            Text("›", fontSize = 24.sp, color = Azul)
        }
    }
}

@Composable
private fun SimpleInfoScreen(title: String, message: String) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, fontSize = 25.sp, fontWeight = FontWeight.Black)
        Text(message)
    }
}

// ───────────────────────── Dispositivos ─────────────────────────

@Composable
private fun DevicesScreen(scanner: DeviceScanner, shizuku: ShizukuManager, onTest: () -> Unit) {
    val devices = scanner.devices
    val ctx = LocalContext.current
    val connected = shizuku.state == ShizukuState.CONNECTED
    LazyColumn(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Leitura de baixo nível (evdev)", fontWeight = FontWeight.Bold)
                    Text(
                        "Mostra se cada dispositivo é USB ou Bluetooth e quais serão capturados pelo mapeamento.",
                        fontSize = 12.sp
                    )
                    OutlinedButton(enabled = connected, onClick = { MapperState.refreshDevices(ctx) }) {
                        Text(if (connected) "Ler via Shizuku" else "Requer Shizuku conectado")
                    }
                    if (MapperState.lowDevicesMsg.isNotEmpty()) Text(MapperState.lowDevicesMsg, fontSize = 13.sp)
                    MapperState.lowDevices.forEach { d ->
                        Text(
                            "${d.name}\n  ${d.bus} · ${d.roles} · ${d.ids} · ${d.path}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
        if (devices.isEmpty()) {
            item {
                Text("Nenhum teclado, mouse ou controle detectado. Conecte um dispositivo e ele aparecerá aqui automaticamente.")
            }
        }
        items(devices, key = { it.id }) { DeviceCard(it, onTest) }
    }
}

@Composable
private fun DeviceCard(d: PhysicalDevice, onTest: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(d.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("Tipo: ${d.kinds.joinToString(" + ") { it.label }}")
            Text("Estado: Conectado", color = Green)
            Text(
                "ID ${d.id} · VID ${hex(d.vendorId)} · PID ${hex(d.productId)}",
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
            if (d.buttons.isNotEmpty()) Text("Botões detectados: ${d.buttons.joinToString(", ")}")
            if (d.axes.isNotEmpty()) {
                Text("Analógicos/eixos: ${d.axes.joinToString(", ") { it.name }}")
            }
            val bus = MapperState.lowDevices.firstOrNull { it.name == d.name }?.bus
            Text(
                if (bus != null) "Conexão: $bus"
                else "Conexão (USB/Bluetooth): use \"Ler via Shizuku\" acima para identificar.",
                fontSize = 12.sp
            )
            OutlinedButton(onClick = onTest) { Text("Testar comandos") }
        }
    }
}

private fun hex(v: Int) = String.format(Locale.ROOT, "%04X", v)

// ───────────────────────── Teste ─────────────────────────

@Composable
private fun TestScreen(t: TestState) {
    LazyColumn(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Button(onClick = { t.active = !t.active }) {
                Text(if (t.active) "Parar teste" else "Iniciar teste")
            }
        }
        item {
            Text(
                if (t.active) "Teste ativo: teclas, mouse e controles físicos estão sendo lidos (as teclas físicas ficam capturadas pelo app)."
                else "Inicie o teste e use seu teclado, mouse ou controle.",
                fontSize = 13.sp
            )
            if (!NativeEngine.loaded) {
                Text("Motor nativo (C++) indisponível: valores mostrados sem processamento.", color = Red, fontSize = 13.sp)
            }
        }
        item {
            Text("Zona morta: ${pct(t.deadzone)}")
            Slider(value = t.deadzone, onValueChange = { t.deadzone = it }, valueRange = 0f..0.9f)
            Text("Sensibilidade: ${String.format(Locale.ROOT, "%.2f", t.sensitivity)}x")
            Slider(value = t.sensitivity, onValueChange = { t.sensitivity = it }, valueRange = 0.2f..3f)
        }
        item {
            Stick("Analógico esquerdo", t.leftRaw, t.leftOut)
            Stick("Analógico direito", t.rightRaw, t.rightOut)
        }
        item {
            Text("Teclas pressionadas agora: ${t.keysDown} · repetições ignoradas: ${t.repeatsIgnored}")
            Text("Mouse: x=${t.mousePos.x.toInt()} y=${t.mousePos.y.toInt()}")
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Eventos", fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = { t.clear() }) { Text("Limpar") }
            }
        }
        items(t.lines.size) { i ->
            Text(t.lines[i], fontFamily = FontFamily.Monospace, fontSize = 13.sp)
        }
    }
}

@Composable
private fun Stick(name: String, raw: Offset, out: Offset) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(name, fontWeight = FontWeight.Bold)
        Text(
            "bruto  X=${f(raw.x)} Y=${f(raw.y)}\nfinal  X=${f(out.x)} Y=${f(out.y)}",
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp
        )
    }
}

private fun f(v: Float) = String.format(Locale.ROOT, "%+.2f", v)
private fun pct(v: Float) = "${(v * 100).toInt()}%"


// ───────────────────────── Mouse ─────────────────────────

/** Ajustes do mouse: tamanho da seta, Hz, sensibilidades e suavização. */
@Composable
private fun MouseScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("dog_mouse", Context.MODE_PRIVATE) }

    fun profileValues(cmd: String, count: Int, defaults: List<Float>): List<Float> {
        val line = ProfileStore.load(ctx).lines().firstOrNull {
            it.trim().uppercase().startsWith("$cmd ")
        } ?: return defaults
        val parts = line.substringBefore('#').trim().split(Regex("\\s+")).drop(1)
        return List(count) { i -> parts.getOrNull(i)?.toFloatOrNull() ?: defaults[i] }
    }

    var cursorDp by remember { mutableFloatStateOf(prefs.getFloat("cursor_dp", 22f)) }
    var hz by remember { mutableFloatStateOf(profileValues("MOUSE", 2, listOf(120f, 0f))[0]) }
    var smoothing by remember { mutableFloatStateOf(profileValues("MOUSE", 2, listOf(120f, 0f))[1]) }
    val cursor0 = profileValues("CURSOR", 2, listOf(1f, 0f))
    var cursorSens by remember { mutableFloatStateOf(cursor0[0]) }
    var cursorAccel by remember { mutableFloatStateOf(0f) }
    val fps0 = profileValues("FPS", 3, listOf(1f, 1f, 0f))
    var fpsX by remember { mutableFloatStateOf(fps0[0]) }
    var fpsY by remember { mutableFloatStateOf(fps0[1]) }
    var fpsAccel by remember { mutableFloatStateOf(0f) }
    var msg by remember { mutableStateOf("") }

    fun apply() {
        prefs.edit().putFloat("cursor_dp", cursorDp).apply()
        val lines = ProfileStore.load(ctx).lines().filterNot {
            val w = it.trim().uppercase()
            w.startsWith("MOUSE ") || w.startsWith("CURSOR ") || w.startsWith("FPS ")
        }
        val text = (lines + listOf(
            "CURSOR $cursorSens $cursorAccel",
            "MOUSE ${hz.toInt()} $smoothing",
            "FPS $fpsX $fpsY $fpsAccel"
        )).joinToString("\n")
        ProfileStore.save(ctx, text)
        val svc = ServiceHub.service
        msg = if (svc != null && svc.isRunning) {
            val (w, h) = ScreenSize.landscape(ctx)
            val err = try { svc.setProfile(text, w, h) } catch (t: Throwable) { t.message ?: "erro" }
            if (err.isEmpty()) "Aplicado no motor agora." else "Salvo. Erro ao aplicar: $err"
        } else {
            "Salvo. Vale na próxima vez que iniciar o jogo."
        }
    }

    @Composable
    fun adjust(label: String, value: Float, range: ClosedFloatingPointRange<Float>,
               format: (Float) -> String, set: (Float) -> Unit) {
        Text("$label: ${format(value)}")
        Slider(value = value, onValueChange = set, valueRange = range,
            onValueChangeFinished = { apply() })
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { TextButton(onClick = onBack) { Text("‹ Configurações") } }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Seta e taxa do mouse", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    adjust("Tamanho da seta", cursorDp, 12f..48f, { "${it.toInt()} dp" }) { cursorDp = it }
                    Text("Taxa de atualização do mapeador: ${if (hz >= 1000f) "Sem limite" else "${hz.toInt()} Hz"}")
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("125 Hz" to 125, "250 Hz" to 250, "500 Hz" to 500, "Sem limite" to 1000).forEach { (label, value) ->
                            if (hz.toInt() == value) Button(onClick = { hz = value.toFloat(); apply() }) { Text(label, maxLines = 1) }
                            else OutlinedButton(onClick = { hz = value.toFloat(); apply() }) { Text(label, maxLines = 1) }
                        }
                    }
                    Text(
                        "Ajusta o processamento do mapeamento, não o polling físico do mouse. Sem limite usa o máximo interno (até 500 Hz); em aparelhos lentos, prefira 125 ou 250 Hz.",
                        fontSize = 12.sp
                    )
                    adjust("Suavização do movimento", smoothing, 0f..0.9f,
                        { String.format(Locale.ROOT, "%.2f", it) }) { smoothing = it }
                    Text("Suavização tira o tremido da mira; alta demais deixa a mira atrasada.", fontSize = 12.sp)
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Sensibilidade do cursor (modo seta)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    adjust("Sensibilidade", cursorSens, 0.1f..6f,
                        { String.format(Locale.ROOT, "%.2fx", it) }) { cursorSens = it }
                    Text("Resposta linear para manter a velocidade constante.", fontSize = 12.sp)
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Sensibilidade da visão FPS (mira)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    adjust("Sensi X (horizontal)", fpsX, 0.1f..6f,
                        { String.format(Locale.ROOT, "%.2fx", it) }) { fpsX = it }
                    adjust("Sensi Y (vertical)", fpsY, 0.1f..6f,
                        { String.format(Locale.ROOT, "%.2fx", it) }) { fpsY = it }
                    Text(
                        "A sensibilidade horizontal e vertical são lineares: a velocidade não muda quando você move o mouse mais rápido ou pressiona outras teclas.",
                        fontSize = 12.sp
                    )
                }
            }
        }
        item {
            if (msg.isNotEmpty()) Text(msg, color = Green)
            Text(
                "Delay de cada tecla: abra a bolha do cachorro no jogo, toque na tecla, " +
                    "depois na engrenagem — lá tem o slider de delay (0 a 500 ms). " +
                    "A visão FPS também pode ser removida no X dela e colocada de novo em Adicionar componente.",
                fontSize = 12.sp
            )
        }
    }
}
