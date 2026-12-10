package com.b13.mapper.profile

import android.content.Context
import android.net.Uri
import com.b13.mapper.data.GameProfile
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Perfis por jogo, salvos como JSON em filesDir/profiles.json.
 * Autosave a cada alteração. Export/import via SAF (o usuário escolhe o arquivo).
 */
class ProfileManager(private val context: Context) {

    private val gson = Gson()
    private val file get() = File(context.filesDir, "profiles.json")
    private val activeFile get() = File(context.filesDir, "active_profile.txt")

    private val _profiles = MutableStateFlow<List<GameProfile>>(emptyList())
    val profiles: StateFlow<List<GameProfile>> = _profiles

    private val _activeId = MutableStateFlow<String?>(null)
    val activeId: StateFlow<String?> = _activeId

    suspend fun load() = withContext(Dispatchers.IO) {
        _profiles.value = try {
            if (!file.exists()) emptyList()
            else gson.fromJson<List<GameProfile>>(file.readText(), object : TypeToken<List<GameProfile>>() {}.type) ?: emptyList()
        } catch (_: Exception) { emptyList() }
        _activeId.value = if (activeFile.exists()) activeFile.readText().trim().ifBlank { null } else null
    }

    suspend fun loadActive(): GameProfile? {
        load()
        return _profiles.value.firstOrNull { it.id == _activeId.value } ?: _profiles.value.firstOrNull()
    }

    private suspend fun save() = withContext(Dispatchers.IO) {
        file.writeText(gson.toJson(_profiles.value))
    }

    suspend fun upsert(p: GameProfile) {
        _profiles.value = _profiles.value.filter { it.id != p.id } + p.copy(updatedAt = System.currentTimeMillis())
        save()
    }

    suspend fun create(gameName: String, packageName: String): GameProfile {
        val p = GameProfile(gameName = gameName, packageName = packageName)
        upsert(p); setActive(p.id); return p
    }

    suspend fun delete(id: String) {
        _profiles.value = _profiles.value.filter { it.id != id }
        if (_activeId.value == id) _activeId.value = _profiles.value.firstOrNull()?.id
        save()
    }

    suspend fun duplicate(id: String): GameProfile? {
        val src = _profiles.value.firstOrNull { it.id == id } ?: return null
        val copy = src.copy(id = java.util.UUID.randomUUID().toString(), gameName = "${src.gameName} (cópia)")
        upsert(copy); return copy
    }

    suspend fun rename(id: String, newName: String) {
        _profiles.value.firstOrNull { it.id == id }?.let { upsert(it.copy(gameName = newName)) }
    }

    suspend fun setActive(id: String) {
        _activeId.value = id
        withContext(Dispatchers.IO) { activeFile.writeText(id) }
    }

    fun exportJson(p: GameProfile): String = gson.toJson(p)

    fun importJson(json: String): GameProfile? = try {
        val p = gson.fromJson(json, GameProfile::class.java)
        p.copy(id = java.util.UUID.randomUUID().toString())
    } catch (_: Exception) { null }

    suspend fun importFromUri(uri: Uri): GameProfile? = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText() ?: return@withContext null
        val p = importJson(text) ?: return@withContext null
        upsert(p); p
    }

    suspend fun exportToUri(uri: Uri, p: GameProfile): Boolean = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openOutputStream(uri)?.use { it.write(exportJson(p).toByteArray()) }
            true
        } catch (_: Exception) { false }
    }
}
