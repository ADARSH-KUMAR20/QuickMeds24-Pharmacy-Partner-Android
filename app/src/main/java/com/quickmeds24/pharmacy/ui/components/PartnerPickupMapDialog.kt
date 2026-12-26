package com.quickmeds24.pharmacy.ui.components

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.view.animation.DecelerateInterpolator
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Phone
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
import com.quickmeds24.pharmacy.data.model.Order
import com.quickmeds24.pharmacy.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
import java.net.URL
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Native 60fps osmdroid pickup-only map dialog for Pharmacy Partners.
 * - Zero WebView, zero API key, zero Google Cloud billing
 * - Official OpenStreetMap MAPNIK street tiles + on-device disk caching
 * - Opens ONLY for accepted orders BEFORE pickup
 * - Auto-refreshes every 4s while open, auto-closes the moment pickup completes
 */
@Composable
fun PartnerPickupMapDialog(
    order: Order,
    onRefreshOrder: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val info = order.riderInfo

    LaunchedEffect(Unit) {
        val cfg = Configuration.getInstance()
        cfg.userAgentValue = "QuickMeds24Partner/1.0 (https://qwikmeds24.com)"
        val base = File(context.cacheDir, "osmdroid").apply { mkdirs() }
        cfg.osmdroidBasePath = base
        cfg.osmdroidTileCache = File(base, "tiles").apply { mkdirs() }
    }

    // Automatically stop & close once order is picked up or no longer pre-pickup
    LaunchedEffect(info?.isPrePickup) {
        if (info == null || !info.isPrePickup) {
            onDismiss()
        }
    }

    // Light 4s polling ONLY while this pickup map dialog is visible
    LaunchedEffect(order.id) {
        while (true) {
            delay(4000L)
            onRefreshOrder()
        }
    }

    if (info == null || !info.isPrePickup) return

    val statusUpper = info.statusName.uppercase()
    val atShop = statusUpper.contains("REACHED PICKUP") || statusUpper.contains("REACHED AT PICKUP")
    val hasRiderGps = info.riderLat != null && info.riderLng != null && !(info.riderLat == 0.0 && info.riderLng == 0.0)
    val cleanPhone = (info.phone ?: "").filter { it.isDigit() || it == '+' }
    val canCall = cleanPhone.count { it.isDigit() } >= 10

    // Fetch Rider -> Shop road route ONCE, and auto-reroute (max once / 10s) if rider takes a different road > 90m away!
    var routePoints by remember { mutableStateOf<List<GeoPoint>>(emptyList()) }
    var lockedOrigin by remember { mutableStateOf<GeoPoint?>(null) }
    var lastRerouteMs by remember { mutableStateOf(0L) }
    var rerouteTrigger by remember { mutableStateOf(0) }
    LaunchedEffect(hasRiderGps, info.shopLat, info.shopLng) {
        if (hasRiderGps && lockedOrigin == null) {
            val start = GeoPoint(info.riderLat!!, info.riderLng!!)
            val end = GeoPoint(info.shopLat, info.shopLng)
            lockedOrigin = start
            routePoints = fetchPartnerOsrmLine(start, end) ?: listOf(start, end)
        }
    }
    LaunchedEffect(rerouteTrigger) {
        if (rerouteTrigger == 0 || !hasRiderGps) return@LaunchedEffect
        val start = GeoPoint(info.riderLat!!, info.riderLng!!)
        val end = GeoPoint(info.shopLat, info.shopLng)
        val fresh = fetchPartnerOsrmLine(start, end)
        if (fresh != null && fresh.size >= 2) {
            lockedOrigin = start
            routePoints = fresh
        }
    }

    var mapRef by remember { mutableStateOf<MapView?>(null) }
    var shopMarkerRef by remember { mutableStateOf<Marker?>(null) }
    var riderMarkerRef by remember { mutableStateOf<Marker?>(null) }
    var lineRef by remember { mutableStateOf<Polyline?>(null) }
    var initialFitDone by remember { mutableStateOf(false) }
    var lastRoadDist by remember { mutableStateOf<Double?>(null) }
    var lastGeo by remember { mutableStateOf<GeoPoint?>(null) }
    var lastBearing by remember { mutableStateOf(0f) }
    var animator by remember { mutableStateOf<ValueAnimator?>(null) }

    fun fitCamera(map: MapView) {
        val pts = buildList {
            add(GeoPoint(info.shopLat, info.shopLng))
            if (hasRiderGps) add(GeoPoint(info.riderLat!!, info.riderLng!!))
        }
        val minLat = pts.minOf { it.latitude }
        val maxLat = pts.maxOf { it.latitude }
        val minLng = pts.minOf { it.longitude }
        val maxLng = pts.maxOf { it.longitude }
        val latPad = maxOf((maxLat - minLat) * 0.45, 0.0025)
        val lngPad = maxOf((maxLng - minLng) * 0.40, 0.0025)
        val box = BoundingBox(maxLat + latPad, maxLng + lngPad, minLat - latPad, minLng - lngPad)
        map.post {
            try {
                map.zoomToBoundingBox(box, true, 70)
            } catch (_: Exception) {
                map.controller.setCenter(GeoPoint(info.shopLat, info.shopLng))
                map.controller.setZoom(15.5)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            animator?.cancel()
            mapRef?.onDetach()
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
                // Header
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
                            text = if (atShop) "Rider arrived at your shop! Hand over order."
                            else if (hasRiderGps) "Heading to your shop • stops after pickup"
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

                // Native osmdroid Street Map (Rider -> Your Shop)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(310.dp)
                        .background(Slate100)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            val cfg = Configuration.getInstance()
                            cfg.userAgentValue = "QuickMeds24Partner/1.0 (https://qwikmeds24.com)"
                            val base = File(ctx.cacheDir, "osmdroid").apply { mkdirs() }
                            cfg.osmdroidBasePath = base
                            cfg.osmdroidTileCache = File(base, "tiles").apply { mkdirs() }

                            MapView(ctx).apply {
                                setTileSource(TileSourceFactory.MAPNIK)
                                setMultiTouchControls(true)
                                zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                                minZoomLevel = 4.0
                                maxZoomLevel = 19.0
                                controller.setZoom(15.5)
                                controller.setCenter(GeoPoint(info.shopLat, info.shopLng))

                                val poly = Polyline(this).apply {
                                    outlinePaint.color = android.graphics.Color.parseColor("#D97706")
                                    outlinePaint.strokeWidth = 10f
                                    outlinePaint.strokeCap = Paint.Cap.ROUND
                                    outlinePaint.strokeJoin = Paint.Join.ROUND
                                    outlinePaint.pathEffect = DashPathEffect(floatArrayOf(20f, 14f), 0f)
                                }
                                val shopM = Marker(this).apply { setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM) }
                                val riderM = Marker(this).apply { setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER) }
                                overlays.add(poly)
                                overlays.add(shopM)
                                overlays.add(riderM)

                                lineRef = poly
                                shopMarkerRef = shopM
                                riderMarkerRef = riderM
                                mapRef = this
                                onResume()
                            }
                        },
                        update = { map ->
                            val shopGeo = GeoPoint(info.shopLat, info.shopLng)
                            shopMarkerRef?.apply {
                                position = shopGeo
                                icon = createShopPinDrawable(
                                    context,
                                    if (atShop) "Your Shop • Here" else "Your Shop",
                                    atShop
                                )
                            }

                            if (hasRiderGps) {
                                val rawTarget = GeoPoint(info.riderLat!!, info.riderLng!!)
                                val startGeo = lockedOrigin ?: rawTarget
                                val activeRoad = routePoints.ifEmpty { listOf(startGeo, shopGeo) }
                                val tracker = if (activeRoad.size >= 2) PartnerRoadTracker(activeRoad) else null
                                val projDist = tracker?.projectIfClose(rawTarget, 90.0)

                                riderMarkerRef?.let { m ->
                                    m.setVisible(true)
                                    if (tracker != null && projDist != null) {
                                        val prevD = lastRoadDist
                                        if (prevD == null) {
                                            val (pt, deg) = tracker.at(projDist)
                                            m.position = pt
                                            m.icon = createPartnerRiderArrow(context, deg)
                                            lineRef?.setPoints(tracker.remaining(projDist))
                                            lastRoadDist = projDist
                                            lastGeo = pt
                                            lastBearing = deg
                                        } else if (kotlin.math.abs(projDist - prevD) > 4.0) {
                                            animator?.cancel()
                                            val startDeg = lastBearing
                                            val dDelta = kotlin.math.abs(projDist - prevD)
                                            val animDur = when {
                                                dDelta > 150 -> 1000L
                                                dDelta > 60 -> 1300L
                                                else -> 1600L
                                            }
                                            animator = ValueAnimator.ofFloat(prevD.toFloat(), projDist.toFloat()).apply {
                                                duration = animDur
                                                interpolator = DecelerateInterpolator()
                                                addUpdateListener { anim ->
                                                    val curD = (anim.animatedValue as Float).toDouble()
                                                    val (pt, rawDeg) = tracker.at(curD)
                                                    val targetDeg = if (projDist >= prevD) rawDeg else (rawDeg + 180f) % 360f
                                                    val curDeg = startDeg + partnerAngleDelta(startDeg, targetDeg) * anim.animatedFraction
                                                    m.position = pt
                                                    m.icon = createPartnerRiderArrow(context, curDeg)
                                                    lineRef?.setPoints(tracker.remaining(curD))
                                                    lastRoadDist = curD
                                                    lastGeo = pt
                                                    lastBearing = curDeg
                                                    map.invalidate()
                                                }
                                                start()
                                            }
                                        }
                                    } else {
                                        // Rider took a different road -> live reroute (max once / 10s) & keep arrow moving!
                                        val nowMs = System.currentTimeMillis()
                                        if (activeRoad.size >= 2 && nowMs - lastRerouteMs >= 10_000L) {
                                            lastRerouteMs = nowMs
                                            rerouteTrigger++
                                        }
                                        lastRoadDist = null
                                        lineRef?.setPoints(listOf(rawTarget, shopGeo))
                                        val prev = lastGeo
                                        if (prev == null) {
                                            m.position = rawTarget
                                            m.icon = createPartnerRiderArrow(context, lastBearing)
                                            lastGeo = rawTarget
                                        } else if (prev.distanceToAsDouble(rawTarget) > 4.0) {
                                            val startDeg = lastBearing
                                            val targetDeg = partnerBearingDeg(prev, rawTarget)
                                            val angleDiff = partnerAngleDelta(startDeg, targetDeg)
                                            val jumpD = prev.distanceToAsDouble(rawTarget)
                                            val animDur = when {
                                                jumpD > 150 -> 950L
                                                jumpD > 60 -> 1250L
                                                else -> 1550L
                                            }
                                            animator?.cancel()
                                            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                                                duration = animDur
                                                interpolator = DecelerateInterpolator()
                                                addUpdateListener { anim ->
                                                    val f = anim.animatedValue as Float
                                                    val cur = GeoPoint(
                                                        prev.latitude + (rawTarget.latitude - prev.latitude) * f,
                                                        prev.longitude + (rawTarget.longitude - prev.longitude) * f
                                                    )
                                                    val curDeg = startDeg + angleDiff * f
                                                    m.position = cur
                                                    m.icon = createPartnerRiderArrow(context, curDeg)
                                                    lastGeo = cur
                                                    lastBearing = curDeg
                                                    map.invalidate()
                                                }
                                                start()
                                            }
                                        }
                                    }
                                }
                            } else {
                                lineRef?.setPoints(emptyList())
                                riderMarkerRef?.setVisible(false)
                            }

                            if (!initialFitDone) {
                                initialFitDone = true
                                fitCamera(map)
                            }
                            map.invalidate()
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    IconButton(
                        onClick = {
                            mapRef?.let { fitCamera(it) }
                            onRefreshOrder()
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .size(36.dp)
                            .background(PureWhite.copy(alpha = 0.95f), CircleShape)
                            .border(1.dp, Slate200, CircleShape)
                    ) {
                        Icon(Icons.Default.MyLocation, contentDescription = "Recenter", tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                    }
                }

                // Rider details footer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = info.name ?: "Assigning rider…",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Slate900
                        )
                        Text(
                            text = listOfNotNull(
                                info.vehicleNumber,
                                info.courierName ?: "Quick 2W",
                                info.statusName
                            ).joinToString(" • "),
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
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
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

private suspend fun fetchPartnerOsrmLine(start: GeoPoint, end: GeoPoint): List<GeoPoint>? =
    withContext(Dispatchers.IO) {
        try {
            val url = URL(
                "https://router.project-osrm.org/route/v1/driving/" +
                    "${start.longitude},${start.latitude};${end.longitude},${end.latitude}" +
                    "?overview=full&geometries=geojson"
            )
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("User-Agent", "QuickMeds24Partner/1.0")
            }
            if (conn.responseCode !in 200..299) return@withContext null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val coords = JSONObject(body)
                .optJSONArray("routes")
                ?.optJSONObject(0)
                ?.optJSONObject("geometry")
                ?.optJSONArray("coordinates")
                ?: return@withContext null
            if (coords.length() < 2) return@withContext null
            buildList {
                for (i in 0 until coords.length()) {
                    val p = coords.optJSONArray(i) ?: continue
                    add(GeoPoint(p.getDouble(1), p.getDouble(0)))
                }
            }
        } catch (_: Exception) {
            null
        }
    }

private class PartnerRoadTracker(private val pts: List<GeoPoint>) {
    private val cum = DoubleArray(pts.size)
    private val total: Double
    init {
        var acc = 0.0
        for (i in 1 until pts.size) { acc += pts[i - 1].distanceToAsDouble(pts[i]); cum[i] = acc }
        total = acc
    }
    fun projectIfClose(raw: GeoPoint, maxSnap: Double): Double? {
        if (pts.size < 2 || total <= 0.0) return null
        var best = Double.MAX_VALUE; var along = 0.0
        for (i in 0 until pts.size - 1) {
            val a = pts[i]; val b = pts[i + 1]
            val dx = b.longitude - a.longitude; val dy = b.latitude - a.latitude
            val lsq = dx * dx + dy * dy
            val t = if (lsq > 0.0) (((raw.longitude - a.longitude) * dx + (raw.latitude - a.latitude) * dy) / lsq).coerceIn(0.0, 1.0) else 0.0
            val p = GeoPoint(a.latitude + dy * t, a.longitude + dx * t)
            val d = raw.distanceToAsDouble(p)
            if (d < best) { best = d; along = cum[i] + (cum[i + 1] - cum[i]) * t }
        }
        return if (best <= maxSnap) along else null
    }
    fun at(dist: Double): Pair<GeoPoint, Float> {
        val d = dist.coerceIn(0.0, total)
        for (i in 1 until pts.size) {
            if (cum[i] >= d) {
                val seg = cum[i] - cum[i - 1]
                val f = if (seg > 0.0) (d - cum[i - 1]) / seg else 0.0
                val a = pts[i - 1]; val b = pts[i]
                return GeoPoint(a.latitude + (b.latitude - a.latitude) * f, a.longitude + (b.longitude - a.longitude) * f) to partnerBearingDeg(a, b)
            }
        }
        return pts.last() to partnerBearingDeg(pts[pts.size - 2], pts.last())
    }
    fun remaining(dist: Double): List<GeoPoint> {
        val d = dist.coerceIn(0.0, total)
        val out = mutableListOf(at(d).first)
        for (i in 1 until pts.size) { if (cum[i] > d) out.add(pts[i]) }
        if (out.size < 2) out.add(pts.last())
        return out
    }
}

private fun partnerAngleDelta(fromDeg: Float, toDeg: Float): Float {
    var diff = (toDeg - fromDeg) % 360f
    if (diff > 180f) diff -= 360f
    if (diff < -180f) diff += 360f
    return diff
}

private fun partnerBearingDeg(from: GeoPoint, to: GeoPoint): Float {
    val lat1 = Math.toRadians(from.latitude)
    val lat2 = Math.toRadians(to.latitude)
    val dLng = Math.toRadians(to.longitude - from.longitude)
    val y = sin(dLng) * cos(lat2)
    val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
    return ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
}

private fun createShopPinDrawable(context: Context, label: String, atShop: Boolean): BitmapDrawable {
    val d = context.resources.displayMetrics.density
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor(if (atShop) "#92400E" else "#166534")
        textSize = 10.5f * d
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }
    val chipW = textPaint.measureText(label) + 14f * d
    val chipH = 20f * d
    val dotR = 12f * d
    val gap = 4f * d
    val w = maxOf(chipW + 6f * d, dotR * 2 + 8f * d).toInt()
    val h = (chipH + gap + dotR * 2 + 6f * d).toInt()
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val cx = w / 2f
    val rect = RectF(cx - chipW / 2f, 2f * d, cx + chipW / 2f, 2f * d + chipH)
    c.drawRoundRect(rect, chipH / 2f, chipH / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor(if (atShop) "#FEF3C7" else "#DCFCE7")
    })
    c.drawRoundRect(rect, chipH / 2f, chipH / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * d
        color = android.graphics.Color.WHITE
    })
    c.drawText(label, cx, rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
    val cy = rect.bottom + gap + dotR
    c.drawCircle(cx, cy, dotR + 2f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
    c.drawCircle(cx, cy, dotR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.parseColor("#0F766E") })
    val bar = 2.6f * d
    val len = 6.2f * d
    val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
    c.drawRect(cx - bar / 2f, cy - len, cx + bar / 2f, cy + len, crossPaint)
    c.drawRect(cx - len, cy - bar / 2f, cx + len, cy + bar / 2f, crossPaint)
    return BitmapDrawable(context.resources, bmp)
}

private fun createPartnerRiderArrow(context: Context, bearingDeg: Float): BitmapDrawable {
    val d = context.resources.displayMetrics.density
    val size = (44f * d).toInt()
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val cx = size / 2f
    val cy = size / 2f
    c.drawCircle(cx, cy, 20f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x330F766E })
    c.drawCircle(cx, cy, 14f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
    c.drawCircle(cx, cy, 12f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.parseColor("#0F766E") })
    c.save()
    c.rotate(bearingDeg, cx, cy)
    val arrow = Path().apply {
        moveTo(cx, cy - 6.8f * d)
        lineTo(cx + 5.5f * d, cy + 5.5f * d)
        lineTo(cx, cy + 2.6f * d)
        lineTo(cx - 5.5f * d, cy + 5.5f * d)
        close()
    }
    c.drawPath(arrow, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
    c.restore()
    return BitmapDrawable(context.resources, bmp)
}
