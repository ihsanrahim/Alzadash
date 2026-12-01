package com.alzadash.core

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** One hour of the forecast. */
data class Hour(val hour: Int, val tempC: Double, val code: Int, val rainPct: Int)

/** This week's pump prices in RM per litre, and the change from last week. */
data class FuelPrices(
    val date: String,
    val ron95: Double, val ron97: Double, val diesel: Double,
    val d95: Double = 0.0, val d97: Double = 0.0, val dDiesel: Double = 0.0,
)

/** RM for one unit of [code] (Bank Negara's middle rate, or the average of buying and selling). */
data class FxRate(val code: String, val rm: Double, val unit: Int)

/** A weather warning or a nearby earthquake. */
data class Alert(val source: String, val title: String, val detail: String, val atMs: Long)

/**
 * The public feeds behind the 4.16 widgets: hourly forecast (Open-Meteo), pump prices
 * (data.gov.my), exchange rates (Bank Negara Malaysia), weather warnings (MET Malaysia via
 * data.gov.my) and earthquakes near Malaysia (USGS). Each refreshes on its own timer on a
 * background thread; widgets draw whatever is cached and show "—" until the first answer.
 * Every field is read defensively, so a changed or missing field never breaks the dashboard.
 */
object Feeds {
    @Volatile var hours: List<Hour> = emptyList(); private set
    @Volatile var fuel: FuelPrices? = null; private set
    @Volatile var fx: List<FxRate> = emptyList(); private set
    @Volatile var alerts: List<Alert> = emptyList(); private set

    private val fetchedAt = HashMap<String, Long>()
    private val busy = HashSet<String>()

    /** Currencies shown in the exchange-rates widget, in order. */
    var fxCodes = listOf("USD", "SGD", "EUR", "GBP", "SAR", "JPY")

    /** Kicks off whichever feeds are due. Cheap to call on every frame. */
    fun refreshIfStale(lat: Double, lng: Double, wantHours: Boolean, wantFuel: Boolean, wantFx: Boolean, wantAlerts: Boolean) {
        if (wantHours) due("hours", 30 * MIN) { hours = parseHours(get(hoursUrl(lat, lng))) }
        if (wantFuel) due("fuel", 6 * HOUR) { parseFuel(get(FUEL_URL))?.let { fuel = it } }
        if (wantFx) due("fx", 2 * HOUR) { parseFx(get(FX_URL, BNM_ACCEPT)).takeIf { it.isNotEmpty() }?.let { fx = it } }
        if (wantAlerts) due("alerts", 15 * MIN) {
            val met = try { parseWarnings(get(WARN_URL)) } catch (_: Exception) { emptyList() }
            val quakes = try { parseQuakes(get(QUAKE_URL), lat, lng) } catch (_: Exception) { emptyList() }
            alerts = (met + quakes).sortedByDescending { it.atMs }
        }
    }

    private fun due(key: String, every: Long, work: () -> Unit) {
        val now = System.currentTimeMillis()
        synchronized(this) {
            if (key in busy || now - (fetchedAt[key] ?: 0L) < every) return
            busy += key
            fetchedAt[key] = now
        }
        thread(name = "feed-$key") {
            try { work() } catch (_: Exception) {
                // Try again in two minutes instead of waiting the full interval.
                synchronized(this) { fetchedAt[key] = now - every + 2 * MIN }
            } finally { synchronized(this) { busy -= key } }
        }
    }

    private fun get(url: String, accept: String? = null): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 10000
        c.setRequestProperty("User-Agent", "Autodash (Android)")
        if (accept != null) c.setRequestProperty("Accept", accept)
        return c.inputStream.bufferedReader().use { it.readText() }
    }

    // ---- URLs ----

    private fun hoursUrl(lat: Double, lng: Double) = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lng" +
        "&hourly=temperature_2m,weather_code,precipitation_probability&forecast_hours=12&timezone=auto"
    const val FUEL_URL = "https://api.data.gov.my/data-catalogue?id=fuelprice&sort=-date&limit=6"
    const val FX_URL = "https://api.bnm.gov.my/public/exchange-rate?session=1200&quote=rm"
    private const val BNM_ACCEPT = "application/vnd.BNM.API.v1+json"
    const val WARN_URL = "https://api.data.gov.my/weather/warning?limit=10"
    const val QUAKE_URL = "https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_week.geojson"

    // ---- Parsers (pure, unit-tested) ----

    fun parseHours(json: String): List<Hour> {
        val h = JSONObject(json).getJSONObject("hourly")
        val times = h.getJSONArray("time")
        val temps = h.getJSONArray("temperature_2m")
        val codes = h.optJSONArray("weather_code")
        val rain = h.optJSONArray("precipitation_probability")
        return (0 until times.length()).map { i ->
            // "2026-12-01T09:00"
            val hour = times.getString(i).substringAfter('T').substringBefore(':').toIntOrNull() ?: 0
            Hour(hour, temps.optDouble(i), codes?.optInt(i) ?: -1, rain?.optInt(i) ?: 0)
        }
    }

    /** data.gov.my returns "level" rows (the price) and "change_weekly" rows (the change), newest first. */
    fun parseFuel(json: String): FuelPrices? {
        val rows = rowsOf(json)
        val level = rows.firstOrNull { it.optString("series_type", "level") == "level" } ?: return null
        val change = rows.firstOrNull { it.optString("series_type") == "change_weekly" && it.optString("date") == level.optString("date") }
        fun d(o: JSONObject?, k: String) = o?.optDouble(k)?.takeIf { !it.isNaN() } ?: 0.0
        return FuelPrices(level.optString("date"), d(level, "ron95"), d(level, "ron97"), d(level, "diesel"),
            d(change, "ron95"), d(change, "ron97"), d(change, "diesel"))
    }

    fun parseFx(json: String): List<FxRate> {
        val data = JSONObject(json).optJSONArray("data") ?: return emptyList()
        val all = (0 until data.length()).mapNotNull { i ->
            val o = data.optJSONObject(i) ?: return@mapNotNull null
            val code = o.optString("currency_code").uppercase()
            val r = o.optJSONObject("rate") ?: return@mapNotNull null
            val mid = r.optDouble("middle_rate")
            val buy = r.optDouble("buying_rate")
            val sell = r.optDouble("selling_rate")
            val rm = when {
                !mid.isNaN() && mid > 0 -> mid
                !buy.isNaN() && !sell.isNaN() -> (buy + sell) / 2
                !sell.isNaN() -> sell
                else -> return@mapNotNull null
            }
            FxRate(code, rm, o.optInt("unit", 1).coerceAtLeast(1))
        }.associateBy { it.code }
        return fxCodes.mapNotNull { all[it] }
    }

    fun parseWarnings(json: String): List<Alert> = rowsOf(json).mapNotNull { o ->
        val issue = o.optJSONObject("warning_issue")
        val title = issue?.optString("title_en").orEmpty().ifBlank { o.optString("heading_en") }.ifBlank { return@mapNotNull null }
        val detail = o.optString("text_en").ifBlank { o.optString("heading_en") }
        val validTo = isoMs(o.optString("valid_to"))
        // Expired warnings are left out.
        if (validTo != null && validTo < System.currentTimeMillis()) return@mapNotNull null
        Alert("MET Malaysia", title.trim(), detail.trim(), isoMs(issue?.optString("issued").orEmpty()) ?: 0L)
    }

    /** Magnitude 4.5+ quakes in the last week within 1,500 km of the car. */
    fun parseQuakes(json: String, lat: Double, lng: Double, withinKm: Double = 1500.0): List<Alert> {
        val f = JSONObject(json).optJSONArray("features") ?: return emptyList()
        return (0 until f.length()).mapNotNull { i ->
            val o = f.optJSONObject(i) ?: return@mapNotNull null
            val p = o.optJSONObject("properties") ?: return@mapNotNull null
            val c = o.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return@mapNotNull null
            val km = distanceKm(lat, lng, c.optDouble(1), c.optDouble(0))
            if (km.isNaN() || km > withinKm) return@mapNotNull null
            val mag = p.optDouble("mag")
            Alert("USGS", String.format(java.util.Locale.US, "Earthquake M%.1f", mag),
                "${p.optString("place")} · ${km.toInt()} km away", p.optLong("time"))
        }
    }

    private fun rowsOf(json: String): List<JSONObject> {
        val t = json.trimStart()
        val arr = if (t.startsWith("[")) JSONArray(t) else JSONObject(t).optJSONArray("data") ?: JSONArray()
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
    }

    private fun isoMs(s: String): Long? = try {
        if (s.isBlank()) null else java.time.OffsetDateTime.parse(s).toInstant().toEpochMilli()
    } catch (_: Exception) {
        try { java.time.LocalDateTime.parse(s).atZone(java.time.ZoneId.of("Asia/Kuala_Lumpur")).toInstant().toEpochMilli() } catch (_: Exception) { null }
    }

    // ---- Qibla ----

    private const val KAABA_LAT = 21.4225
    private const val KAABA_LNG = 39.8262

    /** Direction of the Kaaba from here, degrees clockwise from true north. */
    fun qiblaBearing(lat: Double, lng: Double): Double {
        val p1 = Math.toRadians(lat)
        val p2 = Math.toRadians(KAABA_LAT)
        val dl = Math.toRadians(KAABA_LNG - lng)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    fun qiblaKm(lat: Double, lng: Double) = distanceKm(lat, lng, KAABA_LAT, KAABA_LNG)

    fun distanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2) * sin(dLng / 2)
        return 6371.0 * 2 * atan2(sqrt(a), sqrt(1 - a))
    }

    /** "NW" for 293°. */
    fun compassWord(deg: Double): String = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[(((deg + 22.5) % 360) / 45).toInt()]

    private const val MIN = 60_000L
    private const val HOUR = 60 * MIN
}
