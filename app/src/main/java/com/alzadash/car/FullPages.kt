package com.alzadash.car

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.min

/**
 * Full-screen car pages opened from the car menu (4.17+): each has a title bar with ✕ and
 * fills the rest of the screen. A page draws itself into [body] and registers its tap areas.
 */
internal class FullPages(private val v: DashboardView) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val close = RectF()
    val taps = mutableListOf<Pair<RectF, () -> Unit>>()
    internal val ctx get() = v.context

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
        when (kind) {
            else -> {
                v.dim.textSize = u * 0.7f
                c.drawText("This page is coming in the next version.", body.left, body.top + u, v.dim)
            }
        }
        // Keep clocks and countdowns moving.
        v.postInvalidateDelayed(1000)
    }

    fun tap(x: Float, y: Float) {
        if (close.contains(x, y)) return DashboardView.openPage(null)
        taps.firstOrNull { it.first.contains(x, y) }?.second?.invoke()
    }

    companion object {
        /** Car-menu actions that open a page here. */
        val KINDS = setOf("prayer", "tv", "parking", "custom", "notes", "radiopage")
    }
}
