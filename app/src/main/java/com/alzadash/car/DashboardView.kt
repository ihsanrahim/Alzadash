package com.alzadash.car

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.format.DateFormat
import android.view.MotionEvent
import android.view.View
import com.alzadash.core.Background
import com.alzadash.core.DashLayout
import com.alzadash.core.Feature
import com.alzadash.core.Features
import com.alzadash.core.Hijri
import com.alzadash.core.LyricLine
import com.alzadash.core.News
import com.alzadash.core.Lyrics
import com.alzadash.core.Look
import com.alzadash.core.NowPlaying
import com.alzadash.core.Prayer
import com.alzadash.core.Prefs
import com.alzadash.core.Radio
import com.alzadash.core.Station
import com.alzadash.core.Track
import com.alzadash.core.TripTracker
import com.alzadash.core.Weather
import com.alzadash.core.Widget
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.min

/**
 * The dashboard face: time, dates, next prayer with countdown, weather, speed and trip,
 * what's playing, and a vertical shortcut bar on the right. Redrawn twice a second.
 */
class DashboardView(context: Context) : View(context) {
    var visibleArea = Rect()
        set(value) {
            field = value
            invalidate()
        }

    internal val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    internal val dim = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = DIM }
    internal val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ACCENT }
    internal val warm = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WARM }
    internal val card = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CARD; alpha = 215 }
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ACCENT }
    internal val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    internal val light = Typeface.create("sans-serif-light", Typeface.NORMAL)

    private val prevRect = RectF()
    private val nextRect = RectF()
    private val shade = Paint().apply { color = Color.argb(150, 0, 0, 0) }
    private val bgPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    /** Called when the ◀ or ▶ radio button is tapped, with -1 or +1. */
    var onRadioStep: (Int) -> Unit = {}
    /** Called when a station in the radio row is tapped. */
    var onStationTap: (Station) -> Unit = {}

    /** Called when the ⚙ settings button is tapped. */
    var onSettingsTap: () -> Unit = {}

    /** Called when one of the small buttons above ⚙ is tapped: "mic", "radio", "nav" or "web". */
    var onQuick: (String) -> Unit = {}

    /** Drawn as a preview in the phone's editor: no taps, nothing that changes car state. */
    var preview = false

    private val playerRects = mutableListOf<Pair<RectF, Int>>()

    /**
     * Top-right corner still covered by Android Auto's one required button; widgets that
     * would sit under it start just below it.
     */
    private val reserved = RectF()

    /** Kept for callers; phone apps are shown on the car screen by mirroring. */
    var onOpenApp: (String) -> Unit = {}

    /** Called when a news story is tapped, to open it in the car browser. */
    var onOpenLink: (String) -> Unit = {}

    private val newsPage by lazy { NewsPage(context) }
    private val newsRect = RectF()
    private var tickerX = 0f
    private var tickerFrame = 0L

    private var hijri = ""
    private var hijriDay = -1
    private val rowRect = RectF()
    private val chipRects = mutableListOf<Pair<RectF, Station>>()
    private val settingsRect = RectF()
    private val quickRects = mutableListOf<Pair<RectF, String>>()
    private val mirrorRect = RectF()
    private val tilePaint = Paint().apply { color = Color.argb(22, 255, 255, 255) }
    private val quickIcons = mutableMapOf<String, android.graphics.drawable.Drawable?>()
    private val musicRect = RectF()
    private val closeRect = RectF()
    private val openAppRect = RectF()
    private val lyricCtlRects = mutableListOf<Pair<RectF, Int>>()
    private val artPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var track: Track? = null
    private var rowMax = 0f
    private var downX = 0f
    private var lastX = 0f
    private var dragging = false
    private var dragInRow = false
    private var downY = 0f
    private var lastY = 0f

    init {
        live[this] = Unit
        // Redraw the moment a song changes or its lyrics arrive, not on the next tick.
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val redraw: () -> Unit = { main.post { live.keys.toList().forEach { it.invalidate() } } }
        NowPlaying.onChange = redraw
        Lyrics.onFound = redraw
    }

    private fun on(f: Feature) = Features.on(context, f)

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (preview) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                lastX = event.x
                downY = event.y
                lastY = event.y
                dragging = false
                dragInRow = rowRect.contains(event.x, event.y)
            }
            MotionEvent.ACTION_MOVE -> {
                if (lyricsOpen) {
                    if (abs(event.y - downY) > height / 60f) dragging = true
                    if (dragging) scrollLyrics(lastY - event.y)
                    lastY = event.y
                    return true
                }
                if (dragInRow && abs(event.x - downX) > width / 80f) dragging = true
                if (dragging) {
                    scrollRow(lastX - event.x)
                    lastX = event.x
                }
            }
            MotionEvent.ACTION_UP -> if (!dragging) tap(event.x, event.y)
        }
        return true
    }

    private fun tap(x: Float, y: Float) {
        if (menu.tap(x, y)) return
        if (fullPage != null) { pages.tap(x, y); invalidate(); return }
        if (newsOpen) {
            when (val a = newsPage.tap(x, y)) {
                is NewsPage.Action.Close -> showNews(false)
                is NewsPage.Action.Open -> onOpenLink(a.url)
                null -> invalidate()
            }
            return
        }
        if (lyricsOpen) {
            when {
                closeRect.contains(x, y) -> showLyrics(false)
                else -> lyricCtlRects.firstOrNull { it.first.contains(x, y) }?.let {
                    NowPlaying.control(context, it.second)
                    postInvalidateDelayed(300)
                }
            }
            return
        }
        extra.taps.firstOrNull { it.first.contains(x, y) }?.let { it.second(); return }
        if (pagePrevRect.contains(x, y)) { turnPage(context, -1); return }
        if (pageNextRect.contains(x, y)) { turnPage(context, 1); return }
        playerRects.firstOrNull { it.first.contains(x, y) }?.let { NowPlaying.control(context, it.second); postInvalidateDelayed(300); return }
        when {
            mirrorRect.contains(x, y) -> onQuick("mirror")
            settingsRect.contains(x, y) -> onSettingsTap()
            quickRects.any { it.first.contains(x, y) } -> onQuick(quickRects.first { it.first.contains(x, y) }.second)
            prevRect.contains(x, y) -> onRadioStep(-1)
            nextRect.contains(x, y) -> onRadioStep(1)
            musicRect.contains(x, y) && track != null -> showLyrics(true)
            newsRect.contains(x, y) -> showNews(true)
            rowRect.contains(x, y) -> chipRects.firstOrNull { it.first.contains(x, y) }?.let { onStationTap(it.second) }
            else -> {}
        }
    }

    /**
     * When set, the dashboard is drawn as a narrow column inside this area (the map sits
     * beside it) and the shortcut bar is left out.
     */
    var panel: RectF? = null
        set(value) {
            field = value
            invalidate()
        }

    internal val extra = ExtraWidgets(this)

    /** In the phone editor: the page being edited. On the car this is null and [page] is used. */
    var editPage: Int? = null

    private var theme = com.alzadash.core.CardTheme.forName("Dark", 12)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pagePrevRect = RectF()
    private val pageNextRect = RectF()
    private var artKey: Bitmap? = null
    private var artBlur: Bitmap? = null

    /** Applies the chosen card style to the shared paints, once per frame. */
    private fun applyTheme() {
        theme = com.alzadash.core.CardTheme.now(context)
        text.color = theme.text
        dim.color = theme.dim
        card.color = theme.card
        card.alpha = theme.cardAlpha
        shade.color = Color.argb(theme.shade, 0, 0, 0)
        strokePaint.color = theme.stroke
        strokePaint.strokeWidth = theme.strokeWidth * resources.displayMetrics.density
    }

    /** A cheap blur: the cover shrunk to a few pixels and stretched back with filtering. */
    private fun blurredArt(): Bitmap? {
        val art = NowPlaying.art(context) ?: return null
        if (art !== artKey) {
            artKey = art
            artBlur = try {
                val small = Bitmap.createScaledBitmap(art, 12, maxOf(1, 12 * art.height / maxOf(1, art.width)), true)
                Bitmap.createScaledBitmap(small, 96, maxOf(1, 96 * art.height / maxOf(1, art.width)), true)
            } catch (_: Exception) { null }
        }
        return artBlur
    }

    private fun drawBackdrop(canvas: Canvas) {
        canvas.drawColor(theme.bg)
        when (Look.backdrop(context)) {
            "Album art" -> (blurredArt() ?: if (on(Feature.BACKGROUND)) Background.get(context) else null)?.let { drawCover(canvas, it) }
            "Plain" -> {}
            else -> if (on(Feature.BACKGROUND)) Background.get(context)?.let { drawCover(canvas, it) }
        }
    }

    private val menu = MenuOverlay(this)
    internal val pages = FullPages(this)
    internal val more = MorePages(this, pages)

    override fun onDraw(canvas: Canvas) {
        drawContent(canvas)
        val full = RectF(if (visibleArea.isEmpty) Rect(0, 0, width, height) else visibleArea)
        banner?.let { drawBanner(canvas, panel ?: full, it) }
        menu.draw(canvas, panel ?: full)
    }

    /** First line Arabic, then the reading, then the meaning, in a card along the bottom. */
    private fun drawBanner(c: Canvas, area: RectF, text: String) {
        val lines = text.split('\n')
        val u = min(area.width() / 26f, area.height() / 14f)
        val pad = u * 0.7f
        val maxW = area.width() - u * 2f - pad * 2
        val box = RectF(area.left + u, area.bottom - u * 6.4f, area.right - u, area.bottom - u * 0.5f)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(235, 10, 14, 20) }
        c.drawRoundRect(box, u * 0.5f, u * 0.5f, bg)
        val ar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = u * 1.2f }
        val first = lines.getOrNull(0).orEmpty()
        while (ar.measureText(first) > maxW && ar.textSize > u * 0.5f) ar.textSize *= 0.92f
        c.drawText(first, box.centerX() - ar.measureText(first) / 2, box.top + pad + ar.textSize, ar)
        var y = box.top + pad + ar.textSize + u * 0.9f
        val lat = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ACCENT; textSize = u * 0.6f; textSkewX = -0.15f }
        val second = ellipsize(lines.getOrNull(1).orEmpty(), lat, maxW)
        c.drawText(second, box.centerX() - lat.measureText(second) / 2, y, lat)
        y += u * 0.85f
        val en = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = DIM; textSize = u * 0.52f }
        for (l in wrap(lines.getOrNull(2).orEmpty(), en, maxW).take(2)) {
            c.drawText(l, box.centerX() - en.measureText(l) / 2, y, en)
            y += u * 0.7f
        }
        postInvalidateDelayed(500)
    }

    /** Opens what a car-menu item points to (4.17). */
    internal fun openMenuItem(item: com.alzadash.core.CarMenu.Item) {
        when (item.action) {
            "home" -> { showLyrics(false); showNews(false); openPage(null); page = 0 }
            "lyrics" -> if (NowPlaying.read(context) ?: NowPlaying.readAny(context) != null) { openPage(null); showLyrics(true) } else onQuick("say:Nothing is playing")
            "news" -> { openPage(null); showNews(true) }
            "settings" -> onSettingsTap()
            in FullPages.KINDS -> { showLyrics(false); showNews(false); openPage(item.action) }
            else -> onQuick(item.action)
        }
        invalidate()
    }

    private fun drawContent(canvas: Canvas) {
        applyTheme()
        drawBackdrop(canvas)
        fullPage?.let { k ->
            if (!preview || editPage != null) {
                pages.draw(canvas, panel ?: RectF(if (visibleArea.isEmpty) Rect(0, 0, width, height) else visibleArea), k)
                return
            }
        }
        pagePrevRect.setEmpty()
        pageNextRect.setEmpty()
        rowRect.setEmpty()
        chipRects.clear()
        settingsRect.setEmpty()
        quickRects.clear()
        playerRects.clear()
        extra.taps.clear()
        mirrorRect.setEmpty()
        prevRect.setEmpty()
        nextRect.setEmpty()
        musicRect.setEmpty()
        newsRect.setEmpty()
        if (newsOpen && !preview) {
            newsPage.draw(canvas, panel ?: RectF(if (visibleArea.isEmpty) Rect(0, 0, width, height) else visibleArea))
            postInvalidateDelayed(50) // keeps the LATEST strip moving
            return
        }
        // Follows whatever is sounding: a music app that's playing wins; with the radio off,
        // a paused song stays on the card too.
        track = if (on(Feature.LYRICS) || on(Feature.NOW_PLAYING)) {
            NowPlaying.read(context) ?: if (!Radio.playing) NowPlaying.readAny(context) else null
        } else null
        if (lyricsOpen && !preview) {
            if (track == null) lyricsOpen = false else {
                drawLyricsPage(canvas, panel ?: RectF(if (visibleArea.isEmpty) Rect(0, 0, width, height) else visibleArea))
                return
            }
        }
        val (lat, lng) = TripTracker.position(context)
        Weather.refreshIfStale(lat, lng)
        panel?.let {
            drawColumn(canvas, it, lat, lng)
            return
        }
        // The dashboard fills the whole car screen, including the band Android Auto keeps
        // for its buttons; only the corner under its one remaining button is avoided.
        val a = RectF(0f, 0f, width.toFloat(), height.toFloat())
        val v = visibleArea
        reserved.setEmpty()
        if (!v.isEmpty && v.top > 0) reserved.set(width - v.top * 1.7f, 0f, width.toFloat(), v.top.toFloat())
        else if (!v.isEmpty && v.right < width) reserved.set(v.right.toFloat(), 0f, width.toFloat(), (width - v.right) * 1.2f)
        val layout = DashLayout.get(context)
        // The square tiles the widgets snap to, drawn faintly behind them.
        if (DashLayout.showGrid(context)) DashLayout.tiles(a).forEach { canvas.drawRect(it, tilePaint) }
        var dockShown = false
        val pages = DashLayout.pageCount(context)
        if (page >= pages) page = 0
        val shownPage = editPage ?: page
        val homeK = Look.homeTextScale(context)
        var rowHere = false
        var index = 0
        // 4.16 feeds: only the ones a widget on this page needs.
        fun here(w: Widget) = DashLayout.onPage(context, w, shownPage)
        if (!preview || editPage != null) com.alzadash.core.Feeds.refreshIfStale(lat, lng, here(Widget.FORECAST), here(Widget.FUEL), here(Widget.FX), here(Widget.ALERTS))
        // Each widget sits where the phone's layout editor put it, its text sized to its box.
        for (w in Widget.values()) {
            if (!DashLayout.onPage(context, w, shownPage)) continue
            val r = DashLayout.place(layout.getValue(w), a)
            val st = DashLayout.style(context, w)
            val k = st.scale * homeK
            if (!reserved.isEmpty && RectF.intersects(r, reserved) && r.bottom > reserved.bottom + 8) r.top = reserved.bottom + 4
            if (r.width() < 4 || r.height() < 4) continue
            if (w == Widget.RADIO_ROW) rowHere = true
            // Bold blocks: every widget gets the next colour of the palette.
            if (theme.palette.isNotEmpty()) { card.color = theme.palette[index % theme.palette.size]; card.alpha = 255 }
            index++
            val corner = min(r.width(), r.height()) * 0.08f
            if (theme.cardAll && (w == Widget.CLOCK || w == Widget.SPEED)) canvas.drawRoundRect(r, corner, corner, card)
            when (w) {
                Widget.CLOCK -> {
                    val u = r.height() / 3.9f * k
                    drawClock(canvas, r.left, r.top - u * 0.2f, r.width(), u * 2.3f, u, st.align)
                }
                Widget.SPEED -> {
                    val u = min(r.height() / 1.8f, r.width() / 6f) * k
                    val speedY = r.top + u * 1.15f
                    drawSpeed(canvas, r.left, speedY, u * 1.35f, u)
                    dim.textSize = u * 0.4f
                    val trip = String.format(Locale.US, "Trip %.1f km  ·  %s  ·  avg %.0f km/h",
                        TripTracker.tripMeters / 1000, duration(System.currentTimeMillis() - TripTracker.tripStartMs), TripTracker.avgKmh())
                    canvas.drawText(ellipsize(trip, dim, r.width()), r.left, speedY + u * 0.62f, dim)
                }
                Widget.PRAYER -> {
                    val cols = if (r.width() / r.height() >= 2.8f) 3 else 2
                    val u = min(r.height() / (if (cols == 3) 2.0f else 2.5f), r.width() / (cols * 2.3f + 0.8f)) * k
                    canvas.drawRoundRect(r, u * 0.4f, u * 0.4f, card)
                    drawPrayer(canvas, r, lat, lng, u, cols)
                }
                Widget.WEATHER -> {
                    val u = min(r.height() / 1.75f, r.width() / 6.5f) * k
                    canvas.drawRoundRect(r, u * 0.4f, u * 0.4f, card)
                    drawWeather(canvas, r, u)
                }
                Widget.NEWS -> drawNewsTicker(canvas, r, min(r.height() / 1.3f, r.width() / 8f) * k)
                Widget.RADIO_ROW -> drawRadioRow(canvas, r, r.height() / 0.8f * k)
                Widget.NOW_PLAYING -> drawNowPlaying(canvas, r, min(r.height() / 2.0f, r.width() / 10f) * k,
                    withButtons = !on(Feature.RADIO_ROW) || Prefs(context).orderedStations.isEmpty())
                Widget.DOCK -> {
                    drawDock(canvas, r.left, r.top, r.right, r.bottom, r.width() / 1.9f)
                    dockShown = true
                }
                Widget.CALENDAR -> drawCalendar(canvas, r, min(r.height() / 3.2f, r.width() / 7f) * k)
                Widget.AIR -> drawAir(canvas, r, min(r.height() / 5.2f, r.width() / 4.2f) * k)
                Widget.RADAR -> drawRadar(canvas, r, min(r.height(), r.width()) / 4.5f * k, lat, lng)
                Widget.PLAYER -> drawPlayer(canvas, r, min(r.height() / 3.2f, r.width() / 9f) * k)
                Widget.WEATHER2 -> drawWeather2(canvas, r, min(r.height() / 2.6f, r.width() / 4.6f) * k)
                Widget.FORECAST -> extra.forecast(canvas, r, min(r.height() / 4.6f, r.width() / 12f) * k)
                Widget.ALERTS -> extra.alerts(canvas, r, min(r.height() / 3.4f, r.width() / 9f) * k)
                Widget.QIBLA -> extra.qibla(canvas, r, min(r.height() / 5f, r.width() / 6f) * k, lat, lng)
                Widget.FUEL -> extra.fuel(canvas, r, min(r.height() / 4.6f, r.width() / 8f) * k)
                Widget.FX -> extra.fx(canvas, r, min(r.height() / 5.5f, r.width() / 8f) * k)
                Widget.HIJRI_DATE -> extra.hijri(canvas, r, min(r.height() / 3.6f, r.width() / 7f) * k)
                Widget.NAV -> extra.nav(canvas, r, min(r.height() / 2.6f, r.width() / 9f) * k)
                Widget.YOUTUBE -> extra.youtube(canvas, r, min(r.height() / 2.4f, r.width() / 9f) * k)
                Widget.GAUGE -> extra.gauge(canvas, r, min(r.height(), r.width()) / 4f * k)
                Widget.MINI_RADIO -> extra.miniRadio(canvas, r, min(r.height() / 2.4f, r.width() / 10f) * k)
                Widget.SHORTCUTS -> more.shortcuts(canvas, r, min(r.height() / 4.5f, r.width() / 10f) * k)
            }
            if (theme.strokeWidth > 0f && w != Widget.DOCK) canvas.drawRoundRect(r, corner, corner, strokePaint)
        }
        rowOnPage = rowHere
        if (pages > 1) drawPageControls(canvas, a, shownPage, pages)
        // Without the shortcut bar the ⚙ button still sits in the bottom corner.
        if (!dockShown) {
            val s = min(a.width(), a.height()) * 0.1f
            settingsRect.set(a.right - s * 1.2f, a.bottom - s * 1.2f, a.right - s * 0.2f, a.bottom - s * 0.2f)
            canvas.drawRoundRect(settingsRect, s * 0.25f, s * 0.25f, card)
            drawGear(canvas, settingsRect)
            mirrorRect.set(settingsRect.left, settingsRect.top - settingsRect.height() - s * 0.2f, settingsRect.right, settingsRect.top - s * 0.2f)
            canvas.drawRoundRect(mirrorRect, s * 0.25f, s * 0.25f, card)
            drawIcon(canvas, com.alzadash.R.drawable.ic_mirror, mirrorRect, 0.5f)
            val grid = RectF(mirrorRect.left, mirrorRect.top - mirrorRect.height() - s * 0.2f, mirrorRect.right, mirrorRect.top - s * 0.2f)
            canvas.drawRoundRect(grid, s * 0.25f, s * 0.25f, card)
            drawQuick(canvas, grid)
        }
    }

    /** Dots for the pages along the bottom, and ◀ ▶ at the sides when buttons are switched on. */
    private fun drawPageControls(canvas: Canvas, a: RectF, current: Int, pages: Int) {
        val s = min(a.width(), a.height())
        val dot = s * 0.009f
        val gap = dot * 3.2f
        val y = a.bottom - dot * 2.6f
        var x = a.centerX() - (pages - 1) * gap / 2
        for (i in 0 until pages) {
            dotPaint.color = if (i == current) ACCENT else theme.dim
            dotPaint.alpha = if (i == current) 255 else 170
            canvas.drawCircle(x, y, if (i == current) dot * 1.35f else dot, dotPaint)
            x += gap
        }
        if (!Look.pageButtons(context) || preview && editPage == null) return
        val b = s * 0.075f * Look.buttonScale(context)
        val cy = a.centerY()
        pagePrevRect.set(a.left + b * 0.15f, cy - b / 2, a.left + b * 0.15f + b * 0.7f, cy + b / 2)
        pageNextRect.set(a.right - b * 0.15f - b * 0.7f, cy - b / 2, a.right - b * 0.15f, cy + b / 2)
        dotPaint.color = Color.argb(150, 0, 0, 0)
        for ((rect, dir) in listOf(pagePrevRect to -1, pageNextRect to 1)) {
            canvas.drawRoundRect(rect, b * 0.35f, b * 0.35f, dotPaint)
            val p = android.graphics.Path()
            val cx = rect.centerX()
            val h = rect.height() * 0.18f
            p.moveTo(cx - dir * h * 0.6f, cy - h)
            p.lineTo(cx + dir * h * 0.6f, cy)
            p.lineTo(cx - dir * h * 0.6f, cy + h)
            strokeArrow.strokeWidth = h * 0.35f
            canvas.drawPath(p, strokeArrow)
        }
    }

    private val strokeArrow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }

    /** Mic, radio, maps and web as four small buttons in a 2×2 square. */
    private fun drawQuick(canvas: Canvas, r: RectF) {
        val kinds = listOf("mic" to com.alzadash.R.drawable.ic_mic, "radio" to com.alzadash.R.drawable.ic_radio,
            "nav" to com.alzadash.R.drawable.ic_nav, "web" to com.alzadash.R.drawable.ic_globe)
        val cw = r.width() / 2
        val ch = r.height() / 2
        kinds.forEachIndexed { i, (kind, res) ->
            val cell = RectF(r.left + (i % 2) * cw, r.top + (i / 2) * ch, r.left + (i % 2 + 1) * cw, r.top + (i / 2 + 1) * ch)
            quickRects += cell to kind
            val size = min(cw, ch) * 0.5f * Look.buttonScale(context)
            val icon = quickIcons.getOrPut(kind) {
                try { context.getDrawable(res)?.mutate()?.apply { setTint(Color.WHITE) } } catch (_: Exception) { null }
            } ?: return@forEachIndexed
            icon.setBounds((cell.centerX() - size / 2).toInt(), (cell.centerY() - size / 2).toInt(),
                (cell.centerX() + size / 2).toInt(), (cell.centerY() + size / 2).toInt())
            icon.draw(canvas)
        }
    }

    /**
     * Headlines in a small card. While parked they scroll along; while driving one headline
     * shows at a time, changing every 10 seconds. Tap for the full news page.
     */
    private fun drawNewsTicker(canvas: Canvas, r: RectF, u: Float) {
        newsRect.set(r)
        canvas.drawRoundRect(r, u * 0.4f, u * 0.4f, card)
        val items = News.ticker()
        val x = r.left + u * 0.4f
        accent.textSize = u * 0.3f
        canvas.drawText("NEWS", x, r.top + u * 0.45f, accent)
        dim.textSize = u * 0.26f
        val more = "Tap for all news ›"
        canvas.drawText(more, r.right - u * 0.4f - dim.measureText(more), r.top + u * 0.45f, dim)
        text.typeface = Typeface.DEFAULT
        text.textSize = u * 0.42f
        val baseline = r.top + u * 1.0f
        if (items.isEmpty()) {
            dim.textSize = u * 0.38f
            canvas.drawText("Loading headlines…", x, baseline, dim)
            return
        }
        canvas.save()
        canvas.clipRect(x, r.top, r.right - u * 0.3f, r.bottom)
        if (TripTracker.isParked()) {
            val line = items.joinToString("   •   ") { it.title }
            val w = text.measureText(line + "   •   ")
            val now = System.currentTimeMillis()
            if (tickerFrame != 0L) tickerX += (now - tickerFrame) * u * 0.0012f
            tickerFrame = now
            if (tickerX > w) tickerX -= w
            canvas.drawText(line, x - tickerX, baseline, text)
            canvas.drawText(line, x - tickerX + w, baseline, text)
            postInvalidateDelayed(50)
        } else {
            tickerFrame = 0L
            val item = items[((System.currentTimeMillis() / 10_000) % items.size).toInt()]
            canvas.drawText(ellipsize(item.title, text, r.right - u * 0.3f - x), x, baseline, text)
        }
        canvas.restore()
    }

    /** Radio stations side by side, seven at a time; drag sideways to see the rest. */
    private fun drawRadioRow(canvas: Canvas, row: RectF, u: Float) {
        val stations = Prefs(context).orderedStations
        if (stations.isEmpty()) return
        // Small ◀ ▶ at the end of the row change station.
        val btn = row.height()
        nextRect.set(row.right - btn, row.top, row.right, row.bottom)
        prevRect.set(nextRect.left - btn - u * 0.15f, row.top, nextRect.left - u * 0.15f, row.bottom)
        drawStepButton(canvas, prevRect, -1)
        drawStepButton(canvas, nextRect, 1)
        val r = RectF(row.left, row.top, prevRect.left - u * 0.2f, row.bottom)
        rowRect.set(r)
        val gap = u * 0.2f
        val chipW = (r.width() - gap * 6) / 7
        rowMax = maxOf(0f, stations.size * (chipW + gap) - gap - r.width())
        rowScroll = rowScroll.coerceIn(0f, rowMax)
        canvas.save()
        canvas.clipRect(r)
        val current = Radio.current?.name
        stations.forEachIndexed { i, st ->
            val l = r.left + i * (chipW + gap) - rowScroll
            if (l > r.right || l + chipW < r.left) return@forEachIndexed
            val chip = RectF(l, r.top, l + chipW, r.bottom)
            chipRects += chip to st
            val playing = st.name == current
            canvas.drawRoundRect(chip, r.height() / 2, r.height() / 2, if (playing) bar else card)
            text.typeface = if (playing) bold else Typeface.DEFAULT
            text.textSize = u * 0.36f
            val name = ellipsize(st.name, text, chipW - u * 0.3f)
            canvas.drawText(name, chip.centerX() - text.measureText(name) / 2, chip.centerY() + u * 0.13f, text)
        }
        canvas.restore()
        // A thin bar shows how far along the row is scrolled.
        if (rowMax > 0) {
            val track = r.width() * r.width() / (r.width() + rowMax)
            val x = r.left + (r.width() - track) * (rowScroll / rowMax)
            canvas.drawRect(x, r.bottom + u * 0.08f, x + track, r.bottom + u * 0.14f, dim)
        }
    }

    /** The narrow layout used beside the map: everything stacked in one column. */
    private fun drawColumn(canvas: Canvas, r: RectF, lat: Double, lng: Double) {
        val u = min(r.height() / 12.6f, r.width() / 7.5f)
        val pad = u * 0.4f
        val left = r.left + pad
        val right = r.right - pad
        var y = r.top + pad
        drawClock(canvas, left, y - u * 0.5f, right - left, u * 1.8f, u)
        y += u * 3.4f
        if (on(Feature.SPEED)) {
            drawSpeed(canvas, left, y + u * 0.9f, u * 1.1f, u)
            y += u * 1.4f
        }
        if (on(Feature.PRAYER)) {
            val prayerRect = RectF(left, y, right, y + u * 2.5f)
            canvas.drawRoundRect(prayerRect, u * 0.4f, u * 0.4f, card)
            drawPrayer(canvas, prayerRect, lat, lng, u, 2)
            y = prayerRect.bottom + u * 0.3f
        }
        if (on(Feature.WEATHER)) {
            val wRect = RectF(left, y, right, y + u * 2.0f)
            canvas.drawRoundRect(wRect, u * 0.4f, u * 0.4f, card)
            drawWeather(canvas, wRect, u)
        }
        // The bottom card is picked in the phone app (Car card next to the map).
        val bottom = RectF(left, r.bottom - pad - u * 2.6f, right, r.bottom - pad)
        when (Look.splitCard(context)) {
            "Nothing" -> {}
            "Lyrics" -> drawLyricCard(canvas, bottom, u)
            "Music player" -> drawPlayer(canvas, bottom, u * 0.8f)
            "Calendar" -> drawCalendar(canvas, bottom, u * 0.75f)
            "Air quality" -> drawAir(canvas, RectF(bottom.left, bottom.top - u * 1.4f, bottom.right, bottom.bottom), u * 0.7f)
            else -> if (on(Feature.NOW_PLAYING)) drawNowPlaying(canvas, RectF(left, r.bottom - pad - u * 2.0f, right, r.bottom - pad), u)
        }
    }

    /** The line being sung, large, with the next one under it. */
    private fun drawLyricCard(c: Canvas, r: RectF, u: Float) {
        c.drawRoundRect(r, u * 0.4f, u * 0.4f, card)
        val t = track
        val x = r.left + u * 0.4f
        val w = r.width() - u * 0.8f
        if (t == null) {
            dim.textSize = u * 0.45f
            c.drawText("No song playing", x, r.centerY() + u * 0.15f, dim)
            return
        }
        accent.textSize = u * 0.34f
        c.drawText(ellipsize("${t.title} · ${t.artist}", accent, w), x, r.top + u * 0.55f, accent)
        val lines = Lyrics.get(t)
        val i = if (lines.isNullOrEmpty()) -1 else Lyrics.currentIndex(lines, t.positionMs)
        val now = when {
            lines == null -> "Finding lyrics…"
            lines.isEmpty() -> "No lyrics found"
            i < 0 -> "♪"
            else -> lines[i].text.ifBlank { "♪" }
        }
        text.typeface = bold
        text.textSize = u * 0.55f
        c.drawText(ellipsize(now, text, w), x, r.top + u * 1.35f, text)
        val next = if (lines != null && i + 1 in lines.indices) lines[i + 1].text else ""
        dim.textSize = u * 0.42f
        c.drawText(ellipsize(next, dim, w), x, r.top + u * 2.0f, dim)
    }

    /** Time, then the date and Hijri date. The time shrinks to fit [maxW] so it never runs into the cards. */
    private fun drawClock(canvas: Canvas, left: Float, top: Float, maxW: Float, size: Float, u: Float, align: Int = 0) {
        val now = Date()
        val time = when (com.alzadash.core.Look.clock24(context)) {
            1 -> DateFormat.format("HH:mm", now).toString()
            0 -> DateFormat.format("h:mm a", now).toString()
            else -> DateFormat.getTimeFormat(context).format(now)
        }
        val font = com.alzadash.core.Look.clockFont(context)
        text.typeface = com.alzadash.core.Look.typeface(font)
        text.letterSpacing = com.alzadash.core.Look.letterSpacing(font)
        text.textSize = size
        val w = text.measureText(time)
        if (w > maxW) text.textSize = size * maxW / w
        // Left, centre or right inside the widget.
        fun x(p: Paint, s: String) = when (align) {
            1 -> left + (maxW - p.measureText(s)) / 2
            2 -> left + maxW - p.measureText(s)
            else -> left
        }
        canvas.drawText(time, x(text, time), top + u * 2.0f, text)
        text.letterSpacing = 0f
        dim.textSize = u * 0.55f
        val date = ellipsize(DateFormat.format("EEEE, d MMMM yyyy", now).toString(), dim, maxW)
        canvas.drawText(date, x(dim, date), top + u * 2.9f, dim)
        val day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        if (day != hijriDay) {
            hijri = try { Hijri.today() } catch (_: Exception) { "" }
            hijriDay = day
        }
        warm.textSize = u * 0.55f
        if (on(Feature.HIJRI)) canvas.drawText(hijri, when (align) {
            1 -> left + (maxW - warm.measureText(hijri)) / 2
            2 -> left + maxW - warm.measureText(hijri)
            else -> left
        }, top + u * 3.7f, warm)
    }

    private fun drawSpeed(canvas: Canvas, left: Float, baseline: Float, size: Float, u: Float) {
        val speed = TripTracker.speedKmh()
        text.typeface = bold
        text.textSize = size
        val speedText = speed?.let { String.format(Locale.US, "%.0f", it) } ?: "--"
        canvas.drawText(speedText, left, baseline, text)
        accent.textSize = u * 0.5f
        canvas.drawText("km/h", left + text.measureText(speedText) + u * 0.25f, baseline, accent)
    }

    /**
     * What's playing: song and artist from YouTube, Spotify or any music app, with the lyric
     * line being sung underneath; or the radio station. ◀ ▶ change radio station.
     */
    private fun drawNowPlaying(canvas: Canvas, npRect: RectF, u: Float, withButtons: Boolean = true) {
        canvas.drawRoundRect(npRect, u * 0.4f, u * 0.4f, card)
        val station = Radio.current
        val t = track
        val x = npRect.left + u * 0.5f
        // ◀ ▶ live in the station row when it's shown; otherwise they sit here.
        val textRight = if (withButtons) {
            val btn = minOf(npRect.height() * 0.6f, u * 1.1f)
            val by = npRect.centerY()
            nextRect.set(npRect.right - u * 0.4f - btn, by - btn / 2, npRect.right - u * 0.4f, by + btn / 2)
            prevRect.set(nextRect.left - u * 0.3f - btn, nextRect.top, nextRect.left - u * 0.3f, nextRect.bottom)
            drawStepButton(canvas, prevRect, -1)
            drawStepButton(canvas, nextRect, 1)
            prevRect.left
        } else npRect.right
        val maxW = textRight - x - u * 0.4f
        accent.textSize = u * 0.36f
        text.typeface = bold
        text.textSize = u * 0.52f
        when {
            t != null -> {
                musicRect.set(npRect.left, npRect.top, textRight - u * 0.2f, npRect.bottom)
                canvas.drawText(ellipsize((if (t.playing) "NOW PLAYING · " else "PAUSED · ") + appName(t.pkg), accent, maxW), x, npRect.top + u * 0.55f, accent)
                canvas.drawText(ellipsize(t.title, text, maxW), x, npRect.top + u * 1.12f, text)
                dim.textSize = u * 0.4f
                val artistY = npRect.top + u * 1.6f
                canvas.drawText(ellipsize(t.artist, dim, maxW), x, artistY, dim)
                if (on(Feature.LYRICS) && npRect.height() >= u * 1.9f) {
                    val lines = Lyrics.get(t)
                    val lyric = when {
                        lines == null -> "Finding lyrics…"
                        lines.isEmpty() -> ""
                        else -> Lyrics.currentIndex(lines, t.positionMs).let { i ->
                            if (i >= 0) lines[i].text.ifBlank { "♪" } else if (lines[0].atMs < 0) "Tap for lyrics" else "♪"
                        }
                    }
                    // Lyrics go on the artist's line, after the name, so the card stays two lines tall.
                    val aw = dim.measureText(t.artist) + u * 0.4f
                    warm.textSize = u * 0.4f
                    if (lyric.isNotEmpty() && aw < maxW * 0.6f) {
                        canvas.drawText(ellipsize(lyric, warm, maxW - aw), x + aw, artistY, warm)
                    }
                }
            }
            station != null -> {
                canvas.drawText(if (Radio.playing) "RADIO · LIVE" else "RADIO · PAUSED", x, npRect.top + u * 0.55f, accent)
                canvas.drawText(ellipsize(station.name, text, maxW), x, npRect.top + u * 1.12f, text)
                // The song or show the station says is on air.
                val onAir = Radio.streamTitle
                if (onAir != null && npRect.height() >= u * 1.75f) {
                    dim.textSize = u * 0.4f
                    canvas.drawText(ellipsize("♪ $onAir", dim, maxW), x, npRect.top + u * 1.6f, dim)
                }
            }
            else -> {
                canvas.drawText("INSTANT RADIO", x, npRect.top + u * 0.55f, accent)
                text.typeface = Typeface.DEFAULT
                canvas.drawText(ellipsize("Pick a station above", text, maxW), x, npRect.top + u * 1.12f, text)
            }
        }
    }

    private fun appName(pkg: String): String = try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (_: Exception) {
        "Music"
    }

    /**
     * The full lyrics of the song playing, following along as it's sung, over the song's
     * dimmed album art, with ◀ ⏯ ▶ and the song's progress along the bottom. While the car
     * is moving only the current and next line are shown, large, so it can be read at a glance;
     * lyrics without timing (which would need reading through) wait until the car stops.
     */
    private fun drawLyricsPage(canvas: Canvas, r: RectF) {
        val t = track ?: return
        lyricCtlRects.clear()
        NowPlaying.art(context)?.let { bmp ->
            val sc = maxOf(r.width() / bmp.width, r.height() / bmp.height)
            val w = bmp.width * sc
            val h = bmp.height * sc
            artPaint.alpha = 90
            canvas.drawBitmap(bmp, null, RectF(r.centerX() - w / 2, r.centerY() - h / 2, r.centerX() + w / 2, r.centerY() + h / 2), artPaint)
            canvas.drawRect(r, shade)
        }
        val u = min(r.height() / 10f, r.width() / 12f)
        val pad = u * 0.5f
        val left = r.left + pad
        val right = r.right - pad
        // Header: song, artist, open-in-app and close buttons.
        val bh = u * 1.1f
        closeRect.set(right - bh, r.top + pad, right, r.top + pad + bh)
        canvas.drawOval(closeRect, card)
        text.typeface = bold
        text.textSize = u * 0.55f
        canvas.drawText("✕", closeRect.centerX() - text.measureText("✕") / 2, closeRect.centerY() + u * 0.2f, text)
        val headW = closeRect.left - left - u * 0.3f
        canvas.drawText(ellipsize(t.title, text, headW), left, r.top + pad + u * 0.6f, text)
        dim.textSize = u * 0.42f
        canvas.drawText(ellipsize(t.artist, dim, headW), left, r.top + pad + u * 1.15f, dim)

        // Footer: progress with times, then ◀ ⏯ ▶ in the middle.
        val footH = u * 1.6f
        val foot = RectF(left, r.bottom - pad - footH, right, r.bottom - pad)
        drawLyricControls(canvas, foot, t, u)

        val body = RectF(left, r.top + pad + bh + u * 0.4f, right, foot.top - u * 0.2f)
        val lines = Lyrics.get(t)
        // Keeps the highlighted line moving with the song between other redraws.
        if (t.playing) postInvalidateDelayed(250)
        if (lines == null || lines.isEmpty()) {
            dim.textSize = u * 0.5f
            val msg = if (lines == null) "Finding lyrics…" else "No lyrics found for this song"
            canvas.drawText(msg, body.centerX() - dim.measureText(msg) / 2, body.centerY(), dim)
            return
        }
        val synced = lines[0].atMs >= 0
        val cur = Lyrics.currentIndex(lines, t.positionMs)
        if (!TripTracker.isParked()) {
            if (synced) {
                drawGlance(canvas, body, lines, cur, u)
            } else {
                dim.textSize = u * 0.5f
                val msg = "These lyrics aren't timed, so they show when parked"
                val s = ellipsize(msg, dim, body.width())
                canvas.drawText(s, body.centerX() - dim.measureText(s) / 2, body.centerY(), dim)
            }
            return
        }
        drawAllLines(canvas, body, lines, cur, t, u)
    }

    /** Song progress, elapsed and total time, and ◀ ⏯ ▶ for the music app on the lyrics page. */
    private fun drawLyricControls(c: Canvas, foot: RectF, t: Track, u: Float) {
        val by = foot.top + u * 0.1f
        val barH = u * 0.08f
        c.drawRoundRect(RectF(foot.left, by, foot.right, by + barH), barH / 2, barH / 2, shade)
        if (t.durationMs > 0) {
            val f = (t.positionMs.toFloat() / t.durationMs).coerceIn(0f, 1f)
            c.drawRoundRect(RectF(foot.left, by, foot.left + foot.width() * f, by + barH), barH / 2, barH / 2, accent)
            dim.textSize = u * 0.34f
            val ty = by + barH + u * 0.45f
            c.drawText(clock(t.positionMs), foot.left, ty, dim)
            val end = clock(t.durationMs)
            c.drawText(end, foot.right - dim.measureText(end), ty, dim)
        }
        val b = u * 0.95f
        val cy = by + barH + (foot.bottom - by - barH) / 2 + u * 0.1f
        val play = RectF(foot.centerX() - b * 0.6f, cy - b * 0.6f, foot.centerX() + b * 0.6f, cy + b * 0.6f)
        val prev = RectF(play.left - u * 0.5f - b, cy - b / 2, play.left - u * 0.5f, cy + b / 2)
        val next = RectF(play.right + u * 0.5f, cy - b / 2, play.right + u * 0.5f + b, cy + b / 2)
        drawStepButton(c, prev, -1)
        drawStepButton(c, next, 1)
        drawPlayButton(c, play, t.playing)
        lyricCtlRects += prev to -1
        lyricCtlRects += play to 0
        lyricCtlRects += next to 1
    }

    private fun clock(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return if (s >= 3600) String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
        else String.format(Locale.US, "%d:%02d", s / 60, s % 60)
    }

    /** White round button with ⏸ while [playing], else ▶. */
    private fun drawPlayButton(c: Canvas, play: RectF, playing: Boolean) {
        c.drawOval(play, text)
        val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        if (playing) {
            val bw = play.width() * 0.1f
            c.drawRect(play.centerX() - bw * 1.6f, play.centerY() - bw * 2, play.centerX() - bw * 0.6f, play.centerY() + bw * 2, dark)
            c.drawRect(play.centerX() + bw * 0.6f, play.centerY() - bw * 2, play.centerX() + bw * 1.6f, play.centerY() + bw * 2, dark)
        } else {
            val tri = android.graphics.Path()
            val s = play.width() * 0.18f
            tri.moveTo(play.centerX() - s * 0.7f, play.centerY() - s)
            tri.lineTo(play.centerX() + s, play.centerY())
            tri.lineTo(play.centerX() - s * 0.7f, play.centerY() + s)
            tri.close()
            c.drawPath(tri, dark)
        }
    }

    private fun drawGlance(canvas: Canvas, body: RectF, lines: List<LyricLine>, cur: Int, u: Float) {
        warm.textSize = u * 0.85f
        warm.typeface = bold
        val nowText = if (cur < 0) "♪" else lines[cur].text.ifBlank { "♪" }
        val now = ellipsize(nowText, warm, body.width())
        canvas.drawText(now, body.centerX() - warm.measureText(now) / 2, body.centerY(), warm)
        warm.typeface = Typeface.DEFAULT
        lines.getOrNull(cur + 1)?.let {
            dim.textSize = u * 0.55f
            val next = ellipsize(it.text, dim, body.width())
            canvas.drawText(next, body.centerX() - dim.measureText(next) / 2, body.centerY() + u * 1.1f, dim)
        }
    }

    /**
     * Every line, long ones wrapped. Timed lyrics keep the line being sung a third of the way
     * down; untimed ones scroll along with the song's progress. A hand scroll pauses that for
     * a few seconds.
     */
    private fun drawAllLines(canvas: Canvas, body: RectF, lines: List<LyricLine>, cur: Int, t: Track, u: Float) {
        val lh = u * 0.8f
        // Each lyric line as one or more screen rows, measured at the size it is drawn.
        val rows = mutableListOf<Pair<Int, String>>()
        val firstRow = IntArray(lines.size)
        lines.forEachIndexed { i, line ->
            val p = if (i == cur) warm else text
            p.typeface = if (i == cur) bold else Typeface.DEFAULT
            p.textSize = if (i == cur) u * 0.6f else u * 0.5f
            firstRow[i] = rows.size
            wrap(line.text.ifBlank { if (line.atMs >= 0) "♪" else "" }, p, body.width()).forEach { rows += i to it }
        }
        val total = rows.size * lh
        val maxScroll = maxOf(0f, total - body.height() / 2)
        val follow = System.currentTimeMillis() - lyricsTouchedAt > 5000
        if (follow) {
            if (cur >= 0) lyricsScroll = firstRow[cur] * lh - body.height() / 3
            else if (lines[0].atMs < 0 && t.durationMs > 0) {
                lyricsScroll = (total - body.height()).coerceAtLeast(0f) * (t.positionMs.toFloat() / t.durationMs).coerceIn(0f, 1f)
            }
        }
        lyricsScroll = lyricsScroll.coerceIn(0f, maxScroll)
        canvas.save()
        canvas.clipRect(body)
        rows.forEachIndexed { k, (i, s) ->
            val y = body.top + lh + k * lh - lyricsScroll
            if (y < body.top || y > body.bottom + lh) return@forEachIndexed
            val p = if (i == cur) warm else if (cur >= 0 && i < cur) dim else text
            p.typeface = if (i == cur) bold else Typeface.DEFAULT
            p.textSize = if (i == cur) u * 0.6f else u * 0.5f
            canvas.drawText(s, body.left, y, p)
        }
        canvas.restore()
        warm.typeface = Typeface.DEFAULT
        text.typeface = Typeface.DEFAULT
    }

    /** Breaks [s] at spaces into rows no wider than [max]; a single long word is cut with "…". */
    private fun wrap(s: String, p: Paint, max: Float): List<String> {
        if (p.measureText(s) <= max) return listOf(s)
        val out = mutableListOf<String>()
        var row = ""
        for (word in s.split(' ')) {
            val tryRow = if (row.isEmpty()) word else "$row $word"
            if (p.measureText(tryRow) <= max || row.isEmpty()) row = tryRow
            else { out += ellipsize(row, p, max); row = word }
        }
        if (row.isNotEmpty()) out += ellipsize(row, p, max)
        return out
    }

    /** Compact solat card: next prayer and countdown on one line, today's times underneath in [cols] columns. */
    private fun drawPrayer(canvas: Canvas, r: RectF, lat: Double, lng: Double, u: Float, cols: Int) {
        val now = System.currentTimeMillis()
        val next = Prayer.next(lat, lng, now)
        val fmt = DateFormat.getTimeFormat(context)
        val x = r.left + u * 0.4f
        val left = (next.atMillis - now).coerceAtLeast(0) / 1000
        text.typeface = bold
        text.textSize = u * 0.5f
        val head = "${next.name} ${fmt.format(Date(next.atMillis))}"
        canvas.drawText(head, x, r.top + u * 0.75f, text)
        warm.textSize = u * 0.5f
        canvas.drawText(
            String.format(Locale.US, "−%d:%02d:%02d", left / 3600, left / 60 % 60, left % 60),
            x + text.measureText(head) + u * 0.35f, r.top + u * 0.75f, warm,
        )
        val times = Prayer.forDay(lat, lng, Calendar.getInstance())
        val colW = (r.width() - u * 0.8f) / cols
        times.forEachIndexed { i, p ->
            val paint = if (p.name == next.name) warm else dim
            paint.textSize = u * 0.28f
            canvas.drawText("${p.name} ${fmt.format(Date(p.atMillis))}", x + (i % cols) * colW, r.top + u * 1.25f + (i / cols) * u * 0.42f, paint)
        }
    }

    private fun drawWeather(canvas: Canvas, r: RectF, u: Float) {
        val w = Weather.now
        val x = r.left + u * 0.5f
        if (w == null) {
            dim.textSize = u * 0.45f
            canvas.drawText("Weather loading…", x, r.centerY() + u * 0.15f, dim)
            return
        }
        text.typeface = Typeface.DEFAULT
        text.textSize = u * 1.0f
        canvas.drawText(w.icon, x, r.top + u * 1.35f, text)
        text.typeface = bold
        text.textSize = u * 1.0f
        val tx = x + u * 1.5f
        val temp = String.format(Locale.US, "%.0f°", w.tempC)
        canvas.drawText(temp, tx, r.top + u * 1.35f, text)
        val lx = tx + text.measureText(temp) + u * 0.4f
        text.typeface = Typeface.DEFAULT
        text.textSize = u * 0.45f
        canvas.drawText(w.label, lx, r.top + u * 0.95f, text)
        dim.textSize = u * 0.38f
        canvas.drawText(String.format(Locale.US, "H %.0f°  L %.0f°", w.highC, w.lowC), lx, r.top + u * 1.5f, dim)
    }

    /**
     * The shortcut bar: the four quick buttons (mic, radio, maps, web), phone mirroring and ⚙ settings at its foot.
     */
    private fun drawDock(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, u: Float) {
        // Laid out down the bar, or across it when the bar was made wide in the layout editor.
        val across = r - l > b - t
        val thick = if (across) b - t else r - l
        fun slotFromEnd(n: Float, size: Float) =
            if (across) RectF(r - n - size, t, r - n, b) else RectF(l, b - n - size, r, b - n)
        val gear = slotFromEnd(0f, thick)
        settingsRect.set(gear)
        canvas.drawRoundRect(RectF(l, t, r, b), thick * 0.25f, thick * 0.25f, card)
        drawGear(canvas, gear)
        mirrorRect.set(slotFromEnd(thick, thick * 0.85f))
        drawIcon(canvas, com.alzadash.R.drawable.ic_mirror, mirrorRect, 0.5f)
        val quick = slotFromEnd(thick * 1.85f, thick)
        drawQuick(canvas, quick)
    }

    private fun drawIcon(canvas: Canvas, res: Int, r: RectF, frac: Float) {
        val icon = quickIcons.getOrPut("res$res") {
            try { context.getDrawable(res)?.mutate()?.apply { setTint(Color.WHITE) } } catch (_: Exception) { null }
        } ?: return
        val size = min(r.width(), r.height()) * frac * Look.buttonScale(context)
        icon.setBounds((r.centerX() - size / 2).toInt(), (r.centerY() - size / 2).toInt(),
            (r.centerX() + size / 2).toInt(), (r.centerY() + size / 2).toInt())
        icon.draw(canvas)
    }


    // ---------- Newer widgets ----------


    /** Next events from the phone's calendar: day, time and title. */
    internal fun drawCalendar(c: Canvas, r: RectF, u: Float) {
        c.drawRoundRect(r, u * 0.4f, u * 0.4f, card)
        val x = r.left + u * 0.4f
        val w = r.width() - u * 0.8f
        if (!com.alzadash.core.CalendarEvents.allowed(context)) {
            dim.textSize = u * 0.38f
            c.drawText(ellipsize("Allow Calendar in the phone app", dim, w), x, r.centerY(), dim)
            return
        }
        com.alzadash.core.CalendarEvents.refresh(context)
        val events = com.alzadash.core.CalendarEvents.events
        if (events.isNullOrEmpty()) {
            dim.textSize = u * 0.4f
            c.drawText(if (events == null) "Calendar loading…" else "Nothing coming up", x, r.centerY() + u * 0.15f, dim)
            return
        }
        var y = r.top + u * 0.3f
        var lastDay = ""
        for (e in events) {
            val day = com.alzadash.core.CalendarEvents.dayLabel(e.begin, e.allDay)
            if (day != lastDay) {
                if (y + u * 0.5f > r.bottom) break
                dim.textSize = u * 0.32f
                y += u * 0.42f
                c.drawText(day, x, y, dim)
                lastDay = day
            }
            if (y + u * 0.55f > r.bottom - u * 0.1f) break
            y += u * 0.5f
            accent.textSize = u * 0.34f
            val time = if (e.allDay) "All day" else DateFormat.getTimeFormat(context).format(Date(e.begin))
            c.drawRect(x, y - u * 0.34f, x + u * 0.06f, y + u * 0.06f, accent)
            c.drawText(time, x + u * 0.2f, y, accent)
            text.typeface = bold
            text.textSize = u * 0.36f
            val tx = x + u * 0.2f + accent.measureText("00:00 pm") + u * 0.2f
            c.drawText(ellipsize(e.title, text, r.right - u * 0.3f - tx), tx, y, text)
        }
    }

    /** US AQI with its colour band, PM2.5, UV, humidity and wind. */
    internal fun drawAir(c: Canvas, r: RectF, u: Float) {
        c.drawRoundRect(r, u * 0.4f, u * 0.4f, card)
        val cx = r.centerX()
        dim.textSize = u * 0.4f
        var y = r.top + u * 0.7f
        center(c, "Air quality", cx, y, dim)
        val aqi = com.alzadash.core.AirQuality.aqi
        if (aqi == null) {
            center(c, "Loading…", cx, r.centerY(), dim)
            return
        }
        val (label, colour) = com.alzadash.core.AirQuality.band(aqi)
        val big = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colour; typeface = bold; textSize = u * 1.3f }
        y += u * 1.35f
        center(c, aqi.toString(), cx, y, big)
        text.typeface = bold
        text.textSize = u * 0.36f
        val pw = min(text.measureText(label) + u * 0.5f, r.width() - u * 0.4f)
        val pill = RectF(cx - pw / 2, y + u * 0.2f, cx + pw / 2, y + u * 0.75f)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colour; style = Paint.Style.STROKE; strokeWidth = u * 0.05f }
        c.drawRoundRect(pill, pill.height() / 2, pill.height() / 2, stroke)
        center(c, ellipsize(label, text, pw - u * 0.2f), cx, pill.bottom - u * 0.15f, text)
        y = pill.bottom + u * 0.15f
        val w = Weather.now
        val lines = listOfNotNull(
            com.alzadash.core.AirQuality.pm25?.let { String.format(Locale.US, "PM2.5 %.0f", it) },
            w?.uv?.takeIf { !it.isNaN() }?.let { String.format(Locale.US, "UV %.0f %s", it, uvWord(it)) },
            w?.humidity?.takeIf { !it.isNaN() }?.let { String.format(Locale.US, "Humidity %.0f%%", it) },
            w?.windKmh?.takeIf { !it.isNaN() }?.let { String.format(Locale.US, "Wind %.0f km/h", it) },
        )
        text.typeface = Typeface.DEFAULT
        text.textSize = u * 0.36f
        for (line in lines) {
            y += u * 0.5f
            if (y > r.bottom - u * 0.1f) break
            center(c, ellipsize(line, text, r.width() - u * 0.3f), cx, y, text)
        }
    }

    private fun uvWord(uv: Double) = when {
        uv < 3 -> "Low"
        uv < 6 -> "Moderate"
        uv < 8 -> "High"
        else -> "Very high"
    }

    private fun center(c: Canvas, s: String, cx: Float, y: Float, p: Paint) = c.drawText(s, cx - p.measureText(s) / 2, y, p)

    /** Live rain radar around the car on a small map. */
    internal fun drawRadar(c: Canvas, r: RectF, u: Float, lat: Double, lng: Double) {
        c.drawRoundRect(r, u * 0.3f, u * 0.3f, card)
        com.alzadash.core.Radar.refresh(lat, lng)
        val img = com.alzadash.core.Radar.image
        if (img == null) {
            dim.textSize = u * 0.4f
            center(c, "Rain radar loading…", r.centerX(), r.centerY(), dim)
            return
        }
        // Crop the picture around the car to fill the widget.
        val scale = maxOf(r.width() / img.width, r.height() / img.height) * 1.4f
        val dx = r.centerX() - com.alzadash.core.Radar.dotX * scale
        val dy = r.centerY() - com.alzadash.core.Radar.dotY * scale
        c.save()
        val clip = android.graphics.Path().apply { addRoundRect(r, u * 0.3f, u * 0.3f, android.graphics.Path.Direction.CW) }
        c.clipPath(clip)
        c.drawBitmap(img, null, RectF(dx, dy, dx + img.width * scale, dy + img.height * scale), bgPaint)
        c.restore()
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ACCENT }
        c.drawCircle(r.centerX(), r.centerY(), u * 0.18f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        c.drawCircle(r.centerX(), r.centerY(), u * 0.12f, dot)
        val label = "Rain radar · " + DateFormat.getTimeFormat(context).format(Date(com.alzadash.core.Radar.takenAt))
        text.typeface = bold
        text.textSize = u * 0.3f
        val bg = RectF(r.left + u * 0.15f, r.top + u * 0.15f, r.left + u * 0.45f + text.measureText(label), r.top + u * 0.6f)
        c.drawRoundRect(bg, u * 0.1f, u * 0.1f, shade)
        c.drawText(label, bg.left + u * 0.15f, bg.bottom - u * 0.13f, text)
        val credit = "© OpenStreetMap · RainViewer"
        dim.textSize = u * 0.2f
        c.drawText(credit, r.right - u * 0.15f - dim.measureText(credit), r.bottom - u * 0.12f, dim)
    }

    /** Album art, song, progress and ◀ ⏯ ▶ for whichever music app is playing (or paused). */
    private fun drawPlayer(c: Canvas, r: RectF, u: Float) {
        c.drawRoundRect(r, u * 0.4f, u * 0.4f, card)
        val t = NowPlaying.readAny(context)
        val pad = u * 0.35f
        val artSize = min(r.height() - pad * 2, r.width() * 0.35f)
        val art = RectF(r.left + pad, r.centerY() - artSize / 2, r.left + pad + artSize, r.centerY() + artSize / 2)
        val bmp = if (t != null) NowPlaying.art(context) else null
        if (bmp != null) {
            c.save()
            c.clipPath(android.graphics.Path().apply { addRoundRect(art, u * 0.25f, u * 0.25f, android.graphics.Path.Direction.CW) })
            val sc = maxOf(art.width() / bmp.width, art.height() / bmp.height)
            val w = bmp.width * sc
            val h = bmp.height * sc
            c.drawBitmap(bmp, null, RectF(art.centerX() - w / 2, art.centerY() - h / 2, art.centerX() + w / 2, art.centerY() + h / 2), bgPaint)
            c.restore()
        } else {
            c.drawRoundRect(art, u * 0.25f, u * 0.25f, shade)
            text.typeface = Typeface.DEFAULT
            text.textSize = artSize * 0.3f
            center(c, "♪", art.centerX(), art.centerY() + artSize * 0.1f, text)
        }
        val x = art.right + pad
        val w = r.right - pad - x
        if (w < u) return
        dim.textSize = u * 0.32f
        c.drawText(ellipsize(t?.let { appName(it.pkg) } ?: "Music", dim, w), x, r.top + u * 0.75f, dim)
        text.typeface = bold
        text.textSize = u * 0.5f
        c.drawText(ellipsize(t?.title ?: "Nothing playing", text, w), x, r.top + u * 1.35f, text)
        if (t != null && t.artist.isNotEmpty()) {
            dim.textSize = u * 0.36f
            c.drawText(ellipsize(t.artist, dim, w), x, r.top + u * 1.8f, dim)
        }
        // Progress bar.
        val by = r.top + u * 2.15f
        c.drawRoundRect(RectF(x, by, x + w, by + u * 0.08f), u * 0.04f, u * 0.04f, shade)
        if (t != null && t.durationMs > 0) {
            val f = (t.positionMs.toFloat() / t.durationMs).coerceIn(0f, 1f)
            c.drawRoundRect(RectF(x, by, x + w * f, by + u * 0.08f), u * 0.04f, u * 0.04f, text)
        }
        // ◀ ⏯ ▶
        val b = min(u * 0.75f, (r.bottom - by - u * 0.3f)).coerceAtLeast(u * 0.4f) * Look.buttonScale(context)
        val cy = (by + r.bottom) / 2 + u * 0.05f
        val prev = RectF(x, cy - b / 2, x + b, cy + b / 2)
        val play = RectF(prev.right + u * 0.3f, cy - b * 0.6f, prev.right + u * 0.3f + b * 1.2f, cy + b * 0.6f)
        val next = RectF(play.right + u * 0.3f, cy - b / 2, play.right + u * 0.3f + b, cy + b / 2)
        drawStepButton(c, prev, -1)
        drawStepButton(c, next, 1)
        drawPlayButton(c, play, t?.playing == true)
        playerRects += prev to -1
        playerRects += play to 0
        playerRects += next to 1
    }

    internal fun drawWeather2(c: Canvas, r: RectF, u: Float) {
        c.drawRoundRect(r, u * 0.4f, u * 0.4f, card)
        val w = Weather.now
        val x = r.left + u * 0.4f
        if (w == null) {
            dim.textSize = u * 0.4f
            c.drawText("Weather loading…", x, r.centerY(), dim)
            return
        }
        text.typeface = Typeface.DEFAULT
        text.textSize = u * 1.1f
        val temp = String.format(Locale.US, "%.0f°", w.tempC)
        c.drawText(temp, x, r.top + u * 1.45f, text)
        text.textSize = u * 0.8f
        c.drawText(w.icon, x + text.measureText(temp) * 1.4f + u * 0.2f, r.top + u * 1.35f, text)
        val rx = r.right - u * 0.35f
        text.typeface = bold
        text.textSize = u * 0.38f
        c.drawText(ellipsize(w.label, text, r.width() * 0.45f), rx - min(text.measureText(w.label), r.width() * 0.45f), r.top + u * 0.6f, text)
        dim.textSize = u * 0.34f
        val details = listOfNotNull(
            w.feelsC.takeIf { !it.isNaN() }?.let { String.format(Locale.US, "Feels like %.0f°", it) },
            w.uv.takeIf { !it.isNaN() }?.let { String.format(Locale.US, "UV %.0f", it) },
        ).joinToString(" · ")
        c.drawText(ellipsize(details, dim, r.width() - u * 0.7f), x, r.bottom - u * 0.35f, dim)
    }

    private fun drawGear(canvas: Canvas, r: RectF) {
        dim.textSize = r.height() * 0.5f * Look.buttonScale(context)
        val g = "\u2699\uFE0E"
        canvas.drawText(g, r.centerX() - dim.measureText(g) / 2, r.centerY() + r.height() * 0.17f, dim)
    }

    private fun drawStepButton(canvas: Canvas, rect: RectF, dir: Int) {
        // Sized by the "Car button size" setting, around the same centre.
        val k = Look.buttonScale(context)
        val r = RectF(rect.centerX() - rect.width() * k / 2, rect.centerY() - rect.height() * k / 2,
            rect.centerX() + rect.width() * k / 2, rect.centerY() + rect.height() * k / 2)
        canvas.drawOval(r, shade)
        val path = android.graphics.Path()
        val w = r.width() * 0.22f
        if (dir < 0) {
            path.moveTo(r.centerX() + w * 0.6f, r.centerY() - w); path.lineTo(r.centerX() - w * 0.8f, r.centerY()); path.lineTo(r.centerX() + w * 0.6f, r.centerY() + w)
        } else {
            path.moveTo(r.centerX() - w * 0.6f, r.centerY() - w); path.lineTo(r.centerX() + w * 0.8f, r.centerY()); path.lineTo(r.centerX() - w * 0.6f, r.centerY() + w)
        }
        path.close()
        canvas.drawPath(path, text)
    }

    /** Draws the chosen picture filling the screen (cropped, not stretched), darkened so text stays readable. */
    private fun drawCover(canvas: Canvas, bmp: Bitmap) {
        val scale = maxOf(width.toFloat() / bmp.width, height.toFloat() / bmp.height)
        val w = bmp.width * scale
        val h = bmp.height * scale
        val dst = RectF((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)
        canvas.drawBitmap(bmp, null, dst, bgPaint)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), shade)
    }

    private fun duration(ms: Long): String {
        val m = ms / 60_000
        return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"
    }

    private fun ellipsize(s: String, p: Paint, max: Float): String {
        if (p.measureText(s) <= max) return s
        var end = s.length
        while (end > 0 && p.measureText(s, 0, end) + p.measureText("…") > max) end--
        return s.substring(0, end) + "…"
    }

    companion object {
        /** How far the radio row is scrolled, shared by every dashboard on the car screen. */
        var rowScroll = 0f

        /** True while the full lyrics page is showing instead of the dashboard. */
        var lyricsOpen = false
            private set
        private var lyricsScroll = 0f
        private var lyricsTouchedAt = 0L

        /** True while the full news page is showing. */
        var newsOpen = false
            private set

        fun showNews(open: Boolean) {
            newsOpen = open
            if (open) lyricsOpen = false
            live.keys.toList().forEach { it.postInvalidate() }
        }

        fun showLyrics(open: Boolean) {
            if (open) newsOpen = false
            lyricsOpen = open
            lyricsTouchedAt = 0L
            live.keys.toList().forEach { it.postInvalidate() }
        }

        /** Scrolls the lyrics page by hand; it goes back to following the song after a few seconds. */
        fun scrollLyrics(dy: Float) {
            lyricsScroll += dy
            lyricsTouchedAt = System.currentTimeMillis()
            live.keys.toList().forEach { it.postInvalidate() }
        }
        private val live = WeakHashMap<DashboardView, Unit>()

        /** Text shown in a card along the bottom (the travel dua while the welcome plays), or null. */
        @Volatile var banner: String? = null
            private set

        fun showBanner(text: String?) {
            banner = text
            live.keys.toList().forEach { it.postInvalidate() }
        }

        /** True while the car menu is open (4.17). */
        var menuOpen = false

        /** The full-screen car page showing instead of the home pages, e.g. "prayer", or null. */
        var fullPage: String? = null
            private set

        /** How far the open full page's list is scrolled, in pixels. */
        var pageScroll = 0f

        fun scrollPage(dy: Float) {
            pageScroll = maxOf(0f, pageScroll + dy)
            live.keys.toList().forEach { it.postInvalidate() }
        }

        fun openPage(kind: String?) {
            if (kind != fullPage) pageScroll = 0f
            fullPage = kind
            menuOpen = false
            live.keys.toList().forEach { it.postInvalidate() }
        }

        /** The home page showing on the car (4.15). */
        var page = 0

        /** Whether the page on the car has a radio row, which then takes sideways drags. */
        var rowOnPage = false
        private var swipeSum = 0f
        private var swipeAt = 0L
        private var turnedAt = 0L

        /** Next (+1) or previous (-1) home page, wrapping round. */
        fun turnPage(context: Context, dir: Int) {
            val n = DashLayout.pageCount(context)
            if (n <= 1) return
            page = ((page + dir) % n + n) % n
            turnedAt = System.currentTimeMillis()
            live.keys.toList().forEach { it.postInvalidate() }
        }

        /**
         * Android Auto's drag gesture. Android Auto doesn't say where the finger is, so a page
         * with a radio row scrolls the row; any other page turns when the drag is long enough.
         */
        fun scrollRow(dx: Float) {
            val ctx = live.keys.firstOrNull()?.context
            if (!rowOnPage && ctx != null && Look.swipePages(ctx) && DashLayout.pageCount(ctx) > 1) {
                val now = System.currentTimeMillis()
                if (now - swipeAt > 400) swipeSum = 0f
                swipeAt = now
                swipeSum += dx
                val w = live.keys.first().width.coerceAtLeast(1)
                // One page per drag: a new turn needs a pause of half a second after the last.
                if (now - turnedAt > 500 && kotlin.math.abs(swipeSum) > w * 0.18f) {
                    turnPage(ctx, if (swipeSum > 0) 1 else -1)
                    swipeSum = 0f
                }
                return
            }
            rowScroll = maxOf(0f, rowScroll + dx)
            live.keys.toList().forEach { it.postInvalidate() }
        }

        val BG = Color.parseColor("#0E1116")
        val CARD = Color.parseColor("#1A1F27")
        val ACCENT = Color.parseColor("#4FD1C5")
        val WARM = Color.parseColor("#F6AD55")
        val DIM = Color.parseColor("#8A94A6")
    }
}
