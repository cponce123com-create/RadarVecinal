package pe.miradar.vecinal

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pe.miradar.vecinal.core.GeoPoint
import pe.miradar.vecinal.data.ApiException
import pe.miradar.vecinal.data.PanicAlert
import pe.miradar.vecinal.data.PanicType
import pe.miradar.vecinal.data.RESERVED_CATEGORIES
import pe.miradar.vecinal.data.Registration
import pe.miradar.vecinal.data.Report
import pe.miradar.vecinal.data.ReportDraft
import pe.miradar.vecinal.data.SendResult
import pe.miradar.vecinal.panic.PanicState

data class Neighborhood(
    val here: GeoPoint? = null,
    val reports: List<Report> = emptyList(),
    val alerts: List<PanicAlert> = emptyList(),
    val loading: Boolean = false,
    /** Aviso de por qué lo que se ve puede no estar al día. */
    val problem: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as RadarApp
    private val store = app.store

    val session = store.session
    val settings = store.settings
    val panic = app.panic.state
    val pushAvailable get() = app.zones.isAvailable
    val hasLocationPermission get() = app.location.hasPermission

    private val _neighborhood = MutableStateFlow(Neighborhood())
    val neighborhood: StateFlow<Neighborhood> = _neighborhood.asStateFlow()

    init {
        // Quien envía una alerta debe verla enseguida en el mapa y en los avisos.
        viewModelScope.launch { panic.collect { if (it is PanicState.Sent) refresh() } }
    }

    /** Al abrir la app: despertar el servidor, ubicarse y cargar lo cercano. */
    suspend fun arrive() {
        _neighborhood.update { it.copy(loading = true) }
        coroutineScope {
            launch { quietly { app.api.wakeUp() } }
            locate()
        }
        refresh()
    }

    private suspend fun locate() {
        val here = app.location.current() ?: return
        _neighborhood.update { it.copy(here = here) }
        store.updateSettings { it.copy(lastPlace = here) }
        app.scope.launch { app.zones.sync() }
        quietly { app.api.locateDistrict(here) }
            ?.let { found -> store.updateSettings { it.copy(district = found) } }
    }

    suspend fun refresh() {
        val district = settings.value.district ?: quietly { app.api.districts() }?.firstOrNull()
        if (district == null) {
            _neighborhood.update { it.copy(loading = false, problem = OFFLINE) }
            return
        }
        store.updateSettings { it.copy(district = it.district ?: district) }
        val problem = attempt {
            coroutineScope {
                val reports = async { app.api.reports(district.id) }
                val alerts = async { app.api.activeAlerts(district.id) }
                // El servidor sí le devuelve a su autor las denuncias reservadas,
                // pero no se muestran: alguien puede estar mirando su pantalla.
                val visible = reports.await().filterNot { it.category in RESERVED_CATEGORIES }
                val active = alerts.await()
                _neighborhood.update { it.copy(reports = visible, alerts = active) }
            }
        }
        _neighborhood.update { it.copy(loading = false, problem = problem) }
    }

    // ── Pánico ──────────────────────────────────────────────────────────────

    fun startPanic(type: PanicType, radiusM: Int) = app.panic.start(type, radiusM)

    fun cancelPanic() = app.panic.cancel()

    /** La acaba de mandar este teléfono: no hace falta advertirle a su dueño. */
    fun isOwn(alert: PanicAlert): Boolean = app.panic.sentHere(alert.place)

    fun wakeServer() {
        viewModelScope.launch { quietly { app.api.wakeUp() } }
    }

    // ── Acciones con respuesta: devuelven el error para mostrarlo, o null ────

    suspend fun login(email: String, password: String): String? =
        attempt { app.api.login(email.trim(), password) }

    suspend fun register(registration: Registration): String? =
        attempt { app.api.register(registration) }

    fun logout() {
        app.scope.launch { app.api.logout() }
    }

    suspend fun changeAlias(alias: String): String? =
        attempt { app.api.changeAlias(alias.trim().ifEmpty { null }) }

    suspend fun confirm(report: Report): String? = attempt {
        val count = app.api.confirmReport(report.id)
        _neighborhood.update { state ->
            state.copy(reports = state.reports.map { if (it.id == report.id) it.copy(confirmedCount = count) else it })
        }
    }

    suspend fun preparePhoto(source: Uri): Result<File> = try {
        Result.success(app.photos.prepare(source))
    } catch (error: IOException) {
        Result.failure(error)
    }

    suspend fun sendReport(draft: ReportDraft): Result<SendResult> = try {
        val result = app.reportSender.send(draft)
        viewModelScope.launch { refresh() }
        Result.success(result)
    } catch (error: ApiException) {
        Result.failure(error)
    }

    // ── Ajustes ─────────────────────────────────────────────────────────────

    fun setNearbyAlerts(enabled: Boolean) {
        store.updateSettings { it.copy(nearbyAlerts = enabled) }
        app.scope.launch { app.zones.sync() }
    }

    fun setHome(place: GeoPoint?) {
        store.updateSettings { it.copy(home = place) }
        app.scope.launch { app.zones.sync() }
    }

    fun setTrustedPhone(phone: String) =
        store.updateSettings { it.copy(trustedPhone = phone.trim().ifEmpty { null }) }

    private suspend fun attempt(action: suspend () -> Unit): String? = try {
        action()
        null
    } catch (_: IOException) {
        OFFLINE
    } catch (error: ApiException) {
        error.message
    }

    private suspend fun <T> quietly(action: suspend () -> T): T? = try {
        action()
    } catch (error: CancellationException) {
        throw error
    } catch (_: IOException) {
        null
    } catch (_: ApiException) {
        null
    }

    private companion object {
        const val OFFLINE = "Sin conexión con Radar Vecinal. Revisa tu señal."
    }
}
