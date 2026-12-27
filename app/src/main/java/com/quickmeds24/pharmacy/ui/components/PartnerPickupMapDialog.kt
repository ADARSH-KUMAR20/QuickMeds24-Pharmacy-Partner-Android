package com.quickmeds24.pharmacy.ui.components

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.animation.LinearInterpolator
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.quickmeds24.pharmacy.data.api.ApiConfig
import com.quickmeds24.pharmacy.data.api.PartnerTokenManager
import com.quickmeds24.pharmacy.data.model.Order
import com.quickmeds24.pharmacy.ui.theme.*
import io.socket.client.IO
import io.socket.client.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private class PartnerBikeMapState {
    var mapView: MapView? = null
    var shopMarker: Marker? = null
    var riderMarker: Marker? = null
    var routeLine: Polyline? = null
    var routeTracker: PartnerRouteTracker? = null
    var lastRoadDist: Double? = null
    var lastConfirmedRoadDist: Double? = null
    var lastAnimatedGeo: GeoPoint? = null
    var lastTargetGeo: GeoPoint? = null
    var lastBearingDeg: Float = 0f
    var animator: ValueAnimator? = null
    var predictAnimator: ValueAnimator? = null
    var predictRunnable: Runnable? = null
    var lastGpsArrivalMs: Long = 0L
    var cruiseSpeedMps: Double = 3.9
    var measuredSpeedMps: Double = 0.0
    var gpsFixCount: Int = 0
    var isStoppedStatus: Boolean = false
    var isWaitingTracking: Boolean = false
    var initialFitDone: Boolean = false
    var cachedShopKey: String = ""
    var activeRerouteJob: Job? = null
}

private val partnerBikeHandler = Handler(Looper.getMainLooper())
@Volatile private var partnerBikeOsmReady = false

private val POST_PICKUP_STATUSES = setOf(
    "PICKED UP",
    "OUT FOR DELIVERY",
    "RIDER REACHED DROP",
    "RIDER REACHED AT DROP",
    "DELIVERED",
    "CANCELED",
    "CANCELLED"
)

/**
 * Clean WebSocket-driven pickup-only OpenStreetMap dialog for Pharmacy Partners:
 * - Zero HTTP polling while open
 * - Solid blue shortest-road polyline (NO dotted lines!)
 * - Automatically relocates shortest path if rider leaves route (> 60m)
 * - Rotating arrow badge gliding smoothly along the real road
 * - Auto-closes instantly the moment status becomes PICKED UP+
 */
@Composable
fun PartnerPickupMapDialog(
    order: Order,
    onRefreshOrder: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val baseInfo = order.riderInfo ?: return
    val state = remember { PartnerBikeMapState() }
    val coroutineScope = rememberCoroutineScope()

    var liveLat by remember(order.id) { mutableStateOf(baseInfo.riderLat) }
    var liveLng by remember(order.id) { mutableStateOf(baseInfo.riderLng) }
    var liveStatus by remember(order.id) { mutableStateOf(baseInfo.statusName) }
    var liveName by remember(order.id) { mutableStateOf(baseInfo.name) }
    var livePhone by remember(order.id) { mutableStateOf(baseInfo.phone) }
    var liveVehicle by remember(order.id) { mutableStateOf(baseInfo.vehicleNumber) }
    var liveCourier by remember(order.id) { mutableStateOf(baseInfo.courierName) }
    var lastUpdateMs by remember(order.id) { mutableStateOf(System.currentTimeMillis()) }

    LaunchedEffect(baseInfo.riderLat, baseInfo.riderLng, baseInfo.statusName, baseInfo.isPrePickup) {
        if (!baseInfo.isPrePickup) {
            onDismiss()
            return@LaunchedEffect
        }
        if (baseInfo.riderLat != null && baseInfo.riderLng != null) {
            liveLat = baseInfo.riderLat
            liveLng = baseInfo.riderLng
        }
        liveStatus = baseInfo.statusName
        liveName = baseInfo.name ?: liveName
        livePhone = baseInfo.phone ?: livePhone
        liveVehicle = baseInfo.vehicleNumber ?: liveVehicle
        liveCourier = baseInfo.courierName ?: liveCourier
    }

    // Pure WebSocket push listener (zero HTTP polling!)
    DisposableEffect(order.backendOrderId, order.id) {
        val token = PartnerTokenManager.accessToken
        val targetOrderUuid = order.backendOrderId.trim()
        var socket: Socket? = null

        if (!token.isNullOrBlank()) {
            try {
                val opts = IO.Options().apply {
                    transports = arrayOf("websocket", "polling")
                    reconnection = true
                    reconnectionDelay = 2000L
                    auth = mapOf("token" to token)
                }
                socket = IO.socket(URI.create(ApiConfig.apiBaseUrl.trimEnd('/')), opts).apply {
                    on(Socket.EVENT_CONNECT) {
                        if (targetOrderUuid.isNotBlank()) {
                            emit("order.subscribe", JSONObject().put("orderId", targetOrderUuid))
                        }
                    }
                    on("rider.updated") { args ->
                        val raw = args.firstOrNull() ?: return@on
                        val obj = when (raw) {
                            is JSONObject -> raw
                            is String -> try { JSONObject(raw) } catch (_: Exception) { return@on }
                            else -> return@on
                        }
                        val evtOrderId = obj.optString("orderId", "")
                        if (targetOrderUuid.isNotBlank() && evtOrderId.isNotBlank() && evtOrderId != targetOrderUuid) {
                            return@on
                        }

                        val newStatus = obj.optString("statusName", "").trim().uppercase(Locale.US)
                        val newLat = if (obj.has("lat") && !obj.isNull("lat")) obj.optDouble("lat").takeIf { it.isFinite() } else null
                        val newLng = if (obj.has("lng") && !obj.isNull("lng")) obj.optDouble("lng").takeIf { it.isFinite() } else null

                        partnerBikeHandler.post {
                            if (newStatus in POST_PICKUP_STATUSES) {
                                onRefreshOrder()
                                onDismiss()
                                return@post
                            }
                            if (newStatus.isNotBlank()) liveStatus = newStatus
                            if (newLat != null && newLng != null && !(newLat == 0.0 && newLng == 0.0)) {
                                liveLat = newLat
                                liveLng = newLng
                            }
                            obj.optString("riderName", "").takeIf { it.isNotBlank() }?.let { liveName = it }
                            obj.optString("riderPhone", "").takeIf { it.isNotBlank() }?.let { livePhone = it }
                            obj.optString("vehicleNumber", "").takeIf { it.isNotBlank() }?.let { liveVehicle = it }
                            obj.optString("courierName", "").takeIf { it.isNotBlank() }?.let { liveCourier = it }
                            lastUpdateMs = System.currentTimeMillis()
                        }
                    }
                    on(Socket.EVENT_CONNECT_ERROR) { args ->
                        Log.w("PartnerWS", "WS error: ${args.firstOrNull()}")
                    }
                    connect()
                }
            } catch (e: Exception) {
                Log.w("PartnerWS", "WS init failed: ${e.message}")
            }
        }

        onDispose {
            try {
                socket?.off()
                socket?.disconnect()
                socket?.close()
            } catch (_: Exception) {}
        }
    }

    val statusUpper = liveStatus.uppercase(Locale.US)
    val atShop = statusUpper.contains("REACHED PICKUP") || statusUpper.contains("REACHED AT PICKUP")
    val hasRiderGps = liveLat != null && liveLng != null &&
        liveLat!!.isFinite() && liveLng!!.isFinite() && !(liveLat == 0.0 && liveLng == 0.0)
    val shopGeo = GeoPoint(baseInfo.shopLat.coerceIn(-85.0, 85.0), baseInfo.shopLng.coerceIn(-180.0, 180.0))
    val riderGeo = if (hasRiderGps) GeoPoint(liveLat!!.coerceIn(-85.0, 85.0), liveLng!!.coerceIn(-180.0, 180.0)) else null
    // Lightweight 1s UI-only clock tick (zero network/polling) for honest "Xs ago" text
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            nowMs = System.currentTimeMillis()
        }
    }
    val secsAgo = ((nowMs - lastUpdateMs).coerceAtLeast(0L) / 1000L).toInt()
    var waitTrackingText by remember { mutableStateOf(false) }
    val updatedText = remember(lastUpdateMs) {
        SimpleDateFormat("hh:mm:ss a", Locale.US).format(Date(lastUpdateMs))
    }

    val cleanPhone = (livePhone ?: "").filter { it.isDigit() || it == '+' }
    val canCall = cleanPhone.count { it.isDigit() } >= 10

    fun cancelPartnerMotion() {
        state.activeRerouteJob?.cancel()
        state.activeRerouteJob = null
        state.predictRunnable?.let { partnerBikeHandler.removeCallbacks(it) }
        state.predictRunnable = null
        state.animator?.cancel()
        state.animator = null
        state.predictAnimator?.cancel()
        state.predictAnimator = null
    }

    fun startPartnerPrediction(map: MapView, tracker: PartnerRouteTracker, confirmedDist: Double) {
        if (state.isStoppedStatus) return
        if (state.gpsFixCount < 2) return
        if (state.measuredSpeedMps < 1.8) return

        val currentDist = state.lastRoadDist ?: confirmedDist
        val maxAllowedDist = minOf(
            confirmedDist + 140.0,
            (tracker.totalMeters - 80.0).coerceAtLeast(confirmedDist)
        )
        val aheadMeters = maxAllowedDist - currentDist
        if (aheadMeters < 5.0) {
            state.isWaitingTracking = true
            waitTrackingText = true
            return
        }

        val speed = state.cruiseSpeedMps.coerceIn(2.4, 7.4)
        val predictDurMs = ((aheadMeters / speed) * 1000.0).toLong().coerceIn(2_000L, 20_000L)
        val endDist = (currentDist + speed * (predictDurMs / 1000.0)).coerceAtMost(maxAllowedDist)
        if (endDist <= currentDist + 2.0) {
            state.isWaitingTracking = true
            waitTrackingText = true
            return
        }

        state.isWaitingTracking = false
        waitTrackingText = false
        state.predictAnimator?.cancel()
        state.predictAnimator = ValueAnimator.ofFloat(currentDist.toFloat(), endDist.toFloat()).apply {
            duration = predictDurMs
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                val curD = (anim.animatedValue as Float).toDouble()
                val (pt, deg) = tracker.at(curD)
                state.riderMarker?.position = pt
                state.riderMarker?.rotation = -deg
                state.routeLine?.setPoints(tracker.remainingFrom(curD))
                state.lastRoadDist = curD
                state.lastAnimatedGeo = pt
                state.lastBearingDeg = deg
                map.postInvalidate()
                if (anim.animatedFraction >= 0.999f) {
                    state.isWaitingTracking = true
                    waitTrackingText = true
                }
            }
            start()
        }
    }

    // Exact 2-step shortest-road reroute — ALWAYS cancels any stale reroute so shortcuts are NEVER ignored!
    fun reroutePartnerAlongRoadsOnly(map: MapView, currentBikePos: GeoPoint, newRiderGeo: GeoPoint) {
        state.activeRerouteJob?.cancel()

        val job = coroutineScope.launch(Dispatchers.IO) {
            val straightM = currentBikePos.distanceToAsDouble(newRiderGeo)
            val step1Road = if (straightM > 10.0) {
                val candidate = fetchPartnerShortestRoad(currentBikePos, newRiderGeo, allowFootShortcut = true)
                if (candidate != null && candidate.size >= 2) {
                    val candLen = PartnerRouteTracker(candidate).totalMeters
                    if (candLen <= straightM * 2.4 + 150.0) candidate else null
                } else null
            } else null

            var step2Road: List<GeoPoint>? = null
            val step2Job = launch {
                step2Road = fetchPartnerShortestRoad(newRiderGeo, shopGeo) ?: listOf(newRiderGeo, shopGeo)
            }

            withContext(Dispatchers.Main) {
                state.predictRunnable?.let { partnerBikeHandler.removeCallbacks(it) }
                state.predictRunnable = null
                state.animator?.cancel()
                state.animator = null
                state.predictAnimator?.cancel()
                state.predictAnimator = null

                val startStep2 = {
                    coroutineScope.launch(Dispatchers.IO) {
                        step2Job.join()
                        val destRoad = step2Road ?: fetchPartnerShortestRoad(newRiderGeo, shopGeo) ?: listOf(newRiderGeo, shopGeo)
                        withContext(Dispatchers.Main) {
                            val nextTracker = if (destRoad.size >= 2) PartnerRouteTracker(destRoad) else null
                            state.routeTracker = nextTracker
                            val snapped = nextTracker?.projectIfClose(newRiderGeo, 25.0) ?: 0.0
                            state.lastRoadDist = if (nextTracker != null) snapped else null
                            state.lastConfirmedRoadDist = if (nextTracker != null) snapped else null
                            state.routeLine?.setPoints(nextTracker?.remainingFrom(snapped) ?: destRoad)
                            state.lastAnimatedGeo = state.riderMarker?.position ?: newRiderGeo
                            map.postInvalidate()
                            if (nextTracker != null) {
                                startPartnerPrediction(map, nextTracker, snapped)
                            }
                        }
                    }
                }

                if (step1Road != null && step1Road.size >= 2) {
                    val bridge = PartnerRouteTracker(step1Road)
                    val steadySpeed = state.cruiseSpeedMps.coerceIn(2.4, 6.9)
                    val durMs = ((bridge.totalMeters / steadySpeed) * 1000.0).toLong().coerceIn(1_800L, 18_000L)
                    val startDeg = state.lastBearingDeg
                    state.routeLine?.setPoints(step1Road)
                    state.animator = ValueAnimator.ofFloat(0f, bridge.totalMeters.toFloat()).apply {
                        duration = durMs
                        interpolator = LinearInterpolator()
                        addUpdateListener { anim ->
                            val dNow = (anim.animatedValue as Float).toDouble()
                            val (pt, rawDeg) = bridge.at(dNow)
                            val curDeg = (state.lastBearingDeg + partnerDelta(state.lastBearingDeg, rawDeg) * 0.28f + 360f) % 360f
                            state.riderMarker?.position = pt
                            state.riderMarker?.rotation = -curDeg
                            state.routeLine?.setPoints(bridge.remainingFrom(dNow))
                            state.lastAnimatedGeo = pt
                            state.lastBearingDeg = curDeg
                            map.postInvalidate()
                            if (anim.animatedFraction >= 0.999f) {
                                startStep2()
                            }
                        }
                        start()
                    }
                } else {
                    val startPos = state.riderMarker?.position ?: currentBikePos
                    val targetDeg = partnerBearing(startPos, newRiderGeo)
                    val durMs = (straightM * 5.0).toLong().coerceIn(700L, 1_500L)
                    state.animator = ValueAnimator.ofFloat(0f, 1f).apply {
                        duration = durMs
                        interpolator = LinearInterpolator()
                        addUpdateListener { anim ->
                            val f = anim.animatedValue as Float
                            val cur = GeoPoint(
                                startPos.latitude + (newRiderGeo.latitude - startPos.latitude) * f,
                                startPos.longitude + (newRiderGeo.longitude - startPos.longitude) * f
                            )
                            val curDeg = (state.lastBearingDeg + partnerDelta(state.lastBearingDeg, targetDeg) * 0.28f + 360f) % 360f
                            state.riderMarker?.position = cur
                            state.riderMarker?.rotation = -curDeg
                            state.lastAnimatedGeo = cur
                            state.lastBearingDeg = curDeg
                            map.postInvalidate()
                            if (anim.animatedFraction >= 0.999f) {
                                startStep2()
                            }
                        }
                        start()
                    }
                }
            }
        }
        state.activeRerouteJob = job
    }

    fun requestShortestToShop(from: GeoPoint, force: Boolean = false) {
        state.activeRerouteJob?.cancel()
        state.activeRerouteJob = coroutineScope.launch(Dispatchers.IO) {
            val fresh = fetchPartnerShortestRoad(from, shopGeo) ?: listOf(from, shopGeo)
            withContext(Dispatchers.Main) {
                val tracker = if (fresh.size >= 2) PartnerRouteTracker(fresh) else null
                state.routeTracker = tracker
                val snapped = tracker?.projectIfClose(from, 25.0) ?: 0.0
                state.lastRoadDist = if (tracker != null) snapped else null
                state.lastConfirmedRoadDist = if (tracker != null) snapped else null
                state.routeLine?.setPoints(tracker?.remainingFrom(snapped) ?: fresh)
                state.mapView?.postInvalidate()
            }
        }
    }

    fun fitPins(map: MapView) {
        val pts = buildList {
            add(shopGeo)
            if (riderGeo != null) add(riderGeo)
        }
        val minLat = pts.minOf { it.latitude }
        val maxLat = pts.maxOf { it.latitude }
        val minLng = pts.minOf { it.longitude }
        val maxLng = pts.maxOf { it.longitude }
        val latPad = maxOf((maxLat - minLat) * 0.45, 0.0025)
        val lngPad = maxOf((maxLng - minLng) * 0.40, 0.0025)
        val north = (maxLat + latPad).coerceIn(-84.9, 84.9)
        val south = (minLat - latPad).coerceIn(-84.9, 84.9)
        val east = (maxLng + lngPad).coerceIn(-179.9, 179.9)
        val west = (minLng - lngPad).coerceIn(-179.9, 179.9)
        if (north <= south || east <= west) return
        map.post {
            try {
                if (map.width > 0 && map.height > 0) {
                    map.zoomToBoundingBox(BoundingBox(north, east, south, west), true, 70)
                } else {
                    map.controller.setCenter(shopGeo)
                    map.controller.setZoom(15.5)
                }
            } catch (_: Exception) {
                try {
                    map.controller.setCenter(shopGeo)
                    map.controller.setZoom(15.5)
                } catch (_: Exception) {}
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> state.mapView?.onResume()
                Lifecycle.Event.ON_PAUSE -> state.mapView?.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            partnerBikeHandler.post {
                cancelPartnerMotion()
            }
            try {
                state.mapView?.onPause()
                state.mapView?.onDetach()
            } catch (_: Exception) {}
            state.mapView = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Rider to Shop • #${order.orderId}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Slate900
                        )
                        Text(
                            text = if (atShop) "Rider at shop • GPS ${secsAgo}s ago"
                            else if (hasRiderGps && (waitTrackingText || secsAgo >= 20)) "Tracking… (waiting for GPS, ${secsAgo}s ago)"
                            else if (hasRiderGps && secsAgo > 12) "Live • GPS ${secsAgo}s ago"
                            else if (hasRiderGps) "Live • GPS ${secsAgo}s ago ($updatedText)"
                            else "Waiting for rider GPS…",
                            fontSize = 11.sp,
                            color = if (atShop) AmberWarning else Slate500,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Slate600)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(315.dp)
                        .background(Slate100)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            if (!partnerBikeOsmReady) {
                                synchronized(PartnerBikeMapState::class.java) {
                                    if (!partnerBikeOsmReady) {
                                        val cfg = Configuration.getInstance()
                                        cfg.userAgentValue = "QuickMeds24Partner/1.0 (https://qwikmeds24.com)"
                                        val base = File(ctx.applicationContext.cacheDir, "osmdroid").apply { mkdirs() }
                                        cfg.osmdroidBasePath = base
                                        cfg.osmdroidTileCache = File(base, "tiles").apply { mkdirs() }
                                        partnerBikeOsmReady = true
                                    }
                                }
                            }

                            MapView(ctx).apply {
                                setTileSource(TileSourceFactory.MAPNIK)
                                setMultiTouchControls(true)
                                zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                                minZoomLevel = 4.0
                                maxZoomLevel = 19.0
                                controller.setZoom(15.5)
                                controller.setCenter(shopGeo)

                                // Solid blue shortest-path line (NO dotted lines!)
                                val poly = Polyline(this).apply {
                                    outlinePaint.color = android.graphics.Color.parseColor("#2563EB")
                                    outlinePaint.strokeWidth = 10f
                                    outlinePaint.strokeCap = Paint.Cap.ROUND
                                    outlinePaint.strokeJoin = Paint.Join.ROUND
                                }
                                val shopM = Marker(this).apply { setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM) }
                                val riderM = Marker(this).apply {
                                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                                    isFlat = true
                                    icon = createPartnerBikeArrow(ctx)
                                }
                                overlays.add(poly)
                                overlays.add(shopM)
                                overlays.add(riderM)

                                state.routeLine = poly
                                state.shopMarker = shopM
                                state.riderMarker = riderM
                                state.mapView = this
                                onResume()
                            }
                        },
                        update = { map ->
                            val shopKey = if (atShop) "Shop • Here" else "Your Shop"
                            state.shopMarker?.let { m ->
                                if (state.cachedShopKey != shopKey) {
                                    state.cachedShopKey = shopKey
                                    m.icon = createPartnerSolidPin(context, shopKey, atShop)
                                }
                                m.position = shopGeo
                            }

                            state.isStoppedStatus = atShop

                            if (riderGeo != null) {
                                state.riderMarker?.setVisible(true)
                                val prevTarget = state.lastTargetGeo
                                val isNewGps = prevTarget == null || prevTarget.distanceToAsDouble(riderGeo) > 1.5

                                if (isNewGps) {
                                    val nowArrival = System.currentTimeMillis()
                                    if (state.lastGpsArrivalMs > 0L && prevTarget != null) {
                                        val rawGapMs = (nowArrival - state.lastGpsArrivalMs).coerceIn(2_000L, 45_000L)
                                        val realDistM = prevTarget.distanceToAsDouble(riderGeo)
                                        val instantSpeed = (realDistM / (rawGapMs / 1000.0)).coerceIn(0.0, 15.0)
                                        state.measuredSpeedMps = if (state.measuredSpeedMps == 0.0) {
                                            instantSpeed
                                        } else {
                                            state.measuredSpeedMps * 0.5 + instantSpeed * 0.5
                                        }
                                        state.cruiseSpeedMps = (state.measuredSpeedMps * 0.60 + 0.4).coerceIn(2.4, 6.9)
                                    }
                                    state.lastGpsArrivalMs = nowArrival
                                    state.gpsFixCount++
                                    state.isWaitingTracking = false
                                    waitTrackingText = false

                                    state.lastTargetGeo = riderGeo
                                    val tracker = state.routeTracker
                                    val bikeNow = state.lastAnimatedGeo
                                    val rawSnapped = tracker?.projectIfClose(riderGeo, maxSnapMeters = 25.0)
                                    val snappedDist = if (rawSnapped != null && tracker != null && bikeNow != null && state.lastRoadDist != null) {
                                        val roadDelta = abs(rawSnapped - state.lastRoadDist!!)
                                        val straightDelta = bikeNow.distanceToAsDouble(riderGeo)
                                        if (roadDelta <= straightDelta * 1.4 + 25.0) rawSnapped else null
                                    } else {
                                        rawSnapped
                                    }

                                    if (tracker != null && snappedDist != null) {
                                        state.lastConfirmedRoadDist = snappedDist
                                        cancelPartnerMotion()
                                        val curDist = state.lastRoadDist
                                        state.riderMarker?.let { m ->
                                            if (curDist == null) {
                                                val (pt, deg) = tracker.at(snappedDist)
                                                m.position = pt
                                                m.rotation = -deg
                                                state.routeLine?.setPoints(tracker.remainingFrom(snappedDist))
                                                state.lastRoadDist = snappedDist
                                                state.lastAnimatedGeo = pt
                                                state.lastBearingDeg = deg
                                                startPartnerPrediction(map, tracker, snappedDist)
                                            } else if (snappedDist < curDist - 4.0) {
                                                val backM = curDist - snappedDist
                                                if (backM > 25.0) {
                                                    val steadySpeed = state.cruiseSpeedMps.coerceIn(2.4, 6.9)
                                                    val backDurMs = ((backM / steadySpeed) * 1000.0).toLong().coerceIn(2_000L, 12_000L)
                                                    val startD = curDist.toFloat()
                                                    val endD = snappedDist.toFloat()
                                                    val startDeg = state.lastBearingDeg
                                                    state.animator = ValueAnimator.ofFloat(startD, endD).apply {
                                                        duration = backDurMs
                                                        interpolator = LinearInterpolator()
                                                        addUpdateListener { anim ->
                                                            val dNow = (anim.animatedValue as Float).toDouble()
                                                            val (pt, rawDeg) = tracker.at(dNow)
                                                            val turnDeg = (rawDeg + 180f) % 360f
                                                            val curDeg = (state.lastBearingDeg + partnerDelta(state.lastBearingDeg, turnDeg) * 0.28f + 360f) % 360f
                                                            m.position = pt
                                                            m.rotation = -curDeg
                                                            state.routeLine?.setPoints(tracker.remainingFrom(dNow))
                                                            state.lastRoadDist = dNow
                                                            state.lastAnimatedGeo = pt
                                                            state.lastBearingDeg = curDeg
                                                            map.postInvalidate()
                                                        }
                                                        start()
                                                    }
                                                }
                                            } else if (abs(snappedDist - curDist) > 1.5) {
                                                val remainingM = snappedDist - curDist
                                                val constSpeedDurMs = ((remainingM / state.cruiseSpeedMps) * 1000.0)
                                                    .toLong().coerceIn(1_500L, 28_000L)
                                                val startD = curDist.toFloat()
                                                val endD = snappedDist.toFloat()
                                                val startDeg = state.lastBearingDeg
                                                state.animator = ValueAnimator.ofFloat(startD, endD).apply {
                                                    duration = constSpeedDurMs
                                                    interpolator = LinearInterpolator()
                                                    addUpdateListener { anim ->
                                                        val dNow = (anim.animatedValue as Float).toDouble()
                                                        val (pt, rawDeg) = tracker.at(dNow)
                                                        val curDeg = (state.lastBearingDeg + partnerDelta(state.lastBearingDeg, rawDeg) * 0.28f + 360f) % 360f
                                                        m.position = pt
                                                        m.rotation = -curDeg
                                                        state.routeLine?.setPoints(tracker.remainingFrom(dNow))
                                                        state.lastRoadDist = dNow
                                                        state.lastAnimatedGeo = pt
                                                        state.lastBearingDeg = curDeg
                                                        map.postInvalidate()
                                                    }
                                                    start()
                                                }
                                                val afterGlide = Runnable {
                                                    startPartnerPrediction(map, tracker, snappedDist)
                                                }
                                                state.predictRunnable = afterGlide
                                                partnerBikeHandler.postDelayed(afterGlide, constSpeedDurMs)
                                            } else {
                                                startPartnerPrediction(map, tracker, snappedDist)
                                            }
                                        }
                                    } else {
                                        cancelPartnerMotion()
                                        state.lastConfirmedRoadDist = null
                                        if (tracker == null || state.lastAnimatedGeo == null) {
                                            state.riderMarker?.position = riderGeo
                                            state.lastAnimatedGeo = riderGeo
                                            requestShortestToShop(riderGeo, force = true)
                                        } else {
                                            val arrowNow = GeoPoint(
                                                state.lastAnimatedGeo!!.latitude,
                                                state.lastAnimatedGeo!!.longitude
                                            )
                                            reroutePartnerAlongRoadsOnly(map, arrowNow, riderGeo)
                                        }
                                    }
                                }
                            } else {
                                cancelPartnerMotion()
                                state.routeLine?.setPoints(emptyList())
                                state.riderMarker?.setVisible(false)
                            }

                            if (!state.initialFitDone) {
                                state.initialFitDone = true
                                fitPins(map)
                            }
                            map.postInvalidate()
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    Column(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { state.mapView?.let { fitPins(it) } },
                            modifier = Modifier
                                .size(36.dp)
                                .background(PureWhite.copy(alpha = 0.95f), CircleShape)
                                .border(1.dp, Slate200, CircleShape)
                        ) {
                            Icon(Icons.Default.MyLocation, contentDescription = "Fit Pins", tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = onRefreshOrder,
                            modifier = Modifier
                                .size(36.dp)
                                .background(PureWhite.copy(alpha = 0.95f), CircleShape)
                                .border(1.dp, Slate200, CircleShape)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = Slate700, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = liveName ?: "Assigning rider…",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Slate900
                        )
                        Text(
                            text = listOfNotNull(liveVehicle, liveCourier ?: "Quick 2W", liveStatus).joinToString(" • "),
                            fontSize = 11.sp,
                            color = Slate600
                        )
                    }

                    Button(
                        enabled = canCall,
                        onClick = {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleanPhone")))
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Call", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private suspend fun fetchPartnerOsrmUrl(urlStr: String): Pair<Double, List<GeoPoint>>? =
    withContext(Dispatchers.IO) {
        try {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("User-Agent", "QuickMeds24Partner/1.0")
            }
            if (conn.responseCode !in 200..299) return@withContext null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val routes = JSONObject(body).optJSONArray("routes") ?: return@withContext null
            var bestRoute: JSONObject? = null
            var bestDist = Double.MAX_VALUE
            for (rIdx in 0 until routes.length()) {
                val r = routes.optJSONObject(rIdx) ?: continue
                val d = r.optDouble("distance", Double.MAX_VALUE)
                if (d < bestDist) {
                    bestDist = d
                    bestRoute = r
                }
            }
            val coords = bestRoute?.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return@withContext null
            if (coords.length() < 2) return@withContext null
            val pts = buildList {
                for (i in 0 until coords.length()) {
                    val p = coords.optJSONArray(i) ?: continue
                    add(GeoPoint(p.getDouble(1), p.getDouble(0)))
                }
            }
            if (pts.size < 2) null else (bestDist to pts)
        } catch (_: Exception) {
            null
        }
    }

private suspend fun fetchPartnerShortestRoad(
    start: GeoPoint,
    end: GeoPoint,
    allowFootShortcut: Boolean = false
): List<GeoPoint>? = withContext(Dispatchers.IO) {
    val q = "${start.longitude},${start.latitude};${end.longitude},${end.latitude}?overview=full&geometries=geojson&alternatives=true"
    val driving = fetchPartnerOsrmUrl("https://router.project-osrm.org/route/v1/driving/$q")
    val straightM = start.distanceToAsDouble(end)
    if (allowFootShortcut && (driving == null || driving.first > straightM * 2.2 + 120.0)) {
        val foot = fetchPartnerOsrmUrl("https://routing.openstreetmap.de/routed-foot/route/v1/foot/$q")
        if (foot != null && (driving == null || foot.first < driving.first * 0.85)) {
            return@withContext foot.second
        }
    }
    driving?.second
}

private class PartnerRouteTracker(private val pts: List<GeoPoint>) {
    private val cum = DoubleArray(pts.size)
    val totalMeters: Double

    init {
        var acc = 0.0
        for (i in 1 until pts.size) {
            acc += pts[i - 1].distanceToAsDouble(pts[i])
            cum[i] = acc
        }
        totalMeters = acc
    }

    fun projectIfClose(raw: GeoPoint, maxSnapMeters: Double): Double? {
        if (pts.size < 2 || totalMeters <= 0.0) return null
        var bestSnap = Double.MAX_VALUE
        var bestAlong = 0.0
        for (i in 0 until pts.size - 1) {
            val a = pts[i]
            val b = pts[i + 1]
            val dx = b.longitude - a.longitude
            val dy = b.latitude - a.latitude
            val lenSq = dx * dx + dy * dy
            val t = if (lenSq > 0.0) {
                (((raw.longitude - a.longitude) * dx + (raw.latitude - a.latitude) * dy) / lenSq).coerceIn(0.0, 1.0)
            } else 0.0
            val proj = GeoPoint(a.latitude + dy * t, a.longitude + dx * t)
            val d = raw.distanceToAsDouble(proj)
            if (d < bestSnap) {
                bestSnap = d
                bestAlong = cum[i] + (cum[i + 1] - cum[i]) * t
            }
        }
        return if (bestSnap <= maxSnapMeters) bestAlong else null
    }

    fun at(distMeters: Double): Pair<GeoPoint, Float> {
        val d = distMeters.coerceIn(0.0, totalMeters)
        for (i in 1 until pts.size) {
            if (cum[i] >= d) {
                val seg = cum[i] - cum[i - 1]
                val f = if (seg > 0.0) (d - cum[i - 1]) / seg else 0.0
                val a = pts[i - 1]
                val b = pts[i]
                return GeoPoint(a.latitude + (b.latitude - a.latitude) * f, a.longitude + (b.longitude - a.longitude) * f) to partnerBearing(a, b)
            }
        }
        return pts.last() to partnerBearing(pts[pts.size - 2], pts.last())
    }

    fun remainingFrom(distMeters: Double): List<GeoPoint> {
        val d = distMeters.coerceIn(0.0, totalMeters)
        val (curPt, _) = at(d)
        val out = mutableListOf(curPt)
        for (i in 1 until pts.size) {
            if (cum[i] > d) out.add(pts[i])
        }
        if (out.size < 2) out.add(pts.last())
        return out
    }
}

private fun partnerDelta(fromDeg: Float, toDeg: Float): Float {
    var diff = (toDeg - fromDeg) % 360f
    if (diff > 180f) diff -= 360f
    if (diff < -180f) diff += 360f
    return diff
}

private fun partnerBearing(from: GeoPoint, to: GeoPoint): Float {
    val lat1 = Math.toRadians(from.latitude)
    val lat2 = Math.toRadians(to.latitude)
    val dLng = Math.toRadians(to.longitude - from.longitude)
    val y = sin(dLng) * cos(lat2)
    val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
    return ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
}

private fun createPartnerBikeArrow(context: Context): BitmapDrawable {
    val d = context.resources.displayMetrics.density
    val scale = 0.62f
    val w = (44f * d * scale).toInt().coerceAtLeast(18)
    val h = (56f * d * scale).toInt().coerceAtLeast(24)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val ds = d * scale
    val cx = w / 2f
    val cy = h / 2f

    c.drawOval(
        RectF(cx - 10f * ds, cy - 19f * ds, cx + 10f * ds, cy + 21f * ds),
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x330F172A }
    )
    val darkTire = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.parseColor("#1E293B") }
    c.drawRoundRect(RectF(cx - 2.6f * ds, cy - 22f * ds, cx + 2.6f * ds, cy - 12f * ds), 2.5f * ds, 2.5f * ds, darkTire)
    c.drawRoundRect(RectF(cx - 2.8f * ds, cy + 12f * ds, cx + 2.8f * ds, cy + 21f * ds), 2.6f * ds, 2.6f * ds, darkTire)

    val chassis = RectF(cx - 7.5f * ds, cy - 16f * ds, cx + 7.5f * ds, cy + 16f * ds)
    c.drawRoundRect(chassis, 7f * ds, 7f * ds, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
    c.drawRoundRect(chassis, 7f * ds, 7f * ds, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * ds
        color = android.graphics.Color.parseColor("#94A3B8")
    })
    c.drawOval(
        RectF(cx - 3.6f * ds, cy - 17f * ds, cx + 3.6f * ds, cy - 12.5f * ds),
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.parseColor("#FEF08A") }
    )
    val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#0F172A")
        strokeWidth = 2.8f * ds
        strokeCap = Paint.Cap.ROUND
    }
    c.drawLine(cx - 13f * ds, cy - 10f * ds, cx + 13f * ds, cy - 10f * ds, barPaint)
    c.drawCircle(cx - 13f * ds, cy - 10f * ds, 2.3f * ds, darkTire)
    c.drawCircle(cx + 13f * ds, cy - 10f * ds, 2.3f * ds, darkTire)

    val bagRect = RectF(cx - 7.8f * ds, cy + 4.5f * ds, cx + 7.8f * ds, cy + 16.5f * ds)
    c.drawRoundRect(bagRect, 3.2f * ds, 3.2f * ds, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#1D4ED8")
    })
    val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
    c.drawRect(cx - 1.2f * ds, bagRect.centerY() - 3.6f * ds, cx + 1.2f * ds, bagRect.centerY() + 3.6f * ds, whitePaint)
    c.drawRect(cx - 3.6f * ds, bagRect.centerY() - 1.2f * ds, cx + 3.6f * ds, bagRect.centerY() + 1.2f * ds, whitePaint)

    c.drawRoundRect(
        RectF(cx - 9.2f * ds, cy - 6.5f * ds, cx + 9.2f * ds, cy + 4.5f * ds),
        5.2f * ds, 5.2f * ds,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.parseColor("#0F172A") }
    )
    c.drawCircle(cx, cy - 1.5f * ds, 6.4f * ds, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#FACC15")
    })
    c.drawArc(
        RectF(cx - 4.8f * ds, cy - 6.6f * ds, cx + 4.8f * ds, cy + 2.2f * ds),
        210f, 120f, false,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.8f * ds
            strokeCap = Paint.Cap.ROUND
            color = android.graphics.Color.parseColor("#0F172A")
        }
    )

    return BitmapDrawable(context.resources, bmp)
}

private fun createPartnerPulseHalo(context: Context): BitmapDrawable {
    val d = context.resources.displayMetrics.density
    val size = (64f * d).toInt()
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val cx = size / 2f
    val cy = size / 2f
    c.drawCircle(cx, cy, 28f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x382563EB })
    c.drawCircle(cx, cy, 28f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * d
        color = 0x662563EB
    })
    return BitmapDrawable(context.resources, bmp)
}

private fun createPartnerSolidPin(context: Context, label: String, atShop: Boolean): BitmapDrawable {
    val d = context.resources.displayMetrics.density
    val bg = android.graphics.Color.parseColor(if (atShop) "#D97706" else "#16A34A")
    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 10f * d
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }
    val w = maxOf(tp.measureText(label) + 16f * d, 30f * d).toInt()
    val h = (26f * d).toInt()
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val rect = RectF(1f * d, 1f * d, w - 1f * d, 19f * d)
    c.drawRoundRect(rect, 9f * d, 9f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg })
    val ty = rect.centerY() - (tp.descent() + tp.ascent()) / 2f
    c.drawText(label, w / 2f, ty, tp)
    val tri = Path().apply {
        moveTo(w / 2f - 4f * d, 18.5f * d)
        lineTo(w / 2f + 4f * d, 18.5f * d)
        lineTo(w / 2f, 25f * d)
        close()
    }
    c.drawPath(tri, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg })
    return BitmapDrawable(context.resources, bmp)
}
