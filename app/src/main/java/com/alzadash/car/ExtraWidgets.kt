package com.alzadash.car

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.alzadash.core.Feeds
import com.alzadash.core.Hijri
import com.alzadash.core.Prefs
import com.alzadash.core.Radio
import com.alzadash.core.TripTracker
import com.alzadash.core.WeatherNow
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The widgets added in 4.16: hourly forecast, alerts, Qibla, pump prices, exchange rates,
 * Hijri date, navigation, YouTube, speed gauge and mini radio. Each draws inside [r] with its
 * own card; [u] is the text unit worked out from the box and the text-size settings.
 */
internal class ExtraWidgets(private val v: DashboardView) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val ctx get() = v.context

    /** Tap areas for this frame; cleared by the dashboard before each draw. */
    val taps = mutableListOf<Pair<RectF, () -> Unit>>()

    private fun cardOf(c: Canvas, r: RectF, u: Float) = c.drawRoundRect(r, u * 0.4f, u * 0.4f, v.card)

    private fun fit(s: String, paint: Paint, max: Float): String {
        if (paint.measureText(s) <= max) return s
        var end = s.length
        while (end > 0 && paint.measureText(s, 0, end) + paint.measureText("…") > max) end--
        return s.substring(0, end) + "…"
    }

    private fun label(c: Canvas, s: String, r: RectF, u: Float) {
        v.dim.textSize = u * 0.42f
        v.dim.typeface = v.bold
        c.drawText(fit(s.uppercase(Locale.US), v.dim, r.width() - u), r.left + u * 0.5f, r.top + u * 0.85f, v.dim)
        v.dim.typeface = null
    }

    // ---- Forecast: the next hours in columns ----

    fun forecast(c: Canvas, r: RectF, u: Float) {
        cardOf(c, r, u)
        label(c, "Next hours", r, u)
        val hours = Feeds.hours.take(maxOf(1, (r.width() / (u * 2.4f)).toInt()).coerceAtMost(8))
        if (hours.isEmpty()) return empty(c, r, u, "Loading forecast…")
        val colW = (r.width() - u) / hours.size
        val top = r.top + u * 1.4f
        hours.forEachIndexed { i, h ->
            val cx = r.left + u * 0.5f + colW * (i + 0.5f)
            v.dim.textSize = u * 0.45f
            center(c, if (i == 0) "Now" else String.format(Locale.US, "%02d:00", h.hour), cx, top + u * 0.5f, v.dim)
            p.textSize = u * 0.95f
            center(c, WeatherNow(0.0, h.code, 0.0, 0.0).icon, cx, top + u * 1.75f, p)
            v.text.textSize = u * 0.7f
            v.text.typeface = v.bold
            center(c, "${h.tempC.toInt()}°", cx, top + u * 2.7f, v.text)
            v.text.typeface = null
            if (h.rainPct > 0) {
                v.accent.textSize = u * 0.42f
                center(c, "${h.rainPct}%", cx, top + u * 3.35f, v.accent)
            }
        }
    }

    // ---- Alerts: weather warnings and nearby earthquakes ----

    fun alerts(c: Canvas, r: RectF, u: Float) {
        cardOf(c, r, u)
        label(c, "Alerts", r, u)
        val list = Feeds.alerts
        // Count badge in the corner.
        if (list.isNotEmpty()) {
            p.color = Color.parseColor("#E53E3E")
            val bx = r.right - u * 0.9f
            val by = r.top + u * 0.65f
            c.drawCircle(bx, by, u * 0.42f, p)
            p.color = Color.WHITE
            p.textSize = u * 0.45f
            p.typeface = v.bold
            center(c, "${list.size}", bx, by + u * 0.16f, p)
            p.typeface = null
        }
        if (list.isEmpty()) {
            v.text.textSize = u * 0.6f
            c.drawText(fit("No warnings now", v.text, r.width() - u), r.left + u * 0.5f, r.top + u * 1.9f, v.text)
            v.dim.textSize = u * 0.4f
            c.drawText(fit("MET Malaysia · data.gov.my · USGS", v.dim, r.width() - u), r.left + u * 0.5f, r.top + u * 2.6f, v.dim)
            return
        }
        var y = r.top + u * 1.85f
        for (a in list) {
            if (y + u * 0.9f > r.bottom) break
            v.warm.textSize = u * 0.55f
            v.warm.typeface = v.bold
            c.drawText(fit(a.title, v.warm, r.width() - u), r.left + u * 0.5f, y, v.warm)
            v.warm.typeface = null
            v.dim.textSize = u * 0.4f
            c.drawText(fit("${a.source} · ${a.detail}", v.dim, r.width() - u), r.left + u * 0.5f, y + u * 0.55f, v.dim)
            y += u * 1.35f
        }
    }

    // ---- Qibla: compass with the Kaaba's direction ----

    fun qibla(c: Canvas, r: RectF, u: Float, lat: Double, lng: Double) {
        cardOf(c, r, u)
        label(c, "Qibla", r, u)
        val bearing = Feeds.qiblaBearing(lat, lng)
        val km = Feeds.qiblaKm(lat, lng)
        v.dim.textSize = u * 0.42f
        val kmText = String.format(Locale.US, "%,d km", km.toInt())
        c.drawText(kmText, r.right - u * 0.5f - v.dim.measureText(kmText), r.top + u * 0.85f, v.dim)
        val wide = r.width() > r.height() * 1.3f
        val rad = min(if (wide) r.height() * 0.36f else r.width() * 0.34f, r.height() * 0.36f)
        val cx = if (wide) r.left + u * 0.6f + rad else r.centerX()
        val cy = r.top + (r.height() + u * 1.1f) / 2
        // With a heading the dial turns so "up" is where the car points; parked, north is up.
        val heading = TripTracker.heading
        val up = heading?.toDouble() ?: 0.0
        stroke.color = v.dim.color
        stroke.strokeWidth = u * 0.08f
        c.drawCircle(cx, cy, rad, stroke)
        v.dim.textSize = u * 0.38f
        for ((word, deg) in listOf("N" to 0.0, "E" to 90.0, "S" to 180.0, "W" to 270.0)) {
            val a = Math.toRadians(deg - up)
            center(c, word, cx + (rad * 0.78f * sin(a)).toFloat(), cy - (rad * 0.78f * cos(a)).toFloat() + u * 0.14f, v.dim)
        }
        val a = Math.toRadians(bearing - up)
        stroke.color = v.accent.color
        stroke.strokeWidth = u * 0.16f
        val tx = cx + (rad * 0.62f * sin(a)).toFloat()
        val ty = cy - (rad * 0.62f * cos(a)).toFloat()
        c.drawLine(cx, cy, tx, ty, stroke)
        p.color = v.accent.color
        c.drawCircle(tx, ty, u * 0.22f, p)
        p.color = v.text.color
        c.drawCircle(cx, cy, u * 0.12f, p)
        if (wide) {
            val x = cx + rad + u * 0.7f
            v.text.textSize = u * 1.3f
            v.text.typeface = v.bold
            c.drawText("${bearing.toInt()}°", x, cy + u * 0.2f, v.text)
            v.text.typeface = null
            v.dim.textSize = u * 0.42f
            c.drawText(fit(if (heading == null) "${Feeds.compassWord(bearing)} · from north" else "Arrow: from where the car points",
                v.dim, r.right - x - u * 0.4f), x, cy + u * 0.85f, v.dim)
        }
    }

    // ---- Pump prices ----

    fun fuel(c: Canvas, r: RectF, u: Float) {
        cardOf(c, r, u)
        label(c, "Fuel prices", r, u)
        val f = Feeds.fuel ?: return empty(c, r, u, "Loading prices…")
        v.dim.textSize = u * 0.4f
        val d = f.date
        c.drawText(d, r.right - u * 0.5f - v.dim.measureText(d), r.top + u * 0.85f, v.dim)
        val rows = listOf(Triple("RON95", f.ron95, f.d95), Triple("RON97", f.ron97, f.d97), Triple("Diesel", f.diesel, f.dDiesel))
        val rowH = (r.height() - u * 1.4f) / rows.size
        rows.forEachIndexed { i, (name, price, change) ->
            val y = r.top + u * 1.4f + rowH * i + rowH * 0.62f
            v.text.textSize = min(u * 0.6f, rowH * 0.5f)
            c.drawText(name, r.left + u * 0.5f, y, v.text)
            v.text.typeface = v.bold
            val ps = String.format(Locale.US, "RM %.2f", price)
            val px = r.left + r.width() * 0.45f
            c.drawText(ps, px, y, v.text)
            v.text.typeface = null
            if (change != 0.0) {
                p.color = if (change > 0) Color.parseColor("#F56565") else Color.parseColor("#48BB78")
                p.textSize = v.text.textSize * 0.75f
                val cs = String.format(Locale.US, "%s%.2f", if (change > 0) "▲" else "▼", kotlin.math.abs(change))
                c.drawText(cs, r.right - u * 0.5f - p.measureText(cs), y, p)
            }
        }
    }

    // ---- Exchange rates ----

    fun fx(c: Canvas, r: RectF, u: Float) {
        cardOf(c, r, u)
        label(c, "Exchange rates", r, u)
        val list = Feeds.fx
        if (list.isEmpty()) return empty(c, r, u, "Loading rates…")
        v.dim.textSize = u * 0.38f
        val src = "Bank Negara"
        c.drawText(src, r.right - u * 0.5f - v.dim.measureText(src), r.top + u * 0.85f, v.dim)
        val rowH = u * 1.0f
        var y = r.top + u * 1.9f
        for (x in list) {
            if (y > r.bottom - u * 0.3f) break
            v.text.textSize = u * 0.6f
            c.drawText(if (x.unit == 1) x.code else "${x.unit} ${x.code}", r.left + u * 0.5f, y, v.text)
            v.text.typeface = v.bold
            val s = String.format(Locale.US, "RM %.4f", x.rm)
            c.drawText(s, r.right - u * 0.5f - v.text.measureText(s), y, v.text)
            v.text.typeface = null
            y += rowH
        }
    }

    // ---- Hijri date ----

    fun hijri(c: Canvas, r: RectF, u: Float) {
        cardOf(c, r, u)
        label(c, "Hijri date", r, u)
        val parts = Hijri.today().removeSuffix("H").split(' ')
        val day = parts.firstOrNull().orEmpty()
        val rest = parts.drop(1)
        v.text.textSize = min(u * 2.2f, r.height() * 0.45f)
        v.text.typeface = v.bold
        val y = r.top + u * 1.2f + v.text.textSize * 0.9f
        c.drawText(day, r.left + u * 0.5f, y, v.text)
        val x = r.left + u * 0.5f + v.text.measureText(day) + u * 0.4f
        v.text.typeface = null
        v.text.textSize = u * 0.65f
        c.drawText(fit(rest.firstOrNull().orEmpty(), v.text, r.right - x - u * 0.3f), x, y - u * 0.75f, v.text)
        v.dim.textSize = u * 0.5f
        c.drawText("${rest.getOrNull(1).orEmpty()} H", x, y - u * 0.05f, v.dim)
    }

    // ---- Navigation: hand a route to Google Maps or Waze ----

    fun nav(c: Canvas, r: RectF, u: Float) {
        p.color = Color.parseColor("#2F855A")
        c.drawRoundRect(r, u * 0.4f, u * 0.4f, p)
        p.color = Color.WHITE
        p.textSize = u * 0.62f
        p.typeface = v.bold
        val lines = listOf("Start a route", "Google Maps or Waze")
        val total = lines.size * u * 0.85f
        lines.forEachIndexed { i, s ->
            center(c, fit(s, p, r.width() - u * 0.6f), r.centerX(), r.centerY() - total / 2 + u * 0.65f + i * u * 0.85f, p)
        }
        p.typeface = null
        taps += RectF(r) to { v.onQuick("nav") }
    }

    // ---- YouTube: opens YouTube in the car browser (video shows only when parked) ----

    fun youtube(c: Canvas, r: RectF, u: Float) {
        cardOf(c, r, u)
        val icon = min(r.height() * 0.5f, u * 1.6f)
        val ix = r.left + u * 0.6f
        val iy = r.centerY() - icon * 0.35f
        p.color = Color.parseColor("#FF0000")
        c.drawRoundRect(RectF(ix, iy, ix + icon, iy + icon * 0.7f), icon * 0.18f, icon * 0.18f, p)
        p.color = Color.WHITE
        val tri = Path().apply {
            moveTo(ix + icon * 0.4f, iy + icon * 0.2f); lineTo(ix + icon * 0.68f, iy + icon * 0.35f); lineTo(ix + icon * 0.4f, iy + icon * 0.5f); close()
        }
        c.drawPath(tri, p)
        val tx = ix + icon + u * 0.5f
        v.text.textSize = u * 0.65f
        v.text.typeface = v.bold
        c.drawText(fit("YouTube", v.text, r.right - tx - u * 0.3f), tx, r.centerY() - u * 0.05f, v.text)
        v.text.typeface = null
        v.dim.textSize = u * 0.42f
        c.drawText(fit("Search and watch when parked", v.dim, r.right - tx - u * 0.3f), tx, r.centerY() + u * 0.6f, v.dim)
        taps += RectF(r) to { v.onOpenLink("https://m.youtube.com/") }
    }

    // ---- Speed gauge ----

    fun gauge(c: Canvas, r: RectF, u: Float) {
        cardOf(c, r, u)
        val kmh = TripTracker.speedKmh()
        val rad = min(r.width() * 0.4f, r.height() * 0.42f)
        val cx = r.centerX()
        val cy = r.centerY() + rad * 0.15f
        val arc = RectF(cx - rad, cy - rad, cx + rad, cy + rad)
        stroke.strokeWidth = rad * 0.12f
        stroke.color = Color.argb(60, 128, 128, 128)
        c.drawArc(arc, 135f, 270f, false, stroke)
        val frac = ((kmh ?: 0f) / 160f).coerceIn(0f, 1f)
        stroke.color = when {
            (kmh ?: 0f) > 110f -> Color.parseColor("#F56565")
            (kmh ?: 0f) > 90f -> Color.parseColor("#ECC94B")
            else -> v.accent.color
        }
        if (frac > 0f) c.drawArc(arc, 135f, 270f * frac, false, stroke)
        v.text.textSize = rad * 0.7f
        v.text.typeface = v.bold
        center(c, kmh?.let { "${it.toInt()}" } ?: "–", cx, cy + rad * 0.22f, v.text)
        v.text.typeface = null
        v.dim.textSize = rad * 0.22f
        center(c, "km/h", cx, cy + rad * 0.62f, v.dim)
    }

    // ---- Mini radio: station, play/stop, next ----

    fun miniRadio(c: Canvas, r: RectF, u: Float) {
        cardOf(c, r, u)
        val st = Radio.current ?: Prefs(ctx).lastStation
        val playing = Radio.playing
        val b = min(r.height() * 0.6f, u * 1.6f)
        val cy = r.centerY()
        val next = RectF(r.right - u * 0.5f - b, cy - b / 2, r.right - u * 0.5f, cy + b / 2)
        val play = RectF(next.left - u * 0.4f - b, cy - b / 2, next.left - u * 0.4f, cy + b / 2)
        p.color = v.accent.color
        c.drawOval(play, p)
        p.color = Color.parseColor("#0E1116")
        if (playing) {
            val w = b * 0.12f
            c.drawRect(play.centerX() - w * 1.6f, play.top + b * 0.3f, play.centerX() - w * 0.4f, play.bottom - b * 0.3f, p)
            c.drawRect(play.centerX() + w * 0.4f, play.top + b * 0.3f, play.centerX() + w * 1.6f, play.bottom - b * 0.3f, p)
        } else {
            c.drawPath(Path().apply {
                moveTo(play.centerX() - b * 0.12f, play.top + b * 0.28f); lineTo(play.centerX() + b * 0.22f, cy); lineTo(play.centerX() - b * 0.12f, play.bottom - b * 0.28f); close()
            }, p)
        }
        p.color = Color.argb(70, 128, 128, 128)
        c.drawOval(next, p)
        stroke.color = v.text.color
        stroke.strokeWidth = b * 0.07f
        c.drawLine(next.centerX() - b * 0.15f, next.top + b * 0.3f, next.centerX() + b * 0.1f, cy, stroke)
        c.drawLine(next.centerX() + b * 0.1f, cy, next.centerX() - b * 0.15f, next.bottom - b * 0.3f, stroke)
        c.drawLine(next.centerX() + b * 0.2f, next.top + b * 0.3f, next.centerX() + b * 0.2f, next.bottom - b * 0.3f, stroke)
        val maxW = play.left - r.left - u
        v.text.textSize = u * 0.6f
        v.text.typeface = v.bold
        c.drawText(fit(st?.name ?: "Radio", v.text, maxW), r.left + u * 0.5f, cy - u * 0.05f, v.text)
        v.text.typeface = null
        v.dim.textSize = u * 0.42f
        val sub = if (playing) Radio.streamTitle?.takeIf { it.isNotBlank() } ?: "Live" else if (st == null) "Add stations on the phone" else "Tap ▶ to play"
        c.drawText(fit(sub, v.dim, maxW), r.left + u * 0.5f, cy + u * 0.6f, v.dim)
        taps += RectF(play) to {
            if (Radio.playing) Radio.stop(ctx) else (Radio.current ?: Prefs(ctx).lastStation ?: Prefs(ctx).orderedStations.firstOrNull())?.let { Radio.play(ctx, it) }
            v.postInvalidateDelayed(300)
        }
        taps += RectF(next) to { v.onRadioStep(1) }
    }

    private fun empty(c: Canvas, r: RectF, u: Float, msg: String) {
        v.dim.textSize = u * 0.5f
        c.drawText(fit(msg, v.dim, r.width() - u), r.left + u * 0.5f, r.top + u * 2.0f, v.dim)
    }

    private fun center(c: Canvas, s: String, cx: Float, y: Float, paint: Paint) = c.drawText(s, cx - paint.measureText(s) / 2, y, paint)
}
