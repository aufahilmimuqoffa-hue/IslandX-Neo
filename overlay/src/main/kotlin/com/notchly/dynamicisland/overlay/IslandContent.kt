package com.notchly.dynamicisland.overlay

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notchly.dynamicisland.core.*

private val RED = Color(0xFFFF453A)
private val GREEN = Color(0xFF30D158)

/** Nilai yang tampil di sisi kanan: hitung mundur, durasi, progres, atau teks. */
@Composable
internal fun value(item: IslandActivity): String {
    val now = rememberNow(item.since != null || item.countdownTo != null)
    return when {
        item.since != null -> Format.duration(now - item.since!!)
        item.countdownTo != null -> Format.countdown(item.countdownTo!! - now)
        item.progress != null -> "${(item.progress!! * 100).toInt()}%"
        else -> item.text
    }
}

/** Ikon aktivitas. Untuk musik: logo not atau sampul, dengan lingkaran progres lagu. */
@Composable
internal fun Badge(item: IslandActivity, config: Config, skin: Palette, size: Dp) {
    val details = IslandHub.details(item.id)
    val music = item.kind == Kind.MEDIA
    val pop = remember(item.id) { Animatable(0.3f) }
    LaunchedEffect(item.id) { pop.animateTo(1f, spring(0.5f, 500f)) }
    val ringing = item.kind == Kind.CALL && item.since == null || item.kind == Kind.ALARM
    val pulse = if (ringing || item.kind == Kind.CHARGING) {
        rememberInfiniteTransition(label = "pulse").animateFloat(
            0.88f, 1.12f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "scale",
        )
    } else null
    val art = details.image?.takeIf { !music || config.mediaIcon == MediaIcon.ART }
    val angle = if (music && art != null && config.rotateArtwork && details.media?.playing == true) {
        rememberInfiniteTransition(label = "spin").animateFloat(
            0f, 360f, infiniteRepeatable(tween(8000, easing = LinearEasing)), label = "angle",
        )
    } else null
    val accent = Color(accentOf(item, details, config, skin))
    val ring = details.media?.takeIf { music && config.songRing }
    // Ikon peristiwa sistem memakai animasi pilihan pengguna.
    val motion = item.event?.let { Modifier.eventMotion(config.eventStyle(it).anim, item.id) } ?: Modifier
    val glow = if (config.neon && art == null) Modifier.drawBehind {
        val radius = this.size.minDimension * 0.85f
        drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.5f), Color.Transparent), center, radius), radius)
    } else Modifier
    Box(
        motion.then(glow).then(Modifier.size(size).graphicsLayer {
            scaleX = pop.value * (pulse?.value ?: 1f)
            scaleY = pop.value * (pulse?.value ?: 1f)
        }),
        contentAlignment = Alignment.Center,
    ) {
        val inner = if (ring != null) size * 0.72f else size
        if (ring != null) SongRing(ring, accent, config.neon, Modifier.matchParentSize())
        if (art != null) {
            Image(
                art.asImageBitmap(), details.appName,
                Modifier.size(inner).graphicsLayer { rotationZ = angle?.value ?: 0f }.clip(CircleShape),
                contentScale = ContentScale.Crop,
            )
        } else {
            Image(
                painterResource(if (music) R.drawable.ic_note else details.icon), item.kind.label,
                Modifier.size(inner), colorFilter = ColorFilter.tint(accent),
            )
        }
    }
}

/** Posisi lagu saat ini dalam milidetik, diperbarui selama diputar. */
@Composable
private fun songPosition(media: MediaInfo): Long {
    val now = rememberNow(media.playing, 500)
    val moved = if (media.playing) ((now - media.updatedAt).coerceAtLeast(0) * media.speed).toLong() else 0L
    return (media.position + moved).coerceIn(0, media.duration)
}

@Composable
private fun SongRing(media: MediaInfo, color: Color, neon: Boolean, modifier: Modifier) {
    val done = if (media.duration > 0) songPosition(media).toFloat() / media.duration else 0f
    Canvas(modifier) {
        val stroke = Stroke(size.width * 0.09f, cap = StrokeCap.Round)
        val inset = stroke.width / 2
        val box = Size(size.width - stroke.width, size.height - stroke.width)
        val corner = Offset(inset, inset)
        drawArc(color.copy(alpha = 0.22f), 0f, 360f, false, corner, box, style = stroke)
        if (neon) drawArc(color.copy(alpha = 0.3f), -90f, 360f * done, false, corner, box,
            style = Stroke(stroke.width * 2.2f, cap = StrokeCap.Round))
        drawArc(color, -90f, 360f * done, false, corner, box, style = stroke)
    }
}

/** Garis putih yang makin penuh seiring naiknya volume atau kecerahan. */
@Composable
internal fun LevelBar(level: Float, color: Color, modifier: Modifier, thickness: Dp = 6.dp) {
    val shown by animateFloatAsState(level.coerceIn(0f, 1f), spring(0.8f, 500f), label = "level")
    Canvas(modifier.height(thickness)) {
        val round = CornerRadius(size.height / 2)
        drawRoundRect(color.copy(alpha = 0.25f), cornerRadius = round)
        if (shown > 0f) drawRoundRect(color, size = Size(maxOf(size.height, size.width * shown), size.height), cornerRadius = round)
    }
}

internal fun isLevel(item: IslandActivity) =
    item.progress != null && (item.event == Feature.VOLUME || item.event == Feature.BRIGHTNESS)

/** Warna tulisan beraksen; warna teks pilihan pengguna selalu menang. */
internal fun inkOf(config: Config, accent: Color) = if (config.textColor != 0L) Color(config.textColor) else accent

/** Tulisan sisi kanan pulau ringkas. */
@Composable
internal fun compactLabel(item: IslandActivity, config: Config): String {
    // Tanpa judul, pesan diwakili judulnya supaya tetap bermakna di ruang sempit.
    // Peristiwa sistem sudah dikenali dari ikonnya, jadi cukup keadaannya ("Aktif", "Terputus").
    return if (item.event != null && item.progress == null) item.text.ifEmpty { item.title }
    else if (!config.compactTitle && item.since == null && item.countdownTo == null &&
        item.progress == null && item.kind != Kind.NAVIGATION
    ) item.title else value(item)
}

internal fun compactIcon(config: Config, height: Dp): Dp = maxOf(minOf(config.iconSize.dp, height - 6.dp), 7.dp)

/** Huruf ikut mengecil pada kapsul yang sangat pendek. */
internal fun compactFont(config: Config, height: Dp) = minOf(config.fontSize.toFloat(), height.value * 0.62f).sp

/** Perilaku tulisan yang tidak muat: berjalan beberapa putaran atau dipotong titik-titik. */
internal fun Modifier.longText(config: Config) =
    if (config.textMode == TextMode.ELLIPSIS) this else basicMarquee(iterations = 3, initialDelayMillis = 900)

internal fun overflowOf(config: Config) =
    if (config.textMode == TextMode.ELLIPSIS) TextOverflow.Ellipsis else TextOverflow.Clip

@Composable
private fun BatteryRing(level: Float, color: Color, size: Dp) {
    val shown by animateFloatAsState(level, tween(900), label = "battery")
    Canvas(Modifier.size(size)) {
        val stroke = Stroke(this.size.width * 0.14f, cap = StrokeCap.Round)
        drawArc(color.copy(alpha = 0.25f), 0f, 360f, false, style = stroke)
        drawArc(color, -90f, 360f * shown, false, style = stroke)
    }
}

@Composable
internal fun CompactContent(item: IslandActivity, config: Config, skin: Palette, placement: Placement, height: Dp) {
    val details = IslandHub.details(item.id)
    val text = Color(skin.text)
    val accent = Color(accentOf(item, details, config, skin))
    val ink = inkOf(config, accent)
    val size = compactFont(config, height)
    val icon = compactIcon(config, height)
    val camera = placement.cameraDp.dp
    // Jarak dari lubang kamera bisa negatif untuk merapatkan.
    val beside = (camera + config.cameraGap.dp).coerceAtLeast(0.dp)

    @Composable
    fun Leading(modifier: Modifier) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Badge(item, config, skin, icon)
        if (config.compactTitle) Text(
            item.title, Modifier.padding(start = 6.dp).longText(config), text, size,
            maxLines = 1, overflow = overflowOf(config),
        )
    }

    @Composable
    fun Trailing(modifier: Modifier) = Row(modifier, Arrangement.End, Alignment.CenterVertically) {
        val label = compactLabel(item, config)
        when {
            isLevel(item) -> {
                LevelBar(item.progress!!, Color.White, Modifier.padding(start = 6.dp).width(56.dp), minOf(6.dp, height / 3))
                Text(value(item), Modifier.padding(start = 6.dp), text, size, maxLines = 1, softWrap = false)
            }
            item.kind == Kind.MEDIA ->
                if (config.waveform) Equalizer(
                    config, details.media?.playing == true, accent, icon * 0.85f,
                    tinted = config.artColor && details.image?.let { neonOf(it) } != null,
                )
                else Text(if (details.media?.playing == true) "▶" else "❚❚", color = ink, fontSize = size)
            item.kind == Kind.CHARGING && item.progress != null -> {
                BatteryRing(item.progress!!, accent, icon)
                Text(value(item), Modifier.padding(start = 6.dp), ink, size, maxLines = 1)
            }
            else -> Text(
                label, Modifier.padding(start = 4.dp).weight(1f, fill = false).longText(config), ink, size,
                maxLines = 1, overflow = overflowOf(config),
            )
        }
        if (item.count > 1) Text(" ×${item.count}", color = text, fontSize = 11.sp)
    }

    Row(
        // Di kapsul yang sangat pendek jarak dalam ikut mengecil.
        Modifier.fillMaxWidth().height(height)
            .padding(start = minOf(config.paddingLeft.dp, height / 2), end = minOf(config.paddingRight.dp, height / 2)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (placement.side) {
            Side.CENTER -> {
                if (camera > 0.dp) {
                    Leading(Modifier.weight(1f))
                    Spacer(Modifier.width((camera + (config.cameraGap * 2).dp).coerceAtLeast(0.dp)))
                    Trailing(Modifier.weight(1f))
                } else {
                    Leading(if (config.compactTitle) Modifier.weight(1f) else Modifier)
                    Trailing(if (config.compactTitle) Modifier else Modifier.weight(1f))
                }
            }
            Side.LEFT -> {
                Spacer(Modifier.width(beside))
                Leading(if (config.compactTitle) Modifier.weight(1f) else Modifier)
                Trailing(if (config.compactTitle) Modifier else Modifier.weight(1f))
            }
            Side.RIGHT -> {
                Leading(if (config.compactTitle) Modifier.weight(1f) else Modifier)
                Trailing(if (config.compactTitle) Modifier else Modifier.weight(1f))
                Spacer(Modifier.width(beside))
            }
        }
    }
}

@Composable
private fun Pill(label: String, color: Color, content: Color = Color.White, onClick: () -> Unit) {
    Text(
        label,
        Modifier.clip(CircleShape).background(color).clickable { onClick() }.padding(horizontal = 16.dp, vertical = 9.dp),
        content, 13.sp, maxLines = 1,
    )
}

@Composable
private fun IconControl(action: IslandAction, tint: Color) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = action.label) { action.run() },
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(action.icon!!), action.label, Modifier.size(30.dp), colorFilter = ColorFilter.tint(tint))
    }
}

@Composable
internal fun ExpandedContent(
    item: IslandActivity, config: Config, skin: Palette, placement: Placement, total: Int,
    /** Benar di layar kunci: gambar, tombol, dan balasan disembunyikan. */
    private: Boolean = false,
) {
    val details = IslandHub.details(item.id).let {
        if (private) it.copy(picture = null, actions = emptyList(), reply = null) else it
    }
    val text = Color(skin.text)
    val accent = Color(accentOf(item, details, config, skin))
    val replying by IslandHub.replying.collectAsState()
    // Ruang atas agar isi tidak tertutup kamera.
    val top = if (placement.cameraDp > 0) (config.height * config.scale / 100).dp else 16.dp

    Box {
    val media = details.media
    if (item.kind == Kind.MEDIA && config.musicDecor != MusicDecor.NONE) {
        MusicDecoration(config.musicDecor, accent, media?.playing == true, Modifier.matchParentSize())
    }
    Column(
        Modifier.fillMaxWidth().heightIn(min = config.expandedHeight.dp)
            .padding(start = config.expandedPadding.dp, end = config.expandedPadding.dp, top = top, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Badge(item, config, skin, if (item.kind == Kind.MEDIA) 62.dp else 44.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                if (config.showAppName && details.appName.isNotEmpty()) Text(details.appName, color = inkOf(config, accent), fontSize = 11.sp, maxLines = 1)
                Text(item.title, Modifier.longText(config), text, (config.fontSize + 3).sp, maxLines = 1,
                    overflow = overflowOf(config))
                if (item.text.isNotEmpty()) Text(item.text, color = text.copy(alpha = 0.72f),
                    fontSize = config.fontSize.sp, maxLines = config.messageLines, overflow = TextOverflow.Ellipsis)
            }
            when {
                item.kind == Kind.MEDIA && config.waveform ->
                    Equalizer(
                        config, details.media?.playing == true, accent, 30.dp,
                        tinted = config.artColor && details.image?.let { neonOf(it) } != null,
                    )
                item.kind == Kind.CHARGING && item.progress != null -> BatteryRing(item.progress!!, accent, 36.dp)
                item.since != null || item.countdownTo != null -> Text(value(item), color = inkOf(config, accent), fontSize = 24.sp)
            }
        }
        details.picture?.let {
            Image(it.asImageBitmap(), "Gambar notifikasi",
                Modifier.fillMaxWidth().heightIn(max = 140.dp).clip(RoundedCornerShape(14.dp)),
                contentScale = ContentScale.Crop)
        }
        item.progress?.takeIf { item.kind != Kind.CHARGING }?.let {
            if (isLevel(item)) LevelBar(it, Color.White, Modifier.fillMaxWidth(), 10.dp)
            else LinearProgressIndicator({ it }, Modifier.fillMaxWidth(), color = accent)
        }
        details.media?.let { MediaProgress(it, accent, text) }

        val (icons, labels) = details.actions.filter { config.showActions || it.icon != null }.partition { it.icon != null }
        if (icons.isNotEmpty()) Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
            icons.forEach { IconControl(it, text) }
        }
        if (replying && details.reply != null) ReplyField(details.reply, text, accent)
        else if (labels.isNotEmpty() || details.reply != null) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                if (details.reply != null) Pill("Balas", accent.copy(alpha = 0.45f), text) {
                    IslandHub.replying.value = true
                }
                labels.take(3).forEach { action ->
                    val lower = action.label.lowercase()
                    val color = when {
                        item.kind == Kind.CALL && DECLINE.any { it in lower } -> RED
                        item.kind == Kind.CALL && ACCEPT.any { it in lower } -> GREEN
                        else -> text.copy(alpha = 0.16f)
                    }
                    Box(Modifier.weight(1f, fill = false)) { Pill(action.label, color, text, action.run) }
                }
            }
        }
        if (total > 1) Text("${total - 1} aktivitas lain, geser ke samping", color = text.copy(alpha = 0.5f),
            fontSize = 11.sp)
    }
    }
}

private val DECLINE = listOf("decline", "tolak", "reject", "end", "akhiri", "hang", "tutup")
private val ACCEPT = listOf("answer", "accept", "jawab", "terima", "angkat")

@Composable
private fun ReplyField(send: (String) -> Unit, text: Color, accent: Color) {
    var message by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    fun submit() {
        if (message.isNotBlank()) send(message.trim())
        IslandHub.replying.value = false
        IslandHub.manager.collapse()
    }
    LaunchedEffect(Unit) {
        // Jendela perlu sesaat untuk menjadi fokus sebelum papan ketik bisa muncul.
        kotlinx.coroutines.delay(150)
        focus.requestFocus()
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(
            message, { message = it },
            Modifier.weight(1f).clip(CircleShape).background(text.copy(alpha = 0.12f))
                .padding(horizontal = 14.dp, vertical = 10.dp).focusRequester(focus),
            textStyle = TextStyle(color = text, fontSize = 14.sp),
            cursorBrush = SolidColor(accent),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { submit() }),
        )
        Spacer(Modifier.width(8.dp))
        Pill("Kirim", accent.copy(alpha = 0.4f), text) { submit() }
        Spacer(Modifier.width(6.dp))
        Pill("Batal", text.copy(alpha = 0.16f), text) { IslandHub.replying.value = false }
    }
}

@Composable
private fun MediaProgress(media: MediaInfo, accent: Color, text: Color) {
    if (media.duration <= 0) return
    val position = songPosition(media)
    Column {
        // Ketuk batang untuk melompat.
        Box(
            Modifier.fillMaxWidth().height(18.dp).pointerInput(media.duration) {
                detectTapGestures { media.seekTo((it.x / size.width * media.duration).toLong()) }
            },
            contentAlignment = Alignment.Center,
        ) {
            LinearProgressIndicator({ position.toFloat() / media.duration }, Modifier.fillMaxWidth(), color = accent)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(Format.duration(position), color = text.copy(alpha = 0.6f), fontSize = 11.sp)
            Text(Format.duration(media.duration), color = text.copy(alpha = 0.6f), fontSize = 11.sp)
        }
    }
}

/** Warna khas tiap jenis aktivitas. */
fun kindColor(kind: Kind): Long = when (kind) {
    Kind.CALL -> 0xFF30D158
    Kind.ALARM -> 0xFFFF9F0A
    Kind.TIMER_DONE -> 0xFFFF453A
    Kind.PRAYER -> 0xFF35E0C2
    Kind.NAVIGATION -> 0xFF4DA3FF
    Kind.MEDIA -> 0xFFFF4D8D
    Kind.NOTIFICATION -> 0xFFB18CFF
    Kind.TIMER -> 0xFFFFC53D
    Kind.STOPWATCH -> 0xFFFF7A45
    Kind.UPCOMING_ALARM -> 0xFFFFA94D
    Kind.CHARGING -> 0xFF7EE787
    Kind.SYSTEM -> 0xFF64D2FF
}

internal fun accentOf(item: IslandActivity, details: Details, config: Config, skin: Palette): Long {
    val charging = item.kind == Kind.CHARGING || item.event == Feature.BATTERY ||
        item.event == Feature.CHARGE_FULL || item.event == Feature.UNPLUG
    // Petir dan lingkaran pengecasan mengikuti warna island; baterai lemah tetap berwarna peringatan.
    if (charging && config.chargeIsland) return config.accent.takeIf { it != 0L } ?: skin.icon
    if (item.kind == Kind.MEDIA && config.artColor) details.image?.let { neonOf(it) }?.let { return it }
    if (item.kind != Kind.MEDIA && config.iconColor != 0L) return config.iconColor
    return details.tint ?: config.accent.takeIf { it != 0L } ?: if (config.colorful) kindColor(item.kind) else skin.icon
}
