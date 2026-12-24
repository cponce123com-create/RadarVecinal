package pe.miradar.vecinal

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import pe.miradar.vecinal.panic.PanicState
import pe.miradar.vecinal.ui.AccountScreen
import pe.miradar.vecinal.ui.AppIcon
import pe.miradar.vecinal.ui.CameraTarget
import pe.miradar.vecinal.ui.EmergencyScreen
import pe.miradar.vecinal.ui.MapScreen
import pe.miradar.vecinal.ui.NewsScreen
import pe.miradar.vecinal.ui.PanicScreen
import pe.miradar.vecinal.ui.RadarTheme
import pe.miradar.vecinal.ui.ReportScreen

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private var panicRequested by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) readShortcut(intent)
        setContent {
            RadarTheme {
                RadarRoot(viewModel, panicRequested) { panicRequested = it }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readShortcut(intent)
    }

    private fun readShortcut(intent: Intent) {
        if (intent.action == ACTION_PANIC) panicRequested = true
    }

    private companion object {
        const val ACTION_PANIC = "pe.miradar.vecinal.PANICO"
    }
}

private enum class Tab(val label: String, val icon: Int) {
    MAP("Mapa", R.drawable.ic_map),
    NEWS("Avisos", R.drawable.ic_bell),
    CALL("Llamar", R.drawable.ic_phone),
    ACCOUNT("Cuenta", R.drawable.ic_circle_user),
}

/** Cada cuánto se actualiza el barrio con la app a la vista. */
private const val REFRESH_MS = 30_000L

@Composable
private fun RadarRoot(viewModel: MainViewModel, showPanic: Boolean, setPanic: (Boolean) -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.MAP) }
    var reporting by rememberSaveable { mutableStateOf(false) }
    var focus by remember { mutableStateOf<CameraTarget?>(null) }
    val panic by viewModel.panic.collectAsStateWithLifecycle()

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.arrive()
            while (true) {
                delay(REFRESH_MS)
                viewModel.refresh()
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    Tab.entries.forEach { entry ->
                        NavigationBarItem(
                            selected = tab == entry,
                            onClick = { tab = entry },
                            icon = { AppIcon(entry.icon, null) },
                            label = { Text(entry.label) },
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.padding(padding).consumeWindowInsets(padding)) {
                when (tab) {
                    Tab.MAP -> MapScreen(viewModel, focus, { reporting = true }, { setPanic(true) })
                    Tab.NEWS -> NewsScreen(viewModel) {
                        focus = CameraTarget(it, 16.0)
                        tab = Tab.MAP
                    }
                    Tab.CALL -> EmergencyScreen(viewModel)
                    Tab.ACCOUNT -> AccountScreen(viewModel)
                }
            }
        }
        if (reporting) ReportScreen(viewModel) { reporting = false }
        // Si hay una alerta en curso, su pantalla vuelve aunque Android la haya cerrado.
        if (showPanic || panic != PanicState.Idle) PanicScreen(viewModel) { setPanic(false) }
    }
}
