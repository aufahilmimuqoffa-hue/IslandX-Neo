package com.notchly.dynamicisland.app

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notchly.dynamicisland.core.IslandActivity
import com.notchly.dynamicisland.core.Kind
import com.notchly.dynamicisland.overlay.Details
import com.notchly.dynamicisland.overlay.IslandHub
import com.notchly.dynamicisland.overlay.MediaInfo
import com.notchly.dynamicisland.overlay.R
import com.notchly.dynamicisland.service.IslandController
import com.notchly.dynamicisland.service.IslandService
import com.notchly.dynamicisland.service.TimerCenter

private data class Tile(
    val title: String, val about: String, val icon: Int, val page: Page, val tab: LookTab? = null,
)

private val TILES = listOf(
    Tile("Liquid Glass", "Bahan kaca cair dan pratinjaunya", R.drawable.ic_moon, Page.SETTINGS, LookTab.GLASS),
    Tile("Peristiwa sistem", "Wajah, gembok, volume, baterai", R.drawable.ic_unlock, Page.SETTINGS, LookTab.EVENTS),
    Tile("Layar kunci", "Island saat ponsel terkunci", R.drawable.ic_face, Page.SETTINGS, LookTab.LOCK),
    Tile("Tampilan", "Tema, garis tepi, cahaya, warna", R.drawable.ic_sun, Page.SETTINGS, LookTab.THEME),
    Tile("Bentuk pulau", "Lebar, tinggi, lingkaran, isi diam", R.drawable.ic_notchly, Page.SETTINGS, LookTab.SIZE),
    Tile("Island terbuka", "Liquid glass, blur, hitam, ukuran", R.drawable.ic_bolt, Page.SETTINGS, LookTab.BIG),
    Tile("Multi-aktivitas", "Bulatan, kapsul, atau titik", R.drawable.ic_data, Page.SETTINGS, LookTab.MULTI),
    Tile("Musik", "Equalizer dan warnanya", R.drawable.ic_play, Page.SETTINGS, LookTab.EQ),
    Tile("Animasi", "Pegas, transisi, kecepatan", R.drawable.ic_next, Page.SETTINGS, LookTab.MOTION),
    Tile("Posisi", "Kamera, jarak, mode bawah", R.drawable.ic_phone, Page.SETTINGS, LookTab.CAMERA),
    Tile("Gaya aplikasi", "Warna latar dan kaca bar bawah", R.drawable.ic_sun, Page.SETTINGS, LookTab.APP),
    Tile("Aktivitas", "Notifikasi, navigasi, timer, salat", R.drawable.ic_bell, Page.FEATURES),
    Tile("Gestur", "Ketuk, tahan, dan geser", R.drawable.ic_next, Page.GESTURES),
    Tile("Perangkat", "Izin dan panduan merek ponsel", R.drawable.ic_phone, Page.COMPATIBILITY),
    Tile("Lanjutan", "Perilaku dan pemecahan masalah", R.drawable.ic_timer, Page.ADVANCED),
)

@Composable
fun HomeScreen(go: (Page) -> Unit) {
    var query by remember { mutableStateOf("") }
    OutlinedTextField(
        query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("Cari fitur") },
        singleLine = true, shape = RoundedCornerShape(20.dp),
    )
    val shown = TILES.filter { it.title.contains(query, true) || it.about.contains(query, true) }
    if (shown.isEmpty()) Note("Tidak ada fitur yang cocok.")
    shown.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), Arrangement.spacedBy(14.dp)) {
            pair.forEach { tile ->
                Column(
                    Modifier.weight(1f).fillMaxHeight().glassCard(RoundedCornerShape(28.dp))
                        .clickable {
                            tile.tab?.let { lookTab = it }
                            go(tile.page)
                        }
                        .testTag(if (tile.tab != null) "tile_${tile.tab.name}" else "tile_${tile.page.name}")
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(0.08f)),
                        Alignment.Center,
                    ) { Icon(painterResource(tile.icon), null, Modifier.size(26.dp), MaterialTheme.colorScheme.primary) }
                    Text(tile.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Note(tile.about)
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
fun SetupScreen() {
    val context = LocalContext.current
    val running by IslandService.running.collectAsState()
    val allowed = onResumeValue { IslandController.canRun(it) }
    TileSection()
    Section("Status") {
        Text(
            when {
                running -> "Island sedang berjalan"
                allowed -> "Semua siap. Ketuk Mulai."
                else -> "Beri izin tampil di atas aplikasi dulu."
            },
            fontSize = 17.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button({ IslandController.start(context) }, Modifier.weight(1f), enabled = allowed && !running) { Text("Mulai") }
            OutlinedButton({ IslandController.stop(context) }, Modifier.weight(1f), enabled = running) { Text("Berhenti") }
        }
    }
    OverlayPermission()
    NotificationAccessPermission()
    ExtraPermissions()
    BatteryPermission()
    TopLayerPermission()
}

/** Contoh aktivitas untuk melihat island; diberi nama "Contoh" agar tidak tertukar dengan yang asli. */
@Composable
fun TryScreen() {
    val running by IslandService.running.collectAsState()
    if (!running) Section("Island belum berjalan") { Note("Buka Penyiapan lalu ketuk Mulai.") }
    Section("Coba di island") {
        @Composable
        fun action(label: String, run: () -> Unit) =
            Button(run, Modifier.fillMaxWidth(), enabled = running) { Text(label) }
        action("Stopwatch") { TimerCenter.toggleWatch() }
        action("Timer 1 menit") { TimerCenter.startTimer(60_000) }
        action("Contoh navigasi") {
            IslandHub.post(
                IslandActivity("nav:contoh", Kind.NAVIGATION, "Contoh: belok kiri", "200 m"),
                Details(icon = R.drawable.ic_nav),
            )
        }
        action("Contoh musik") {
            IslandHub.post(
                IslandActivity("media:contoh", Kind.MEDIA, "Contoh lagu", "Penyanyi"),
                Details(icon = R.drawable.ic_play, media = MediaInfo(
                    true, 200_000, 0, SystemClock.elapsedRealtime(), 1f, {}, {})),
            )
        }
        OutlinedButton({
            IslandHub.remove("nav:contoh")
            IslandHub.remove("media:contoh")
            TimerCenter.cancelTimer()
            TimerCenter.resetWatch()
        }, Modifier.fillMaxWidth()) { Text("Hentikan contoh, timer, dan stopwatch") }
        Note("Jalankan dua atau lebih untuk melihat bulatan di samping pulau.")
    }
}
