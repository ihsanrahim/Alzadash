package com.alzadash.core

import android.content.Context
import android.graphics.Color
import java.util.Calendar

/**
 * Colours for the widget cards on the car's home pages (4.15). One theme is worked out per frame
 * from [Look.cardStyle]; "Auto" is light from 7 am to 7 pm and dark the rest of the day.
 *
 * [palette] (Bold blocks) gives every widget its own solid colour, in widget order.
 * [stroke] draws an outline around every widget; [cardAll] puts a card behind the widgets that
 * normally float on the background (clock, speed).
 */
data class CardTheme(
    val name: String,
    val bg: Int,
    val card: Int,
    val cardAlpha: Int,
    val text: Int,
    val dim: Int,
    val stroke: Int = 0,
    val strokeWidth: Float = 0f,
    val cardAll: Boolean = false,
    val palette: List<Int> = emptyList(),
    /** Dims the background picture so light cards stay readable on it, 0–255. */
    val shade: Int = 150,
) {
    val light get() = Color.luminance(card) > 0.5f && cardAlpha > 150

    companion object {
        private val DARK = CardTheme("Dark", Color.parseColor("#0E1116"), Color.parseColor("#1A1F27"), 215,
            Color.WHITE, Color.parseColor("#8A94A6"))
        private val LIGHT = CardTheme("Light", Color.parseColor("#DDE3EA"), Color.WHITE, 238,
            Color.parseColor("#141A22"), Color.parseColor("#55606E"), cardAll = true, shade = 60)
        private val GLASS = CardTheme("Glass", Color.parseColor("#0E1116"), Color.WHITE, 30,
            Color.WHITE, Color.parseColor("#C3CAD5"), Color.argb(90, 255, 255, 255), 1.5f, cardAll = true, shade = 90)
        private val CLUSTER = CardTheme("Cluster", Color.BLACK, Color.parseColor("#05080C"), 235,
            Color.WHITE, Color.parseColor("#7C8797"), Color.parseColor("#4FD1C5"), 2f, cardAll = true, shade = 200)
        private val BLOCKS = CardTheme("Bold blocks", Color.parseColor("#F2EEE6"), Color.parseColor("#F2EEE6"), 255,
            Color.parseColor("#111111"), Color.parseColor("#3A3A3A"), cardAll = true, shade = 0,
            palette = listOf("#F2C14E", "#E4572E", "#2E86AB", "#A3C9A8", "#F2EEE6", "#F5A65B").map(Color::parseColor))
        private val OUTLINE = CardTheme("Outline", Color.WHITE, Color.WHITE, 255,
            Color.BLACK, Color.parseColor("#333333"), Color.BLACK, 4f, cardAll = true, shade = 0)

        /** Every style by the name the phone shows. */
        val ALL = listOf(LIGHT, DARK, GLASS, CLUSTER, BLOCKS, OUTLINE).associateBy { it.name }

        fun now(context: Context, hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): CardTheme =
            forName(Look.cardStyle(context), hour)

        fun forName(name: String, hour: Int): CardTheme =
            if (name == "Auto") (if (hour in 7 until 19) LIGHT else DARK) else ALL[name] ?: DARK
    }
}
