package com.notchly.dynamicisland.app

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notchly.dynamicisland.core.*
import com.notchly.dynamicisland.overlay.IslandCapsule
import kotlinx.coroutines.delay

private enum class Scene(val label: String) { AUTO("Berputar"), IDLE("Diam"), EVENT("Aktivitas"), BIG("Diperbesar") }

private val MUSIC = IslandActivity("preview", Kind.MEDIA, "Lagu yang sedang diputar", "Nama penyanyi")
private val VOLUME = IslandActivity(
    "previewVolume", Kind.SYSTEM, "Volume media", "70%", progress = 0.7f, event = Feature.VOLUME,
)
private val OTHERS = listOf(
    IslandActivity("preview2", Kind.STOPWATCH, "Stopwatch", "02:15"),
    IslandActivity("preview3", Kind.NAVIGATION, "Belok kiri", "200 m"),
)

/** Posisi lubang kamera: pilihan pengguna, atau lubang asli ponsel ini bila otomatis. */
@Composable
private fun cameraSide(config: Config): Side {
    val view = LocalView.current
    return when (config.cameraAlign) {
        CameraAlign.LEFT -> Side.LEFT
        CameraAlign.RIGHT -> Side.RIGHT
        CameraAlign.AUTO -> {
            val box = if (Build.VERSION.SDK_INT >= 29) view.display?.cutout?.boundingRects?.firstOrNull { it.top < 200 }
            else null
            val width = view.resources.displayMetrics.widthPixels
            when {
                box == null -> Side.CENTER
                box.centerX() < width * 0.33f -> Side.LEFT
                box.centerX() > width * 0.67f -> Side.RIGHT
                else -> Side.CENTER
            }
        }
        else -> Side.CENTER
    }
}

/** Gambar ponsel dengan island sesuai pengaturan, berganti keadaan secara beranimasi. */
@Composable
fun PhonePreview(config: Config, forceBig: Boolean) {
    var scene by rememberSaveable { mutableStateOf(Scene.AUTO) }
    var step by remember { mutableIntStateOf(1) }
    LaunchedEffect(scene) {
        while (scene == Scene.AUTO) {
            delay(2800)
            step = (step + 1) % 5
        }
    }
    val shown = when {
        forceBig -> 2
        scene == Scene.IDLE -> 0
        scene == Scene.EVENT -> 1
        scene == Scene.BIG -> 2
        else -> step
    }
    // 0 diam, 1 musik, 2 musik diperbesar, 3 volume, 4 beberapa aktivitas.
    val others = if (shown == 4 && config.split) OTHERS else emptyList()
    val current = when (shown) {
        0 -> null
        3 -> VOLUME
        else -> MUSIC
    }
    val state = IslandState(current, others = others, total = 1 + others.size, expanded = shown == 2)
    val side = cameraSide(config)
    val camera = if (config.cameraAlign == CameraAlign.NONE) 0 else config.cameraWidth.takeIf { it > 0 } ?: 28
    val screen = RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp)

    Column(
        Modifier.fillMaxWidth().testTag("phone").glassCard(RoundedCornerShape(28.dp)).padding(start = 10.dp, end = 10.dp, top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Chips(Scene.entries, scene, { it.label }) { scene = it }
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(if (shown == 2) 330.dp else 250.dp).clip(screen)
                .background(Brush.linearGradient(listOf(Color(0xFF2B3A67), Color(0xFF6B4A7C), Color(0xFFB0705E))))
                .border(5.dp, Color(0xFF05070B), screen).border(1.dp, Color(0xFFB8C2CF), screen)
                .padding(horizontal = 6.dp),
        ) {
            // Jam, baterai, dan ikon aplikasi sebagai latar, seperti layar ponsel.
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 17.dp), Arrangement.SpaceBetween) {
                Text("12.00", fontSize = 12.sp)
                Text("▮ 85%", fontSize = 12.sp)
            }
            Column(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                repeat(2) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                        repeat(4) { column ->
                            val color = listOf(0xFF35E0C2, 0xFF7C5CFF, 0xFFFF5FA2, 0xFF2E9BFF)[(row + column) % 4]
                            Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Color(color).copy(alpha = 0.55f)))
                        }
                    }
                }
            }
            val centered = shown == 2
            val room = maxWidth
            val vertical = if (config.bottomMode) 1f else -1f
            val horizontal = if (centered) 0f else when (side) {
                Side.LEFT -> -1f
                Side.CENTER -> 0f
                Side.RIGHT -> 1f
            }
            Box(
                Modifier.align(androidx.compose.ui.BiasAlignment(horizontal, vertical))
                    .offset(
                        x = if (centered) 0.dp else config.offsetX.dp,
                        y = if (config.bottomMode) (-6).dp else (8 + config.offsetY).dp,
                    ),
            ) {
                IslandCapsule(
                    config, state, Placement(side, 0, 0, camera), openSelf = {}, preview = true,
                    available = minOf(room, LocalConfiguration.current.screenWidthDp.dp),
                )
            }
            // Lubang kamera digambar paling atas, seperti pada ponsel asli.
            if (camera > 0 && !config.bottomMode) Box(
                Modifier.align(
                    when (side) { Side.LEFT -> Alignment.TopStart; Side.CENTER -> Alignment.TopCenter; Side.RIGHT -> Alignment.TopEnd },
                ).padding(
                    start = 16.dp, end = 16.dp,
                    top = (8 + 8 + config.offsetY + config.height * config.scale / 200 - 7).coerceAtLeast(10).dp,
                ).size(14.dp).clip(CircleShape).background(Color(0xFF020305)).border(1.dp, Color(0xFF3A4658), CircleShape),
            )
        }
    }
}
