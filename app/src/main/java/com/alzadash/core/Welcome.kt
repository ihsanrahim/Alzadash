package com.alzadash.core

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * What plays when Android Auto connects (4.20): a chime or your own sound file, then (if on)
 * the travel dua, then (if on) a spoken greeting. Music pauses while it plays and resumes after.
 *
 * The travel dua is shown on the car screen. It's only heard if a recitation audio file has been
 * chosen on the phone: text-to-speech isn't used for Qur'anic Arabic.
 */
object Welcome {
    val MODES = listOf("Off", "Chime", "Custom")

    /** Az-Zukhruf 43:13–14, the dua when setting off on a journey. */
    const val DUA_AR = "سُبْحَانَ الَّذِي سَخَّرَ لَنَا هَٰذَا وَمَا كُنَّا لَهُ مُقْرِنِينَ ۝ وَإِنَّا إِلَىٰ رَبِّنَا لَمُنقَلِبُونَ"
    const val DUA_LATIN = "Subhanallazi sakhkhara lana haza wa ma kunna lahu muqrinin, wa inna ila rabbina lamunqalibun."
    const val DUA_EN = "Glory be to Him who has made this subservient to us, for we could never have done it ourselves; " +
        "and surely to our Lord we shall return. (Az-Zukhruf 43:13–14)"

    private fun sp(c: Context) = c.applicationContext.getSharedPreferences("alzadash", Context.MODE_PRIVATE)

    /** The ⚙ "Welcome sound" switch (Prefs.welcomeSound) still turns the sound off. */
    fun mode(c: Context): String = if (!Prefs(c).welcomeSound) "Off" else (sp(c).getString("welcome_mode", null) ?: "Chime").let { if (it == "Off") "Chime" else it }
    fun setMode(c: Context, v: String) {
        sp(c).edit().putString("welcome_mode", v).apply()
        Prefs(c).welcomeSound = v != "Off"
    }

    fun customSound(c: Context): String = sp(c).getString("welcome_file", "") ?: ""
    fun setCustomSound(c: Context, uri: String) = sp(c).edit().putString("welcome_file", uri).apply()

    fun travelDua(c: Context): Boolean = sp(c).getBoolean("welcome_dua", false)
    fun setTravelDua(c: Context, on: Boolean) = sp(c).edit().putBoolean("welcome_dua", on).apply()
    fun duaAudio(c: Context): String = sp(c).getString("welcome_dua_file", "") ?: ""
    fun setDuaAudio(c: Context, uri: String) = sp(c).edit().putString("welcome_dua_file", uri).apply()

    fun voiceGreeting(c: Context): Boolean = sp(c).getBoolean("welcome_voice", false)
    fun setVoiceGreeting(c: Context, on: Boolean) = sp(c).edit().putBoolean("welcome_voice", on).apply()

    fun name(c: Context): String = sp(c).getString("driver_name", "") ?: ""
    fun setName(c: Context, v: String) = sp(c).edit().putString("driver_name", v.trim()).apply()

    /** 0–100. */
    fun volume(c: Context): Int = sp(c).getInt("welcome_volume", 80)
    fun setVolume(c: Context, v: Int) = sp(c).edit().putInt("welcome_volume", v.coerceIn(0, 100)).apply()

    /** "Good morning, Ihsan. Zohor is at 1:05 pm." */
    fun greeting(c: Context, now: Calendar = Calendar.getInstance()): String {
        val h = now.get(Calendar.HOUR_OF_DAY)
        val part = when (h) { in 4..11 -> "Good morning"; in 12..18 -> "Good afternoon"; else -> "Good evening" }
        val who = name(c).takeIf { it.isNotBlank() }?.let { ", $it" } ?: ""
        val (lat, lng) = TripTracker.position(c)
        val next = Prayer.next(lat, lng, now.timeInMillis)
        val at = java.text.SimpleDateFormat("h:mm a", Locale.US).format(java.util.Date(next.atMillis))
        return "Assalamualaikum$who. $part. ${next.name} is at $at. Drive safely."
    }

    @Volatile private var running = false

    /**
     * Runs the whole welcome on a background thread. [showText] puts the dua on the car screen
     * (null clears it). [force] plays even when switched off (the phone's Test button).
     */
    fun run(c: Context, showText: (String?) -> Unit = {}, force: Boolean = false) {
        if (running) return
        val app = c.applicationContext
        val mode = mode(app)
        val dua = travelDua(app)
        val voice = voiceGreeting(app)
        if (!force && mode == "Off" && !dua && !voice) return
        running = true
        thread(name = "welcome") {
            val am = app.getSystemService(AudioManager::class.java)
            val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            // Transient focus: music apps pause, then resume when it's abandoned.
            val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attrs).build()
            try {
                am?.requestAudioFocus(focus)
                val vol = volume(app) / 100f
                when (if (force && mode == "Off") "Chime" else mode) {
                    "Chime" -> Chime.playBlocking(Look.tone(app), vol)
                    "Custom" -> if (!playFile(app, customSound(app), vol)) Chime.playBlocking(Look.tone(app), vol)
                }
                if (dua) {
                    showText("$DUA_AR\n$DUA_LATIN\n$DUA_EN")
                    if (duaAudio(app).isNotBlank()) playFile(app, duaAudio(app), vol) else Thread.sleep(2500)
                }
                if (voice) speak(app, greeting(app), vol)
                // Leave the dua up a little longer to read.
                if (dua) Thread.sleep(6000)
            } catch (_: Exception) {
            } finally {
                showText(null)
                am?.abandonAudioFocusRequest(focus)
                running = false
            }
        }
    }

    /** Plays a sound file chosen on the phone; false if it couldn't be played. */
    private fun playFile(c: Context, uri: String, vol: Float): Boolean {
        if (uri.isBlank()) return false
        val done = CountDownLatch(1)
        val mp = MediaPlayer()
        return try {
            mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            mp.setDataSource(c, Uri.parse(uri))
            mp.setVolume(vol, vol)
            mp.setOnCompletionListener { done.countDown() }
            mp.setOnErrorListener { _, _, _ -> done.countDown(); true }
            mp.prepare()
            mp.start()
            // Two minutes at most, so a long file doesn't hold the music up.
            done.await(120, TimeUnit.SECONDS)
            true
        } catch (_: Exception) {
            false
        } finally {
            try { mp.release() } catch (_: Exception) {}
        }
    }

    private fun speak(c: Context, text: String, vol: Float) {
        val ready = CountDownLatch(1)
        val done = CountDownLatch(1)
        var ok = false
        var tts: TextToSpeech? = null
        tts = TextToSpeech(c) { status -> ok = status == TextToSpeech.SUCCESS; ready.countDown() }
        try {
            if (!ready.await(5, TimeUnit.SECONDS) || !ok) return
            val t = tts ?: return
            t.language = Locale.UK
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) { done.countDown() }
                @Deprecated("Deprecated in Java") override fun onError(id: String?) { done.countDown() }
            })
            val params = android.os.Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, vol) }
            t.speak(text, TextToSpeech.QUEUE_FLUSH, params, "welcome")
            done.await(20, TimeUnit.SECONDS)
        } finally {
            tts?.shutdown()
        }
    }
}
