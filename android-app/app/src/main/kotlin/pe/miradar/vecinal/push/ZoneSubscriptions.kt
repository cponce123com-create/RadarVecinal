package pe.miradar.vecinal.push

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import pe.miradar.vecinal.data.LocalStore
import pe.miradar.vecinal.data.Settings

/** Mantiene al teléfono suscrito a la zona donde está y a la de su casa. */
class ZoneSubscriptions(private val context: Context, private val store: LocalStore) {
    private val lock = Mutex()

    /** false si el APK se compiló sin los datos de Firebase. */
    val isAvailable: Boolean get() = FirebaseApp.getApps(context).isNotEmpty()

    suspend fun sync() = lock.withLock {
        if (!isAvailable) return@withLock
        val wanted = wantedZones(store.settings.value)
        val current = store.subscribedZones
        val messaging = FirebaseMessaging.getInstance()

        // Se anota cada zona al confirmarse: si se corta la red, el próximo
        // intento retoma desde ahí.
        (wanted - current).forEach { zone ->
            if (confirmed { messaging.subscribeToTopic(zone).await() }) {
                store.subscribedZones += zone
            }
        }
        (current - wanted).forEach { zone ->
            if (confirmed { messaging.unsubscribeFromTopic(zone).await() }) {
                store.subscribedZones -= zone
            }
        }
    }

    /** Firebase dio otro identificador: hay que volver a suscribirse a todo. */
    suspend fun resubscribe() {
        store.subscribedZones = emptySet()
        sync()
    }

    private suspend fun confirmed(action: suspend () -> Unit): Boolean = try {
        action()
        true
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Log.w("Zonas", "Firebase no confirmó la zona", error)
        false
    }

    companion object {
        fun wantedZones(settings: Settings): Set<String> =
            if (!settings.nearbyAlerts) {
                emptySet()
            } else {
                listOfNotNull(settings.lastPlace, settings.home).map(PanicZones::topicOf).toSet()
            }
    }
}
