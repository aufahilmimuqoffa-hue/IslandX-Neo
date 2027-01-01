package com.notchly.dynamicisland.overlay

import android.graphics.Bitmap
import com.notchly.dynamicisland.core.ActivityManager
import com.notchly.dynamicisland.core.IslandActivity
import com.notchly.dynamicisland.core.IslandState
import com.notchly.dynamicisland.core.Kind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class IslandAction(val label: String, val icon: Int? = null, val run: () -> Unit)

data class MediaInfo(
    val playing: Boolean,
    val duration: Long,
    val position: Long,
    /** SystemClock.elapsedRealtime saat [position] dicatat. */
    val updatedAt: Long,
    val speed: Float,
    val playPause: () -> Unit,
    val seekTo: (Long) -> Unit,
)

/** Objek Android milik satu aktivitas. Hanya disimpan di memori. */
data class Details(
    val icon: Int = R.drawable.ic_bell,
    val image: Bitmap? = null,
    val picture: Bitmap? = null,
    val appName: String = "",
    val packageName: String? = null,
    val open: (() -> Unit)? = null,
    val dismiss: (() -> Unit)? = null,
    val actions: List<IslandAction> = emptyList(),
    /** Hanya ada bila aplikasi sumber menyediakan RemoteInput. */
    val reply: ((String) -> Unit)? = null,
    val media: MediaInfo? = null,
    /** Warna khusus, misalnya indikator baterai. */
    val tint: Long? = null,
)

/** Satu pusat aktivitas untuk semua sumber. Dipanggil dari main thread. */
object IslandHub {
    private val _state = MutableStateFlow(IslandState())
    val state = _state.asStateFlow()
    val manager = ActivityManager { _state.value = it }
    private val details = HashMap<String, Details>()

    /** Bertambah setiap ada perubahan detail agar UI digambar ulang. */
    val revision = MutableStateFlow(0)
    val replying = MutableStateFlow(false)
    val foregroundApp = MutableStateFlow<String?>(null)
    val locked = MutableStateFlow(false)

    /** Yang digeser pergi oleh pengguna tidak muncul lagi sampai isinya berganti. */
    private val dismissed = HashMap<String, String>()

    private fun signature(a: IslandActivity) =
        if (a.kind == Kind.MEDIA) a.title + a.id else "${a.title}\n${a.text}\n${a.count}"

    fun dismiss(id: String) {
        // Peristiwa sistem selalu kejadian baru, jadi tidak perlu diingat.
        if (!id.startsWith("sys:")) manager.get(id)?.let { dismissed[id] = signature(it) }
        details.remove(id)?.let { recent[id] = it }
        manager.remove(id)
    }

    fun post(activity: IslandActivity, extra: Details) {
        if (dismissed[activity.id] == signature(activity)) return
        dismissed.remove(activity.id)
        details[activity.id] = extra
        manager.post(activity)
        revision.value++
    }

    /** Ikon untuk aktivitas pratinjau di aplikasi; tidak pernah masuk ke island. */
    private val samples = mapOf(
        "preview" to Details(icon = R.drawable.ic_note, media = MediaInfo(true, 200_000, 60_000, 0, 0f, {}, {})),
        "preview2" to Details(icon = R.drawable.ic_timer),
        "preview3" to Details(icon = R.drawable.ic_nav),
        "previewVolume" to Details(icon = R.drawable.ic_volume),
    )

    /** Detail aktivitas yang baru dihapus, agar animasi keluarnya tidak kehilangan ikon. */
    private val recent = object : LinkedHashMap<String, Details>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Details>?) = size > 6
    }

    /** Benar selama jendela island harus selebar layar agar animasi tidak mengubah ukurannya. */
    val stage = MutableStateFlow(false)

    fun details(id: String) = details[id] ?: samples[id] ?: recent[id] ?: Details()

    fun remove(id: String) {
        dismissed.remove(id)
        details.remove(id)?.let { recent[id] = it }
        manager.remove(id)
    }

    fun removeWhere(prefix: String) =
        details.keys.filter { it == prefix || it.startsWith("$prefix:") }.forEach(::remove)

    fun prune() = details.keys.retainAll { manager.get(it) != null }

    fun clear() {
        manager.clear()
        details.clear()
        dismissed.clear()
        replying.value = false
    }
}
