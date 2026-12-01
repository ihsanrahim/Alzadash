package com.alzadash.core

import android.content.Context
import android.graphics.RectF
import org.json.JSONObject

/** The parts of the dashboard that can be moved and resized from the phone. */
enum class Widget(val label: String, val feature: Feature?) {
    CLOCK("Clock & date", null),
    SPEED("Speed & trip", Feature.SPEED),
    PRAYER("Prayer times", Feature.PRAYER),
    WEATHER("Weather", Feature.WEATHER),
    NEWS("News", Feature.NEWS),
    RADIO_ROW("Radio row", Feature.RADIO_ROW),
    NOW_PLAYING("Now playing", Feature.NOW_PLAYING),
    DOCK("Shortcuts", Feature.DOCK),
    CALENDAR("Calendar", null),
    AIR("Air quality", null),
    RADAR("Rain radar", null),
    PLAYER("Music player", null),
    WEATHER2("Weather (detail)", null),
    // 4.16
    FORECAST("Forecast (hourly)", null),
    ALERTS("Alerts", null),
    QIBLA("Qibla", null),
    FUEL("Fuel prices", null),
    FX("Exchange rates", null),
    HIJRI_DATE("Hijri date", null),
    NAV("Navigation", null),
    YOUTUBE("YouTube", null),
    GAUGE("Speed gauge", null),
    MINI_RADIO("Mini radio", null),
    // 4.19
    SHORTCUTS("Shortcuts", null),
}

/** How a widget's text is drawn: [scale] 0.5–2.0, [align] 0 left, 1 centre, 2 right. */
data class WidgetStyle(val scale: Float = 1f, val align: Int = 0)

/**
 * Where each widget sits on the car screen, as fractions (0 to 1) of the visible area, so the
 * same layout fits any screen. Saved on the phone, read by the car screen on every redraw.
 */
object DashLayout {
    // Measured on a 17 × 10 grid, then stored as fractions.
    private fun g(l: Float, t: Float, r: Float, b: Float) = RectF(l / 17f, t / 10f, r / 17f, b / 10f)

    val DEFAULTS: Map<Widget, RectF> = mapOf(
        Widget.CLOCK to g(0.5f, 0.5f, 6.9f, 4.4f),
        Widget.SPEED to g(0.5f, 4.4f, 6.9f, 6.2f),
        Widget.PRAYER to g(7.3f, 0.5f, 14.1f, 2.5f),
        Widget.WEATHER to g(7.3f, 2.8f, 14.1f, 4.55f),
        Widget.NEWS to g(7.3f, 4.85f, 14.1f, 6.15f),
        Widget.RADIO_ROW to g(0.5f, 6.45f, 14.1f, 7.25f),
        Widget.NOW_PLAYING to g(0.5f, 7.5f, 14.1f, 9.5f),
        Widget.DOCK to g(14.6f, 0.5f, 16.5f, 9.5f),
        // Newer widgets start hidden; added from the phone editor, they appear here until moved.
        Widget.CALENDAR to g(7.3f, 2.8f, 11.2f, 4.55f),
        Widget.AIR to g(11.4f, 0.5f, 14.1f, 4.55f),
        Widget.RADAR to g(11.4f, 0.5f, 14.1f, 2.5f),
        Widget.PLAYER to g(0.5f, 6.45f, 9.0f, 9.5f),
        Widget.WEATHER2 to g(11.4f, 2.8f, 14.1f, 4.55f),
        Widget.FORECAST to g(7.3f, 0.5f, 14.1f, 3.5f),
        Widget.ALERTS to g(7.3f, 3.6f, 12.0f, 6.2f),
        Widget.QIBLA to g(0.5f, 0.5f, 5.0f, 4.0f),
        Widget.FUEL to g(0.5f, 6.4f, 5.0f, 9.5f),
        Widget.FX to g(12.2f, 3.6f, 16.5f, 7.6f),
        Widget.HIJRI_DATE to g(12.2f, 0.5f, 16.5f, 3.5f),
        Widget.NAV to g(12.2f, 7.8f, 16.5f, 9.5f),
        Widget.YOUTUBE to g(7.3f, 7.8f, 12.0f, 9.5f),
        Widget.GAUGE to g(5.2f, 6.4f, 7.2f, 9.5f),
        Widget.MINI_RADIO to g(0.5f, 4.2f, 7.2f, 6.2f),
        Widget.SHORTCUTS to g(7.3f, 6.4f, 14.1f, 9.5f),
    )

    /** Hidden until added in the editor. */
    private val NEW_WIDGETS = setOf(Widget.CALENDAR, Widget.AIR, Widget.RADAR, Widget.PLAYER, Widget.WEATHER2,
        Widget.FORECAST, Widget.ALERTS, Widget.QIBLA, Widget.FUEL, Widget.FX, Widget.HIJRI_DATE, Widget.NAV,
        Widget.YOUTUBE, Widget.GAUGE, Widget.MINI_RADIO, Widget.SHORTCUTS)

    private var lastRaw: String? = "unset"
    private var cached: Map<Widget, RectF> = DEFAULTS

    private fun sp(context: Context) = context.applicationContext.getSharedPreferences("alzadash", Context.MODE_PRIVATE)

    fun get(context: Context): Map<Widget, RectF> {
        val raw = sp(context).getString("dash_layout", null)
        if (raw == lastRaw) return cached
        lastRaw = raw
        cached = DEFAULTS.toMutableMap().apply {
            if (raw != null) try {
                val o = JSONObject(raw)
                Widget.values().forEach { w ->
                    o.optJSONArray(w.name)?.let { a ->
                        put(w, RectF(a.getDouble(0).toFloat(), a.getDouble(1).toFloat(), a.getDouble(2).toFloat(), a.getDouble(3).toFloat()))
                    }
                }
            } catch (_: Exception) {
            }
        }
        return cached
    }

    fun save(context: Context, layout: Map<Widget, RectF>) {
        val o = JSONObject()
        layout.forEach { (w, r) -> o.put(w.name, org.json.JSONArray(listOf(r.left, r.top, r.right, r.bottom).map { it.toDouble() })) }
        sp(context).edit().putString("dash_layout", o.toString()).apply()
    }

    fun reset(context: Context) = sp(context).edit().remove("dash_layout").remove("dash_hidden").remove("dash_known").remove("widget_style")
        .remove("dash_pages").remove("dash_page_of").apply()

    // ---- Pages (4.15): each widget sits on one page of the car's home screen ----

    fun pageCount(context: Context): Int = sp(context).getInt("dash_pages", 1).coerceIn(1, MAX_PAGES)

    const val MAX_PAGES = 8

    private fun pageMap(context: Context): JSONObject =
        try { JSONObject(sp(context).getString("dash_page_of", null) ?: "{}") } catch (_: Exception) { JSONObject() }

    fun pageOf(context: Context, w: Widget): Int = pageMap(context).optInt(w.name, 0).coerceIn(0, pageCount(context) - 1)

    fun setPage(context: Context, w: Widget, page: Int) {
        val o = pageMap(context).put(w.name, page.coerceIn(0, pageCount(context) - 1))
        sp(context).edit().putString("dash_page_of", o.toString()).apply()
    }

    /** Adds an empty page at the end and returns its index, or -1 when there are already [MAX_PAGES]. */
    fun addPage(context: Context): Int {
        val n = pageCount(context)
        if (n >= MAX_PAGES) return -1
        sp(context).edit().putInt("dash_pages", n + 1).apply()
        return n
    }

    /** Removes [page]: its widgets are taken off the car, the pages after it move down by one. */
    fun deletePage(context: Context, page: Int) {
        val n = pageCount(context)
        if (n <= 1 || page !in 0 until n) return
        val o = pageMap(context)
        val hide = mutableListOf<Widget>()
        Widget.values().forEach { w ->
            val p = o.optInt(w.name, 0)
            when {
                p == page -> { hide += w; o.remove(w.name) }
                p > page -> o.put(w.name, p - 1)
            }
        }
        sp(context).edit().putInt("dash_pages", n - 1).putString("dash_page_of", o.toString()).apply()
        hide.forEach { if (shown(context, it)) setHidden(context, it, true) }
    }

    /** Shown on the car and placed on [page]. */
    fun onPage(context: Context, w: Widget, page: Int) = shown(context, w) && pageOf(context, w) == page

    // ---- Which widgets are shown ----

    /**
     * "dash_hidden" lists what the editor took off; "dash_known" lists every widget that existed
     * when it was saved. A widget added in a later version isn't in "dash_known", so it stays
     * hidden for people with a saved layout until they add it.
     */
    fun hidden(context: Context): Set<Widget> {
        val p = sp(context)
        val raw = p.getString("dash_hidden", null) ?: return NEW_WIDGETS
        val hid = raw.split(',').mapNotNull { n -> Widget.values().firstOrNull { it.name == n } }.toMutableSet()
        val known = p.getString("dash_known", null)?.split(',')?.toSet() ?: PRE_416
        Widget.values().forEach { if (it.name !in known && it in NEW_WIDGETS) hid += it }
        return hid
    }

    /** Widgets that existed before "dash_known" was saved (4.15 and earlier). */
    private val PRE_416 = setOf("CLOCK", "SPEED", "PRAYER", "WEATHER", "NEWS", "RADIO_ROW", "NOW_PLAYING", "DOCK",
        "CALENDAR", "AIR", "RADAR", "PLAYER", "WEATHER2")

    fun setHidden(context: Context, w: Widget, hide: Boolean) {
        val set = hidden(context).toMutableSet()
        if (hide) set += w else set -= w
        sp(context).edit().putString("dash_hidden", set.joinToString(",") { it.name })
            .putString("dash_known", Widget.values().joinToString(",") { it.name }).apply()
        if (!hide && w.feature != null) Features.set(context, w.feature, true)
    }

    /** Shown on the car: not removed in the editor, and its feature (if any) switched on. */
    fun shown(context: Context, w: Widget) =
        w !in hidden(context) && (w.feature == null || Features.on(context, w.feature))

    // ---- Text size and alignment per widget ----

    private var styleRaw: String? = "unset"
    private var styleCache: Map<Widget, WidgetStyle> = emptyMap()

    fun style(context: Context, w: Widget): WidgetStyle {
        val raw = sp(context).getString("widget_style", null)
        if (raw != styleRaw) {
            styleRaw = raw
            styleCache = try {
                val o = JSONObject(raw ?: "{}")
                Widget.values().mapNotNull { wd ->
                    o.optJSONObject(wd.name)?.let { wd to WidgetStyle(it.optDouble("scale", 1.0).toFloat(), it.optInt("align", 0)) }
                }.toMap()
            } catch (_: Exception) { emptyMap() }
        }
        return styleCache[w] ?: WidgetStyle()
    }

    fun setStyle(context: Context, w: Widget, st: WidgetStyle) {
        val o = try { JSONObject(sp(context).getString("widget_style", null) ?: "{}") } catch (_: Exception) { JSONObject() }
        o.put(w.name, JSONObject().put("scale", st.scale.toDouble()).put("align", st.align))
        sp(context).edit().putString("widget_style", o.toString()).apply()
    }

    // ---- Saved layouts ----

    fun savedNames(context: Context): List<String> = try {
        JSONObject(sp(context).getString("saved_layouts", null) ?: "{}").keys().asSequence().toList().sorted()
    } catch (_: Exception) { emptyList() }

    fun saveAs(context: Context, name: String) {
        val p = sp(context)
        val all = try { JSONObject(p.getString("saved_layouts", null) ?: "{}") } catch (_: Exception) { JSONObject() }
        all.put(name, JSONObject()
            .put("layout", p.getString("dash_layout", null) ?: "")
            .put("hidden", p.getString("dash_hidden", null) ?: hidden(context).joinToString(",") { it.name })
            .put("known", p.getString("dash_known", null) ?: Widget.values().joinToString(",") { it.name })
            .put("style", p.getString("widget_style", null) ?: "")
            .put("pages", pageCount(context))
            .put("pageOf", p.getString("dash_page_of", null) ?: ""))
        p.edit().putString("saved_layouts", all.toString()).apply()
    }

    fun load(context: Context, name: String) {
        val p = sp(context)
        val one = try { JSONObject(p.getString("saved_layouts", null) ?: "{}").optJSONObject(name) } catch (_: Exception) { null } ?: return
        val e = p.edit()
        fun put(key: String, v: String) { if (v.isEmpty()) e.remove(key) else e.putString(key, v) }
        put("dash_layout", one.optString("layout"))
        e.putString("dash_hidden", one.optString("hidden"))
        put("dash_known", one.optString("known"))
        put("widget_style", one.optString("style"))
        e.putInt("dash_pages", one.optInt("pages", 1))
        put("dash_page_of", one.optString("pageOf"))
        e.apply()
    }

    fun deleteSaved(context: Context, name: String) {
        val p = sp(context)
        val all = try { JSONObject(p.getString("saved_layouts", null) ?: "{}") } catch (_: Exception) { return }
        all.remove(name)
        p.edit().putString("saved_layouts", all.toString()).apply()
    }

    /** Widest-to-tallest shape of the car screen's usable area, remembered so the phone editor matches it. */
    fun carAspect(context: Context): Float = sp(context).getFloat("car_aspect", 1.75f)

    fun saveCarAspect(context: Context, aspect: Float) {
        if (aspect > 0.5f && aspect < 5f && kotlin.math.abs(aspect - carAspect(context)) > 0.01f) {
            sp(context).edit().putFloat("car_aspect", aspect).apply()
        }
    }

    // ---- Square grid tiles ----

    /** The screen's width is split into this many square tiles; every widget covers whole tiles. */
    const val COLS = 20

    /** How many whole square tiles fit down [area] when its width holds [COLS]. */
    fun rows(area: RectF): Int = maxOf(1, (area.height() / (area.width() / COLS)).toInt())

    /** Rows of tiles on a car screen of the remembered shape, for the phone editor. */
    fun rows(context: Context): Int = maxOf(1, (COLS / carAspect(context)).toInt())

    /** Whether the square tiles are drawn faintly behind the widgets on the car screen. */
    fun showGrid(context: Context) = sp(context).getBoolean("show_grid", true)
    fun setShowGrid(context: Context, on: Boolean) = sp(context).edit().putBoolean("show_grid", on).apply()

    /** The whole grid of square tiles in [area] (the spare strip left under the last row is shared top and bottom). */
    fun tiles(area: RectF): List<RectF> {
        val cell = area.width() / COLS
        val rows = rows(area)
        val top = area.top + (area.height() - rows * cell) / 2
        val gap = cell * 0.06f
        val out = ArrayList<RectF>(COLS * rows)
        for (r in 0 until rows) for (c in 0 until COLS) {
            out += RectF(area.left + c * cell + gap, top + r * cell + gap, area.left + (c + 1) * cell - gap, top + (r + 1) * cell - gap)
        }
        return out
    }

    /**
     * [frac] placed inside [area], snapped to whole square tiles: the width holds [COLS] tiles
     * and as many rows as fit down it. A small gap is left at every edge so neighbours don't touch.
     */
    fun place(frac: RectF, area: RectF): RectF {
        val cell = area.width() / COLS
        if (cell <= 0f) return RectF(area)
        val rows = rows(area)
        val top = area.top + (area.height() - rows * cell) / 2
        val l = Math.round(frac.left * COLS).coerceIn(0, COLS - 1)
        val r = Math.round(frac.right * COLS).coerceIn(l + 1, COLS)
        val t = Math.round(frac.top * rows).coerceIn(0, rows - 1)
        val b = Math.round(frac.bottom * rows).coerceIn(t + 1, rows)
        val gap = cell * 0.06f
        return RectF(area.left + l * cell + gap, top + t * cell + gap, area.left + r * cell - gap, top + b * cell - gap)
    }
}
