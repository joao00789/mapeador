package com.b13.mapper.ui

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.b13.mapper.Screen
import com.b13.mapper.data.GameProfile
import com.b13.mapper.device.DeviceManager
import com.b13.mapper.profile.ProfileManager
import com.b13.mapper.shizuku.ShizukuManager
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Wine = Color(0xFF7B1226)
private val WineLight = Color(0xFFA6192E)

data class InstalledApp(val name: String, val pkg: String, val icon: Drawable)

fun drawableToBitmap(d: Drawable): Bitmap {
    val w = d.intrinsicWidth.coerceAtLeast(1)
    val h = d.intrinsicHeight.coerceAtLeast(1)
    val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(b)
    d.setBounds(0, 0, c.width, c.height)
    d.draw(c)
    return b
}

fun loadInstalledApps(context: Context): List<InstalledApp> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    @Suppress("DEPRECATION")
    val list = if (Build.VERSION.SDK_INT >= 33) {
        pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
    } else {
        pm.queryIntentActivities(intent, 0)
    }
    return list.mapNotNull { ri ->
        val ai = ri.activityInfo
        if (ai.packageName == context.packageName) null
        else InstalledApp(
            pm.getApplicationLabel(ai.applicationInfo).toString(),
            ai.packageName,
            pm.getApplicationIcon(ai.applicationInfo)
        )
    }.sortedBy { it.name }
}

@Composable
fun AppNav(
    screen: Screen, onScreen: (Screen) -> Unit,
    mappingOn: Boolean, onToggleMapping: (Boolean) -> Unit,
    onStartGame: (GameProfile) -> Unit,
    onImport: () -> Unit, onRequestOverlay: () -> Unit,
    onRequestAccessibility: () -> Unit, onConnectShizuku: () -> Unit,
    onRefreshShizuku: () -> Unit,
    deviceManager: DeviceManager, profileManager: ProfileManager,
) {
    val profiles by profileManager.profiles.collectAsState()
    val activeId by profileManager.activeId.collectAsState()
    val shizuku by ShizukuManager.status.collectAsState()
    val devices by deviceManager.devices.collectAsState()
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            // fillMaxWidth é obrigatório: sem ele o cabeçalho só cobre a largura
            // do texto (em paisagem ficava ~60% da tela) e o título ficava
            // por baixo do relógio da barra de status.
            Column(Modifier.fillMaxWidth().background(Wine).statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("B13 MAUSE PRO", fontSize = 20.sp, fontWeight = FontWeight.Black, color = Color.White)
                Text("Teclado • Mouse • Controle — via Acessibilidade + Shizuku", fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f))
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val dot = when (shizuku) {
                        ShizukuManager.Status.CONNECTED -> "● CONECTADO"
                        ShizukuManager.Status.NOT_INSTALLED -> "○ Shizuku não instalado"
                        ShizukuManager.Status.NOT_RUNNING -> "○ Shizuku parado"
                        ShizukuManager.Status.NO_PERMISSION -> "○ Shizuku sem permissão"
                    }
                    Text(dot, color = Color.White, fontSize = 12.sp)
                    Spacer(Modifier.width(12.dp))
                    OutlinedButton(
                        onClick = onConnectShizuku,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                    ) { Text("Conectar Shizuku", fontSize = 12.sp) }
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Wine) {
                NavigationBarItem(
                    selected = screen == Screen.Jogos || screen == Screen.AddGame,
                    onClick = { onScreen(Screen.Jogos) },
                    icon = { Icon(Icons.Default.Home, null, tint = Color.White) },
                    label = { Text("Iniciar jogo", color = Color.White) }
                )
                NavigationBarItem(
                    selected = screen == Screen.Conta,
                    onClick = { onScreen(Screen.Conta) },
                    icon = { Icon(Icons.Default.Person, null, tint = Color.White) },
                    label = { Text("Conta", color = Color.White) }
                )
                NavigationBarItem(
                    selected = screen == Screen.Configuracoes || screen == Screen.Shizuku || screen == Screen.Diagnostico,
                    onClick = { onScreen(Screen.Configuracoes) },
                    icon = { Icon(Icons.Default.Settings, null, tint = Color.White) },
                    label = { Text("Configurações", color = Color.White) }
                )
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize().padding(16.dp)) {
            when (screen) {
                Screen.Jogos -> JogosScreen(profiles, activeId, mappingOn, onToggleMapping, onStartGame, onScreen, profileManager, scope)
                Screen.AddGame -> AddGameScreen(profileManager, scope, onScreen)
                Screen.Conta -> ContaScreen(onScreen)
                Screen.Configuracoes -> ConfiguracoesScreen(onScreen, onRequestAccessibility, onRequestOverlay)
                Screen.Shizuku -> ShizukuScreen(onConnectShizuku, onRefreshShizuku, onScreen)
                Screen.Editor -> HudEditorScreen(profileManager, profiles, activeId, onImport) { onScreen(Screen.Jogos) }
                Screen.Dispositivos -> DevicesScreen(deviceManager)
                Screen.Perfis -> ProfilesScreen(profileManager, profiles, activeId, onImport, scope)
                Screen.Ajuda -> HelpScreen()
                Screen.Diagnostico -> DiagnosticsScreen(LocalContext.current, shizuku, devices.size)
            }
        }
    }
}

@Composable
fun JogosScreen(
    profiles: List<GameProfile>, activeId: String?,
    mappingOn: Boolean, onToggleMapping: (Boolean) -> Unit,
    onStartGame: (GameProfile) -> Unit,
    onScreen: (Screen) -> Unit, pm: ProfileManager, scope: kotlinx.coroutines.CoroutineScope,
) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf<GameProfile?>(profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()) }
    // Ícones reais dos jogos instalados, para o carrossel
    var installed by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    LaunchedEffect(Unit) { installed = loadInstalledApps(context) }
    fun iconFor(pkg: String) = installed.firstOrNull { it.pkg == pkg }?.icon

    // fillMaxSize é obrigatório: sem ele o Column mede só o conteúdo e os
    // filhos com weight (carrossel/grid) ficam com altura 0 em paisagem.
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Jogos", fontSize = 22.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = { onScreen(Screen.Shizuku) }) {
                Text(if (ShizukuManager.status.value == ShizukuManager.Status.CONNECTED) "Ativado ✓" else "Não ativado — ativar")
            }
        }
        Text("Recomenda-se a ativação para usar todos os recursos.", fontSize = 12.sp)
        Button(onClick = { onScreen(Screen.AddGame) }, colors = ButtonDefaults.buttonColors(containerColor = Wine)) {
            Text("+ Adicionar jogo")
        }
        if (profiles.isEmpty()) {
            Text("Nenhum jogo adicionado ainda. Toque em Adicionar jogo e escolha um app instalado.")
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
                items(profiles) { p ->
                    val isSel = selected?.id == p.id
                    Card(
                        modifier = Modifier.width(130.dp).height(170.dp).clickable {
                            selected = p
                            scope.launch { pm.setActive(p.id) }
                        },
                        colors = CardDefaults.cardColors(containerColor = if (isSel) Wine else Color(0xFFE8DDE0))
                    ) {
                        Column(Modifier.fillMaxSize().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            val icon = iconFor(p.packageName)
                            if (icon != null) {
                                val bitmap = remember(p.packageName) { drawableToBitmap(icon).asImageBitmap() }
                                Image(
                                    bitmap = bitmap,
                                    contentDescription = p.gameName,
                                    modifier = Modifier.size(64.dp).clip(CircleShape)
                                )
                            } else {
                                Box(Modifier.size(64.dp).background(WineLight, CircleShape), contentAlignment = Alignment.Center) {
                                    Text(p.gameName.take(1), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(p.gameName, color = if (isSel) Color.White else Color.Black, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            Text(p.packageName, fontSize = 10.sp, color = if (isSel) Color.White.copy(0.8f) else Color.Gray, textAlign = TextAlign.Center)
                            if (p.id == activeId) Text("ATIVO", fontSize = 11.sp, color = if (isSel) Color.White else Wine)
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = { val game = selected ?: return@Button; onStartGame(game) },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Wine)
            ) { Text("Iniciar jogo", fontSize = 16.sp) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onScreen(Screen.Editor) }) { Text("Editar keymap") }
                OutlinedButton(onClick = { onScreen(Screen.Dispositivos) }) { Text("Dispositivos") }
                OutlinedButton(onClick = { if (mappingOn) onToggleMapping(false) }) { Text("Parar mapeamento") }
            }
            if (mappingOn) Text("Mapeamento ATIVO — a bola B13 aparece sobre o jogo; toque nela para abrir o menu.")
            Text("Se a bola B13 não aparecer sobre o jogo, confira em Configurações → Gerenciamento de permissões se Acessibilidade e Overlay estão ativos.", fontSize = 12.sp)
        }
    }
}

@Composable
fun AddGameScreen(pm: ProfileManager, scope: kotlinx.coroutines.CoroutineScope, onScreen: (Screen) -> Unit) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(Unit) { apps = loadInstalledApps(context) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Adicionar jogo", fontSize = 20.sp, fontWeight = FontWeight.Black)
        Text("Clique no jogo que deseja adicionar e depois clique em Aplicar para confirmar.", fontSize = 13.sp)
        Text("${apps.size} apps encontrados", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        if (apps.isEmpty()) Text("Carregando apps instalados…")
        // 6 colunas em paisagem + bitmap em cache por item (converter 69 ícones
        // a cada recomposição travava a tela e deixava a grade vazia).
        LazyVerticalGrid(columns = GridCells.Fixed(6), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f).fillMaxWidth()) {
            items(apps, key = { it.pkg }) { app ->
                val sel = app.pkg in selected
                val bitmap = remember(app.pkg) { drawableToBitmap(app.icon).asImageBitmap() }
                Card(
                    modifier = Modifier.clickable {
                        selected = if (sel) selected - app.pkg else selected + app.pkg
                    },
                    colors = CardDefaults.cardColors(containerColor = if (sel) Wine else Color(0xFFE8DDE0))
                ) {
                    Column(Modifier.padding(8.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(bitmap = bitmap, contentDescription = app.name, modifier = Modifier.size(48.dp).clip(CircleShape))
                        Text(app.name, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 2, color = if (sel) Color.White else Color.Black)
                        if (sel) Icon(Icons.Default.Check, null, tint = Color.White)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { onScreen(Screen.Jogos) }, modifier = Modifier.weight(1f).height(52.dp)) { Text("Voltar") }
            Button(
                onClick = {
                    scope.launch {
                        apps.filter { it.pkg in selected }.forEach { pm.create(it.name, it.pkg) }
                        onScreen(Screen.Jogos)
                    }
                },
                modifier = Modifier.weight(1f).height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Wine)
            ) { Text("Aplicar") }
        }
    }
}

@Composable
fun ContaScreen(onScreen: (Screen) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("b13_conta", Context.MODE_PRIVATE) }
    var xp by remember { mutableStateOf(prefs.getInt("xp", 0)) }
    var lastCheckin by remember { mutableStateOf(prefs.getString("last_checkin", "") ?: "") }
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) }
    val level = when {
        xp >= 2500 -> "Diamond"
        xp >= 1200 -> "Platinum"
        xp >= 600 -> "Gold"
        xp >= 200 -> "Silver"
        else -> "Bronze"
    }
    val nextTarget = when {
        xp >= 2500 -> 2500
        xp >= 1200 -> 2500
        xp >= 600 -> 1200
        xp >= 200 -> 600
        else -> 200
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Conta", fontSize = 22.sp, fontWeight = FontWeight.Black)
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Wine)) {
            Column(Modifier.padding(16.dp)) {
                Text(level, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Exp: $xp/$nextTarget", color = Color.White)
                Text("Bronze • Silver • Gold • Platinum • Diamond", color = Color.White.copy(0.8f), fontSize = 12.sp)
            }
        }
        Text("Conta local — sem compras, sem Pix, sem loteria. Seu progresso fica só no seu celular.", fontSize = 12.sp)
        Text("Check-in diário", fontWeight = FontWeight.Bold)
        Text(if (lastCheckin == today) "Check-in de hoje já feito ✓" else "Faça check-in hoje e ganhe +5 de Exp.")
        Button(
            onClick = {
                if (lastCheckin != today) {
                    xp += 5
                    lastCheckin = today
                    prefs.edit().putInt("xp", xp).putString("last_checkin", today).apply()
                }
            },
            enabled = lastCheckin != today,
            colors = ButtonDefaults.buttonColors(containerColor = Wine)
        ) { Text("Check-in") }
        Text("Diário", fontWeight = FontWeight.Bold)
        Text("• Jogar por 5 minutos — abra um jogo na aba Iniciar jogo.")
        Text("• Jogar por 30 minutos — o tempo conta enquanto o mapeamento está ativo.")
        OutlinedButton(onClick = { onScreen(Screen.Jogos) }) { Text("Jogar agora") }
    }
}

@Composable
fun ConfiguracoesScreen(onScreen: (Screen) -> Unit, onAcc: () -> Unit, onOverlay: () -> Unit) {
    val context = LocalContext.current
    val metrics = context.resources.displayMetrics
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
    val totalMb = mi.totalMem / 1024 / 1024
    val availMb = mi.availMem / 1024 / 1024
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Configurações", fontSize = 22.sp, fontWeight = FontWeight.Black)
        @Composable
        fun row(label: String, value: String = "", onClick: () -> Unit = {}) {
            Row(Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, modifier = Modifier.weight(1f), fontSize = 15.sp)
                Text(value, color = Color.Gray, fontSize = 13.sp)
                Text("  >", color = Color.Gray)
            }
            Divider()
        }
        row("Informações da Conta") { onScreen(Screen.Conta) }
        row("Modo de Ativação", "Shizuku") { onScreen(Screen.Shizuku) }
        row("Assistente de ativação") { onScreen(Screen.Shizuku) }
        row("Gerenciamento de permissões") { onScreen(Screen.Diagnostico) }
        row("Dispositivos conectados") { onScreen(Screen.Dispositivos) }
        row("Perfis e keymaps") { onScreen(Screen.Perfis) }
        row("Central de ajuda") { onScreen(Screen.Ajuda) }
        Spacer(Modifier.height(12.dp))
        Text("Versão do app: 3.0.0", fontSize = 13.sp)
        Text("Modelo: ${Build.MODEL}  •  Sistema: Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})", fontSize = 13.sp)
        Text("Resolução: ${metrics.widthPixels}x${metrics.heightPixels}", fontSize = 13.sp)
        Text("Memória total: $totalMb MB  •  Disponível: $availMb MB", fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onAcc) { Text("Acessibilidade") }
            OutlinedButton(onClick = onOverlay) { Text("Overlay") }
        }
    }
}

@Composable
fun ShizukuScreen(onConnectShizuku: () -> Unit, onRefreshShizuku: () -> Unit, onScreen: (Screen) -> Unit) {
    val context = LocalContext.current
    val status by ShizukuManager.status.collectAsState()
    val running = status == ShizukuManager.Status.CONNECTED || status == ShizukuManager.Status.NO_PERMISSION
    val permitted = status == ShizukuManager.Status.CONNECTED
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Shizuku", fontSize = 22.sp, fontWeight = FontWeight.Black)
        Text("Ativação em 3 passos, como no assistente do app de referência.", fontSize = 13.sp)
        @Composable
        fun step(num: Int, label: String, done: Boolean, button: String, onClick: () -> Unit) {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Wine)) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("$num. $label", color = Color.White, modifier = Modifier.weight(1f), fontSize = 15.sp)
                    if (done) Text("✓", color = Color.White, fontSize = 20.sp)
                    else Button(onClick = onClick, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Wine)) { Text(button) }
                }
            }
        }
        step(1, "Inicie o serviço Shizuku", running, "IR") {
            val pm = context.packageManager
            val intent = pm.getLaunchIntentForPackage("moe.shizuku.privileged.api")
            if (intent != null) context.startActivity(intent)
            else context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api")))
        }
        step(2, "Conceda permissão para usar o Shizuku", permitted, "PERMITIR") { onConnectShizuku() }
        step(3, "Toque para ativar", permitted, "ATIVAR") { onRefreshShizuku() }
        Text(ShizukuManager.statusText(), fontSize = 13.sp)
        Text("No app Shizuku, use “Começar pela Depuração via Wireless” (Android 11+) ou conecte ao computador. O Shizuku não injeta toques sozinho — o mapeamento é feito pelo serviço de Acessibilidade do B13.", fontSize = 12.sp)
        OutlinedButton(onClick = { onScreen(Screen.Jogos) }) { Text("Voltar aos jogos") }
    }
}

@Composable
fun DevicesScreen(deviceManager: DeviceManager) {
    val devices by deviceManager.devices.collectAsState()
    val lastEvent by deviceManager.lastEvent.collectAsState()
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row { Text("Dispositivos conectados (${devices.size})", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); TextButton(onClick = { deviceManager.refresh() }) { Text("Atualizar") } }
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
fun ProfilesScreen(pm: ProfileManager, profiles: List<GameProfile>, activeId: String?, onImport: () -> Unit, scope: kotlinx.coroutines.CoroutineScope) {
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
fun HelpScreen() {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("Central de ajuda", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("O que o Shizuku faz — e o que NÃO faz:\n\n• FAZ: verificar se o serviço está rodando, pedir permissão, rodar comandos com privilégio ADB.\n• NÃO FAZ: mapear teclado/mouse, injetar toques, nem burlar anti-cheat. Isso é feito pelo serviço de Acessibilidade (dispatchGesture).\n\nSe um jogo não responde:\n1. Confira se Acessibilidade está ativa e se o perfil certo está selecionado.\n2. Veja o Diagnóstico — alguns jogos bloqueiam gestos de acessibilidade.\n3. Não existe 'modo oculto' neste app: se não for possível sem root/injeção, o app avisa, não finge.")
        }
    }
}

@Composable
fun DiagnosticsScreen(context: Context, shizuku: ShizukuManager.Status, deviceCount: Int) {
    val overlay = Settings.canDrawOverlays(context)
    val acc = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)?.contains("MapperService") == true
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Diagnóstico de compatibilidade", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("Android: ${Build.VERSION.SDK_INT} (mín. 29 / Android 10)")
        Text("Acessibilidade B13: ${if (acc) "ATIVA ✓" else "INATIVA — ative nas Configurações"}")
        Text("Overlay: ${if (overlay) "PERMITIDO ✓" else "NEGADO — permita nas Configurações"}")
        Text("Shizuku: ${ShizukuManager.statusText()}")
        Text("Dispositivos detectados: $deviceCount")
        Text("Limitação: jogos que bloqueiam Accessibility/gestos não serão mapeados. Isso é do jogo, não um bug do app.")
        Button(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text("Abrir Acessibilidade") }
    }
}
