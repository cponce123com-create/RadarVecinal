package pe.miradar.vecinal.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import androidx.core.content.ContextCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import pe.miradar.vecinal.core.GeoPoint

class LocationSource(private val context: Context) {
    private val client = LocationServices.getFusedLocationProviderClient(context)

    val hasPermission: Boolean
        get() = PERMISSIONS.any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }

    /** Dónde está el teléfono ahora, o null si no se puede saber. */
    @SuppressLint("MissingPermission")
    suspend fun current(): GeoPoint? {
        if (!hasPermission) return null
        val cancellation = CancellationTokenSource()
        return try {
            val request = CurrentLocationRequest.Builder()
                .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
                .setMaxUpdateAgeMillis(MAX_AGE_MS)
                .build()
            val location: Location? = withTimeoutOrNull(TIMEOUT_MS) {
                client.getCurrentLocation(request, cancellation.token).await()
            }
            location?.let { GeoPoint(it.latitude, it.longitude) }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // Sin servicios de Google o con la ubicación apagada.
            null
        } finally {
            cancellation.cancel()
        }
    }

    companion object {
        val PERMISSIONS = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
        private const val MAX_AGE_MS = 15_000L
        private const val TIMEOUT_MS = 12_000L
    }
}
