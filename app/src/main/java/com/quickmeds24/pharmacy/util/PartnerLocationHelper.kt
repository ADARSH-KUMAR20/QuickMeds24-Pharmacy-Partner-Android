package com.quickmeds24.pharmacy.util

import android.annotation.SuppressLint
import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class PickedLocation(
    val addressLine: String,
    val city: String,
    val state: String,
    val pincode: String,
    val latitude: Double,
    val longitude: Double
)

/**
 * Free, zero-billing location helper:
 * 1. Instant curated matches for key Greater Noida / Alpha landmarks (handles "alpha1 metro", "alpha 1", etc.)
 * 2. Normalized OpenStreetMap Nominatim search (India)
 * 3. Android built-in Geocoder fallback
 */
object PartnerLocationHelper {

    private val localLandmarks = listOf(
        PickedLocation(
            addressLine = "Alpha 1 Metro Station, Alpha I, Greater Noida, Uttar Pradesh 201310",
            city = "Greater Noida",
            state = "Uttar Pradesh",
            pincode = "201310",
            latitude = 28.4731,
            longitude = 77.5100
        ),
        PickedLocation(
            addressLine = "Alpha 1 Commercial Belt, Block A, Alpha I, Greater Noida, Uttar Pradesh 201310",
            city = "Greater Noida",
            state = "Uttar Pradesh",
            pincode = "201310",
            latitude = 28.4744,
            longitude = 77.5112
        ),
        PickedLocation(
            addressLine = "Alpha 2 Main Market, Alpha II, Greater Noida, Uttar Pradesh 201310",
            city = "Greater Noida",
            state = "Uttar Pradesh",
            pincode = "201310",
            latitude = 28.4775,
            longitude = 77.5145
        ),
        PickedLocation(
            addressLine = "Beta 1 Market, Beta I, Greater Noida, Uttar Pradesh 201310",
            city = "Greater Noida",
            state = "Uttar Pradesh",
            pincode = "201310",
            latitude = 28.4685,
            longitude = 77.5030
        ),
        PickedLocation(
            addressLine = "Beta 2 Main Market, Beta II, Greater Noida, Uttar Pradesh 201310",
            city = "Greater Noida",
            state = "Uttar Pradesh",
            pincode = "201310",
            latitude = 28.4718,
            longitude = 77.5065
        ),
        PickedLocation(
            addressLine = "Gamma 1 Market, Gamma I, Greater Noida, Uttar Pradesh 201310",
            city = "Greater Noida",
            state = "Uttar Pradesh",
            pincode = "201310",
            latitude = 28.4810,
            longitude = 77.5015
        ),
        PickedLocation(
            addressLine = "Pari Chowk Metro Station, Greater Noida, Uttar Pradesh 201310",
            city = "Greater Noida",
            state = "Uttar Pradesh",
            pincode = "201310",
            latitude = 28.4648,
            longitude = 77.5068
        ),
        PickedLocation(
            addressLine = "Knowledge Park II Metro Station, Greater Noida, Uttar Pradesh 201310",
            city = "Greater Noida",
            state = "Uttar Pradesh",
            pincode = "201310",
            latitude = 28.4584,
            longitude = 77.5012
        ),
        PickedLocation(
            addressLine = "Delta 1 Metro Station, Greater Noida, Uttar Pradesh 201310",
            city = "Greater Noida",
            state = "Uttar Pradesh",
            pincode = "201310",
            latitude = 28.4792,
            longitude = 77.5236
        )
    )

    private fun normalizeQuery(raw: String): String {
        return raw.trim()
            .replace(Regex("(?i)(alpha|beta|gamma|delta|sector)(\\d+)"), "$1 $2")
            .replace(Regex("\\s+"), " ")
    }

    private fun compact(text: String): String =
        text.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(context: Context): PickedLocation? = withContext(Dispatchers.IO) {
        try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return@withContext null
            val candidates = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
            var best: Location? = null
            for (provider in candidates) {
                try {
                    val loc = lm.getLastKnownLocation(provider)
                    if (loc != null && (best == null || loc.accuracy < best.accuracy)) {
                        best = loc
                    }
                } catch (_: Exception) {
                }
            }
            val location = best ?: return@withContext null
            reverseGeocode(context, location.latitude, location.longitude)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun searchAddress(context: Context, query: String): List<PickedLocation> = withContext(Dispatchers.IO) {
        val raw = query.trim()
        if (raw.length < 2) return@withContext emptyList()

        val normalized = normalizeQuery(raw)
        val tokens = normalized.lowercase(Locale.US)
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
        val compactQuery = compact(raw)

        // 1. Instant local landmark match (ignores spacing/case like "alpha1 metro" or "alpha1metro")
        val landmarkHits = localLandmarks.filter { lm ->
            val hay = lm.addressLine.lowercase(Locale.US)
            val hayCompact = compact(lm.addressLine)
            hayCompact.contains(compactQuery) || tokens.all { hay.contains(it) }
        }

        val combined = mutableListOf<PickedLocation>()
        combined.addAll(landmarkHits)

        // 2. Free OpenStreetMap Nominatim lookup (works reliably even when Android Geocoder fails)
        val nominatimHits = fetchNominatim(normalized)
        for (item in nominatimHits) {
            val dup = combined.any {
                Math.abs(it.latitude - item.latitude) < 0.0008 &&
                    Math.abs(it.longitude - item.longitude) < 0.0008
            }
            if (!dup) combined.add(item)
        }

        // 3. Android Geocoder fallback if Nominatim + landmarks gave fewer than 3 hits
        if (combined.size < 3 && Geocoder.isPresent()) {
            try {
                val geocoder = Geocoder(context, Locale("en", "IN"))
                val searchVariants = listOf(normalized, "$normalized, Greater Noida, India").distinct()
                for (q in searchVariants) {
                    @Suppress("DEPRECATION")
                    val results: List<Address> = geocoder.getFromLocationName(q, 5).orEmpty()
                    for (addr in results) {
                        val picked = addressToPicked(addr, addr.latitude, addr.longitude)
                        val dup = combined.any {
                            Math.abs(it.latitude - picked.latitude) < 0.0008 &&
                                Math.abs(it.longitude - picked.longitude) < 0.0008
                        }
                        if (!dup) combined.add(picked)
                    }
                    if (combined.size >= 5) break
                }
            } catch (_: Exception) {
            }
        }

        combined.take(6)
    }

    private fun fetchNominatim(query: String): List<PickedLocation> {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = URL("https://nominatim.openstreetmap.org/search?q=$encoded&format=json&addressdetails=1&countrycodes=in&limit=5")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4500
                readTimeout = 4500
                setRequestProperty("User-Agent", "QuickMeds24-Partner/1.0")
            }
            val code = conn.responseCode
            if (code !in 200..299) return emptyList()
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONArray(body)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val lat = obj.optString("lat").toDoubleOrNull() ?: continue
                    val lng = obj.optString("lon").toDoubleOrNull() ?: continue
                    val display = obj.optString("display_name")
                    val addrObj = obj.optJSONObject("address")
                    val city = addrObj?.optString("city")?.ifBlank { null }
                        ?: addrObj?.optString("town")?.ifBlank { null }
                        ?: addrObj?.optString("county")?.ifBlank { null }
                        ?: "Greater Noida"
                    val state = addrObj?.optString("state")?.ifBlank { null } ?: "Uttar Pradesh"
                    val postcode = addrObj?.optString("postcode")?.ifBlank { null } ?: "201310"
                    add(
                        PickedLocation(
                            addressLine = display,
                            city = city,
                            state = state,
                            pincode = postcode,
                            latitude = lat,
                            longitude = lng
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun reverseGeocode(context: Context, lat: Double, lng: Double): PickedLocation {
        if (Geocoder.isPresent()) {
            try {
                val geocoder = Geocoder(context, Locale("en", "IN"))
                @Suppress("DEPRECATION")
                val list = geocoder.getFromLocation(lat, lng, 1)
                if (!list.isNullOrEmpty()) {
                    return addressToPicked(list[0], lat, lng)
                }
            } catch (_: Exception) {
            }
        }
        return PickedLocation(
            addressLine = "GPS Location (${String.format(Locale.US, "%.4f, %.4f", lat, lng)})",
            city = "Greater Noida",
            state = "Uttar Pradesh",
            pincode = "201310",
            latitude = lat,
            longitude = lng
        )
    }

    private fun addressToPicked(addr: Address, lat: Double, lng: Double): PickedLocation {
        val full = (0..addr.maxAddressLineIndex)
            .mapNotNull { addr.getAddressLine(it) }
            .joinToString(", ")
            .ifBlank { listOfNotNull(addr.subLocality, addr.locality, addr.adminArea).joinToString(", ") }
        return PickedLocation(
            addressLine = full,
            city = addr.locality ?: addr.subAdminArea ?: "Greater Noida",
            state = addr.adminArea ?: "Uttar Pradesh",
            pincode = addr.postalCode ?: "201310",
            latitude = lat,
            longitude = lng
        )
    }
}


