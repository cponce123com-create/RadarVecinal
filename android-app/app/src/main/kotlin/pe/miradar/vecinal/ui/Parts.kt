package pe.miradar.vecinal.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import pe.miradar.vecinal.R

@Composable
fun AppIcon(
    @DrawableRes id: Int,
    description: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = 24.dp,
) = Icon(painterResource(id), description, modifier.size(size), tint)

/** Círculo de color con el ícono de una categoría. */
@Composable
fun IconBadge(@DrawableRes icon: Int, color: Color, size: Dp = 44.dp) {
    Box(
        Modifier.size(size).background(color.copy(alpha = 0.16f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { AppIcon(icon, null, tint = color, size = size / 2) }
}

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) = Text(
    text,
    modifier.semantics { heading() },
    style = MaterialTheme.typography.headlineSmall,
    fontWeight = FontWeight.Bold,
)

@Composable
fun TopRow(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) { AppIcon(R.drawable.ic_chevron_left, "Volver") }
        ScreenTitle(title)
    }
}

@Composable
fun BigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    busy: Boolean = false,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
) {
    Button(
        onClick,
        modifier.fillMaxWidth().heightIn(min = 54.dp),
        enabled = enabled && !busy,
        shape = MaterialTheme.shapes.medium,
        colors = colors,
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.padding(end = 10.dp).size(20.dp), strokeWidth = 2.dp)
        } else if (icon != null) {
            AppIcon(icon, null, Modifier.padding(end = 10.dp), size = 22.dp)
        }
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

/** Recuadro con ícono, para explicar o avisar algo. */
@Composable
fun Notice(
    text: String,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    isProblem: Boolean = false,
    action: @Composable (RowScope.() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = if (isProblem) colors.errorContainer else colors.primaryContainer,
        contentColor = if (isProblem) colors.onErrorContainer else colors.onPrimaryContainer,
    ) {
        Column(Modifier.padding(14.dp), Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AppIcon(icon, null, size = 22.dp)
                Text(text, style = MaterialTheme.typography.bodyMedium)
            }
            if (action != null) Row(content = action)
        }
    }
}

/** Abre el marcador con el número puesto: la persona decide si llama. */
fun Context.dial(number: String) = launchOrWarn(
    Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)),
    "Este dispositivo no puede llamar. Marca $number desde otro teléfono.",
)

fun Context.composeSms(numbers: List<String>, text: String) = launchOrWarn(
    Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + numbers.joinToString(";")))
        .putExtra("sms_body", text),
    "Este dispositivo no puede enviar mensajes.",
)

fun Context.openWeb(url: String) = launchOrWarn(
    Intent(Intent.ACTION_VIEW, Uri.parse(url)),
    "No hay un navegador para abrir $url",
)

private fun Context.launchOrWarn(intent: Intent, warning: String) = try {
    startActivity(intent)
} catch (_: ActivityNotFoundException) {
    Toast.makeText(this, warning, Toast.LENGTH_LONG).show()
}
