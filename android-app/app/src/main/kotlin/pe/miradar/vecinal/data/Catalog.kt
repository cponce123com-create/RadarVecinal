package pe.miradar.vecinal.data

import androidx.annotation.DrawableRes
import java.text.Normalizer
import pe.miradar.vecinal.R

/** Categorías que solo ve la autoridad del distrito y nunca salen en el mapa. */
val RESERVED_CATEGORIES = setOf("drug_point", "prostitution", "bar_trouble", "informal_commerce")

enum class ReportGroup(val label: String, @param:DrawableRes val icon: Int) {
    SERVICES("Agua, luz y basura", R.drawable.ic_droplets),
    NOISE("Bulla", R.drawable.ic_volume_2),
    SAFETY("Seguridad", R.drawable.ic_shield_alert),
    HIDDEN("Lugares clandestinos", R.drawable.ic_eye_off),
    STREET("Calles y pistas", R.drawable.ic_construction),
    PEOPLE("Personas y animales", R.drawable.ic_paw_print),
    DANGER("Fuego, salud y desastres", R.drawable.ic_flame),
}

data class ReportTemplate(
    val title: String,
    val category: String,
    val urgency: String,
    val group: ReportGroup,
    val keywords: String = "",
) {
    val isReserved: Boolean get() = category in RESERVED_CATEGORIES

    /** Quien denuncia inseguridad o bulla suele temer que lo identifiquen. */
    val anonymousByDefault: Boolean
        get() = isReserved || group == ReportGroup.SAFETY || group == ReportGroup.NOISE
}

val REPORT_TEMPLATES: List<ReportTemplate> = listOf(
    ReportTemplate("No pasó el camión de basura", "garbage", "low", ReportGroup.SERVICES, "recolector recojo"),
    ReportTemplate("Basura acumulada", "garbage", "low", ReportGroup.SERVICES, "desmonte botadero"),
    ReportTemplate("No hay agua", "water_cut", "medium", ReportGroup.SERVICES, "corte falta"),
    ReportTemplate("Fuga de agua o tubería rota", "water_cut", "medium", ReportGroup.SERVICES, "cañeria desague"),
    ReportTemplate("No hay luz", "power_outage", "high", ReportGroup.SERVICES, "corte apagon electricidad"),
    ReportTemplate("Poste sin alumbrado", "power_outage", "medium", ReportGroup.SERVICES, "foco oscuro"),
    ReportTemplate("Cable eléctrico caído", "power_outage", "critical", ReportGroup.SERVICES, "peligro"),

    ReportTemplate("Discoteca o bar con bulla", "noise", "medium", ReportGroup.NOISE, "ruido musica local"),
    ReportTemplate("Fiesta ruidosa", "noise", "medium", ReportGroup.NOISE, "bulla musica vecino"),
    ReportTemplate("Otros ruidos molestos", "noise", "low", ReportGroup.NOISE, "bulla obra taller"),

    ReportTemplate("Robo o asalto a una persona", "robbery", "critical", ReportGroup.SAFETY, "celular arrebato arma ladron"),
    ReportTemplate("Robo a casa o negocio", "robbery", "high", ReportGroup.SAFETY, "tienda bodega vivienda"),
    ReportTemplate("Robo de moto o carro", "robbery", "high", ReportGroup.SAFETY, "vehiculo mototaxi autopartes"),
    ReportTemplate("Pelea en la calle", "fight", "high", ReportGroup.SAFETY, "riña bronca golpes"),
    ReportTemplate("Violencia familiar", "fight", "critical", ReportGroup.SAFETY, "maltrato mujer niño golpes"),
    ReportTemplate("Persona o vehículo sospechoso", "suspicious", "medium", ReportGroup.SAFETY, "merodeando raro"),

    ReportTemplate("Venta de drogas", "drug_point", "critical", ReportGroup.HIDDEN, "microcomercializacion"),
    ReportTemplate("Fumadero o consumo de drogas", "drug_point", "high", ReportGroup.HIDDEN, "fumar"),
    ReportTemplate("Bar o cantina clandestina", "bar_trouble", "high", ReportGroup.HIDDEN, "licor trago"),
    ReportTemplate("Prostíbulo clandestino", "prostitution", "high", ReportGroup.HIDDEN, "trata"),
    ReportTemplate("Comercio ilícito", "informal_commerce", "medium", ReportGroup.HIDDEN, "robado contrabando"),

    ReportTemplate("Hueco o pista dañada", "street_damage", "low", ReportGroup.STREET, "bache asfalto"),
    ReportTemplate("Vereda rota", "street_damage", "low", ReportGroup.STREET, "peaton"),
    ReportTemplate("Semáforo malogrado", "street_damage", "medium", ReportGroup.STREET, "transito"),

    ReportTemplate("Persona extraviada", "missing_person", "critical", ReportGroup.PEOPLE, "desaparecido niño anciano menor"),
    ReportTemplate("Mascota perdida", "lost_pet", "medium", ReportGroup.PEOPLE, "perro gato"),
    ReportTemplate("Perros agresivos", "stray_dogs", "medium", ReportGroup.PEOPLE, "jauria callejeros mordida"),

    ReportTemplate("Incendio", "fire", "critical", ReportGroup.DANGER, "fuego quema humo"),
    ReportTemplate("Accidente de tránsito", "medical_emergency", "high", ReportGroup.DANGER, "choque atropello"),
    ReportTemplate("Persona herida o enferma", "medical_emergency", "critical", ReportGroup.DANGER, "ambulancia desmayo"),
    ReportTemplate("Inundación o huaico", "flooding", "critical", ReportGroup.DANGER, "lluvia desborde rio"),
    ReportTemplate("Otro problema", "other", "medium", ReportGroup.STREET),
)

/** Busca por título y palabras clave, sin importar tildes ni mayúsculas. */
fun searchTemplates(query: String): List<ReportTemplate> {
    val words = query.plain().split(' ').filter { it.isNotBlank() }
    if (words.isEmpty()) return REPORT_TEMPLATES
    return REPORT_TEMPLATES.filter { template ->
        val text = "${template.title} ${template.keywords}".plain()
        words.all { it in text }
    }
}

private fun String.plain(): String =
    Normalizer.normalize(lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

data class CategoryStyle(val label: String, @param:DrawableRes val icon: Int, val color: Long)

private val CATEGORY_STYLES = mapOf(
    "robbery" to CategoryStyle("Robo", R.drawable.ic_shield_alert, 0xFFD32029),
    "fight" to CategoryStyle("Pelea", R.drawable.ic_swords, 0xFFE8590C),
    "suspicious" to CategoryStyle("Sospechoso", R.drawable.ic_user_search, 0xFFB08900),
    "water_cut" to CategoryStyle("Agua", R.drawable.ic_droplets, 0xFF1C7ED6),
    "garbage" to CategoryStyle("Basura", R.drawable.ic_trash_2, 0xFF5F6B7A),
    "noise" to CategoryStyle("Bulla", R.drawable.ic_volume_2, 0xFF9C36B5),
    "missing_person" to CategoryStyle("Extraviado", R.drawable.ic_user_search, 0xFFD6336C),
    "fire" to CategoryStyle("Incendio", R.drawable.ic_flame, 0xFFD32029),
    "medical_emergency" to CategoryStyle("Salud", R.drawable.ic_heart_pulse, 0xFF0CA678),
    "lost_pet" to CategoryStyle("Mascota", R.drawable.ic_paw_print, 0xFFD6336C),
    "power_outage" to CategoryStyle("Luz", R.drawable.ic_lightbulb, 0xFFB08900),
    "street_damage" to CategoryStyle("Pista", R.drawable.ic_construction, 0xFF8D5524),
    "stray_dogs" to CategoryStyle("Perros", R.drawable.ic_dog, 0xFF8D5524),
    "flooding" to CategoryStyle("Inundación", R.drawable.ic_waves, 0xFF1C7ED6),
    "drug_point" to CategoryStyle("Drogas", R.drawable.ic_pill, 0xFF5C940D),
    "bar_trouble" to CategoryStyle("Bar", R.drawable.ic_glass_water, 0xFFB08900),
    "prostitution" to CategoryStyle("Local", R.drawable.ic_house, 0xFFD6336C),
    "informal_commerce" to CategoryStyle("Comercio", R.drawable.ic_store, 0xFF7048E8),
)

private val OTHER_STYLE = CategoryStyle("Otro", R.drawable.ic_circle_help, 0xFF5F6B7A)

fun categoryStyle(category: String): CategoryStyle = CATEGORY_STYLES[category] ?: OTHER_STYLE

enum class PanicType(
    val key: String,
    val label: String,
    @param:DrawableRes val icon: Int,
    val defaultRadiusM: Int,
) {
    ROBBERY("robbery", "Robo", R.drawable.ic_shield_alert, 2000),
    FIGHT("fight", "Pelea o agresión", R.drawable.ic_swords, 1000),
    MEDICAL("medical", "Emergencia médica", R.drawable.ic_heart_pulse, 1000),
    FIRE("fire", "Incendio", R.drawable.ic_flame, 1000),
    MISSING("missing_person", "Persona extraviada", R.drawable.ic_user_search, 2000),
    OTHER("other", "Otra emergencia", R.drawable.ic_triangle_alert, 1000);

    companion object {
        fun of(key: String): PanicType = entries.firstOrNull { it.key == key } ?: OTHER
    }
}
