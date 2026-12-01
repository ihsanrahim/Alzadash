package com.alzadash.phone

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.alzadash.core.CarMenu

/**
 * Car menu and car button (4.17): which items the car menu shows and in what order, its four
 * colours, and the floating button's corner, colour and see-through level.
 */
class CarMenuActivity : AppCompatActivity() {
    private lateinit var col: LinearLayout
    private val accent = Color.parseColor("#4FD1C5")
    private val cardColor = Color.parseColor("#1A1F27")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Car menu & button"
        col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(40))
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.parseColor("#0B0F14")); addView(col) })
        build()
    }

    private fun build() {
        col.removeAllViews()
        col.addView(heading("CAR BUTTON"))
        col.addView(note("The floating button on the car screen opens the car menu. When idle it's see-through so it doesn't cover widgets."))
        col.addView(Switch(this).apply {
            text = "Show the button on the car"
            textSize = 16f
            setTextColor(Color.WHITE)
            isChecked = CarMenu.fabOn(this@CarMenuActivity)
            setPadding(dp(6), dp(10), dp(6), dp(10))
            setOnCheckedChangeListener { _, on -> CarMenu.setFabOn(this@CarMenuActivity, on) }
        })
        val opLabel = TextView(this).apply { textSize = 16f; setTextColor(Color.WHITE); setPadding(dp(6), dp(8), 0, 0) }
        fun showOp(v: Int) { opLabel.text = "Opacity  $v%" }
        showOp(CarMenu.opacity(this))
        col.addView(opLabel)
        col.addView(SeekBar(this).apply {
            max = 9
            progress = CarMenu.opacity(this@CarMenuActivity) / 10 - 1
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) {
                    val v = (p + 1) * 10
                    showOp(v)
                    if (fromUser) CarMenu.setOpacity(this@CarMenuActivity, v)
                }
                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) {}
            })
        })
        col.addView(heading("BUTTON COLOUR"))
        col.addView(swatches(CarMenu.fabColour(this)) { CarMenu.setFabColour(this, it) })
        col.addView(heading("CORNER"))
        val cur = CarMenu.corner(this)
        CarMenu.CORNERS.chunked(2).forEach { row ->
            col.addView(buttonRow(*row.map { n ->
                smallButton(n, if (n == cur) accent else cardColor) { CarMenu.setCorner(this, n); build() }
                    .apply { if (n == cur) setTextColor(Color.BLACK) }
            }.toTypedArray()))
        }

        col.addView(heading("CAR MENU"))
        col.addView(note("Switch items on or off and move them up or down. The car shows them in this order."))
        val order = CarMenu.order(this)
        order.forEachIndexed { i, item ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(4), dp(2), dp(4), dp(2))
            }
            row.addView(Switch(this).apply {
                text = item.label
                textSize = 16f
                setTextColor(Color.WHITE)
                isChecked = CarMenu.isOn(this@CarMenuActivity, item)
                setOnCheckedChangeListener { _, on -> CarMenu.setOn(this@CarMenuActivity, item, on) }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(smallButton("↑") { CarMenu.move(this, item, -1); build() }.apply { isEnabled = i > 0 })
            row.addView(smallButton("↓") { CarMenu.move(this, item, 1); build() }.apply { isEnabled = i < order.size - 1 })
            col.addView(row)
        }

        col.addView(heading("MENU COLOURS"))
        CarMenu.Colour.values().forEach { k ->
            col.addView(note(k.label))
            col.addView(swatches(CarMenu.colour(this, k)) { CarMenu.setColour(this, k, it) })
        }
        col.addView(buttonRow(smallButton("Reset colours") {
            CarMenu.Colour.values().forEach { CarMenu.setColour(this, it, it.default) }
            build()
        }))
    }

    /** A row of colour dots; the chosen one has a ring. */
    private fun swatches(current: Int, onPick: (Int) -> Unit): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(4), dp(4), dp(4), dp(8)) }
        CarMenu.SWATCHES.forEach { colour ->
            row.addView(View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(colour)
                    setStroke(dp(if (colour == current) 3 else 1), if (colour == current) accent else Color.argb(90, 255, 255, 255))
                }
                contentDescription = String.format("#%06X", 0xFFFFFF and colour)
                setOnClickListener { onPick(colour); build() }
            }, LinearLayout.LayoutParams(dp(30), dp(30)).apply { setMargins(dp(4), 0, dp(4), 0) })
        }
        return android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) }
    }
}
