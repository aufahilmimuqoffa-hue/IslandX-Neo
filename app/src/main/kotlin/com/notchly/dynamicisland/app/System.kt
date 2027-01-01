package com.notchly.dynamicisland.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.notchly.dynamicisland.data.SettingsRepository
import com.notchly.dynamicisland.service.IslandController
import com.notchly.dynamicisland.service.IslandService
import com.notchly.dynamicisland.service.NotificationService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun deviceReport(context: Context): String {
    val m = context.resources.displayMetrics
    val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
    val statusBar = if (id > 0) context.resources.getDimensionPixelSize(id) else 0
    val cutout = if (Build.VERSION.SDK_INT >= 29) context.getSystemService(DisplayManager::class.java)
        .getDisplay(Display.DEFAULT_DISPLAY).cutout?.boundingRects?.joinToString { it.toShortString() }
        ?.ifEmpty { "tidak ada" } ?: "tidak ada" else "perlu Android 10 untuk ditampilkan"
    return """
        ${Build.MANUFACTURER} ${Build.MODEL}
        Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})
        Layar ${m.widthPixels}×${m.heightPixels}, kerapatan ${m.density}
        Status bar ${statusBar}px
        Cutout kamera: $cutout
    """.trimIndent()
}

/** Panduan dan halaman khusus pabrikan. Nama komponen dapat berubah antar versi, jadi ada cadangan. */
private data class Oem(val name: String, val steps: String, val screens: List<ComponentName>)

private fun oem(): Oem = when (Build.MANUFACTURER.lowercase()) {
    "oppo", "realme", "oneplus" -> Oem("ColorOS / realme UI",
        "Izinkan Peluncuran otomatis, lalu di Baterai pilih Izinkan aktivitas latar belakang. Kunci IslandX Neo di layar aplikasi terbaru.",
        listOf(ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity")))
    "vivo", "iqoo" -> Oem("Funtouch OS / OriginOS",
        "Aktifkan Mulai otomatis dan izinkan penggunaan daya latar belakang tinggi.",
        listOf(ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")))
    "xiaomi", "redmi", "poco" -> Oem("HyperOS / MIUI",
        "Aktifkan Mulai otomatis, set Penghemat baterai ke Tanpa batasan, dan izinkan Jendela pop-up di Izin lain.",
        listOf(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")))
    "samsung" -> Oem("One UI", "Di Baterai, pilih Tidak dibatasi dan keluarkan IslandX Neo dari Aplikasi tidur.", emptyList())
    "infinix", "tecno", "itel" -> Oem("XOS / HiOS", "Aktifkan Mulai otomatis di Phone Master dan izinkan aktivitas latar belakang.",
        listOf(ComponentName("com.transsion.phonemaster", "com.cyin.himgr.autostart.AutoStartActivity")))
    "asus" -> Oem("ZenUI", "Izinkan di Pengelola mulai otomatis.", emptyList())
    else -> Oem("Android", "Biasanya cukup mengecualikan IslandX Neo dari optimasi baterai.", emptyList())
}

@Composable
fun CompatibilityScreen() {
    val context = LocalContext.current
    Section("Perangkat ini") { Text(deviceReport(context)) }
    val info = remember { oem() }
    Section("Panduan ${info.name}") {
        Text(info.steps)
        OutlinedButton({
            val opened = info.screens.any { context.open(Intent().setComponent(it)) }
            if (!opened) context.open(Intent(
                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:${context.packageName}"),
            ))
        }) { Text("Buka pengaturan terkait") }
    }
    OverlayPermission()
    NotificationAccessPermission()
    ExtraPermissions()
    BatteryPermission()
    TopLayerPermission()
    CameraSettings()
}

@Composable
fun AdvancedScreen() {
    val c by SettingsRepository.config.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Section("Perilaku") {
        Toggle("Sembunyikan saat kosong", c.autoHide) { v -> setConfig { it.copy(autoHide = v) } }
        Toggle("Membesar otomatis", c.autoExpand) { v -> setConfig { it.copy(autoExpand = v) } }
        Range("Mengecil otomatis (0 = tidak)", c.expandedTimeout, 0..30, " dtk") { v -> setConfig { it.copy(expandedTimeout = v) } }
        Toggle("Sembunyikan saat lanskap", c.hideLandscape) { v -> setConfig { it.copy(hideLandscape = v) } }
        Toggle("Tampil di layar kunci", c.showOnLockScreen, "Perlu Lapisan atas. Atur privasinya di Pengaturan, tab Layar kunci.") { v ->
            setConfig { it.copy(showOnLockScreen = v) }
        }
        Toggle("Hidup kembali setelah reboot", c.startOnBoot) { v -> setConfig { it.copy(startOnBoot = v) } }
        AppPicker("Sembunyikan di aplikasi ini", c.hiddenInApps) { v -> setConfig { it.copy(hiddenInApps = v) } }
        Note("Sembunyikan per aplikasi memerlukan Lapisan atas.")
    }
    TopLayerPermission()
    Section("Privasi") {
        Text("Pengaturan disimpan di perangkat. IslandX Neo tidak memiliki izin internet, sehingga data tidak dapat dikirim.")
    }
    Section("Pemecahan masalah") {
        OutlinedButton({
            scope.launch {
                IslandController.stop(context)
                delay(600)
                IslandController.start(context)
            }
        }) { Text("Mulai ulang island") }
        OutlinedButton({
            val report = deviceReport(context) + "\nIsland: ${IslandService.running.value}" +
                "\nAkses notifikasi: ${NotificationService.connected.value}\n$c"
            context.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("IslandX Neo", report))
        }) { Text("Salin info diagnosis") }
        OutlinedButton({ setConfig { it.reset() } }) { Text("Reset ke bawaan") }
        OutlinedButton({ setConfig { it.copy(onboarded = false) } }) { Text("Ulangi panduan awal") }
    }
}

@Composable
fun AboutScreen() {
    val context = LocalContext.current
    Section("IslandX Neo ${BuildConfig.VERSION_NAME}") {
        Text("Dynamic Island penuh warna untuk Android.")
    }
    Section("Developer") {
        Text("Aufa Hilmi M.", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("Instagram @aufa_hlmqf")
        Text("Membuat dan merawat IslandX Neo")
        Button({
            context.open(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://instagram.com/aufa_hlmqf")))
        }) { Text("Buka Instagram") }
    }
    Section("Kebijakan privasi") {
        Text("IslandX Neo membaca notifikasi, sesi media, status baterai dan sistem hanya untuk ditampilkan saat itu juga. " +
            "Isi notifikasi disimpan di memori saja. Yang disimpan di perangkat: pengaturan, lokasi salat, keadaan timer, " +
            "dan nama paket aplikasi pengirim notifikasi. Aplikasi ini tidak memiliki izin internet, iklan, atau analitik. " +
            "Menghapus aplikasi menghapus seluruh data.")
    }
    Section("Lisensi sumber terbuka") {
        Text("Kotlin, kotlinx.coroutines: Apache License 2.0, JetBrains.")
        Text("Jetpack Compose, Material 3, AndroidX (Core, Lifecycle, Activity, DataStore, SavedState): Apache License 2.0, Google.")
        Note("Teks lisensi: apache.org/licenses/LICENSE-2.0")
    }
}
