package com.b13.mapper.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.b13.mapper.engine.NativeEngine
import com.b13.mapper.profile.ProfileStore
import com.b13.mapper.profile.ScreenSize
import com.b13.mapper.service.MapperService
import com.b13.mapper.service.MapperState
import com.b13.mapper.service.ServiceHub
import com.b13.mapper.shizuku.ShizukuManager
import com.b13.mapper.shizuku.ShizukuState

private val Good = Color(0xFF2E9E5B)
private val Bad = Color(0xFFD64545)

@Composable
fun MapScreen(shizuku: ShizukuManager) {
    val ctx = LocalContext.current
    val tick = MapperState.resumeTick
    val overlayOk = remember(tick) { Settings.canDrawOverlays(ctx) }
    val notifOk = remember(tick) {
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }
    val shizukuOk = shizuku.state == ShizukuState.CONNECTED
    val running = MapperState.running

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        MapperState.resumeTick++
    }

    var text by remember { mutableStateOf(ProfileStore.load(ctx)) }
    var msg by remember { mutableStateOf("") }

    LazyColumn(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (running) "MAPEAMENTO ATIVO" else "MAPEAMENTO PARADO",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (running) Good else Bad
                    )
                    Text(MapperState.status)
                    if (running) {
                        Text(
                            when {
                                MapperState.paused -> "Pausado: teclado e mouse estão liberados para o Android (F12 retoma)."
                                MapperState.aim -> "Modo MIRA: o mouse gira a câmera (F1 volta ao cursor)."
                                else -> "Modo CURSOR: o mouse move a seta do B13 e clica no jogo (F1 muda para mira)."
                            }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !running && shizukuOk && overlayOk,
                            onClick = {
                                ContextCompat.startForegroundService(
                                    ctx,
                                    Intent(ctx, MapperService::class.java).setAction(MapperService.ACTION_START)
                                )
                            }
                        ) { Text("INICIAR MAPEAMENTO") }
                        OutlinedButton(
                            enabled = running,
                            onClick = {
                                ctx.startService(
                                    Intent(ctx, MapperService::class.java).setAction(MapperService.ACTION_STOP)
                                )
                            }
                        ) { Text("PARAR") }
                    }
                }
            }
        }

        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Requisitos", fontWeight = FontWeight.Bold)
                    Requirement("Shizuku conectado", shizukuOk, "Aba Shizuku → CONECTAR SHIZUKU")
                    Requirement("Sobreposição sobre outros apps", overlayOk, "Necessária para desenhar o cursor") {
                        OutlinedButton(onClick = {
                            ctx.startActivity(
                                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                            )
                        }) { Text("Conceder") }
                    }
                    Requirement("Notificação (opcional)", notifOk, "Mostra o botão PARAR enquanto o serviço roda") {
                        if (Build.VERSION.SDK_INT >= 33) {
                            OutlinedButton(onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                                Text("Permitir")
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Como usar", fontWeight = FontWeight.Bold)
                    Text(
                        "1. Abra o jogo em paisagem e inicie o mapeamento por aqui (ou pela notificação).\n" +
                            "2. Enquanto ativo, o B13 captura teclado, mouse e controle: o Android deixa de receber esses dispositivos.\n" +
                            "3. F12 pausa e devolve tudo ao Android. O botão PARAR da notificação também libera.\n" +
                            "4. Os toques são injetados pelo Shizuku. Jogos com antitrapaça podem detectar isso; o app não tenta contornar.",
                        fontSize = 13.sp
                    )
                }
            }
        }

        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Perfil de mapeamento", fontWeight = FontWeight.Bold)
                    Text(
                        "Edição em texto por enquanto. O editor visual de HUD chega na fase 3.",
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 260.dp),
                        textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            val err = NativeEngine.validateProfile(text)
                            if (err.isNotEmpty()) {
                                msg = "Erro no perfil — $err"
                            } else if (!ProfileStore.save(ctx, text)) {
                                msg = "Não foi possível salvar o arquivo."
                            } else {
                                msg = "Perfil salvo."
                                val s = ServiceHub.service
                                if (running && s != null) {
                                    val (w, h) = ScreenSize.landscape(ctx)
                                    val body = text
                                    Thread { try { s.setProfile(body, w, h) } catch (_: Throwable) {} }.start()
                                    msg = "Perfil salvo e aplicado."
                                }
                            }
                        }) { Text("Salvar") }
                        OutlinedButton(onClick = {
                            text = ProfileStore.DEFAULT
                            msg = "Padrão restaurado (toque em Salvar para gravar)."
                        }) { Text("Restaurar padrão") }
                    }
                    if (msg.isNotEmpty()) Text(msg, fontSize = 13.sp)
                }
            }
        }

        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Diagnóstico", fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = { MapperState.refreshDiagnostics() }) { Text("Atualizar") }
                    if (MapperState.diagnostics.isNotEmpty()) {
                        Text(MapperState.diagnostics, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun Requirement(
    name: String,
    ok: Boolean,
    note: String,
    action: @Composable () -> Unit = {}
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        Text(if (ok) "✔" else "✖", color = if (ok) Good else Bad)
        Column(Modifier.weight(1f)) {
            Text(name)
            Text(note, fontSize = 12.sp)
        }
        if (!ok) action()
    }
}
