package pe.miradar.vecinal.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pe.miradar.vecinal.MainViewModel
import pe.miradar.vecinal.R
import pe.miradar.vecinal.core.GeoPoint
import pe.miradar.vecinal.data.PanicType
import pe.miradar.vecinal.data.serenazgoMobile
import pe.miradar.vecinal.panic.PanicState

private val Ink = Color(0xFF1A0507)

/** Siempre oscura y con poco texto: se usa con miedo, de noche y con prisa. */
@Composable
fun PanicScreen(viewModel: MainViewModel, onClose: () -> Unit) {
    val state by viewModel.panic.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.wakeServer() }
    LightSystemIcons()

    val close = {
        viewModel.cancelPanic()
        onClose()
    }
    BackHandler(onBack = close)

    Surface(Modifier.fillMaxSize(), color = Ink, contentColor = Color.White) {
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (val current = state) {
                PanicState.Idle -> ChooseType(viewModel, session != null, close)
                is PanicState.Countdown -> Countdown(current, viewModel::cancelPanic)
                is PanicState.Sending -> Sending(current, viewModel, close)
                is PanicState.Sent -> Sent(current, viewModel, session != null, close)
                is PanicState.Failed -> Failed(current, viewModel, close)
            }
        }
    }
}

/** La hora y la batería en blanco mientras esta pantalla oscura está visible. */
@Composable
private fun LightSystemIcons() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        val before = bars.isAppearanceLightStatusBars
        bars.isAppearanceLightStatusBars = false
        onDispose { bars.isAppearanceLightStatusBars = before }
    }
}

@Composable
private fun ColumnScope.ChooseType(viewModel: MainViewModel, hasAccount: Boolean, onClose: () -> Unit) {
    var chosenRadius by remember { mutableStateOf<Int?>(null) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "¿Qué está pasando?",
            Modifier.weight(1f),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        IconButton(onClose) { AppIcon(R.drawable.ic_x, "Cerrar") }
    }
    Text("Toca una opción. Tendrás 3 segundos para cancelar.", color = Color.White.copy(alpha = 0.8f))

    PanicType.entries.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEach { type ->
                Button(
                    onClick = { viewModel.startPanic(type, chosenRadius ?: type.defaultRadiusM) },
                    modifier = Modifier.weight(1f).heightIn(min = 112.dp),
                    shape = MaterialTheme.shapes.large,
                    colors = ButtonDefaults.buttonColors(PanicRed, Color.White),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppIcon(type.icon, null, size = 34.dp)
                        Text(
                            type.label,
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }

    Text("Avisar a los vecinos a", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RadiusChoice("Automático", chosenRadius == null) { chosenRadius = null }
        RadiusChoice("1 km", chosenRadius == 1000) { chosenRadius = 1000 }
        RadiusChoice("2 km", chosenRadius == 2000) { chosenRadius = 2000 }
    }
    if (!hasAccount) {
        Text(
            "Sin cuenta, la alerta llega a la central pero no suena en los teléfonos de los vecinos.",
            color = Color.White.copy(alpha = 0.8f),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    CallButtons(viewModel, null, null)
}

@Composable
private fun RadiusChoice(label: String, selected: Boolean, onClick: () -> Unit) = OutlinedButton(
    onClick,
    colors = ButtonDefaults.outlinedButtonColors(
        containerColor = if (selected) Color.White else Color.Transparent,
        contentColor = if (selected) Ink else Color.White,
    ),
) { Text(label) }

@Composable
private fun Countdown(state: PanicState.Countdown, onCancel: () -> Unit) {
    Spacer(Modifier.size(24.dp))
    Text(
        state.type.label,
        Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.headlineMedium,
        textAlign = TextAlign.Center,
    )
    Pulse {
        Text(
            "${state.seconds}",
            Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            fontSize = 96.sp,
            fontWeight = FontWeight.Bold,
        )
    }
    WhiteButton("Cancelar", R.drawable.ic_x, onCancel)
}

@Composable
private fun Sending(state: PanicState.Sending, viewModel: MainViewModel, onCancel: () -> Unit) {
    Pulse { AppIcon(R.drawable.ic_siren, null, size = 72.dp) }
    Headline(if (state.slow) "Seguimos intentando" else "Enviando tu alerta")
    if (state.slow) {
        Text(
            "La señal o el servidor están lentos. No esperes: llama ahora. La app sigue intentando.",
            style = MaterialTheme.typography.bodyLarge,
        )
        CallButtons(viewModel, state.type, state.place)
    }
    QuietButton("Cancelar el envío", onCancel)
}

@Composable
private fun Sent(state: PanicState.Sent, viewModel: MainViewModel, hasAccount: Boolean, onClose: () -> Unit) {
    Box(Modifier.fillMaxWidth(), Alignment.Center) {
        Box(Modifier.size(96.dp).background(Color(0xFF2B8A3E), CircleShape), Alignment.Center) {
            AppIcon(R.drawable.ic_check, null, size = 52.dp)
        }
    }
    Headline("Alerta registrada")
    Text(
        "Tu ubicación ya aparece en el panel de tu distrito. " + when {
            state.alert.neighborsNotified -> "También avisamos a los vecinos cercanos que tienen la app."
            state.alert.duplicate -> "Esta alerta ya estaba registrada."
            !hasAccount -> "No se avisó a los vecinos porque no iniciaste sesión."
            else -> "No se pudo avisar a los teléfonos de los vecinos."
        },
        style = MaterialTheme.typography.bodyLarge,
    )
    Text(
        "No persigas ni enfrentes a nadie. Si estás en peligro, llama: la app no confirma que alguien ya vaya en camino.",
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.SemiBold,
    )
    CallButtons(viewModel, state.type, state.place)
    QuietButton("Cerrar", onClose)
}

@Composable
private fun Failed(state: PanicState.Failed, viewModel: MainViewModel, onClose: () -> Unit) {
    Headline("La alerta NO se envió")
    Text(state.reason, style = MaterialTheme.typography.bodyLarge)
    CallButtons(viewModel, state.type, state.place)
    QuietButton("Intentar de nuevo", viewModel::cancelPanic)
    QuietButton("Cerrar", onClose)
}

/** Respaldo que no depende de internet ni del servidor. */
@Composable
private fun CallButtons(viewModel: MainViewModel, type: PanicType?, place: GeoPoint?) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val serenazgo = serenazgoMobile(settings.district?.slug)

    if (serenazgo != null) {
        WhiteButton("Llamar a serenazgo", R.drawable.ic_phone) { context.dial(serenazgo) }
    }
    WhiteButton("Llamar a la Policía (105)", R.drawable.ic_phone) { context.dial("105") }

    val recipients = listOfNotNull(serenazgo, settings.trustedPhone)
    if (type != null && place != null && recipients.isNotEmpty()) {
        WhiteButton("Enviar mi ubicación por SMS", R.drawable.ic_message_square_text) {
            context.composeSms(
                recipients,
                "EMERGENCIA: ${type.label}. Estoy aquí: ${place.mapsLink()} (enviado desde Radar Vecinal)",
            )
        }
    }
}

@Composable
private fun WhiteButton(text: String, icon: Int, onClick: () -> Unit) =
    BigButton(text, onClick, icon = icon, colors = ButtonDefaults.buttonColors(Color.White, Ink))

@Composable
private fun QuietButton(text: String, onClick: () -> Unit) = OutlinedButton(
    onClick,
    Modifier.fillMaxWidth().heightIn(min = 52.dp),
    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)),
    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
) { Text(text, style = MaterialTheme.typography.titleMedium) }

@Composable
private fun Headline(text: String) = Text(
    text,
    Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Assertive },
    style = MaterialTheme.typography.headlineMedium,
    fontWeight = FontWeight.Bold,
    textAlign = TextAlign.Center,
)

@Composable
private fun Pulse(content: @Composable () -> Unit) {
    val transition = rememberInfiniteTransition(label = "pulso")
    val spread by transition.animateFloat(
        0f, 1f, infiniteRepeatable(tween(1000), RepeatMode.Restart), label = "onda",
    )
    Box(Modifier.fillMaxWidth().heightIn(min = 260.dp), Alignment.Center) {
        Box(
            Modifier.size(180.dp)
                .graphicsLayer {
                    scaleX = 1f + spread * 0.4f
                    scaleY = 1f + spread * 0.4f
                    alpha = 1f - spread
                }
                .border(4.dp, PanicRed, CircleShape),
        )
        Box(Modifier.size(180.dp).background(PanicRed, CircleShape), Alignment.Center) { content() }
    }
}
