package com.alzadash.car

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import com.alzadash.core.CarMenu
import com.alzadash.core.Look
import kotlin.math.min

/**
 * The floating button and the car menu (4.17), drawn on top of everything on the dashboard.
 * Tapping the button opens a column of big buttons along the button's side of the screen;
 * tapping an item opens it, tapping anywhere else closes the menu.
 */
internal class MenuOverlay(private val v: DashboardView) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val label = Paint(Paint.ANTI_ALIAS_FLAG)
    private val icons = HashMap<Int, Drawable?>()
    private val fab = RectF()
    private val items = mutableListOf<Pair<RectF, CarMenu.Item>>()
    private val menuArea = RectF()
    private val ctx get() = v.context

    /** Draws the button (and the menu when open) inside [area], the part of the screen in use. */
    fun draw(c: Canvas, area: RectF) {
        fab.setEmpty()
        items.clear()
        menuArea.setEmpty()
        if (!CarMenu.fabOn(ctx) || v.preview && v.editPage == null) return
        val s = min(area.width(), area.height()) * 0.11f * Look.buttonScale(ctx)
        val m = s * 0.25f
        val corner = CarMenu.corner(ctx)
        val left = corner.endsWith("left")
        val top = corner.startsWith("Top")
        val x = if (left) area.left + m else area.right - m - s
        val y = if (top) area.top + m else area.bottom - m - s
        fab.set(x, y, x + s, y + s)
        val open = DashboardView.menuOpen
        p.color = CarMenu.fabColour(ctx)
        p.alpha = if (open) 255 else CarMenu.opacity(ctx) * 255 / 100
        c.drawRoundRect(fab, s * 0.3f, s * 0.3f, p)
        // Four small squares: "menu".
        p.color = if (Color.luminance(CarMenu.fabColour(ctx)) > 0.5f) Color.parseColor("#0E1116") else Color.WHITE
        p.alpha = if (open) 255 else (CarMenu.opacity(ctx) * 255 / 100).coerceAtLeast(120)
        val q = s * 0.14f
        for (i in 0..1) for (j in 0..1) {
            val cx = fab.centerX() + (i - 0.5f) * q * 1.6f
            val cy = fab.centerY() + (j - 0.5f) * q * 1.6f
            c.drawRoundRect(cx - q / 2, cy - q / 2, cx + q / 2, cy + q / 2, q * 0.25f, q * 0.25f, p)
        }
        if (open) drawMenu(c, area, s, left, top)
    }

    private fun drawMenu(c: Canvas, area: RectF, s: Float, left: Boolean, top: Boolean) {
        val list = CarMenu.shown(ctx)
        if (list.isEmpty()) return
        // Dim the dashboard behind the menu.
        p.color = Color.argb(150, 0, 0, 0)
        c.drawRect(area, p)
        val gap = s * 0.12f
        val usable = area.height() - gap * 2 - s * 1.3f
        val rows = maxOf(1, min(list.size, (usable / (s * 0.85f)).toInt()))
        val cols = (list.size + rows - 1) / rows
        val tileH = min(s * 1.05f, (usable - gap * (rows - 1)) / rows)
        val tileW = min(s * 3.4f, (area.width() * 0.8f - gap * (cols - 1)) / cols)
        val totalW = cols * tileW + (cols - 1) * gap
        val x0 = if (left) area.left + gap else area.right - gap - totalW
        val y0 = if (top) fab.bottom + gap else area.top + gap
        menuArea.set(x0 - gap, y0 - gap, x0 + totalW + gap, y0 + rows * tileH + (rows - 1) * gap + gap)
        p.color = Color.argb(235, 14, 17, 22)
        c.drawRoundRect(menuArea, s * 0.3f, s * 0.3f, p)
        list.forEachIndexed { i, item ->
            val col = i / rows
            val row = i % rows
            val r = RectF(x0 + col * (tileW + gap), y0 + row * (tileH + gap), x0 + col * (tileW + gap) + tileW, y0 + row * (tileH + gap) + tileH)
            val sel = item == CarMenu.selected
            p.color = CarMenu.colour(ctx, if (sel) CarMenu.Colour.SELECTED_BG else CarMenu.Colour.BG)
            c.drawRoundRect(r, tileH * 0.25f, tileH * 0.25f, p)
            val ink = CarMenu.colour(ctx, if (sel) CarMenu.Colour.SELECTED_ICON else CarMenu.Colour.ICON)
            val isz = tileH * 0.5f
            val ix = r.left + tileH * 0.3f
            icon(item.icon, ink)?.let {
                it.setBounds(ix.toInt(), (r.centerY() - isz / 2).toInt(), (ix + isz).toInt(), (r.centerY() + isz / 2).toInt())
                it.draw(c)
            }
            label.color = ink
            label.textSize = tileH * 0.32f
            label.typeface = v.bold
            val tx = ix + isz + tileH * 0.25f
            var t = item.label
            while (t.length > 1 && label.measureText(t) > r.right - tx - tileH * 0.15f) t = t.dropLast(1)
            if (t != item.label) t = t.dropLast(1) + "…"
            c.drawText(t, tx, r.centerY() + label.textSize * 0.36f, label)
            items += r to item
        }
    }

    private fun icon(res: Int, tint: Int): Drawable? {
        val d = icons.getOrPut(res) { try { ctx.getDrawable(res)?.mutate() } catch (_: Exception) { null } }
        d?.setTint(tint)
        return d
    }

    /** True when the tap was the menu's (button, item, or a tap outside an open menu). */
    fun tap(x: Float, y: Float): Boolean {
        if (fab.contains(x, y)) {
            DashboardView.menuOpen = !DashboardView.menuOpen
            v.invalidate()
            return true
        }
        if (!DashboardView.menuOpen) return false
        DashboardView.menuOpen = false
        items.firstOrNull { it.first.contains(x, y) }?.second?.let { item ->
            CarMenu.selected = item
            v.openMenuItem(item)
        }
        v.invalidate()
        return true
    }
}
