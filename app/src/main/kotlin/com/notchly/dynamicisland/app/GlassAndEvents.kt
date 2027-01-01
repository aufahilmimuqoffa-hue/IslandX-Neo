package com.notchly.dynamicisland.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notchly.dynamicisland.core.*
import com.notchly.dynamicisland.overlay.demoEvent
import com.notchly.dynamicisland.overlay.glass.GlassMaterial
import com.notchly.dynamicisland.overlay.glass.GlassRenderer
import com.notchly.dynamicisland.overlay.rememberPhase
import com.notchly.dynamicisland.service.IslandService

/** Tiga keping kaca di atas latar bergaris warna, agar tembus pandang dan pantulannya terlihat. */
@Composable
private fun GlassStage(c: Config) {
    val material = remember(c.glass) { GlassMaterial.from(c.glass) }
    val renderer = remember { GlassRenderer() }
    val phase = rememberPhase(c)
    Box(Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(30.dp)).testTag("glass_stage")) {
        Canvas(Modifier.fillMaxSize()) {
            val colors = listOf(0xFFFF4D8D, 0xFFFF9F0A, 0xFFFFD60A, 0xFF30D158, 0xFF0A84FF, 0xFF7C5CFF)
            val band = size.width / colors.size
            colors.forEachIndexed { i, color -> drawRect(Color(color), Offset(band * i, 0f), Size(band + 1, size.height)) }
            for (i in 0..5) drawCircle(Color.White.copy(0.55f), 14.dp.toPx(), Offset(band * i + band / 2, size.height * (0.2f + 0.12f * i)))
            with(renderer) {
                val dp = density
                val pill = Rect(Offset(20 * dp, 24 * dp), Size(size.width - 108 * dp, 54 * dp))
                glass(pill, 27 * dp, 27 * dp, material, phase.value)
                val bubble = Rect(Offset(pill.right + 14 * dp, pill.top), Size(54 * dp, 54 * dp))
                glass(bubble, 27 * dp, 27 * dp, material, (phase.value + 0.3f) % 1f)
                val card = Rect(Offset(20 * dp, 96 * dp), Size(size.width - 40 * dp, 112 * dp))
                glass(card, 34 * dp, 34 * dp, material, (phase.value + 0.6f) % 1f)
            }
        }
        Text("Liquid Glass 12:45", Modifier.padding(start = 40.dp, top = 41.dp), material.content, 15.sp)
        Text("Pratinjau langsung", Modifier.padding(start = 44.dp, top = 140.dp), material.content, 18.sp)
    }
}

@Composable
internal fun GlassTab(c: Config) {
    fun glass(change: (GlassSettings) -> GlassSettings) = setConfig { it.copy(glass = change(it.glass)) }
    val g = c.glass
    GlassStage(c)
    Section("Jenis kaca") {
        Chips(GlassTint.entries, g.tint, { it.label }) { v -> glass { it.copy(tint = v) } }
        if (g.tint == GlassTint.CUSTOM) ColorPick("Warna kaca", g.customTint) { v -> glass { it.copy(customTint = v) } }
        if (c.theme != ThemeId.LIQUID) Button(
            { setConfig { it.copy(theme = ThemeId.LIQUID, expandedStyle = IslandStyle.GLASS) } }, Modifier.fillMaxWidth(),
        ) { Text("Pakai kaca cair di seluruh island") }
    }
    Section("Bahan") {
        Range("Kepekatan kaca", g.opacity, 10..100, "%") { v -> glass { it.copy(opacity = v) } }
        Range("Buram latar", g.blur, 0..80) { v -> glass { it.copy(blur = v) } }
        Range("Kekuatan pantulan", g.reflection, 0..100, "%") { v -> glass { it.copy(reflection = v) } }
        Range("Kekuatan sorotan", g.highlight, 0..100, "%") { v -> glass { it.copy(highlight = v) } }
        Range("Terang tepi", g.edge, 0..100, "%") { v -> glass { it.copy(edge = v) } }
        Range("Pembiasan (simulasi)", g.refraction, 0..100, "%") { v -> glass { it.copy(refraction = v) } }
        Range("Bayangan", g.shadow, 0..100, "%") { v -> glass { it.copy(shadow = v) } }
        Range("Kilap", g.gloss, 0..100, "%") { v -> glass { it.copy(gloss = v) } }
    }
    Section("Gerak") {
        Range("Kecepatan pantulan (0 = diam)", g.reflectSpeed, 0..300, "%") { v -> glass { it.copy(reflectSpeed = v) } }
        Range("Kecepatan animasi", c.speed, 50..200, "%") { v -> setConfig { it.copy(speed = v) } }
        OutlinedButton({ glass { GlassSettings() } }) { Text("Setel ulang kaca") }
        Note("Pembiasan dan pantulan disimulasikan. Buram latar asli hanya saat island diperbesar di Android 12+, " +
            "dan sistem memburamkan seluruh layar di belakangnya.")
    }
}

@Composable
internal fun EventsTab(c: Config) {
    val running by IslandService.running.collectAsState()
    var open by remember { mutableStateOf<Feature?>(null) }
    if (!running) Section("Island belum berjalan") { Note("Tombol Coba aktif setelah island dimulai di Penyiapan.") }
    Section("Animasi wajah") {
        Chips(FaceStyle.entries, c.faceStyle, { it.label }) { v -> setConfig { it.copy(faceStyle = v) } }
        Button({ demoEvent(Feature.FACE, c) }, Modifier.fillMaxWidth(), enabled = running) { Text("Coba animasi wajah") }
        Note("Hanya hiasan: muncul saat layar kunci menyala lalu terbuka. Android tidak memberi tahu aplikasi lain " +
            "kapan wajah dipindai, dan aplikasi ini tidak memakai kamera.")
    }
    Feature.entries.filter { it.system }.forEach { feature ->
        val style = c.eventStyle(feature)
        fun change(next: EventStyle) = setConfig { it.copy(events = it.events + (feature to next)) }
        Section(feature.label) {
            Toggle("Tampilkan", c.on(feature)) { on ->
                setConfig { it.copy(disabledFeatures = if (on) it.disabledFeatures - feature else it.disabledFeatures + feature) }
            }
            if (c.on(feature)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton({ open = if (open == feature) null else feature }, Modifier.weight(1f)) {
                        Text(if (open == feature) "Tutup" else "Atur: ${style.anim.label}")
                    }
                    Button({ demoEvent(feature, c) }, Modifier.weight(1f), enabled = running) { Text("Coba") }
                }
                if (open == feature) {
                    Chips(EventAnim.entries, style.anim, { it.label }) { change(style.copy(anim = it)) }
                    Range("Lama tampil", style.millis, 800..8000, " ms") { change(style.copy(millis = it)) }
                    if (feature != Feature.FACE && feature != Feature.UNLOCK) {
                        Toggle("Spanduk lebar", style.banner) { change(style.copy(banner = it)) }
                    }
                }
            }
        }
    }
    OutlinedButton({ setConfig { it.copy(events = emptyMap()) } }) { Text("Setel ulang animasi peristiwa") }
}

@Composable
internal fun LockTab(c: Config) {
    Section("Layar kunci") {
        Toggle("Tampilkan island di layar kunci", c.showOnLockScreen) { v -> setConfig { it.copy(showOnLockScreen = v) } }
        Toggle("Sembunyikan isi notifikasi", c.lockHideContent, "Saat terkunci, pesan, gambar, dan balasan tidak ditampilkan") { v ->
            setConfig { it.copy(lockHideContent = v) }
        }
        Note("Android hanya mengizinkan gambar di layar kunci lewat layanan Aksesibilitas. Aktifkan di bawah ini.")
    }
    TopLayerPermission()
}
