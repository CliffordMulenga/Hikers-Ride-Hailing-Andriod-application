package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.AppMode
import com.example.domain.safeEnum
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.hikersDataStore: DataStore<Preferences> by preferencesDataStore(name = "hikers_prefs")

class UserPreferencesDataStore(private val context: Context) {
    private object Keys {
        val PREFERRED_MODE = stringPreferencesKey("preferred_mode")
        val HOME_TOWN_ID = stringPreferencesKey("home_town_id")
    }

    val preferredMode: Flow<AppMode> = context.hikersDataStore.data.map { prefs ->
        safeEnum(prefs[Keys.PREFERRED_MODE], AppMode.PASSENGER)
    }

    val homeTownId: Flow<String> = context.hikersDataStore.data.map { prefs ->
        prefs[Keys.HOME_TOWN_ID] ?: "lusaka"
    }

    suspend fun setPreferredMode(mode: AppMode) {
        context.hikersDataStore.edit { prefs ->
            prefs[Keys.PREFERRED_MODE] = mode.name
        }
    }

    suspend fun setHomeTownId(townId: String) {
        context.hikersDataStore.edit { prefs ->
            prefs[Keys.HOME_TOWN_ID] = townId
        }
    }
}
