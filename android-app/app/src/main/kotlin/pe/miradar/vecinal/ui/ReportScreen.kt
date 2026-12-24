package pe.miradar.vecinal.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File
import kotlinx.coroutines.launch
import pe.miradar.vecinal.MainViewModel
import pe.miradar.vecinal.R
import pe.miradar.vecinal.core.GeoPoint
import pe.miradar.vecinal.data.REPORT_TEMPLATES
import pe.miradar.vecinal.data.ReportDraft
import pe.miradar.vecinal.data.ReportTemplate
import pe.miradar.vecinal.data.SendResult
import pe.miradar.vecinal.data.categoryStyle
import pe.miradar.vecinal.data.searchTemplates

@Composable
fun ReportScreen(viewModel: MainViewModel, onClose: () -> Unit) {
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<SendResult?>(null) }
    val template = REPORT_TEMPLATES.firstOrNull { it.title == chosen }

    BackHandler { if (template != null && result == null) chosen = null else onClose() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val finished = result
        when {
            finished != null && template != null -> Finished(finished, template, onClose)
            template != null -> Details(viewModel, template, onBack = { chosen = null }) { result = it }
            else -> ChooseTemplate(onClose) { chosen = it.title }
        }
    }
}

@Composable
private fun ChooseTemplate(onClose: () -> Unit, onChoose: (ReportTemplate) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val groups = remember(query) { searchTemplates(query).groupBy { it.group } }

    Column(Modifier.safeDrawingPadding()) {
        Column(Modifier.padding(horizontal = 12.dp)) {
            TopRow("¿Qué quieres reportar?", onClose)
            OutlinedTextField(
                query,
                { query = it },
                Modifier.fillMaxWidth(),
                placeholder = { Text("Buscar: basura, bulla, robo…") },
                leadingIcon = { AppIcon(R.drawable.ic_search, null, size = 20.dp) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
            )
        }
        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            groups.forEach { (group, templates) ->
                item(key = group.name) {
                    Row(
                        Modifier.padding(top = 14.dp, bottom = 2.dp),
                        Arrangement.spacedBy(8.dp),
                        Alignment.CenterVertically,
                    ) {
                        AppIcon(group.icon, null, tint = MaterialTheme.colorScheme.primary, size = 20.dp)
                        Text(
                            group.label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                items(templates, key = { it.title }) { template ->
                    Surface(
                        onClick = { onChoose(template) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 15.dp),
                            Arrangement.spacedBy(12.dp),
                            Alignment.CenterVertically,
                        ) {
                            Text(template.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            if (template.isReserved) {
                                AppIcon(R.drawable.ic_lock, "Solo lo ve la autoridad", size = 18.dp)
                            }
                            AppIcon(R.drawable.ic_chevron_right, null, size = 20.dp)
                        }
                    }
                }
            }
            if (groups.isEmpty()) {
                item {
                    Text(
                        "No encontramos esa plantilla. Borra la búsqueda y elige “Otro problema”.",
                        Modifier.padding(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Details(
    viewModel: MainViewModel,
    template: ReportTemplate,
    onBack: () -> Unit,
    onSent: (SendResult) -> Unit,
) {
    val neighborhood by viewModel.neighborhood.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var details by rememberSaveable { mutableStateOf("") }
    var anonymous by rememberSaveable { mutableStateOf(template.anonymousByDefault) }
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }

    val start = remember { neighborhood.here ?: settings.lastPlace ?: settings.district?.center }
    var place by remember { mutableStateOf(start) }

    Column(
        Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TopRow(template.title, onBack)

        if (start != null) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Mueve el mapa hasta poner el punto donde ocurre")
                PlacePicker(start, template) { place = it }
            }
        }

        OutlinedTextField(
            details,
            { details = it.take(1500) },
            Modifier.fillMaxWidth(),
            label = { Text("Detalles (opcional)") },
            placeholder = { Text("Desde cuándo, referencia, nombre del local…") },
            minLines = 3,
            shape = MaterialTheme.shapes.medium,
        )

        PhotoPicker(viewModel, hasAccount = session != null, photo, { photo = it }, { error = it })

        if (template.isReserved) {
            Notice(
                "Denuncia protegida: solo la ve la autoridad de tu distrito, sin tu nombre. No sale en el mapa ni en los avisos.",
                R.drawable.ic_lock,
            )
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Reportar como anónimo", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (anonymous) {
                            "Los vecinos verán un punto aproximado y ningún nombre."
                        } else {
                            "Se publicará como ${session?.user?.publicName ?: "Vecino"}."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(anonymous, { anonymous = it })
            }
        }

        error?.let { Notice(it, R.drawable.ic_triangle_alert, isProblem = true) }

        val spot = place
        val district = settings.district
        if (spot == null || district == null) {
            Notice(
                "Necesitamos saber tu distrito. Activa tu ubicación y conéctate a internet una vez.",
                R.drawable.ic_map_pin,
                isProblem = true,
            )
        }
        BigButton(
            "Enviar reporte",
            onClick = {
                if (spot == null || district == null) return@BigButton
                val draft = ReportDraft(
                    template = template.title,
                    category = template.category,
                    urgency = template.urgency,
                    details = details,
                    anonymous = anonymous || template.isReserved,
                    place = spot,
                    districtId = district.id,
                    sector = session?.user?.sector?.ifBlank { null } ?: district.name,
                    photoPath = photo,
                )
                scope.launch {
                    sending = true
                    viewModel.sendReport(draft).fold(onSent) { error = it.message }
                    sending = false
                }
            },
            enabled = spot != null && district != null,
            busy = sending,
        )
    }
}

@Composable
private fun PlacePicker(start: GeoPoint, template: ReportTemplate, onMove: (GeoPoint) -> Unit) {
    val target = remember(start) { CameraTarget(start, 16.5) }
    Box(
        Modifier.fillMaxWidth().height(240.dp).clip(MaterialTheme.shapes.large),
        contentAlignment = Alignment.Center,
    ) {
        RadarMap(target, Modifier.fillMaxSize(), onCenterChange = onMove)
        // La punta del marcador, no su centro, señala el lugar.
        AppIcon(
            R.drawable.ic_map_pin,
            "Lugar del reporte",
            Modifier.padding(bottom = 40.dp),
            tint = Color(categoryStyle(template.category).color),
            size = 44.dp,
        )
    }
}

@Composable
private fun PhotoPicker(
    viewModel: MainViewModel,
    hasAccount: Boolean,
    photo: String?,
    onPhoto: (String?) -> Unit,
    onError: (String?) -> Unit,
) {
    if (!hasAccount) {
        Text(
            "Para adjuntar una foto necesitas iniciar sesión.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var preparing by remember { mutableStateOf(false) }
    var cameraFile by rememberSaveable { mutableStateOf<String?>(null) }

    fun use(source: Uri) {
        scope.launch {
            preparing = true
            viewModel.preparePhoto(source).fold(
                { onPhoto(it.path); onError(null) },
                { onError(it.message) },
            )
            preparing = false
        }
    }

    val gallery = rememberLauncherForActivityResult(PickVisualMedia()) { it?.let(::use) }
    val camera = rememberLauncherForActivityResult(TakePicture()) { taken ->
        if (taken) cameraFile?.let { use(Uri.fromFile(File(it))) }
    }

    if (photo != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(R.drawable.ic_check, null, tint = MaterialTheme.colorScheme.primary)
            Text("Foto lista, sin datos de ubicación", Modifier.weight(1f).padding(horizontal = 10.dp))
            OutlinedButton({ onPhoto(null) }) { Text("Quitar") }
        }
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
            onClick = {
                val file = File(context.cacheDir, "fotos").apply { mkdirs() }.resolve("camara.jpg")
                cameraFile = file.path
                camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.fotos", file))
            },
            enabled = !preparing,
        ) {
            AppIcon(R.drawable.ic_camera, null, size = 20.dp)
            Spacer(Modifier.size(8.dp))
            Text("Tomar foto")
        }
        OutlinedButton(
            onClick = { gallery.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
            enabled = !preparing,
        ) {
            AppIcon(R.drawable.ic_image, null, size = 20.dp)
            Spacer(Modifier.size(8.dp))
            Text("Galería")
        }
    }
}

@Composable
private fun Finished(result: SendResult, template: ReportTemplate, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        val sent = result is SendResult.Sent
        IconBadge(
            if (sent) R.drawable.ic_check else R.drawable.ic_wifi_off,
            MaterialTheme.colorScheme.primary,
            size = 96.dp,
        )
        ScreenTitle(if (sent) "Reporte enviado" else "Guardado en tu teléfono")
        Text(
            when {
                !sent -> "No hay señal. Se enviará solo cuando vuelva; te avisaremos."
                template.isReserved -> "Llegó a la autoridad de tu distrito. No aparecerá en el mapa."
                else -> "Ya aparece en el mapa de tu distrito."
            },
            style = MaterialTheme.typography.bodyLarge,
        )
        BigButton("Listo", onClose)
    }
}
