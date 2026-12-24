package pe.miradar.vecinal

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Recorrido completo contra un servidor real; ver e2e/recorrido.sh. */
@RunWith(AndroidJUnit4::class)
class NeighborJourneyTest {
    @get:Rule(order = 0) val permissions = grantPermissions()
    @get:Rule(order = 1) val app = createAndroidComposeRule<MainActivity>()

    @Test
    fun registerReportAndPanic() {
        app.waitFor("San Ramón", seconds = 60)
        app.shoot("1-mapa", settleMs = 12_000)

        app.tap("Cuenta")
        app.scrollAndTap("No tengo cuenta: crear una")
        app.fill("Nombre y apellido", "Juana Prueba Quispe")
        app.fill("Correo", "juana@prueba.pe")
        app.fill("Contraseña", "Prueba123x")
        app.fill("Celular", "987654321")
        app.onAllNodes(isToggleable()).onFirst().performScrollTo().performClick()
        app.shoot("2-registro")
        app.scrollAndTap("Crear mi cuenta")
        app.waitFor("Nombre en clave")
        app.shoot("3-cuenta")

        app.tap("Mapa")
        app.tap("Reportar")
        app.waitFor("¿Qué quieres reportar?")
        app.shoot("4-plantillas")
        app.tap("No pasó el camión de basura")
        app.waitFor("Reportar como anónimo")
        app.shoot("5-detalles", settleMs = 6_000)
        app.scrollAndTap("Enviar reporte")
        app.waitFor("Reporte enviado")
        app.tap("Listo")

        app.tap("Reportar")
        app.onNode(hasSetTextAction()).performTextInput("fumadero")
        app.tap("Fumadero o consumo de drogas")
        app.waitFor("Denuncia protegida")
        app.shoot("6-denuncia-protegida", settleMs = 6_000)
        app.scrollAndTap("Enviar reporte")
        app.waitFor("No aparecerá en el mapa")
        app.shoot("7-enviado")
        app.tap("Listo")

        app.tap("Pánico")
        app.waitFor("¿Qué está pasando?")
        app.shoot("8-panico")
        app.tap("Robo")
        app.waitFor("Cancelar")
        app.shoot("9-cuenta-atras", settleMs = 700)
        app.waitFor("Alerta registrada", seconds = 40)
        app.shoot("10-alerta-registrada")
        app.onNodeWithContentDescription("Volver").assertDoesNotExist()
        app.scrollAndTap("Cerrar")

        app.tap("Avisos")
        app.waitFor("No pasó el camión de basura", seconds = 45)
        app.waitFor("Emergencia: Robo")
        app.onAllNodes(hasText("Fumadero", substring = true))
            .fetchSemanticsNodes().let { check(it.isEmpty()) { "La denuncia reservada se ve en los avisos" } }
        app.shoot("11-avisos")

        app.tap("Llamar")
        app.shoot("12-llamar")
        app.tap("Mapa")
        val map = app.shoot("13-mapa-con-alerta", settleMs = 8_000)
        check(map.countOnMap(0xFFD32029.toInt()) > 50) { "La alerta no se dibuja en el mapa" }
    }
}
