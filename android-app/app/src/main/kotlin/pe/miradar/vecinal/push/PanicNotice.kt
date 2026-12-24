package pe.miradar.vecinal.push

import pe.miradar.vecinal.core.GeoPoint
import pe.miradar.vecinal.core.formatDistance

/** Aviso de pánico recibido por Firebase. */
data class PanicNotice(
    val alertId: String,
    val title: String,
    val body: String,
    val place: GeoPoint,
    val radiusM: Double,
) {
    /**
     * Distancia al vecino más cercana entre sus lugares (donde abrió la app por
     * última vez y su casa), o null si ninguno cae dentro del radio. La zona de
     * Firebase es un cuadrado más grande que el círculo, por eso se mide aquí.
     */
    fun distanceWithin(places: List<GeoPoint>): Double? =
        places.minOfOrNull { it.distanceTo(place) }?.takeIf { it <= radiusM }

    fun textFor(distance: Double): String =
        "${formatDistance(distance).replaceFirstChar { it.uppercase() }} · $body"

    companion object {
        fun from(data: Map<String, String>): PanicNotice? {
            if (data["type"] != "panic_alert") return null
            return PanicNotice(
                alertId = data["alertId"] ?: return null,
                title = data["title"] ?: "Emergencia cerca de ti",
                body = data["body"].orEmpty(),
                place = GeoPoint(
                    data["latitude"]?.toDoubleOrNull() ?: return null,
                    data["longitude"]?.toDoubleOrNull() ?: return null,
                ),
                radiusM = data["radiusM"]?.toDoubleOrNull() ?: return null,
            )
        }
    }
}
