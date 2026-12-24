package pe.miradar.vecinal.data

import kotlinx.serialization.Serializable
import pe.miradar.vecinal.core.GeoPoint

@Serializable
data class District(
    val id: Int,
    val slug: String,
    val name: String,
    val province: String = "",
    val centerLat: Double? = null,
    val centerLng: Double? = null,
) {
    val center: GeoPoint?
        get() = if (centerLat != null && centerLng != null) GeoPoint(centerLat, centerLng) else null
}

@Serializable
data class User(
    val id: String,
    val name: String,
    val email: String,
    val sector: String = "",
    val districtId: Int? = null,
    val alias: String? = null,
    val vecinoId: Int? = null,
) {
    /** Lo único que ven los demás vecinos. */
    val publicName: String
        get() = alias?.takeIf { it.isNotBlank() }
            ?: vecinoId?.let { "Vecino $it" }
            // El servidor le asigna el número con su primer reporte.
            ?: "Vecino y un número"
}

@Serializable
data class Report(
    val id: String,
    val title: String,
    val description: String = "",
    val category: String,
    val status: String = "active",
    val latitude: Double,
    val longitude: Double,
    val address: String = "",
    val sector: String = "",
    val imageUrl: String? = null,
    val isAnonymous: Boolean = false,
    val authorName: String = "",
    val confirmedCount: Int = 0,
    val panicAlertId: Int? = null,
    val createdAt: String,
) {
    val place: GeoPoint get() = GeoPoint(latitude, longitude)
}

@Serializable
data class PanicAlert(
    val id: String,
    val type: String,
    val latitude: Double,
    val longitude: Double,
    val sector: String = "",
    val authorName: String = "",
    val createdAt: String,
    /** El servidor ya tenía esta alerta: fue un reintento. */
    val duplicate: Boolean = false,
    /** Firebase aceptó el aviso para los teléfonos cercanos. */
    val neighborsNotified: Boolean = false,
) {
    val place: GeoPoint get() = GeoPoint(latitude, longitude)
}

/** Un reporte listo para enviar. Se guarda en el teléfono si no hay señal. */
@Serializable
data class ReportDraft(
    val template: String,
    val category: String,
    val urgency: String,
    val details: String,
    val anonymous: Boolean,
    val place: GeoPoint,
    val districtId: Int,
    val sector: String,
    val photoPath: String? = null,
)

@Serializable
data class Registration(
    val name: String,
    val email: String,
    val password: String,
    val phone: String?,
    val sector: String,
    val district: String,
    val privacyConsent: Boolean,
)
