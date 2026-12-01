package com.alzadash.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The 4.16 feed parsers, on samples shaped like each service's published answers. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FeedsTest {
    @Test fun hours() {
        val h = Feeds.parseHours("""{"hourly":{"time":["2026-12-01T09:00","2026-12-01T10:00"],
            "temperature_2m":[26.4,27.9],"weather_code":[2,61],"precipitation_probability":[10,70]}}""")
        assertEquals(2, h.size)
        assertEquals(10, h[1].hour)
        assertEquals(61, h[1].code)
        assertEquals(70, h[1].rainPct)
    }

    @Test fun fuelLevelAndWeeklyChange() {
        val f = Feeds.parseFuel("""[
            {"date":"2026-11-26","series_type":"change_weekly","ron95":0.0,"ron97":-0.05,"diesel":0.02},
            {"date":"2026-11-26","series_type":"level","ron95":1.99,"ron97":3.75,"diesel":4.47},
            {"date":"2026-11-19","series_type":"level","ron95":1.99,"ron97":3.80,"diesel":4.45}]""")
        assertNotNull(f)
        assertEquals("2026-11-26", f!!.date)
        assertEquals(3.75, f.ron97, 1e-9)
        assertEquals(-0.05, f.d97, 1e-9)
        assertEquals(0.02, f.dDiesel, 1e-9)
    }

    @Test fun fuelWithoutChangeRows() {
        val f = Feeds.parseFuel("""{"data":[{"date":"2026-11-26","series_type":"level","ron95":1.99,"ron97":3.75,"diesel":4.47}]}""")
        assertEquals(0.0, f!!.d95, 1e-9)
    }

    @Test fun fxPicksMiddleRateAndOrder() {
        val x = Feeds.parseFx("""{"data":[
            {"currency_code":"EUR","unit":1,"rate":{"date":"2026-12-01","buying_rate":4.49,"selling_rate":4.51,"middle_rate":null}},
            {"currency_code":"USD","unit":1,"rate":{"date":"2026-12-01","buying_rate":4.12,"selling_rate":4.13,"middle_rate":4.1215}},
            {"currency_code":"JPY","unit":100,"rate":{"middle_rate":2.75}},
            {"currency_code":"XYZ","unit":1,"rate":{"middle_rate":9.0}}],"meta":{}}""")
        assertEquals(listOf("USD", "EUR", "JPY"), x.map { it.code })
        assertEquals(4.1215, x[0].rm, 1e-9)
        assertEquals(4.50, x[1].rm, 1e-9)
        assertEquals(100, x[2].unit)
    }

    @Test fun warningsSkipExpired() {
        val a = Feeds.parseWarnings("""[
            {"warning_issue":{"issued":"2026-12-01T08:00:00","title_en":"Thunderstorm warning"},"valid_from":"2026-12-01T08:00:00","valid_to":"2099-12-01T12:00:00","heading_en":"Thunderstorms","text_en":"Selangor, Kuala Lumpur"},
            {"warning_issue":{"issued":"2020-01-01T08:00:00","title_en":"Old"},"valid_to":"2020-01-01T12:00:00","text_en":"x"}]""")
        assertEquals(1, a.size)
        assertEquals("Thunderstorm warning", a[0].title)
        assertEquals("MET Malaysia", a[0].source)
    }

    @Test fun quakesOnlyNearby() {
        val q = Feeds.parseQuakes("""{"features":[
            {"properties":{"mag":5.2,"place":"Southern Sumatra","time":1764500000000},"geometry":{"coordinates":[101.0,-1.0,10]}},
            {"properties":{"mag":6.0,"place":"Chile","time":1764400000000},"geometry":{"coordinates":[-70.0,-30.0,10]}}]}""", 2.93, 101.69)
        assertEquals(1, q.size)
        assertTrue(q[0].title.contains("5.2"))
    }

    @Test fun qiblaFromPutrajaya() {
        // Published Qibla for Putrajaya is about 292–293° (WNW).
        val b = Feeds.qiblaBearing(2.9264, 101.6964)
        assertTrue("bearing $b", b in 291.0..294.5)
        assertEquals("W", Feeds.compassWord(280.0))
        assertEquals("NW", Feeds.compassWord(293.0))
        val km = Feeds.qiblaKm(2.9264, 101.6964)
        assertTrue("km $km", km in 6900.0..7100.0)
    }

    @Test fun m3uPlaylist() {
        val ch = Iptv.parseM3u("""#EXTM3U
#EXTINF:-1 tvg-id="TV1.my" tvg-logo="https://example.org/tv1.png" group-title="General;News",TV1 (720p)
#EXTVLCOPT:http-user-agent=Mozilla
https://example.org/tv1/index.m3u8
#EXTINF:-1 group-title="News",Berita
http://example.org/berita.m3u8
#EXTINF:-1,Broken entry
not-a-link
#EXTINF:-1,Dup
https://example.org/tv1/index.m3u8
""")
        assertEquals(2, ch.size)
        assertEquals("TV1 (720p)", ch[0].name)
        assertEquals("General", ch[0].group)
        assertEquals("https://example.org/tv1.png", ch[0].logo)
        assertEquals("http://example.org/berita.m3u8", ch[1].url)
    }

    @Test fun evChargersNearestFirst() {
        val l = EvChargers.parse("""{"elements":[
            {"type":"node","lat":3.20,"lon":101.70,"tags":{"amenity":"charging_station","name":"Far","socket:type2":"2"}},
            {"type":"node","lat":2.93,"lon":101.70,"tags":{"amenity":"charging_station","operator":"ChargEV","socket:type2_combo":"1","socket:type2_combo:output":"60 kW","capacity":"2"}}]}""", 2.926, 101.696)
        assertEquals(2, l.size)
        assertEquals("ChargEV", l[0].name)
        assertEquals(listOf("CCS2"), l[0].plugs)
        assertEquals("60 kW", l[0].kw)
        assertEquals(2, l[0].capacity)
        assertTrue(l[0].km < l[1].km)
    }

    @Test fun notesOrderAndTicks() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        Notes.all(ctx).forEach { Notes.remove(ctx, it.id) }
        Notes.add(ctx, "Buy petrol")
        Thread.sleep(2)
        Notes.add(ctx, "Gate code 4412", task = false)
        Thread.sleep(2)
        Notes.add(ctx, "Pick up parcel")
        val first = Notes.sorted(ctx).first { it.text == "Buy petrol" }
        Notes.toggle(ctx, first.id)
        val s = Notes.sorted(ctx).map { it.text }
        assertEquals(listOf("Pick up parcel", "Gate code 4412", "Buy petrol"), s)
        Notes.clearDone(ctx)
        assertEquals(2, Notes.all(ctx).size)
    }

    @Test fun parkingSpotAndReminder() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        Parking.clear(ctx)
        val now = System.currentTimeMillis()
        Parking.save(ctx, ParkingSpot(2.93, 101.69, now - 65 * 60_000, place = "Mall", level = "2", bay = "B14"))
        val s = Parking.spot(ctx)!!
        assertEquals("1h 05m", Parking.parkedFor(s, now))
        assertTrue(Parking.describe(s).startsWith("Mall · Level 2 · Bay B14 · since"))
        Parking.remindIn(ctx, 30)
        assertTrue(Parking.spot(ctx)!!.remindAt > now)
        Parking.clear(ctx)
        assertEquals(null, Parking.spot(ctx))
    }

    @Test fun welcomeModesAndGreeting() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        Welcome.setMode(ctx, "Custom")
        assertEquals("Custom", Welcome.mode(ctx))
        // The old ⚙ switch still turns the sound off.
        Features.set(ctx, Feature.WELCOME, false)
        assertEquals("Off", Welcome.mode(ctx))
        Welcome.setMode(ctx, "Chime")
        assertEquals("Chime", Welcome.mode(ctx))
        assertTrue(Features.on(ctx, Feature.WELCOME))
        Welcome.setName(ctx, " Ihsan ")
        val cal = java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, 8) }
        val g = Welcome.greeting(ctx, cal)
        assertTrue(g, g.startsWith("Assalamualaikum, Ihsan. Good morning."))
        assertTrue(g, g.endsWith("Drive safely."))
        assertTrue(Welcome.DUA_AR.startsWith("سُبْحَانَ"))
    }

    @Test fun newWidgetsStayHiddenForSavedLayouts() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        DashLayout.reset(ctx)
        // A layout saved by 4.15: a dash_hidden list without the 4.16 widgets and no dash_known.
        ctx.getSharedPreferences("alzadash", android.content.Context.MODE_PRIVATE).edit()
            .putString("dash_hidden", "CALENDAR").apply()
        assertTrue(!DashLayout.shown(ctx, Widget.QIBLA))
        assertTrue(DashLayout.shown(ctx, Widget.AIR))
        DashLayout.setHidden(ctx, Widget.QIBLA, false)
        assertTrue(DashLayout.shown(ctx, Widget.QIBLA))
        assertTrue(!DashLayout.shown(ctx, Widget.FUEL))
    }
}
