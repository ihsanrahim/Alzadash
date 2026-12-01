package com.alzadash.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/** One TV channel from a playlist. */
data class Channel(val name: String, val url: String, val logo: String = "", val group: String = "")

/**
 * TV channels for the car's TV page (4.18), from a public M3U playlist. The default is the
 * iptv-org list for the chosen country (github.com/iptv-org/iptv, a public index of streams
 * that broadcasters make freely available). A different playlist link can be set on the phone.
 * Channels play only while parked, like all video.
 */
object Iptv {
    val COUNTRIES = listOf("MY" to "Malaysia", "SG" to "Singapore", "BN" to "Brunei", "ID" to "Indonesia", "INT" to "International")

    @Volatile var channels: List<Channel> = emptyList(); private set
    @Volatile var loading = false; private set
    @Volatile var error: String? = null; private set
    private var loadedFor: String? = null

    private fun sp(c: Context) = c.applicationContext.getSharedPreferences("alzadash", Context.MODE_PRIVATE)

    fun country(c: Context): String = sp(c).getString("tv_country", "MY") ?: "MY"
    fun setCountry(c: Context, v: String) { sp(c).edit().putString("tv_country", v).apply(); refresh(c, force = true) }

    /** A playlist link typed on the phone replaces the country list when set. */
    fun customUrl(c: Context): String = sp(c).getString("tv_playlist", "") ?: ""
    fun setCustomUrl(c: Context, v: String) { sp(c).edit().putString("tv_playlist", v.trim()).apply(); refresh(c, force = true) }

    fun playlistUrl(c: Context): String = customUrl(c).ifBlank {
        when (val cc = country(c)) {
            "INT" -> "https://iptv-org.github.io/iptv/categories/news.m3u"
            else -> "https://iptv-org.github.io/iptv/countries/${cc.lowercase()}.m3u"
        }
    }

    fun favourites(c: Context): Set<String> = sp(c).getStringSet("tv_favs", emptySet()) ?: emptySet()
    fun toggleFavourite(c: Context, ch: Channel) {
        val s = favourites(c).toMutableSet()
        if (!s.add(ch.url)) s.remove(ch.url)
        sp(c).edit().putStringSet("tv_favs", s).apply()
    }

    /** Favourites first, then the rest in playlist order. */
    fun sorted(c: Context): List<Channel> {
        val f = favourites(c)
        return channels.filter { it.url in f } + channels.filter { it.url !in f }
    }

    fun refresh(c: Context, force: Boolean = false) {
        val url = playlistUrl(c)
        if (loading || (!force && url == loadedFor && channels.isNotEmpty())) return
        loading = true
        error = null
        thread(name = "iptv") {
            try {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 10000
                conn.readTimeout = 15000
                channels = parseM3u(conn.inputStream.bufferedReader().use { it.readText() })
                loadedFor = url
                if (channels.isEmpty()) error = "The playlist has no channels"
            } catch (e: Exception) {
                error = "Couldn't load the channel list"
            } finally {
                loading = false
            }
        }
    }

    /** Reads #EXTINF lines (name, tvg-logo, group-title) and the stream link on the next line. */
    fun parseM3u(text: String): List<Channel> {
        val out = ArrayList<Channel>()
        var info: String? = null
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> info = line
                line.isEmpty() || line.startsWith("#") -> {}
                info != null -> {
                    val name = info.substringAfterLast(',').trim()
                    fun attr(k: String) = Regex("$k=\"([^\"]*)\"").find(info!!)?.groupValues?.get(1).orEmpty()
                    if (name.isNotEmpty() && (line.startsWith("http://") || line.startsWith("https://"))) {
                        out += Channel(name, line, attr("tvg-logo"), attr("group-title").substringBefore(';'))
                    }
                    info = null
                }
            }
        }
        return out.distinctBy { it.url }
    }

    // ---- Logos, fetched once and kept small ----

    private val logos = ConcurrentHashMap<String, Bitmap>()
    private val asked = ConcurrentHashMap.newKeySet<String>()

    /** The logo if it has arrived; otherwise starts fetching it and returns null. */
    fun logo(url: String, onReady: () -> Unit): Bitmap? {
        if (url.isBlank()) return null
        logos[url]?.let { return it }
        if (asked.add(url)) thread(name = "logo") {
            try {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 6000
                conn.readTimeout = 8000
                val bytes = conn.inputStream.use { it.readBytes() }
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@thread
                val s = 96f / maxOf(bmp.width, bmp.height)
                logos[url] = if (s < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt().coerceAtLeast(1), (bmp.height * s).toInt().coerceAtLeast(1), true) else bmp
                onReady()
            } catch (_: Exception) {
            }
        }
        return null
    }
}
