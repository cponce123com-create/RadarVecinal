package pe.miradar.vecinal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pe.miradar.vecinal.core.GeoPoint
import pe.miradar.vecinal.core.formatDistance
import pe.miradar.vecinal.data.Settings
import pe.miradar.vecinal.push.PanicNotice
import pe.miradar.vecinal.push.PanicZones
import pe.miradar.vecinal.push.ZoneSubscriptions

class PanicTest {
    private val plaza = GeoPoint(-11.1223, -75.356)

    private fun north(meters: Double) = plaza.copy(latitude = plaza.latitude + meters / 111_195)

    private fun notice(radius: String = "1000") = PanicNotice.from(
        mapOf(
            "type" to "panic_alert",
            "alertId" to "7",
            "title" to "Robo cerca de ti",
            "body" to "Centro.",
            "latitude" to "-11.1223",
            "longitude" to "-75.356",
            "radiusM" to radius,
        ),
    )

    // Los mismos valores que comprueba el servidor en panic-zones.test.ts.
    @Test
    fun `calcula la misma zona que el servidor`() {
        assertEquals("panico-7887-10464", PanicZones.topicOf(plaza))
        assertEquals("panico-7795-10302", PanicZones.topicOf(GeoPoint(-12.0433, -76.9719)))
    }

    @Test
    fun `avisa solo dentro del radio exacto`() {
        assertNotNull(notice()!!.distanceWithin(listOf(north(950.0))))
        assertNull(notice()!!.distanceWithin(listOf(north(1050.0))))
        assertNotNull(notice("2000")!!.distanceWithin(listOf(north(1050.0))))
    }

    @Test
    fun `cuenta la casa aunque el vecino este lejos`() {
        val distance = notice()!!.distanceWithin(listOf(north(9000.0), north(300.0)))!!
        assertEquals(300.0, distance, 5.0)
        assertTrue(notice()!!.textFor(distance).startsWith("A 300 m"))
    }

    @Test
    fun `escribe la distancia como la diria un vecino`() {
        assertEquals("a pocos metros", formatDistance(3.0))
        assertEquals("a 350 m", formatDistance(352.0))
        assertEquals("a 1.0 km", formatDistance(998.0))
        assertEquals("a 1.4 km", formatDistance(1_420.0))
    }

    @Test
    fun `sin lugares conocidos o con datos incompletos no avisa`() {
        assertNull(notice()!!.distanceWithin(emptyList()))
        assertNull(PanicNotice.from(mapOf("type" to "panic_alert", "alertId" to "7")))
        assertNull(PanicNotice.from(mapOf("type" to "municipal_message")))
    }

    @Test
    fun `apagar los avisos deja todas las zonas`() {
        val settings = Settings(lastPlace = plaza, home = GeoPoint(-11.05, -75.33))
        assertEquals(2, ZoneSubscriptions.wantedZones(settings).size)
        assertTrue(ZoneSubscriptions.wantedZones(settings.copy(nearbyAlerts = false)).isEmpty())
    }
}
