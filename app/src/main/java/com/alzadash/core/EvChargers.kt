package com.alzadash.core

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.concurrent.thread

/** An EV charging station from OpenStreetMap. */
data class Charger(
    val name: String, val lat: Double, val lng: Double, val km: Double,
    val operator: String = "", val plugs: List<String> = emptyList(), val kw: String = "", val capacity: Int = 0,
)

/**
 * Nearest EV chargers for the Custom page (4.19), from OpenStreetMap through the public
 * Overpass API (amenity=charging_station within 10 km). Refreshed when the car has moved
 * more than 2 km or after 30 minutes.
 */
object EvChargers {
    @Volatile var list: List<Charger> = emptyList(); private set
    @Volatile var loading = false; private set
    @Volatile var error: String? = null; private set
    private var at = 0L
    private var lastLat = 0.0
    private var lastLng = 0.0

    fun refresh(lat: Double, lng: Double) {
        val moved = Feeds.distanceKm(lat, lng, lastLat, lastLng) > 2.0
        if (loading || (!moved && System.currentTimeMillis() - at < 30 * 60_000)) return
        loading = true
        at = System.currentTimeMillis()
        lastLat = lat
        lastLng = lng
        thread(name = "ev") {
            try {
                val q = "[out:json][timeout:20];node(around:10000,$lat,$lng)[amenity=charging_station];out 60;"
                val c = URL("https://overpass-api.de/api/interpreter?data=" + URLEncoder.encode(q, "UTF-8")).openConnection() as HttpURLConnection
                c.connectTimeout = 10000
                c.readTimeout = 25000
                c.setRequestProperty("User-Agent", "Autodash (Android)")
                list = parse(c.inputStream.bufferedReader().use { it.readText() }, lat, lng)
                error = if (list.isEmpty()) "No chargers within 10 km" else null
            } catch (_: Exception) {
                error = "Couldn't reach OpenStreetMap"
                at = 0L
            } finally {
                loading = false
            }
        }
    }

    private val PLUGS = listOf("type2_combo" to "CCS2", "type2" to "Type 2", "chademo" to "CHAdeMO", "type1" to "Type 1",
        "gb_t" to "GB/T", "type2_cable" to "Type 2 cable", "tesla_supercharger" to "Tesla")

    fun parse(json: String, lat: Double, lng: Double): List<Charger> {
        val els = JSONObject(json).optJSONArray("elements") ?: return emptyList()
        return (0 until els.length()).mapNotNull { i ->
            val o = els.optJSONObject(i) ?: return@mapNotNull null
            val t = o.optJSONObject("tags") ?: JSONObject()
            val la = o.optDouble("lat")
            val ln = o.optDouble("lon")
            if (la.isNaN() || ln.isNaN()) return@mapNotNull null
            val plugs = PLUGS.filter { (k, _) -> t.has("socket:$k") && t.optString("socket:$k") != "no" }.map { it.second }
            val kw = PLUGS.firstNotNullOfOrNull { (k, _) -> t.optString("socket:$k:output").takeIf { it.isNotBlank() } }
                ?: t.optString("charging_station:output")
            Charger(
                t.optString("name").ifBlank { t.optString("operator").ifBlank { t.optString("brand").ifBlank { "Charger" } } },
                la, ln, Feeds.distanceKm(lat, lng, la, ln), t.optString("operator"), plugs, kw, t.optInt("capacity", 0),
            )
        }.sortedBy { it.km }
    }
}
