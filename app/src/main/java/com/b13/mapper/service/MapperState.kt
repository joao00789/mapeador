package com.b13.mapper.service

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

data class LowDevice(
    val path: String,
    val name: String,
    val bus: String,
    val ids: String,
    val roles: String
)

/** Estado observável pela interface. Só deve ser alterado na thread principal. */
object MapperState {
    var running by mutableStateOf(false)
    var status by mutableStateOf("Parado")
    var aim by mutableStateOf(false)
    var paused by mutableStateOf(false)

    /** Incrementado quando o app volta ao primeiro plano (reavalia permissões). */
    var resumeTick by mutableIntStateOf(0)

    var lowDevices by mutableStateOf<List<LowDevice>>(emptyList())
    var lowDevicesMsg by mutableStateOf("")
    var diagnostics by mutableStateOf("")

    private val main = Handler(Looper.getMainLooper())

    /** Lê os dispositivos via evdev no processo do Shizuku (mostra USB/Bluetooth). */
    fun refreshDevices(ctx: Context) {
        lowDevicesMsg = "Lendo…"
        ServiceHub.runWhenBound(ctx) { s ->
            val text = try {
                s.listDevices()
            } catch (t: Throwable) {
                "ERRO: ${t.message}"
            }
            main.post {
                if (text.startsWith("ERRO")) {
                    lowDevices = emptyList()
                    lowDevicesMsg = text
                } else {
                    lowDevices = text.lineSequence().filter { it.isNotBlank() }.mapNotNull { line ->
                        val p = line.split('\t')
                        if (p.size >= 5) LowDevice(p[0], p[1], p[2], p[3], p[4]) else null
                    }.toList()
                    lowDevicesMsg = if (lowDevices.isEmpty()) "Nenhum teclado, mouse ou controle encontrado." else ""
                }
                if (!running) ServiceHub.unbind()
            }
        }
    }

    fun refreshDiagnostics() {
        val s = ServiceHub.service ?: run {
            diagnostics = "Serviço do Shizuku não está ativo."
            return
        }
        Thread {
            val d = try {
                "UID do serviço: ${s.uid} · ${s.diagnostics()}"
            } catch (t: Throwable) {
                "ERRO: ${t.message}"
            }
            main.post { diagnostics = d }
        }.start()
    }
}
