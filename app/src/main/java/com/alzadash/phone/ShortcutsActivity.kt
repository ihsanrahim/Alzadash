package com.alzadash.phone

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.alzadash.core.Bookmark
import com.alzadash.core.Browser

/**
 * Shortcuts (4.19): the sites shown in the car's Shortcuts widget (the same list as the car
 * browser's ★ bookmarks). Tapping one on the car opens it full screen in the car browser.
 */
class ShortcutsActivity : AppCompatActivity() {
    private lateinit var list: LinearLayout
    private val accent = Color.parseColor("#4FD1C5")

    /** One-tap additions for the big streaming sites (full screen on the car, picture only when parked). */
    private val presets = listOf(
        Bookmark("Netflix", "https://www.netflix.com/"),
        Bookmark("Disney+", "https://www.disneyplus.com/"),
        Bookmark("Prime Video", "https://www.primevideo.com/"),
        Bookmark("RTM Klik", "https://rtmklik.rtm.gov.my/"),
        Bookmark("YouTube", "https://m.youtube.com/"),
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Shortcuts"
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(40)) }
        col.addView(note("Shown in the car's Shortcuts widget (Edit widgets → + Add widget → Shortcuts). Tap one there to open it full screen on the car. Video plays only when parked."))
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(list)
        val name = EditText(this).apply { hint = "Name"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY); isSingleLine = true }
        val link = EditText(this).apply { hint = "Web address"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY); isSingleLine = true }
        col.addView(heading("ADD A SHORTCUT"))
        col.addView(name)
        col.addView(link)
        col.addView(buttonRow(smallButton("+ Add shortcut", accent) {
            val u = link.text.toString().trim()
            if (u.isNotEmpty()) {
                val url = Browser.toUrl(u)
                Browser.addBookmark(this, Bookmark(name.text.toString().trim().ifBlank { url.removePrefix("https://").removePrefix("www.").take(30) }, url))
                name.setText(""); link.setText("")
                fill()
            }
        }.apply { setTextColor(Color.BLACK) }))
        col.addView(heading("QUICK ADD"))
        presets.chunked(2).forEach { row ->
            col.addView(buttonRow(*row.map { b ->
                smallButton("+ ${b.title}") { if (Browser.bookmarks(this).none { it.url == b.url }) Browser.addBookmark(this, b); fill() }
            }.toTypedArray()))
        }
        col.addView(note("Netflix often refuses to play inside an app's browser; the others usually work."))
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.parseColor("#0B0F14")); addView(col) })
        fill()
    }

    private fun fill() {
        list.removeAllViews()
        val all = Browser.bookmarks(this)
        if (all.isEmpty()) list.addView(note("No shortcuts yet."))
        all.forEachIndexed { i, b ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(4), 0, dp(4)) }
            row.addView(TextView(this).apply {
                text = "${b.title}\n${b.url}"
                textSize = 15f
                setTextColor(Color.WHITE)
                setPadding(dp(6), 0, 0, 0)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(smallButton("↑") { move(i, -1) }.apply { isEnabled = i > 0 })
            row.addView(smallButton("✕") { Browser.removeBookmark(this, b.url); fill() })
            list.addView(row)
        }
    }

    private fun move(i: Int, by: Int) {
        val l = Browser.bookmarks(this).toMutableList()
        val j = (i + by).coerceIn(0, l.size - 1)
        if (i == j) return
        val b = l.removeAt(i)
        l.add(j, b)
        Browser.saveBookmarks(this, l)
        fill()
    }
}
