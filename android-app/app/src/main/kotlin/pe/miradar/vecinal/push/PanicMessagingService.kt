package pe.miradar.vecinal.push

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.launch
import pe.miradar.vecinal.RadarApp

class PanicMessagingService : FirebaseMessagingService() {
    private val app get() = application as RadarApp

    override fun onMessageReceived(message: RemoteMessage) {
        val notice = PanicNotice.from(message.data) ?: return
        val settings = app.store.settings.value
        if (!settings.nearbyAlerts || app.panic.sentHere(notice.place)) return
        val distance = notice.distanceWithin(listOfNotNull(settings.lastPlace, settings.home)) ?: return
        Notifications.panicNearby(this, notice, distance)
    }

    override fun onNewToken(token: String) {
        app.scope.launch { app.zones.resubscribe() }
    }
}
