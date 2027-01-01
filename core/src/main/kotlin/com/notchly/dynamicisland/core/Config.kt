package com.notchly.dynamicisland.core

enum class ThemeId(val label: String) {
    IOS("iOS Dynamic Island"), SILKY("Silky Smooth"), MATERIAL_YOU("Material You"), AMOLED("AMOLED Black"),
    FROSTED("Frosted Glass"), MINIMAL("Minimal Capsule"), NEON("Neon Futuristic"), LIQUID("Real Liquid Glass"), SYSTEM("Sistem bawaan"), CUSTOM("Tema Kustom"),
}

/** Warna ARGB dan bentuk satu tema. */
data class Palette(
    val background: Long, val text: Long, val icon: Long, val border: Long,
    val radius: Int, val shadow: Int, val glow: Boolean = false, val glass: Boolean = false,
)

fun presetPalette(id: ThemeId): Palette = when (id) {
    ThemeId.IOS, ThemeId.CUSTOM -> Palette(0xFF000000, 0xFFFFFFFF, 0xFF30D158, 0x00000000, 40, 8)
    ThemeId.SILKY -> Palette(0xF0141A24, 0xFFF4F7FF, 0xFF7CC8FF, 0x33FFFFFF, 34, 12, glass = true)
    ThemeId.MATERIAL_YOU -> Palette(0xFF1D1B20, 0xFFE6E0E9, 0xFFD0BCFF, 0x00000000, 28, 6)
    ThemeId.AMOLED -> Palette(0xFF000000, 0xFFE8E8E8, 0xFF9AA0A6, 0x00000000, 24, 0)
    ThemeId.FROSTED -> Palette(0xB82A3442, 0xFFFFFFFF, 0xFFBFE3FF, 0x66FFFFFF, 34, 16, glass = true)
    ThemeId.MINIMAL -> Palette(0xFF121212, 0xFFEDEDED, 0xFFEDEDED, 0x00000000, 16, 0)
    ThemeId.LIQUID -> Palette(0x99101420, 0xFFFFFFFF, 0xFF8FD4FF, 0x00000000, 40, 10)
    ThemeId.SYSTEM -> Palette(0xFF1F1F1F, 0xFFE3E3E3, 0xFFA8C7FA, 0x00000000, 28, 4)
    ThemeId.NEON -> Palette(0xFF05060C, 0xFFEFFFFF, 0xFF00F0FF, 0xFF00F0FF, 30, 18, glow = true)
}

enum class CameraAlign(val label: String) { AUTO("Otomatis"), LEFT("Kiri"), CENTER("Tengah"), RIGHT("Kanan"), NONE("Tanpa kamera") }

enum class MotionStyle(val label: String, val damping: Float) { SILKY("Silky Smooth", 0.86f), FLUID("Fluid", 0.72f), BOUNCY("Memantul", 0.55f), CALM("Tenang", 1f) }

enum class Transition(val label: String) { FLOW("Aliran"), FADE("Pudar"), SCALE("Skala"), SLIDE("Geser") }

enum class MultiStyle(val label: String) { CAPSULES("Kapsul bertumpuk"), BUBBLES("Bulatan di samping"), DOTS("Titik warna") }

/** Tampilan island saat diperbesar. */
enum class IslandStyle(val label: String) { GLASS("Liquid Glass"), BLUR("Blur"), BLACK("Hitam"), THEME("Ikut tema") }

enum class EqStyle(val label: String) {
    BARS("Batang"), MIRROR("Cermin"), WAVE("Gelombang"), DOTS("Titik memantul"), RING("Cincin denyut"),
}

enum class IdleContent(val label: String) { EMPTY("Kosong"), CLOCK("Jam"), BATTERY("Baterai") }

enum class BorderStyle(val label: String) { ACCENT("Warna aksen"), WHITE("Putih"), RAINBOW("Pelangi"), NONE("Tanpa") }

/** Tema warna aplikasi: tiga warna latar dari atas ke bawah dan satu aksen. */
enum class AppTheme(val label: String, val top: Long, val middle: Long, val bottom: Long, val accent: Long) {
    OCEAN("Samudra", 0xFF032238, 0xFF005E8C, 0xFF4FA3B8, 0xFF5AA9FF),
    AURORA("Aurora", 0xFF0B1030, 0xFF3B2E86, 0xFF1F8F86, 0xFFB18CFF),
    SUNSET("Senja", 0xFF2A0E2E, 0xFF8E2F55, 0xFFD9825B, 0xFFFF9A62),
    MIDNIGHT("Tengah malam", 0xFF000000, 0xFF0B0F1C, 0xFF151C33, 0xFF7AA2FF),
    FOREST("Hutan", 0xFF04201A, 0xFF0F5C45, 0xFF5E9E6E, 0xFF5EE6A8),
}

enum class Gesture(val label: String) {
    TAP("Ketuk"), DOUBLE_TAP("Ketuk dua kali"), LONG_PRESS("Tekan lama"),
    SWIPE_LEFT("Geser kiri"), SWIPE_RIGHT("Geser kanan"), SWIPE_UP("Geser atas"), SWIPE_DOWN("Geser bawah"),
}

enum class GestureAction(val label: String) {
    NONE("Nonaktif"), EXPAND("Perbesar"), COLLAPSE("Kecilkan"), OPEN_APP("Buka aplikasi"),
    NEXT("Aktivitas berikutnya"), PREVIOUS("Aktivitas sebelumnya"), DISMISS("Singkirkan"), PLAY_PAUSE("Putar/jeda"),
}

val defaultGestures: Map<Gesture, GestureAction> = mapOf(
    Gesture.TAP to GestureAction.EXPAND,
    Gesture.DOUBLE_TAP to GestureAction.PLAY_PAUSE,
    Gesture.LONG_PRESS to GestureAction.OPEN_APP,
    Gesture.SWIPE_LEFT to GestureAction.PREVIOUS,
    Gesture.SWIPE_RIGHT to GestureAction.NEXT,
    Gesture.SWIPE_UP to GestureAction.COLLAPSE,
    Gesture.SWIPE_DOWN to GestureAction.EXPAND,
)

/** [system] berarti peristiwa sistem yang animasinya bisa diatur sendiri. */
enum class Feature(val label: String, val needsNotificationAccess: Boolean = false, val system: Boolean = false) {
    NOTIFICATIONS("Notifikasi", true), MUSIC("Musik dan media", true), CALLS("Panggilan", true),
    NAVIGATION("Navigasi", true),
    ALARMS("Alarm"), TIMER("Timer"), STOPWATCH("Stopwatch"), PRAYER("Waktu salat"),
    BATTERY("Pengisian daya", system = true), LOW_BATTERY("Peringatan baterai", system = true),
    VOLUME("Volume", system = true), BRIGHTNESS("Kecerahan", system = true),
    BLUETOOTH("Audio Bluetooth", system = true), HEADPHONES("Headphone kabel", system = true),
    WIFI("Wi-Fi", system = true), MOBILE_DATA("Data seluler", system = true),
    AIRPLANE("Mode pesawat", system = true), RINGER("Senyap dan getar", system = true),
    FACE("Animasi wajah", system = true), UNLOCK("Gembok terbuka", system = true),
    CHARGE_FULL("Baterai penuh", system = true), UNPLUG("Daya dicabut", system = true),
    POWER_SAVER("Penghemat baterai", system = true), DND("Jangan ganggu", system = true),
    FLASHLIGHT("Senter", system = true), HOTSPOT("Hotspot", system = true),
    BLUETOOTH_POWER("Bluetooth nyala/mati", system = true), LOCATION("Lokasi", system = true),
    NFC("NFC", system = true), ROTATION("Rotasi otomatis", system = true),
}

enum class EventAnim(val label: String) {
    POP("Muncul"), DROP("Jatuh"), BOUNCE("Pantul"), SPIN("Putar"), PULSE("Denyut"), SHAKE("Goyang"),
    FADE("Pudar"), NONE("Diam"),
}

data class EventStyle(val anim: EventAnim = EventAnim.POP, val millis: Int = 2500, val banner: Boolean = false)

fun defaultEventStyle(feature: Feature): EventStyle = when (feature) {
    Feature.VOLUME, Feature.BRIGHTNESS -> EventStyle(EventAnim.POP, 1800)
    Feature.WIFI, Feature.MOBILE_DATA, Feature.BLUETOOTH, Feature.HOTSPOT -> EventStyle(EventAnim.DROP, 2500, banner = true)
    Feature.LOW_BATTERY -> EventStyle(EventAnim.SHAKE, 5000, banner = true)
    Feature.RINGER -> EventStyle(EventAnim.SHAKE, 2200)
    Feature.BATTERY, Feature.CHARGE_FULL -> EventStyle(EventAnim.PULSE, 3500)
    Feature.AIRPLANE -> EventStyle(EventAnim.DROP, 2500)
    Feature.ROTATION -> EventStyle(EventAnim.SPIN, 2200)
    Feature.UNLOCK, Feature.FACE -> EventStyle(EventAnim.POP, 1800)
    else -> EventStyle()
}

enum class FaceStyle(val label: String) { BIG("Besar di tengah"), COMPACT("Ringkas di samping kamera") }

enum class IslandShape(val label: String) { PILL("Pil"), NOTCH("Notch bawaan"), ROUNDED("Kotak membulat") }

/** Warna hanya menjadi semburat; [strength] seberapa pekat dan [frost] seberapa buram susunya. */
enum class GlassTint(val label: String, val color: Long, val strength: Float, val frost: Float) {
    CLEAR("Clear Glass", 0xFFFFFFFF, 0.04f, 0f), FROSTED("Frosted Glass", 0xFFC9D6EA, 0.16f, 1f),
    CRYSTAL("Crystal White", 0xFFFFFFFF, 0.24f, 0.35f), SMOKY("Smoky Glass", 0xFF39404D, 0.55f, 0.25f),
    DARK("Dark Glass", 0xFF04060B, 0.75f, 0f), BLUE("Blue Glass", 0xFF1F6FFF, 0.34f, 0f),
    PURPLE("Purple Glass", 0xFF8250FF, 0.34f, 0f), AURORA("Aurora Glass", 0xFF23D5AB, 0.30f, 0f),
    CUSTOM("Warna sendiri", 0xFF35E0C2, 0.34f, 0f),
}

/** Semua nilai dalam persen kecuali [blur] (radius dp). */
data class GlassSettings(
    val tint: GlassTint = GlassTint.SMOKY,
    val customTint: Long = 0xFF35E0C2,
    val opacity: Int = 72,
    val blur: Int = 24,
    val reflection: Int = 60,
    val highlight: Int = 60,
    val edge: Int = 65,
    val refraction: Int = 50,
    val shadow: Int = 50,
    val gloss: Int = 60,
    val reflectSpeed: Int = 100,
)

enum class NotificationFilter(val label: String) { ALL("Semua"), IMPORTANT("Hanya penting") }

/** Ikon lagu di island: logo not musik atau sampul albumnya. */
enum class MediaIcon(val label: String) { NOTE("Logo not musik"), ART("Sampul lagu") }

/** Cara menampilkan tulisan yang tidak muat di pulau ringkas. */
enum class TextMode(val label: String) { WIDEN("Kapsul melebar"), MARQUEE("Teks berjalan"), ELLIPSIS("Titik-titik") }

/** Hiasan yang bergerak di kartu musik. */
enum class MusicDecor(val label: String) {
    NONE("Tanpa"), STARS("Bintang jatuh"), RAIN("Hujan"), SNOW("Salju"), BUBBLES("Gelembung"), NOTES("Not musik")
}

data class Config(
    val enabled: Boolean = false,
    val onboarded: Boolean = false,
    val theme: ThemeId = ThemeId.LIQUID,
    val custom: Palette = presetPalette(ThemeId.CUSTOM),
    // Posisi dan ukuran (dp)
    val cameraAlign: CameraAlign = CameraAlign.AUTO,
    val offsetX: Int = 0,
    val offsetY: Int = 0,
    val topMargin: Int = 4,
    val width: Int = 100,
    val height: Int = 34,
    val expandedWidth: Int = 350,
    val cornerRadius: Int = -1,
    val paddingLeft: Int = 10,
    val paddingRight: Int = 10,
    val cameraWidth: Int = 0,
    val scale: Int = 100,
    val opacity: Int = 100,
    val shadow: Int = -1,
    val iconSize: Int = 22,
    val fontSize: Int = 13,
    // Animasi
    val speed: Int = 100,
    val stiffness: Int = 300,
    val fadeMillis: Int = 260,
    val expandStyle: MotionStyle = MotionStyle.BOUNCY,
    val collapseStyle: MotionStyle = MotionStyle.FLUID,
    val transition: Transition = Transition.FLOW,
    // Island ringkas
    val longOnEvent: Boolean = true,
    val eventWidth: Int = 150,
    val circleIdle: Boolean = false,
    val idleContent: IdleContent = IdleContent.EMPTY,
    val compactTitle: Boolean = false,
    val compactColor: Long = 0,
    val textColor: Long = 0,
    val borderStyle: BorderStyle = BorderStyle.ACCENT,
    /** Dalam sepersepuluh dp. */
    val borderWidth: Int = 12,
    val glow: Int = 60,
    val glowPulse: Boolean = true,
    val pressScale: Int = 95,
    val bottomMode: Boolean = false,
    // Bulatan aktivitas lain. Ukuran 0 berarti setinggi kapsul.
    val bubbleSize: Int = 0,
    val bubbleGap: Int = 8,
    val bubbleMax: Int = 3,
    // Aplikasi
    val appTheme: AppTheme = AppTheme.OCEAN,
    val navOpacity: Int = 35,
    val navBlur: Int = 24,
    // Island yang diperbesar
    val separateCard: Boolean = false,
    val showAppName: Boolean = true,
    val showActions: Boolean = true,
    val messageLines: Int = 4,
    val expandedPadding: Int = 20,
    val expandedStyle: IslandStyle = IslandStyle.GLASS,
    /** 0 berarti warna otomatis. */
    val accent: Long = 0,
    /** 0 berarti mengikuti isi. */
    val expandedHeight: Int = 0,
    val expandedRadius: Int = 38,
    val expandedOpacity: Int = 86,
    val flowLight: Boolean = true,
    // Equalizer musik
    val eqStyle: EqStyle = EqStyle.BARS,
    val eqBars: Int = 5,
    val eqSpeed: Int = 100,
    val eqRainbow: Boolean = false,
    val eqPeaks: Boolean = true,
    val eqBarWidth: Int = 3,
    // Perilaku
    val autoHide: Boolean = false,
    val autoExpand: Boolean = true,
    val touchSensitivity: Int = 50,
    val longPressMillis: Int = 450,
    val expandedTimeout: Int = 6,
    val notificationSeconds: Int = 6,
    val notificationFilter: NotificationFilter = NotificationFilter.ALL,
    val hidePreview: Boolean = false,
    val showOnLockScreen: Boolean = true,
    val lockHideContent: Boolean = true,
    val glass: GlassSettings = GlassSettings(),
    val shape: IslandShape = IslandShape.PILL,
    val faceStyle: FaceStyle = FaceStyle.BIG,
    /** Hanya berisi peristiwa yang diubah pengguna. */
    val events: Map<Feature, EventStyle> = emptyMap(),
    val hideLandscape: Boolean = true,
    val haptics: Boolean = true,
    val split: Boolean = true,
    val multiStyle: MultiStyle = MultiStyle.BUBBLES,
    /** Setiap jenis aktivitas punya warnanya sendiri. */
    val colorful: Boolean = true,
    val waveform: Boolean = true,
    val rotateArtwork: Boolean = true,
    val mediaIcon: MediaIcon = MediaIcon.ART,
    val songRing: Boolean = true,
    val textMode: TextMode = TextMode.WIDEN,
    val musicDecor: MusicDecor = MusicDecor.STARS,
    val beatSync: Boolean = false,
    val swipeDismiss: Boolean = true,
    val barVeil: Boolean = true,
    val fitContent: Boolean = true,
    val cameraGap: Int = 4,
    val iconGap: Int = 10,
    val artColor: Boolean = true,
    val neon: Boolean = true,
    val iconColor: Long = 0,
    val chargeIsland: Boolean = true,
    val startOnBoot: Boolean = true,
    val batteryNormal: Long = 0xFF30D158,
    val batteryLow: Long = 0xFFFFD60A,
    val batteryCritical: Long = 0xFFFF453A,
    val gestures: Map<Gesture, GestureAction> = defaultGestures,
    val disabledFeatures: Set<Feature> = emptySet(),
    val blockedApps: Set<String> = emptySet(),
    /** Kosong berarti semua aplikasi diizinkan. */
    val allowedOnly: Set<String> = emptySet(),
    val hiddenInApps: Set<String> = emptySet(),
    val priority: List<Kind> = Kind.entries,
) {
    fun eventStyle(feature: Feature) = events[feature] ?: defaultEventStyle(feature)
    fun on(feature: Feature) = feature !in disabledFeatures
    fun gesture(g: Gesture) = gestures[g] ?: GestureAction.NONE
    fun appAllowed(pkg: String) = pkg !in blockedApps && (allowedOnly.isEmpty() || pkg in allowedOnly)
    fun palette() = if (theme == ThemeId.CUSTOM) custom else presetPalette(theme)

    /** Mengembalikan tampilan dan perilaku, tanpa mematikan island atau menghapus daftar aplikasi. */
    fun reset() = Config(
        enabled = enabled, onboarded = onboarded, blockedApps = blockedApps,
        allowedOnly = allowedOnly, hiddenInApps = hiddenInApps,
    )
}
