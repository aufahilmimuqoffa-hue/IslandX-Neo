package com.notchly.dynamicisland.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.location.LocationManagerCompat
import com.notchly.dynamicisland.core.*
import com.notchly.dynamicisland.data.CITIES
import com.notchly.dynamicisland.data.PrayerRepository
import com.notchly.dynamicisland.service.IslandService
import com.notchly.dynamicisland.service.PrayerScheduler
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private fun locate(context: Context, done: (Double, Double) -> Unit, failed: () -> Unit) {
    val manager = context.getSystemService(LocationManager::class.java)
    val provider = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
        .firstOrNull { it in manager.allProviders && manager.isProviderEnabled(it) } ?: return failed()
    try {
        LocationManagerCompat.getCurrentLocation(manager, provider, null as android.os.CancellationSignal?,
            androidx.core.content.ContextCompat.getMainExecutor(context)) { if (it == null) failed() else done(it.latitude, it.longitude) }
    } catch (_: SecurityException) {
        failed()
    }
}

@Composable
fun PrayerSection(enabled: Boolean, onEnable: (Boolean) -> Unit) = Section("Waktu salat") {
    val context = LocalContext.current
    val repo = remember { PrayerRepository(context) }
    var version by remember { mutableIntStateOf(0) }
    var manual by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun changed() {
        version++
        PrayerScheduler.schedule(context)
        if (IslandService.running.value) context.startService(
            Intent(context, IslandService::class.java).setAction(IslandService.ACTION_REFRESH),
        )
    }
    fun useGps() = locate(context, { lat, lon ->
        repo.setPlace("Lokasi perangkat", lat, lon, null)
        error = null
        changed()
    }) { error = "Lokasi tidak tersedia. Nyalakan lokasi atau pilih kota." }
    val ask = rememberLauncherForActivityResult(RequestPermission()) {
        if (it) useGps() else error = "Izin lokasi ditolak. Pilih kota saja."
    }

    Toggle("Tampilkan di island", enabled) { onEnable(it); changed() }
    key(version) {
        Text("Lokasi: ${repo.place ?: "belum dipilih"}")
        var menu by remember { mutableStateOf(false) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box {
                OutlinedButton({ menu = true }) { Text("Pilih kota") }
                DropdownMenu(menu, { menu = false }) {
                    CITIES.forEach { city ->
                        DropdownMenuItem({ Text(city.name) }, {
                            repo.setPlace(city.name, city.lat, city.lon, city.zone)
                            menu = false
                            changed()
                        })
                    }
                }
            }
            OutlinedButton({
                if (context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
                ) useGps() else ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }) { Text("Pakai lokasi") }
            TextButton({ manual = !manual }) { Text("Manual") }
        }
        error?.let { Note(it) }
        if (manual) {
            var lat by remember { mutableStateOf("") }
            var lon by remember { mutableStateOf("") }
            val decimal = KeyboardOptions(keyboardType = KeyboardType.Text)
            OutlinedTextField(lat, { lat = it }, label = { Text("Lintang, mis. -6.17") }, keyboardOptions = decimal)
            OutlinedTextField(lon, { lon = it }, label = { Text("Bujur, mis. 106.82") }, keyboardOptions = decimal)
            val a = lat.replace(',', '.').toDoubleOrNull()
            val o = lon.replace(',', '.').toDoubleOrNull()
            Button({
                repo.setPlace("Koordinat manual", a!!, o!!, null)
                manual = false
                changed()
            }, enabled = a != null && o != null && a in -90.0..90.0 && o in -180.0..180.0) { Text("Simpan") }
        }
        Text("Metode perhitungan")
        Chips(Method.entries, repo.method, { it.label }) { repo.method = it; changed() }
        Toggle("Ashar mazhab Hanafi", repo.hanafi) { repo.hanafi = it; changed() }
        repo.settings()?.let { s ->
            val format = DateTimeFormatter.ofPattern("HH:mm")
            val next = PrayerTimes.next(Instant.now(), s)
            next?.let {
                val left = it.at.toEpochMilli() - System.currentTimeMillis()
                Text("Berikutnya: ${it.prayer.label}, ${left / 3_600_000} jam ${left / 60_000 % 60} menit lagi",
                    color = MaterialTheme.colorScheme.primary)
            }
            PrayerTimes.day(LocalDate.now(s.zone), s).forEach { p ->
                Toggle("${p.prayer.label}  ${format.format(p.at.atZone(s.zone))}", p.prayer in repo.reminders, "Pengingat") { on ->
                    repo.reminders = if (on) repo.reminders + p.prayer else repo.reminders - p.prayer
                    changed()
                }
                Range("Koreksi ${p.prayer.label}", repo.correction(p.prayer), -10..10, " mnt") {
                    repo.setCorrection(p.prayer, it)
                    changed()
                }
            }
            Range("Ingatkan lebih awal", repo.lead, 0..30, " mnt") { repo.lead = it; changed() }
            Note("Dihitung di perangkat tanpa internet. Cocokkan dengan jadwal masjid setempat.")
        }
    }
}
