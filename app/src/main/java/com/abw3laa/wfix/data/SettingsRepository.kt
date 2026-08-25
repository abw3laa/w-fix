package com.abw3laa.wfix.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("wfix_settings", Context.MODE_PRIVATE)
    private val _profile = MutableStateFlow(loadProfile())
    val profile: StateFlow<UserProfile> = _profile.asStateFlow()

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun saveProfile(profile: UserProfile) {
        prefs.edit()
            .putString("profile_name", profile.name)
            .putString("profile_phone", profile.phone)
            .putString("profile_email", profile.email)
            .putString("profile_address", profile.address)
            .putString("profile_website", profile.website)
            .putString("profile_note", profile.note)
            .apply()
        _profile.value = profile
    }

    fun saveSettings(settings: AppSettings) {
        prefs.edit()
            .putString("whatsapp_package", settings.whatsappPackage)
            .putString("backup_uri", settings.backupDirectory?.toString())
            .putBoolean("remember_tab", settings.rememberLastTab)
            .putBoolean("advanced_logs", settings.showAdvancedLogs)
            .apply()
        _settings.value = settings
    }

    private fun loadProfile() = UserProfile(
        name = prefs.getString("profile_name", "") ?: "",
        phone = prefs.getString("profile_phone", "") ?: "",
        email = prefs.getString("profile_email", "") ?: "",
        address = prefs.getString("profile_address", "") ?: "",
        website = prefs.getString("profile_website", "") ?: "",
        note = prefs.getString("profile_note", "") ?: ""
    )

    private fun loadSettings() = AppSettings(
        whatsappPackage = prefs.getString("whatsapp_package", "com.whatsapp") ?: "com.whatsapp",
        backupDirectory = prefs.getString("backup_uri", null)?.let(Uri::parse),
        rememberLastTab = prefs.getBoolean("remember_tab", true),
        showAdvancedLogs = prefs.getBoolean("advanced_logs", true)
    )
}
