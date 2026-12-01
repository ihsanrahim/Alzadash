package com.alzadash.phone

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import com.alzadash.car.DashboardView
import com.alzadash.core.DashLayout

/**
 * The phone dashboard's live car screen (4.20): the real dashboard code drawing the page the
 * car is on, with your data, scaled to fit, refreshed every second. Tap opens Edit widgets.
 */
class CarPreviewView(context: Context) : View(context) {
    private val dash = DashboardView(context).apply { preview = true; editPage = DashboardView.page }
    private val area = RectF()
    private val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(90, 255, 255, 255); style = Paint.Style.STROKE; strokeWidth = 3f }
    private var lw = 0
    private var lh = 0
    private val tick = object : Runnable { override fun run() { invalidate(); postDelayed(this, 1000) } }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); post(tick) }
    override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }

    override fun onDraw(canvas: Canvas) {
        val aspect = DashLayout.carAspect(context)
        val w = minOf(width.toFloat(), height * aspect)
        val h = w / aspect
        area.set((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)
        val cw = 1280
        val ch = (cw / aspect).toInt()
        if (cw != lw || ch != lh) {
            lw = cw; lh = ch
            dash.measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(ch, MeasureSpec.EXACTLY))
            dash.layout(0, 0, cw, ch)
        }
        dash.editPage = DashboardView.page.coerceIn(0, DashLayout.pageCount(context) - 1)
        canvas.save()
        canvas.clipRect(area)
        canvas.translate(area.left, area.top)
        canvas.scale(area.width() / cw, area.height() / ch)
        dash.draw(canvas)
        canvas.restore()
        canvas.drawRoundRect(area, 12f, 12f, frame)
    }
}
