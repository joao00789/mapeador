package com.b13.mapper.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.b13.mapper.R
import com.b13.mapper.service.MapperService

private val HomeBlue = Color(0xFF555BE0)
private val HomePanel = Color(0xFFC5C8E4)
private val HomeInk = Color(0xFF1D1E29)

@Composable
fun LibraryScreen(ready: Boolean, onActivation: () -> Unit) {
    val ctx = LocalContext.current
    val pm = ctx.packageManager
    val prefs = remember { ctx.getSharedPreferences("library", Context.MODE_PRIVATE) }
    var saved by remember { mutableStateOf(prefs.getStringSet("apps", emptySet())!!.toSet()) }
    var pending by remember { mutableStateOf(saved) }
    var adding by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<String?>(null) }
    val installed = remember {
        pm.getInstalledApplications(0).mapNotNull { app ->
            val launchable = pm.getLaunchIntentForPackage(app.packageName) != null
            if (!launchable || app.packageName == ctx.packageName) null
            else app.packageName to pm.getApplicationLabel(app).toString()
        }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
    }
    val games = installed.filter { it.first in saved }
    val active = games.firstOrNull { it.first == selected } ?: games.firstOrNull()

    fun store(value: Set<String>) {
        saved = value
        pending = value
        prefs.edit().putStringSet("apps", value).apply()
        selected?.let { if (it !in value) selected = null }
    }
    fun has(source: Int) = android.view.InputDevice.getDeviceIds().any { id ->
        val d = android.view.InputDevice.getDevice(id)
        d != null && !d.isVirtual && d.supportsSource(source) &&
            (source != android.view.InputDevice.SOURCE_KEYBOARD || d.keyboardType == android.view.InputDevice.KEYBOARD_TYPE_ALPHABETIC)
    }

    @Composable
    fun appIcon(pkg: String, side: Int) {
        val icon = remember(pkg) {
            val bitmap = android.graphics.Bitmap.createBitmap(160, 160, android.graphics.Bitmap.Config.ARGB_8888)
            pm.getApplicationIcon(pkg).apply { setBounds(0, 0, 160, 160) }.draw(android.graphics.Canvas(bitmap))
            bitmap.asImageBitmap()
        }
        Image(icon, null, Modifier.size(side.dp))
    }

    Column(Modifier.fillMaxSize().background(Color(0xFFDADCFB))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Jogos", fontSize = 25.sp, fontWeight = FontWeight.Black, color = HomeInk)
            Surface(color = if (ready) Color(0xFF6BBD9B) else Color(0xFFCE7184),
                shape = RoundedCornerShape(30.dp), modifier = Modifier.clickable(onClick = onActivation)) {
                Text(if (ready) "✓ Ativado" else "ⓘ Não ativado. Recomenda-se a ativação para usar todos os recursos  ›",
                    Modifier.padding(horizontal = 14.dp, vertical = 8.dp), color = Color.White, fontSize = 13.sp)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { pending = saved; adding = true }, colors = ButtonDefaults.buttonColors(containerColor = HomeBlue)) {
                Text("＋ Adicionar jogo")
            }
            Spacer(Modifier.weight(1f))
            DeviceBadge(R.drawable.nav_mouse, "Mouse", has(android.view.InputDevice.SOURCE_MOUSE))
            Spacer(Modifier.width(8.dp))
            DeviceBadge(R.drawable.nav_keyboard, "Teclado", has(android.view.InputDevice.SOURCE_KEYBOARD))
        }
        Box(Modifier.fillMaxWidth().weight(1f).padding(top = 10.dp).background(HomePanel), contentAlignment = Alignment.Center) {
            LazyRow(Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                items(games, key = { it.first }) { (pkg, name) ->
                    val isSelected = pkg == active?.first
                    Card(Modifier.size(if (isSelected) 190.dp else 145.dp, if (isSelected) 244.dp else 190.dp)
                        .clickable { selected = pkg }, colors = CardDefaults.cardColors(containerColor = HomeBlue),
                        shape = RoundedCornerShape(2.dp), elevation = CardDefaults.cardElevation(4.dp)) {
                        Column(Modifier.fillMaxSize().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center) {
                            appIcon(pkg, if (isSelected) 112 else 84)
                            Spacer(Modifier.height(12.dp))
                            Text(name, color = Color.White, fontSize = if (isSelected) 18.sp else 14.sp,
                                maxLines = 1, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                item {
                    Card(Modifier.size(145.dp, 190.dp).clickable { pending = saved; adding = true },
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF757BC1)),
                        shape = RoundedCornerShape(2.dp)) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("＋", fontSize = 72.sp, color = Color.White, fontWeight = FontWeight.Light)
                        }
                    }
                }
            }
            if (games.isEmpty()) Text("Adicione um jogo para começar", color = Color(0xFF55566C))
        }
        Row(Modifier.fillMaxWidth().height(58.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Button(enabled = active != null, onClick = {
                val game = active?.let { pm.getLaunchIntentForPackage(it.first) }
                if (!ready || !Settings.canDrawOverlays(ctx) || game == null) {
                    Toast.makeText(ctx, "Ative o Shizuku e permita a sobreposição nas configurações.", Toast.LENGTH_LONG).show()
                    if (!Settings.canDrawOverlays(ctx)) {
                        ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            android.net.Uri.parse("package:${ctx.packageName}")))
                    } else onActivation()
                } else {
                    ctx.startForegroundService(Intent(ctx, MapperService::class.java).putExtra("pkg", active!!.first))
                    ctx.startActivity(game)
                }
            }, colors = ButtonDefaults.buttonColors(containerColor = HomeBlue), shape = RoundedCornerShape(2.dp)) {
                Text("Iniciar jogo${active?.let { " · ${it.second}" } ?: ""}", fontSize = 17.sp)
            }
        }
    }

    if (adding) {
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Column {
                Text("Adicionar jogo", fontSize = 23.sp, fontWeight = FontWeight.Black)
                Text("Escolha os aplicativos e toque em Aplicar para confirmar.", fontSize = 13.sp)
            } },
            text = {
                LazyVerticalGrid(GridCells.Adaptive(92.dp), Modifier.fillMaxWidth().heightIn(max = 390.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(installed, key = { it.first }) { (pkg, name) ->
                        val checked = pkg in pending
                        Column(Modifier.fillMaxWidth().clickable {
                            pending = if (checked) pending - pkg else pending + pkg
                        }.background(if (checked) Color(0xFFE2E3FF) else Color.Transparent, RoundedCornerShape(4.dp))
                            .padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            appIcon(pkg, 54)
                            Text(name, color = HomeInk, fontSize = 12.sp, maxLines = 1)
                            if (checked) Text("✓ Selecionado", color = HomeBlue, fontSize = 10.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { store(pending); adding = false }) { Text("Aplicar") } },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Voltar") } }
        )
    }
}

@Composable
private fun DeviceBadge(icon: Int, label: String, connected: Boolean) {
    Surface(color = Color(0xFF858AE7), shape = RoundedCornerShape(24.dp)) {
        Row(Modifier.padding(horizontal = 9.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(icon), label, Modifier.size(17.dp))
            Spacer(Modifier.width(4.dp))
            Text(if (connected) "$label conectado" else "$label desconectado", color = Color.White, fontSize = 11.sp)
        }
    }
}
