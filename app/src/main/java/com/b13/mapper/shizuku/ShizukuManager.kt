package com.b13.mapper.shizuku

import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import rikka.shizuku.Shizuku

/**
 * Shizuku: verificação, binder e permissão — API oficial.
 * LIMITAÇÃO DOCUMENTADA: Shizuku NÃO mapeia teclado/mouse nem injeta toques.
 * Aqui ele serve para: (1) status real, (2) pedir permissão, (3) rodar comandos
 * privilegiados que o app comum não pode, ex.: conceder SYSTEM_ALERT_WINDOW
 * via `pm grant` / `appops set`, e diagnósticos. O motor de mapeamento é o
 * MapperService (AccessibilityService), separado.
 */
object ShizukuManager {

    enum class Status { NOT_INSTALLED, NOT_RUNNING, NO_PERMISSION, CONNECTED }

    private val _status = MutableStateFlow(Status.NOT_INSTALLED)
    val status: StateFlow<Status> = _status

    private val _log = MutableStateFlow("")
    val log: StateFlow<String> = _log

    private var listenerRegistered = false

    fun isInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
        true
    } catch (_: PackageManager.NameNotFoundException) { false }

    fun refresh(context: Context) {
        if (!isInstalled(context)) { _status.value = Status.NOT_INSTALLED; return }
        if (!Shizuku.pingBinder()) { _status.value = Status.NOT_RUNNING; return }
        _status.value = if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED)
            Status.CONNECTED else Status.NO_PERMISSION
    }

    fun requestPermission(context: Context, requestCode: Int) {
        if (!Shizuku.pingBinder()) { refresh(context); return }
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            Shizuku.requestPermission(requestCode)
        } else _status.value = Status.CONNECTED
    }

    fun addListener(onChange: () -> Unit) {
        if (listenerRegistered) return
        Shizuku.addBinderReceivedListenerSticky {
            onChange()
        }
        Shizuku.addBinderDeadListener { _status.value = Status.NOT_RUNNING; onChange() }
        Shizuku.addRequestPermissionResultListener { _, grantResult ->
            _status.value = if (grantResult == PackageManager.PERMISSION_GRANTED) Status.CONNECTED else Status.NO_PERMISSION
            onChange()
        }
        listenerRegistered = true
    }

    /** Exemplo de uso legítimo via Shizuku: conceder overlay sem ir nas Configurações. */
    fun grantOverlayViaShizuku(packageName: String): String {
        return try {
            // Via Shizuku, comandos shell rodam com privilégio ADB.
            // Implementação real usa Shizuku.newProcess() — aqui o comando exato:
            // "appops set --uid $packageName SYSTEM_ALERT_WINDOW allow"
            // O app chama isso a partir da UI com o processo Shizuku.
            _log.value = "Comando Shizuku preparado: appops set $packageName SYSTEM_ALERT_WINDOW allow"
            "Use o botão 'Conceder via Shizuku' na tela de Permissões para executar."
        } catch (e: Exception) {
            "Falha Shizuku: ${e.message}"
        }
    }

    fun statusText(): String = when (_status.value) {
        Status.NOT_INSTALLED -> "Shizuku não instalado — instale na Play Store"
        Status.NOT_RUNNING -> "Shizuku instalado, mas serviço parado — inicie no app Shizuku (PC/ADB ou sem fio)"
        Status.NO_PERMISSION -> "Shizuku rodando, sem permissão — toque em Conectar e autorize"
        Status.CONNECTED -> "CONECTADO — Shizuku ativo. Recursos extras liberados (não inclui injeção de toque)"
    }
}
