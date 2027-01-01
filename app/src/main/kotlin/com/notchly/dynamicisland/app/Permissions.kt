package com.notchly.dynamicisland.app

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import com.notchly.dynamicisland.service.PrayerScheduler

private fun Context.own() = Uri.parse("package:$packageName")

private fun status(granted: Boolean, required: Boolean) =
    (if (granted) "Diizinkan" else "Belum diizinkan") + if (required) " · wajib" else " · opsional"

@Composable
private fun Permission(title: String, why: String, granted: Boolean, required: Boolean, action: () -> Unit) {
    Section(title) {
        Note(why)
        Text(status(granted, required), color = if (granted) Color(0xFF30D158) else Color(0xFFFF9F0A))
        OutlinedButton(action) { Text("Buka pengaturan") }
    }
}

@Composable
fun OverlayPermission() {
    val context = LocalContext.current
    Permission(
        "Tampil di atas aplikasi lain", "Dipakai hanya untuk menggambar kapsul island.",
        onResumeValue { Settings.canDrawOverlays(it) }, true,
    ) { context.open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, context.own())) }
}

@Composable
fun NotificationAccessPermission() {
    val context = LocalContext.current
    Permission(
        "Akses notifikasi",
        "Untuk notifikasi, musik, panggilan, dan alarm. Isinya hanya ditampilkan, tidak disimpan atau dikirim ke mana pun.",
        onResumeValue { it.packageName in NotificationManagerCompat.getEnabledListenerPackages(it) }, false,
    ) { context.open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
    if (Build.VERSION.SDK_INT >= 33) Section("Tombol izinnya abu-abu?") {
        Note("Android membatasi APK dari luar Play Store. Buka Info aplikasi, menu titik tiga, pilih Izinkan setelan terbatas.")
        OutlinedButton({ context.open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, context.own())) }) {
            Text("Info aplikasi")
        }
    }
}

@Composable
fun ExtraPermissions() {
    val context = LocalContext.current
    var asked by remember { mutableIntStateOf(0) }
    val post = rememberLauncherForActivityResult(RequestPermission()) { asked++ }
    val notifications = onResumeValue { it.getSystemService(NotificationManager::class.java).areNotificationsEnabled() }
    Permission(
        "Kirim notifikasi", "Untuk pengingat salat dan timer selesai.",
        key(asked) { context.getSystemService(NotificationManager::class.java).areNotificationsEnabled() } || notifications,
        false,
    ) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            asked == 0
        ) post.launch(Manifest.permission.POST_NOTIFICATIONS)
        else context.open(
            if (Build.VERSION.SDK_INT >= 26) Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, context.own()),
        )
    }
    if (Build.VERSION.SDK_INT >= 31) Permission(
        "Alarm presisi", "Agar timer dan pengingat salat tepat waktu.",
        onResumeValue { PrayerScheduler.canBeExact(it) }, false,
    ) { context.open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, context.own())) }
}

@Composable
fun BatteryPermission() {
    val context = LocalContext.current
    Permission(
        "Optimasi baterai", "Kecualikan IslandX Neo agar sistem tidak mematikan island di latar belakang.",
        onResumeValue { it.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(it.packageName) },
        false,
    ) { context.open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
}

@Composable
fun TopLayerPermission() {
    val context = LocalContext.current
    val enabled = onResumeValue {
        Settings.Secure.getString(it.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().contains("${it.packageName}/")
    }
    Permission(
        "Lapisan atas (Aksesibilitas)",
        "Menaruh island di atas status bar dan di layar kunci, serta menyembunyikannya di aplikasi pilihan. " +
            "Isi layar dan ketikan tidak dibaca. Beberapa aplikasi bank menolak layanan aksesibilitas pihak ketiga.",
        enabled, true,
    ) { context.open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
}
