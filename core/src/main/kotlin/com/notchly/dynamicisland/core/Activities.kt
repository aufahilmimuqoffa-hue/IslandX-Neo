package com.notchly.dynamicisland.core

/** Jenis aktivitas. Urutan deklarasi adalah prioritas bawaan (atas = paling penting). */
enum class Kind(val label: String) {
    CALL("Panggilan"),
    ALARM("Alarm berbunyi"),
    TIMER_DONE("Timer selesai"),
    PRAYER("Waktu salat"),
    NAVIGATION("Navigasi"),
    MEDIA("Pemutar media"),
    NOTIFICATION("Notifikasi"),
    TIMER("Timer"),
    STOPWATCH("Stopwatch"),
    UPCOMING_ALARM("Alarm berikutnya"),
    CHARGING("Pengisian daya"),
    SYSTEM("Informasi sistem");

    /** Tidak boleh disela oleh pemberitahuan sementara. */
    val urgent get() = this == CALL || this == ALARM || this == TIMER_DONE
}

data class IslandActivity(
    val id: String,
    val kind: Kind,
    val title: String,
    val text: String = "",
    /** Waktu monotonik (ms) kapan aktivitas hilang sendiri. */
    val expiresAt: Long? = null,
    /** Hitung mundur sampai waktu ini. */
    val countdownTo: Long? = null,
    /** Hitung naik sejak waktu ini. */
    val since: Long? = null,
    val progress: Float? = null,
    val count: Int = 1,
    /** Peringatan singkat yang boleh menyela aktivitas berjalan selama belum kedaluwarsa. */
    val peek: Boolean = false,
    /** Peristiwa sistem asalnya, untuk memilih animasi. */
    val event: Feature? = null,
)

data class IslandState(
    val current: IslandActivity? = null,
    /** Aktivitas lain yang sedang berjalan, urut prioritas. */
    val others: List<IslandActivity> = emptyList(),
    val total: Int = 0,
    val expanded: Boolean = false,
    val nextExpiry: Long? = null,
) {
    val second get() = others.firstOrNull()
}
