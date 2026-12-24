package pe.miradar.vecinal.push

import kotlin.math.floor
import pe.miradar.vecinal.core.GeoPoint

/**
 * Zonas de ~1.1 km para recibir alertas cercanas.
 *
 * El teléfono calcula su zona y se suscribe solo; el servidor no se entera de
 * dónde está. Debe dar EXACTAMENTE lo mismo que `zoneTopic` en
 * artifacts/api-server/src/lib/panicZones.ts.
 */
object PanicZones {
    private const val CELLS_PER_DEGREE = 100

    fun topicOf(point: GeoPoint): String {
        val row = floor((point.latitude + 90) * CELLS_PER_DEGREE).toInt()
        val column = floor((point.longitude + 180) * CELLS_PER_DEGREE).toInt()
        return "panico-$row-$column"
    }
}
