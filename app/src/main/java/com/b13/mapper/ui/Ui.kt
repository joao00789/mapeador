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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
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
import com.b13.mapper.shizuku.ShizukuManager
import com.b13.mapper.shizuku.ShizukuState
import java.util.Locale

private val Ambar = Color(0xFF3B82A6)
private val Noite = Color(0xFF111827)
private val Painel = Color(0xFF1F2937)
private val Nevoa = Color(0xFFE5E7EB)
private val Green = Color(0xFF4FD1A5)
private val Red = Color(0xFFFF7A7A)

@Composable
fun B13Theme(content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = Ambar, onPrimary = Nevoa,
        outline = Color(0xFF374151), outlineVariant = Color(0xFF374151),
        secondaryContainer = Painel, onSecondaryContainer = Nevoa,
        background = Noite, onBackground = Nevoa,
        surface = Noite, onSurface = Nevoa,
        surfaceVariant = Painel, onSurfaceVariant = Color(0xFF9CA3AF),
        surfaceContainer = Painel, surfaceContainerHighest = Painel
    )
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun B13App(shizuku: ShizukuManager, scanner: DeviceScanner, test: TestState) {
    var tab by remember { mutableIntStateOf(4) }
    val titles = listOf("Mapear", "Shizuku", "Dispositivos", "Teste", "Início")
    val connected = shizuku.state == ShizukuState.CONNECTED

    LaunchedEffect(tab) { if (tab != 3) test.active = false }

    Scaffold(
        topBar = {
            Row(
                Modifier.statusBarsPadding().fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("DOG MAUSE PRO", fontSize = 20.sp, fontWeight = FontWeight.Black, color = Nevoa)
                // Luz de status sempre visível; tocar abre a tela do Shizuku.
                Text(
                    if (connected) "● Pronto para jogar" else "● Conectar Shizuku",
                    modifier = Modifier.clickable { tab = 1 }.padding(8.dp),
                    color = if (connected) Green else Red
                )
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Painel) {
                listOf(Triple(4, "Iniciar jogo", Icons.Filled.Home), Triple(0, "Configurações", Icons.Filled.Build)).forEach { (i, name, icon) ->
                    NavigationBarItem(
                        selected = if (i == 4) tab == 4 else tab != 4,
                        onClick = { tab = i },
                        icon = { Icon(icon, contentDescription = name) },
                        label = { Text(name) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = Ambar)
                    )
                }
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (tab != 4) Row {
                titles.take(4).forEachIndexed { i, t -> TextButton(onClick = { tab = i }) {
                    Text(t, color = if (tab == i) Nevoa else Color(0xFF9CA3AF))
                } }
            }
            when (tab) {
                0 -> MapScreen(shizuku)
                1 -> ShizukuScreen(shizuku)
                2 -> DevicesScreen(scanner, shizuku, onTest = { tab = 3 })
                3 -> TestScreen(test)
                else -> LibraryScreen(connected)
            }
        }
    }
}

// ───────────────────────── Shizuku ─────────────────────────

@Composable
private fun ShizukuScreen(shizuku: ShizukuManager) {
    val state = shizuku.state
    val connected = state == ShizukuState.CONNECTED

    LazyColumn(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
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
