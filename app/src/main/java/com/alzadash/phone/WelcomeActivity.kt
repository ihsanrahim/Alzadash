package com.alzadash.phone

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.alzadash.core.Chime
import com.alzadash.core.Look
import com.alzadash.core.Welcome

/**
 * Welcome sound (4.20): Off, a chime, or your own sound file; the travel dua after it; a
 * spoken greeting; and the volume. Plays through the car speakers when Android Auto connects,
 * pausing music and resuming it afterwards.
 */
class WelcomeActivity : AppCompatActivity() {
    private lateinit var col: LinearLayout
    private val accent = Color.parseColor("#4FD1C5")
    private val cardColor = Color.parseColor("#1A1F27")
    private var picking = "sound"

    private val pickAudio = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            if (picking == "dua") Welcome.setDuaAudio(this, uri.toString()) else { Welcome.setCustomSound(this, uri.toString()); Welcome.setMode(this, "Custom") }
            build()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Welcome sound"
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(40)) }
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.parseColor("#0B0F14")); addView(col) })
        build()
    }

    private fun fileName(uri: String): String = if (uri.isBlank()) "none" else
        Uri.parse(uri).lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "chosen file"

    private fun build() {
        col.removeAllViews()
        col.addView(note("Plays through the car speakers when Android Auto connects. Your music pauses, then carries on after."))
        val mode = Welcome.mode(this)
        col.addView(buttonRow(*Welcome.MODES.map { m ->
            smallButton(m, if (m == mode) accent else cardColor) {
                if (m == "Custom" && Welcome.customSound(this).isBlank()) { picking = "sound"; pickAudio.launch(arrayOf("audio/*")) }
                else { Welcome.setMode(this, m); build() }
            }.apply { if (m == mode) setTextColor(Color.BLACK) }
        }.toTypedArray()))
        if (mode == "Chime") {
            col.addView(heading("CHIME"))
            col.addView(buttonRow(*Look.TONES.map { t ->
                smallButton(t, if (t == Look.tone(this)) accent else cardColor) {
                    Look.setTone(this, t); Chime.play(t, Welcome.volume(this) / 100f); build()
                }.apply { if (t == Look.tone(this@WelcomeActivity)) setTextColor(Color.BLACK) }
            }.toTypedArray()))
        }
        if (mode == "Custom") {
            col.addView(heading("YOUR SOUND"))
            col.addView(note(fileName(Welcome.customSound(this))))
            col.addView(buttonRow(smallButton("Choose another file") { picking = "sound"; pickAudio.launch(arrayOf("audio/*")) }))
        }

        col.addView(heading("TRAVEL DUA"))
        col.addView(Switch(this).apply {
            text = "After the sound, show the dua for setting off (Az-Zukhruf 43:13–14) on the car screen"
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = Welcome.travelDua(this@WelcomeActivity)
            setPadding(dp(6), dp(8), dp(6), dp(8))
            setOnCheckedChangeListener { _, on -> Welcome.setTravelDua(this@WelcomeActivity, on); build() }
        })
        if (Welcome.travelDua(this)) {
            col.addView(TextView(this).apply {
                text = Welcome.DUA_AR
                textSize = 22f
                setTextColor(Color.WHITE)
                textDirection = android.view.View.TEXT_DIRECTION_RTL
                setPadding(dp(6), dp(6), dp(6), dp(4))
            })
            col.addView(note(Welcome.DUA_LATIN + "\n" + Welcome.DUA_EN))
            col.addView(note("Recitation: ${fileName(Welcome.duaAudio(this))}. To hear it, choose a recitation audio file you have the right to use. Without one, the dua is only shown."))
            col.addView(buttonRow(
                smallButton("Choose recitation") { picking = "dua"; pickAudio.launch(arrayOf("audio/*")) },
                smallButton("No audio") { Welcome.setDuaAudio(this, ""); build() },
            ))
        }

        col.addView(heading("VOICE GREETING"))
        col.addView(Switch(this).apply {
            text = "Say a greeting and the next prayer time after the sound"
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = Welcome.voiceGreeting(this@WelcomeActivity)
            setPadding(dp(6), dp(8), dp(6), dp(8))
            setOnCheckedChangeListener { _, on -> Welcome.setVoiceGreeting(this@WelcomeActivity, on); build() }
        })
        col.addView(EditText(this).apply {
            hint = "Your name (optional)"
            setText(Welcome.name(this@WelcomeActivity))
            isSingleLine = true
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            addTextChangedListener(object : android.text.TextWatcher {
                override fun afterTextChanged(s: android.text.Editable?) = Welcome.setName(this@WelcomeActivity, s.toString())
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            })
        })
        if (Welcome.voiceGreeting(this)) col.addView(note("e.g. \"" + Welcome.greeting(this) + "\""))

        col.addView(heading("VOLUME"))
        val vl = TextView(this).apply { textSize = 16f; setTextColor(Color.WHITE); setPadding(dp(6), dp(4), 0, 0) }
        fun showV(v: Int) { vl.text = "Volume  $v%" }
        showV(Welcome.volume(this))
        col.addView(vl)
        col.addView(SeekBar(this).apply {
            max = 10
            progress = Welcome.volume(this@WelcomeActivity) / 10
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) { showV(p * 10); if (fromUser) Welcome.setVolume(this@WelcomeActivity, p * 10) }
                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) {}
            })
        })
        col.addView(buttonRow(smallButton("▶ Test", accent) { Welcome.run(this, force = true) }.apply { setTextColor(Color.BLACK) }))
    }
}
