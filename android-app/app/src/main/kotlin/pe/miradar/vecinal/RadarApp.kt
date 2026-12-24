package pe.miradar.vecinal

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.maplibre.android.MapLibre
import pe.miradar.vecinal.data.LocalStore
import pe.miradar.vecinal.data.PhotoPreparer
import pe.miradar.vecinal.data.RadarApi
import pe.miradar.vecinal.data.ReportSender
import pe.miradar.vecinal.location.LocationSource
import pe.miradar.vecinal.panic.PanicSender
import pe.miradar.vecinal.push.Notifications
import pe.miradar.vecinal.push.ZoneSubscriptions

class RadarApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val store by lazy { LocalStore(this) }
    val api by lazy { RadarApi(BuildConfig.API_URL, store) }
    val location by lazy { LocationSource(this) }
    val zones by lazy { ZoneSubscriptions(this, store) }
    val panic by lazy { PanicSender(scope, api, location, store) }
    val photos by lazy { PhotoPreparer(this) }
    val reportSender by lazy { ReportSender(this, api) }

    override fun onCreate() {
        super.onCreate()
        MapLibre.getInstance(this)
        Notifications.createChannels(this)
    }
}
