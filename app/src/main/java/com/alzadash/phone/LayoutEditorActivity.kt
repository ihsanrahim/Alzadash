package com.alzadash.phone

import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.alzadash.car.DashboardView
import com.alzadash.core.DashLayout
import com.alzadash.core.Look
import com.alzadash.core.Widget
import com.alzadash.core.WidgetStyle
import kotlin.math.abs
import kotlin.math.round

/**
 * The phone's widget editor: a live preview of the car screen (real data, real background)
 * where widgets are dragged and resized, plus size presets, move arrows, text size and
 * alignment, clock options and saved layouts. Every change shows on the car straight away.
 */
class LayoutEditorActivity : AppCompatActivity() {
    private lateinit var preview: PreviewView
    private lateinit var chips: LinearLayout
    private lateinit var panel: LinearLayout
    private lateinit var pageRow: LinearLayout
    private var selected: Widget = Widget.CLOCK
    private var tab = 0 // 0 size, 1 style, 2 content
    /** The home page being edited (4.15). */
    private var page = 0
    /** True while the "Screen" chip is picked: page, style and text settings for the whole home screen. */
    private var screen = false
    private val accentColor = Color.parseColor("#4FD1C5")
    private val cardColor = Color.parseColor("#1A1F27")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0F14"))
            setPadding(dp(10), dp(10), dp(10), 0)
        }
        // Top bar: title, saved layouts, reset.
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(TextView(this).apply { text = "Edit widgets"; textSize = 20f; setTextColor(Color.WHITE) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        lateinit var gridButton: android.widget.Button
        gridButton = smallButton(if (DashLayout.showGrid(this)) "Grid: on" else "Grid: off") {
            val on = !DashLayout.showGrid(this)
            DashLayout.setShowGrid(this, on)
            gridButton.text = if (on) "Grid: on" else "Grid: off"
            preview.reload(selected)
        }
        top.addView(gridButton)
        top.addView(smallButton("Layouts") { savedLayouts() })
        top.addView(smallButton("Reset") {
            AlertDialog.Builder(this).setMessage("Put every widget back where it started?")
                .setPositiveButton("Reset") { _, _ -> DashLayout.reset(this); refreshAll() }
                .setNegativeButton("Cancel", null).show()
        })
        root.addView(top)

        pageRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(pageRow) })

        preview = PreviewView(this) { w -> select(w) }
        root.addView(preview, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(230)))
        root.addView(note("The car screen is ${DashLayout.COLS} square tiles wide · drag a widget to move it · drag the dot to resize").apply { gravity = Gravity.CENTER })

        chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chips) })

        panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(8), 0, dp(24)) }
        root.addView(ScrollView(this).apply { addView(panel) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        refreshAll()
    }

    private fun onThisPage(w: Widget) = DashLayout.onPage(this, w, page)

    private fun refreshAll() {
        page = page.coerceIn(0, DashLayout.pageCount(this) - 1)
        if (!onThisPage(selected)) {
            val first = Widget.values().firstOrNull { onThisPage(it) }
            if (first == null) screen = true else selected = first
        }
        preview.page = page
        preview.reload(selected)
        buildPages()
        buildChips()
        buildPanel()
    }

    private fun select(w: Widget) {
        selected = w
        screen = false
        preview.reload(w)
        buildChips()
        buildPanel()
    }

    private fun chipParams() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        .apply { setMargins(dp(4), dp(4), dp(4), dp(4)) }

    /** Page 1, Page 2 … + Add page, Delete page. */
    private fun buildPages() {
        pageRow.removeAllViews()
        val n = DashLayout.pageCount(this)
        for (i in 0 until n) {
            pageRow.addView(smallButton("Page ${i + 1}", if (i == page) accentColor else cardColor) {
                page = i
                refreshAll()
            }.apply { if (i == page) setTextColor(Color.BLACK) }, chipParams())
        }
        if (n < DashLayout.MAX_PAGES) pageRow.addView(smallButton("+ Add page", Color.parseColor("#2D3748")) {
            val p = DashLayout.addPage(this)
            if (p >= 0) { page = p; screen = true; refreshAll(); toast("Page ${p + 1} added. Add widgets to it with + Add widget.") }
        }, chipParams())
        if (n > 1) pageRow.addView(smallButton("Delete page", Color.parseColor("#2D3748")) {
            AlertDialog.Builder(this).setMessage("Delete page ${page + 1}? Its widgets come off the car screen; add them back any time.")
                .setPositiveButton("Delete") { _, _ -> DashLayout.deletePage(this, page); page = maxOf(0, page - 1); refreshAll() }
                .setNegativeButton("Cancel", null).show()
        }, chipParams())
    }

    private fun buildChips() {
        chips.removeAllViews()
        chips.addView(smallButton("Screen", if (screen) accentColor else cardColor) {
            screen = true; buildChips(); buildPanel()
        }.apply { if (screen) setTextColor(Color.BLACK) }, chipParams())
        for (w in Widget.values().filter { onThisPage(it) }) {
            val on = !screen && w == selected
            chips.addView(smallButton(w.label, if (on) accentColor else cardColor) { select(w) }.apply {
                if (on) setTextColor(Color.BLACK)
            }, chipParams())
        }
        chips.addView(smallButton("+ Add widget", Color.parseColor("#2D3748")) { addWidget() }, chipParams())
    }

    /** Widgets not on the car, plus ones on other pages, which move to this page. */
    private fun addWidget() {
        val choices = Widget.values().filter { !onThisPage(it) }
        if (choices.isEmpty()) { toast("Every widget is already on this page"); return }
        val labels = choices.map { w ->
            if (DashLayout.shown(this, w)) "${w.label}  (move from page ${DashLayout.pageOf(this, w) + 1})" else w.label
        }
        AlertDialog.Builder(this).setTitle("Add to page ${page + 1}")
            .setItems(labels.toTypedArray()) { _, i ->
                val w = choices[i]
                DashLayout.setHidden(this, w, false)
                DashLayout.setPage(this, w, page)
                if (w == Widget.CALENDAR && !com.alzadash.core.CalendarEvents.allowed(this)) {
                    requestPermissions(arrayOf(android.Manifest.permission.READ_CALENDAR), 7)
                }
                selected = w
                screen = false
                refreshAll()
            }.show()
    }

    /** Settings for the whole home screen: page changing, button and text size, card style, background. */
    private fun screenPanel() {
        panel.addView(TextView(this).apply { text = "Screen"; textSize = 22f; setTextColor(Color.WHITE); setPadding(dp(6), 0, 0, 0) })
        panel.addView(heading("CHANGE PAGE BY"))
        val cur = Look.pageChange(this)
        panel.addView(buttonRow(*Look.PAGE_CHANGE.map { n ->
            smallButton(n, if (n == cur) accentColor else cardColor) { Look.setPageChange(this, n); preview.reload(selected); buildPanel() }
                .apply { if (n == cur) setTextColor(Color.BLACK) }
        }.toTypedArray()))
        panel.addView(note("Swipe: drag sideways on the car screen (a page with the radio row scrolls the row instead). Buttons: ◀ ▶ at the sides."))
        panel.addView(slider("Button size", Look.buttonScale(this), 0.7f, 1.5f) { Look.setButtonScale(this, it); preview.reload(selected) })
        panel.addView(slider("Home text size", Look.homeTextScale(this), 0.7f, 1.6f) { Look.setHomeTextScale(this, it); preview.reload(selected) })
        panel.addView(note("Scales the text of every widget. Each widget also has its own text size under Style."))
        panel.addView(heading("WIDGET STYLE"))
        val style = Look.cardStyle(this)
        Look.CARD_STYLES.chunked(4).forEach { row ->
            panel.addView(buttonRow(*row.map { n ->
                smallButton(n, if (n == style) accentColor else cardColor) { Look.setCardStyle(this, n); preview.reload(selected); buildPanel() }
                    .apply { if (n == style) setTextColor(Color.BLACK) }
            }.toTypedArray()))
        }
        panel.addView(note("Auto shows light cards from 7 am to 7 pm and dark cards at night."))
        panel.addView(heading("BACKGROUND"))
        val bd = Look.backdrop(this)
        panel.addView(buttonRow(*Look.BACKDROPS.map { n ->
            smallButton(n, if (n == bd) accentColor else cardColor) { Look.setBackdrop(this, n); preview.reload(selected); buildPanel() }
                .apply { if (n == bd) setTextColor(Color.BLACK) }
        }.toTypedArray()))
        panel.addView(note("Album art: a soft, blurred cover of the song or station that's playing (needs Song access). Picture: the photo chosen in the phone app."))
    }

    /** A labelled slider from [min] to [max] in steps of 0.1, shown as a percentage. */
    private fun slider(label: String, value: Float, min: Float, max: Float, onChange: (Float) -> Unit): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val t = TextView(this).apply { textSize = 16f; setTextColor(Color.WHITE); setPadding(dp(6), dp(12), 0, 0) }
        fun show(v: Float) { t.text = "$label  ${Math.round(v * 100)}%" }
        show(value)
        box.addView(t)
        box.addView(SeekBar(this).apply {
            this.max = Math.round((max - min) * 10)
            progress = Math.round((value - min) * 10).coerceIn(0, this.max)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) {
                    val v = min + p / 10f
                    show(v)
                    if (fromUser) onChange(v)
                }
                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) {}
            })
        })
        return box
    }

    private fun buildPanel() {
        panel.removeAllViews()
        if (screen) return screenPanel()
        val w = selected
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(TextView(this).apply { text = w.label; textSize = 22f; setTextColor(Color.WHITE); setPadding(dp(6), 0, 0, 0) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(smallButton("Remove") {
            DashLayout.setHidden(this, w, true)
            toast("${w.label} removed. Add it back with + Add widget.")
            refreshAll()
        })
        panel.addView(head)
        val tabs = listOf("Size", "Style", "Content")
        panel.addView(buttonRow(*tabs.mapIndexed { i, t ->
            smallButton(t, if (i == tab) accentColor else cardColor) { tab = i; buildPanel() }.apply { if (i == tab) setTextColor(Color.BLACK) }
        }.toTypedArray()))
        when (tab) {
            0 -> sizeTab(w)
            1 -> styleTab(w)
            else -> contentTab(w)
        }
    }

    /** Size presets on a 12 × 6 grid of the car screen, and move arrows. */
    private fun sizeTab(w: Widget) {
        val presets = listOf("Small" to (2 to 2), "Square" to (3 to 3), "Wide" to (6 to 2),
            "Tall" to (3 to 6), "Large" to (6 to 4), "Full width" to (12 to 2))
        presets.chunked(3).forEach { row ->
            panel.addView(buttonRow(*row.map { (name, size) ->
                smallButton("$name\n${size.first} × ${size.second}") { resize(w, size.first / 12f, size.second / 6f) }.apply { minHeight = dp(64) }
            }.toTypedArray()))
        }
        panel.addView(heading("MOVE"))
        panel.addView(buttonRow(
            smallButton("←") { move(w, -1f / DashLayout.COLS, 0f) },
            smallButton("↑") { move(w, 0f, -1f / DashLayout.rows(this)) },
            smallButton("↓") { move(w, 0f, 1f / DashLayout.rows(this)) },
            smallButton("→") { move(w, 1f / DashLayout.COLS, 0f) },
        ))
        val n = DashLayout.pageCount(this)
        if (n > 1) {
            panel.addView(heading("MOVE TO PAGE"))
            panel.addView(buttonRow(*(0 until n).map { p ->
                smallButton("${p + 1}", if (p == page) accentColor else cardColor) {
                    if (p != page) { DashLayout.setPage(this, w, p); toast("${w.label} moved to page ${p + 1}"); refreshAll() }
                }.apply { if (p == page) setTextColor(Color.BLACK) }
            }.toTypedArray()))
        }
    }

    private fun current() = DashLayout.get(this).mapValues { RectF(it.value) }.toMutableMap()

    private fun resize(w: Widget, fw: Float, fh: Float) {
        val l = current()
        val r = l.getValue(w)
        val left = r.left.coerceAtMost(1f - fw).coerceAtLeast(0f)
        val top = r.top.coerceAtMost(1f - fh).coerceAtLeast(0f)
        l[w] = RectF(left, top, left + fw, top + fh)
        DashLayout.save(this, l)
        preview.reload(w)
    }

    private fun move(w: Widget, dx: Float, dy: Float) {
        val l = current()
        val r = l.getValue(w)
        val nl = (r.left + dx).coerceIn(0f, 1f - r.width())
        val nt = (r.top + dy).coerceIn(0f, 1f - r.height())
        r.offsetTo(nl, nt)
        DashLayout.save(this, l)
        preview.reload(w)
    }

    /** Text size and alignment. */
    private fun styleTab(w: Widget) {
        val st = DashLayout.style(this, w)
        val label = TextView(this).apply { textSize = 16f; setTextColor(Color.WHITE); setPadding(dp(6), dp(12), 0, 0) }
        fun show(v: Float) { label.text = "Text size  ${(v * 100).toInt()}%" }
        show(st.scale)
        panel.addView(label)
        panel.addView(SeekBar(this).apply {
            max = 15 // 50% to 200% in steps of 10
            progress = ((st.scale - 0.5f) * 10).toInt().coerceIn(0, 15)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) {
                    val v = 0.5f + p / 10f
                    show(v)
                    if (fromUser) {
                        DashLayout.setStyle(this@LayoutEditorActivity, w, DashLayout.style(this@LayoutEditorActivity, w).copy(scale = v))
                        preview.reload(w)
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) {}
            })
        })
        if (w == Widget.CLOCK || w == Widget.SPEED) {
            panel.addView(heading("TEXT ALIGNMENT"))
            val names = listOf("Left", "Centre", "Right")
            panel.addView(buttonRow(*names.mapIndexed { i, n ->
                smallButton(n, if (st.align == i) accentColor else cardColor) {
                    DashLayout.setStyle(this, w, DashLayout.style(this, w).copy(align = i))
                    preview.reload(w)
                    buildPanel()
                }.apply { if (st.align == i) setTextColor(Color.BLACK) }
            }.toTypedArray()))
        }
    }

    /** What the widget shows. */
    private fun contentTab(w: Widget) {
        when (w) {
            Widget.CLOCK -> {
                val sw = Switch(this).apply {
                    text = "24-hour clock"
                    textSize = 16f
                    setTextColor(Color.WHITE)
                    isChecked = Look.clock24(this@LayoutEditorActivity) == 1
                    setPadding(dp(6), dp(12), dp(6), dp(12))
                    setOnCheckedChangeListener { _, on -> Look.setClock24(this@LayoutEditorActivity, if (on) 1 else 0); preview.reload(w) }
                }
                panel.addView(sw)
                panel.addView(heading("CLOCK FONT"))
                val cur = Look.clockFont(this)
                Look.CLOCK_FONTS.chunked(3).forEach { row ->
                    panel.addView(buttonRow(*row.map { f ->
                        smallButton("12:30\n$f", if (f == cur) accentColor else cardColor) {
                            Look.setClockFont(this, f)
                            preview.reload(w)
                            buildPanel()
                        }.apply {
                            typeface = Look.typeface(f)
                            letterSpacing = Look.letterSpacing(f)
                            minHeight = dp(64)
                            if (f == cur) setTextColor(Color.BLACK)
                        }
                    }.toTypedArray()))
                }
            }
            Widget.CALENDAR -> {
                panel.addView(note("Shows your next events from the phone's calendars."))
                if (!com.alzadash.core.CalendarEvents.allowed(this)) panel.addView(buttonRow(smallButton("Allow calendar", accentColor) {
                    requestPermissions(arrayOf(android.Manifest.permission.READ_CALENDAR), 7)
                }))
            }
            Widget.RADAR -> panel.addView(note("Rain radar from RainViewer on an OpenStreetMap map, around where the car is. Updates every 10 minutes."))
            Widget.AIR -> panel.addView(note("US air-quality index and PM2.5 from Open-Meteo, plus UV, humidity and wind."))
            Widget.PLAYER -> panel.addView(note("Album art and controls for Spotify, YouTube Music or any music app. Needs Song access (phone app > Setup)."))
            Widget.FORECAST -> panel.addView(note("The next hours: temperature, sky and chance of rain, from Open-Meteo. Wider = more hours."))
            Widget.ALERTS -> panel.addView(note("MET Malaysia weather warnings (data.gov.my) and magnitude 4.5+ earthquakes within 1,500 km in the last week (USGS). Checked every 15 minutes."))
            Widget.QIBLA -> panel.addView(note("Direction of the Kaaba from where the car is. Parked, north is up; driving, the dial turns so up is where the car points. A rough guide only, not for setting a prayer mat."))
            Widget.FUEL -> panel.addView(note("This week's RON95, RON97 and diesel pump prices and the change from last week, from data.gov.my. Prices change on Wednesdays."))
            Widget.FX -> panel.addView(note("Ringgit for one unit of each currency, from Bank Negara Malaysia's noon rates: USD, SGD, EUR, GBP, SAR, JPY."))
            Widget.HIJRI_DATE -> panel.addView(note("Today's Hijri date (Umm al-Qura). Malaysia's official date can differ by a day."))
            Widget.NAV -> panel.addView(note("A big button that opens the route choices: Google Maps, Waze, or drive home."))
            Widget.YOUTUBE -> panel.addView(note("Opens YouTube in the car browser. As with all video, the picture shows only while the car is stopped; sound carries on."))
            Widget.GAUGE -> panel.addView(note("Speed as a dial, from the car when it shares its speed, otherwise GPS. Amber above 90, red above 110 km/h."))
            Widget.MINI_RADIO -> panel.addView(note("The station playing, with ▶/⏸ and next. Stations come from Radio stations in the phone app."))
            else -> panel.addView(note("Nothing else to set for this widget. Use Size and Style."))
        }
    }

    private fun savedLayouts() {
        val names = DashLayout.savedNames(this)
        val items = (listOf("Save current layout…") + names.map { "Use \"$it\"" }).toTypedArray()
        AlertDialog.Builder(this).setTitle("Layouts").setItems(items) { _, i ->
            if (i == 0) {
                val box = EditText(this).apply { hint = "Name, e.g. Day or Night" }
                AlertDialog.Builder(this).setTitle("Save layout").setView(box)
                    .setPositiveButton("Save") { _, _ ->
                        val n = box.text.toString().trim()
                        if (n.isNotEmpty()) { DashLayout.saveAs(this, n); toast("Saved \"$n\"") }
                    }.setNegativeButton("Cancel", null).show()
            } else {
                val n = names[i - 1]
                AlertDialog.Builder(this).setTitle(n)
                    .setPositiveButton("Use") { _, _ -> DashLayout.load(this, n); refreshAll() }
                    .setNeutralButton("Delete") { _, _ -> DashLayout.deleteSaved(this, n) }
                    .setNegativeButton("Cancel", null).show()
            }
        }.show()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        buildPanel()
    }

    /**
     * The car screen drawn by the real dashboard code, scaled down, with the picked widget
     * outlined. Drag to move, drag the corner dot to resize.
     */
    private class PreviewView(context: Context, val onPick: (Widget) -> Unit) : View(context) {
        private val dash = DashboardView(context).apply { preview = true }
        private val area = RectF()
        private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#4FD1C5"); style = Paint.Style.STROKE; strokeWidth = 5f }
        private val faint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 255, 255, 255); style = Paint.Style.STROKE; strokeWidth = 2f }
        private val handle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#4FD1C5") }
        private val tile = Paint().apply { color = Color.argb(40, 255, 255, 255); style = Paint.Style.STROKE; strokeWidth = 1f }
        private var layout = mutableMapOf<Widget, RectF>()
        private var picked: Widget = Widget.CLOCK
        private var resizing = false
        private var moved = false
        private var startX = 0f
        private var startY = 0f
        private var startRect = RectF()
        private var dashW = 0
        private var dashH = 0
        private val tick = object : Runnable {
            override fun run() { invalidate(); postDelayed(this, 1000) }
        }

        /** The home page shown and edited. */
        var page = 0
            set(value) { field = value; dash.editPage = value }

        init { dash.editPage = 0 }

        fun reload(w: Widget) {
            picked = w
            layout = DashLayout.get(context).mapValues { RectF(it.value) }.toMutableMap()
            invalidate()
        }

        override fun onAttachedToWindow() { super.onAttachedToWindow(); post(tick) }
        override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }

        private fun shown(w: Widget) = DashLayout.onPage(context, w, page)

        override fun onDraw(canvas: Canvas) {
            val aspect = DashLayout.carAspect(context)
            val w = minOf(width.toFloat(), height * aspect)
            val h = w / aspect
            area.set((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)
            // Lay the dashboard out at a car-like size, then draw it scaled into the preview.
            val cw = 1280
            val ch = (cw / aspect).toInt()
            if (cw != dashW || ch != dashH) {
                dashW = cw; dashH = ch
                dash.measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(ch, MeasureSpec.EXACTLY))
                dash.layout(0, 0, cw, ch)
            }
            canvas.save()
            canvas.clipRect(area)
            canvas.translate(area.left, area.top)
            canvas.scale(area.width() / cw, area.height() / ch)
            dash.draw(canvas)
            canvas.restore()
            // The square tiles every widget snaps to.
            DashLayout.tiles(area).forEach { canvas.drawRect(it, tile) }
            for (wd in Widget.values()) {
                if (!shown(wd)) continue
                val r = DashLayout.place(layout.getValue(wd), area)
                canvas.drawRoundRect(r, 8f, 8f, if (wd == picked) outline else faint)
            }
            if (shown(picked)) {
                val r = DashLayout.place(layout.getValue(picked), area)
                canvas.drawCircle(r.right, r.bottom, area.width() / 40, handle)
            }
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            val fx = (e.x - area.left) / area.width()
            val fy = (e.y - area.top) / area.height()
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val r = layout.getValue(picked)
                    resizing = shown(picked) && abs(fx - r.right) < 0.06f && abs(fy - r.bottom) < 0.06f * area.width() / area.height()
                    if (!resizing) {
                        Widget.values().filter { shown(it) && layout.getValue(it).contains(fx, fy) }
                            .minByOrNull { layout.getValue(it).width() * layout.getValue(it).height() }
                            ?.let { if (it != picked) onPick(it) }
                    }
                    moved = false
                    startX = fx
                    startY = fy
                    startRect = RectF(layout.getValue(picked))
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                MotionEvent.ACTION_MOVE -> {
                    val cols = DashLayout.COLS
                    val rows = DashLayout.rows(context)
                    val dx = fx - startX
                    val dy = fy - startY
                    if (abs(dx) + abs(dy) < 0.01f && !moved) return true
                    if (!startRect.contains(startX, startY) && !resizing) return true
                    moved = true
                    val r = RectF(startRect)
                    if (resizing) {
                        r.right = snap(startRect.right + dx, cols).coerceIn(r.left + 1f / cols, 1f)
                        r.bottom = snap(startRect.bottom + dy, rows).coerceIn(r.top + 1f / rows, 1f)
                    } else {
                        r.offsetTo(snap(startRect.left + dx, cols).coerceIn(0f, 1f - r.width()),
                            snap(startRect.top + dy, rows).coerceIn(0f, 1f - r.height()))
                    }
                    layout[picked] = r
                    DashLayout.save(context, layout)
                    invalidate()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> invalidate()
            }
            return true
        }

        private fun snap(v: Float, steps: Int) = round(v * steps) / steps
    }
}
