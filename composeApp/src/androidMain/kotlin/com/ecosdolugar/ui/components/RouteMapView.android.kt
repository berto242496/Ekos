package com.ecosdolugar.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import android.view.MotionEvent
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.webkit.WebViewAssetLoader
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.ecosdolugar.localization.AppLanguage
import com.ecosdolugar.localization.interactiveMapStrings
import com.ecosdolugar.model.RouteItem
import com.ecosdolugar.model.RouteStop
import org.json.JSONArray
import org.json.JSONObject

private data class MapLocation(val latitude: Double, val longitude: Double, val accuracy: Float)

// An expedition needs fresh GPS fixes to detect arrival at a stop; plain browsing only draws a marker.
private const val EXPEDITION_UPDATE_INTERVAL_MS = 2_000L
private const val EXPEDITION_MIN_DISTANCE_METERS = 3f
private const val BROWSING_UPDATE_INTERVAL_MS = 15_000L
private const val BROWSING_MIN_DISTANCE_METERS = 20f

@Composable
actual fun RouteMapView(
    routes: List<RouteItem>,
    selectedRouteId: String?,
    selectedStopId: String?,
    onRouteSelected: (String) -> Unit,
    onStopSelected: (String) -> Unit,
    modifier: Modifier,
    onCoordinateSelected: ((Double, Double) -> Unit)?,
    selectedCoordinates: Pair<Double, Double>?,
    pickerCoordinates: List<Pair<Double, Double>>,
    onUserLocationChanged: ((Double, Double) -> Unit)?,
    completedStopIds: Set<String>,
    language: AppLanguage
) {
    val context = LocalContext.current
    val strings = interactiveMapStrings(language)
    val mapStatus = remember { mutableStateOf("loading") }
    val userLocation = remember { mutableStateOf<MapLocation?>(null) }
    val permissionGranted = remember { mutableStateOf(hasLocationPermission(context)) }
    val locationUnavailable = remember { mutableStateOf(false) }
    val isExpedition = onUserLocationChanged != null
    val lifecycleOwner = LocalLifecycleOwner.current
    val isResumed = remember { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isResumed.value = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val requestLocationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        permissionGranted.value = grants.values.any { it }
        if (!permissionGranted.value) {
            locationUnavailable.value = true
            android.util.Log.i("RouteMap", "Location permission was denied; showing the default map extent")
        } else {
            locationUnavailable.value = false
        }
    }
    LaunchedEffect(Unit) {
        permissionGranted.value = hasLocationPermission(context)
        if (!permissionGranted.value) {
            requestLocationPermission.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    LaunchedEffect(userLocation.value, onUserLocationChanged) {
        userLocation.value?.let { location ->
            onUserLocationChanged?.invoke(location.latitude, location.longitude)
        }
    }

    // Updates stop while the app is in the background and resume with the last known fix.
    DisposableEffect(context, permissionGranted.value, isResumed.value, isExpedition) {
        if (!permissionGranted.value || !isResumed.value) {
            onDispose { }
        } else {
            val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val hasFinePermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val providers = (
                if (hasFinePermission && isExpedition) {
                    listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                } else {
                    listOf(LocationManager.NETWORK_PROVIDER)
                }
            ).filter(manager::isProviderEnabled)
            locationUnavailable.value = providers.isEmpty()
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    userLocation.value = location.toMapLocation()
                    locationUnavailable.value = false
                }

                @Deprecated("Deprecated in Android")
                override fun onStatusChanged(providerName: String?, status: Int, extras: android.os.Bundle?) = Unit

                override fun onProviderEnabled(providerName: String) = Unit
                override fun onProviderDisabled(providerName: String) = Unit
            }
            try {
                providers.forEach { provider ->
                    manager.getLastKnownLocation(provider)?.let { userLocation.value = it.toMapLocation() }
                    manager.requestLocationUpdates(
                        provider,
                        if (isExpedition) EXPEDITION_UPDATE_INTERVAL_MS else BROWSING_UPDATE_INTERVAL_MS,
                        if (isExpedition) EXPEDITION_MIN_DISTANCE_METERS else BROWSING_MIN_DISTANCE_METERS,
                        listener,
                        Looper.getMainLooper()
                    )
                }
            } catch (error: SecurityException) {
                locationUnavailable.value = true
                android.util.Log.e("RouteMap", "Location permission was revoked while tracking the user", error)
            }
            onDispose {
                manager.removeUpdates(listener)
            }
        }
    }

    val routeData = remember(routes, completedStopIds, language) { encodeRoutes(routes, completedStopIds, language) }
    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                createRouteMap(
                    viewContext,
                    onRouteSelected,
                    onStopSelected,
                    onCoordinateSelected
                ) { status -> mapStatus.value = status }
            },
            update = { webView ->
                webView.updateMap(
                    routeData,
                    selectedRouteId,
                    selectedStopId,
                    userLocation.value,
                    selectedCoordinates,
                    pickerCoordinates
                )
            }
        )

        if (onUserLocationChanged != null && locationUnavailable.value) {
            Text(
                text = if (permissionGranted.value) {
                strings.enableGps
                } else {
                    strings.grantLocation
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp, start = 12.dp, end = 12.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xEE173626))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                color = Color.White,
                style = MaterialTheme.typography.bodySmall
            )
        }

        if (mapStatus.value != "ready") {
            val message = when (mapStatus.value) {
                "loading" -> strings.loadingMap
                "leaflet-error" -> strings.mapStartError
                "tiles-error" -> strings.tilesError
                else -> null
            }
            if (message != null) {
                Text(
                    text = message,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xEE173626))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

private fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

private fun Location.toMapLocation() = MapLocation(latitude, longitude, accuracy)

@SuppressLint("SetJavaScriptEnabled")
private fun createRouteMap(
    context: Context,
    onRouteSelected: (String) -> Unit,
    onStopSelected: (String) -> Unit,
    onCoordinateSelected: ((Double, Double) -> Unit)?,
    updateMapStatus: (String) -> Unit
) = RouteMapWebView(context).apply {
    setBackgroundColor(android.graphics.Color.rgb(221, 232, 226))
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = false
    settings.allowFileAccess = false
    settings.allowContentAccess = false
    settings.loadsImagesAutomatically = true
    webViewClient = object : WebViewClient() {
        private val assetLoader = WebViewAssetLoader.Builder()
            .setDomain(MAP_ASSET_DOMAIN)
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()

        override fun shouldInterceptRequest(
            view: WebView?,
            request: WebResourceRequest?
        ): WebResourceResponse? = request?.url?.let { assetLoader.shouldInterceptRequest(it) }

        override fun onReceivedError(
            view: WebView?,
            request: android.webkit.WebResourceRequest?,
            error: android.webkit.WebResourceError?
        ) {
            if (request?.isForMainFrame == true) {
                post { updateMapStatus("leaflet-error") }
            }
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            (view as? RouteMapWebView)?.onMapPageLoaded()
        }
    }
    webChromeClient = object : WebChromeClient() {}
    addJavascriptInterface(
        object {
            @JavascriptInterface
            fun onRouteSelected(routeId: String) {
                post { onRouteSelected(routeId) }
            }

            @JavascriptInterface
            fun onStopSelected(stopId: String) {
                post { onStopSelected(stopId) }
            }

            @JavascriptInterface
            fun onCoordinateSelected(latitude: Double, longitude: Double) {
                post { onCoordinateSelected?.invoke(latitude, longitude) }
            }

            @JavascriptInterface
            fun onMapStatus(status: String) {
                post { updateMapStatus(status) }
            }
        },
        "AndroidMap"
    )
    loadDataWithBaseURL("https://$MAP_ASSET_DOMAIN/assets/map/", routeMapHtml(), "text/html", "UTF-8", null)
}

private const val MAP_ASSET_DOMAIN = "appassets.androidplatform.net"
private const val OPENFREEMAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

private class RouteMapWebView(context: Context) : WebView(context) {
    private var pageLoaded = false
    private var routeData = "[]"
    private var selectedRouteId: String? = null
    private var selectedStopId: String? = null
    private var userLocation: MapLocation? = null
    private var selectedCoordinates: Pair<Double, Double>? = null
    private var pickerCoordinates: List<Pair<Double, Double>> = emptyList()

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN ||
            event.actionMasked == MotionEvent.ACTION_MOVE
        ) {
            parent?.requestDisallowInterceptTouchEvent(true)
        }
        val handled = super.dispatchTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP ||
            event.actionMasked == MotionEvent.ACTION_CANCEL
        ) {
            parent?.requestDisallowInterceptTouchEvent(false)
        }
        return handled
    }

    fun updateMap(
        routesJson: String,
        routeId: String?,
        stopId: String?,
        location: MapLocation?,
        pickedCoordinates: Pair<Double, Double>?,
        pickerPoints: List<Pair<Double, Double>>
    ) {
        val changed = routeData != routesJson || selectedRouteId != routeId ||
            selectedStopId != stopId || userLocation != location ||
            selectedCoordinates != pickedCoordinates || pickerCoordinates != pickerPoints
        routeData = routesJson
        selectedRouteId = routeId
        selectedStopId = stopId
        userLocation = location
        selectedCoordinates = pickedCoordinates
        pickerCoordinates = pickerPoints
        if (changed && pageLoaded) applyMapState()
    }

    fun onMapPageLoaded() {
        pageLoaded = true
        applyMapState()
    }

    private fun applyMapState() {
        val height = (height / resources.displayMetrics.density).toInt()
        evaluateJavascript("window.setMapHeight && window.setMapHeight($height);", null)
        evaluateJavascript(
            "window.setMapData && window.setMapData(${JSONObject.quote(routeData)}, ${JSONObject.quote(selectedRouteId.orEmpty())}, ${JSONObject.quote(selectedStopId.orEmpty())});",
            null
        )
        val points = JSONArray().apply {
            pickerCoordinates.forEach { (latitude, longitude) ->
                put(JSONArray().put(latitude).put(longitude))
            }
        }
        val picked = selectedCoordinates
        evaluateJavascript(
            "window.setPickerData && window.setPickerData(${picked?.first ?: "null"}, ${picked?.second ?: "null"}, ${JSONObject.quote(points.toString())});",
            null
        )
        userLocation?.let { location ->
            evaluateJavascript(
                "window.setUserLocation && window.setUserLocation(${location.latitude}, ${location.longitude});",
                null
            )
        }
    }
}

private fun encodeRoutes(routes: List<RouteItem>, completedStopIds: Set<String>, language: AppLanguage): String {
    val encoded = JSONArray()
    routes.forEach { route ->
        val stops = JSONArray()
        route.stops
            .filter { it.latitude.isFinite() && it.longitude.isFinite() }
            .sortedBy { it.order }
            .forEach { stop ->
                stops.put(stop.toJson(completed = stop.id in completedStopIds, language, route.sourceLanguage))
            }
        val path = JSONArray()
        route.path.forEach { point -> path.put(JSONArray(listOf(point.latitude, point.longitude))) }
        encoded.put(
            JSONObject()
                .put("id", route.id)
                .put("title", route.title.resolve(language, route.sourceLanguage))
                .put("stops", stops)
                .put("path", path)
        )
    }
    return encoded.toString()
}

private fun RouteStop.toJson(completed: Boolean, language: AppLanguage, sourceLanguage: AppLanguage) = JSONObject()
    .put("id", id)
    .put("order", order)
    .put("title", title.resolve(language, sourceLanguage))
    .put("lat", latitude)
    .put("lng", longitude)
    .put("completed", completed)

private fun routeMapHtml(): String = """
    <!doctype html>
    <html>
    <head>
      <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no">
      <link rel="stylesheet" href="vendor/leaflet.css"
            onerror="window.AndroidMap.onMapStatus('leaflet-error')">
      <link rel="stylesheet" href="vendor/maplibre-gl.css"
            onerror="window.AndroidMap.onMapStatus('leaflet-error')">
      <style>
        html, body { width: 100%; height: 100%; min-height: 100vh; margin: 0; }
        #map { position: absolute; inset: 0; width: 100vw; height: 100vh; background: #dde8e2; }
        .leaflet-popup-content { font: 14px sans-serif; }
        .leaflet-control-attribution { max-width: 80%; font-size: 9px; line-height: 1.25; }
      </style>
    </head>
    <body>
      <div id="map"></div>
      <script src="vendor/ekos-map-vendor.js"
              onerror="window.AndroidMap.onMapStatus('leaflet-error')"></script>
      <script>
        window.onerror = function(message, source, line, column) {
          if (window.AndroidMap) window.AndroidMap.onMapStatus('leaflet-error');
          console.error(message + ' (' + source + ':' + line + ':' + column + ')');
        };
        window.EkosMapLibre.setWorkerUrl(new URL('vendor/maplibre-gl-worker.js', window.location.href).href);
        const map = L.map('map', {
          zoomControl: true,
          scrollWheelZoom: true,
          attributionControl: true,
          minZoom: 1,
          maxBounds: [[-85, -180], [85, 180]],
          maxBoundsViscosity: 1
        }).setView([42.65, -8.2], 8);
        map.attributionControl.setPosition('topright');
        const tiles = window.EkosMapLibre.maplibreGL({
          style: '${OPENFREEMAP_STYLE_URL}'
        }).addTo(map);
        map.attributionControl.addAttribution('Rutas &copy; <a href="https://openrouteservice.org">openrouteservice</a>');
        let mapLoaded = false;
        const tileMap = tiles.getMaplibreMap();
        tileMap.on('load', () => {
          mapLoaded = true;
          if (map.getSize().y > 0 && window.AndroidMap) window.AndroidMap.onMapStatus('ready');
        });
        tileMap.on('error', () => {
          if (!mapLoaded && window.AndroidMap) window.AndroidMap.onMapStatus('tiles-error');
        });

        const routeStartLayer = L.layerGroup().addTo(map);
        const selectedRouteLayer = L.layerGroup().addTo(map);
        const pickerLayer = L.layerGroup().addTo(map);
        let allRoutes = [];
        let activeRouteId = '';
        let selectedStopId = '';
        let userMarker = null;
        let hasUserMovedMap = false;
        let settingUserLocation = false;
        map.on('click', event => {
          if (window.AndroidMap) window.AndroidMap.onCoordinateSelected(event.latlng.lat, event.latlng.lng);
        });
        map.on('dragstart', () => { hasUserMovedMap = true; });
        map.on('zoomstart', () => { if (!settingUserLocation) hasUserMovedMap = true; });

        function mapIcon(file, size) {
          return L.icon({
            iconUrl: file,
            iconSize: [size, size],
            iconAnchor: [size / 2, size / 2]
          });
        }
        function startIcon() {
          return mapIcon('map_inicio.png', 32);
        }
        function stopIcon(stop, index, total) {
          const size = stop.id === selectedStopId ? 48 : 40;
          if (stop.completed) return mapIcon('map_completada.png', size);
          if (index === total - 1) return mapIcon('map_final.png', size);
          const number = String(Math.min(index + 1, 15)).padStart(2, '0');
          return mapIcon('parada_' + number + '.png', size);
        }
        function redrawVisibleStarts() {
          routeStartLayer.clearLayers();
          const bounds = map.getBounds();
          allRoutes.forEach(route => {
            const start = route.stops[0];
            if (!start || route.id === activeRouteId || !bounds.contains([start.lat, start.lng])) return;
            const marker = L.marker([start.lat, start.lng], { icon: startIcon() }).addTo(routeStartLayer);
            const label = document.createElement('div');
            label.textContent = route.title;
            marker.bindPopup(label);
            marker.on('click', () => {
              if (window.AndroidMap) window.AndroidMap.onRouteSelected(route.id);
            });
          });
        }
        function redrawSelectedRoute(fit) {
          selectedRouteLayer.clearLayers();
          const route = allRoutes.find(item => item.id === activeRouteId);
          if (!route || route.stops.length === 0) return;
          const points = route.stops.map(stop => [stop.lat, stop.lng]);
          const linePoints = route.path && route.path.length > 1 ? route.path : points;
          L.polyline(linePoints, { color: '#2E7D5B', weight: 5, opacity: 0.85 }).addTo(selectedRouteLayer);
          route.stops.forEach((stop, index) => {
            const marker = L.marker([stop.lat, stop.lng], { icon: stopIcon(stop, index, route.stops.length) }).addTo(selectedRouteLayer);
            const label = document.createElement('div');
            label.textContent = stop.title;
            marker.bindPopup(label);
            marker.on('click', () => {
              selectedStopId = stop.id;
              redrawSelectedRoute(false);
              if (window.AndroidMap) window.AndroidMap.onStopSelected(stop.id);
            });
          });
          const bounds = L.latLngBounds(points);
          if (fit && bounds.isValid() && !hasUserMovedMap) {
            settingUserLocation = true;
            map.fitBounds(bounds, { padding: [36, 36], maxZoom: 16 });
            settingUserLocation = false;
          }
        }
        window.setMapData = function(routesJson, routeId, stopId) {
          const previousRouteId = activeRouteId;
          allRoutes = JSON.parse(routesJson);
          activeRouteId = routeId;
          selectedStopId = stopId;
          const routeChanged = previousRouteId !== activeRouteId;
          if (routeChanged) hasUserMovedMap = false;
          redrawSelectedRoute(routeChanged);
          redrawVisibleStarts();
          if (routeChanged && !activeRouteId && userMarker && !hasUserMovedMap) {
            settingUserLocation = true;
            map.setView(userMarker.getLatLng(), 14);
            settingUserLocation = false;
          }
        };
        window.setUserLocation = function(latitude, longitude) {
          const position = [latitude, longitude];
          if (!userMarker) {
            userMarker = L.marker(position, { icon: mapIcon('map_ubicacion_actual.png', 32) }).addTo(map);
            userMarker.bindPopup('Tu ubicación');
          } else {
            userMarker.setLatLng(position);
          }
          if (!hasUserMovedMap && !activeRouteId) {
            settingUserLocation = true;
            map.setView(position, 14);
            settingUserLocation = false;
          }
        };
        window.setMapHeight = function(height) {
          if (height <= 0) return;
          document.getElementById('map').style.height = height + 'px';
          map.invalidateSize({ pan: false });
          redrawVisibleStarts();
        };
        window.setPickerData = function(latitude, longitude, pointsJson) {
          pickerLayer.clearLayers();
          const points = JSON.parse(pointsJson);
          points.forEach((point, index) => {
            L.circleMarker(point, {
              radius: 9, color: '#fff', weight: 2, fillColor: '#47654e', fillOpacity: 1
            }).bindTooltip(String(index + 1)).addTo(pickerLayer);
          });
          if (latitude !== null && longitude !== null) {
            L.marker([latitude, longitude], {
              icon: L.icon({ iconUrl: 'map_parada.png', iconSize: [40, 40], iconAnchor: [20, 40] })
            }).addTo(pickerLayer);
          }
        };
        map.on('moveend', redrawVisibleStarts);
        setTimeout(() => {
          map.invalidateSize();
          if (!mapLoaded && window.AndroidMap) window.AndroidMap.onMapStatus('tiles-error');
        }, 5000);
      </script>
    </body>
    </html>
""".trimIndent()
