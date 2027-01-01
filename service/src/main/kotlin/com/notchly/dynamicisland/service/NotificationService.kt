package com.notchly.dynamicisland.service

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.graphics.drawable.toBitmap
import com.notchly.dynamicisland.core.*
import com.notchly.dynamicisland.data.SeenApps
import com.notchly.dynamicisland.data.SettingsRepository
import com.notchly.dynamicisland.overlay.*
import com.notchly.dynamicisland.overlay.R
import kotlinx.coroutines.flow.MutableStateFlow

/** Notifikasi, panggilan, alarm berbunyi, dan sesi media. Data hanya disimpan di memori. */
class NotificationService : NotificationListenerService() {
    private val controllers = LinkedHashMap<MediaController, MediaController.Callback>()
    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { watch(it.orEmpty()) }
    private var lastMedia: MediaController? = null
    private val callStarts = HashMap<String, Long>()

    override fun onListenerConnected() {
        SettingsRepository.init(this)
        instance = this
        connected.value = true
        val manager = getSystemService(MediaSessionManager::class.java)
        val component = ComponentName(this, NotificationService::class.java)
        runCatching {
            manager.addOnActiveSessionsChangedListener(sessionsChanged, component)
            watch(manager.getActiveSessions(component))
        }
        replay()
    }

    override fun onListenerDisconnected() {
        connected.value = false
        instance = null
        getSystemService(MediaSessionManager::class.java).removeOnActiveSessionsChangedListener(sessionsChanged)
        watch(emptyList())
        listOf("notif", "call", "alarm", "nav").forEach(IslandHub::removeWhere)
    }

    /** Memunculkan kembali hal yang masih berlangsung saat island baru dinyalakan. */
    fun replay() {
        runCatching { activeNotifications }.getOrNull()?.filter { it.isOngoing }?.forEach(::onNotificationPosted)
        publishMedia()
    }

    private val active get() = SettingsRepository.config.value.enabled

    private fun watch(list: List<MediaController>) {
        controllers.forEach { (c, callback) -> c.unregisterCallback(callback) }
        controllers.clear()
        list.forEach { c ->
            val callback = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = publishMedia()
                override fun onMetadataChanged(metadata: MediaMetadata?) = publishMedia()
                override fun onSessionDestroyed() = publishMedia()
            }
            c.registerCallback(callback)
            controllers[c] = callback
        }
        publishMedia()
    }

    private fun publishMedia() {
        val config = SettingsRepository.config.value
        if (!active || !config.on(Feature.MUSIC)) return IslandHub.remove("media")
        val allowed = controllers.keys.filter { config.appAllowed(it.packageName) }
        val playing = allowed.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
        val c = playing ?: lastMedia?.takeIf { it in allowed } ?: return IslandHub.remove("media")
        val state = c.playbackState
        if (state == null || state.state == PlaybackState.STATE_STOPPED || state.state == PlaybackState.STATE_NONE) {
            return IslandHub.remove("media")
        }
        lastMedia = c
        val data = c.metadata
        val title = data?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: appName(c.packageName)
        val artist = data?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
        val art: Bitmap? = data?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: data?.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: appIcon(c.packageName)
        val controls = c.transportControls
        val isPlaying = playing != null
        val toggle = { if (isPlaying) controls.pause() else controls.play() }
        val session = c.sessionActivity
        IslandHub.post(
            // Media yang dijeda tetap tampil satu menit.
            IslandActivity("media", Kind.MEDIA, title, artist,
                expiresAt = if (isPlaying) null else SystemClock.elapsedRealtime() + 60_000),
            Details(
                icon = R.drawable.ic_note, image = art, appName = appName(c.packageName), packageName = c.packageName,
                open = { if (session != null) send(session) else launch(c.packageName) },
                actions = listOf(
                    IslandAction("Sebelumnya", R.drawable.ic_prev) { controls.skipToPrevious() },
                    IslandAction("Putar atau jeda", if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play) { toggle() },
                    IslandAction("Berikutnya", R.drawable.ic_next) { controls.skipToNext() },
                ),
                media = MediaInfo(
                    isPlaying, data?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0, state.position,
                    state.lastPositionUpdateTime, state.playbackSpeed, { toggle() }, { controls.seekTo(it) },
                ),
            ),
        )
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!active || sbn.packageName == packageName) return
        val config = SettingsRepository.config.value
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.category == Notification.CATEGORY_TRANSPORT || n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return
        SeenApps(this).add(sbn.packageName)

        val app = appName(sbn.packageName)
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: app
        val body = (n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: n.extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        val now = SystemClock.elapsedRealtime()
        val since = if (n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)) {
            now - (System.currentTimeMillis() - n.`when`)
        } else null
        val actions = n.actions.orEmpty().filter { it.remoteInputs == null }.map { a ->
            IslandAction(a.title.toString()) { send(a.actionIntent) }
        }
        val details = Details(
            image = large(n) ?: appIcon(sbn.packageName), appName = app, packageName = sbn.packageName,
            open = { n.contentIntent?.let(::send) ?: launch(sbn.packageName) },
            actions = actions,
        )

        when {
            // Panggilan dan alarm tidak ikut daftar blokir agar tidak terlewat.
            n.category == Notification.CATEGORY_CALL -> {
                if (!config.on(Feature.CALLS)) return
                // Dering tidak punya aksi durasi; panggilan tersambung memakai penghitung waktu.
                val ringing = since == null && n.fullScreenIntent != null
                val start = if (ringing) null else since ?: callStarts.getOrPut(sbn.key) { now }
                IslandHub.post(
                    IslandActivity("call:${sbn.key}", Kind.CALL, title, body, since = start),
                    details.copy(icon = R.drawable.ic_phone),
                )
            }
            n.category == Notification.CATEGORY_ALARM && (sbn.isOngoing || n.fullScreenIntent != null) -> {
                if (!config.on(Feature.ALARMS)) return
                IslandHub.post(
                    IslandActivity("alarm:${sbn.key}", Kind.ALARM, title, body),
                    details.copy(icon = R.drawable.ic_alarm, image = null),
                )
            }
            n.category == Notification.CATEGORY_NAVIGATION -> {
                if (!config.on(Feature.NAVIGATION)) return
                IslandHub.post(
                    IslandActivity("nav:${sbn.key}", Kind.NAVIGATION, title, body),
                    details.copy(icon = R.drawable.ic_nav),
                )
            }
            else -> {
                if (sbn.isOngoing || !config.on(Feature.NOTIFICATIONS) || !config.appAllowed(sbn.packageName)) return
                if (config.notificationFilter == NotificationFilter.IMPORTANT && !important(sbn)) return
                // Notifikasi dari aplikasi yang sama digabung menjadi satu entri.
                val id = "notif:${sbn.packageName}"
                val count = runCatching { activeNotifications }.getOrNull()?.count {
                    it.packageName == sbn.packageName && !it.isOngoing &&
                        it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0
                } ?: 1
                // Antrean: tiap aplikasi mendapat giliran setelah yang sebelumnya selesai.
                val queued = IslandHub.manager.ofKind(Kind.NOTIFICATION).filter { it.id != id }
                    .mapNotNull { it.expiresAt }.maxOrNull() ?: now
                val expires = maxOf(now, queued.coerceAtMost(now + 30_000)) + config.notificationSeconds * 1000L
                // Banyak aplikasi pesan menaruh Balas dan Tandai dibaca di perluasan jam tangan.
                val every = n.actions.orEmpty().toList() + Notification.WearableExtender(n).actions
                val reply = every.firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }
                val message = n.category == Notification.CATEGORY_MESSAGE || reply != null
                val read = every.firstOrNull { it.remoteInputs == null && isMarkRead(it) }
                val remove = {
                    runCatching { cancelNotification(sbn.key) }
                    IslandHub.remove(id)
                }
                val buttons = if (!message) actions.take(2) + IslandAction("Hapus") { remove() }
                else listOfNotNull(
                    // Tanpa balas langsung dari aplikasinya, tombol Balas membuka obrolannya.
                    if (reply == null) IslandAction("Balas") { details.open?.invoke() } else null,
                    IslandAction("Dibaca") {
                        read?.actionIntent?.let(::send)
                        remove()
                    },
                )
                IslandHub.post(
                    IslandActivity(id, Kind.NOTIFICATION, title,
                        if (config.hidePreview) "Pesan baru" else body,
                        expiresAt = expires, count = count.coerceAtLeast(1), peek = true),
                    details.copy(
                        picture = if (config.hidePreview) null else picture(n),
                        reply = reply?.let { a -> { text -> reply(a, text) } },
                        dismiss = { runCatching { cancelNotification(sbn.key) } },
                        actions = buttons,
                    ),
                )
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        callStarts.remove(sbn.key)
        IslandHub.remove("call:${sbn.key}")
        IslandHub.remove("alarm:${sbn.key}")
        IslandHub.remove("nav:${sbn.key}")
        val id = "notif:${sbn.packageName}"
        val left = runCatching { activeNotifications }.getOrNull()
            ?.any { it.packageName == sbn.packageName && !it.isOngoing }
        if (left == false) IslandHub.remove(id)
    }

    private fun isMarkRead(action: Notification.Action): Boolean {
        if (Build.VERSION.SDK_INT >= 28 && action.semanticAction == Notification.Action.SEMANTIC_ACTION_MARK_AS_READ) return true
        val title = action.title?.toString()?.lowercase().orEmpty()
        return "dibaca" in title || "read" in title
    }

    private fun important(sbn: StatusBarNotification): Boolean {
        val ranking = Ranking()
        if (!currentRanking.getRanking(sbn.key, ranking)) return true
        return ranking.importance >= android.app.NotificationManager.IMPORTANCE_HIGH
    }

    private fun reply(action: Notification.Action, text: String) {
        val inputs: Array<RemoteInput> = action.remoteInputs ?: return
        val intent = Intent()
        val results = Bundle().apply { inputs.forEach { putCharSequence(it.resultKey, text) } }
        RemoteInput.addResultsToIntent(inputs, intent, results)
        runCatching { action.actionIntent.send(this, 0, intent) }
    }

    /** Android 14 menuntut izin eksplisit agar PendingIntent boleh membuka layar. */
    private fun send(pending: PendingIntent) {
        runCatching {
            if (Build.VERSION.SDK_INT >= 34) {
                val options = ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
                )
                pending.send(this, 0, null, null, null, null, options.toBundle())
            } else pending.send()
        }
    }

    private fun launch(pkg: String) {
        packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?.let { runCatching { startActivity(it) } }
    }

    private fun appName(pkg: String) = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    private fun appIcon(pkg: String): Bitmap? =
        runCatching { packageManager.getApplicationIcon(pkg).toBitmap(96, 96) }.getOrNull()

    private fun large(n: Notification): Bitmap? {
        val icon: Icon = n.getLargeIcon() ?: return null
        return runCatching { icon.loadDrawable(this)?.toBitmap(128, 128) }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun picture(n: Notification): Bitmap? =
        (n.extras.getParcelable<android.os.Parcelable>(Notification.EXTRA_PICTURE) as? Bitmap)?.let {
            // Dikecilkan agar hemat memori.
            if (it.width <= 720) it else Bitmap.createScaledBitmap(it, 720, it.height * 720 / it.width, true)
        }

    companion object {
        var instance: NotificationService? = null
            private set
        val connected = MutableStateFlow(false)
    }
}
