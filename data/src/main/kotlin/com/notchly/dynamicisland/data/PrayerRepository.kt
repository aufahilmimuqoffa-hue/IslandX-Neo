package com.notchly.dynamicisland.data

import android.content.Context
import com.notchly.dynamicisland.core.Method
import com.notchly.dynamicisland.core.Prayer
import com.notchly.dynamicisland.core.PrayerSettings
import java.time.ZoneId

data class City(val name: String, val lat: Double, val lon: Double, val zone: String)

val CITIES = listOf(
    City("Banda Aceh", 5.5483, 95.3238, "Asia/Jakarta"), City("Medan", 3.5952, 98.6722, "Asia/Jakarta"),
    City("Padang", -0.9471, 100.4172, "Asia/Jakarta"), City("Pekanbaru", 0.5071, 101.4478, "Asia/Jakarta"),
    City("Palembang", -2.9761, 104.7754, "Asia/Jakarta"), City("Jakarta", -6.1745, 106.8227, "Asia/Jakarta"),
    City("Bandung", -6.9175, 107.6191, "Asia/Jakarta"), City("Semarang", -6.9667, 110.4167, "Asia/Jakarta"),
    City("Yogyakarta", -7.7956, 110.3695, "Asia/Jakarta"), City("Surabaya", -7.2575, 112.7521, "Asia/Jakarta"),
    City("Pontianak", -0.0263, 109.3425, "Asia/Pontianak"), City("Banjarmasin", -3.3186, 114.5944, "Asia/Makassar"),
    City("Balikpapan", -1.2379, 116.8529, "Asia/Makassar"), City("Denpasar", -8.6705, 115.2126, "Asia/Makassar"),
    City("Mataram", -8.5833, 116.1167, "Asia/Makassar"), City("Makassar", -5.1477, 119.4327, "Asia/Makassar"),
    City("Manado", 1.4748, 124.8421, "Asia/Makassar"), City("Ambon", -3.6954, 128.1814, "Asia/Jayapura"),
    City("Jayapura", -2.5337, 140.7181, "Asia/Jayapura"),
)

/** Pengaturan salat. Lokasi hanya disimpan di perangkat. */
class PrayerRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("prayer", Context.MODE_PRIVATE)

    val place: String? get() = prefs.getString("place", null)

    fun settings(): PrayerSettings? {
        if (place == null) return null
        return PrayerSettings(
            latitude = prefs.getString("lat", "0")!!.toDouble(),
            longitude = prefs.getString("lon", "0")!!.toDouble(),
            zone = prefs.getString("zone", null)?.let(ZoneId::of) ?: ZoneId.systemDefault(),
            method = method,
            hanafi = hanafi,
            corrections = Prayer.entries.associateWith(::correction),
        )
    }

    fun setPlace(name: String, lat: Double, lon: Double, zone: String?) = prefs.edit()
        .putString("place", name).putString("lat", lat.toString()).putString("lon", lon.toString())
        .putString("zone", zone).apply()

    var method: Method
        get() = Method.entries.find { it.name == prefs.getString("method", null) } ?: Method.KEMENAG
        set(value) = prefs.edit().putString("method", value.name).apply()

    var hanafi: Boolean
        get() = prefs.getBoolean("hanafi", false)
        set(value) = prefs.edit().putBoolean("hanafi", value).apply()

    /** Menit pengingat sebelum masuk waktu; 0 berarti tanpa pengingat awal. */
    var lead: Int
        get() = prefs.getInt("lead", 10)
        set(value) = prefs.edit().putInt("lead", value).apply()

    var reminders: Set<Prayer>
        get() = prefs.getStringSet("reminders", emptySet())!!.mapNotNull { n -> Prayer.entries.find { it.name == n } }.toSet()
        set(value) = prefs.edit().putStringSet("reminders", value.map { it.name }.toSet()).apply()

    fun correction(p: Prayer) = prefs.getInt("fix_${p.name}", 0)
    fun setCorrection(p: Prayer, minutes: Int) = prefs.edit().putInt("fix_${p.name}", minutes).apply()
}

/** Daftar aplikasi yang pernah mengirim notifikasi (hanya nama paket). */
class SeenApps(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("seen", Context.MODE_PRIVATE)
    fun all(): Set<String> = prefs.getStringSet("apps", emptySet())!!.toSet()
    fun add(pkg: String) {
        val now = all()
        if (pkg !in now) prefs.edit().putStringSet("apps", now + pkg).apply()
    }
}
