# IslandX Neo

Dynamic Island minimalis untuk Android 8.0 ke atas. Package `com.notchly.dynamicisland`.

## Unduh APK
Buka halaman **Releases**, ambil `IslandX-Neo-1.6.0.apk`. Release dibuat otomatis hanya bila uji unit dan uji emulator lulus.

## Modul
| Modul | Isi |
|---|---|
| `core` | Kotlin murni: Activity Manager, pengaturan, penempatan kamera, jadwal salat, stopwatch |
| `data` | DataStore dan penyimpanan salat |
| `overlay` | Jendela mengambang, animasi Compose, tema, gestur |
| `service` | Foreground service, NotificationListener, media, sistem, timer, alarm |
| `app` | Onboarding dan tujuh halaman pengaturan |

## Build
Android Studio (JDK 17, SDK 35) atau `gradle :core:test :app:assembleRelease` dengan Gradle 8.9.

Tanda tangan tetap (disarankan sebelum dipakai jangka panjang): isi secret GitHub `NOTCHLY_KEYSTORE_BASE64`,
`NOTCHLY_KEYSTORE_PASSWORD`, `NOTCHLY_KEY_ALIAS`, `NOTCHLY_KEY_PASSWORD`. Tanpa itu dipakai kunci debug
dari cache CI, yang bisa berganti bila cache terhapus (APK lama harus dicopot dulu).

## Keterbatasan Android
- Jendela aplikasi biasa berada di bawah lapisan status bar dan tidak tampil di layar kunci.
  Layanan Aksesibilitas opsional ("Lapisan atas") mengatasi keduanya.
- Blur hanya di belakang kapsul tidak tersedia untuk jendela mengambang.
- Panggilan, alarm berbunyi, dan balas cepat mengikuti tombol pada notifikasi aplikasi sumber.
- Tangkapan layar dan rekam layar aplikasi lain tidak dapat dideteksi.
- Equalizer bawaan adalah animasi. "Ikuti ketukan musik" membaca suara keluaran (izin Rekam audio); sebagian perangkat menolaknya.
- "Dibaca" menandai pesan hanya bila aplikasi sumber menyediakan aksinya; selain itu notifikasinya dihapus.
- Aksesibilitas wajib aktif untuk memakai aplikasi.
- Kesehatan baterai hanya status kasar dari sistem (baik, panas, rusak), bukan persentase.

## Pengujian
Otomatis: uji unit `core`; uji emulator API 26 dan 34 (buka semua halaman, overlay muncul, timer dan
notifikasi masuk ke island, island berhenti total). Belum otomatis: perangkat OPPO, vivo, Xiaomi, Samsung,
realme asli, kontrol musik, panggilan, reboot, dan pengukuran memori atau baterai.
