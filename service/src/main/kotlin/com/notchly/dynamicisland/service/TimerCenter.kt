package com.notchly.dynamicisland.service

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import com.notchly.dynamicisland.core.*
import com.notchly.dynamicisland.data.SettingsRepository
import com.notchly.dynamicisland.overlay.*
import com.notchly.dynamicisland.overlay.R
import kotlinx.coroutines.flow.MutableStateFlow

/** [endsAt] dalam waktu monotonik; null saat dijeda, [remaining] menyimpan sisa waktunya. */
data class TimerState(val endsAt: Long? = null, val remaining: Long = 0) {
    val active get() = endsAt != null || remaining > 0
}

/** Timer dan stopwatch. Keadaan disimpan agar selamat bila proses dimatikan sistem. */
object TimerCenter {
    val timer = MutableStateFlow(TimerState())
    val watch = MutableStateFlow(Stopwatch())
    private var context: Context? = null
    private var ringtone: Ringtone? = null

    private val prefs get() = context!!.getSharedPreferences("timers", Context.MODE_PRIVATE)
    private fun now() = SystemClock.elapsedRealtime()

    fun init(value: Context) {
        if (context != null) return
        context = value.applicationContext
        val end = prefs.getLong("end", 0)
        val left = prefs.getLong("left", 0)
        timer.value = when {
            end > System.currentTimeMillis() -> TimerState(now() + end - System.currentTimeMillis())
            left > 0 -> TimerState(remaining = left)
            else -> TimerState()
        }
        val started = prefs.getLong("watchStart", 0)
        watch.value = Stopwatch(
            startedAt = if (started > 0) now() - (System.currentTimeMillis() - started) else null,
            stored = prefs.getLong("watchStored", 0),
            laps = prefs.getString("laps", "").orEmpty().split(",").mapNotNull { it.toLongOrNull() },
        )
    }

    private fun save() {
        val t = timer.value
        val w = watch.value
        prefs.edit()
            .putLong("end", t.endsAt?.let { System.currentTimeMillis() + it - now() } ?: 0)
            .putLong("left", t.remaining)
            .putLong("watchStart", w.startedAt?.let { System.currentTimeMillis() - (now() - it) } ?: 0)
            .putLong("watchStored", w.stored)
            .putString("laps", w.laps.joinToString(","))
            .apply()
    }

    fun startTimer(millis: Long) {
        stopRinging()
        timer.value = TimerState(now() + millis)
        schedule()
        changed()
    }

    fun pauseTimer() {
        val end = timer.value.endsAt ?: return
        timer.value = TimerState(remaining = (end - now()).coerceAtLeast(1))
        schedule()
        changed()
    }

    fun resumeTimer() {
        val left = timer.value.remaining
        if (left > 0) startTimer(left)
    }

    fun cancelTimer() {
        timer.value = TimerState()
        stopRinging()
        schedule()
        changed()
    }

    fun toggleWatch() {
        watch.value = if (watch.value.running) watch.value.stop(now()) else watch.value.start(now())
        changed()
    }

    fun lap() {
        watch.value = watch.value.lap(now())
        changed()
    }

    fun resetWatch() {
        watch.value = Stopwatch()
        changed()
    }

    private fun changed() {
        save()
        publish()
    }

    fun publish() {
        if (context == null || !IslandService.running.value) return
        val config = SettingsRepository.config.value
        val t = timer.value
        if (!config.on(Feature.TIMER) || !t.active) IslandHub.remove("timer") else {
            val running = t.endsAt != null
            IslandHub.post(
                IslandActivity(
                    "timer", Kind.TIMER, if (running) "Timer" else "Dijeda",
                    text = if (running) "" else Format.countdown(t.remaining), countdownTo = t.endsAt,
                ),
                Details(R.drawable.ic_timer, actions = listOf(
                    if (running) IslandAction("Jeda") { pauseTimer() } else IslandAction("Lanjut") { resumeTimer() },
                    IslandAction("Batal") { cancelTimer() },
                )),
            )
        }
        val w = watch.value
        if (!config.on(Feature.STOPWATCH) || (!w.running && w.stored == 0L)) IslandHub.remove("watch") else {
            val lastLap = w.laps.lastOrNull()?.let { "Lap ${w.laps.size}: ${Format.duration(it)}" }.orEmpty()
            IslandHub.post(
                IslandActivity(
                    "watch", Kind.STOPWATCH, if (w.running) "Stopwatch" else "Berhenti",
                    text = if (w.running) lastLap else Format.duration(w.stored),
                    since = w.startedAt?.let { it - w.stored },
                ),
                Details(R.drawable.ic_timer, actions = if (w.running) listOf(
                    IslandAction("Stop") { toggleWatch() }, IslandAction("Lap") { lap() },
                ) else listOf(IslandAction("Lanjut") { toggleWatch() }, IslandAction("Reset") { resetWatch() })),
            )
        }
    }

    private fun schedule() {
        val app = context ?: return
        val manager = app.getSystemService(AlarmManager::class.java)
        val pending = PendingIntent.getBroadcast(
            app, 1, Intent(app, AlarmReceiver::class.java).setAction(AlarmReceiver.TIMER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val end = timer.value.endsAt ?: return manager.cancel(pending)
        if (PrayerScheduler.canBeExact(app)) {
            manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, end, pending)
        } else manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, end, pending)
    }

    fun finished(receiver: Context) {
        init(receiver)
        val app = context!!
        timer.value = TimerState()
        save()
        IslandHub.remove("timer")
        val manager = app.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel("timer", "Timer selesai", NotificationManager.IMPORTANCE_HIGH),
        )
        val open = app.packageManager.getLaunchIntentForPackage(app.packageName)
        runCatching {
            manager.notify(3, NotificationCompat.Builder(app, "timer")
                .setSmallIcon(R.drawable.ic_notchly).setContentTitle("Timer selesai")
                .setContentIntent(open?.let { PendingIntent.getActivity(app, 0, it, PendingIntent.FLAG_IMMUTABLE) })
                .setAutoCancel(true).build())
        }
        if (IslandService.running.value) {
            ringtone = runCatching {
                RingtoneManager.getRingtone(app, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))?.apply {
                    audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
                    if (Build.VERSION.SDK_INT >= 28) isLooping = false
                    play()
                }
            }.getOrNull()
            @Suppress("DEPRECATION")
            app.getSystemService(Vibrator::class.java)
                .vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 200, 400), -1))
            IslandHub.post(
                IslandActivity("timerdone", Kind.TIMER_DONE, "Timer selesai", "00:00",
                    expiresAt = now() + 30_000),
                Details(R.drawable.ic_timer, actions = listOf(IslandAction("Matikan") { stopRinging() })),
            )
        }
    }

    fun stopRinging() {
        ringtone?.stop()
        ringtone = null
        IslandHub.remove("timerdone")
    }
}
