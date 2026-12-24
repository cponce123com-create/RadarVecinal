package pe.miradar.vecinal.ui

import android.graphics.PointF
import android.graphics.RectF
import android.view.Gravity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.toColor
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleOpacity
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import pe.miradar.vecinal.core.GeoPoint

data class MapPin(val id: String, val place: GeoPoint, val color: Long, val urgent: Boolean = false)

/** Hacia dónde mirar. Cada instancia nueva mueve la cámara. */
class CameraTarget(val place: GeoPoint, val zoom: Double = 14.5)

/**
 * Mapa de OpenFreeMap: gratuito, sin clave y con uso comercial permitido.
 * https://openfreemap.org
 */
@Composable
fun RadarMap(
    target: CameraTarget?,
    modifier: Modifier = Modifier,
    pins: List<MapPin> = emptyList(),
    here: GeoPoint? = null,
    bottomInset: Dp = 0.dp,
    onPinClick: (String) -> Unit = {},
    onCenterChange: ((GeoPoint) -> Unit)? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val styleUrl = if (isSystemInDarkTheme()) DARK_STYLE else LIGHT_STYLE
    val currentPinClick by rememberUpdatedState(onPinClick)
    val currentCenterChange by rememberUpdatedState(onCenterChange)

    val features = remember(pins, here) { featuresOf(pins, here) }
    val currentFeatures by rememberUpdatedState(features)

    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    val view = remember {
        // Textura: así el mapa no tapa lo que se dibuja encima.
        MapView(context, MapLibreMapOptions.createFromAttributes(context).textureMode(true)).apply {
            onCreate(null)
        }
    }

    DisposableEffect(lifecycle, view) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) view.onStop()
            view.onDestroy()
        }
    }

    LaunchedEffect(view) {
        view.getMapAsync { ready ->
            ready.uiSettings.isRotateGesturesEnabled = false
            ready.uiSettings.isTiltGesturesEnabled = false
            ready.uiSettings.isCompassEnabled = false
            ready.addOnMapClickListener { point ->
                val spot = ready.projection.toScreenLocation(point)
                ready.pinAt(spot, touchRadius = with(density) { 20.dp.toPx() })
                    ?.let { currentPinClick(it) } != null
            }
            ready.addOnCameraIdleListener {
                ready.cameraPosition.target?.let {
                    currentCenterChange?.invoke(GeoPoint(it.latitude, it.longitude))
                }
            }
            map = ready
        }
    }

    LaunchedEffect(map, styleUrl) {
        style = null
        map?.setStyle(Style.Builder().fromUri(styleUrl)) { loaded ->
            loaded.addPinLayers(currentFeatures)
            style = loaded
        }
    }

    LaunchedEffect(map, bottomInset) {
        // El crédito del mapa es obligatorio: se sube para que nada lo tape.
        val inset = with(density) { bottomInset.roundToPx() }
        val margin = with(density) { 8.dp.roundToPx() }
        map?.uiSettings?.run {
            logoGravity = Gravity.BOTTOM or Gravity.START
            attributionGravity = Gravity.BOTTOM or Gravity.START
            setLogoMargins(margin, 0, 0, inset + margin)
            setAttributionMargins(margin * 12, 0, 0, inset + margin)
        }
    }

    LaunchedEffect(map, target) {
        val goal = target ?: return@LaunchedEffect
        map?.moveCamera(
            CameraUpdateFactory.newLatLngZoom(LatLng(goal.place.latitude, goal.place.longitude), goal.zoom),
        )
    }

    LaunchedEffect(style, features) {
        val loaded = style ?: return@LaunchedEffect
        features.forEach { (source, collection) ->
            loaded.getSourceAs<GeoJsonSource>(source)?.setGeoJson(collection)
        }
    }

    AndroidView({ view }, modifier)
}

private const val LIGHT_STYLE = "https://tiles.openfreemap.org/styles/liberty"
private const val DARK_STYLE = "https://tiles.openfreemap.org/styles/dark"
private const val NORMAL = "reportes"
private const val URGENT = "alertas"
private const val HERE = "aqui"

private fun GeoPoint.toPoint(): Point = Point.fromLngLat(longitude, latitude)

private fun MapPin.toFeature(): Feature = Feature.fromGeometry(place.toPoint()).apply {
    addStringProperty("id", id)
    addStringProperty("color", String.format("#%06X", color and 0xFFFFFF))
}

private fun featuresOf(pins: List<MapPin>, here: GeoPoint?): Map<String, FeatureCollection> {
    val (urgent, normal) = pins.partition { it.urgent }
    return mapOf(
        HERE to listOfNotNull(here).map { Feature.fromGeometry(it.toPoint()) },
        NORMAL to normal.map(MapPin::toFeature),
        URGENT to urgent.map(MapPin::toFeature),
    ).mapValues { (_, list) -> FeatureCollection.fromFeatures(list) }
}

/**
 * Las capas nacen ya con sus puntos: si se agregaban vacías y se llenaban
 * enseguida, al volver al mapa no se dibujaba ninguno.
 */
private fun Style.addPinLayers(features: Map<String, FeatureCollection>) {
    features.forEach { (source, collection) -> addSource(GeoJsonSource(source, collection)) }
    addLayer(
        CircleLayer("$HERE-halo", HERE).withProperties(
            circleRadius(20f), circleColor("#1F5FE0"), circleOpacity(0.18f),
        ),
    )
    addLayer(
        CircleLayer(HERE, HERE).withProperties(
            circleRadius(7f), circleColor("#1F5FE0"),
            circleStrokeColor("#FFFFFF"), circleStrokeWidth(3f),
        ),
    )
    addLayer(
        CircleLayer(NORMAL, NORMAL).withProperties(
            circleRadius(9f), circleColor(toColor(get("color"))),
            circleStrokeColor("#FFFFFF"), circleStrokeWidth(2.5f),
        ),
    )
    addLayer(
        CircleLayer("$URGENT-halo", URGENT).withProperties(
            circleRadius(30f), circleColor("#D32029"), circleOpacity(0.25f),
        ),
    )
    addLayer(
        CircleLayer(URGENT, URGENT).withProperties(
            circleRadius(13f), circleColor("#D32029"),
            circleStrokeColor("#FFFFFF"), circleStrokeWidth(3f),
        ),
    )
}

private fun MapLibreMap.pinAt(spot: PointF, touchRadius: Float): String? {
    val area = RectF(
        spot.x - touchRadius, spot.y - touchRadius, spot.x + touchRadius, spot.y + touchRadius,
    )
    return queryRenderedFeatures(area, URGENT, NORMAL).firstOrNull()?.getStringProperty("id")
}
