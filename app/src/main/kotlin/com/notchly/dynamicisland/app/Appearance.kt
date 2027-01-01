package com.notchly.dynamicisland.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import com.notchly.dynamicisland.overlay.Equalizer
import com.notchly.dynamicisland.overlay.kindColor
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notchly.dynamicisland.core.*
import com.notchly.dynamicisland.data.SettingsRepository
import com.notchly.dynamicisland.overlay.capsule
import com.notchly.dynamicisland.overlay.skinOf
import com.notchly.dynamicisland.overlay.glass.GlassMaterial

/** Setiap tema ditampilkan sebagai pratinjau sebelum dipilih. */
@Composable
fun ThemePicker() {
    val config by SettingsRepository.config.collectAsState()
    ThemeId.entries.forEach { id ->
        val sample = config.copy(theme = id)
        val skin = skinOf(sample)
        Card(Modifier.fillMaxWidth().clickable { setConfig { it.copy(theme = id) } }, colors = CardDefaults.cardColors(containerColor = CARD)) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(config.theme == id, { setConfig { it.copy(theme = id) } })
                Text(id.label, Modifier.weight(1f))
                val glass = GlassMaterial.from(config.glass).takeIf { id == ThemeId.LIQUID }
                Row(
                    Modifier.size(120.dp, 32.dp).capsule(skin, sample, glass, radius = minOf(skin.radius, 16).dp)
                        .padding(horizontal = 12.dp),
                    Arrangement.SpaceBetween, Alignment.CenterVertically,
                ) {
                    Text("●", color = Color(skin.icon), fontSize = 12.sp)
                    Text("Aa 12:00", color = Color(skin.text), fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun CameraSettings() {
    val c by SettingsRepository.config.collectAsState()
    Section("Penjajaran kamera") {
        Chips(CameraAlign.entries, c.cameraAlign, { it.label }) { v -> setConfig { it.copy(cameraAlign = v) } }
        Range("Posisi horizontal", c.offsetX, -200..200, " dp") { v -> setConfig { it.copy(offsetX = v) } }
        Range("Posisi vertikal", c.offsetY, -40..120, " dp") { v -> setConfig { it.copy(offsetY = v) } }
        Range("Jarak atas (tanpa kamera)", c.topMargin, 0..60, " dp") { v -> setConfig { it.copy(topMargin = v) } }
        Range("Lebar kamera (0 = otomatis)", c.cameraWidth, 0..140, " dp") { v -> setConfig { it.copy(cameraWidth = v) } }
    }
}

enum class LookTab(val label: String, val words: String) {
    GLASS("Liquid Glass", "kaca cair buram blur pantulan tint kepekatan bayangan kilap warna"),
    EVENTS("Peristiwa", "sistem volume senter wajah gembok baterai senyap getar pesawat wifi bluetooth hotspot nfc lokasi rotasi animasi"),
    LOCK("Layar kunci", "lock terkunci notifikasi privasi"),
    THEME("Tema", "warna garis tepi cahaya sistem bawaan neon amoled efek"),
    SIZE("Bentuk", "lebar tinggi notch pil sudut ikon huruf skala ringkas"),
    BIG("Terbuka", "diperbesar kartu gaya hitam aksen pesan tombol"),
    MULTI("Multi-aktivitas", "bulatan kapsul titik stopwatch navigasi"),
    MOTION("Animasi", "pegas pantul kenyal transisi kecepatan"),
    EQ("Equalizer", "musik batang pelangi"),
    CAMERA("Posisi", "kamera jarak samping bawah"),
    APP("Aplikasi", "bar bawah latar gaya"),
}

/** Tab yang sedang dibuka; ubin Beranda mengaturnya sebelum pindah halaman. */
var lookTab by mutableStateOf(LookTab.GLASS)

@Composable
fun AppearanceScreen() {
    val c by SettingsRepository.config.collectAsState()
    PhonePreview(c, forceBig = lookTab == LookTab.BIG)
    var query by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(
        query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("Cari pengaturan") },
        singleLine = true, shape = RoundedCornerShape(20.dp),
    )
    val found = LookTab.entries.filter { it.label.contains(query, true) || it.words.contains(query.trim(), true) }
    if (found.isEmpty()) Note("Tidak ada pengaturan yang cocok.")
    else Chips(found, lookTab, { it.label }) { lookTab = it }
    when (lookTab) {
        LookTab.GLASS -> GlassTab(c)
        LookTab.EVENTS -> EventsTab(c)
        LookTab.LOCK -> LockTab(c)
        LookTab.THEME -> ThemeTab(c)
        LookTab.SIZE -> SizeTab(c)
        LookTab.BIG -> ExpandedTab(c)
        LookTab.MULTI -> MultiTab(c)
        LookTab.MOTION -> MotionTab(c)
        LookTab.EQ -> EqualizerTab(c)
        LookTab.CAMERA -> {
            CameraSettings()
            Section("Mode bawah") {
                Toggle("Pulau di bawah layar", c.bottomMode, "Jarak dari bawah diatur lewat Jarak atas dan Posisi vertikal") { v ->
                    setConfig { it.copy(bottomMode = v) }
                }
            }
        }
        LookTab.APP -> AppTab(c)
    }
    OutlinedButton({ setConfig { it.reset() } }) { Text("Kembalikan ke bawaan") }
}

/** Sakelar "otomatis" ditambah pemilih warna; 0 berarti otomatis. */
@Composable
private fun OptionalColor(title: String, value: Long, start: Long, onPick: (Long) -> Unit) {
    Toggle("$title otomatis", value == 0L) { auto -> onPick(if (auto) 0 else start) }
    if (value != 0L) ColorPick(title, value, onPick)
}

@Composable
private fun AppTab(c: Config) = Section("Gaya aplikasi") {
    Chips(AppTheme.entries, c.appTheme, { it.label }) { v -> setConfig { it.copy(appTheme = v) } }
    Range("Kepekatan bar kaca", c.navOpacity, 5..90, "%") { v -> setConfig { it.copy(navOpacity = v) } }
    Range("Keburaman bar kaca", c.navBlur, 0..40, " dp") { v -> setConfig { it.copy(navBlur = v) } }
    Note("Buram di belakang bar memerlukan Android 12 atau lebih baru.")
}

@Composable
private fun ThemeTab(c: Config) {
    Section("Tema") { ThemePicker() }
    if (c.theme == ThemeId.CUSTOM) Section("Warna tema kustom") {
        fun custom(change: (Palette) -> Palette) = setConfig { it.copy(custom = change(it.custom)) }
        ColorPick("Warna kapsul", c.custom.background) { v -> custom { it.copy(background = v) } }
        ColorPick("Warna teks", c.custom.text) { v -> custom { it.copy(text = v) } }
        ColorPick("Warna ikon", c.custom.icon) { v -> custom { it.copy(icon = v) } }
        ColorPick("Warna garis tepi", c.custom.border) { v -> custom { it.copy(border = v) } }
        Toggle("Garis tepi bercahaya", c.custom.glow) { v -> custom { it.copy(glow = v) } }
        Toggle("Kilau kaca", c.custom.glass) { v -> custom { it.copy(glass = v) } }
    } else OutlinedButton({
        setConfig { it.copy(custom = it.palette(), theme = ThemeId.CUSTOM) }
    }) { Text("Salin tema ini ke Tema Kustom") }
    Section("Garis tepi dan cahaya") {
        Chips(BorderStyle.entries, c.borderStyle, { it.label }) { v -> setConfig { it.copy(borderStyle = v) } }
        Range("Tebal garis (×0,1 dp)", c.borderWidth, 5..40) { v -> setConfig { it.copy(borderWidth = v) } }
        Range("Kekuatan cahaya", c.glow, 0..100, "%") { v -> setConfig { it.copy(glow = v) } }
        Toggle("Cahaya berdenyut", c.glowPulse) { v -> setConfig { it.copy(glowPulse = v) } }
    }
    Section("Warna pulau") {
        OptionalColor("Warna latar", c.compactColor, 0xFF000000) { v -> setConfig { it.copy(compactColor = v) } }
        OptionalColor("Warna teks", c.textColor, 0xFFFFFFFF) { v -> setConfig { it.copy(textColor = v) } }
        Note("Berlaku untuk semua tulisan di island: judul, pesan, waktu, dan angka.")
    }
    Section("Efek") {
        Range("Kepekatan", c.opacity, 40..100, "%") { v -> setConfig { it.copy(opacity = v) } }
        Range("Bayangan (-1 = ikut tema)", c.shadow, -1..32, " dp") { v -> setConfig { it.copy(shadow = v) } }
    }
}

@Composable
private fun SizeTab(c: Config) {
    Section("Bentuk") {
        Chips(IslandShape.entries, c.shape, { it.label }) { v -> setConfig { it.copy(shape = v) } }
        Note("Notch bawaan menempel di tepi atas. Untuk warna seperti sistem, pilih tema Sistem bawaan.")
    }
    Section("Pulau ringkas") {
        Range("Lebar saat diam (di luar lubang kamera)", c.width, 10..280, " dp") { v -> setConfig { it.copy(width = v) } }
        Toggle("Lebih panjang saat ada aktivitas", c.longOnEvent) { v -> setConfig { it.copy(longOnEvent = v) } }
        if (c.longOnEvent) Range("Lebar saat ada aktivitas", c.eventWidth, 24..300, " dp") { v -> setConfig { it.copy(eventWidth = v) } }
        Toggle("Lingkaran saat diam", c.circleIdle) { v -> setConfig { it.copy(circleIdle = v) } }
        Text("Isi saat diam")
        Chips(IdleContent.entries, c.idleContent, { it.label }) { v -> setConfig { it.copy(idleContent = v) } }
        Toggle("Tampilkan judul di pulau ringkas", c.compactTitle) { v -> setConfig { it.copy(compactTitle = v) } }
        Toggle("Lebar mengikuti isi", c.fitContent, "Kapsul pas dengan ikonnya; \"Lebar saat ada aktivitas\" diabaikan") { v ->
            setConfig { it.copy(fitContent = v) }
        }
        Range("Jarak ikon dari kamera", c.cameraGap, -30..60, " dp") { v -> setConfig { it.copy(cameraGap = v) } }
        Range("Jarak antar ikon di dalam kapsul", c.iconGap, 0..60, " dp") { v -> setConfig { it.copy(iconGap = v) } }
        Range("Jarak ke bulatan di sampingnya", c.bubbleGap, 2..40, " dp") { v -> setConfig { it.copy(bubbleGap = v) } }
        Text("Tulisan yang panjang")
        Chips(TextMode.entries, c.textMode, { it.label }) { v -> setConfig { it.copy(textMode = v) } }
        Range("Skala saat ditekan", c.pressScale, 80..100, "%") { v -> setConfig { it.copy(pressScale = v) } }
        Range("Tinggi kapsul", c.height, 12..56, " dp") { v -> setConfig { it.copy(height = v) } }
        Range("Sudut (-1 = ikut tema)", c.cornerRadius, -1..50, " dp") { v -> setConfig { it.copy(cornerRadius = v) } }
        Range("Jarak dalam kiri", c.paddingLeft, 0..32, " dp") { v -> setConfig { it.copy(paddingLeft = v) } }
        Range("Jarak dalam kanan", c.paddingRight, 0..32, " dp") { v -> setConfig { it.copy(paddingRight = v) } }
        Range("Skala tampilan", c.scale, 70..140, "%") { v -> setConfig { it.copy(scale = v) } }
        Range("Ukuran ikon", c.iconSize, 8..36, " dp") { v -> setConfig { it.copy(iconSize = v) } }
        Range("Ukuran huruf", c.fontSize, 7..19, " sp") { v -> setConfig { it.copy(fontSize = v) } }
    }
}

@Composable
private fun ExpandedTab(c: Config) {
    Section("Gaya saat diperbesar") {
        Chips(IslandStyle.entries, c.expandedStyle, { it.label }) { v -> setConfig { it.copy(expandedStyle = v) } }
        if (c.expandedStyle == IslandStyle.BLUR) Note(
            "Latar layar diburamkan di Android 12+ yang mendukung buram jendela. Di perangkat lain tampil sebagai kaca gelap.")
        if (c.expandedStyle == IslandStyle.GLASS || c.expandedStyle == IslandStyle.BLUR) {
            Range("Kepekatan kaca", c.expandedOpacity, 50..100, "%") { v -> setConfig { it.copy(expandedOpacity = v) } }
        }
        Toggle("Cahaya mengalir di tepi", c.flowLight) { v -> setConfig { it.copy(flowLight = v) } }
    }
    Section("Kartu musik dan gestur") {
        Text("Ikon lagu")
        Chips(MediaIcon.entries, c.mediaIcon, { it.label }) { v -> setConfig { it.copy(mediaIcon = v) } }
        if (c.mediaIcon == MediaIcon.ART) Toggle("Sampul lagu berputar", c.rotateArtwork) { v -> setConfig { it.copy(rotateArtwork = v) } }
        Toggle("Lingkaran progres lagu", c.songRing, "Terisi penuh seiring berjalannya lagu") { v -> setConfig { it.copy(songRing = v) } }
        Text("Hiasan kartu musik")
        Chips(MusicDecor.entries, c.musicDecor, { it.label }) { v -> setConfig { it.copy(musicDecor = v) } }
        Toggle("Geser kartu untuk menghilangkan", c.swipeDismiss, "Geser ke kiri atau kanan saat diperbesar") { v ->
            setConfig { it.copy(swipeDismiss = v) }
        }
        Toggle("Samarkan status bar saat diperbesar", c.barVeil, "Perlu lapisan atas (Aksesibilitas)") { v ->
            setConfig { it.copy(barVeil = v) }
        }
    }
    Section("Ikon, tulisan, dan neon") {
        Toggle("Cahaya neon", c.neon, "Pendar pada ikon, tulisan, lingkaran, dan equalizer") { v -> setConfig { it.copy(neon = v) } }
        OptionalColor("Warna ikon peristiwa", c.iconColor, 0xFF00F5FF) { v -> setConfig { it.copy(iconColor = v) } }
        OptionalColor("Warna huruf", c.textColor, 0xFF39FF14) { v -> setConfig { it.copy(textColor = v) } }
        Toggle("Warna musik mengikuti sampul", c.artColor, "Lingkaran, equalizer, dan hiasan") { v -> setConfig { it.copy(artColor = v) } }
        Toggle("Pengecasan mengikuti warna island", c.chargeIsland) { v -> setConfig { it.copy(chargeIsland = v) } }
    }
    Section("Warna aksen") {
        Toggle("Otomatis", c.accent == 0L, "Warna mengikuti jenis aktivitas atau tema") { on ->
            setConfig { it.copy(accent = if (on) 0 else 0xFF35E0C2) }
        }
        if (c.accent != 0L) ColorPick("Pilih warna", c.accent) { v -> setConfig { it.copy(accent = v) } }
        Toggle("Warna-warni per aktivitas", c.colorful) { v -> setConfig { it.copy(colorful = v) } }
    }
    Section("Ukuran saat diperbesar") {
        Range("Panjang (lebar)", c.expandedWidth, 260..420, " dp") { v -> setConfig { it.copy(expandedWidth = v) } }
        Range("Tinggi minimum (0 = ikut isi)", c.expandedHeight, 0..320, " dp") { v -> setConfig { it.copy(expandedHeight = v) } }
        Range("Lengkung sudut", c.expandedRadius, 8..60, " dp") { v -> setConfig { it.copy(expandedRadius = v) } }
        Range("Jarak dalam", c.expandedPadding, 8..36, " dp") { v -> setConfig { it.copy(expandedPadding = v) } }
    }
    Section("Isi kartu") {
        Toggle("Kartu terpisah", c.separateCard, "Pulau kecil tetap di kamera, kartu muncul di bawahnya") { v ->
            setConfig { it.copy(separateCard = v) }
        }
        Toggle("Tampilkan nama aplikasi", c.showAppName) { v -> setConfig { it.copy(showAppName = v) } }
        Toggle("Tampilkan tombol teks", c.showActions) { v -> setConfig { it.copy(showActions = v) } }
        Range("Baris pesan maksimum", c.messageLines, 1..8) { v -> setConfig { it.copy(messageLines = v) } }
    }
}

@Composable
private fun MultiTab(c: Config) = Section("Banyak aktivitas sekaligus") {
    Toggle("Tampilkan aktivitas lain", c.split) { v -> setConfig { it.copy(split = v) } }
    Chips(MultiStyle.entries, c.multiStyle, { it.label }) { v -> setConfig { it.copy(multiStyle = v) } }
    if (c.multiStyle == MultiStyle.BUBBLES) {
        Range("Ukuran bulatan (0 = setinggi pulau)", c.bubbleSize, 0..60, " dp") { v -> setConfig { it.copy(bubbleSize = v) } }
        Range("Jarak antarbulatan", c.bubbleGap, 2..40, " dp") { v -> setConfig { it.copy(bubbleGap = v) } }
        Range("Jumlah bulatan maksimum", c.bubbleMax, 1..5) { v -> setConfig { it.copy(bubbleMax = v) } }
    }
    Note("Ketuk bulatan, kapsul kecil, atau titik untuk menjadikannya yang utama.")
}

@Composable
private fun MotionTab(c: Config) = Section("Mesin animasi") {
    Text("Gaya memperbesar")
    Chips(MotionStyle.entries, c.expandStyle, { it.label }) { v -> setConfig { it.copy(expandStyle = v) } }
    Text("Gaya mengecilkan")
    Chips(MotionStyle.entries, c.collapseStyle, { it.label }) { v -> setConfig { it.copy(collapseStyle = v) } }
    Text("Transisi isi")
    Chips(Transition.entries, c.transition, { it.label }) { v -> setConfig { it.copy(transition = v) } }
    Range("Kecepatan", c.speed, 50..200, "%") { v -> setConfig { it.copy(speed = v) } }
    Range("Kekakuan pegas (kecil = lebih lembut)", c.stiffness, 120..900) { v -> setConfig { it.copy(stiffness = v) } }
    Range("Durasi pudar", c.fadeMillis, 80..500, " ms") { v -> setConfig { it.copy(fadeMillis = v) } }
    Note("Animasi mengikuti refresh rate layar (60/90/120 Hz).")
}

@Composable
private fun EqualizerTab(c: Config) = Section("Equalizer musik") {
    val context = androidx.compose.ui.platform.LocalContext.current
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted -> setConfig { it.copy(beatSync = granted) } }
    Toggle("Ikuti ketukan musik", c.beatSync, "Membaca suara yang sedang diputar; butuh izin Rekam audio") { v ->
        if (v && context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) ask.launch(android.Manifest.permission.RECORD_AUDIO)
        else setConfig { it.copy(beatSync = v) }
    }
    Toggle("Tampilkan equalizer", c.waveform) { v -> setConfig { it.copy(waveform = v) } }
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.Black).padding(18.dp),
        Alignment.Center,
    ) { Equalizer(c, true, Color(c.accent.takeIf { it != 0L } ?: kindColor(Kind.MEDIA)), 48.dp) }
    Chips(EqStyle.entries, c.eqStyle, { it.label }) { v -> setConfig { it.copy(eqStyle = v) } }
    Range("Jumlah batang", c.eqBars, 3..9) { v -> setConfig { it.copy(eqBars = v) } }
    Range("Tebal batang", c.eqBarWidth, 2..6, " dp") { v -> setConfig { it.copy(eqBarWidth = v) } }
    Toggle("Puncak melayang (Batang dan Cermin)", c.eqPeaks) { v -> setConfig { it.copy(eqPeaks = v) } }
    Range("Kecepatan", c.eqSpeed, 50..200, "%") { v -> setConfig { it.copy(eqSpeed = v) } }
    Toggle("Warna pelangi", c.eqRainbow) { v -> setConfig { it.copy(eqRainbow = v) } }
    Note("Tanpa \"Ikuti ketukan\", gerakannya animasi hiasan. Saat aktif, Android meminta izin Rekam audio untuk " +
        "membaca suara keluaran; tidak ada yang direkam atau disimpan. Di sebagian perangkat tidak bisa, lalu " +
        "equalizer kembali ke animasi biasa.")
}
