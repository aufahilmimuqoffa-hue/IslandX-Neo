package com.notchly.dynamicisland.service

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.notchly.dynamicisland.data.SettingsRepository

/** Pintu tunggal untuk menyalakan dan mematikan IslandX Neo. */
object IslandController {
    fun canRun(context: Context) = Settings.canDrawOverlays(context) || TopLayerService.instance.value != null

    fun start(context: Context): Boolean {
        if (!canRun(context)) return false
        SettingsRepository.update { it.copy(enabled = true) }
        return launch(context)
    }

    fun stop(context: Context) {
        SettingsRepository.update { it.copy(enabled = false) }
        context.stopService(Intent(context, IslandService::class.java))
    }

    /** Menghidupkan layanan bila pengguna sebelumnya mengaktifkannya. */
    fun resume(context: Context) {
        if (SettingsRepository.config.value.enabled && canRun(context)) launch(context)
    }

    /** Sistem dapat menolak start dari latar belakang; itu bukan alasan untuk crash. */
    private fun launch(context: Context) = runCatching {
        ContextCompat.startForegroundService(context, Intent(context, IslandService::class.java))
    }.isSuccess
}
