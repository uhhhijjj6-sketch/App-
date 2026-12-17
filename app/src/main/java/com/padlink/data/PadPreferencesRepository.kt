package com.padlink.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.padlink.model.DefaultLayouts
import com.padlink.model.LayoutJsonCodec
import com.padlink.model.PadLayout
import com.padlink.model.PadSettings
import com.padlink.model.SavedDevice
import com.padlink.model.SettingsJsonCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.padDataStore by preferencesDataStore(name = "padlink_prefs")

class PadPreferencesRepository(private val context: Context) {

    private object Keys {
        val SAVED_DEVICES = stringPreferencesKey("saved_devices_json")
        val SETTINGS = stringPreferencesKey("settings_json")
        val LAYOUTS = stringPreferencesKey("layouts_json")
        val ACTIVE_LAYOUT_ID = stringPreferencesKey("active_layout_id")
    }

    val savedDevicesFlow: Flow<List<SavedDevice>> = context.padDataStore.data.map { prefs ->
        SettingsJsonCodec.decodeDevices(prefs[Keys.SAVED_DEVICES])
    }

    val settingsFlow: Flow<PadSettings> = context.padDataStore.data.map { prefs ->
        SettingsJsonCodec.decodeSettings(prefs[Keys.SETTINGS])
    }

    val layoutsFlow: Flow<List<PadLayout>> = context.padDataStore.data.map { prefs ->
        LayoutJsonCodec.decodeLayouts(prefs[Keys.LAYOUTS])
    }

    val activeLayoutIdFlow: Flow<String> = context.padDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_LAYOUT_ID] ?: DefaultLayouts.STANDARD_ID
    }

    suspend fun saveDevices(devices: List<SavedDevice>) {
        context.padDataStore.edit { prefs ->
            prefs[Keys.SAVED_DEVICES] = SettingsJsonCodec.encodeDevices(devices)
        }
    }

    suspend fun saveSettings(settings: PadSettings) {
        context.padDataStore.edit { prefs ->
            prefs[Keys.SETTINGS] = SettingsJsonCodec.encodeSettings(settings)
        }
    }

    suspend fun saveLayouts(layouts: List<PadLayout>, activeId: String) {
        context.padDataStore.edit { prefs ->
            prefs[Keys.LAYOUTS] = LayoutJsonCodec.encodeLayouts(layouts)
            prefs[Keys.ACTIVE_LAYOUT_ID] = activeId
        }
    }

    suspend fun setActiveLayoutId(activeId: String) {
        context.padDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_LAYOUT_ID] = activeId
        }
    }
}
