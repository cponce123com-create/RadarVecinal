package pe.miradar.vecinal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pe.miradar.vecinal.data.REPORT_TEMPLATES
import pe.miradar.vecinal.data.RESERVED_CATEGORIES
import pe.miradar.vecinal.data.searchTemplates

class CatalogTest {
    @Test
    fun `encuentra plantillas como las escribe un vecino`() {
        assertEquals("No pasó el camión de basura", searchTemplates("camion basura").first().title)
        assertTrue(searchTemplates("DISCOTECA").any { it.category == "noise" })
        assertTrue(searchTemplates("ladron").any { it.category == "robbery" })
        assertTrue(searchTemplates("xyz").isEmpty())
    }

    @Test
    fun `las categorias coinciden con las que acepta el servidor`() {
        val accepted = setOf(
            "robbery", "fight", "suspicious", "water_cut", "garbage", "informal_commerce", "noise",
            "missing_person", "fire", "medical_emergency", "prostitution", "drug_point", "bar_trouble",
            "other", "lost_pet", "power_outage", "street_damage", "stray_dogs", "flooding",
        )
        assertEquals(accepted, REPORT_TEMPLATES.map { it.category }.toSet())
        assertTrue(REPORT_TEMPLATES.all { it.urgency in setOf("low", "medium", "high", "critical") })
        assertEquals(REPORT_TEMPLATES.size, REPORT_TEMPLATES.distinctBy { it.title }.size)
    }

    @Test
    fun `toda denuncia reservada es anonima`() {
        val reserved = REPORT_TEMPLATES.filter { it.category in RESERVED_CATEGORIES }
        assertTrue(reserved.isNotEmpty() && reserved.all { it.anonymousByDefault })
    }
}
