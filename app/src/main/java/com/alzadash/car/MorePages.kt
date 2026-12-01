package com.alzadash.car

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.alzadash.core.Browser
import com.alzadash.core.EvChargers
import com.alzadash.core.Feeds
import com.alzadash.core.Notes
import com.alzadash.core.Parking
import com.alzadash.core.Standings
import com.alzadash.core.TripTracker
import java.util.Locale
import kotlin.math.min

/**
 * 4.19 car pages: Parking, Custom page (weather, calendar, sports, rain radar or EV
 * chargers) and Notes & tasks, plus the Shortcuts widget. Pages register with [FullPages].
 */
internal class MorePages(private val v: DashboardView, private val pages: FullPages) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ctx: Context get() = v.context

    init {
        pages.extraPages["parking"] = { c, body, u, _, _, _ -> parking(c, body, u) }
        pages.extraPages["custom"] = { c, body, u, barRight, barTop, barH -> custom(c, body, u, barRight, barTop, barH) }
        pages.extraPages["notes"] = { c, body, u, _, _, _ -> notes(c, body, u) }
    }

    private fun sp() = ctx.getSharedPreferences("alzadash", Context.MODE_PRIVATE)

    // ---------------------------------------------------------------- Parking

    private fun parking(c: Canvas, body: RectF, u: Float) {
        val s = Parking.spot(ctx)
        val left = RectF(body.left, body.top, body.left + body.width() * 0.55f, body.bottom)
        pages.card(c, left, u)
        if (s == null) {
            v.text.textSize = u * 0.9f
            c.drawText("No parking spot saved", left.left + u * 0.7f, left.top + u * 1.6f, v.text)
            v.dim.textSize = u * 0.55f
            c.drawText(pages.fit("It's saved by itself when Android Auto disconnects,", v.dim, left.width() - u * 1.4f), left.left + u * 0.7f, left.top + u * 2.6f, v.dim)
            c.drawText(pages.fit("or tap Save here.", v.dim, left.width() - u * 1.4f), left.left + u * 0.7f, left.top + u * 3.4f, v.dim)
        } else {
            v.dim.textSize = u * 0.5f
            v.dim.typeface = v.bold
            c.drawText("PARKED FOR", left.left + u * 0.7f, left.top + u * 1.1f, v.dim)
            v.dim.typeface = null
            v.text.textSize = u * 2.2f
            v.text.typeface = v.bold
            c.drawText(Parking.parkedFor(s), left.left + u * 0.7f, left.top + u * 3.3f, v.text)
            v.text.typeface = null
            var y = left.top + u * 4.6f
            fun line(label: String, value: String) {
                if (value.isBlank()) return
                v.dim.textSize = u * 0.55f
                c.drawText(label, left.left + u * 0.7f, y, v.dim)
                v.text.textSize = u * 0.75f
                c.drawText(pages.fit(value, v.text, left.width() * 0.6f), left.left + u * 4.2f, y, v.text)
                y += u * 1.05f
            }
            line("Place", s.place)
            line("Level", s.level)
            line("Bay", s.bay)
            line("Price", s.price)
            line("Since", java.text.SimpleDateFormat("EEE h:mm a", Locale.US).format(java.util.Date(s.at)))
            if (s.remindAt > 0) line("Reminder", java.text.SimpleDateFormat("h:mm a", Locale.US).format(java.util.Date(s.remindAt)))
            val (lat, lng) = TripTracker.position(ctx)
            val km = Feeds.distanceKm(lat, lng, s.lat, s.lng)
            line("Distance", if (km < 1) "${(km * 1000).toInt()} m" else String.format(Locale.US, "%.1f km", km))
        }
        // Right: actions.
        val right = RectF(left.right + u * 0.5f, body.top, body.right, body.bottom)
        val bh = min(u * 1.8f, (right.height() - u * 3f) / 5f)
        var y = right.top
        pages.button(c, RectF(right.left, y, right.right, y + bh), "Save here", u, on = s == null) {
            Parking.saveHere(ctx); v.onQuick("say:Parking spot saved")
        }
        y += bh + u * 0.35f
        if (s != null) {
            pages.button(c, RectF(right.left, y, right.right, y + bh), "Drive back here", u) { v.onQuick("navto:${s.lat},${s.lng}|") }
            y += bh + u * 0.35f
            pages.button(c, RectF(right.left, y, right.right, y + bh), "Clear spot", u) { Parking.clear(ctx) }
            y += bh + u * 0.6f
            v.dim.textSize = u * 0.5f
            v.dim.typeface = v.bold
            c.drawText("REMINDER", right.left, y + u * 0.3f, v.dim)
            v.dim.typeface = null
            y += u * 0.7f
            val opts = listOf("Off" to 0, "30m" to 30, "1h" to 60, "2h" to 120, "3h" to 180)
            val w = (right.width() - u * 0.3f * (opts.size - 1)) / opts.size
            val active = if (s.remindAt <= 0) 0 else ((s.remindAt - s.at) / 60_000).toInt()
            opts.forEachIndexed { i, (label, min) ->
                val x = right.left + i * (w + u * 0.3f)
                pages.button(c, RectF(x, y, x + w, y + bh * 0.85f), label, u, on = if (min == 0) s.remindAt <= 0 else kotlin.math.abs(active - min) < 3) {
                    if (min == 0) Parking.remindIn(ctx, 0) else Parking.save(ctx, s.copy(remindAt = s.at + min * 60_000L))
                }
            }
            y += bh + u * 0.4f
            v.dim.textSize = u * 0.45f
            c.drawText(pages.fit("Level, bay and price: phone app → Parking.", v.dim, right.width()), right.left, y + u * 0.3f, v.dim)
        }
    }

    // ---------------------------------------------------------------- Custom page

    val CUSTOM = listOf("Weather", "Calendar", "Sports", "Rain radar", "EV charging")

    private fun customKind() = sp().getString("custom_page", "Weather") ?: "Weather"

    private fun custom(c: Canvas, body: RectF, u: Float, barRight: Float, barTop: Float, barH: Float) {
        val kind = customKind()
        // Which content, as chips in the title bar.
        var x = barRight
        for (k in CUSTOM.reversed()) {
            v.text.textSize = u * 0.5f
            val w = v.text.measureText(k) + u * 1.2f
            x -= w
            if (x < body.left + u * 7f) break
            pages.button(c, RectF(x, barTop, x + w - u * 0.2f, barTop + barH), k, u * 0.85f, on = k == kind) {
                sp().edit().putString("custom_page", k).apply()
            }
        }
        val (lat, lng) = TripTracker.position(ctx)
        when (kind) {
            "Weather" -> {
                com.alzadash.core.Weather.refreshIfStale(lat, lng)
                Feeds.refreshIfStale(lat, lng, true, false, false, true)
                val top = RectF(body.left, body.top, body.left + body.width() * 0.5f - u * 0.2f, body.top + body.height() * 0.45f)
                v.drawWeather2(c, top, min(top.height() / 2.6f, top.width() / 4.6f))
                val air = RectF(top.right + u * 0.4f, body.top, body.right, top.bottom)
                v.drawAir(c, air, min(air.height() / 5.2f, air.width() / 4.2f))
                val hours = RectF(body.left, top.bottom + u * 0.4f, body.right, body.bottom)
                v.extra.forecast(c, hours, min(hours.height() / 4.6f, hours.width() / 12f))
            }
            "Calendar" -> {
                val r = RectF(body)
                v.drawCalendar(c, r, min(r.height() / 6f, r.width() / 10f))
            }
            "Rain radar" -> v.drawRadar(c, RectF(body), min(body.height(), body.width()) / 6f, lat, lng)
            "Sports" -> sports(c, body, u, barTop, barH)
            "EV charging" -> ev(c, body, u, lat, lng)
        }
    }

    private val SPORTS = listOf("F1" to Standings.F1, "MotoGP" to Standings.MOTOGP, "Premier League" to Standings.EPL, "Liga Super" to Standings.LIGA_M)

    private fun sports(c: Canvas, body: RectF, u: Float, barTop: Float, barH: Float) {
        val pick = sp().getString("custom_sport", Standings.F1) ?: Standings.F1
        var x = body.left
        val chipH = u * 1.3f
        for ((label, k) in SPORTS) {
            v.text.textSize = u * 0.5f
            val w = v.text.measureText(label) + u * 1.2f
            pages.button(c, RectF(x, body.top, x + w, body.top + chipH), label, u * 0.85f, on = k == pick) {
                sp().edit().putString("custom_sport", k).apply()
            }
            x += w + u * 0.3f
        }
        val area = RectF(body.left, body.top + chipH + u * 0.5f, body.right, body.bottom)
        val tables = Standings.get(pick)
        if (tables == null || tables.isEmpty()) {
            v.dim.textSize = u * 0.6f
            c.drawText(if (tables == null) "Loading…" else "No table right now", area.left, area.top + u, v.dim)
            return
        }
        val t = tables.first()
        pages.card(c, area, u)
        v.dim.textSize = u * 0.5f
        v.dim.typeface = v.bold
        c.drawText(t.title.uppercase(Locale.US), area.left + u * 0.5f, area.top + u * 0.9f, v.dim)
        v.dim.typeface = null
        val rowH = u * 0.95f
        val cols = t.columns.size
        val firstW = area.width() * 0.45f
        val otherW = (area.width() - firstW - u) / maxOf(1, cols - 1)
        var y = area.top + u * 1.9f
        fun row(cells: List<String>, header: Boolean) {
            val paint = if (header) v.dim else v.text
            paint.textSize = u * (if (header) 0.45f else 0.58f)
            cells.forEachIndexed { i, cell ->
                val cx = if (i == 0) area.left + u * 0.5f else area.left + u * 0.5f + firstW + (i - 1) * otherW
                val w = if (i == 0) firstW - u * 0.3f else otherW
                c.drawText(pages.fit(cell, paint, w), cx, y, paint)
            }
            y += rowH
        }
        row(t.columns, true)
        for (r in t.rows) {
            if (y > area.bottom - u * 0.3f) break
            row(r, false)
        }
    }

    private fun ev(c: Canvas, body: RectF, u: Float, lat: Double, lng: Double) {
        EvChargers.refresh(lat, lng)
        val list = EvChargers.list
        val navWith = sp().getString("ev_nav", "Auto") ?: "Auto"
        // Navigate-with chips along the bottom.
        val chipH = u * 1.2f
        var x = body.left
        v.dim.textSize = u * 0.5f
        c.drawText("Navigate with", x, body.bottom - chipH * 0.3f, v.dim)
        x += v.dim.measureText("Navigate with") + u * 0.5f
        for (n in listOf("Auto", "Google Maps", "Waze")) {
            v.text.textSize = u * 0.5f
            val w = v.text.measureText(n) + u * 1.2f
            pages.button(c, RectF(x, body.bottom - chipH, x + w, body.bottom), n, u * 0.85f, on = n == navWith) {
                sp().edit().putString("ev_nav", n).apply()
            }
            x += w + u * 0.3f
        }
        val area = RectF(body.left, body.top, body.right, body.bottom - chipH - u * 0.4f)
        if (list.isEmpty()) {
            v.dim.textSize = u * 0.65f
            c.drawText(if (EvChargers.loading) "Finding chargers near you…" else EvChargers.error ?: "Finding chargers…", area.left, area.top + u, v.dim)
            return
        }
        val rowH = u * 1.9f
        val rows = ((area.height()) / rowH).toInt().coerceAtLeast(1)
        val maxScroll = ((list.size - rows) * rowH).coerceAtLeast(0f)
        if (DashboardView.pageScroll > maxScroll) DashboardView.pageScroll = maxScroll
        c.save()
        c.clipRect(area)
        list.forEachIndexed { i, ch ->
            val top = area.top + i * rowH - DashboardView.pageScroll
            if (top > area.bottom || top + rowH < area.top) return@forEachIndexed
            val r = RectF(area.left, top + u * 0.08f, area.right, top + rowH - u * 0.08f)
            pages.card(c, r, u)
            v.accent.textSize = u * 0.65f
            v.accent.typeface = v.bold
            val dist = if (ch.km < 1) "${(ch.km * 1000).toInt()} m" else String.format(Locale.US, "%.1f km", ch.km)
            c.drawText(dist, r.right - u * 0.5f - v.accent.measureText(dist), r.centerY() + u * 0.22f, v.accent)
            v.accent.typeface = null
            val tx = r.left + u * 0.5f
            val maxW = r.width() - u * 4.5f
            v.text.textSize = u * 0.62f
            v.text.typeface = v.bold
            c.drawText(pages.fit(ch.name, v.text, maxW), tx, r.centerY() - u * 0.05f, v.text)
            v.text.typeface = null
            v.dim.textSize = u * 0.45f
            val info = listOfNotNull(ch.plugs.joinToString(", ").takeIf { it.isNotBlank() }, ch.kw.takeIf { it.isNotBlank() },
                ch.capacity.takeIf { it > 0 }?.let { "$it points" }, ch.operator.takeIf { it.isNotBlank() && it != ch.name }).joinToString(" · ")
            c.drawText(pages.fit(info.ifBlank { "Details not listed" }, v.dim, maxW), tx, r.centerY() + u * 0.6f, v.dim)
            val pkg = when (navWith) { "Google Maps" -> "com.google.android.apps.maps"; "Waze" -> "com.waze"; else -> "" }
            pages.taps += RectF(r.left, maxOf(r.top, area.top), r.right, minOf(r.bottom, area.bottom)) to { v.onQuick("navto:${ch.lat},${ch.lng}|$pkg") }
        }
        c.restore()
    }

    // ---------------------------------------------------------------- Notes & tasks

    private fun notes(c: Canvas, body: RectF, u: Float) {
        val list = Notes.sorted(ctx)
        if (list.isEmpty()) {
            v.dim.textSize = u * 0.7f
            c.drawText("No notes yet. Add them in the phone app → Notes & tasks.", body.left, body.top + u, v.dim)
            return
        }
        val rowH = u * 1.7f
        val rows = (body.height() / rowH).toInt().coerceAtLeast(1)
        val maxScroll = ((list.size - rows) * rowH).coerceAtLeast(0f)
        if (DashboardView.pageScroll > maxScroll) DashboardView.pageScroll = maxScroll
        c.save()
        c.clipRect(body)
        list.forEachIndexed { i, n ->
            val top = body.top + i * rowH - DashboardView.pageScroll
            if (top > body.bottom || top + rowH < body.top) return@forEachIndexed
            val r = RectF(body.left, top + u * 0.08f, body.right, top + rowH - u * 0.08f)
            pages.card(c, r, u)
            var tx = r.left + u * 0.6f
            if (n.task) {
                val box = RectF(tx, r.centerY() - u * 0.45f, tx + u * 0.9f, r.centerY() + u * 0.45f)
                p.style = if (n.done) Paint.Style.FILL else Paint.Style.STROKE
                p.strokeWidth = u * 0.1f
                p.color = if (n.done) v.accent.color else v.dim.color
                c.drawRoundRect(box, u * 0.2f, u * 0.2f, p)
                if (n.done) {
                    p.color = Color.parseColor("#0E1116")
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = u * 0.14f
                    c.drawLine(box.left + u * 0.2f, box.centerY(), box.centerX() - u * 0.05f, box.bottom - u * 0.22f, p)
                    c.drawLine(box.centerX() - u * 0.05f, box.bottom - u * 0.22f, box.right - u * 0.18f, box.top + u * 0.22f, p)
                }
                p.style = Paint.Style.FILL
                tx = box.right + u * 0.5f
                pages.taps += RectF(r.left, maxOf(r.top, body.top), r.right, minOf(r.bottom, body.bottom)) to { Notes.toggle(ctx, n.id) }
            }
            val paint = if (n.done) v.dim else v.text
            paint.textSize = u * 0.68f
            paint.isStrikeThruText = n.done
            c.drawText(pages.fit(n.text, paint, r.right - tx - u * 0.5f), tx, r.centerY() + u * 0.25f, paint)
            paint.isStrikeThruText = false
        }
        c.restore()
    }

    // ---------------------------------------------------------------- Shortcuts widget

    fun shortcuts(c: Canvas, r: RectF, u: Float) {
        pages.card(c, r, u)
        v.dim.textSize = u * 0.42f
        v.dim.typeface = v.bold
        c.drawText("SHORTCUTS", r.left + u * 0.5f, r.top + u * 0.85f, v.dim)
        v.dim.typeface = null
        val list = Browser.bookmarks(ctx)
        if (list.isEmpty()) {
            v.dim.textSize = u * 0.45f
            c.drawText(pages.fit("Add sites in the phone app → Shortcuts", v.dim, r.width() - u), r.left + u * 0.5f, r.top + u * 1.8f, v.dim)
            return
        }
        val area = RectF(r.left + u * 0.4f, r.top + u * 1.2f, r.right - u * 0.4f, r.bottom - u * 0.4f)
        val tile = u * 2.6f
        val cols = maxOf(1, (area.width() / (tile + u * 0.3f)).toInt())
        val rows = maxOf(1, (area.height() / (tile * 0.8f)).toInt())
        val w = (area.width() - (cols - 1) * u * 0.3f) / cols
        val h = (area.height() - (rows - 1) * u * 0.3f) / rows
        list.take(cols * rows).forEachIndexed { i, b ->
            val x = area.left + (i % cols) * (w + u * 0.3f)
            val y = area.top + (i / cols) * (h + u * 0.3f)
            val t = RectF(x, y, x + w, y + h)
            p.color = Color.argb(60, 128, 128, 128)
            c.drawRoundRect(t, u * 0.3f, u * 0.3f, p)
            // First letter as a badge, then the name.
            val badge = min(t.height() * 0.5f, u * 1.2f)
            p.color = v.accent.color
            c.drawCircle(t.centerX(), t.top + t.height() * 0.38f, badge / 2, p)
            p.color = Color.parseColor("#0E1116")
            p.textSize = badge * 0.55f
            p.typeface = v.bold
            val ch = b.title.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "•"
            c.drawText(ch, t.centerX() - p.measureText(ch) / 2, t.top + t.height() * 0.38f + p.textSize * 0.36f, p)
            p.typeface = null
            v.text.textSize = u * 0.42f
            val name = pages.fit(b.title, v.text, t.width() - u * 0.3f)
            c.drawText(name, t.centerX() - v.text.measureText(name) / 2, t.bottom - u * 0.35f, v.text)
            v.extra.taps += RectF(t) to { v.onOpenLink(b.url) }
        }
    }
}
