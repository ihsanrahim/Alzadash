package com.alzadash.car

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import org.robolectric.RuntimeEnvironment
import com.alzadash.core.CardTheme
import com.alzadash.core.DashLayout
import com.alzadash.core.Look
import com.alzadash.core.Widget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Draws the real car dashboard at a car-screen size (the Alza's 1173 × 720) into PNGs under
 * app/build/shots, one per card style and per page, and checks the page model.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class DashShotTest {
    private lateinit var ctx: Context
    private val out = File("build/shots").apply { mkdirs() }

    @Before fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        DashLayout.reset(ctx)
        DashboardView.page = 0
    }

    private fun shot(name: String, page: Int? = null): Bitmap {
        val v = DashboardView(ctx).apply { preview = true; editPage = page }
        val w = 1173
        val h = 720
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    @Test fun everyStyleDraws() {
        for (s in Look.CARD_STYLES.filter { it != "Auto" }) {
            Look.setCardStyle(ctx, s)
            val bmp = shot("style_" + s.replace(' ', '_'))
            // The page background follows the style.
            assertEquals(s, CardTheme.forName(s, 12).bg, bmp.getPixel(2, 2) or 0xFF000000.toInt())
        }
    }

    @Test fun autoIsLightByDayDarkAtNight() {
        assertTrue(CardTheme.forName("Auto", 12).light)
        assertFalse(CardTheme.forName("Auto", 22).light)
        assertFalse(CardTheme.forName("Auto", 6).light)
    }

    @Test fun pagesKeepTheirOwnWidgets() {
        assertEquals(1, DashLayout.pageCount(ctx))
        assertEquals(1, DashLayout.addPage(ctx))
        DashLayout.setHidden(ctx, Widget.CALENDAR, false)
        DashLayout.setPage(ctx, Widget.CALENDAR, 1)
        DashLayout.setPage(ctx, Widget.WEATHER, 1)
        assertTrue(DashLayout.onPage(ctx, Widget.CALENDAR, 1))
        assertFalse(DashLayout.onPage(ctx, Widget.CALENDAR, 0))
        assertTrue(DashLayout.onPage(ctx, Widget.CLOCK, 0))
        Look.setCardStyle(ctx, "Dark")
        shot("page1", 0)
        shot("page2", 1)

        // Deleting page 1 takes its widgets off the car; page 2 becomes page 1.
        DashLayout.addPage(ctx)
        DashLayout.setPage(ctx, Widget.AIR, 2)
        DashLayout.setHidden(ctx, Widget.AIR, false)
        DashLayout.deletePage(ctx, 1)
        assertEquals(2, DashLayout.pageCount(ctx))
        assertFalse(DashLayout.shown(ctx, Widget.CALENDAR))
        assertEquals(1, DashLayout.pageOf(ctx, Widget.AIR))
        assertTrue(DashLayout.onPage(ctx, Widget.CLOCK, 0))
    }

    @Test fun newWidgetsDraw() {
        val news = listOf(Widget.FORECAST, Widget.ALERTS, Widget.QIBLA, Widget.FUEL, Widget.FX, Widget.HIJRI_DATE,
            Widget.NAV, Widget.YOUTUBE, Widget.GAUGE, Widget.MINI_RADIO)
        DashLayout.addPage(ctx)
        news.forEach { DashLayout.setHidden(ctx, it, false); DashLayout.setPage(ctx, it, 1) }
        for (s in listOf("Dark", "Light")) {
            Look.setCardStyle(ctx, s)
            shot("widgets416_$s", 1)
        }
        news.forEach { assertTrue(DashLayout.onPage(ctx, it, 1)) }
    }

    @Test fun carMenuOrderAndPicture() {
        val m = com.alzadash.core.CarMenu
        ctx.getSharedPreferences("alzadash", Context.MODE_PRIVATE).edit().remove("menu_order").apply()
        val first = m.order(ctx)
        assertEquals(com.alzadash.core.CarMenu.Item.HOME, first[0])
        m.move(ctx, com.alzadash.core.CarMenu.Item.TV, -10)
        assertEquals(com.alzadash.core.CarMenu.Item.TV, m.order(ctx)[0])
        // An order saved before an item existed still lists every item.
        ctx.getSharedPreferences("alzadash", Context.MODE_PRIVATE).edit().putString("menu_order", "PRAYER,HOME").apply()
        assertEquals(com.alzadash.core.CarMenu.Item.values().size, m.order(ctx).size)
        assertEquals(com.alzadash.core.CarMenu.Item.PRAYER, m.order(ctx)[0])
        m.setOn(ctx, com.alzadash.core.CarMenu.Item.NEWS, true)
        assertTrue(com.alzadash.core.CarMenu.Item.NEWS in m.shown(ctx))
        for (corner in listOf("Bottom left", "Top right")) {
            m.setCorner(ctx, corner)
            DashboardView.menuOpen = true
            shot("menu_" + corner.replace(' ', '_'), 0)
        }
        DashboardView.menuOpen = false
        shot("fab_closed", 0)
    }

    @Test fun fullPagesDraw() {
        com.alzadash.core.Notes.add(ctx, "Buy petrol")
        com.alzadash.core.Notes.add(ctx, "Gate code 4412", task = false)
        com.alzadash.core.Parking.save(ctx, com.alzadash.core.ParkingSpot(2.93, 101.69, System.currentTimeMillis() - 3_900_000, level = "2", bay = "B14"))
        for (k in listOf("prayer", "radiopage", "tv", "parking", "notes", "custom")) {
            DashboardView.openPage(k)
            shot("page_$k", 0)
            assertEquals(k, DashboardView.fullPage)
        }
        DashboardView.openPage(null)
    }

    @Test fun duaBanner() {
        val w = com.alzadash.core.Welcome
        DashboardView.showBanner("${w.DUA_AR}\n${w.DUA_LATIN}\n${w.DUA_EN}")
        shot("welcome_dua", 0)
        DashboardView.showBanner(null)
        assertEquals(null, DashboardView.banner)
    }

    @Test fun turningWrapsRound() {
        DashLayout.addPage(ctx)
        DashLayout.addPage(ctx)
        DashboardView.turnPage(ctx, -1)
        assertEquals(2, DashboardView.page)
        DashboardView.turnPage(ctx, 1)
        assertEquals(0, DashboardView.page)
    }

    @Test fun savedLayoutKeepsPages() {
        DashLayout.addPage(ctx)
        DashLayout.setPage(ctx, Widget.WEATHER, 1)
        DashLayout.saveAs(ctx, "Two pages")
        DashLayout.reset(ctx)
        assertEquals(1, DashLayout.pageCount(ctx))
        DashLayout.load(ctx, "Two pages")
        assertEquals(2, DashLayout.pageCount(ctx))
        assertEquals(1, DashLayout.pageOf(ctx, Widget.WEATHER))
    }
}
