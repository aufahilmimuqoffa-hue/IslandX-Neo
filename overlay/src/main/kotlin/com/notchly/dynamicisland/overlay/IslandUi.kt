package com.notchly.dynamicisland.overlay

import kotlin.math.ceil
import androidx.compose.ui.graphics.Shadow
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.graphics.toArgb
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.unit.dp
import com.notchly.dynamicisland.core.*
import com.notchly.dynamicisland.core.Transition
import com.notchly.dynamicisland.data.SettingsRepository
import com.notchly.dynamicisland.overlay.glass.GlassMaterial
import com.notchly.dynamicisland.overlay.glass.roundPath
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Menjalankan aksi gestur pada aktivitas yang sedang tampil. */
fun perform(action: GestureAction, openSelf: () -> Unit) {
    val manager = IslandHub.manager
    val current = manager.state.current
    val details = current?.let { IslandHub.details(it.id) }
    when (action) {
        GestureAction.NONE -> Unit
        GestureAction.EXPAND -> if (current == null) openSelf() else manager.expand()
        GestureAction.COLLAPSE -> manager.collapse()
        GestureAction.OPEN_APP -> {
            details?.open?.invoke() ?: openSelf()
            manager.collapse()
        }
        GestureAction.NEXT -> manager.next()
        GestureAction.PREVIOUS -> manager.previous()
        GestureAction.DISMISS -> current?.let {
            details?.dismiss?.invoke()
            IslandHub.remove(it.id)
        }
        GestureAction.PLAY_PAUSE -> details?.media?.playPause?.invoke()
    }
}

@Composable
fun Island(placement: Placement, openSelf: () -> Unit) {
    val config by SettingsRepository.config.collectAsState()
    val state by IslandHub.state.collectAsState()
    val locked by IslandHub.locked.collectAsState()
    IslandCapsule(config, state, placement, openSelf, locked = locked)
}

/** Kapsul utama. Juga dipakai untuk pratinjau di aplikasi. */
@Composable
fun IslandCapsule(
    config: Config,
    state: IslandState,
    home: Placement,
    openSelf: () -> Unit,
    preview: Boolean = false,
    /** Lebar ruang yang tersedia; null berarti selebar layar. */
    available: Dp? = null,
    locked: Boolean = false,
) {
    val revision by IslandHub.revision.collectAsState()
    val theme = skinOf(config)
    val view = LocalView.current
    val resolver = LocalContext.current.contentResolver
    val item = state.current
    val big = state.expanded && item != null
    val private = locked && config.lockHideContent
    val banner = !big && item?.event != null && item.event != Feature.FACE && item.event != Feature.UNLOCK &&
        config.eventStyle(item.event!!).banner
    val bigFace = !big && item?.event == Feature.FACE && config.faceStyle == FaceStyle.BIG
    // Kartu besar dan spanduk selalu seimbang di tengah layar, di mana pun kameranya.
    val placement = if (big || banner || bigFace) home.copy(side = Side.CENTER) else home
    // Saat animasi sistem dimatikan, transisi Compose bisa berhenti dalam keadaan tak terlihat,
    // jadi isi digambar langsung.
    val still = remember(item?.id, big) {
        android.provider.Settings.Global.getFloat(resolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    // Saat diperbesar, latarnya mengikuti gaya yang dipilih. Tema kaca cair memakai kaca di semua ukuran.
    val look = if (big) config.expandedStyle else IslandStyle.THEME
    val glassAlpha = config.expandedOpacity / 100f
    val material = remember(config.glass) { GlassMaterial.from(config.glass) }
    // Tanpa buram latar (sebelum Android 12) kartu besar dibuat lebih pekat agar teksnya tetap terbaca.
    val body = if (big && android.os.Build.VERSION.SDK_INT < 31) material.copy(opacity = maxOf(material.opacity, 0.92f)) else material
    val glass = body.takeIf {
        look == IslandStyle.GLASS || (look == IslandStyle.THEME && config.theme == ThemeId.LIQUID)
    }
    val background = when (look) {
        IslandStyle.GLASS -> material.body
        IslandStyle.BLUR -> Color(0xFF10131C).copy(alpha = glassAlpha * 0.72f)
        IslandStyle.BLACK -> Color.Black
        IslandStyle.THEME -> Color(config.compactColor.takeIf { !big && it != 0L } ?: theme.background)
    }
    val textColor = config.textColor.takeIf { it != 0L }
    val solid = theme.copy(
        background = background.toArgb().toLong() and 0xFFFFFFFFL,
        text = textColor ?: theme.text,
    )
    val skin = when {
        glass != null -> solid.copy(
            text = textColor ?: (glass.content.toArgb().toLong() and 0xFFFFFFFFL), glass = false, glow = false, border = 0,
        )
        look == IslandStyle.THEME -> solid
        else -> solid.copy(text = 0xFFFFFFFF, glass = false, glow = false,
            border = if (look == IslandStyle.BLUR) 0x40FFFFFF else 0)
    }
    // Permukaan kecil (bulatan, titik) selalu mengikuti tema.
    val smallGlass = material.takeIf { config.theme == ThemeId.LIQUID }
    val small = if (smallGlass == null) theme.copy(text = textColor ?: theme.text)
    else theme.copy(text = textColor ?: (smallGlass.content.toArgb().toLong() and 0xFFFFFFFFL), glass = false, glow = false, border = 0)
    val accent = item?.let { Color(accentOf(it, IslandHub.details(it.id), config, theme)) } ?: Color(theme.icon)
    val scale = config.scale / 100f
    val density = LocalDensity.current
    val notch = config.shape == IslandShape.NOTCH && !config.bottomMode
    // Bentuk notch menempel di tepi atas, jadi tingginya mencakup jarak sampai kamera.
    val compactHeight = if (!notch || preview) (config.height * scale).dp else {
        val gap = with(density) { placement.y.toDp() }
        (config.height * scale).dp + (gap * 2).coerceIn(0.dp, 20.dp)
    }
    val camera = placement.cameraDp.dp
    val screen = available ?: LocalConfiguration.current.screenWidthDp.dp
    val idleWidth = ((config.width * scale).dp + camera).coerceAtLeast(12.dp).coerceAtMost(screen - 16.dp)
    val eventWidth = if (config.longOnEvent) ((config.eventWidth * scale).dp + camera).coerceAtMost(screen - 16.dp) else idleWidth
    val compactWidth = if (item == null) idleWidth else eventWidth
    val others = if (config.split && !big) state.others else emptyList()
    val bubbleSize = if (config.bubbleSize > 0) (config.bubbleSize * scale).dp else compactHeight
    val slot = bubbleSize + config.bubbleGap.dp
    val wanted = if (config.multiStyle == MultiStyle.BUBBLES) others.size.coerceAtMost(config.bubbleMax) else 0
    // Kamera tengah: kapsul tetap di kamera, bulatan di kanan dulu, sisanya di kiri.
    val fit = ((screen - compactWidth - 16.dp) / slot / (if (placement.side == Side.CENTER) 2 else 1))
        .toInt().coerceAtLeast(1)
    val slots = if (placement.side == Side.CENTER) wanted.coerceAtMost(fit) * 2 else wanted.coerceAtMost(fit)
    // Kapsul melebar mengikuti tulisannya agar tidak terpotong menjadi dua tiga huruf.
    val fitting = config.fitContent && item != null
    val needed = if (item == null || !fitting && config.textMode != TextMode.WIDEN) 0.dp
    else neededWidth(item, config, placement, compactHeight)
    // Mengikuti isi: lebar pas dengan ikon dan jarak pilihan, bukan lebar tetap.
    val mainWidth = (if (fitting) needed else maxOf(compactWidth, needed)).coerceAtMost(screen - slot * slots - 16.dp)
        .coerceAtLeast(maxOf(camera + 8.dp, 20.dp))
    val specialWidth = when {
        banner -> (screen - 24.dp).coerceAtMost(420.dp)
        bigFace -> BIG_FACE.dp
        else -> null
    }
    val targetWidth = when {
        big -> (config.expandedWidth * scale).dp.coerceAtMost(screen - 16.dp)
        specialWidth != null -> specialWidth
        item == null && config.circleIdle -> camera.coerceAtLeast(compactHeight)
        item == null && config.idleContent != IdleContent.EMPTY -> mainWidth
        // Kamera samping: saat kosong kapsul hanya membungkus kamera, lalu meluncur keluar dari sana.
        item == null && placement.side != Side.CENTER -> camera + 14.dp
        item == null -> mainWidth
        else -> mainWidth
    }

    val style = if (big) config.expandStyle else config.collapseStyle
    val speed = config.speed / 100f
    val stiffness = config.stiffness * speed * speed
    fun <T> motion() = spring<T>(style.damping, stiffness)
    val rounded = config.shape == IslandShape.ROUNDED
    val fullRadius = when {
        big -> config.expandedRadius.dp
        bigFace -> 44.dp
        rounded -> 12.dp
        config.cornerRadius >= 0 -> config.cornerRadius.dp
        banner -> 30.dp
        else -> minOf(compactHeight / 2, skin.radius.dp)
    }.let { if (rounded && big) minOf(it, 20.dp) else it }

    var pressed by remember { mutableStateOf(false) }
    val press by animateFloatAsState(if (pressed) config.pressScale / 100f else 1f, spring(0.6f, 700f), label = "press")

    fun haptic() {
        if (config.haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }
    fun run(gesture: Gesture) {
        val action = config.gesture(gesture)
        if (action == GestureAction.NONE) return
        haptic()
        perform(action, openSelf)
    }

    val base = LocalViewConfiguration.current
    val viewConfiguration = remember(base, config.longPressMillis) {
        object : ViewConfiguration by base {
            override val longPressTimeoutMillis get() = config.longPressMillis.toLong()
        }
    }
    val threshold = with(density) { (80 - config.touchSensitivity * 0.6f).dp.toPx() }

    val scope = rememberCoroutineScope()
    val slide = remember { Animatable(0f) }
    var node by remember { mutableStateOf(IntSize.Zero) }
    // Geser ke samping menghilangkan kartu besar atau spanduk.
    val dismissable by rememberUpdatedState(item?.id?.takeIf { config.swipeDismiss && (big || banner) })

    val gestures = if (preview) Modifier else Modifier
        .pointerInput(config.gestures, config.longPressMillis) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    tryAwaitRelease()
                    pressed = false
                },
                onTap = { run(Gesture.TAP) },
                // Tanpa aksi ketuk ganda, ketuk tunggal tidak perlu menunggu.
                onDoubleTap = if (config.gesture(Gesture.DOUBLE_TAP) == GestureAction.NONE) null
                else { _ -> run(Gesture.DOUBLE_TAP) },
                onLongPress = {
                    run(Gesture.LONG_PRESS)
                },
            )
        }
        .pointerInput(config.gestures, threshold) {
            var drag = Offset.Zero
            // Dikunci saat jempol mulai menggeser: kartu yang keburu menutup sendiri tetap bisa dibuang.
            var target: String? = null
            detectDragGestures(
                onDragStart = {
                    drag = Offset.Zero
                    target = dismissable
                },
                onDragCancel = {
                    scope.launch { slide.animateTo(0f) }
                },
                onDragEnd = {
                    val horizontal = abs(drag.x) > abs(drag.y)
                    val id = target
                    if (id != null && horizontal) {
                        val width = node.width.toFloat()
                        val away = abs(drag.x) > maxOf(threshold, width * 0.18f)
                        scope.launch {
                            if (!away) slide.animateTo(0f, spring(0.7f, 500f))
                            else {
                                haptic()
                                try {
                                    slide.animateTo(if (drag.x > 0) width * 1.2f else -width * 1.2f, tween(170))
                                } finally {
                                    // Tetap dibuang walau animasinya terpotong sentuhan lain.
                                    IslandHub.manager.collapse()
                                    IslandHub.dismiss(id)
                                }
                                slide.snapTo(0f)
                            }
                        }
                    } else when {
                        horizontal && drag.x <= -threshold -> run(Gesture.SWIPE_LEFT)
                        horizontal && drag.x >= threshold -> run(Gesture.SWIPE_RIGHT)
                        !horizontal && drag.y <= -threshold -> run(Gesture.SWIPE_UP)
                        !horizontal && drag.y >= threshold -> run(Gesture.SWIPE_DOWN)
                    }
                },
            ) { change, amount ->
                change.consume()
                drag += amount
                if (target != null) scope.launch { slide.snapTo(drag.x) }
            }
        }

    // Sisi asal: kapsul tumbuh dan isinya meluncur dari arah kamera.
    val origin = when (placement.side) {
        Side.LEFT -> Alignment.Start
        Side.CENTER -> Alignment.CenterHorizontally
        Side.RIGHT -> Alignment.End
    }
    fun open(activity: IslandActivity) {
        if (preview) return
        haptic()
        IslandHub.manager.select(activity.id)
    }

    val bias = when (placement.side) { Side.LEFT -> 0f; Side.CENTER -> 0.5f; Side.RIGHT -> 1f }
    val align = BiasAlignment(bias * 2 - 1, if (config.bottomMode) 1f else -1f)
    val key = item?.id to big
    val sizes = remember { mutableStateMapOf<Pair<String?, Boolean>, IntSize>() }
    val morphWidth = remember { Animatable(0f) }
    val morphHeight = remember { Animatable(0f) }
    val morphRadius = remember { Animatable(0f) }
    val goal = sizes[key]
    val radiusPx = with(density) { fullRadius.toPx() }
    LaunchedEffect(goal, radiusPx, still) {
        if (goal == null) return@LaunchedEffect
        if (still || morphWidth.value == 0f) {
            morphWidth.snapTo(goal.width.toFloat())
            morphHeight.snapTo(goal.height.toFloat())
            morphRadius.snapTo(radiusPx)
            return@LaunchedEffect
        }
        val growing = goal.width * goal.height > morphWidth.value * morphHeight.value
        // Lebar lebih dulu, tinggi menyusul: gerak seperti cairan. Saat mengecil sedikit memantul.
        val damping = if (growing) style.damping else (style.damping - 0.1f).coerceAtLeast(0.55f)
        launch { morphWidth.animateTo(goal.width.toFloat(), spring(damping, stiffness, 0.5f)) }
        launch {
            morphHeight.animateTo(goal.height.toFloat(), spring(damping, stiffness * if (growing) 0.7f else 1.25f, 0.5f))
        }
        launch { morphRadius.animateTo(radiusPx, spring(1f, stiffness, 0.5f)) }
    }
    /** Ukuran kapsul yang sedang tampak; sebelum animasi mulai sama dengan tujuannya. */
    fun shownWidth() = morphWidth.value.takeIf { it > 0f } ?: goal?.width?.toFloat() ?: node.width.toFloat()
    fun shownHeight() = morphHeight.value.takeIf { it > 0f } ?: goal?.height?.toFloat() ?: node.height.toFloat()

    val painter = remember { SurfacePainter() }
    val clip = remember { Path() }
    val phase = rememberPhase(config, still, continuous = big && !preview, trigger = key)
    val surface = surfaceStyle(
        config, skin, background, glass,
        edge = accent.takeIf { !big || look == IslandStyle.BLACK },
        light = accent.takeIf { big && config.flowLight && !still && glass == null },
    )

    @Composable
    fun MainCapsule() {
        Box(
            Modifier
                .graphicsLayer {
                    scaleX = press; scaleY = press
                    translationX = slide.value
                    if (node.width > 0) alpha = (1f - abs(slide.value) / (node.width * 1.2f)).coerceIn(0f, 1f)
                }
                .onSizeChanged { node = it }
                .drawWithContent {
                    val w = shownWidth()
                    val h = shownHeight()
                    val left = bias * (size.width - w)
                    val top = if (config.bottomMode) size.height - h else 0f
                    val rect = Rect(left, top, left + w, top + h)
                    val bottomRadius = morphRadius.value.takeIf { it > 0f } ?: radiusPx
                    val topRadius = if (notch) 0f else bottomRadius
                    with(painter) { surface(rect, topRadius, bottomRadius, surface, phase.value) }
                    val content = this
                    // Isi ikut sedikit meregang bersama bentuknya, sehingga pantulan pirnya terasa.
                    val stretchX = (w / size.width).coerceIn(0.86f, 1.07f)
                    val stretchY = (h / size.height).coerceIn(0.86f, 1.07f)
                    clipPath(roundPath(clip, rect, topRadius, bottomRadius)) {
                        scale(stretchX, stretchY, rect.center) { content.drawContent() }
                    }
                }
                .then(gestures),
            contentAlignment = align,
        ) {
            val body: @Composable (String?, Boolean) -> Unit = { id, expanded ->
                // Isi yang sedang keluar tetap memakai aktivitas lamanya.
                val held = remember { arrayOfNulls<IslandActivity>(1) }
                // revision dibaca agar detail terbaru digambar ulang.
                state.current?.takeIf { it.id == id && revision >= 0 }?.let { held[0] = it }
                val shown = held[0]?.let {
                    if (private && it.kind == Kind.NOTIFICATION) {
                        it.copy(title = "Notifikasi baru", text = "Buka kunci untuk membaca")
                    } else it
                }
                // Isi memakai lebar tujuan agar teks tidak melompat selama kapsul melebar.
                val width = remember { arrayOf(targetWidth) }
                if (id == item?.id && expanded == big) width[0] = when {
                    shown == null -> targetWidth
                    expanded -> (config.expandedWidth * scale).dp.coerceAtMost(screen - 16.dp)
                    else -> specialWidth ?: mainWidth
                }
                val halo = if (config.neon && shown != null) LocalTextStyle.current.copy(
                    shadow = Shadow(Color(accentOf(shown, IslandHub.details(shown.id), config, theme)), blurRadius = 14f),
                ) else LocalTextStyle.current
                CompositionLocalProvider(LocalTextStyle provides halo) {
                Box(Modifier.onSizeChanged { sizes[id to expanded] = it }.width(width[0])) {
                    when {
                        shown == null -> IdleRow(config, skin, placement, compactHeight)
                        expanded -> ExpandedContent(
                            shown, config, skin,
                            if (config.separateCard) placement.copy(cameraDp = 0) else placement, state.total,
                            private = private && shown.kind == Kind.NOTIFICATION,
                        )
                        shown.event == Feature.FACE && config.faceStyle == FaceStyle.BIG ->
                            BigFace(shown, skin, if (placement.cameraDp > 0 && placement.side == Side.CENTER) 16.dp else 0.dp)
                        shown.event == Feature.FACE || shown.event == Feature.UNLOCK ->
                            LockContent(shown, config, skin, placement, compactHeight)
                        shown.event != null && config.eventStyle(shown.event!!).banner ->
                            BannerContent(shown, config, skin, placement, compactHeight)
                        else -> CompactContent(shown, config, skin, placement, compactHeight)
                    }
                }
                }
            }
            if (still) body(item?.id, big) else AnimatedContent(
                targetState = key,
                contentAlignment = align,
                transitionSpec = {
                    val time = (config.fadeMillis / speed).toInt()
                    val into = tween<Float>(time, delayMillis = 50)
                    val origin = TransformOrigin(bias, if (config.bottomMode) 1f else 0f)
                    // Kamera samping: isi meluncur horizontal dari sisi kamera.
                    val from = if (placement.side == Side.LEFT) -1 else 1
                    val enter = if (placement.side != Side.CENTER) {
                        fadeIn(into) + slideInHorizontally(motion()) { from * it / 3 }
                    } else when (config.transition) {
                        Transition.FLOW -> fadeIn(into) + scaleIn(motion(), 0.92f, origin)
                        Transition.FADE -> fadeIn(into)
                        Transition.SCALE -> fadeIn(into) + scaleIn(motion(), 0.8f, origin)
                        Transition.SLIDE -> fadeIn(into) + slideInVertically(motion()) { -it / 3 }
                    }
                    // Tanpa SizeTransform: ukuran tata letak berubah sekali saja, bentuknya digambar.
                    (enter togetherWith fadeOut(tween(90))) using null
                },
                label = "content",
            ) { (id, expanded) -> body(id, expanded) }
        }
    }

    /** Geseran agar tetangga kapsul utama ikut bergerak selama bentuknya berubah. */
    fun Modifier.follow(x: Float = 0f, y: Boolean = false) = graphicsLayer {
        translationX = x * (node.width - shownWidth()).coerceAtLeast(-node.width.toFloat())
        if (y) translationY = (if (config.bottomMode) 1f else -1f) * (node.height - shownHeight())
    }

    @Composable
    fun Bubble(activity: IslandActivity, shift: Float) {
        val tint = Color(accentOf(activity, IslandHub.details(activity.id), config, theme))
        val appear = remember { Animatable(if (still) 1f else 0.2f) }
        LaunchedEffect(Unit) { appear.animateTo(1f, spring(0.6f, 320f)) }
        Box(
            Modifier.follow(shift).padding(top = ((compactHeight - bubbleSize) / 2).coerceAtLeast(0.dp))
                .graphicsLayer { scaleX = appear.value; scaleY = appear.value }
                .size(bubbleSize).capsule(small, config, smallGlass, edge = tint)
                .pointerInput(activity.id) { detectTapGestures { open(activity) } },
            contentAlignment = Alignment.Center,
        ) { Badge(activity, config, small, bubbleSize - 12.dp) }
    }

    @Composable
    fun Capsules() = Column(
        horizontalAlignment = origin,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        MainCapsule()
        others.take(MAX_CAPSULES).forEach { activity ->
            key(activity.id) {
                Box(Modifier.follow(y = true)) {
                    MiniCapsule(activity, config, small, smallGlass, placement.side, mainWidth, compactHeight - 4.dp) {
                        open(activity)
                    }
                }
            }
        }
        if (others.size > MAX_CAPSULES) Box(Modifier.follow(y = true)) {
            Dots(others.drop(MAX_CAPSULES), config, small, smallGlass, ::open)
        }
    }

    @Composable
    fun Bubbles() {
        val each = if (placement.side == Side.CENTER) slots / 2 else slots
        val shown = others.take(if (placement.side == Side.CENTER) wanted.coerceAtMost(each * 2) else each)
        val right = when (placement.side) {
            Side.LEFT -> shown
            Side.RIGHT -> emptyList()
            Side.CENTER -> shown.take(each)
        }
        val left = shown - right.toSet()
        val columns = if (placement.side == Side.CENTER) maxOf(left.size, right.size) else 0
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(config.bubbleGap.dp)) {
            // Penyeimbang agar kapsul utama tidak bergeser dari kamera.
            repeat((columns - left.size).coerceAtLeast(0)) { Spacer(Modifier.width(bubbleSize)) }
            left.asReversed().forEach { key(it.id) { Bubble(it, bias) } }
            MainCapsule()
            right.forEach { key(it.id) { Bubble(it, bias - 1f) } }
            repeat((columns - right.size).coerceAtLeast(0)) { Spacer(Modifier.width(bubbleSize)) }
        }
    }

    /** Kartu terpisah: kapsul kecil tetap di kamera, kartunya muncul di bawah (atau di atas). */
    @Composable
    fun WithPill() {
        @Composable
        fun Pill() = Box(Modifier.width(mainWidth).capsule(small, config, smallGlass, edge = accent)) {
            item?.let { CompactContent(it, config, small, placement, compactHeight) }
        }
        Column(horizontalAlignment = origin, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!config.bottomMode) Pill()
            MainCapsule()
            if (config.bottomMode) Pill()
        }
    }

    @Composable
    fun Everything() = CompositionLocalProvider(LocalViewConfiguration provides viewConfiguration) {
        Box(Modifier.alpha(config.opacity / 100f).padding(GLOW_ROOM.dp)) {
            if (big && config.separateCard) WithPill() else when (config.multiStyle) {
                MultiStyle.CAPSULES -> Capsules()
                MultiStyle.BUBBLES -> Bubbles()
                MultiStyle.DOTS -> Column(horizontalAlignment = origin) {
                    MainCapsule()
                    if (others.isNotEmpty()) Box(Modifier.follow(y = true)) {
                        Dots(others, config, small, smallGlass, ::open)
                    }
                }
            }
        }
    }

    val visible = item != null || !config.autoHide || preview
    if (still) {
        if (visible) Everything() else Spacer(Modifier.size(1.dp))
    } else {
        val origin = TransformOrigin(bias, if (config.bottomMode) 1f else 0f)
        Box(Modifier.defaultMinSize(1.dp, 1.dp)) {
            AnimatedVisibility(
                visible,
                enter = scaleIn(motion(), 0.5f, origin) + fadeIn(tween(160)),
                exit = scaleOut(tween(220), 0.5f, origin) + fadeOut(tween(200)),
            ) { Everything() }
        }
    }
}

/** Lebar yang dibutuhkan agar ikon dan seluruh tulisan pulau ringkas muat. */
@Composable
private fun neededWidth(item: IslandActivity, config: Config, placement: Placement, height: Dp): Dp {
    val measure = rememberTextMeasurer()
    val style = TextStyle(fontSize = compactFont(config, height))
    val density = LocalDensity.current
    fun width(text: String): Dp {
        val full = with(density) { measure.measure(text, style, maxLines = 1).size.width.toDp() } + 6.dp
        return if (config.textMode == TextMode.WIDEN) full else minOf(full, 110.dp)
    }
    val icon = compactIcon(config, height)
    val label = compactLabel(item, config)
    val leading = icon + if (config.compactTitle) width(item.title) + 6.dp else 0.dp
    val trailing = when {
        item.event == Feature.FACE -> maxOf(icon, height - 6.dp)
        item.event == Feature.UNLOCK -> width(item.title)
        isLevel(item) -> 62.dp + width("100%")
        item.kind == Kind.MEDIA -> when {
            !config.waveform -> 20.dp
            config.eqStyle == EqStyle.RING -> icon * 0.85f
            else -> (config.eqBars.coerceIn(3, 9) * (config.eqBarWidth + 2) - 2).dp
        }
        item.kind == Kind.CHARGING -> icon + 6.dp + width(label)
        else -> width(label) + 4.dp
    } + if (item.count > 1) 24.dp else 0.dp
    val camera = placement.cameraDp.dp
    val gap = config.cameraGap.dp
    val padding = minOf(config.paddingLeft.dp, height / 2) + minOf(config.paddingRight.dp, height / 2)
    val total = padding + when {
        // Dengan kamera di tengah kedua sisi sama lebar.
        placement.side == Side.CENTER && camera > 0.dp ->
            (camera + gap * 2).coerceAtLeast(0.dp) + maxOf(leading, trailing) * 2
        placement.side == Side.CENTER -> leading + config.iconGap.dp + trailing
        else -> (camera + gap).coerceAtLeast(0.dp) + leading + config.iconGap.dp + trailing
    }
    // Dibulatkan ke atas agar angka yang berdetak tidak membuat kapsul bergetar.
    return (ceil(total.value / 6f) * 6f).dp
}

private const val MAX_CAPSULES = 2

/** Ruang di sekeliling island agar cahaya tepi tidak terpotong jendela. */
internal const val GLOW_ROOM = 8

/** Isi kapsul saat tidak ada aktivitas: kosong, jam, atau persentase baterai. */
@Composable
private fun IdleRow(config: Config, skin: Palette, placement: Placement, height: Dp) {
    val now = rememberNow(config.idleContent != IdleContent.EMPTY, 5000)
    val context = LocalContext.current
    val text = remember(now, config.idleContent) {
        when (config.idleContent) {
            IdleContent.EMPTY -> ""
            IdleContent.CLOCK -> android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date())
            IdleContent.BATTERY -> context.getSystemService(android.os.BatteryManager::class.java)
                .getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY).toString() + "%"
        }
    }
    Box(
        Modifier.fillMaxWidth().height(height).padding(horizontal = config.paddingRight.dp),
        contentAlignment = if (placement.side == Side.RIGHT) Alignment.CenterStart else Alignment.CenterEnd,
    ) { if (text.isNotEmpty()) Text(text, color = skin.text.color(), fontSize = config.fontSize.sp, maxLines = 1) }
}

/** Kapsul kecil untuk aktivitas yang berjalan bersamaan, lengkap dengan nilainya. */
@Composable
private fun MiniCapsule(
    item: IslandActivity, config: Config, skin: Palette, glass: GlassMaterial?, side: Side, width: Dp, height: Dp,
    onClick: () -> Unit,
) {
    val details = IslandHub.details(item.id)
    val accent = accentOf(item, details, config, skin).color()
    val appear = remember { Animatable(0.2f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(0.7f, 380f)) }
    Row(
        Modifier.graphicsLayer {
            scaleX = appear.value
            transformOrigin = TransformOrigin(
                when (side) { Side.LEFT -> 0f; Side.CENTER -> 0.5f; Side.RIGHT -> 1f }, 0.5f,
            )
        }.width(width).height(height).capsule(skin, config, glass)
            .pointerInput(item.id) { detectTapGestures { onClick() } }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Badge(item, config, skin, height - 10.dp)
        Text(
            item.title, Modifier.weight(1f).padding(horizontal = 8.dp), skin.text.color(), config.fontSize.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(value(item), Modifier.widthIn(max = 90.dp), inkOf(config, accent), config.fontSize.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Satu titik berwarna untuk tiap aktivitas lain. */
@Composable
private fun Dots(
    items: List<IslandActivity>, config: Config, skin: Palette, glass: GlassMaterial?, onClick: (IslandActivity) -> Unit,
) {
    Row(Modifier.padding(top = 4.dp).capsule(skin, config, glass).padding(horizontal = 4.dp)) {
        items.take(6).forEach { item ->
            Box(
                Modifier.size(22.dp).pointerInput(item.id) { detectTapGestures { onClick(item) } },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(
                    accentOf(item, IslandHub.details(item.id), config, skin).color()))
            }
        }
    }
}

/** Waktu monotonik yang diperbarui selama [active]. */
@Composable
fun rememberNow(active: Boolean, every: Long = 250): Long {
    val now by produceState(SystemClock.elapsedRealtime(), active, every) {
        value = SystemClock.elapsedRealtime()
        while (active) {
            kotlinx.coroutines.delay(every)
            value = SystemClock.elapsedRealtime()
        }
    }
    return now
}

internal fun Long.color() = Color(this)
