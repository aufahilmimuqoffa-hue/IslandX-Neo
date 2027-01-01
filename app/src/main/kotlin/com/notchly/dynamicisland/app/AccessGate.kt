package com.notchly.dynamicisland.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private fun accessEnabled(context: Context) =
    Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        .orEmpty().contains("${context.packageName}/")

/** Status layanan aksesibilitas IslandX Neo, diperiksa berkala agar layar berganti sendiri. */
@Composable
fun rememberAccess(): Boolean {
    val context = LocalContext.current
    val enabled by produceState(accessEnabled(context)) {
        while (true) {
            delay(700)
            value = accessEnabled(context)
        }
    }
    return enabled
}

/** Layar pertama: aplikasi baru bisa dipakai setelah Aksesibilitas aktif. */
@Composable
fun AccessGate() {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Aktifkan Aksesibilitas", Modifier.testTag("gate"), fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Section("Kenapa wajib?") {
            Note(
                "Agar island tampil di atas status bar dan di layar kunci. Isi layar dan ketikan tidak dibaca, " +
                    "dan tidak ada data yang dikirim ke mana pun.",
            )
        }
        Section("Caranya") {
            Note("1. Tekan tombol di bawah.\n2. Buka Aplikasi terpasang atau Layanan yang diunduh.\n" +
                "3. Pilih IslandX Neo, lalu nyalakan. Layar ini akan berganti sendiri.")
            Button({ context.open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }, Modifier.fillMaxWidth()) {
                Text("Buka pengaturan Aksesibilitas")
            }
        }
        if (Build.VERSION.SDK_INT >= 33) Section("Tombolnya abu-abu atau \"Setelan terbatas\"?") {
            Note(
                "Android membatasi APK dari luar Play Store. Coba nyalakan sekali, buka Info aplikasi, " +
                    "tekan titik tiga di kanan atas, pilih Izinkan setelan terbatas, lalu ulangi.",
            )
            OutlinedButton({
                context.open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
            }) { Text("Info aplikasi") }
        }
        Note("Sebagian aplikasi bank menolak berjalan selama ada layanan aksesibilitas pihak ketiga. " +
            "Bila terjadi, matikan sementara di pengaturan yang sama.")
    }
}
