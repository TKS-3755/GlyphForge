package com.example.data

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.GameProfile
import com.example.domain.model.MAX_PINNED_CLIPBOARD
import com.example.domain.model.SavedNickname
import com.example.domain.model.togglePinnedClipboardItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.glyphDataStore: DataStore<Preferences> by preferencesDataStore(name = "glyphforge_prefs")

class VaultRepository(private val context: Context) {

    private object Keys {
        val SAVED_FAVORITES = stringPreferencesKey("saved_favorites")
        val COPY_HISTORY = stringPreferencesKey("copy_history")
        val PINNED_CLIPBOARD = stringPreferencesKey("pinned_clipboard_items")
        val SMART_SPLIT = booleanPreferencesKey("smart_split_enabled")
        val GAME_PROFILE = stringPreferencesKey("selected_game_profile")
        val GAME_FILTER_ENABLED = booleanPreferencesKey("game_filter_enabled")
        val DARK_THEME = booleanPreferencesKey("dark_theme_enabled")
    }

    val favoritesFlow: Flow<List<SavedNickname>> = context.glyphDataStore.data.map { prefs ->
        decodeList(prefs[Keys.SAVED_FAVORITES].orEmpty())
    }

    val historyFlow: Flow<List<SavedNickname>> = context.glyphDataStore.data.map { prefs ->
        decodeList(prefs[Keys.COPY_HISTORY].orEmpty())
    }

    val pinnedClipboardFlow: Flow<List<SavedNickname>> = context.glyphDataStore.data.map { prefs ->
        decodeList(prefs[Keys.PINNED_CLIPBOARD].orEmpty())
    }

    val smartSplitFlow: Flow<Boolean> = context.glyphDataStore.data.map { prefs ->
        prefs[Keys.SMART_SPLIT] ?: true
    }

    val gameProfileFlow: Flow<GameProfile> = context.glyphDataStore.data.map { prefs ->
        val id = prefs[Keys.GAME_PROFILE] ?: GameProfile.FREE_FIRE.id
        GameProfile.entries.firstOrNull { it.id == id } ?: GameProfile.FREE_FIRE
    }

    val gameFilterEnabledFlow: Flow<Boolean> = context.glyphDataStore.data.map { prefs ->
        prefs[Keys.GAME_FILTER_ENABLED] ?: false
    }

    val darkThemeFlow: Flow<Boolean> = context.glyphDataStore.data.map { prefs ->
        prefs[Keys.DARK_THEME] ?: true
    }

    suspend fun toggleFavorite(item: SavedNickname) {
        context.glyphDataStore.edit { prefs ->
            val current = decodeList(prefs[Keys.SAVED_FAVORITES].orEmpty()).toMutableList()
            val existingIdx = current.indexOfFirst { it.styledText == item.styledText }
            if (existingIdx >= 0) {
                current.removeAt(existingIdx)
            } else {
                current.add(0, item)
            }
            prefs[Keys.SAVED_FAVORITES] = encodeList(current.take(40))
        }
    }

    suspend fun removeFavorite(styledText: String) {
        context.glyphDataStore.edit { prefs ->
            val current = decodeList(prefs[Keys.SAVED_FAVORITES].orEmpty())
                .filterNot { it.styledText == styledText }
            prefs[Keys.SAVED_FAVORITES] = encodeList(current)
        }
    }

    suspend fun addToHistory(item: SavedNickname) {
        context.glyphDataStore.edit { prefs ->
            val current = decodeList(prefs[Keys.COPY_HISTORY].orEmpty())
                .filterNot { it.styledText == item.styledText }
                .toMutableList()
            current.add(0, item)
            prefs[Keys.COPY_HISTORY] = encodeList(current.take(15))
        }
    }

    suspend fun removeFromHistory(styledText: String) {
        context.glyphDataStore.edit { prefs ->
            val current = decodeList(prefs[Keys.COPY_HISTORY].orEmpty())
                .filterNot { it.styledText == styledText }
            prefs[Keys.COPY_HISTORY] = encodeList(current)
        }
    }

    suspend fun togglePinnedClipboard(item: SavedNickname) {
        context.glyphDataStore.edit { prefs ->
            val current = decodeList(prefs[Keys.PINNED_CLIPBOARD].orEmpty())
            val updated = togglePinnedClipboardItem(current, item, MAX_PINNED_CLIPBOARD)
            prefs[Keys.PINNED_CLIPBOARD] = encodeList(updated)
        }
    }

    suspend fun clearHistory() {
        context.glyphDataStore.edit { prefs ->
            prefs[Keys.COPY_HISTORY] = ""
        }
    }

    suspend fun cleanupStaleSessionData() {
        // Start every cold session with a clean transient copy list while preserving favorites & pinned clips
        context.glyphDataStore.edit { prefs ->
            prefs.remove(Keys.COPY_HISTORY)
            val saved = decodeList(prefs[Keys.SAVED_FAVORITES].orEmpty())
            if (saved.size > 40) {
                prefs[Keys.SAVED_FAVORITES] = encodeList(saved.take(40))
            }
            val pinned = decodeList(prefs[Keys.PINNED_CLIPBOARD].orEmpty())
            if (pinned.size > MAX_PINNED_CLIPBOARD) {
                prefs[Keys.PINNED_CLIPBOARD] = encodeList(pinned.take(MAX_PINNED_CLIPBOARD))
            }
        }
        // Clear any leftover temp cache files from prior runs
        runCatching {
            context.cacheDir?.listFiles()?.forEach { file ->
                if (file.isFile) {
                    file.delete()
                }
            }
        }
    }

    suspend fun setSmartSplit(enabled: Boolean) {
        context.glyphDataStore.edit { prefs ->
            prefs[Keys.SMART_SPLIT] = enabled
        }
    }

    suspend fun setGameProfile(profile: GameProfile) {
        context.glyphDataStore.edit { prefs ->
            prefs[Keys.GAME_PROFILE] = profile.id
        }
    }

    suspend fun setGameFilterEnabled(enabled: Boolean) {
        context.glyphDataStore.edit { prefs ->
            prefs[Keys.GAME_FILTER_ENABLED] = enabled
        }
    }

    suspend fun setDarkTheme(dark: Boolean) {
        context.glyphDataStore.edit { prefs ->
            prefs[Keys.DARK_THEME] = dark
        }
    }

    private fun encodeField(value: String): String {
        return Base64.encodeToString(value.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    private fun decodeField(encoded: String): String {
        return String(Base64.decode(encoded, Base64.NO_WRAP), Charsets.UTF_8)
    }

    private fun encodeList(items: List<SavedNickname>): String {
        return items.joinToString("\n") { item ->
            listOf(
                encodeField(item.id),
                encodeField(item.styledText),
                encodeField(item.rawInput),
                encodeField(item.styleTag),
                item.timestampMillis.toString()
            ).joinToString("|")
        }
    }

    private fun decodeList(raw: String): List<SavedNickname> {
        if (raw.isBlank()) return emptyList()
        return raw.lines().mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size != 5) return@mapNotNull null
            runCatching {
                SavedNickname(
                    id = decodeField(parts[0]),
                    styledText = decodeField(parts[1]),
                    rawInput = decodeField(parts[2]),
                    styleTag = decodeField(parts[3]),
                    timestampMillis = parts[4].toLongOrNull() ?: 0L
                )
            }.getOrNull()
        }
    }
}
