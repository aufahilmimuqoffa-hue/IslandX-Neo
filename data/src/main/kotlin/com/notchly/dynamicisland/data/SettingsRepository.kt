package com.notchly.dynamicisland.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.notchly.dynamicisland.core.Config
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

private val Context.store by preferencesDataStore("notchly")

/** Satu-satunya sumber pengaturan. Semua data tersimpan lokal. */
object SettingsRepository {
    private val key = stringPreferencesKey("config")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _config = MutableStateFlow(Config())
    val config = _config.asStateFlow()
    private var appContext: Context? = null

    /** Dipanggil sekali dari Application. Berkasnya kecil, sehingga dibaca langsung. */
    fun init(context: Context) {
        if (appContext != null) return
        val app = context.applicationContext
        appContext = app
        _config.value = runBlocking { ConfigCodec.decode(app.store.data.first()[key]) }
    }

    fun update(change: (Config) -> Config) {
        synchronized(this) { _config.value = change(_config.value) }
        val app = appContext ?: return
        // Selalu menulis nilai terbaru, sehingga urutan penulisan tidak berpengaruh.
        scope.launch { app.store.edit { it[key] = ConfigCodec.encode(_config.value) } }
    }
}
