package com.baoverung.app.ui.ntrip

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.baoverung.app.data.local.UserPreferencesManager
import com.baoverung.app.gnss.rtcm.NtripConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class NtripSettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = UserPreferencesManager(application)

    private val _config = MutableStateFlow(prefs.getNtripConfig())
    val config: StateFlow<NtripConfig> = _config

    fun updateConfig(
        host: String,
        port: Int,
        mountpoint: String,
        user: String,
        pass: String,
        autoConnect: Boolean,
        enableDgps: Boolean
    ) {
        val newConfig = NtripConfig(
            host = host.trim(),
            port = port,
            mountpoint = mountpoint.trim(),
            username = user.trim(),
            password = pass,
            autoConnect = autoConnect,
            enableDgps = enableDgps
        )
        _config.value = newConfig
        prefs.saveNtripConfig(newConfig)
    }
}
