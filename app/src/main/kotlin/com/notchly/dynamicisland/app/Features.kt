package com.notchly.dynamicisland.app

import android.app.AlarmManager
import android.content.Intent
import android.os.SystemClock
import android.provider.AlarmClock
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notchly.dynamicisland.core.*
import com.notchly.dynamicisland.data.SeenApps
import com.notchly.dynamicisland.data.SettingsRepository
import com.notchly.dynamicisland.overlay.rememberNow
import com.notchly.dynamicisland.service.TimerCenter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
private fun FeatureToggle(c: Config, f: Feature) = Toggle(f.label, c.on(f)) { on ->
    setConfig { it.copy(disabledFeatures = if (on) it.disabledFeatures - f else it.disabledFeatures + f) }
}

@Composable
fun FeaturesScreen() {
    val c by SettingsRepository.config.collectAsState()
    val context = LocalContext.current
    NotificationAccessPermission()

    Section("Notifikasi") {
        FeatureToggle(c, Feature.NOTIFICATIONS)
        Range("Durasi tampil", c.notificationSeconds, 2..30, " dtk") { v -> setConfig { it.copy(notificationSeconds = v) } }
        Chips(NotificationFilter.entries, c.notificationFilter, { it.label }) { v ->
            setConfig { it.copy(notificationFilter = v) }
        }
        Toggle("Sembunyikan isi pesan", c.hidePreview) { v -> setConfig { it.copy(hidePreview = v) } }
        AppPicker("Aplikasi diblokir", c.blockedApps) { v -> setConfig { it.copy(blockedApps = v) } }
        AppPicker("Hanya izinkan aplikasi ini", c.allowedOnly) { v -> setConfig { it.copy(allowedOnly = v) } }
        Note("Daftar izin kosong berarti semua aplikasi. Balas cepat hanya muncul bila aplikasi pengirim menyediakannya.")
        val seen = remember { SeenApps(context).all().size }
        Note("$seen aplikasi pernah mengirim notifikasi sejak dipasang.")
    }
    Section("Musik dan media") {
        FeatureToggle(c, Feature.MUSIC)
        Toggle("Gelombang musik", c.waveform, "Animasi hiasan, mikrofon tidak dipakai") { v ->
            setConfig { it.copy(waveform = v) }
        }
        Toggle("Sampul berputar", c.rotateArtwork) { v -> setConfig { it.copy(rotateArtwork = v) } }
    }
    Section("Panggilan") {
        FeatureToggle(c, Feature.CALLS)
        Note("Terima, tolak, dan akhiri memakai tombol dari notifikasi aplikasi telepon. " +
            "Bisu hanya tersedia bila aplikasi itu menyediakan tombolnya.")
    }
    Section("Navigasi") {
        FeatureToggle(c, Feature.NAVIGATION)
        Note("Petunjuk arah dari aplikasi peta, misalnya Google Maps, lewat notifikasi navigasinya.")
    }
    Section("Baterai") {
        FeatureToggle(c, Feature.BATTERY)
        FeatureToggle(c, Feature.LOW_BATTERY)
        ColorPick("Warna normal", c.batteryNormal) { v -> setConfig { it.copy(batteryNormal = v) } }
        ColorPick("Warna rendah (20%)", c.batteryLow) { v -> setConfig { it.copy(batteryLow = v) } }
        ColorPick("Warna kritis (10%)", c.batteryCritical) { v -> setConfig { it.copy(batteryCritical = v) } }
    }
    TimerSection(c)
    StopwatchSection(c)
    Section("Alarm") {
        FeatureToggle(c, Feature.ALARMS)
        val next = onResumeValue { it.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime }
        Text(next?.let {
            "Alarm berikutnya: " + DateTimeFormatter.ofPattern("EEEE HH:mm")
                .format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()))
        } ?: "Tidak ada alarm terjadwal")
        OutlinedButton({ context.open(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }) { Text("Buka aplikasi jam") }
        Note("Hitung mundur muncul satu jam sebelum alarm. Saat berbunyi, tombolnya berasal dari aplikasi jam.")
    }
    PrayerSection(c.on(Feature.PRAYER)) { on ->
        setConfig { it.copy(disabledFeatures = if (on) it.disabledFeatures - Feature.PRAYER else it.disabledFeatures + Feature.PRAYER) }
    }
    Section("Status sistem") {
        Feature.entries.filter { it.system && it != Feature.BATTERY && it != Feature.LOW_BATTERY }
            .forEach { FeatureToggle(c, it) }
        Note("Tangkapan layar dan perekaman layar aplikasi lain tidak dapat dideteksi lewat API resmi, jadi tidak ditampilkan.")
    }
    Section("Prioritas aktivitas") {
        Note("Panggilan, alarm, dan timer selesai tidak pernah disela. Notifikasi baru tampil sebentar, lalu aktivitas utama kembali.")
        c.priority.forEachIndexed { i, kind ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}. ${kind.label}", Modifier.weight(1f))
                fun move(to: Int) = setConfig { cfg ->
                    cfg.copy(priority = cfg.priority.toMutableList().apply { add(to, removeAt(i)) })
                }
                TextButton({ move(i - 1) }, enabled = i > 0) { Text("▲") }
                TextButton({ move(i + 1) }, enabled = i < c.priority.lastIndex) { Text("▼") }
            }
        }
    }
}

@Composable
private fun TimerSection(c: Config) = Section("Timer") {
    FeatureToggle(c, Feature.TIMER)
    val timer by TimerCenter.timer.collectAsState()
    val now = rememberNow(timer.endsAt != null)
    var minutes by remember { mutableStateOf("5") }
    if (timer.active) {
        Text(Format.countdown(timer.endsAt?.let { it - now } ?: timer.remaining), fontSize = 36.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (timer.endsAt != null) Button({ TimerCenter.pauseTimer() }) { Text("Jeda") }
            else Button({ TimerCenter.resumeTimer() }) { Text("Lanjut") }
            OutlinedButton({ TimerCenter.cancelTimer() }) { Text("Batal") }
        }
    } else {
        Chips(listOf(1, 3, 5, 10, 15, 30, 60), minutes.toIntOrNull(), { "$it mnt" }) { minutes = it.toString() }
        OutlinedTextField(minutes, { v -> minutes = v.filter(Char::isDigit).take(3) },
            label = { Text("Menit") }, singleLine = true)
        val value = minutes.toLongOrNull() ?: 0
        Button({ TimerCenter.startTimer(value * 60_000) }, enabled = value > 0) { Text("Mulai") }
    }
}

@Composable
private fun StopwatchSection(c: Config) = Section("Stopwatch") {
    FeatureToggle(c, Feature.STOPWATCH)
    val watch by TimerCenter.watch.collectAsState()
    val now = rememberNow(watch.running, 100)
    val elapsed = watch.elapsed(maxOf(now, watch.startedAt ?: SystemClock.elapsedRealtime()))
    Text("${Format.duration(elapsed)}.${elapsed % 1000 / 100}", fontSize = 36.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ TimerCenter.toggleWatch() }) { Text(if (watch.running) "Stop" else "Mulai") }
        OutlinedButton({ TimerCenter.lap() }, enabled = watch.running) { Text("Lap") }
        OutlinedButton({ TimerCenter.resetWatch() }) { Text("Reset") }
    }
    watch.laps.asReversed().take(20).forEachIndexed { i, lap ->
        Text("Lap ${watch.laps.size - i}: ${Format.duration(lap)}")
    }
}
