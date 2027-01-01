package com.notchly.dynamicisland.app

import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.notchly.dynamicisland.overlay.R

@Composable
fun TileSection() {
    val context = LocalContext.current
    Section("Tombol Pengaturan Cepat") {
        Note("Tekan tombol IslandX Neo di Pengaturan Cepat untuk langsung membuka aplikasi.")
        if (Build.VERSION.SDK_INT >= 33) OutlinedButton({
            context.getSystemService(StatusBarManager::class.java).requestAddTileService(
                ComponentName(context, OpenTile::class.java), "IslandX Neo",
                Icon.createWithResource(context, R.drawable.ic_notchly), context.mainExecutor,
            ) {}
        }) { Text("Tambahkan tombol") }
        else Note("Cara menambahkan: tarik bar notifikasi dua kali, tekan ikon pensil atau Edit, " +
            "lalu seret IslandX Neo ke daftar tombol.")
    }
}
