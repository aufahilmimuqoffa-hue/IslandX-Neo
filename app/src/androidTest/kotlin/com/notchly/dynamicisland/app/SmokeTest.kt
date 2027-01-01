package com.notchly.dynamicisland.app

import android.app.UiAutomation
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.media.AudioManager
import android.os.Build
import android.util.Log
import com.notchly.dynamicisland.core.Feature
import com.notchly.dynamicisland.core.FaceStyle
import com.notchly.dynamicisland.core.IslandShape
import com.notchly.dynamicisland.core.ThemeId
import com.notchly.dynamicisland.overlay.demoEvent
import com.notchly.dynamicisland.service.TopLayerService
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.notchly.dynamicisland.core.Kind
import android.os.SystemClock
import com.notchly.dynamicisland.core.CameraAlign
import com.notchly.dynamicisland.core.IslandActivity
import com.notchly.dynamicisland.core.IslandStyle
import com.notchly.dynamicisland.core.MultiStyle
import com.notchly.dynamicisland.overlay.Details
import com.notchly.dynamicisland.overlay.IslandAction
import com.notchly.dynamicisland.core.TextMode
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.notchly.dynamicisland.overlay.MediaInfo
import com.notchly.dynamicisland.overlay.R
import com.notchly.dynamicisland.data.SettingsRepository
import com.notchly.dynamicisland.overlay.IslandHub
import com.notchly.dynamicisland.service.IslandController
import com.notchly.dynamicisland.service.IslandService
import com.notchly.dynamicisland.service.NotificationService
import com.notchly.dynamicisland.service.TimerCenter
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.FileInputStream

/** Alat bantu bersama untuk uji di emulator. */
abstract class DeviceTest {
    protected val instrumentation = InstrumentationRegistry.getInstrumentation()
    protected val pkg = "com.notchly.dynamicisland"

    /** Tanpa bendera ini layanan aksesibilitas (lapisan atas) dimatikan selama uji. */
    private val automation: UiAutomation
        get() = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)

    protected fun shell(command: String): String =
        automation.executeShellCommand(command).use { fd ->
            FileInputStream(fd.fileDescriptor).readBytes().decodeToString()
        }

    protected fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    protected fun await(what: String, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (!condition()) {
            assertTrue("Tidak terjadi: $what", System.currentTimeMillis() < end)
            Thread.sleep(100)
        }
    }

    /** Aplikasi mewajibkan Aksesibilitas; di emulator dinyalakan lewat pengaturan aman. */
    protected fun aksesibilitas(on: Boolean) {
        if (on) {
            shell("settings put secure enabled_accessibility_services $pkg/com.notchly.dynamicisland.service.TopLayerService")
            shell("settings put secure accessibility_enabled 1")
        } else shell("settings delete secure enabled_accessibility_services")
    }

    protected fun screenshot(name: String, wait: Long = 2500) {
        Thread.sleep(wait)
        shell("screencap -p /data/local/tmp/notchly-$name-${Build.VERSION.SDK_INT}.png")
    }
}

@RunWith(AndroidJUnit4::class)
class PagesTest : DeviceTest() {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun allPagesOpen() {
        aksesibilitas(false)
        rule.waitUntil(15_000) { rule.onAllNodesWithTag("gate").fetchSemanticsNodes().isNotEmpty() }
        screenshot("02-wajib", 1200)
        aksesibilitas(true)
        rule.waitUntil(15_000) { rule.onAllNodesWithTag("gate").fetchSemanticsNodes().isEmpty() }
        screenshot("01-onboarding")
        main { SettingsRepository.update { it.copy(onboarded = true) } }
        rule.waitForIdle()
        screenshot("02-home")
        Page.entries.drop(1).forEach { page ->
            if (page.tab) rule.onNodeWithTag("nav_${page.name}").performClick()
            else {
                rule.onNodeWithTag("nav_HOME").performClick()
                rule.onNodeWithTag("tile_${page.name}").performSemanticsAction(SemanticsActions.OnClick)
                rule.waitForIdle()
                rule.onNodeWithTag("title").assertTextEquals(page.label)
            }
            rule.waitForIdle()
            screenshot("03-${page.name.lowercase()}")
        }
        // Bar bawah diseret dari Beranda ke tab paling kanan.
        rule.onNodeWithTag("nav_HOME").performClick()
        rule.onNodeWithTag("nav_HOME").performTouchInput {
            swipe(center, Offset(center.x + width * (Page.entries.count { it.tab } - 1), center.y), 600)
        }
        rule.waitForIdle()
        rule.onNodeWithTag("title").assertTextEquals(Page.entries.last { it.tab }.label)
        listOf(LookTab.SIZE, LookTab.GLASS, LookTab.EVENTS, LookTab.LOCK).forEach { tab ->
            rule.onNodeWithTag("nav_HOME").performClick()
            rule.onNodeWithTag("tile_${tab.name}").performSemanticsAction(SemanticsActions.OnClick)
            rule.waitForIdle()
            screenshot("03-tab-${tab.name.lowercase()}")
        }
        aksesibilitas(false)
    }
}

/**
 * Sengaja tanpa aturan uji Compose: aturan itu membekukan jam animasi semua jendela,
 * sehingga overlay tidak digambar ulang seperti di perangkat sungguhan.
 */
@RunWith(AndroidJUnit4::class)
class IslandTest : DeviceTest() {
    @Test fun islandShowsTimerAndNotification() {
        val context = instrumentation.targetContext
        main { SettingsRepository.update { it.copy(onboarded = true) } }
        aksesibilitas(true)
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        shell("appops set $pkg SYSTEM_ALERT_WINDOW allow")
        if (Build.VERSION.SDK_INT >= 33) shell("pm grant $pkg android.permission.POST_NOTIFICATIONS")
        val listener = "$pkg/com.notchly.dynamicisland.service.NotificationService"
        if (Build.VERSION.SDK_INT >= 29) shell("cmd notification allow_listener $listener")
        await("izin overlay") { IslandController.canRun(context) }
        main { IslandController.start(context) }
        await("layanan aktif") { IslandService.running.value }
        await("jendela overlay") { shell("dumpsys window windows").contains("IslandX Neo") }

        await("lapisan atas") { TopLayerService.instance.value != null }
        shell("input keyevent KEYCODE_HOME")
        main { TimerCenter.startTimer(90_000) }
        await("timer di island") { IslandHub.state.value.current?.kind == Kind.TIMER }
        screenshot("04-timer")
        main { IslandHub.manager.expand() }
        screenshot("05-timer-diperbesar")
        main { IslandHub.manager.collapse() }

        if (Build.VERSION.SDK_INT >= 29) {
            await("akses notifikasi") { NotificationService.connected.value }
            shell("cmd notification post -S bigtext -t Halo uji Pesan_uji_notifikasi")
            await("notifikasi di island") { IslandHub.state.value.current?.kind == Kind.NOTIFICATION }
            screenshot("06-notifikasi", 8000)
        }

        // Banyak aktivitas sekaligus: navigasi, timer, stopwatch, dalam tiga gaya.
        main {
            IslandHub.clear()
            TimerCenter.startTimer(90_000)
            TimerCenter.toggleWatch()
            IslandHub.post(
                IslandActivity("nav:uji", Kind.NAVIGATION, "Belok kiri", "200 m"), Details(icon = R.drawable.ic_nav),
            )
        }
        await("tiga aktivitas") { IslandHub.state.value.total >= 3 }
        screenshot("07-bulatan", 7000)
        main { SettingsRepository.update { it.copy(multiStyle = MultiStyle.CAPSULES) } }
        screenshot("08a-kapsul")
        main { SettingsRepository.update { it.copy(multiStyle = MultiStyle.DOTS) } }
        screenshot("08b-titik")
        // Kamera di samping.
        main { SettingsRepository.update { it.copy(multiStyle = MultiStyle.BUBBLES, cameraAlign = CameraAlign.LEFT) } }
        screenshot("09a-kamera-kiri")
        main { SettingsRepository.update { it.copy(cameraAlign = CameraAlign.RIGHT) } }
        screenshot("09b-kamera-kanan", 7000)
        // Musik dengan equalizer, lalu diperbesar dalam tiap gaya.
        main {
            SettingsRepository.update { it.copy(cameraAlign = CameraAlign.AUTO) }
            IslandHub.clear()
            IslandHub.post(
                IslandActivity("media:uji", Kind.MEDIA, "Lagu Uji", "Penyanyi"),
                Details(icon = R.drawable.ic_note, media = MediaInfo(true, 200_000, 142_000,
                    SystemClock.elapsedRealtime(), 1f, {}, {})),
            )
        }
        screenshot("09c-musik")
        // Dengan sampul lagu: lingkaran progres mengelilingi sampulnya, teks berwarna pilihan.
        val cover = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).apply {
            eraseColor(0xFF2E9BFF.toInt())
            Canvas(this).drawCircle(48f, 30f, 18f, Paint().apply { color = 0xFFFFD60A.toInt() })
        }
        main {
            SettingsRepository.update { it.copy(textColor = 0xFFFFD60A, expandedTimeout = 0) }
            IslandHub.post(
                IslandActivity("media:uji", Kind.MEDIA, "Lagu Uji", "Penyanyi"),
                Details(icon = R.drawable.ic_note, image = cover, media = MediaInfo(true, 200_000, 142_000,
                    SystemClock.elapsedRealtime(), 1f, {}, {})),
            )
            IslandHub.manager.expand()
        }
        screenshot("10-sampul", 6000)
        // Seperti tangkapan layar pengguna: kamera kiri, sampul dan equalizer dirapatkan.
        main {
            IslandHub.manager.collapse()
            SettingsRepository.update { it.copy(textColor = 0, cameraAlign = CameraAlign.LEFT, cameraWidth = 30) }
        }
        screenshot("10-rapat", 3000)
        main { SettingsRepository.update { it.copy(cameraGap = 30, iconGap = 40, bubbleGap = 24) } }
        screenshot("10-renggang", 3000)
        main {
            SettingsRepository.update {
                it.copy(cameraGap = 4, iconGap = 10, bubbleGap = 6, cameraAlign = CameraAlign.AUTO, cameraWidth = 0)
            }
            SettingsRepository.update { it.copy(textColor = 0) }
        }
        listOf(IslandStyle.GLASS, IslandStyle.BLUR, IslandStyle.BLACK).forEach { style ->
            main {
                SettingsRepository.update { it.copy(expandedStyle = style, expandedTimeout = 0) }
                IslandHub.manager.expand()
            }
            screenshot("10-${style.name.lowercase()}", 7000)
        }
        main {
            SettingsRepository.update { it.copy(separateCard = true, expandedStyle = IslandStyle.GLASS) }
        }
        screenshot("10-terpisah", 5000)
        main { SettingsRepository.update { it.reset() } }
        pesanDanGeser()

        peristiwa()
        ukurGambar()
        layarKunci()

        tombolCepat()

        main { IslandController.stop(context) }
        await("layanan berhenti") { !IslandService.running.value }
        // Hanya baris daftar jendela; dumpsys juga menyebut jendela lama di bagian riwayat.
        val window = Regex("Window #\\d+ Window\\{[^}]* IslandX Neo\\}")
        await("jendela hilang") { !window.containsMatchIn(shell("dumpsys window windows")) }
        scenario.close()
    }

    /** Kartu pesan dengan tombol Balas dan Dibaca, digeser pergi; lalu ukuran paling mungil. */
    private fun pesanDanGeser() {
        bersihkan()
        main {
            // Tanpa tutup otomatis agar uji geser tidak bergantung pada kecepatan emulator.
            SettingsRepository.update { it.copy(expandedTimeout = 0) }
            IslandHub.post(
                IslandActivity("notif:uji", Kind.NOTIFICATION, "Teman", "Nanti sore jadi kumpul di tempat biasa?"),
                Details(reply = {}, actions = listOf(IslandAction("Dibaca") {})),
            )
            IslandHub.manager.expand()
        }
        screenshot("10-pesan", 3000)
        val metrics = instrumentation.targetContext.resources.displayMetrics
        val y = (90 * metrics.density).toInt()
        shell("input swipe ${metrics.widthPixels / 5} $y ${metrics.widthPixels - 20} $y 600")
        Thread.sleep(1500)
        Log.i("NOTCHLYGFX", "sesudah geser: ${IslandHub.state.value.current?.id} diperbesar=${IslandHub.state.value.expanded}")
        await("pesan tergeser pergi") { IslandHub.state.value.current?.id != "notif:uji" }
        bersihkan()
        main {
            SettingsRepository.update { it.copy(width = 10, height = 16, eventWidth = 30, textMode = TextMode.ELLIPSIS) }
            TimerCenter.startTimer(90_000)
        }
        screenshot("10-mungil", 3000)
        main { SettingsRepository.update { it.reset() } }
        bersihkan()
        // Judul panjang: kapsul harus melebar, bukan memotong menjadi dua tiga huruf.
        main {
            IslandHub.post(
                IslandActivity("nav:panjang", Kind.NAVIGATION, "Belok kiri", "Jalan Jenderal Sudirman"),
                Details(icon = R.drawable.ic_nav),
            )
        }
        screenshot("10-teks", 3000)
        bersihkan()
    }

    /** Tombol Pengaturan Cepat membuka aplikasi. */
    private fun tombolCepat() {
        val tile = "$pkg/com.notchly.dynamicisland.app.OpenTile"
        shell("input keyevent KEYCODE_HOME")
        shell("cmd statusbar add-tile $tile")
        Thread.sleep(1500)
        shell("cmd statusbar expand-settings")
        Thread.sleep(2500)
        screenshot("10-tombol-cepat", 500)
        shell("cmd statusbar click-tile $tile")
        await("aplikasi terbuka dari tombol cepat") {
            shell("dumpsys activity activities").lines()
                .any { "ResumedActivity" in it && "$pkg/.app.MainActivity" in it }
        }
        shell("cmd statusbar remove-tile $tile")
    }

    private fun bersihkan() = main {
        IslandHub.manager.collapse()
        listOf("sys", "notif", "nav", "media").forEach(IslandHub::removeWhere)
        TimerCenter.cancelTimer()
        TimerCenter.resetWatch()
    }

    /** Peristiwa sungguhan dari sistem (volume, mode pesawat, baterai) lalu contoh yang tidak bisa dipicu. */
    private fun peristiwa() {
        bersihkan()
        Thread.sleep(2000)
        val sys = { name: String -> IslandHub.state.value.current?.id == "sys:$name" }
        // Volume diubah lewat AudioManager: perintah shell tidak berpengaruh di sebagian emulator.
        val audio = instrumentation.targetContext.getSystemService(AudioManager::class.java)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 9, 0)
        await("volume di island") { sys("VOLUME") }
        screenshot("11-volume", 700)
        Thread.sleep(2500)
        if (Build.VERSION.SDK_INT >= 30) {
            shell("cmd connectivity airplane-mode enable")
            await("mode pesawat di island") { sys("AIRPLANE") }
            screenshot("12-pesawat", 1500)
            shell("cmd connectivity airplane-mode disable")
            Thread.sleep(3500)
        }
        bersihkan()
        listOf(Feature.WIFI to "13-spanduk", Feature.FACE to "14-wajah", Feature.UNLOCK to "15-gembok").forEach { (feature, name) ->
            main { demoEvent(feature, SettingsRepository.config.value) }
            screenshot(name, 800)
            bersihkan()
            Thread.sleep(1200)
        }
        main {
            SettingsRepository.update { it.copy(faceStyle = FaceStyle.COMPACT, shape = IslandShape.NOTCH, theme = ThemeId.SYSTEM) }
            demoEvent(Feature.FACE, SettingsRepository.config.value)
        }
        screenshot("16-notch-wajah-ringkas", 800)
        bersihkan()
        main { SettingsRepository.update { it.reset() } }
    }

    /** Buka tutup berulang lalu catat statistik gambar. Angka emulator hanya pembanding kasar. */
    private fun ukurGambar() {
        main { TimerCenter.startTimer(90_000) }
        Thread.sleep(2000)
        shell("dumpsys gfxinfo $pkg reset")
        repeat(8) {
            main { IslandHub.manager.expand() }
            Thread.sleep(700)
            main { IslandHub.manager.collapse() }
            Thread.sleep(700)
        }
        shell("dumpsys gfxinfo $pkg").lines()
            .filter { line -> listOf("Total frames", "Janky frames", "percentile").any { it in line } }
            .forEach { Log.i("NOTCHLYGFX", it.trim()) }
        main { IslandHub.manager.expand() }
        screenshot("17-mantul", 120)
        bersihkan()
    }

    private fun layarKunci() {
        aksesibilitas(true)
        await("lapisan atas") { TopLayerService.instance.value != null }
        shell("locksettings set-pin 1234")
        try {
            main { TimerCenter.startTimer(120_000) }
            shell("input keyevent KEYCODE_SLEEP")
            Thread.sleep(2500)
            shell("input keyevent KEYCODE_WAKEUP")
            await("animasi wajah di layar kunci") { IslandHub.state.value.current?.id == "sys:FACE" }
            screenshot("18-kunci-wajah", 700)
            screenshot("19-kunci-timer", 4000)
            shell("wm dismiss-keyguard")
            Thread.sleep(1500)
            shell("input text 1234")
            shell("input keyevent KEYCODE_ENTER")
            screenshot("20-terbuka", 700)
        } finally {
            shell("locksettings clear --old 1234")
            aksesibilitas(false)
            bersihkan()
        }
    }
}
