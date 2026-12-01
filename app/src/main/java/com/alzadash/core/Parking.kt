package com.alzadash.core

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Where the car is parked (4.19). [at] is when it was saved. */
data class ParkingSpot(
    val lat: Double, val lng: Double, val at: Long,
    val place: String = "", val level: String = "", val bay: String = "",
    val price: String = "", val remindAt: Long = 0L,
)

/**
 * The parked car: saved by hand (phone or car) or automatically when Android Auto disconnects,
 * with optional place, level, bay and price, a reminder before the time runs out, and a
 * notification that says where the car is and for how long.
 */
object Parking {
    private fun sp(c: Context) = c.applicationContext.getSharedPreferences("alzadash", Context.MODE_PRIVATE)
    private const val CHANNEL = "parking"

    fun spot(c: Context): ParkingSpot? = try {
        sp(c).getString("parking_spot", null)?.let { s ->
            val o = JSONObject(s)
            ParkingSpot(o.getDouble("lat"), o.getDouble("lng"), o.getLong("at"), o.optString("place"), o.optString("level"),
                o.optString("bay"), o.optString("price"), o.optLong("remindAt"))
        }
    } catch (_: Exception) { null }

    fun save(c: Context, s: ParkingSpot) {
        val o = JSONObject().put("lat", s.lat).put("lng", s.lng).put("at", s.at).put("place", s.place).put("level", s.level)
            .put("bay", s.bay).put("price", s.price).put("remindAt", s.remindAt)
        sp(c).edit().putString("parking_spot", o.toString()).apply()
        schedule(c, s)
    }

    fun clear(c: Context) {
        spot(c)?.let { schedule(c, it.copy(remindAt = 0L)) }
        sp(c).edit().remove("parking_spot").apply()
        c.getSystemService(NotificationManager::class.java)?.cancel(NOTE_ID)
    }

    /** Saves the car's last known position as the parking spot. */
    fun saveHere(c: Context): ParkingSpot {
        val (lat, lng) = TripTracker.position(c)
        val s = ParkingSpot(lat, lng, System.currentTimeMillis())
        save(c, s)
        return s
    }

    /** Minutes from now for the reminder, or 0 to switch it off. */
    fun remindIn(c: Context, minutes: Int) {
        val s = spot(c) ?: return
        save(c, s.copy(remindAt = if (minutes <= 0) 0L else System.currentTimeMillis() + minutes * 60_000L))
    }

    /** Save the spot automatically when Android Auto disconnects, and show where the car is. */
    fun autoSave(c: Context): Boolean = sp(c).getBoolean("parking_auto", true)
    fun setAutoSave(c: Context, on: Boolean) = sp(c).edit().putBoolean("parking_auto", on).apply()

    /** Called when the car screen closes (Android Auto disconnected). */
    fun onCarDisconnected(c: Context) {
        if (!autoSave(c)) return
        // Keep what was typed (level, bay, price) if the car is still where it was saved.
        val old = spot(c)
        val (lat, lng) = TripTracker.position(c)
        val same = old != null && Feeds.distanceKm(old.lat, old.lng, lat, lng) < 0.1
        val s = if (same) old!! else ParkingSpot(lat, lng, System.currentTimeMillis())
        save(c, s)
        notify(c, "Car parked", describe(s))
    }

    fun describe(s: ParkingSpot): String {
        val parts = listOfNotNull(
            s.place.takeIf { it.isNotBlank() },
            s.level.takeIf { it.isNotBlank() }?.let { "Level $it" },
            s.bay.takeIf { it.isNotBlank() }?.let { "Bay $it" },
        )
        val since = "since " + SimpleDateFormat("h:mm a", Locale.US).format(Date(s.at))
        return (parts + since).joinToString(" · ")
    }

    /** "1h 05m" parked so far. */
    fun parkedFor(s: ParkingSpot, now: Long = System.currentTimeMillis()): String {
        val m = ((now - s.at) / 60_000).coerceAtLeast(0)
        return if (m >= 60) String.format(Locale.US, "%dh %02dm", m / 60, m % 60) else "${m}m"
    }

    /** Opens walking directions to the car in Google Maps (or any maps app). */
    fun walkIntent(s: ParkingSpot): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${s.lat},${s.lng}&travelmode=walking"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    // ---- Reminder and notification ----

    private const val NOTE_ID = 4190

    private fun schedule(c: Context, s: ParkingSpot) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(c, 4191, Intent(c, Reminder::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        am.cancel(pi)
        // Fires about 10 minutes before the time is up (or at once if that's already past).
        if (s.remindAt > System.currentTimeMillis()) {
            val at = maxOf(System.currentTimeMillis() + 5_000, s.remindAt - 10 * 60_000)
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun notify(c: Context, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CHANNEL, "Parking", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(c, 4192,
            Intent(c, com.alzadash.phone.ParkingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = if (Build.VERSION.SDK_INT >= 26) android.app.Notification.Builder(c, CHANNEL) else @Suppress("DEPRECATION") android.app.Notification.Builder(c)
        nm.notify(NOTE_ID, b.setSmallIcon(com.alzadash.R.drawable.ic_parking).setContentTitle(title).setContentText(text)
            .setStyle(android.app.Notification.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(false).build())
    }

    /** The reminder alarm: "about 10 minutes of parking left". */
    class Reminder : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val s = spot(c) ?: return
            val left = ((s.remindAt - System.currentTimeMillis()) / 60_000).coerceAtLeast(0)
            notify(c, if (left > 0) "Parking: about $left min left" else "Parking time is up", describe(s) +
                (if (s.price.isNotBlank()) " · ${s.price}" else ""))
        }
    }
}
