package pe.miradar.vecinal.panic

import android.os.SystemClock
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pe.miradar.vecinal.core.GeoPoint
import pe.miradar.vecinal.data.ApiException
import pe.miradar.vecinal.data.LocalStore
import pe.miradar.vecinal.data.PanicAlert
import pe.miradar.vecinal.data.PanicType
import pe.miradar.vecinal.data.RadarApi
import pe.miradar.vecinal.location.LocationSource

sealed interface PanicState {
    data object Idle : PanicState
    data class Countdown(val type: PanicType, val seconds: Int) : PanicState

    /** `slow`: ya pasó demasiado; hay que ofrecer llamar mientras se reintenta. */
    data class Sending(val type: PanicType, val place: GeoPoint?, val slow: Boolean) : PanicState
    data class Sent(val type: PanicType, val place: GeoPoint, val alert: PanicAlert) : PanicState

    /** No se envió ni se seguirá intentando. */
    data class Failed(val type: PanicType, val place: GeoPoint?, val reason: String) : PanicState
}

/**
 * Envía la alerta de pánico e insiste hasta lograrlo. Vive en la aplicación y
 * no en la pantalla: girar el teléfono o cambiar de app no corta el envío.
 */
class PanicSender(
    private val scope: CoroutineScope,
    private val api: RadarApi,
    private val location: LocationSource,
    private val store: LocalStore,
) {
    private val _state = MutableStateFlow<PanicState>(PanicState.Idle)
    val state: StateFlow<PanicState> = _state.asStateFlow()

    private var job: Job? = null

    @Volatile private var lastSent: Pair<GeoPoint, Long>? = null

    fun start(type: PanicType, radiusM: Int) {
        job?.cancel()
        job = scope.launch {
            // La ubicación se busca durante la cuenta atrás para no perder tiempo.
            var place: GeoPoint? = null
            val locating = launch { place = location.current() }
            for (seconds in COUNTDOWN_S downTo 1) {
                _state.value = PanicState.Countdown(type, seconds)
                delay(1000)
            }

            _state.value = PanicState.Sending(type, place, slow = false)
            val watchdog = launch {
                delay(SLOW_AFTER_MS)
                val current = _state.value
                if (current is PanicState.Sending) _state.value = current.copy(slow = true)
            }
            locating.join()
            val here = place
            if (here == null) {
                watchdog.cancel()
                _state.value = PanicState.Failed(
                    type, null, "No pudimos saber dónde estás. Enciende la ubicación o llama ahora.",
                )
                return@launch
            }
            store.updateSettings { it.copy(lastPlace = here) }
            updateSending { it.copy(place = here) }
            deliver(type, here, radiusM)
            watchdog.cancel()
        }
    }

    fun cancel() {
        job?.cancel()
        _state.value = PanicState.Idle
    }

    /** ¿Es el eco de una alerta que acaba de mandar este mismo teléfono? */
    fun sentHere(place: GeoPoint): Boolean {
        val (sentPlace, sentAt) = lastSent ?: return false
        return SystemClock.elapsedRealtime() - sentAt < OWN_ALERT_MS &&
            sentPlace.distanceTo(place) < OWN_ALERT_RADIUS_M
    }

    private suspend fun deliver(type: PanicType, here: GeoPoint, radiusM: Int) {
        val district = store.settings.value.district ?: findDistrict(here)
        if (district == null) {
            _state.value = PanicState.Failed(
                type, here, "Radar Vecinal todavía no funciona en esta zona.",
            )
            return
        }
        lastSent = here to SystemClock.elapsedRealtime()
        val alert = insist(type, here) {
            api.sendPanic(type, here, radiusM, district.id, district.name)
        } ?: return
        _state.value = PanicState.Sent(type, here, alert)
    }

    private suspend fun findDistrict(here: GeoPoint) =
        insist(PanicType.OTHER, here) { listOfNotNull(api.locateDistrict(here)) }
            ?.firstOrNull()
            ?.also { found -> store.updateSettings { it.copy(district = found) } }

    /** Repite hasta que el servidor conteste. null si contestó que no. */
    private suspend fun <T> insist(type: PanicType, here: GeoPoint, action: suspend () -> T): T? {
        while (true) {
            try {
                return action()
            } catch (_: IOException) {
                // Sin señal: se reintenta.
            } catch (error: ApiException) {
                if (!error.isTemporary) {
                    _state.value = PanicState.Failed(type, here, error.message.orEmpty())
                    return null
                }
            }
            delay(RETRY_MS)
        }
    }

    private fun updateSending(change: (PanicState.Sending) -> PanicState.Sending) {
        val current = _state.value
        if (current is PanicState.Sending) _state.value = change(current)
    }

    private companion object {
        const val COUNTDOWN_S = 3
        const val SLOW_AFTER_MS = 5_000L
        const val RETRY_MS = 3_000L
        const val OWN_ALERT_MS = 3 * 60_000L
        const val OWN_ALERT_RADIUS_M = 200
    }
}
