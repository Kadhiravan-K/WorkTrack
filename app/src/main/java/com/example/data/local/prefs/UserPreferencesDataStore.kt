package com.example.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.workTrackDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "worktrack_user_prefs"
)

data class UserPreferences(
  val activeWorkProfileId: Long? = null,
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val use24HourClock: Boolean = false
)

class UserPreferencesDataStore(
  private val dataStore: DataStore<Preferences>
) {
  constructor(context: Context) : this(context.applicationContext.workTrackDataStore)

  val preferencesFlow: Flow<UserPreferences> = dataStore.data.map { prefs ->
    val activeProfileId = prefs[KEY_ACTIVE_PROFILE_ID]?.takeIf { it > 0L }
    val theme = prefs[KEY_THEME_MODE]
      ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
      ?: ThemeMode.SYSTEM
    val use24Hour = prefs[KEY_USE_24_HOUR_CLOCK] ?: false
    UserPreferences(
      activeWorkProfileId = activeProfileId,
      themeMode = theme,
      use24HourClock = use24Hour
    )
  }

  suspend fun setActiveWorkProfileId(profileId: Long?) {
    dataStore.edit { prefs ->
      if (profileId == null) {
        prefs.remove(KEY_ACTIVE_PROFILE_ID)
      } else {
        prefs[KEY_ACTIVE_PROFILE_ID] = profileId
      }
    }
  }

  suspend fun setThemeMode(mode: ThemeMode) {
    dataStore.edit { prefs ->
      prefs[KEY_THEME_MODE] = mode.name
    }
  }

  suspend fun setUse24HourClock(enabled: Boolean) {
    dataStore.edit { prefs ->
      prefs[KEY_USE_24_HOUR_CLOCK] = enabled
    }
  }

  companion object {
    private val KEY_ACTIVE_PROFILE_ID = longPreferencesKey("active_work_profile_id")
    private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
    private val KEY_USE_24_HOUR_CLOCK = booleanPreferencesKey("use_24_hour_clock")
  }
}
