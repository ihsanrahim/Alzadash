package com.alzadash.core

import android.content.Context
import android.graphics.Color
import com.alzadash.R

/**
 * The car menu (4.17): a column of big buttons that slides out from the floating button.
 * Its items, their order and on/off, the menu colours, and the floating button's look and
 * corner are all set on the phone (Car menu and Car button).
 *
 * Each item's [action] is sent to the car screen's handler (DashScreen.onQuick).
 */
object CarMenu {
    enum class Item(val label: String, val icon: Int, val action: String, val onByDefault: Boolean = true) {
        HOME("Home", R.drawable.ic_home, "home"),
        YOUTUBE("YouTube", R.drawable.ic_video, "youtube"),
        LYRICS("Lyrics", R.drawable.ic_note, "lyrics"),
        PRAYER("Prayer", R.drawable.ic_prayer, "prayer"),
        CUSTOM("Custom page", R.drawable.ic_custom, "custom"),
        BROWSE("Browse", R.drawable.ic_globe, "web"),
        TV("TV", R.drawable.ic_tv, "tv"),
        RADIO("Radio", R.drawable.ic_radio, "radiopage"),
        PARKING("Parking", R.drawable.ic_parking, "parking"),
        NOTES("Notes & tasks", R.drawable.ic_notes, "notes", false),
        NEWS("News", R.drawable.ic_news, "news", false),
        NAV("Go", R.drawable.ic_nav, "nav", false),
        PHONE("Phone screen", R.drawable.ic_mirror, "mirror", false),
        VOICE("Voice", R.drawable.ic_mic, "mic", false),
        SETTINGS("Settings", R.drawable.ic_tune, "settings", false),
    }

    private fun sp(c: Context) = c.applicationContext.getSharedPreferences("alzadash", Context.MODE_PRIVATE)

    /** Every item in the person's order; items new in a later version join at the end. */
    fun order(c: Context): List<Item> {
        val saved = sp(c).getString("menu_order", null)?.split(',')?.mapNotNull { n -> Item.values().firstOrNull { it.name == n } } ?: emptyList()
        return saved + Item.values().filter { it !in saved }
    }

    fun setOrder(c: Context, items: List<Item>) = sp(c).edit().putString("menu_order", items.joinToString(",") { it.name }).apply()

    fun move(c: Context, item: Item, by: Int) {
        val l = order(c).toMutableList()
        val i = l.indexOf(item)
        val j = (i + by).coerceIn(0, l.size - 1)
        if (i < 0 || i == j) return
        l.removeAt(i)
        l.add(j, item)
        setOrder(c, l)
    }

    fun isOn(c: Context, item: Item): Boolean = sp(c).getBoolean("menu_on_${item.name}", item.onByDefault)
    fun setOn(c: Context, item: Item, on: Boolean) = sp(c).edit().putBoolean("menu_on_${item.name}", on).apply()

    /** What the car shows, in order. */
    fun shown(c: Context): List<Item> = order(c).filter { isOn(c, it) }

    // ---- Colours ----

    val SWATCHES = listOf("#4FD1C5", "#FFFFFF", "#1A1F27", "#E53E3E", "#ECC94B", "#4299E1", "#9F7AEA", "#48BB78", "#ED8936", "#000000")
        .map(Color::parseColor)

    enum class Colour(val label: String, val default: Int) {
        SELECTED_BG("Selected · background", Color.parseColor("#4FD1C5")),
        SELECTED_ICON("Selected · icon", Color.parseColor("#0E1116")),
        BG("Not selected · background", Color.parseColor("#1A1F27")),
        ICON("Not selected · icon", Color.WHITE),
    }

    fun colour(c: Context, k: Colour): Int = sp(c).getInt("menu_col_${k.name}", k.default)
    fun setColour(c: Context, k: Colour, v: Int) = sp(c).edit().putInt("menu_col_${k.name}", v).apply()

    // ---- The floating button ----

    val CORNERS = listOf("Top left", "Top right", "Bottom left", "Bottom right")
    fun corner(c: Context): String = sp(c).getString("fab_corner", "Bottom left") ?: "Bottom left"
    fun setCorner(c: Context, v: String) = sp(c).edit().putString("fab_corner", v).apply()

    /** How see-through the button is while not touched, 10–100 %. */
    fun opacity(c: Context): Int = sp(c).getInt("fab_opacity", 60).coerceIn(10, 100)
    fun setOpacity(c: Context, v: Int) = sp(c).edit().putInt("fab_opacity", v.coerceIn(10, 100)).apply()

    fun fabColour(c: Context): Int = sp(c).getInt("fab_colour", Color.parseColor("#4FD1C5"))
    fun setFabColour(c: Context, v: Int) = sp(c).edit().putInt("fab_colour", v).apply()

    /** Whether the floating button (and so the menu) shows at all. */
    fun fabOn(c: Context): Boolean = sp(c).getBoolean("fab_on", true)
    fun setFabOn(c: Context, v: Boolean) = sp(c).edit().putBoolean("fab_on", v).apply()

    /** The item last opened from the menu, drawn as selected. */
    var selected: Item = Item.HOME
}
