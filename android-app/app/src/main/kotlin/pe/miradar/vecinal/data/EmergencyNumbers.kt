package pe.miradar.vecinal.data

import androidx.annotation.DrawableRes
import pe.miradar.vecinal.R

data class EmergencyNumber(
    val name: String,
    val detail: String,
    val number: String,
    @param:DrawableRes val icon: Int,
)

/** https://www.gob.pe/institucion/munisanramon/contacto-y-numeros-de-emergencias */
private val SAN_RAMON = listOf(
    EmergencyNumber("Serenazgo San Ramón", "Seguridad ciudadana", "987577782", R.drawable.ic_siren),
    EmergencyNumber("Serenazgo San Ramón", "Segundo número", "953436859", R.drawable.ic_siren),
    EmergencyNumber("Comisaría San Ramón", "Policía del distrito", "957808341", R.drawable.ic_shield_check),
    EmergencyNumber("Bomberos San Ramón", "Compañía del distrito", "969811811", R.drawable.ic_flame),
)

/** https://www.gob.pe/547 */
private val NATIONAL = listOf(
    EmergencyNumber("Policía", "Central nacional, gratis", "105", R.drawable.ic_shield_check),
    EmergencyNumber("Bomberos", "Incendios y rescates", "116", R.drawable.ic_flame),
    EmergencyNumber("SAMU", "Ambulancia", "106", R.drawable.ic_heart_pulse),
    EmergencyNumber("Defensa Civil", "Huaicos e inundaciones", "115", R.drawable.ic_waves),
    EmergencyNumber("Línea 100", "Violencia familiar y sexual", "100", R.drawable.ic_venus),
)

fun emergencyNumbers(districtSlug: String?): List<EmergencyNumber> =
    (if (districtSlug == "san-ramon") SAN_RAMON else emptyList()) + NATIONAL

/** Celular de serenazgo, el único que puede recibir un SMS con la ubicación. */
fun serenazgoMobile(districtSlug: String?): String? =
    SAN_RAMON.first().number.takeIf { districtSlug == "san-ramon" }
