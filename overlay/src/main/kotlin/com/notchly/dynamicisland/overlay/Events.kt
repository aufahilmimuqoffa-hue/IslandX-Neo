package com.notchly.dynamicisland.overlay

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notchly.dynamicisland.core.*
import kotlin.math.PI
import kotlin.math.sin

private val OK = Color(0xFF35D07F)

/** Animasi ikon peristiwa sistem sesuai pilihan pengguna. Hanya mengubah lapisan gambar. */
@Composable
internal fun Modifier.eventMotion(anim: EventAnim, key: Any): Modifier {
    if (anim == EventAnim.NONE) return this
    val t = remember(key, anim) { Animatable(0f) }
    LaunchedEffect(key, anim) {
        val spec: AnimationSpec<Float> = when (anim) {
            EventAnim.POP -> spring(0.5f, 380f)
            EventAnim.BOUNCE -> spring(0.28f, 300f)
            EventAnim.DROP -> spring(0.55f, 260f)
            EventAnim.PULSE -> tween(1500, easing = LinearEasing)
            EventAnim.SHAKE -> tween(800, easing = LinearEasing)
            else -> tween(650, easing = FastOutSlowInEasing)
        }
        t.animateTo(1f, spec)
    }
    return graphicsLayer {
        val v = t.value
        when (anim) {
            EventAnim.POP -> { scaleX = 0.2f + 0.8f * v; scaleY = scaleX }
            EventAnim.BOUNCE -> translationY = (1f - v) * size.height * 0.7f
            EventAnim.DROP -> { translationY = (v - 1f) * size.height * 1.3f; alpha = v.coerceIn(0f, 1f) }
            EventAnim.SPIN -> { rotationZ = v * 360f; scaleX = 0.5f + 0.5f * v; scaleY = scaleX }
            EventAnim.PULSE -> { scaleX = 1f + 0.22f * sin(v * PI * 6).toFloat() * (1f - v * 0.4f); scaleY = scaleX }
            EventAnim.SHAKE -> rotationZ = 28f * sin(v * PI * 8).toFloat() * (1f - v)
            EventAnim.FADE -> alpha = v
            EventAnim.NONE -> Unit
        }
    }
}

/** Gembok yang gagangnya terangkat saat [open] mendekati 1. */
@Composable
internal fun Padlock(open: Boolean, color: Color, size: Dp) {
    val lift by animateFloatAsState(if (open) 1f else 0f, spring(0.45f, 260f), label = "lock")
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val appear by animateFloatAsState(if (shown) 1f else 0.5f, spring(0.5f, 500f), label = "appear")
    Canvas(Modifier.size(size).graphicsLayer { scaleX = appear; scaleY = appear }) {
        val w = this.size.width
        val line = Stroke(w * 0.11f, cap = StrokeCap.Round)
        val raise = lift * w * 0.13f
        val shackle = Path().apply {
            moveTo(w * 0.32f, w * 0.48f - raise)
            lineTo(w * 0.32f, w * 0.32f - raise)
            cubicTo(w * 0.32f, w * 0.04f - raise, w * 0.68f, w * 0.04f - raise, w * 0.68f, w * 0.32f - raise)
            lineTo(w * 0.68f, w * 0.48f - raise * 3f)
        }
        drawPath(shackle, color, style = line)
        drawRoundRect(color, Offset(w * 0.2f, w * 0.46f), Size(w * 0.6f, w * 0.46f), CornerRadius(w * 0.12f))
    }
}

/**
 * Wajah sederhana dengan garis pindai, lalu berubah menjadi centang. Hanya hiasan:
 * Android tidak memberi tahu aplikasi lain kapan wajah sedang dipindai.
 */
@Composable
internal fun FaceGlyph(success: Boolean, color: Color, size: Dp) {
    val scan = if (success) null else rememberInfiniteTransition(label = "scan").animateFloat(
        0f, 1f, infiniteRepeatable(tween(850, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "line",
    )
    val done by animateFloatAsState(if (success) 1f else 0f, tween(450), label = "done")
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val line = Stroke(w * 0.07f, cap = StrokeCap.Round)
        val tone = if (success) OK else color
        // Empat sudut bingkai.
        val arm = w * 0.2f
        val round = w * 0.16f
        for (x in 0..1) for (y in 0..1) {
            val cx = if (x == 0) w * 0.04f else w * 0.96f
            val cy = if (y == 0) w * 0.04f else w * 0.96f
            val sx = if (x == 0) 1f else -1f
            val sy = if (y == 0) 1f else -1f
            drawPath(Path().apply {
                moveTo(cx, cy + sy * (arm + round))
                lineTo(cx, cy + sy * round)
                quadraticTo(cx, cy, cx + sx * round, cy)
                lineTo(cx + sx * (arm + round), cy)
            }, tone, alpha = 1f - done * 0.7f, style = line)
        }
        val face = 1f - done
        if (face > 0.02f) {
            drawCircle(tone, w * 0.05f, Offset(w * 0.36f, w * 0.40f), alpha = face)
            drawCircle(tone, w * 0.05f, Offset(w * 0.64f, w * 0.40f), alpha = face)
            drawArc(tone, 30f, 120f, false, Offset(w * 0.3f, w * 0.38f), Size(w * 0.4f, w * 0.36f), face, line)
        }
        if (done > 0.02f) {
            drawCircle(OK, w * 0.34f * done, center, style = line)
            drawPath(Path().apply {
                moveTo(w * 0.35f, w * 0.51f)
                lineTo(w * 0.46f, w * 0.62f)
                lineTo(w * 0.66f, w * 0.40f)
            }, OK, alpha = done, style = line)
        }
        scan?.let {
            val y = w * (0.18f + 0.64f * it.value)
            drawLine(OK.copy(alpha = 0.85f), Offset(w * 0.14f, y), Offset(w * 0.86f, y), w * 0.04f, StrokeCap.Round)
        }
    }
}

/** Kartu wajah besar di tengah. */
@Composable
internal fun BigFace(item: IslandActivity, skin: Palette, top: Dp) {
    val success = (item.progress ?: 0f) >= 1f
    Column(
        Modifier.fillMaxWidth().height(BIG_FACE.dp).padding(top = top),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        FaceGlyph(success, Color(skin.text), 76.dp)
        Text(
            if (success) "Terbuka" else "Memindai", Modifier.padding(top = 10.dp),
            Color(skin.text).copy(alpha = 0.8f), 12.sp,
        )
    }
}

internal const val BIG_FACE = 156

/** Gembok di satu sisi kamera, wajah atau tulisan di sisi lain. */
@Composable
internal fun LockContent(item: IslandActivity, config: Config, skin: Palette, placement: Placement, height: Dp) {
    val face = item.event == Feature.FACE
    val success = !face || (item.progress ?: 0f) >= 1f
    val icon = minOf(config.iconSize.dp, height - 8.dp)
    val camera = placement.cameraDp.dp
    val tone = if (config.iconColor != 0L) Color(config.iconColor) else Color(skin.text)
    val beside = (camera + config.cameraGap.dp).coerceAtLeast(0.dp)
    @Composable
    fun Trailing() {
        // Wajah mengisi setinggi kapsul agar garisnya tetap terbaca.
        if (face) FaceGlyph(success, tone, maxOf(icon, height - 6.dp))
        else Text(item.title, color = inkOf(config, Color(skin.text)), fontSize = config.fontSize.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
    }
    Row(
        Modifier.fillMaxWidth().height(height).padding(horizontal = (config.paddingLeft + 4).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (placement.side == Side.LEFT) Spacer(Modifier.width(beside))
        Padlock(success, if (success && config.iconColor == 0L) OK else tone, icon)
        Spacer(Modifier.weight(1f).widthIn(
            min = if (placement.side == Side.CENTER) camera else config.iconGap.dp,
        ))
        Trailing()
        if (placement.side == Side.RIGHT) Spacer(Modifier.width(beside))
    }
}

/** Spanduk lebar untuk peristiwa penting, seperti Wi-Fi terhubung. */
@Composable
internal fun BannerContent(item: IslandActivity, config: Config, skin: Palette, placement: Placement, height: Dp) {
    val accent = Color(accentOf(item, IslandHub.details(item.id), config, skin))
    // Kamera tengah ada di bagian atas; isi diturunkan agar tidak tertutup.
    val top = if (placement.cameraDp > 0 && placement.side == Side.CENTER) height else 0.dp
    Row(
        Modifier.fillMaxWidth().padding(top = top)
            .heightIn(min = height + 14.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (placement.side == Side.LEFT) Spacer(Modifier.width(placement.cameraDp.dp))
        Badge(item, config, skin, 30.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(item.title, color = Color(skin.text), fontSize = (config.fontSize + 1).sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            if (item.text.isNotEmpty()) Text(item.text, color = Color(skin.text).copy(alpha = 0.7f), fontSize = 11.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        item.progress?.let { Text("${(it * 100).toInt()}%", color = inkOf(config, accent), fontSize = config.fontSize.sp) }
        if (placement.side == Side.RIGHT) Spacer(Modifier.width(placement.cameraDp.dp))
    }
}

private fun sample(feature: Feature): Triple<Int, String, Float?> = when (feature) {
    Feature.BATTERY -> Triple(R.drawable.ic_bolt, "68%", 0.68f)
    Feature.LOW_BATTERY -> Triple(R.drawable.ic_bolt, "15%", 0.15f)
    Feature.CHARGE_FULL -> Triple(R.drawable.ic_bolt, "100%", 1f)
    Feature.UNPLUG -> Triple(R.drawable.ic_bolt, "80%", 0.8f)
    Feature.POWER_SAVER -> Triple(R.drawable.ic_bolt, "Aktif", null)
    Feature.VOLUME -> Triple(R.drawable.ic_volume, "60%", 0.6f)
    Feature.BRIGHTNESS -> Triple(R.drawable.ic_sun, "45%", 0.45f)
    Feature.BLUETOOTH, Feature.BLUETOOTH_POWER -> Triple(R.drawable.ic_bluetooth, "Tersambung", null)
    Feature.HEADPHONES -> Triple(R.drawable.ic_headphones, "Tersambung", null)
    Feature.WIFI -> Triple(R.drawable.ic_wifi, "Tersambung", null)
    Feature.MOBILE_DATA -> Triple(R.drawable.ic_data, "Aktif", null)
    Feature.AIRPLANE -> Triple(R.drawable.ic_plane, "Aktif", null)
    Feature.RINGER -> Triple(R.drawable.ic_mute, "Aktif", null)
    Feature.FACE -> Triple(R.drawable.ic_face, "", 0f)
    Feature.UNLOCK -> Triple(R.drawable.ic_unlock, "", null)
    Feature.DND -> Triple(R.drawable.ic_moon, "Aktif", null)
    Feature.FLASHLIGHT -> Triple(R.drawable.ic_torch, "Aktif", null)
    Feature.HOTSPOT -> Triple(R.drawable.ic_hotspot, "Aktif", null)
    Feature.LOCATION -> Triple(R.drawable.ic_location, "Aktif", null)
    Feature.NFC -> Triple(R.drawable.ic_nfc, "Aktif", null)
    Feature.ROTATION -> Triple(R.drawable.ic_rotate, "Aktif", null)
    else -> Triple(R.drawable.ic_bell, "Contoh", null)
}

/** Menampilkan contoh peristiwa di island, untuk tombol "Coba" pada pengaturan. */
fun demoEvent(feature: Feature, config: Config) {
    val (icon, text, progress) = sample(feature)
    val title = when (feature) {
        Feature.UNLOCK -> "Terbuka"
        Feature.FACE -> "Memindai wajah"
        else -> feature.label
    }
    fun post(value: Float?, label: String) = IslandHub.post(
        IslandActivity(
            "sys:${feature.name}", Kind.SYSTEM, label, text,
            expiresAt = SystemClock.elapsedRealtime() + maxOf(config.eventStyle(feature).millis, 2500),
            progress = value, peek = true, event = feature,
        ),
        Details(icon),
    )
    post(progress, title)
    if (feature == Feature.FACE) Handler(Looper.getMainLooper()).postDelayed({ post(1f, "Terbuka") }, 1300)
}
