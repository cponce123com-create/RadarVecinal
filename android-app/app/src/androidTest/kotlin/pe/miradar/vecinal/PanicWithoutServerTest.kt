package pe.miradar.vecinal

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Empieza con el servidor apagado; `recorrido.sh` lo enciende a medio camino.
 * Corre después de NeighborJourneyTest, que deja la cuenta y el distrito.
 */
@RunWith(AndroidJUnit4::class)
class PanicWithoutServerTest {
    @get:Rule(order = 0) val permissions = grantPermissions()
    @get:Rule(order = 1) val app = createAndroidComposeRule<MainActivity>()

    @Test
    fun offersToCallAndKeepsTrying() {
        app.tap("Pánico")
        app.tap("Pelea o agresión")
        app.waitFor("Seguimos intentando", seconds = 40)
        app.waitFor("Llamar a serenazgo")
        app.waitFor("Enviar mi ubicación por SMS")
        app.shoot("14-sin-servidor")
        app.waitFor("Alerta registrada", seconds = 120)
        app.shoot("15-llego-al-volver")
    }
}
