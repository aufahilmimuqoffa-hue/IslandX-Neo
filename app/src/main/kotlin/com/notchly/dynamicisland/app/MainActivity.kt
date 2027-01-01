package com.notchly.dynamicisland.app

import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.core.animateFloatAsState
import android.app.Application
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import com.notchly.dynamicisland.overlay.glass.GlassMaterial
import com.notchly.dynamicisland.overlay.glass.GlassRenderer
import kotlin.math.abs
import com.notchly.dynamicisland.data.SettingsRepository
import com.notchly.dynamicisland.overlay.R
import com.notchly.dynamicisland.service.IslandController
import com.notchly.dynamicisland.service.PrayerScheduler
import com.notchly.dynamicisland.service.TimerCenter

class NotchlyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        SettingsRepository.init(this)
        TimerCenter.init(this)
    }
}

/** [tab] berarti halaman punya tombol di bar bawah; lainnya dibuka dari ubin di Beranda. */
enum class Page(val label: String, val icon: Int, val tab: Boolean = false) {
    HOME("Beranda", com.notchly.dynamicisland.app.R.drawable.ic_home, true),
    TRY("Coba", R.drawable.ic_play, true),
    SETUP("Penyiapan", com.notchly.dynamicisland.app.R.drawable.ic_target, true),
    SETTINGS("Pengaturan", com.notchly.dynamicisland.app.R.drawable.ic_sliders, true),
    ABOUT("Tentang", com.notchly.dynamicisland.app.R.drawable.ic_info, true),
    FEATURES("Fitur", R.drawable.ic_bolt),
    GESTURES("Gestur", R.drawable.ic_next),
    COMPATIBILITY("Perangkat", R.drawable.ic_phone),
    ADVANCED("Lanjutan", R.drawable.ic_timer),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        PrayerScheduler.schedule(this)
        setContent {
            val config by SettingsRepository.config.collectAsState()
            val look = config.appTheme
            val accent = Color(look.accent)
            MaterialTheme(
                darkColorScheme(
                    primary = accent, onPrimary = Color(0xFF04121F), secondary = accent,
                    secondaryContainer = accent.copy(alpha = 0.3f), onSecondaryContainer = Color.White,
                    background = Color(look.top), surface = Color(look.top),
                    surfaceVariant = Color(0xFF12324C), surfaceContainerHighest = Color(0xFF12324C),
                ),
            ) {
                Surface(
                    Modifier.fillMaxSize(), color = Color(look.top), contentColor = Color.White,
                ) {
                    val access = rememberAccess()
                    Crossfade(if (!access) 0 else if (!config.onboarded) 1 else 2, label = "root") {
                        when (it) {
                            0 -> AccessGate()
                            1 -> Onboarding()
                            else -> Shell()
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        IslandController.resume(this)
    }
}

@Composable
private fun Shell() {
    var page by rememberSaveable { mutableStateOf(Page.HOME) }
    val config by SettingsRepository.config.collectAsState()
    val look = config.appTheme
    // Isi direkam ke satu lapisan agar bar kaca bisa memburamkan apa yang ada di belakangnya.
    val backdrop = rememberGraphicsLayer()
    BackHandler(page != Page.HOME) { page = Page.HOME }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .drawWithContent {
                    backdrop.record { this@drawWithContent.drawContent() }
                    drawLayer(backdrop)
                }
                .background(Brush.verticalGradient(listOf(Color(look.top), Color(look.middle), Color(look.bottom))))
                .drawBehind { blobs() },
        ) {
            key(page) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
                        .padding(start = 18.dp, end = 18.dp, top = 12.dp)
                        .navigationBarsPadding().padding(bottom = 110.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    PageHeader(page) { page = it }
                    when (page) {
                        Page.HOME -> HomeScreen { page = it }
                        Page.TRY -> TryScreen()
                        Page.SETUP -> SetupScreen()
                        Page.SETTINGS -> AppearanceScreen()
                        Page.ABOUT -> AboutScreen()
                        Page.FEATURES -> FeaturesScreen()
                        Page.GESTURES -> GestureScreen()
                        Page.COMPATIBILITY -> CompatibilityScreen()
                        Page.ADVANCED -> AdvancedScreen()
                    }
                }
            }
        }
        GlassBar(
            backdrop, page, config.navOpacity / 100f, config.navBlur,
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 18.dp, vertical = 12.dp),
        ) { page = it }
    }
}

@Composable
private fun PageHeader(page: Page, go: (Page) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (!page.tab) Text(
            "‹", Modifier.clip(CircleShape).clickable(onClickLabel = "Kembali") { go(Page.HOME) }
                .padding(horizontal = 14.dp), fontSize = 34.sp,
        )
        Column(Modifier.weight(1f)) {
            Text(
                if (page == Page.HOME) "IslandX Neo" else page.label, Modifier.testTag("title"),
                fontSize = 32.sp, fontWeight = FontWeight.Bold,
            )
            Text("Semua aktivitas di satu pulau", color = Color(0xFFA8BFD6), fontSize = 14.sp)
        }
        if (page != Page.TRY) Text(
            "Coba", Modifier.clip(CircleShape).background(CARD).clickable { go(Page.TRY) }
                .padding(horizontal = 24.dp, vertical = 14.dp), fontWeight = FontWeight.SemiBold,
        )
    }
}

/**
 * Bar bawah mengambang dari mesin kaca yang sama dengan island: latar diburamkan (Android 12+), lalu
 * keping kaca digambar di atasnya. Penanda tab meregang seperti cairan saat berpindah.
 */
@Composable
private fun GlassBar(
    backdrop: GraphicsLayer, page: Page, opacity: Float, blur: Int, modifier: Modifier, go: (Page) -> Unit,
) {
    val tabs = Page.entries.filter { it.tab }
    val config by SettingsRepository.config.collectAsState()
    val accent = MaterialTheme.colorScheme.primary
    val blurred = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Zero) }
    val selected = tabs.indexOf(page).coerceAtLeast(0)
    val x = remember { Animatable(selected.toFloat()) }
    LaunchedEffect(selected) { x.animateTo(selected.toFloat(), spring(0.62f, 320f)) }
    val base = remember(config.glass) { GlassMaterial.from(config.glass) }
    // Tanpa buram (Android lama) kacanya dibuat lebih pekat agar tetap terbaca.
    val body = base.copy(opacity = if (Build.VERSION.SDK_INT >= 31) opacity else 0.97f)
    val drop = body.copy(
        body = if (base.light) Color.White else Color(0xFFCFE6FF), opacity = if (base.light) 0.7f else 0.1f,
        frost = 0f, shadow = 0f, aurora = false,
    )
    val bar = remember { GlassRenderer() }
    val mark = remember { GlassRenderer() }
    val path = remember { Path() }
    // Bar bisa diseret dengan jempol: penanda kaca mengikuti dan membesar seperti lensa.
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    val lift by animateFloatAsState(if (dragging) 1f else 0f, spring(0.55f, 420f), label = "lift")
    val current by rememberUpdatedState(page)
    val open by rememberUpdatedState(go)
    val under by remember { derivedStateOf { x.value.roundToInt().coerceIn(0, tabs.lastIndex) } }
    Box(
        modifier.fillMaxWidth().height(76.dp).onGloballyPositioned { origin = it.positionInRoot() }
            .drawBehind {
                val round = size.height / 2
                val rect = Rect(Offset.Zero, size)
                // Pantulan bergeser mengikuti penanda, jadi tidak perlu animasi yang jalan terus.
                val phase = (0.3f + x.value * 0.23f).mod(1f)
                if (Build.VERSION.SDK_INT >= 31 && blur > 0) {
                    val radius = blur.dp.toPx()
                    blurred.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
                    blurred.record { translate(-origin.x, -origin.y) { drawLayer(backdrop) } }
                    path.reset()
                    path.addRoundRect(RoundRect(rect, CornerRadius(round)))
                    clipPath(path) { drawLayer(blurred) }
                }
                with(bar) { glass(rect, round, round, body, phase) }
                if (page.tab || dragging) {
                    val inset = 6.dp.toPx()
                    val slot = (size.width - inset * 2) / tabs.size
                    val stretch = (abs(x.velocity) * 0.07f).coerceAtMost(0.6f)
                    val width = slot * (1f + stretch + 0.16f * lift)
                    val center = inset + slot * (x.value + 0.5f)
                    val squash = inset + size.height * stretch * 0.08f
                    val bulge = 9.dp.toPx() * lift
                    val spot = Rect(center - width / 2, squash - bulge, center + width / 2, size.height - squash + bulge)
                    with(mark) { glass(spot, spot.height / 2, spot.height / 2, drop, (phase + 0.5f) % 1f) }
                }
            }
            .pointerInput(tabs.size) {
                val inset = 6.dp.toPx()
                var finger = 0f
                fun at(position: Float) =
                    ((position - inset) / ((size.width - inset * 2) / tabs.size) - 0.5f).coerceIn(0f, tabs.lastIndex.toFloat())
                fun follow(position: Float) {
                    finger = at(position)
                    scope.launch { x.animateTo(finger, spring(0.72f, 900f)) }
                }
                fun release() {
                    dragging = false
                    val index = finger.roundToInt()
                    scope.launch { x.animateTo(index.toFloat(), spring(0.55f, 380f)) }
                    if (tabs[index] != current) open(tabs[index])
                }
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true; follow(it.x) },
                    onDragEnd = { release() },
                    onDragCancel = { release() },
                ) { change, _ ->
                    change.consume()
                    follow(change.position.x)
                }
            }
            .padding(6.dp),
    ) {
        Row(Modifier.fillMaxSize()) {
            tabs.forEach { p ->
                val tint = when {
                    base.light -> base.content
                    p == if (dragging) tabs[under] else page -> accent
                    else -> Color(0xFFE3EEFA)
                }
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(CircleShape).clickable { go(p) }.testTag("nav_${p.name}"),
                    Arrangement.Center, Alignment.CenterHorizontally,
                ) {
                    Icon(painterResource(p.icon), null, Modifier.size(24.dp), tint)
                    Text(p.label, color = tint, fontSize = 10.sp, maxLines = 1)
                }
            }
        }
    }
}

/** Gelembung warna di latar, supaya kaca punya sesuatu untuk dibiaskan. */
private fun DrawScope.blobs() {
    listOf(
        Triple(Color(0xFF35E0C2), 0.05f, 0.18f), Triple(Color(0xFF7C5CFF), 1f, 0.42f),
        Triple(Color(0xFFFF5FA2), 0.1f, 0.72f), Triple(Color(0xFF2E9BFF), 0.9f, 0.95f),
    ).forEach { (color, px, py) ->
        val center = Offset(size.width * px, size.height * py)
        val radius = size.width * 0.62f
        drawCircle(Brush.radialGradient(listOf(color.copy(0.34f), Color.Transparent), center, radius), radius, center)
    }
}
