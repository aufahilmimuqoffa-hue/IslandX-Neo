package com.notchly.dynamicisland.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.notchly.dynamicisland.data.SettingsRepository
import com.notchly.dynamicisland.overlay.IslandHub
import kotlinx.coroutines.flow.MutableStateFlow

/** Opsional: memberi lapisan jendela di atas status bar dan nama aplikasi yang sedang dibuka. */
class TopLayerService : AccessibilityService() {
    override fun onServiceConnected() {
        SettingsRepository.init(this)
        instance.value = this
        IslandController.resume(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        // Papan ketik dan panel sistem tidak dianggap berpindah aplikasi.
        if (packageManager.getLaunchIntentForPackage(pkg) != null) IslandHub.foregroundApp.value = pkg
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        instance.value = null
        IslandHub.foregroundApp.value = null
        return false
    }

    companion object {
        val instance = MutableStateFlow<TopLayerService?>(null)
    }
}
