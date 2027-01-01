package com.notchly.dynamicisland.app

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.notchly.dynamicisland.core.*
import com.notchly.dynamicisland.data.SettingsRepository
import com.notchly.dynamicisland.overlay.IslandCapsule
import com.notchly.dynamicisland.overlay.R
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

fun setConfig(change: (Config) -> Config) = SettingsRepository.update(change)

val CARD = Color(0x8006182C)

/** Kartu kaca ringan: badan gelap tembus pandang, kilau atas, dan bibir terang. Tanpa animasi agar hemat. */
fun Modifier.glassCard(shape: Shape): Modifier = clip(shape).background(CARD)
    .background(Brush.verticalGradient(listOf(Color.White.copy(0.12f), Color.White.copy(0.02f), Color.White.copy(0.05f))))
    .border(1.dp, Brush.linearGradient(
        listOf(Color.White.copy(0.45f), Color.White.copy(0.05f), Color.White.copy(0.22f))), shape)

/** Kelompok pengaturan: judul bertitik warna aksen di atas kartu gelap tembus pandang. */
@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.padding(start = 14.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(accent))
            Text(title, Modifier.padding(start = 10.dp), accent, 16.sp, fontWeight = FontWeight.SemiBold)
        }
        Column(
            Modifier.fillMaxWidth().glassCard(RoundedCornerShape(26.dp)).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp), content = content,
        )
    }
}

@Composable
fun Note(text: String) = Text(text, fontSize = 12.sp, color = Color(0xFFA8BFD6))

@Composable
fun Toggle(title: String, checked: Boolean, note: String? = null, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title)
            if (note != null) Note(note)
        }
        Switch(checked, onChange)
    }
}

@Composable
fun Range(title: String, value: Int, range: IntRange, unit: String = "", onChange: (Int) -> Unit) {
    Column {
        Text("$title: $value$unit")
        Slider(
            value.coerceIn(range).toFloat(), { onChange(it.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
        )
    }
}

@Composable
fun <T> Chips(options: List<T>, selected: T, label: (T) -> String, onPick: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        options.forEach { FilterChip(it == selected, { onPick(it) }, { Text(label(it)) }) }
    }
}

private val SWATCHES = listOf(
    0xFF00F5FF, 0xFF39FF14, 0xFFFF10F0, 0xFFFFF01F, 0xFFBC13FE,
    0xFF000000, 0xFF121212, 0xFF1D1B20, 0xF0141A24, 0xB82A3442, 0xFFFFFFFF, 0xFFE8C27A,
    0xFF30D158, 0xFF35E0C2, 0xFF0A84FF, 0xFF7C5CFF, 0xFFFF375F, 0xFFFF453A, 0xFFFF9F0A, 0xFFFFD60A,
)

/** Pilihan warna cepat ditambah kode hex (#RRGGBB atau #AARRGGBB). */
@Composable
fun ColorPick(title: String, value: Long, onPick: (Long) -> Unit) {
    var hex by remember(value) { mutableStateOf("%08X".format(value)) }
    Column {
        Text(title)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), Arrangement.spacedBy(8.dp)) {
            SWATCHES.forEach { color ->
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(Color(color))
                        .border(if (value == color) 3.dp else 1.dp, Color.Gray, CircleShape).clickable { onPick(color) },
                )
            }
        }
        OutlinedTextField(
            hex,
            { text ->
                hex = text.uppercase().filter { it in "0123456789ABCDEF" }.take(8)
                when (hex.length) {
                    6 -> "FF$hex".toLongOrNull(16)?.let { if (text.length == 6) onPick(it) }
                    8 -> hex.toLongOrNull(16)?.let(onPick)
                }
            },
            prefix = { Text("#") }, singleLine = true, label = { Text("Kode warna") },
        )
    }
}

/** Nilai yang dibaca ulang setiap layar kembali aktif, misalnya status izin. */
@Composable
fun <T> onResumeValue(read: (Context) -> T): T {
    val context = LocalContext.current
    var value by remember { mutableStateOf(read(context)) }
    LifecycleResumeEffect(Unit) {
        value = read(context)
        onPauseOrDispose { }
    }
    return value
}

fun Context.open(intent: Intent): Boolean =
    runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

data class AppEntry(val pkg: String, val name: String)

@Composable
fun installedApps(): List<AppEntry> {
    val context = LocalContext.current
    val apps by produceState(emptyList<AppEntry>()) {
        value = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(launcher, 0)
                .map { AppEntry(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
                .filter { it.pkg != context.packageName }
                .distinctBy { it.pkg }.sortedBy { it.name.lowercase() }
        }
    }
    return apps
}

/** Tombol yang membuka daftar aplikasi bercentang. */
@Composable
fun AppPicker(title: String, selected: Set<String>, onChange: (Set<String>) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton({ open = true }, Modifier.fillMaxWidth()) { Text("$title (${selected.size})") }
    if (!open) return
    val apps = installedApps()
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { open = false },
        confirmButton = { TextButton({ open = false }) { Text("Selesai") } },
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, label = { Text("Cari aplikasi") }, singleLine = true)
                androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    val shown = apps.filter { it.name.contains(query, true) }
                    items(shown.size, key = { shown[it].pkg }) { i ->
                        val app = shown[i]
                        fun flip() = onChange(if (app.pkg in selected) selected - app.pkg else selected + app.pkg)
                        Row(Modifier.fillMaxWidth().clickable { flip() }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(app.pkg in selected, { flip() })
                            Text(app.name)
                        }
                    }
                }
            }
        },
    )
}

/** Contoh statis untuk pratinjau; bukan data perangkat. */
private val SAMPLE = IslandActivity("preview", Kind.MEDIA, "Pratinjau", "Contoh")

private val SAMPLE_OTHERS = listOf(
    IslandActivity("preview2", Kind.STOPWATCH, "Stopwatch", "02:15"),
    IslandActivity("preview3", Kind.NAVIGATION, "Belok kiri", "200 m"),
)

@Composable
fun IslandPreview(config: Config, expanded: Boolean = false) {
    val side = when (config.cameraAlign) {
        CameraAlign.LEFT -> Side.LEFT
        CameraAlign.RIGHT -> Side.RIGHT
        else -> Side.CENTER
    }
    val camera = if (config.cameraAlign == CameraAlign.NONE) 0 else config.cameraWidth.takeIf { it > 0 } ?: 28
    val others = if (config.split && !expanded) SAMPLE_OTHERS else emptyList()
    val state = IslandState(SAMPLE, others = others, total = 1 + others.size, expanded = expanded)
    // Bingkai bagian atas ponsel.
    val frame = RoundedCornerShape(topStart = 44.dp, topEnd = 44.dp)
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(CARD).padding(start = 14.dp, end = 14.dp, top = 18.dp),
    ) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().heightIn(min = 150.dp).clip(frame)
                .background(Brush.linearGradient(listOf(Color(0xFF2B3A67), Color(0xFF6B4A7C), Color(0xFFB0705E))))
                .border(5.dp, Color(0xFF05070B), frame).border(1.dp, Color(0xFFB8C2CF), frame)
                .padding(vertical = 10.dp, horizontal = 8.dp),
            contentAlignment = when (side) {
                Side.LEFT -> Alignment.TopStart
                Side.CENTER -> Alignment.TopCenter
                Side.RIGHT -> Alignment.TopEnd
            },
        ) {
            IslandCapsule(config, state, Placement(side, 0, 0, camera), openSelf = {}, preview = true, available = maxWidth)
        }
    }
}
