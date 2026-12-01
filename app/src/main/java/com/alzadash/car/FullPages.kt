package com.alzadash.car

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.alzadash.core.Hijri
import com.alzadash.core.Iptv
import com.alzadash.core.Prayer
import com.alzadash.core.Prefs
import com.alzadash.core.Radio
import com.alzadash.core.TripTracker
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.min

/**
 * Full-screen car pages opened from the car menu (4.17+): each has a title bar with ✕ and
 * fills the rest of the screen. A page draws itself into its body and registers its tap areas.
 * 4.18: Prayer, Radio and TV.
 */
internal class FullPages(private val v: DashboardView) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val close = RectF()
    val taps = mutableListOf<Pair<RectF, () -> Unit>>()
    internal val ctx: Context get() = v.context

    fun title(kind: String) = when (kind) {
        "prayer" -> "Prayer"
        "radiopage" -> "Radio"
        "tv" -> "TV"
        "parking" -> "Parking"
        "custom" -> "Custom page"
        "notes" -> "Notes & tasks"
        else -> kind
    }

    fun draw(c: Canvas, area: RectF, kind: String) {
        taps.clear()
        val u = min(area.width() / 24f, area.height() / 13f)
        // Title bar.
        v.text.textSize = u * 0.95f
        v.text.typeface = v.bold
        c.drawText(title(kind), area.left + u * 0.8f, area.top + u * 1.45f, v.text)
        v.text.typeface = null
        val cs = u * 1.6f
        close.set(area.right - u * 0.6f - cs * 1.2f, area.top + u * 0.35f, area.right - u * 0.6f, area.top + u * 0.35f + cs)
        p.color = Color.argb(70, 128, 128, 128)
        c.drawRoundRect(close, cs * 0.3f, cs * 0.3f, p)
        p.color = v.text.color
        p.strokeWidth = u * 0.14f
        p.strokeCap = Paint.Cap.ROUND
        val k = cs * 0.22f
        c.drawLine(close.centerX() - k, close.centerY() - k, close.centerX() + k, close.centerY() + k, p)
        c.drawLine(close.centerX() + k, close.centerY() - k, close.centerX() - k, close.centerY() + k, p)
        val body = RectF(area.left + u * 0.6f, area.top + u * 2.4f, area.right - u * 0.6f, area.bottom - u * 0.5f)
        // Title-bar extras, left of ✕.
        val barRight = close.left - u * 0.4f
        when (kind) {
            "prayer" -> prayer(c, body, u)
            "radiopage" -> radio(c, body, u, barRight, area.top + u * 0.35f, cs)
            "tv" -> tv(c, body, u, barRight, area.top + u * 0.35f, cs)
            else -> pageExtra(c, body, u, kind, barRight, area.top + u * 0.35f, cs)
        }
        // Keep clocks and countdowns moving.
        v.postInvalidateDelayed(1000)
    }

    /** Pages added after 4.18 draw here (see [extraPages]). */
    private fun pageExtra(c: Canvas, body: RectF, u: Float, kind: String, barRight: Float, barTop: Float, barH: Float) {
        val f = extraPages[kind]
        if (f != null) return f(c, body, u, barRight, barTop, barH)
        v.dim.textSize = u * 0.7f
        c.drawText("Nothing here yet.", body.left, body.top + u, v.dim)
    }

    /** Later pages register themselves here: kind → draw(canvas, body, u, barRight, barTop, barH). */
    val extraPages = HashMap<String, (Canvas, RectF, Float, Float, Float, Float) -> Unit>()

    fun tap(x: Float, y: Float) {
        if (close.contains(x, y)) return DashboardView.openPage(null)
        taps.firstOrNull { it.first.contains(x, y) }?.second?.invoke()
    }

    // ---------------------------------------------------------------- helpers

    internal fun card(c: Canvas, r: RectF, u: Float) = c.drawRoundRect(r, u * 0.4f, u * 0.4f, v.card)

    internal fun fit(s: String, paint: Paint, max: Float): String {
        if (paint.measureText(s) <= max) return s
        var end = s.length
        while (end > 0 && paint.measureText(s, 0, end) + paint.measureText("…") > max) end--
        return s.substring(0, end) + "…"
    }

    /** A rounded button with a label; returns its rect. */
    internal fun button(c: Canvas, r: RectF, label: String, u: Float, on: Boolean = false, onTap: () -> Unit): RectF {
        p.color = if (on) v.accent.color else Color.argb(70, 128, 128, 128)
        c.drawRoundRect(r, r.height() * 0.3f, r.height() * 0.3f, p)
        val t = if (on) Paint(v.text).apply { color = Color.parseColor("#0E1116") } else v.text
        t.textSize = min(u * 0.6f, r.height() * 0.45f)
        t.typeface = v.bold
        val s = fit(label, t, r.width() - u * 0.4f)
        c.drawText(s, r.centerX() - t.measureText(s) / 2, r.centerY() + t.textSize * 0.36f, t)
        t.typeface = null
        taps += RectF(r) to onTap
        return r
    }

    private fun hm(ms: Long): String = SimpleDateFormat(if (android.text.format.DateFormat.is24HourFormat(ctx)) "HH:mm" else "h:mm a", Locale.US).format(Date(ms))

    private fun span(ms: Long): String {
        val m = (ms / 60_000).coerceAtLeast(0)
        return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"
    }

    // ---------------------------------------------------------------- Prayer

    private fun prayer(c: Canvas, body: RectF, u: Float) {
        val (lat, lng) = TripTracker.position(ctx)
        val now = System.currentTimeMillis()
        val today = Prayer.forDay(lat, lng, Calendar.getInstance())
        fun at(name: String) = today.firstOrNull { it.name == name }?.atMillis ?: 0L
        // JAKIM-style extras: Imsak 10 minutes before Subuh, Dhuha 28 minutes after Syuruk.
        val rows = listOf("Imsak" to at("Subuh") - 10 * 60_000, "Subuh" to at("Subuh"), "Syuruk" to at("Syuruk"),
            "Dhuha" to at("Syuruk") + 28 * 60_000, "Zohor" to at("Zohor"), "Asar" to at("Asar"),
            "Maghrib" to at("Maghrib"), "Isyak" to at("Isyak"))
        val next = Prayer.next(lat, lng, now)
        val prev = today.filter { it.name != "Syuruk" && it.atMillis <= now }.maxByOrNull { it.atMillis }
        val split = body.left + body.width() * 0.46f

        // Left: next prayer, countdown and progress, dates; Qibla underneath.
        val hero = RectF(body.left, body.top, split - u * 0.4f, body.top + body.height() * 0.56f)
        card(c, hero, u)
        v.dim.textSize = u * 0.48f
        v.dim.typeface = v.bold
        c.drawText("NEXT PRAYER", hero.left + u * 0.6f, hero.top + u * 1.0f, v.dim)
        v.dim.typeface = null
        v.text.textSize = u * 1.9f
        v.text.typeface = v.bold
        c.drawText(next.name, hero.left + u * 0.6f, hero.top + u * 2.9f, v.text)
        v.text.typeface = null
        v.accent.textSize = u * 1.05f
        val left = "${hm(next.atMillis)}  ·  in ${span(next.atMillis - now)}"
        c.drawText(fit(left, v.accent, hero.width() - u * 1.2f), hero.left + u * 0.6f, hero.top + u * 4.2f, v.accent)
        val bar = RectF(hero.left + u * 0.6f, hero.top + u * 4.8f, hero.right - u * 0.6f, hero.top + u * 5.1f)
        p.color = Color.argb(60, 128, 128, 128)
        c.drawRoundRect(bar, bar.height(), bar.height(), p)
        val start = prev?.atMillis ?: (next.atMillis - 6 * 3_600_000L)
        val frac = ((now - start).toFloat() / (next.atMillis - start).coerceAtLeast(1)).coerceIn(0f, 1f)
        p.color = v.accent.color
        c.drawRoundRect(RectF(bar.left, bar.top, bar.left + bar.width() * frac, bar.bottom), bar.height(), bar.height(), p)
        v.dim.textSize = u * 0.55f
        val dates = Hijri.today() + "  ·  " + SimpleDateFormat("EEE d MMM", Locale.US).format(Date(now))
        c.drawText(fit(dates, v.dim, hero.width() - u * 1.2f), hero.left + u * 0.6f, hero.bottom - u * 0.6f, v.dim)
        val q = RectF(body.left, hero.bottom + u * 0.4f, split - u * 0.4f, body.bottom)
        v.extra.qibla(c, q, min(q.height() / 5f, q.width() / 6f), lat, lng)

        // Right: the day's times.
        val list = RectF(split + u * 0.0f, body.top, body.right, body.bottom)
        val rowH = list.height() / rows.size
        rows.forEachIndexed { i, (name, at) ->
            val r = RectF(list.left, list.top + i * rowH + u * 0.06f, list.right, list.top + (i + 1) * rowH - u * 0.06f)
            val isNext = name == next.name && at == next.atMillis
            val isNow = prev != null && name == prev.name
            if (isNext || isNow) {
                p.color = if (isNow) v.accent.color else Color.argb(70, 128, 128, 128)
                p.alpha = if (isNow) 70 else 255
                c.drawRoundRect(r, r.height() * 0.3f, r.height() * 0.3f, p)
            }
            val ts = min(u * 0.75f, r.height() * 0.5f)
            val paint = if (name == "Imsak" || name == "Syuruk" || name == "Dhuha") v.dim else v.text
            paint.textSize = ts
            paint.typeface = if (isNext || isNow) v.bold else null
            c.drawText(name, r.left + u * 0.6f, r.centerY() + ts * 0.36f, paint)
            val tm = hm(at)
            c.drawText(tm, r.right - u * 0.6f - paint.measureText(tm), r.centerY() + ts * 0.36f, paint)
            paint.typeface = null
            val tag = if (isNow) "now" else if (isNext) "next" else ""
            if (tag.isNotEmpty()) {
                v.accent.textSize = ts * 0.7f
                c.drawText(tag, r.left + r.width() * 0.45f, r.centerY() + ts * 0.3f, v.accent)
            }
        }
    }

    // ---------------------------------------------------------------- Radio

    private fun favs(): Set<String> = ctx.getSharedPreferences("alzadash", Context.MODE_PRIVATE).getStringSet("radio_favs", emptySet()) ?: emptySet()
    private fun toggleFav(name: String) {
        val sp = ctx.getSharedPreferences("alzadash", Context.MODE_PRIVATE)
        val s = favs().toMutableSet()
        if (!s.add(name)) s.remove(name)
        sp.edit().putStringSet("radio_favs", s).apply()
    }

    private fun radio(c: Canvas, body: RectF, u: Float, barRight: Float, barTop: Float, barH: Float) {
        val stations = Prefs(ctx).orderedStations
        val st = Radio.current ?: Prefs(ctx).lastStation ?: stations.firstOrNull()
        val playing = Radio.playing
        // Star in the title bar for the station showing.
        if (st != null) {
            val star = RectF(barRight - barH * 1.2f, barTop, barRight, barTop + barH)
            button(c, star, if (st.name in favs()) "★" else "☆", u, on = st.name in favs()) { toggleFav(st.name) }
        }
        // Station name and what's on.
        v.text.textSize = u * 1.7f
        v.text.typeface = v.bold
        c.drawText(fit(st?.name ?: "No stations yet", v.text, body.width()), body.left + u * 0.2f, body.top + u * 1.5f, v.text)
        v.text.typeface = null
        v.dim.textSize = u * 0.6f
        val sub = when {
            st == null -> "Add stations in the phone app → Radio stations"
            playing -> Radio.streamTitle?.takeIf { it.isNotBlank() } ?: "Live"
            else -> "Paused"
        }
        c.drawText(fit(sub, v.dim, body.width()), body.left + u * 0.2f, body.top + u * 2.4f, v.dim)

        // The dial: stations spread along a scale, the current one in the middle.
        val dial = RectF(body.left, body.top + u * 3.0f, body.right, body.top + u * 5.6f)
        if (stations.isNotEmpty()) {
            val idx = stations.indexOfFirst { it.name == st?.name }.coerceAtLeast(0)
            val gap = u * 4.2f
            p.color = v.dim.color
            p.strokeWidth = u * 0.06f
            var tx = dial.left
            while (tx < dial.right) {
                val tall = ((tx - dial.centerX()) / (gap / 4)).toInt() % 4 == 0
                c.drawLine(tx, dial.bottom - u * (if (tall) 1.0f else 0.5f), tx, dial.bottom, p)
                tx += gap / 8
            }
            for (i in stations.indices) {
                val x = dial.centerX() + (i - idx) * gap
                if (x < dial.left - gap || x > dial.right + gap) continue
                val name = stations[i].name
                val cur = i == idx
                val paint = if (cur) v.accent else v.dim
                paint.textSize = u * (if (cur) 0.7f else 0.55f)
                paint.typeface = if (cur) v.bold else null
                val s = fit(name, paint, gap * 0.9f)
                c.drawText(s, x - paint.measureText(s) / 2, dial.top + u * 0.9f, paint)
                paint.typeface = null
                if (!cur) taps += RectF(x - gap / 2, dial.top, x + gap / 2, dial.bottom) to { v.onQuick("radio:$name") }
            }
            p.color = v.accent.color
            p.strokeWidth = u * 0.14f
            c.drawLine(dial.centerX(), dial.top + u * 1.2f, dial.centerX(), dial.bottom + u * 0.2f, p)
            c.drawCircle(dial.centerX(), dial.bottom - u * 0.4f, u * 0.25f, p)
        }

        // Controls.
        val b = u * 2.4f
        val cy = dial.bottom + u * 2.0f
        val play = RectF(body.centerX() - b / 2, cy - b / 2, body.centerX() + b / 2, cy + b / 2)
        p.color = v.accent.color
        c.drawOval(play, p)
        taps += RectF(play) to {
            if (Radio.playing) Radio.stop(ctx) else st?.let { v.onQuick("radio:${it.name}") }
        }
        p.color = Color.parseColor("#0E1116")
        if (playing) {
            val w = b * 0.1f
            c.drawRect(play.centerX() - w * 1.7f, play.top + b * 0.3f, play.centerX() - w * 0.5f, play.bottom - b * 0.3f, p)
            c.drawRect(play.centerX() + w * 0.5f, play.top + b * 0.3f, play.centerX() + w * 1.7f, play.bottom - b * 0.3f, p)
        } else {
            c.drawPath(android.graphics.Path().apply {
                moveTo(play.centerX() - b * 0.12f, play.top + b * 0.28f); lineTo(play.centerX() + b * 0.22f, cy); lineTo(play.centerX() - b * 0.12f, play.bottom - b * 0.28f); close()
            }, p)
        }
        button(c, RectF(play.left - u * 0.8f - b * 1.4f, cy - b * 0.35f, play.left - u * 0.8f, cy + b * 0.35f), "◀◀", u) { v.onRadioStep(-1) }
        button(c, RectF(play.right + u * 0.8f, cy - b * 0.35f, play.right + u * 0.8f + b * 1.4f, cy + b * 0.35f), "▶▶", u) { v.onRadioStep(1) }

        // Favourites, then every other station, as chips.
        val f = favs()
        val chips = stations.filter { it.name in f } + stations.filter { it.name !in f }
        var x = body.left
        var y = cy + b * 0.5f + u * 0.8f
        v.dim.textSize = u * 0.45f
        v.dim.typeface = v.bold
        c.drawText(if (f.isEmpty()) "STATIONS  ·  tap ☆ to make a favourite" else "FAVOURITES FIRST", body.left, y, v.dim)
        v.dim.typeface = null
        y += u * 0.4f
        val h = u * 1.3f
        for (s in chips) {
            v.text.textSize = u * 0.55f
            val w = v.text.measureText(s.name) + u * 1.4f + (if (s.name in f) u * 0.8f else 0f)
            if (x + w > body.right) { x = body.left; y += h + u * 0.3f }
            if (y + h > body.bottom) break
            button(c, RectF(x, y, x + w, y + h), (if (s.name in f) "★ " else "") + s.name, u, on = s.name == st?.name) { v.onQuick("radio:${s.name}") }
            x += w + u * 0.3f
        }
    }

    // ---------------------------------------------------------------- TV

    private fun tv(c: Canvas, body: RectF, u: Float, barRight: Float, barTop: Float, barH: Float) {
        Iptv.refresh(ctx)
        // Country chips in the title bar (a playlist link set on the phone replaces them).
        if (Iptv.customUrl(ctx).isBlank()) {
            var x = barRight
            for ((code, _) in Iptv.COUNTRIES.reversed()) {
                val w = barH * 1.6f
                x -= w
                button(c, RectF(x, barTop, x + w - u * 0.2f, barTop + barH), code, u, on = code == Iptv.country(ctx)) { Iptv.setCountry(ctx, code) }
            }
        }
        val list = Iptv.sorted(ctx)
        if (list.isEmpty()) {
            v.dim.textSize = u * 0.7f
            c.drawText(if (Iptv.loading) "Loading channels…" else Iptv.error ?: "No channels", body.left, body.top + u, v.dim)
            return
        }
        val favs = Iptv.favourites(ctx)
        val cols = if (body.width() > u * 18f) 2 else 1
        val rowH = u * 1.9f
        val colW = (body.width() - u * 0.4f * (cols - 1)) / cols
        val listTop = body.top
        val listBottom = body.bottom - u * 0.9f
        val rowsVisible = ((listBottom - listTop) / rowH).toInt().coerceAtLeast(1)
        val totalRows = (list.size + cols - 1) / cols
        val maxScroll = ((totalRows - rowsVisible) * rowH).coerceAtLeast(0f)
        if (DashboardView.pageScroll > maxScroll) DashboardView.pageScroll = maxScroll
        val first = (DashboardView.pageScroll / rowH).toInt()
        c.save()
        c.clipRect(body.left, listTop, body.right, listBottom)
        for (row in first until minOf(totalRows, first + rowsVisible + 1)) {
            for (col in 0 until cols) {
                val i = row * cols + col
                if (i >= list.size) break
                val ch = list[i]
                val top = listTop + row * rowH - DashboardView.pageScroll
                val r = RectF(body.left + col * (colW + u * 0.4f), top + u * 0.1f, body.left + col * (colW + u * 0.4f) + colW, top + rowH - u * 0.1f)
                card(c, r, u)
                val ls = r.height() - u * 0.5f
                val logoR = RectF(r.left + u * 0.25f, r.top + u * 0.25f, r.left + u * 0.25f + ls * 1.4f, r.bottom - u * 0.25f)
                p.color = Color.WHITE
                p.alpha = 235
                c.drawRoundRect(logoR, u * 0.2f, u * 0.2f, p)
                p.alpha = 255
                Iptv.logo(ch.logo) { v.postInvalidate() }?.let { bmp ->
                    val sc = min(logoR.width() * 0.9f / bmp.width, logoR.height() * 0.9f / bmp.height)
                    val w = bmp.width * sc
                    val h = bmp.height * sc
                    c.drawBitmap(bmp, null, RectF(logoR.centerX() - w / 2, logoR.centerY() - h / 2, logoR.centerX() + w / 2, logoR.centerY() + h / 2), p)
                }
                val star = RectF(r.right - r.height(), r.top, r.right, r.bottom)
                val tx = logoR.right + u * 0.4f
                v.text.textSize = u * 0.62f
                v.text.typeface = v.bold
                c.drawText(fit(ch.name, v.text, star.left - tx), tx, r.centerY() - u * 0.05f, v.text)
                v.text.typeface = null
                v.dim.textSize = u * 0.45f
                c.drawText(fit(ch.group.ifBlank { "TV" }, v.dim, star.left - tx), tx, r.centerY() + u * 0.6f, v.dim)
                val on = ch.url in favs
                v.accent.textSize = u * 0.9f
                val sym = if (on) "★" else "☆"
                c.drawText(sym, star.centerX() - v.accent.measureText(sym) / 2, star.centerY() + u * 0.32f, if (on) v.accent else v.dim.apply { textSize = u * 0.9f })
                if (r.bottom > listTop && r.top < listBottom) {
                    taps += RectF(star) to { Iptv.toggleFavourite(ctx, ch) }
                    taps += RectF(r.left, maxOf(r.top, listTop), star.left, minOf(r.bottom, listBottom)) to {
                        v.onQuick("tv:${ch.name}\u0001${ch.url}")
                    }
                }
            }
        }
        c.restore()
        v.dim.textSize = u * 0.4f
        val src = if (Iptv.customUrl(ctx).isBlank()) "Channels from the public iptv-org lists · drag up and down to scroll · picture only when parked"
        else "Your playlist · drag up and down to scroll · picture only when parked"
        c.drawText(fit(src, v.dim, body.width()), body.left, body.bottom - u * 0.1f, v.dim)
    }

    companion object {
        /** Car-menu actions that open a page here. */
        val KINDS = setOf("prayer", "tv", "parking", "custom", "notes", "radiopage")
    }
}
