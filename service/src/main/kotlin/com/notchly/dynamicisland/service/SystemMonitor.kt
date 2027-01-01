package com.notchly.dynamicisland.service

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.notchly.dynamicisland.core.*
import com.notchly.dynamicisland.data.SettingsRepository
import com.notchly.dynamicisland.overlay.Details
import com.notchly.dynamicisland.overlay.IslandHub
import com.notchly.dynamicisland.overlay.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Baterai, volume, kecerahan, audio, jaringan, mode, dan alarm berikutnya. Berbasis event, tanpa polling. */
class SystemMonitor(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private var startedAt = 0L
    private var lowLevel = 0
    private var wasCharging: Boolean? = null
    private var transport: Int? = null
    private var brightness = -1

    /** Callback awal dari sistem menggambarkan keadaan lama, bukan perubahan. */
    private val settled get() = SystemClock.elapsedRealtime() - startedAt > 1500

    private fun alert(feature: Feature, title: String, text: String, icon: Int, progress: Float? = null) {
        val config = SettingsRepository.config.value
        if (!settled || !config.on(feature)) return
        IslandHub.post(
            IslandActivity(
                "sys:${feature.name}", Kind.SYSTEM, title, text,
                expiresAt = SystemClock.elapsedRealtime() + config.eventStyle(feature).millis,
                progress = progress, peek = true, event = feature,
            ),
            Details(icon),
        )
    }

    private var wasFull = false
    private var dnd = -1
    private var hotspot: Boolean? = null
    private var rotation = -1
    private var torch = false

    private fun state(on: Boolean) = if (on) "Aktif" else "Nonaktif"

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (enabled == torch) return
            torch = enabled
            alert(Feature.FLASHLIGHT, "Senter", state(enabled), R.drawable.ic_torch)
        }
    }

    private fun secure() = context.getSystemService(KeyguardManager::class.java).isDeviceSecure

    /**
     * Layar menyala saat terkunci memulai animasi wajah, terbuka mengakhirinya. Android tidak memberi tahu
     * aplikasi kapan wajah dipindai, jadi ini mengikuti keadaan layar kunci.
     */
    private fun screen(action: String?) {
        updateLock()
        val config = SettingsRepository.config.value
        when (action) {
            Intent.ACTION_SCREEN_OFF -> IslandHub.remove("sys:${Feature.FACE.name}")
            Intent.ACTION_SCREEN_ON -> if (IslandHub.locked.value && secure()) {
                alert(Feature.FACE, "Memindai wajah", "", R.drawable.ic_face, 0f)
            }
            Intent.ACTION_USER_PRESENT -> if (config.on(Feature.FACE) && secure()) {
                alert(Feature.FACE, "Terbuka", "", R.drawable.ic_face, 1f)
            } else alert(Feature.UNLOCK, "Terbuka", "", R.drawable.ic_unlock)
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_BATTERY_CHANGED -> battery(intent)
                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> alert(
                    Feature.POWER_SAVER, "Penghemat baterai", state(power.isPowerSaveMode), R.drawable.ic_bolt,
                )
                NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED -> {
                    val now = context.getSystemService(NotificationManager::class.java).currentInterruptionFilter
                    if (now != dnd) {
                        dnd = now
                        alert(Feature.DND, "Jangan ganggu",
                            state(now != NotificationManager.INTERRUPTION_FILTER_ALL), R.drawable.ic_moon)
                    }
                }
                HOTSPOT -> {
                    // 13 = aktif, 11 = nonaktif; keadaan peralihan diabaikan.
                    val code = intent.getIntExtra("wifi_state", -1)
                    if (code == 13 || code == 11) {
                        val on = code == 13
                        if (hotspot != null && hotspot != on) alert(Feature.HOTSPOT, "Hotspot", state(on), R.drawable.ic_hotspot)
                        hotspot = on
                    }
                }
                BluetoothAdapter.ACTION_STATE_CHANGED -> when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)) {
                    BluetoothAdapter.STATE_ON -> alert(Feature.BLUETOOTH_POWER, "Bluetooth", "Aktif", R.drawable.ic_bluetooth)
                    BluetoothAdapter.STATE_OFF -> alert(Feature.BLUETOOTH_POWER, "Bluetooth", "Nonaktif", R.drawable.ic_bluetooth)
                }
                LocationManager.MODE_CHANGED_ACTION -> if (Build.VERSION.SDK_INT >= 28) alert(
                    Feature.LOCATION, "Lokasi",
                    state(context.getSystemService(LocationManager::class.java).isLocationEnabled), R.drawable.ic_location,
                )
                NFC -> when (intent.getIntExtra("android.nfc.extra.ADAPTER_STATE", -1)) {
                    3 -> alert(Feature.NFC, "NFC", "Aktif", R.drawable.ic_nfc)
                    1 -> alert(Feature.NFC, "NFC", "Nonaktif", R.drawable.ic_nfc)
                }
                AudioManager.RINGER_MODE_CHANGED_ACTION -> if (!isInitialStickyBroadcast) when (audio.ringerMode) {
                    AudioManager.RINGER_MODE_SILENT -> alert(Feature.RINGER, "Mode senyap", "Aktif", R.drawable.ic_mute)
                    AudioManager.RINGER_MODE_VIBRATE -> alert(Feature.RINGER, "Mode getar", "Aktif", R.drawable.ic_mute)
                    else -> alert(Feature.RINGER, "Mode dering", "Aktif", R.drawable.ic_bell)
                }
                VOLUME_CHANGED -> volume(intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1))
                Intent.ACTION_AIRPLANE_MODE_CHANGED -> alert(
                    Feature.AIRPLANE, "Mode pesawat",
                    if (intent.getBooleanExtra("state", false)) "Aktif" else "Nonaktif", R.drawable.ic_plane,
                )
                AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED -> nextAlarm()
                Intent.ACTION_SCREEN_ON, Intent.ACTION_SCREEN_OFF, Intent.ACTION_USER_PRESENT -> screen(intent.action)
            }
        }
    }

    private fun updateLock() {
        IslandHub.locked.value = context.getSystemService(KeyguardManager::class.java).isKeyguardLocked
    }

    private val power get() = context.getSystemService(PowerManager::class.java)

    private fun battery(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return
        val percent = level * 100 / scale
        val config = SettingsRepository.config.value
        val charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val changed = wasCharging != charging
        val first = wasCharging == null
        wasCharging = charging
        val full = charging && intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1) == BatteryManager.BATTERY_STATUS_FULL
        if (full && !wasFull && !changed) alert(Feature.CHARGE_FULL, "Baterai penuh", "$percent%", R.drawable.ic_bolt, 1f)
        wasFull = full
        if (changed && !charging && !first) {
            alert(Feature.UNPLUG, "Daya dicabut", "$percent%", R.drawable.ic_bolt, percent / 100f)
        }
        val color = when {
            percent <= 10 -> config.batteryCritical
            percent <= 20 -> config.batteryLow
            else -> config.batteryNormal
        }
        val manager = context.getSystemService(BatteryManager::class.java)
        val health = when (intent.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Kesehatan baik"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Baterai terlalu panas"
            BatteryManager.BATTERY_HEALTH_COLD -> "Baterai terlalu dingin"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Baterai rusak"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Tegangan berlebih"
            else -> null
        }
        if (charging) {
            lowLevel = 0
            IslandHub.remove("lowbattery")
            if (!config.on(Feature.BATTERY)) return IslandHub.remove("battery")
            val left = if (Build.VERSION.SDK_INT >= 28) manager.computeChargeTimeRemaining() else -1
            val info = listOfNotNull(
                "$percent%", if (!full && left > 0) "penuh ${left / 60_000} mnt lagi" else null, health,
            ).joinToString(" · ")
            // Muncul saat dicolok; sesudah itu tetap sebagai aktivitas berprioritas rendah.
            if (changed && settled) alert(Feature.BATTERY, if (full) "Baterai penuh" else "Mengisi daya", "$percent%",
                R.drawable.ic_bolt, percent / 100f)
            IslandHub.post(
                IslandActivity("battery", Kind.CHARGING, if (full) "Penuh" else "Mengisi", info, progress = percent / 100f),
                Details(R.drawable.ic_bolt, tint = color),
            )
        } else {
            IslandHub.remove("battery")
            val step = if (percent <= 10) 2 else if (percent <= 20) 1 else 0
            if (step > lowLevel && config.on(Feature.LOW_BATTERY)) {
                val remaining = if (Build.VERSION.SDK_INT >= 31) {
                    power.batteryDischargePrediction?.let { " · sisa ${it.toMinutes()} mnt" }
                } else null
                IslandHub.post(
                    IslandActivity(
                        "lowbattery", Kind.SYSTEM, if (step == 2) "Baterai kritis" else "Baterai lemah",
                        "$percent%${remaining.orEmpty()}",
                        expiresAt = SystemClock.elapsedRealtime() + config.eventStyle(Feature.LOW_BATTERY).millis,
                        progress = percent / 100f, peek = true, event = Feature.LOW_BATTERY,
                    ),
                    Details(R.drawable.ic_bolt, tint = color),
                )
            }
            lowLevel = step
        }
    }

    /** Tingkat terakhir tiap aliran suara, agar perubahan yang sama tidak diumumkan dua kali. */
    private val levels = HashMap<Int, Int>()
    private val streams = mapOf(
        AudioManager.STREAM_MUSIC to "Volume media", AudioManager.STREAM_RING to "Volume dering",
        AudioManager.STREAM_NOTIFICATION to "Volume notifikasi", AudioManager.STREAM_ALARM to "Volume alarm",
        AudioManager.STREAM_VOICE_CALL to "Volume panggilan",
    )

    private fun volume(stream: Int) {
        val name = streams[stream] ?: return
        val value = audio.getStreamVolume(stream)
        if (levels.put(stream, value) == value) return
        val level = value.toFloat() / audio.getStreamMaxVolume(stream).coerceAtLeast(1)
        alert(Feature.VOLUME, name, "${(level * 100).toInt()}%", R.drawable.ic_volume, level)
    }

    /**
     * Cadangan untuk siaran volume, yang tidak diteruskan di semua versi Android: sistem menyimpan
     * tingkat suara ke pengaturan, jadi perubahan di sana memeriksa ulang semua aliran.
     */
    private val volumeObserver = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) = streams.keys.forEach(::volume)
    }

    private val brightnessObserver = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) {
            val value = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, -1)
            val manual = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == 0
            if (value == brightness || value < 0) return
            brightness = value
            // Perubahan otomatis oleh sensor cahaya tidak ditampilkan.
            if (manual) alert(Feature.BRIGHTNESS, "Kecerahan", "${(value * 100 / 255).coerceAtMost(100)}%",
                R.drawable.ic_sun, (value / 255f).coerceAtMost(1f))
        }
    }

    private val devices = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = announce(added, "Tersambung")
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = announce(removed, "Terputus")

        private fun announce(list: Array<out AudioDeviceInfo>, status: String) {
            val sinks = list.filter { it.isSink }
            sinks.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }?.let {
                alert(Feature.BLUETOOTH, it.productName.toString(), status, R.drawable.ic_bluetooth)
            }
            if (sinks.any { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
            ) alert(Feature.HEADPHONES, "Headphone", status, R.drawable.ic_headphones)
        }
    }

    private val network = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            val now = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkCapabilities.TRANSPORT_WIFI
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkCapabilities.TRANSPORT_CELLULAR
                else -> return
            }
            main.post { changeNetwork(now) }
        }

        override fun onLost(network: Network) {
            main.post { changeNetwork(null) }
        }
    }

    private fun changeNetwork(now: Int?) {
        val before = transport
        if (before == now) return
        transport = now
        if (before == NetworkCapabilities.TRANSPORT_WIFI) alert(Feature.WIFI, "Wi-Fi", "Terputus", R.drawable.ic_wifi)
        if (now == NetworkCapabilities.TRANSPORT_WIFI) alert(Feature.WIFI, "Wi-Fi", "Tersambung", R.drawable.ic_wifi)
        if (now == NetworkCapabilities.TRANSPORT_CELLULAR) alert(Feature.MOBILE_DATA, "Data seluler", "Aktif", R.drawable.ic_data)
    }

    /** Alarm dari aplikasi jam apa pun, ditampilkan satu jam sebelum berbunyi. */
    private fun nextAlarm() {
        main.removeCallbacks(showAlarm)
        IslandHub.remove("alarm:next")
        val info = context.getSystemService(AlarmManager::class.java).nextAlarmClock ?: return
        val wait = info.triggerTime - System.currentTimeMillis() - 3_600_000
        if (wait > 0) main.postDelayed(showAlarm, wait) else showAlarm.run()
    }

    private val showAlarm = Runnable {
        if (!SettingsRepository.config.value.on(Feature.ALARMS)) return@Runnable
        val info = context.getSystemService(AlarmManager::class.java).nextAlarmClock ?: return@Runnable
        val left = info.triggerTime - System.currentTimeMillis()
        if (left <= 0 || left > 3_600_000 + 1000) return@Runnable
        val at = SystemClock.elapsedRealtime() + left
        val time = DateTimeFormatter.ofPattern("HH:mm")
            .format(Instant.ofEpochMilli(info.triggerTime).atZone(ZoneId.systemDefault()))
        IslandHub.post(
            IslandActivity("alarm:next", Kind.UPCOMING_ALARM, "Alarm $time", countdownTo = at, expiresAt = at),
            Details(R.drawable.ic_alarm),
        )
    }

    private val rotationObserver = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) {
            val now = Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0)
            if (now == rotation) return
            rotation = now
            alert(Feature.ROTATION, "Rotasi otomatis", state(now == 1), R.drawable.ic_rotate)
        }
    }

    fun start() {
        startedAt = SystemClock.elapsedRealtime()
        brightness = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, -1)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(VOLUME_CHANGED)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
            addAction(HOTSPOT)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(LocationManager.MODE_CHANGED_ACTION)
            addAction(NFC)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        context.contentResolver.registerContentObserver(
            Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS), false, brightnessObserver,
        )
        dnd = context.getSystemService(NotificationManager::class.java).currentInterruptionFilter
        rotation = Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0)
        context.contentResolver.registerContentObserver(
            Settings.System.getUriFor(Settings.System.ACCELEROMETER_ROTATION), false, rotationObserver,
        )
        runCatching { context.getSystemService(CameraManager::class.java).registerTorchCallback(torchCallback, main) }
        streams.keys.forEach { levels[it] = audio.getStreamVolume(it) }
        context.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, volumeObserver)
        audio.registerAudioDeviceCallback(devices, main)
        runCatching { connectivity.registerDefaultNetworkCallback(network) }
        nextAlarm()
        updateLock()
    }

    fun stop() {
        runCatching { context.unregisterReceiver(receiver) }
        context.contentResolver.unregisterContentObserver(brightnessObserver)
        context.contentResolver.unregisterContentObserver(rotationObserver)
        runCatching { context.getSystemService(CameraManager::class.java).unregisterTorchCallback(torchCallback) }
        context.contentResolver.unregisterContentObserver(volumeObserver)
        audio.unregisterAudioDeviceCallback(devices)
        runCatching { connectivity.unregisterNetworkCallback(network) }
        main.removeCallbacksAndMessages(null)
    }

    private companion object {
        const val VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        const val HOTSPOT = "android.net.wifi.WIFI_AP_STATE_CHANGED"
        const val NFC = "android.nfc.action.ADAPTER_STATE_CHANGED"
    }
}
