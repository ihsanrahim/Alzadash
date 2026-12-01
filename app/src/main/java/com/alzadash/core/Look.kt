package com.alzadash.core

import android.content.Context
import android.graphics.Typeface

/** Clock options, car button size, welcome tone and the card beside the map, all set from the phone. */
object Look {
    private fun sp(c: Context) = c.applicationContext.getSharedPreferences("alzadash", Context.MODE_PRIVATE)

    val CLOCK_FONTS = listOf("Light", "Thin", "Bold", "Black", "Condensed", "Wide", "Italic", "Serif", "Digital", "Script")

    /** -1 follows the phone, 0 is 12-hour, 1 is 24-hour. */
    fun clock24(c: Context): Int = sp(c).getInt("clock_24", -1)
    fun setClock24(c: Context, v: Int) = sp(c).edit().putInt("clock_24", v).apply()

    fun clockFont(c: Context): String = sp(c).getString("clock_font", "Light") ?: "Light"
    fun setClockFont(c: Context, v: String) = sp(c).edit().putString("clock_font", v).apply()

    fun typeface(font: String): Typeface = when (font) {
        "Thin" -> Typeface.create("sans-serif-thin", Typeface.NORMAL)
        "Bold" -> Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        "Black" -> Typeface.create("sans-serif-black", Typeface.NORMAL)
        "Condensed" -> Typeface.create("sans-serif-condensed", Typeface.NORMAL)
        "Italic" -> Typeface.create("sans-serif-light", Typeface.ITALIC)
        "Serif" -> Typeface.SERIF
        "Digital" -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        "Script" -> Typeface.create("cursive", Typeface.NORMAL)
        else -> Typeface.create("sans-serif-light", Typeface.NORMAL)
    }

    /** Extra spacing between letters for the "Wide" clock. */
    fun letterSpacing(font: String) = if (font == "Wide") 0.15f else 0f

    /** Size of the car screen's own buttons (shortcut bar, ◀ ▶, quick buttons), 0.7–1.5. */
    fun buttonScale(c: Context): Float = sp(c).getFloat("button_scale", 1f)
    fun setButtonScale(c: Context, v: Float) = sp(c).edit().putFloat("button_scale", v).apply()

    val TONES = listOf("Chime", "Bell", "Soft", "Arcade")
    fun tone(c: Context): String = sp(c).getString("welcome_tone", "Chime") ?: "Chime"
    fun setTone(c: Context, v: String) = sp(c).edit().putString("welcome_tone", v).apply()

    /** The card under the clock beside Waze or Maps in split screen. */
    val SPLIT_CARDS = listOf("Now playing", "Lyrics", "Music player", "Calendar", "Air quality", "Nothing")
    fun splitCard(c: Context): String = sp(c).getString("split_card", "Now playing") ?: "Now playing"
    fun setSplitCard(c: Context, v: String) = sp(c).edit().putString("split_card", v).apply()

    // ---- 4.15 home screen settings ----

    /** How the car's home pages are changed: "swipe", "buttons" or "both". */
    val PAGE_CHANGE = listOf("Swipe", "Buttons", "Both")
    fun pageChange(c: Context): String = sp(c).getString("page_change", "Both") ?: "Both"
    fun setPageChange(c: Context, v: String) = sp(c).edit().putString("page_change", v).apply()
    fun swipePages(c: Context) = pageChange(c) != "Buttons"
    fun pageButtons(c: Context) = pageChange(c) != "Swipe"

    /** Text size of every widget on the home pages, 0.7–1.6, on top of each widget's own size. */
    fun homeTextScale(c: Context): Float = sp(c).getFloat("home_text_scale", 1f)
    fun setHomeTextScale(c: Context, v: Float) = sp(c).edit().putFloat("home_text_scale", v.coerceIn(0.7f, 1.6f)).apply()

    /** How widget cards are drawn. "Auto" is Light from 7 am to 7 pm and Dark otherwise. */
    val CARD_STYLES = listOf("Auto", "Light", "Dark", "Glass", "Cluster", "Bold blocks", "Outline")
    fun cardStyle(c: Context): String = sp(c).getString("card_style", "Dark") ?: "Dark"
    fun setCardStyle(c: Context, v: String) = sp(c).edit().putString("card_style", v).apply()

    /** Background behind the widgets: "picture" (the chosen photo), "art" (blurred cover of what's playing) or "plain". */
    val BACKDROPS = listOf("Picture", "Album art", "Plain")
    fun backdrop(c: Context): String = sp(c).getString("backdrop", "Picture") ?: "Picture"
    fun setBackdrop(c: Context, v: String) = sp(c).edit().putString("backdrop", v).apply()
}
