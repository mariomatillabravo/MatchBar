package com.matchbar.app.util

import com.matchbar.app.BuildConfig
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.HttpException

/**
 * Convierte una ruta relativa del backend (p. ej. "/api/bars/images/abc")
 * en una URL absoluta usando la base configurada, para cargarla con Coil.
 */
fun absoluteUrl(path: String?): String? {
    if (path.isNullOrBlank()) return null
    if (path.startsWith("http://") || path.startsWith("https://")) return path
    return BuildConfig.API_BASE_URL.trimEnd('/') + "/" + path.trimStart('/')
}

/**
 * Día y hora de inicio de un partido en la zona horaria del dispositivo, para
 * que en Canarias o fuera de España se vea la hora local. En español, como el
 * resto de la interfaz. Si [iso] no es un instante ISO-8601, se devuelve tal cual.
 */
fun formatKickoff(iso: String, zone: ZoneId = ZoneId.systemDefault()): String = runCatching {
    val instant = Instant.parse(iso)
    val formatter = DateTimeFormatter.ofPattern("dd MMM, HH:mm", Locale.forLanguageTag("es-ES"))
        .withZone(zone)
    formatter.format(instant)
}.getOrDefault(iso)

fun Throwable.userMessage(): String = when (this) {
    is HttpException -> when (code()) {
        401 -> "Credenciales inválidas o sesión expirada"

        403 -> "No tienes permisos para esta acción"

        404 -> "No encontrado"

        409 -> "Conflicto: el recurso ya existe"

        in 500..599 -> "Error del servidor. Inténtalo más tarde."

        // Otros 4xx (p. ej. 429 al cambiar mucho de dirección): mostramos el
        // mensaje que envía el backend, que ya es legible para el usuario.
        else -> parseServerMessage() ?: (message ?: "Error HTTP ${code()}")
    }

    is IOException -> "No se pudo conectar con el servidor"

    else -> message ?: "Error inesperado"
}

/** Extrae el campo "message" del cuerpo de error JSON del backend, si existe. */
private fun HttpException.parseServerMessage(): String? = runCatching {
    val raw = response()?.errorBody()?.string()
    if (raw.isNullOrBlank()) return null
    Json.parseToJsonElement(raw).jsonObject["message"]
        ?.jsonPrimitive?.contentOrNull
        ?.takeIf { it.isNotBlank() }
}.getOrNull()
