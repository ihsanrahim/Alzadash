package com.alzadash.phone

import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.alzadash.core.Parking

/**
 * Parking (4.19): where the car is, for how long, walking directions back, the price paid,
 * a reminder before the time runs out, place/level/bay, and the automatic "car parked"
 * notification when Android Auto disconnects.
 */
class ParkingActivity : AppCompatActivity() {
    private lateinit var col: LinearLayout
    private val accent = Color.parseColor("#4FD1C5")
    private val cardColor = Color.parseColor("#1A1F27")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Parking"
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(40)) }
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.parseColor("#0B0F14")); addView(col) })
    }

    override fun onResume() {
        super.onResume()
        build()
    }

    private fun build() {
        col.removeAllViews()
        val s = Parking.spot(this)
        if (s == null) {
            col.addView(TextView(this).apply { text = "No parking spot saved"; textSize = 22f; setTextColor(Color.WHITE); setPadding(dp(6), dp(8), 0, dp(8)) })
            col.addView(note("It's saved by itself when Android Auto disconnects (switch below), or save it now."))
        } else {
            col.addView(TextView(this).apply {
                text = "Parked ${Parking.parkedFor(s)}"
                textSize = 26f
                setTextColor(Color.WHITE)
                setPadding(dp(6), dp(8), 0, 0)
            })
            col.addView(note(Parking.describe(s)))
            col.addView(buttonRow(
                smallButton("Walk there in Google Maps", accent) {
                    try { startActivity(Parking.walkIntent(s)) } catch (_: Exception) { toast("No maps app found") }
                }.apply { setTextColor(Color.BLACK) },
            ))
            col.addView(buttonRow(smallButton("Remove parking spot") { Parking.clear(this); build() }))

            col.addView(heading("PARKING PRICE"))
            col.addView(field("e.g. RM 3.00 or RM 1/hour", s.price) { v -> Parking.spot(this)?.let { Parking.save(this, it.copy(price = v)) } })

            col.addView(heading("REMINDER"))
            col.addView(note("A notification about 10 minutes before the time you choose."))
            val opts = listOf("Off" to 0, "30 min" to 30, "1h" to 60, "2h" to 120, "3h" to 180)
            val active = if (s.remindAt <= 0) 0 else ((s.remindAt - s.at) / 60_000).toInt()
            col.addView(buttonRow(*opts.map { (label, min) ->
                val on = if (min == 0) s.remindAt <= 0 else kotlin.math.abs(active - min) < 3
                smallButton(label, if (on) accent else cardColor) {
                    Parking.save(this, s.copy(remindAt = if (min == 0) 0L else s.at + min * 60_000L)); build()
                }.apply { if (on) setTextColor(Color.BLACK) }
            }.toTypedArray()))
            col.addView(buttonRow(smallButton("Custom…") {
                val box = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER; hint = "Minutes from now" }
                android.app.AlertDialog.Builder(this).setTitle("Remind me in").setView(box)
                    .setPositiveButton("Set") { _, _ -> box.text.toString().toIntOrNull()?.let { Parking.remindIn(this, it); build() } }
                    .setNegativeButton("Cancel", null).show()
            }))

            col.addView(heading("BAY & LEVEL (OPTIONAL)"))
            col.addView(field("Place, e.g. 1 Powerhouse Building", s.place) { v -> Parking.spot(this)?.let { Parking.save(this, it.copy(place = v)) } })
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(field("Level", s.level) { v -> Parking.spot(this)?.let { Parking.save(this, it.copy(level = v)) } },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(field("Bay no.", s.bay) { v -> Parking.spot(this)?.let { Parking.save(this, it.copy(bay = v)) } },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            col.addView(row)
        }
        col.addView(buttonRow(smallButton("Save current location as parked") { Parking.saveHere(this); toast("Parking spot saved"); build() }))
        col.addView(Switch(this).apply {
            text = "Parked notification\nWhen Android Auto disconnects, save the spot and show where and how long."
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = Parking.autoSave(this@ParkingActivity)
            setPadding(dp(6), dp(14), dp(6), dp(14))
            setOnCheckedChangeListener { _, on -> Parking.setAutoSave(this@ParkingActivity, on) }
        })
    }

    /** A one-line text box that saves as you type. */
    private fun field(hint: String, value: String, onChange: (String) -> Unit) = EditText(this).apply {
        this.hint = hint
        setText(value)
        isSingleLine = true
        setTextColor(Color.WHITE)
        setHintTextColor(Color.GRAY)
        addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) = onChange(s.toString())
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
