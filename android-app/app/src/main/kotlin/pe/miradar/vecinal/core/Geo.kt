package pe.miradar.vecinal.core

import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.serialization.Serializable

@Serializable
data class GeoPoint(val latitude: Double, val longitude: Double) {

    /** Distancia en metros (haversine). */
    fun distanceTo(other: GeoPoint): Double {
        val dLat = Math.toRadians(other.latitude - latitude)
        val dLng = Math.toRadians(other.longitude - longitude)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(latitude)) * cos(Math.toRadians(other.latitude)) *
            sin(dLng / 2).pow(2)
        return 2 * EARTH_RADIUS_M * asin(sqrt(a))
    }

    /** Enlace que abre cualquier app de mapas, para mandar por SMS. */
    fun mapsLink(): String =
        String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", latitude, longitude)

    private companion object {
        const val EARTH_RADIUS_M = 6_371_000.0
    }
}

/** "a pocos metros", "a 350 m", "a 1.4 km". */
fun formatDistance(meters: Double): String = when {
    meters < 50 -> "a pocos metros"
    meters < 995 -> "a ${(meters / 10).roundToInt() * 10} m"
    else -> String.format(Locale.US, "a %.1f km", meters / 1000)
}
