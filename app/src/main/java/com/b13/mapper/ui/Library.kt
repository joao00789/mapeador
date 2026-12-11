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
import androidx.compose.foundation.lazy.LazyColumn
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

    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.dog), null, Modifier.size(84.dp))
                    Column(Modifier.padding(start = 16.dp)) {
                        Text("Meus jogos", style = MaterialTheme.typography.headlineSmall)
                        Text(if (ready) "Tudo pronto para jogar" else "Conecte o Shizuku para começar",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { Button(onClick = { adding = !adding }, Modifier.fillMaxWidth()) { Text(if (adding) "✓ Concluir" else "＋ Adicionar jogo") } }
        if (!adding && saved.isEmpty()) item {
            Text("Nenhum jogo ainda. Toque em Adicionar jogo.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(installed.filter { adding || it.first in saved }, key = { it.first }) { (pkg, name) ->
            Card(Modifier.fillMaxWidth().clickable(enabled = adding) {
                store(if (pkg in saved) saved - pkg else saved + pkg)
            }) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val icon = remember(pkg) {
                        val bmp = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888)
                        pm.getApplicationIcon(pkg).apply { setBounds(0, 0, 96, 96) }.draw(android.graphics.Canvas(bmp))
                        bmp.asImageBitmap()
                    }
                    Image(icon, null, Modifier.size(44.dp))
                    Text(name, Modifier.weight(1f).padding(horizontal = 12.dp))
                    if (adding) Checkbox(checked = pkg in saved, onCheckedChange = null)
                    else Button(onClick = {
                        val game = pm.getLaunchIntentForPackage(pkg)
                        if (!ready || !Settings.canDrawOverlays(ctx) || game == null) {
                            Toast.makeText(ctx, "Conecte o Shizuku e permita a sobreposição (aba Mapear).", Toast.LENGTH_LONG).show()
                        } else {
                            ctx.startForegroundService(Intent(ctx, MapperService::class.java))
                            ctx.startActivity(game)
                        }
                    }) { Text("Iniciar") }
                }
            }
        }
    }
}
