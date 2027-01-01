package com.notchly.dynamicisland.service

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.notchly.dynamicisland.core.*
import com.notchly.dynamicisland.data.PrayerRepository
import com.notchly.dynamicisland.data.SettingsRepository
import com.notchly.dynamicisland.overlay.*
import com.notchly.dynamicisland.overlay.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.format.DateTimeFormatter

private val CLOCK = DateTimeFormatter.ofPattern("HH:mm")

/** Kapsul salat: tampil 30 menit sebelum masuk waktu. */
class PrayerIsland(private val context: Context, private val scope: CoroutineScope) {
    private var job: Job? = null

    fun refresh() {
        job?.cancel()
        IslandHub.remove("prayer")
        if (!SettingsRepository.config.value.on(Feature.PRAYER)) return
        val settings = PrayerRepository(context).settings() ?: return
        job = scope.launch {
            while (true) {
                val next = PrayerTimes.next(Instant.now(), settings) ?: return@launch
                val left = next.at.toEpochMilli() - System.currentTimeMillis()
                if (left > BEFORE) {
                    // Cek berkala: delay() tidak berjalan saat perangkat tidur.
                    delay(minOf(left - BEFORE, 60_000))
                    continue
                }
                val at = SystemClock.elapsedRealtime() + left
                IslandHub.post(
                    IslandActivity("prayer", Kind.PRAYER, next.prayer.label,
                        "Pukul ${CLOCK.format(next.at.atZone(settings.zone))}", countdownTo = at),
                    Details(R.drawable.ic_moon),
                )
                while (System.currentTimeMillis() < next.at.toEpochMilli()) delay(1000)
                IslandHub.post(
                    IslandActivity("prayer", Kind.PRAYER, "Waktu ${next.prayer.label}",
                        CLOCK.format(next.at.atZone(settings.zone)),
                        expiresAt = SystemClock.elapsedRealtime() + 600_000),
                    Details(R.drawable.ic_moon),
                )
                delay(600_000)
            }
        }
    }

    private companion object {
        const val BEFORE = 30 * 60_000L
    }
}

/** Satu alarm berikutnya pada satu waktu, sehingga tidak mungkin ganda. */
object PrayerScheduler {
    fun canBeExact(context: Context) = Build.VERSION.SDK_INT < 31 ||
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun schedule(context: Context, after: Long = System.currentTimeMillis()) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val repo = PrayerRepository(context)
        val settings = repo.settings()
        val wanted = repo.reminders
        val next = if (settings == null || wanted.isEmpty()) null else {
            val today = Instant.ofEpochMilli(after).atZone(settings.zone).toLocalDate()
            (0L..1L).flatMap { PrayerTimes.day(today.plusDays(it), settings) }
                .filter { it.prayer in wanted }
                .flatMap { p ->
                    listOf(0, repo.lead).distinct().map { lead -> Triple(p.at.toEpochMilli() - lead * 60_000L, p, lead) }
                }
                .filter { it.first > after }
                .minByOrNull { it.first }
        }
        val intent = Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.PRAYER)
        next?.let { (fireAt, p, lead) ->
            intent.putExtra("label", p.prayer.label).putExtra("lead", lead).putExtra("fireAt", fireAt)
                .putExtra("time", CLOCK.format(p.at.atZone(settings!!.zone)))
        }
        val pending = PendingIntent.getBroadcast(
            context, 2, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (next == null) return manager.cancel(pending)
        if (canBeExact(context)) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.first, pending)
        else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.first, pending)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SettingsRepository.init(context)
        when (intent.action) {
            TIMER -> TimerCenter.finished(context)
            PRAYER -> {
                val label = intent.getStringExtra("label") ?: return
                val lead = intent.getIntExtra("lead", 0)
                val manager = context.getSystemService(NotificationManager::class.java)
                manager.createNotificationChannel(
                    NotificationChannel("prayer", "Pengingat salat", NotificationManager.IMPORTANCE_HIGH),
                )
                val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
                runCatching {
                    manager.notify(2, NotificationCompat.Builder(context, "prayer")
                        .setSmallIcon(R.drawable.ic_notchly)
                        .setContentTitle(if (lead == 0) "Waktu $label" else "$label $lead menit lagi")
                        .setContentText("Pukul ${intent.getStringExtra("time")}")
                        .setContentIntent(open?.let {
                            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE)
                        })
                        .setAutoCancel(true).build())
                }
                PrayerScheduler.schedule(context, maxOf(System.currentTimeMillis(), intent.getLongExtra("fireAt", 0)))
            }
        }
    }

    companion object {
        const val TIMER = "com.notchly.dynamicisland.TIMER"
        const val PRAYER = "com.notchly.dynamicisland.PRAYER"
    }
}

/** Setelah reboot, pembaruan, atau perubahan jam: jadwalkan ulang dan hidupkan kembali bila diizinkan. */
class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SettingsRepository.init(context)
        PrayerScheduler.schedule(context)
        val boot = intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        if (!boot || !SettingsRepository.config.value.startOnBoot) return
        TimerCenter.init(context)
        // Waktu monotonik mulai dari nol lagi, jadi alarm timer dipasang ulang.
        TimerCenter.timer.value.endsAt?.let { TimerCenter.startTimer(it - SystemClock.elapsedRealtime()) }
        IslandController.resume(context)
    }
}
