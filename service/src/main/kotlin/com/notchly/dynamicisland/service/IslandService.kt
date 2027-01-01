package com.notchly.dynamicisland.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.SystemClock
import android.view.WindowManager.LayoutParams
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.notchly.dynamicisland.core.Feature
import com.notchly.dynamicisland.core.Kind
import com.notchly.dynamicisland.data.SettingsRepository
import com.notchly.dynamicisland.overlay.IslandHub
import com.notchly.dynamicisland.overlay.OverlayWindow
import com.notchly.dynamicisland.overlay.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Hidup hanya selama island aktif. Memegang jendela dan seluruh pemantau sistem. */
class IslandService : LifecycleService() {
    private var window: OverlayWindow? = null
    private var monitor: SystemMonitor? = null
    private lateinit var prayer: PrayerIsland

    override fun onCreate() {
        super.onCreate()
        SettingsRepository.init(this)
        if (!foreground()) return stopSelf()
        if (!IslandController.canRun(this)) return stopSelf()
        running.value = true
        TimerCenter.init(this)
        prayer = PrayerIsland(this, lifecycleScope)
        monitor = SystemMonitor(this).also { it.start() }

        // Jendela dipindah ke lapisan aksesibilitas bila pengguna mengaktifkannya.
        lifecycleScope.launch {
            combine(
                TopLayerService.instance,
                SettingsRepository.config.map { it.showOnLockScreen }.distinctUntilChanged(),
            ) { top, wanted -> top to wanted }.collect { (top, _) -> attach(top) }
        }
        lifecycleScope.launch {
            SettingsRepository.config.collect { c ->
                IslandHub.manager.setPriority(c.priority)
                Feature.entries.filterNot(c::on).forEach(::clear)
                if (c.on(Feature.TIMER) || c.on(Feature.STOPWATCH)) TimerCenter.publish()
            }
        }
        lifecycleScope.launch {
            SettingsRepository.config.map { it.on(Feature.PRAYER) }.distinctUntilChanged()
                .collect { prayer.refresh() }
        }
        lifecycleScope.launch {
            IslandHub.state.collectLatest {
                val at = it.nextExpiry ?: return@collectLatest
                delay(at - SystemClock.elapsedRealtime())
                // Aktivitas tidak boleh hilang saat pengguna sedang membacanya atau membalas.
                while (IslandHub.replying.value) delay(500)
                IslandHub.manager.expire(SystemClock.elapsedRealtime())
                IslandHub.prune()
            }
        }
        lifecycleScope.launch {
            val opened = HashSet<String>()
            combine(IslandHub.state, IslandHub.replying) { s, r -> s to r }.collectLatest { (state, replying) ->
                val config = SettingsRepository.config.value
                val item = state.current ?: run { opened.clear(); return@collectLatest }
                val attention = item.kind == Kind.CALL || item.kind == Kind.ALARM ||
                    item.kind == Kind.TIMER_DONE || item.kind == Kind.PRAYER
                if (config.autoExpand && !state.expanded && (attention || item.peek && item.kind == Kind.NOTIFICATION) &&
                    opened.add(item.id)
                ) IslandHub.manager.expand()
                if (state.expanded && !replying && !item.kind.urgent && config.expandedTimeout > 0) {
                    delay(config.expandedTimeout * 1000L)
                    IslandHub.manager.collapse()
                }
            }
        }
        NotificationService.instance?.replay()
    }

    private fun attach(top: TopLayerService?) {
        window?.hide()
        window = null
        val next = if (top != null) OverlayWindow(top, LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
        else if (android.provider.Settings.canDrawOverlays(this)) OverlayWindow(this, LayoutParams.TYPE_APPLICATION_OVERLAY)
        else null
        if (next != null && next.show()) window = next else stopSelf()
    }

    private fun clear(feature: Feature) {
        val id = when (feature) {
            Feature.NOTIFICATIONS -> "notif"
            Feature.MUSIC -> "media"
            Feature.CALLS -> "call"
            Feature.NAVIGATION -> "nav"
            Feature.ALARMS -> "alarm"
            Feature.TIMER -> "timer"
            Feature.STOPWATCH -> "watch"
            Feature.PRAYER -> "prayer"
            Feature.BATTERY -> "battery"
            Feature.LOW_BATTERY -> "lowbattery"
            else -> "sys:${feature.name}"
        }
        IslandHub.removeWhere(id)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_REFRESH && running.value) {
            prayer.refresh()
            TimerCenter.publish()
        }
        return START_STICKY
    }

    private fun foreground(): Boolean {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("island", "Island aktif", NotificationManager.IMPORTANCE_MIN),
        )
        val open = packageManager.getLaunchIntentForPackage(packageName)
        val notification: Notification = NotificationCompat.Builder(this, "island")
            .setSmallIcon(R.drawable.ic_notchly)
            .setContentTitle("IslandX Neo aktif")
            .setContentIntent(open?.let { PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE) })
            .setOngoing(true)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        return runCatching { ServiceCompat.startForeground(this, 1, notification, type) }.isSuccess
    }

    override fun onDestroy() {
        window?.hide()
        window = null
        monitor?.stop()
        monitor = null
        IslandHub.clear()
        running.value = false
        super.onDestroy()
    }

    companion object {
        const val ACTION_REFRESH = "com.notchly.dynamicisland.REFRESH"
        val running = MutableStateFlow(false)
    }
}
