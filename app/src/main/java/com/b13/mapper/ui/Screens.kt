package com.b13.mapper.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.b13.mapper.Screen
import com.b13.mapper.device.DeviceManager
import com.b13.mapper.profile.ProfileManager
import com.b13.mapper.shizuku.ShizukuManager
import kotlinx.coroutines.launch

@Composable
fun AppNav(
    screen: Screen, onScreen: (Screen) -> Unit,
    mappingOn: Boolean, onToggleMapping: (Boolean) -> Unit,
    onImport: () -> Unit, onRequestOverlay: () -> Unit,
    onRequestAccessibility: () -> Unit, onConnectShizuku: () -> Unit,
    onRefreshShizuku: () -> Unit,
    deviceManager: DeviceManager, profileManager: ProfileManager,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val devices by deviceManager.devices.collectAsState()
    val lastEvent by deviceManager.lastEvent.collectAsState()
    val profiles by profileManager.profiles.collectAsState()
    val activeId by profileManager.activeId.collectAsState()
    val shizuku by ShizukuManager.status.collectAsState()

    Scaffold(
        topBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.surface).padding(16.dp)) {
                Text("B13 MAPPER PRO", fontSize = 24.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                Text("Teclado • Mouse • Controle — via Acessibilidade + Shizuku", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val dot = when (shizuku) {
                        ShizukuManager.Status.CONNECTED -> "● CONECTADO"
                        ShizukuManager.Status.NOT_INSTALLED -> "○ Shizuku não instalado"
                        ShizukuManager.Status.NOT_RUNNING -> "○ Shizuku parado"
                        ShizukuManager.Status.NO_PERMISSION -> "○ Shizuku sem permissão"
                    }
                    Text(dot, color = if (shizuku == ShizukuManager.Status.CONNECTED) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.width(12.dp))
                    OutlinedButton(onClick = onConnectShizuku) { Text("Conectar Shizuku") }
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = onRefreshShizuku) { Text("Atualizar") }
                }
                Text(ShizukuManager.statusText(), fontSize = 11.sp)
            }
        },
        bottomBar = {
            NavigationBar {
                listOf(Screen.Home to "Início", Screen.Devices to "Dispositivos", Screen.HudEditor to "HUD", Screen.Profiles to "Perfis", Screen.Settings to "Ajustes").forEach { (s, label) ->
                    NavigationBarItem(selected = screen == s, onClick = { onScreen(s) }, icon = { Icon(Icons.Default.Home, null) }, label = { Text(label) })
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize().padding(16.dp)) {
            when (screen) {
                Screen.Home -> HomeScreen(mappingOn, onToggleMapping, profiles, activeId, onScreen, onRequestAccessibility, onRequestOverlay)
                Screen.Devices -> DevicesScreen(devices, lastEvent, onRefresh = { deviceManager.refresh() })
                Screen.HudEditor -> HudEditorScreen(profileManager, profiles, activeId)
                Screen.Profiles -> ProfilesScreen(profileManager, profiles, activeId, onImport, scope)
                Screen.Settings -> SettingsScreen(onHelp = { onScreen(Screen.Help) }, onDiag = { onScreen(Screen.Diagnostics) })
                Screen.Help -> HelpScreen()
                Screen.Diagnostics -> DiagnosticsScreen(context, shizuku, devices.size)
            }
        }
    }
}

@Composable
fun HomeScreen(mappingOn: Boolean, onToggle: (Boolean) -> Unit, profiles: List<com.b13.mapper.data.GameProfile>, activeId: String?, onScreen: (Screen) -> Unit, onAcc: () -> Unit, onOverlay: () -> Unit) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { onToggle(true) }, enabled = !mappingOn, modifier = Modifier.weight(1f).height(56.dp)) { Text("▶ INICIAR MAPEAMENTO") }
                Button(onClick = { onToggle(false) }, enabled = mappingOn, modifier = Modifier.weight(1f).height(56.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("■ PARAR") }
            }
            Text(if (mappingOn) "Mapeamento ATIVO — abra o jogo." else "Mapeamento parado.", modifier = Modifier.padding(top = 8.dp))
        }
        item { Text("1º ative: Acessibilidade + Overlay", fontWeight = FontWeight.Bold) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onAcc) { Text("Ativar Acessibilidade") }
                OutlinedButton(onClick = onOverlay) { Text("Permitir Overlay") }
            }
        }
        item { Text("Jogos configurados (${profiles.size})", fontWeight = FontWeight.Bold) }
        items(profiles) { p ->
            Card(Modifier.fillMaxWidth().clickable { }) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.gameName, fontWeight = FontWeight.Bold)
                        Text(p.packageName, fontSize = 12.sp)
                        Text("${p.buttons.size} botões • analógico ${if (p.analog != null) "sim" else "não"}", fontSize = 12.sp)
                    }
                    if (p.id == activeId) Text("ATIVO", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onScreen(Screen.Profiles) }) { Text("+ Adicionar jogo") }
                OutlinedButton(onClick = { onScreen(Screen.HudEditor) }) { Text("Editar HUD") }
            }
        }
        item { TextButton(onClick = { onScreen(Screen.Help) }) { Text("Central de ajuda") } }
    }
}

@Composable
fun DevicesScreen(devices: List<com.b13.mapper.data.DeviceInfo>, lastEvent: String, onRefresh: () -> Unit) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row { Text("Dispositivos conectados (${devices.size})", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); TextButton(onClick = onRefresh) { Text("Atualizar") } }
            Text("Último evento: $lastEvent", fontSize = 12.sp)
            Text("Teste: pressione uma tecla, clique ou mova o analógico — aparece aqui em tempo real.", fontSize = 12.sp)
        }
        if (devices.isEmpty()) item { Text("Nenhum dispositivo físico detectado. Conecte um mouse/teclado/controle USB ou Bluetooth.") }
        items(devices) { d ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(d.name, fontWeight = FontWeight.Bold)
                    Text("Tipo: ${d.type} • ID ${d.id} • VID ${d.vendorId} / PID ${d.productId}")
                    Text("Conexão: ${if (d.connected) "Conectado" else "Desconectado"}")
                    if (d.analogX != 0f || d.analogY != 0f) Text("Analógico: X=${"%.2f".format(d.analogX)} Y=${"%.2f".format(d.analogY)}")
                }
            }
        }
    }
}

@Composable
fun ProfilesScreen(pm: ProfileManager, profiles: List<com.b13.mapper.data.GameProfile>, activeId: String?, onImport: () -> Unit, scope: kotlinx.coroutines.CoroutineScope) {
    var name by remember { mutableStateOf("") }
    var pkg by remember { mutableStateOf("") }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Gerenciador de perfis", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nome do jogo") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = pkg, onValueChange = { pkg = it }, label = { Text("Pacote (ex.: com.jogo.app)") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { if (name.isNotBlank()) scope.launch { pm.create(name, pkg.ifBlank { name }); name = ""; pkg = "" } }) { Text("Criar perfil") }
                OutlinedButton(onClick = onImport) { Text("Importar") }
            }
            Text("Exportar: abra o perfil no editor e use Exportar (JSON). O arquivo é salvo onde você escolher.", fontSize = 12.sp)
        }
        items(profiles) { p ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(p.gameName, fontWeight = FontWeight.Bold); Text(p.packageName, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = { scope.launch { pm.setActive(p.id) } }) { Text(if (p.id == activeId) "Ativo ✓" else "Ativar") }
                        TextButton(onClick = { scope.launch { pm.duplicate(p.id) } }) { Text("Duplicar") }
                        TextButton(onClick = { scope.launch { pm.delete(p.id) } }) { Text("Excluir") }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(onHelp: () -> Unit, onDiag: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Configurações gerais", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("• Tema: escuro (padrão profissional) — claro disponível nas próximas versões via DataStore.\n• Sensibilidade do mouse e do analógico: ajuste por perfil, no Editor de HUD.\n• Opacidade: ajuste por botão no editor.\n• Vibração: por perfil, quando o aparelho suportar.\n• Idioma: Português (BR).")
        Button(onClick = onDiag) { Text("Diagnóstico de compatibilidade") }
        OutlinedButton(onClick = onHelp) { Text("Central de ajuda") }
    }
}

@Composable
fun HelpScreen() {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("Central de ajuda", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("O que o Shizuku faz — e o que NÃO faz:\n\n• FAZ: verificar se o serviço está rodando, pedir permissão, rodar comandos com privilégio ADB (ex.: conceder overlay).\n• NÃO FAZ: mapear teclado/mouse, injetar toques, nem burlar anti-cheat. Isso é feito pelo serviço de Acessibilidade (dispatchGesture).\n\nSe um jogo não responde:\n1. Confira se Acessibilidade está ativa e se o perfil certo está selecionado.\n2. Veja o Diagnóstico — alguns jogos bloqueiam gestos de acessibilidade.\n3. Não existe 'modo oculto' neste app: se não for possível sem root/injeção, o app avisa, não finge.")
        }
    }
}

@Composable
fun DiagnosticsScreen(context: android.content.Context, shizuku: ShizukuManager.Status, deviceCount: Int) {
    val overlay = Settings.canDrawOverlays(context)
    val acc = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)?.contains("MapperService") == true
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Diagnóstico de compatibilidade", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("Android: ${android.os.Build.VERSION.SDK_INT} (mín. 29 / Android 10)")
        Text("Acessibilidade B13: ${if (acc) "ATIVA ✓" else "INATIVA — ative na Home"}")
        Text("Overlay: ${if (overlay) "PERMITIDO ✓" else "NEGADO — permita na Home"}")
        Text("Shizuku: ${ShizukuManager.statusText()}")
        Text("Dispositivos detectados: $deviceCount")
        Text("Limitação: jogos que bloqueiam Accessibility/gestos não serão mapeados. Isso é do jogo, não um bug do app.")
        Button(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text("Abrir Acessibilidade") }
    }
}
