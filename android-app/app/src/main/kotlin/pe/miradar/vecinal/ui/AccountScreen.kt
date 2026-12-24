package pe.miradar.vecinal.ui

import android.content.Intent
import android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
import android.provider.Settings.EXTRA_APP_PACKAGE
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import pe.miradar.vecinal.BuildConfig
import pe.miradar.vecinal.MainViewModel
import pe.miradar.vecinal.R
import pe.miradar.vecinal.data.Registration
import pe.miradar.vecinal.data.User
import pe.miradar.vecinal.push.Notifications

@Composable
fun AccountScreen(viewModel: MainViewModel) {
    val session by viewModel.session.collectAsStateWithLifecycle()

    Column(
        Modifier.fillMaxSize().statusBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ScreenTitle("Tu cuenta")
        val user = session?.user
        if (user == null) SignIn(viewModel) else Profile(viewModel, user)
        AlertSettings(viewModel)
        Links()
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) = Surface(
    Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceContainer,
) {
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
private fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    keyboard: KeyboardType = KeyboardType.Text,
    help: String? = null,
) = OutlinedTextField(
    value,
    onChange,
    Modifier.fillMaxWidth(),
    label = { Text(label) },
    supportingText = help?.let { { Text(it) } },
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = keyboard),
    visualTransformation = if (keyboard == KeyboardType.Password) {
        PasswordVisualTransformation()
    } else {
        VisualTransformation.None
    },
    shape = MaterialTheme.shapes.medium,
)

@Composable
private fun SignIn(viewModel: MainViewModel) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var creating by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    // La contraseña no se guarda si Android cierra la pantalla.
    var password by remember { mutableStateOf("") }
    var consent by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val district = settings.district

    Section(if (creating) "Crear cuenta" else "Iniciar sesión") {
        Text(
            "Con cuenta, tu botón de pánico suena en los teléfonos de los vecinos cercanos y puedes adjuntar fotos.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (creating) Field(name, { name = it }, "Nombre y apellido", help = "Los vecinos no lo ven")
        Field(email, { email = it }, "Correo", KeyboardType.Email)
        Field(
            password,
            { password = it },
            "Contraseña",
            KeyboardType.Password,
            help = if (creating) "8 o más caracteres, con mayúscula, minúscula y número" else null,
        )
        if (creating) {
            Field(phone, { phone = it }, "Celular", KeyboardType.Phone, "Para que serenazgo te devuelva la llamada")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(consent, { consent = it })
                Text("Acepto la política de privacidad", Modifier.weight(1f))
                TextButton({ context.openWeb("${BuildConfig.API_URL}/privacidad") }) { Text("Leer") }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (creating && district == null) {
            Text("Activa tu ubicación en el mapa para saber tu distrito.", color = MaterialTheme.colorScheme.error)
        }
        BigButton(
            if (creating) "Crear mi cuenta" else "Entrar",
            onClick = {
                scope.launch {
                    busy = true
                    error = if (creating) {
                        viewModel.register(
                            Registration(
                                name = name.trim(),
                                email = email.trim(),
                                password = password,
                                phone = phone.trim().ifEmpty { null },
                                sector = district?.name.orEmpty(),
                                district = district?.name.orEmpty(),
                                privacyConsent = consent,
                            ),
                        )
                    } else {
                        viewModel.login(email, password)
                    }
                    busy = false
                }
            },
            enabled = email.isNotBlank() && password.isNotBlank() &&
                (!creating || (consent && name.isNotBlank() && district != null)),
            busy = busy,
        )
        TextButton({ creating = !creating; error = null }) {
            Text(if (creating) "Ya tengo cuenta" else "No tengo cuenta: crear una")
        }
    }
}

@Composable
private fun Profile(viewModel: MainViewModel, user: User) {
    val scope = rememberCoroutineScope()
    var alias by rememberSaveable(user.alias) { mutableStateOf(user.alias.orEmpty()) }
    var message by remember { mutableStateOf<String?>(null) }

    Section(user.name) {
        Text(user.email, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Field(
            alias,
            { alias = it.take(30) },
            "Nombre en clave",
            help = "Es lo único que ven los vecinos. Ahora: ${user.publicName}",
        )
        message?.let { Text(it) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    scope.launch { message = viewModel.changeAlias(alias) ?: "Guardado." }
                },
                enabled = alias.trim() != user.alias.orEmpty(),
            ) { Text("Guardar") }
            OutlinedButton(viewModel::logout) { Text("Cerrar sesión") }
        }
    }
}

@Composable
private fun AlertSettings(viewModel: MainViewModel) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val neighborhood by viewModel.neighborhood.collectAsStateWithLifecycle()
    var trusted by rememberSaveable { mutableStateOf(settings.trustedPhone.orEmpty()) }

    Section("Avisos cerca de ti") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Avisarme de emergencias a 1 o 2 km", Modifier.weight(1f))
            Switch(settings.nearbyAlerts, viewModel::setNearbyAlerts)
        }
        when {
            !viewModel.pushAvailable -> Notice(
                "Esta versión de prueba todavía no recibe avisos con la app cerrada.",
                R.drawable.ic_bell,
            )
            settings.nearbyAlerts && !Notifications.isAllowed(context) -> Notice(
                "Las notificaciones están apagadas en tu teléfono.",
                R.drawable.ic_bell,
                isProblem = true,
            ) {
                Button({
                    context.startActivity(
                        Intent(ACTION_APP_NOTIFICATION_SETTINGS).putExtra(EXTRA_APP_PACKAGE, context.packageName),
                    )
                }) { Text("Encender") }
            }
        }
        Text(
            "Te avisamos según el último lugar donde abriste la app y, si la guardas, también tu casa. " +
                "Esos lugares se quedan en tu teléfono.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val here = neighborhood.here
        if (settings.home != null) {
            OutlinedButton({ viewModel.setHome(null) }) { Text("Olvidar mi casa") }
        } else {
            OutlinedButton({ viewModel.setHome(here) }, enabled = here != null) {
                Text("Estoy en mi casa: guardarla")
            }
        }
    }

    Section("Contacto de confianza") {
        Field(
            trusted,
            {
                trusted = it
                viewModel.setTrustedPhone(it)
            },
            "Celular de un familiar",
            KeyboardType.Phone,
            "Recibirá tu ubicación si mandas el SMS de emergencia",
        )
    }
}

@Composable
private fun Links() {
    val context = LocalContext.current
    Row {
        TextButton({ context.openWeb("${BuildConfig.API_URL}/privacidad") }) { Text("Privacidad") }
        TextButton({ context.openWeb("${BuildConfig.API_URL}/terminos") }) { Text("Términos") }
    }
    Text(
        "Versión ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        Modifier.padding(start = 12.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
