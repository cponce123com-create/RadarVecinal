package pe.miradar.vecinal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import pe.miradar.vecinal.MainViewModel
import pe.miradar.vecinal.R
import pe.miradar.vecinal.core.GeoPoint
import pe.miradar.vecinal.core.formatDistance
import pe.miradar.vecinal.core.timeAgo
import pe.miradar.vecinal.data.PanicType
import pe.miradar.vecinal.data.Report
import pe.miradar.vecinal.data.categoryStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsScreen(viewModel: MainViewModel, onShowOnMap: (GeoPoint) -> Unit) {
    val neighborhood by viewModel.neighborhood.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<Report?>(null) }
    val here = neighborhood.here

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                viewModel.refresh()
                refreshing = false
            }
        },
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { ScreenTitle("Avisos del barrio", Modifier.padding(bottom = 6.dp)) }
            neighborhood.problem?.let { problem ->
                item { Notice(problem, R.drawable.ic_wifi_off, isProblem = true) }
            }
            items(neighborhood.alerts, key = { "alerta-${it.id}" }) { alert ->
                val type = PanicType.of(alert.type)
                NewsRow(
                    icon = type.icon,
                    color = Color.White,
                    title = "Emergencia: ${type.label}",
                    detail = detail(alert.createdAt, here, alert.place),
                    urgent = true,
                ) { onShowOnMap(alert.place) }
            }
            val reports = neighborhood.reports.filter { it.panicAlertId == null }
            items(reports, key = { it.id }) { report ->
                val style = categoryStyle(report.category)
                NewsRow(
                    icon = style.icon,
                    color = Color(style.color),
                    title = report.title,
                    detail = detail(report.createdAt, here, report.place) +
                        if (report.status == "resolved") " · Resuelto" else "",
                ) { open = report }
            }
            if (reports.isEmpty() && neighborhood.alerts.isEmpty() && !neighborhood.loading && neighborhood.problem == null) {
                item {
                    Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), Alignment.Center) {
                        Text(
                            "Todavía no hay reportes en tu distrito.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    open?.let { ReportSheet(it, neighborhood, viewModel) { open = null } }
}

private fun detail(createdAt: String, here: GeoPoint?, place: GeoPoint): String =
    listOfNotNull(timeAgo(createdAt), here?.let { formatDistance(it.distanceTo(place)) })
        .joinToString(" · ")

@Composable
private fun NewsRow(
    icon: Int,
    color: Color,
    title: String,
    detail: String,
    urgent: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        onClick,
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = if (urgent) PanicRed else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = if (urgent) Color.White else MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            Modifier.padding(14.dp),
            Arrangement.spacedBy(14.dp),
            Alignment.CenterVertically,
        ) {
            IconBadge(icon, color)
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (urgent) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AppIcon(R.drawable.ic_chevron_right, null, size = 20.dp)
        }
    }
}
