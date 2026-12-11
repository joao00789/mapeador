package com.b13.mapper.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import com.b13.mapper.R
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.b13.mapper.service.MapperService

@Composable
fun LibraryScreen(ready: Boolean) {
    val ctx = LocalContext.current
    val pm = ctx.packageManager
    val prefs = remember { ctx.getSharedPreferences("library", Context.MODE_PRIVATE) }
    var saved by remember { mutableStateOf(prefs.getStringSet("apps", emptySet())!!.toSet()) }
    var adding by remember { mutableStateOf(false) }
    val installed = remember {
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }.sortedBy { it.second.lowercase() }
    }
    fun store(s: Set<String>) { saved = s; prefs.edit().putStringSet("apps", s).apply() }

    var selected by remember { mutableStateOf<String?>(null) }
    val games = installed.filter { it.first in saved }
    val current = games.firstOrNull { it.first == selected } ?: games.firstOrNull()
    fun has(source: Int) = android.view.InputDevice.getDeviceIds().any { id ->
        val d = android.view.InputDevice.getDevice(id)
        d != null && !d.isVirtual && d.supportsSource(source) &&
            (source != android.view.InputDevice.SOURCE_KEYBOARD || d.keyboardType == android.view.InputDevice.KEYBOARD_TYPE_ALPHABETIC)
    }

    @Composable
    fun appIcon(pkg: String, side: Int) {
        val icon = remember(pkg) {
            val bmp = android.graphics.Bitmap.createBitmap(144, 144, android.graphics.Bitmap.Config.ARGB_8888)
            pm.getApplicationIcon(pkg).apply { setBounds(0, 0, 144, 144) }.draw(android.graphics.Canvas(bmp))
            bmp.asImageBitmap()
        }
        Image(icon, null, Modifier.size(side.dp))
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.dog), null, Modifier.size(40.dp))
            Button(onClick = { adding = !adding }, Modifier.padding(start = 12.dp)) {
                Text(if (adding) "✓ Concluído" else "＋ Adicionar jogo")
            }
            Spacer(Modifier.weight(1f))
            Text("Mouse: " + if (has(android.view.InputDevice.SOURCE_MOUSE)) "conectado" else "desconectado")
            Text("Teclado: " + if (has(android.view.InputDevice.SOURCE_KEYBOARD)) "conectado" else "desconectado",
                Modifier.padding(start = 16.dp))
        }
        if (adding) {
            LazyVerticalGrid(GridCells.Adaptive(110.dp), Modifier.weight(1f)) {
                items(installed, key = { it.first }) { (pkg, name) ->
                    Column(Modifier.padding(6.dp).clickable { store(if (pkg in saved) saved - pkg else saved + pkg) },
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        appIcon(pkg, 48)
                        Text((if (pkg in saved) "✓ " else "") + name, maxLines = 1)
                    }
                }
            }
        } else {
            LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically) {
                items(games, key = { it.first }) { (pkg, name) ->
                    val on = pkg == current?.first
                    Card(Modifier.size(if (on) 160.dp else 130.dp, if (on) 180.dp else 150.dp).clickable { selected = pkg }) {
                        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center) {
                            appIcon(pkg, if (on) 96 else 72)
                            Text(name, Modifier.padding(8.dp), maxLines = 1)
                        }
                    }
                }
            }
            if (current != null) Button(onClick = {
                val game = pm.getLaunchIntentForPackage(current.first)
                if (!ready || !Settings.canDrawOverlays(ctx) || game == null) {
                    Toast.makeText(ctx, "Conecte o Shizuku e permita a sobreposição (Configurações).", Toast.LENGTH_LONG).show()
                } else {
                    ctx.startForegroundService(Intent(ctx, MapperService::class.java).putExtra("pkg", current.first))
                    ctx.startActivity(game)
                }
            }, Modifier.padding(bottom = 8.dp)) { Text("Iniciar jogo · ${current.second}") }
        }
    }
}
