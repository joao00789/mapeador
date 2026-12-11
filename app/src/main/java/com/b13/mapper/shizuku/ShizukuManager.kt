package com.b13.mapper.shizuku

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import rikka.shizuku.Shizuku

enum class ShizukuState {
    NOT_INSTALLED,
    NOT_RUNNING,
    UNSUPPORTED_VERSION,
    NO_PERMISSION,
    CONNECTED
}

class ShizukuManager(context: Context) {
    private val appContext = context.applicationContext

    var state by mutableStateOf(ShizukuState.NOT_INSTALLED)
        private set

    /** 2000 = shell (ADB), 0 = root. -1 se desconhecido. */
    var uid by mutableIntStateOf(-1)
        private set

    private val binderReceived = Shizuku.OnBinderReceivedListener { refresh() }
    private val binderDead = Shizuku.OnBinderDeadListener { refresh() }
    private val permissionResult =
        Shizuku.OnRequestPermissionResultListener { _, _ -> refresh() }

    fun start() {
        Shizuku.addBinderReceivedListenerSticky(binderReceived)
        Shizuku.addBinderDeadListener(binderDead)
        Shizuku.addRequestPermissionResultListener(permissionResult)
        refresh()
    }

    fun stop() {
        Shizuku.removeBinderReceivedListener(binderReceived)
        Shizuku.removeBinderDeadListener(binderDead)
        Shizuku.removeRequestPermissionResultListener(permissionResult)
    }

    fun isInstalled(): Boolean = try {
        appContext.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    fun refresh() {
        uid = -1
        if (!isInstalled()) {
            state = ShizukuState.NOT_INSTALLED
            return
        }
        if (!Shizuku.pingBinder()) {
            state = ShizukuState.NOT_RUNNING
            return
        }
        try {
            if (Shizuku.isPreV11()) {
                state = ShizukuState.UNSUPPORTED_VERSION
                return
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                uid = Shizuku.getUid()
                state = ShizukuState.CONNECTED
            } else {
                state = ShizukuState.NO_PERMISSION
            }
        } catch (e: Throwable) {
            state = ShizukuState.NOT_RUNNING
        }
    }

    /** Ação do botão CONECTAR SHIZUKU, conforme o estado atual. */
    fun connect() {
        refresh()
        when (state) {
            ShizukuState.NO_PERMISSION -> {
                try {
                    Shizuku.requestPermission(REQUEST_CODE)
                } catch (e: Throwable) {
                    refresh()
                }
            }
            ShizukuState.NOT_RUNNING, ShizukuState.UNSUPPORTED_VERSION -> openShizukuApp()
            ShizukuState.NOT_INSTALLED -> openUrl(DOWNLOAD_URL)
            ShizukuState.CONNECTED -> Unit
        }
    }

    fun openShizukuApp() {
        val intent = appContext.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(intent)
        } else {
            openUrl(DOWNLOAD_URL)
        }
    }

    private fun openUrl(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            appContext.startActivity(intent)
        } catch (_: Throwable) {
        }
    }

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        const val DOWNLOAD_URL = "https://shizuku.rikka.app/download/"
        private const val REQUEST_CODE = 1301
    }
}
