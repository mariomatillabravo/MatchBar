package com.matchbar.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.matchbar.app.data.model.Role
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

private val Context.dataStore by preferencesDataStore(name = "matchbar_prefs")

/** Preferencia de tema seleccionada por el usuario. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

class SessionStore(private val context: Context) {

    private val tokenKey = stringPreferencesKey("jwt")
    private val nameKey = stringPreferencesKey("name")
    private val emailKey = stringPreferencesKey("email")
    private val roleKey = stringPreferencesKey("role")
    private val userIdKey = stringPreferencesKey("user_id")
    private val themeKey = stringPreferencesKey("theme_mode")

    data class Session(val token: String, val userId: String, val email: String, val name: String, val role: Role)

    /** Tema elegido por el usuario. Se conserva aunque cierre sesión. */
    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        prefs[themeKey]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[themeKey] = mode.name }
    }

    val session: Flow<Session?> = context.dataStore.data.map { prefs ->
        val token = prefs[tokenKey] ?: return@map null
        val role = Role.fromName(prefs[roleKey]) ?: return@map null
        Session(
            token = token,
            userId = prefs[userIdKey].orEmpty(),
            email = prefs[emailKey].orEmpty(),
            name = prefs[nameKey].orEmpty(),
            role = role
        )
    }

    /**
     * Guarda únicamente el token, sin el rol. La sesión sigue considerándose
     * nula (porque [session] exige también el rol), de modo que la navegación
     * no cambia todavía, pero el interceptor ya puede autenticar peticiones.
     * Útil durante el registro de un bar para subir fotos/licencia antes de
     * completar la sesión.
     */
    suspend fun saveToken(token: String) {
        context.dataStore.edit { prefs -> prefs[tokenKey] = token }
    }

    suspend fun save(token: String, userId: String, email: String, name: String, role: Role) {
        context.dataStore.edit { prefs ->
            prefs[tokenKey] = token
            prefs[userIdKey] = userId
            prefs[emailKey] = email
            prefs[nameKey] = name
            prefs[roleKey] = role.name
        }
    }

    suspend fun clear() {
        // Borramos solo los datos de sesión; mantenemos preferencias como el tema.
        context.dataStore.edit { prefs ->
            prefs.remove(tokenKey)
            prefs.remove(userIdKey)
            prefs.remove(emailKey)
            prefs.remove(nameKey)
            prefs.remove(roleKey)
        }
    }

    /** Devuelve el token actual de forma síncrona para el interceptor de OkHttp. */
    fun currentTokenBlocking(): String? = runBlocking {
        context.dataStore.data.map { it[tokenKey] }.first()
    }
}
