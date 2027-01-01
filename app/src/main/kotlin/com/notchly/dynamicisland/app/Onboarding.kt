package com.notchly.dynamicisland.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notchly.dynamicisland.core.ThemeId
import com.notchly.dynamicisland.data.SettingsRepository
import com.notchly.dynamicisland.service.IslandController

private val TITLES = listOf(
    "Selamat datang di IslandX Neo", "Cara kerjanya", "Izin tampil di atas aplikasi", "Akses notifikasi",
    "Posisi kamera", "Pilih tema", "Aktifkan IslandX Neo",
)

@Composable
fun Onboarding() {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val config by SettingsRepository.config.collectAsState()
    val context = LocalContext.current
    BackHandler(step > 0) { step-- }

    Column(Modifier.safeDrawingPadding().padding(20.dp).fillMaxSize()) {
        LinearProgressIndicator({ (step + 1f) / TITLES.size }, Modifier.fillMaxWidth())
        AnimatedContent(step, Modifier.weight(1f), label = "step") { current ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Langkah ${current + 1} dari ${TITLES.size}", color = MaterialTheme.colorScheme.primary)
                Text(TITLES[current], fontSize = 28.sp, lineHeight = 34.sp)
                when (current) {
                    0 -> {
                        Image(painterResource(com.notchly.dynamicisland.app.R.drawable.ic_art), "Logo IslandX Neo",
                            Modifier.size(220.dp).align(Alignment.CenterHorizontally))
                        Text("Kapsul di sekitar kamera depan untuk notifikasi, musik, panggilan, timer, dan status ponsel.")
                    }
                    1 -> {
                        IslandPreview(config)
                        Text("Ketuk untuk memperbesar, geser ke samping untuk berganti aktivitas, geser ke atas untuk mengecilkan.")
                        Text("Aktivitas kedua tampil sebagai lingkaran kecil, sehingga tidak ada yang hilang.")
                        Note("IslandX Neo hanya menampilkan data dari ponsel Anda dan bekerja tanpa server.")
                    }
                    2 -> OverlayPermission()
                    3 -> NotificationAccessPermission()
                    4 -> {
                        Note("Posisi kamera dideteksi otomatis. Ubah bila kapsul tidak pas.")
                        CameraSettings()
                    }
                    5 -> ThemePicker()
                    else -> {
                        IslandPreview(config)
                        ExtraPermissions()
                        BatteryPermission()
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            TextButton({ step-- }, enabled = step > 0) { Text("Kembali") }
            Button(
                {
                    if (step < TITLES.lastIndex) step++ else {
                        IslandController.start(context)
                        setConfig { it.copy(onboarded = true) }
                    }
                },
                Modifier.testTag("next"),
            ) { Text(if (step == TITLES.lastIndex) "Aktifkan" else "Lanjut") }
        }
    }
}
