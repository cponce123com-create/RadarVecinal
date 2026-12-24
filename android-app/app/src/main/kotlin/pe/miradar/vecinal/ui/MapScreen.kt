package pe.miradar.vecinal.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import pe.miradar.vecinal.MainViewModel
import pe.miradar.vecinal.Neighborhood
import pe.miradar.vecinal.R
import pe.miradar.vecinal.core.formatDistance
import pe.miradar.vecinal.core.timeAgo
import pe.miradar.vecinal.data.PanicAlert
import pe.miradar.vecinal.data.PanicType
import pe.miradar.vecinal.data.Report
import pe.miradar.vecinal.data.categoryStyle
import pe.miradar.vecinal.location.LocationSource
import pe.miradar.vecinal.push.Notifications

private const val NEARBY_M = 2000

@Composable
fun MapScreen(
    viewModel: MainViewModel,
    focus: CameraTarget?,
    onReport: () -> Unit,
    onPanic: () -> Unit,
) {
    val neighborhood by viewModel.neighborhood.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var target by remember { mutableStateOf(focus) }
    var openReport by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(focus) { focus?.let { target = it } }
    // La primera vez se centra donde está el vecino o, si no se sabe, en su distrito.
    LaunchedEffect(neighborhood.here, settings.district) {
        if (focus == null) {
            (neighborhood.here ?: settings.district?.center)?.let { target = CameraTarget(it) }
        }
    }

    Box(Modifier.fillMaxSize()) {
        RadarMap(
            target = target,
            modifier = Modifier.fillMaxSize(),
            pins = remember(neighborhood.reports, neighborhood.alerts) { neighborhood.pins() },
            here = neighborhood.here,
            bottomInset = 88.dp,
            onPinClick = { openReport = it },
        )

        Column(
            Modifier.statusBarsPadding().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DistrictPill(settings.district?.name, neighborhood.loading)
            neighborhood.nearestAlert(viewModel::isOwn)?.let { (alert, distance) ->
                AlertBanner(alert, distance) { target = CameraTarget(alert.place, 16.0) }
            }
            neighborhood.problem?.let { Notice(it, R.drawable.ic_wifi_off, isProblem = true) }
            PermissionCard(viewModel)
        }

        Column(
            Modifier.align(Alignment.BottomCenter).padding(12.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            neighborhood.here?.let { here ->
                Surface(
                    onClick = { target = CameraTarget(here, 15.5) },
                    shape = CircleShape,
                    shadowElevation = 4.dp,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) { AppIcon(R.drawable.ic_locate_fixed, "Ir a mi ubicación", Modifier.padding(14.dp)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigButton(
                    "Reportar",
                    onReport,
                    Modifier.weight(1f).heightIn(min = 64.dp),
                    icon = R.drawable.ic_plus,
                )
                BigButton(
                    "Pánico",
                    onPanic,
                    Modifier.weight(1f).heightIn(min = 64.dp),
                    icon = R.drawable.ic_siren,
                    colors = ButtonDefaults.buttonColors(PanicRed, Color.White),
                )
            }
        }
    }

    neighborhood.reports.firstOrNull { it.id == openReport }?.let { report ->
        ReportSheet(report, neighborhood, viewModel) { openReport = null }
    }
}

private fun Neighborhood.pins(): List<MapPin> =
    reports.filter { it.panicAlertId == null && it.status != "resolved" && it.status != "archived" }
        .map { MapPin(it.id, it.place, categoryStyle(it.category).color) } +
        alerts.map { alert ->
            // El reporte espejo de la alerta tiene los detalles que muestra la hoja.
            val mirror = reports.firstOrNull { it.panicAlertId?.toString() == alert.id }
            MapPin(mirror?.id ?: "alerta-${alert.id}", alert.place, 0xFFD32029, urgent = true)
        }

private fun Neighborhood.nearestAlert(isOwn: (PanicAlert) -> Boolean): Pair<PanicAlert, Double>? {
    val me = here ?: return null
    return alerts.filterNot(isOwn).map { it to me.distanceTo(it.place) }
        .filter { (_, distance) -> distance <= NEARBY_M }
        .minByOrNull { (_, distance) -> distance }
}

@Composable
private fun DistrictPill(district: String?, loading: Boolean) {
    Surface(
        shape = CircleShape,
        shadowElevation = 4.dp,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            if (loading) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                AppIcon(R.drawable.ic_map_pin, null, tint = MaterialTheme.colorScheme.primary, size = 18.dp)
            }
            Text(
                district ?: "Buscando tu distrito",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun AlertBanner(alert: PanicAlert, distance: Double, onClick: () -> Unit) {
    val type = PanicType.of(alert.type)
    Surface(
        onClick,
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = PanicRed,
        contentColor = Color.White,
        shadowElevation = 6.dp,
    ) {
        Row(
            Modifier.padding(14.dp),
            Arrangement.spacedBy(12.dp),
            Alignment.CenterVertically,
        ) {
            AppIcon(type.icon, null, size = 28.dp)
            Column {
                Text(
                    "${type.label} ${formatDistance(distance)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "${timeAgo(alert.createdAt)}. Observa desde lejos, no te acerques.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

/** Pide un permiso a la vez y explica para qué sirve. */
@Composable
private fun PermissionCard(viewModel: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var hasLocation by remember { mutableStateOf(viewModel.hasLocationPermission) }
    var askedLocation by remember { mutableStateOf(false) }
    var canNotify by remember { mutableStateOf(Notifications.isAllowed(context)) }
    var askedNotify by remember { mutableStateOf(false) }

    val askLocation = rememberLauncherForActivityResult(RequestMultiplePermissions()) { result ->
        askedLocation = true
        hasLocation = result.values.any { it }
        if (hasLocation) scope.launch { viewModel.arrive() }
    }
    val askNotify = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        askedNotify = true
        canNotify = granted
    }

    if (!hasLocation) {
        Notice(
            if (askedLocation) {
                "Sin tu ubicación, el botón de pánico no puede decir dónde estás. Actívala en Ajustes > Aplicaciones > Radar Vecinal > Permisos."
            } else {
                "Activa tu ubicación para ver lo que pasa cerca y para que el botón de pánico diga dónde estás. Solo se usa con la app abierta."
            },
            R.drawable.ic_map_pin,
        ) {
            Button({ askLocation.launch(LocationSource.PERMISSIONS) }) { Text("Activar ubicación") }
        }
    } else if (!canNotify && !askedNotify && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Notice(
            "¿Te avisamos cuando haya un robo o emergencia a 1 o 2 km?",
            R.drawable.ic_bell,
        ) {
            Button({ askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Sí, avisarme") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportSheet(
    report: Report,
    neighborhood: Neighborhood,
    viewModel: MainViewModel,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var confirmed by remember { mutableStateOf(false) }
    val style = categoryStyle(report.category)

    ModalBottomSheet(onClose) {
        Column(
            Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconBadge(style.icon, Color(style.color))
                Column {
                    Text(
                        report.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        listOfNotNull(
                            timeAgo(report.createdAt),
                            neighborhood.here?.let { formatDistance(it.distanceTo(report.place)) },
                            report.authorName.ifBlank { null },
                        ).joinToString(" · "),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (report.description.isNotBlank()) {
                Text(report.description, style = MaterialTheme.typography.bodyLarge)
            }
            if (report.isAnonymous) {
                Notice("Reporte anónimo: el punto del mapa es aproximado.", R.drawable.ic_eye_off)
            }
            if (report.confirmedCount > 0) {
                Text("Vecinos que lo confirman: ${report.confirmedCount}")
            }
            BigButton(
                if (confirmed) "Gracias por confirmar" else "Yo también lo vi",
                onClick = {
                    scope.launch {
                        message = viewModel.confirm(report)
                        confirmed = message == null
                    }
                },
                enabled = !confirmed,
                icon = R.drawable.ic_check,
            )
            message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}
