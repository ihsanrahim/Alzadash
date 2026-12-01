package com.alzadash.phone

import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.Gravity
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.alzadash.core.Notes

/** Notes & tasks (4.19): written here, read and ticked on the car screen (car menu → Notes & tasks). */
class NotesActivity : AppCompatActivity() {
    private lateinit var col: LinearLayout
    private lateinit var list: LinearLayout
    private val accent = Color.parseColor("#4FD1C5")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Notes & tasks"
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(40)) }
        val box = EditText(this).apply {
            hint = "New note or task"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
        }
        col.addView(box)
        col.addView(buttonRow(
            smallButton("+ Task", accent) { Notes.add(this, box.text.toString(), task = true); box.setText(""); fill() }.apply { setTextColor(Color.BLACK) },
            smallButton("+ Note") { Notes.add(this, box.text.toString(), task = false); box.setText(""); fill() },
            smallButton("Clear ticked") { Notes.clearDone(this); fill() },
        ))
        col.addView(note("Tasks have a tick box on the car screen; notes are just shown. Long-press one here to delete it."))
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(list)
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.parseColor("#0B0F14")); addView(col) })
    }

    override fun onResume() {
        super.onResume()
        fill()
    }

    private fun fill() {
        list.removeAllViews()
        for (n in Notes.sorted(this)) {
            val v = if (n.task) CheckBox(this).apply {
                isChecked = n.done
                setOnCheckedChangeListener { _, _ -> Notes.toggle(this@NotesActivity, n.id); fill() }
            } else TextView(this).apply { text = "• " }
            if (v is TextView) {
                v.text = (if (n.task) "" else "• ") + n.text
                v.textSize = 17f
                v.setTextColor(if (n.done) Color.GRAY else Color.WHITE)
                v.paintFlags = if (n.done) v.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG else v.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                v.gravity = Gravity.CENTER_VERTICAL
                v.setPadding(dp(6), dp(10), dp(6), dp(10))
                v.setOnLongClickListener {
                    android.app.AlertDialog.Builder(this).setMessage("Delete \"${n.text}\"?")
                        .setPositiveButton("Delete") { _, _ -> Notes.remove(this, n.id); fill() }
                        .setNegativeButton("Cancel", null).show()
                    true
                }
            }
            list.addView(v)
        }
    }
}
