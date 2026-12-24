package pe.miradar.vecinal.data

import android.util.Base64
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import pe.miradar.vecinal.core.GeoPoint

/** El servidor respondió con un error. `message` ya viene listo para mostrar. */
class ApiException(val status: Int, message: String) : Exception(message) {
    /** Despertando, reiniciando o saturado: conviene reintentar. */
    val isTemporary: Boolean get() = status >= 500
}

class RadarApi(baseUrl: String, private val store: LocalStore) {
    private val api = baseUrl.trimEnd('/') + "/api"

    // El plan gratuito del servidor tarda cerca de un minuto en despertar.
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(75, TimeUnit.SECONDS)
        .build()

    private val refreshLock = Mutex()

    // ── Servidor y distrito ─────────────────────────────────────────────────

    /** Despierta al servidor para que esté listo si hace falta el pánico. */
    suspend fun wakeUp() {
        send(Request.Builder().url("$api/healthz").build())
    }

    suspend fun districts(): List<District> = get<Districts>("districts").districts

    suspend fun locateDistrict(place: GeoPoint): District? = get<Located>(
        "districts/locate",
        "lat" to place.latitude.toString(),
        "lng" to place.longitude.toString(),
    ).district

    // ── Cuenta ──────────────────────────────────────────────────────────────

    suspend fun login(email: String, password: String) {
        val body = buildJsonObject {
            put("email", email)
            put("password", password)
        }
        openSession(post<AuthResponse>("auth/login", body, authorized = false))
    }

    suspend fun register(registration: Registration) {
        val body = AppJson.encodeToJsonElement(Registration.serializer(), registration)
        openSession(post<AuthResponse>("auth/register", body.jsonObject, authorized = false))
    }

    suspend fun logout() {
        val session = store.session.value ?: return
        store.saveSession(null)
        // Si no hay red, la sesión del servidor caduca sola a los 30 días.
        runCatching { postRaw("auth/logout", refreshBody(session), session.token) }
    }

    suspend fun changeAlias(alias: String?) {
        val session = store.session.value ?: return
        val body = buildJsonObject { put("alias", alias) }
        val request = Request.Builder().url("$api/users/${session.user.id}")
            .patch(body.toString().toRequestBody(JSON))
            .header("Authorization", "Bearer ${freshToken()}")
            .build()
        val user = decode<User>(send(request))
        store.session.value?.let { store.saveSession(it.copy(user = user)) }
    }

    // ── Reportes y alertas ──────────────────────────────────────────────────

    suspend fun reports(districtId: Int): List<Report> =
        get<Reports>("reports", "districtId" to "$districtId", "limit" to "100").reports

    suspend fun activeAlerts(districtId: Int): List<PanicAlert> =
        get<Alerts>("panic-alerts", "districtId" to "$districtId", "active" to "true").alerts

    suspend fun createReport(draft: ReportDraft, imageUrl: String?): Report {
        val details = draft.details.trim()
        val body = buildJsonObject {
            put("title", draft.template)
            // El servidor exige al menos 10 caracteres.
            put("description", details.takeIf { it.length >= 10 } ?: "Reporte rápido: ${draft.template}. $details".trim())
            put("category", draft.category)
            put("urgency", draft.urgency)
            put("isAnonymous", draft.anonymous)
            put("latitude", draft.place.latitude)
            put("longitude", draft.place.longitude)
            put("sector", draft.sector)
            put("districtId", draft.districtId)
            put("imageUrl", imageUrl)
        }
        return post("reports", body)
    }

    suspend fun confirmReport(id: String): Int =
        post<Confirmation>("reports/$id/confirm", buildJsonObject {}).confirmedCount

    suspend fun sendPanic(
        type: PanicType,
        place: GeoPoint,
        radiusM: Int,
        districtId: Int,
        sector: String,
    ): PanicAlert = post(
        "panic-alerts",
        buildJsonObject {
            put("type", type.key)
            put("latitude", place.latitude)
            put("longitude", place.longitude)
            put("radiusM", radiusM)
            put("districtId", districtId)
            put("sector", sector)
            // Los servidores sin la rama de privacidad todavía lo exigen.
            put("authorName", "Vecino")
        },
    )

    /** Sube la foto a Cloudinary con permiso firmado por el servidor. */
    suspend fun uploadPhoto(photo: File): String {
        val signed = post<SignedUpload>(
            "storage/uploads/request-url",
            buildJsonObject {
                put("name", "foto.jpg")
                put("size", photo.length())
                put("contentType", "image/jpeg")
            },
        )
        val form = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("file", "foto.jpg", photo.asRequestBody("image/jpeg".toMediaType()))
            .addFormDataPart("api_key", signed.apiKey)
            .addFormDataPart("timestamp", signed.timestamp.toString())
            .addFormDataPart("signature", signed.signature)
            .addFormDataPart("folder", signed.folder)
            .build()
        val answer = send(Request.Builder().url(signed.uploadURL).post(form).build())
        return decode<Uploaded>(answer).secureUrl
    }

    // ── Sesión ──────────────────────────────────────────────────────────────

    private fun openSession(auth: AuthResponse) = store.saveSession(
        Session(auth.token, auth.refreshToken, auth.user, System.currentTimeMillis()),
    )

    /**
     * Token vigente, o null sin cuenta.
     *
     * Hay que renovarlo ANTES de usarlo: con uno vencido el servidor no da
     * error, trata la petición como anónima, y una alerta de pánico anónima no
     * avisa a los vecinos.
     */
    private suspend fun freshToken(): String? = refreshLock.withLock {
        val session = store.session.value ?: return null
        if (!isExpired(session)) return session.token
        try {
            val answer = postRaw("auth/refresh", refreshBody(session), token = null)
            openSession(decode<AuthResponse>(answer))
            store.session.value?.token
        } catch (error: ApiException) {
            if (error.isTemporary) throw error
            store.saveSession(null)
            null
        }
    }

    private fun refreshBody(session: Session) =
        buildJsonObject { put("refreshToken", session.refreshToken) }

    // ── HTTP ────────────────────────────────────────────────────────────────

    private suspend inline fun <reified T> get(path: String, vararg query: Pair<String, String>): T {
        val url = "$api/$path".toHttpUrl().newBuilder()
            .apply { query.forEach { (name, value) -> addQueryParameter(name, value) } }
            .build()
        val request = Request.Builder().url(url)
        freshToken()?.let { request.header("Authorization", "Bearer $it") }
        return decode(send(request.build()))
    }

    /** Un wifi con página de acceso contesta 200 con HTML: cuenta como sin red. */
    private inline fun <reified T> decode(text: String): T = try {
        AppJson.decodeFromString(text)
    } catch (error: SerializationException) {
        throw IOException("Respuesta inesperada", error)
    }

    private suspend inline fun <reified T> post(
        path: String,
        body: JsonObject,
        authorized: Boolean = true,
    ): T = decode(postRaw(path, body, if (authorized) freshToken() else null))

    private suspend fun postRaw(path: String, body: JsonObject, token: String?): String {
        val request = Request.Builder().url("$api/$path").post(body.toString().toRequestBody(JSON))
        token?.let { request.header("Authorization", "Bearer $it") }
        return send(request.build())
    }

    private suspend fun send(request: Request): String = withContext(Dispatchers.IO) {
        http.newCall(request).await().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw ApiException(response.code, errorMessage(response.code, text))
            text
        }
    }

    private fun errorMessage(status: Int, body: String): String =
        runCatching { AppJson.parseToJsonElement(body).jsonObject["error"]?.jsonPrimitive?.contentOrNull }
            .getOrNull()
            ?: if (status >= 500) {
                "El servidor no está disponible. Intenta en un minuto."
            } else {
                "No se pudo completar (error $status)."
            }

    @Serializable private data class Districts(val districts: List<District>)
    @Serializable private data class Located(val district: District? = null)
    @Serializable private data class Reports(val reports: List<Report>)
    @Serializable private data class Alerts(val alerts: List<PanicAlert>)
    @Serializable private data class Confirmation(val confirmedCount: Int)
    @Serializable private data class AuthResponse(val token: String, val refreshToken: String, val user: User)

    @Serializable
    private data class SignedUpload(
        val uploadURL: String,
        val signature: String,
        val timestamp: Long,
        val apiKey: String,
        val folder: String,
    )

    @Serializable
    private data class Uploaded(
        @SerialName("secure_url") val secureUrl: String,
    )

    companion object {
        private val JSON = "application/json".toMediaType()
        private const val EXPIRY_MARGIN_MS = 60_000L

        /**
         * Compara la DURACIÓN del token con el tiempo desde que llegó, para no
         * depender de que el reloj del teléfono esté bien puesto.
         */
        fun isExpired(session: Session, nowMs: Long = System.currentTimeMillis()): Boolean {
            val claims = runCatching {
                val payload = session.token.split('.')[1]
                val text = Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
                AppJson.parseToJsonElement(String(text)).jsonObject
            }.getOrNull() ?: return true
            val issued = claims["iat"]?.jsonPrimitive?.longOrNull ?: return true
            val expires = claims["exp"]?.jsonPrimitive?.longOrNull ?: return true
            val age = nowMs - session.receivedAtMs
            return age < 0 || age > (expires - issued) * 1000 - EXPIRY_MARGIN_MS
        }
    }
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (continuation.isActive) continuation.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            continuation.resume(response) { _, value, _ -> value.close() }
        }
    })
}
