package pe.miradar.vecinal.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import pe.miradar.vecinal.core.GeoPoint

val AppJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
}

@Serializable
data class Session(
    val token: String,
    val refreshToken: String,
    val user: User,
    /** Reloj del teléfono al recibir el token; ver `RadarApi.isExpired`. */
    val receivedAtMs: Long,
)

@Serializable
data class Settings(
    val district: District? = null,
    val nearbyAlerts: Boolean = true,
    val home: GeoPoint? = null,
    val lastPlace: GeoPoint? = null,
    /** Celular de un familiar para el SMS de emergencia. */
    val trustedPhone: String? = null,
)

/** Lo que la app recuerda. Vive en su espacio privado y no entra en copias. */
class LocalStore(context: Context) {
    private val prefs = context.getSharedPreferences("radar", Context.MODE_PRIVATE)

    private val _session = MutableStateFlow(read<Session>("session"))
    val session: StateFlow<Session?> = _session.asStateFlow()

    private val _settings = MutableStateFlow(read<Settings>("settings") ?: Settings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    fun saveSession(session: Session?) {
        write("session", session?.let { AppJson.encodeToString(it) })
        _session.value = session
    }

    @Synchronized
    fun updateSettings(change: (Settings) -> Settings) {
        val updated = change(_settings.value)
        if (updated == _settings.value) return
        write("settings", AppJson.encodeToString(updated))
        _settings.value = updated
    }

    /** Zonas a las que Firebase ya confirmó la suscripción. */
    var subscribedZones: Set<String>
        get() = prefs.getStringSet("zones", null)?.toSet() ?: emptySet()
        set(value) = prefs.edit { putStringSet("zones", value) }

    private inline fun <reified T> read(key: String): T? =
        prefs.getString(key, null)?.let { text ->
            runCatching { AppJson.decodeFromString<T>(text) }.getOrNull()
        }

    // commit: si el sistema mata la app justo después, la sesión no se pierde.
    private fun write(key: String, value: String?) =
        prefs.edit(commit = true) { putString(key, value) }
}
