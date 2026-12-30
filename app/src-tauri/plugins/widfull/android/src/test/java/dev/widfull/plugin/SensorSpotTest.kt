package dev.widfull.plugin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SensorSpotTest {
    private val spot = SensorSpot(0.5, 0.85, 0.09)

    private fun assertCircle(x: Double, y: Double, r: Double, circle: Circle) {
        assertEquals(x, circle.x, 0.001)
        assertEquals(y, circle.y, 0.001)
        assertEquals(r, circle.r, 0.001)
    }

    @Test
    fun staysAtTheSamePlaceOfThePanelWhenTheScreenTurns() {
        // A 1000 x 2000 panel: the sensor is at (500, 1700) of it
        assertCircle(500.0, 1700.0, 90.0, spot.onScreen(Screen(1000, 2000, 0)))
        // Turned left (ROTATION_90): the panel's bottom is at the right
        assertCircle(1700.0, 500.0, 90.0, spot.onScreen(Screen(1000, 2000, 1)))
        assertCircle(500.0, 300.0, 90.0, spot.onScreen(Screen(1000, 2000, 2)))
        assertCircle(300.0, 500.0, 90.0, spot.onScreen(Screen(1000, 2000, 3)))
        val side = SensorSpot(0.2, 0.9, 0.09)
        assertCircle(1800.0, 800.0, 90.0, side.onScreen(Screen(1000, 2000, 1)))
        assertCircle(200.0, 200.0, 90.0, side.onScreen(Screen(1000, 2000, 3)))
    }

    @Test
    fun aTapInAnyOrientationRegistersTheSamePlace() {
        for (rotation in 0..3) {
            val screen = Screen(1080, 2400, rotation)
            val original = SensorSpot(0.3, 0.8, 0.1)
            val back = SensorSpot.of(original.onScreen(screen), screen)
            assertEquals(original.x, back.x, 0.0001)
            assertEquals(original.y, back.y, 0.0001)
            assertEquals(original.radius, back.radius, 0.0001)
        }
    }

    @Test
    fun followsAChangeOfResolution() {
        assertCircle(720.0, 2720.0, 129.6, spot.onScreen(Screen(1440, 3200, 0)))
        assertCircle(540.0, 2040.0, 97.2, spot.onScreen(Screen(1080, 2400, 0)))
    }

    @Test
    fun anOlderSettingBecomesThePointItDrew() {
        // The app's display area leaves the navigation bar (120px) out of the 2400px panel
        val circle = SensorSpot.legacyCircle(UdfpsCutout(yPct = 90), 1080, 2280, 2.625f)
        assertCircle(540.0, 2052.0, 110.0, circle)
        val registered = SensorSpot.of(circle, Screen(1080, 2400, 0))
        assertEquals(0.855, registered.y, 0.0001)
        assertCircle(540.0, 2052.0, 110.0, registered.onScreen(Screen(1080, 2400, 0)))
    }

    @Test
    fun touchesTheWindowsOverIt() {
        val circle = Circle(500.0, 1700.0, 100.0)
        assertTrue(circle.touches(300, 1650, 400, 200))
        assertFalse(circle.touches(0, 1650, 400, 200))
        assertFalse(circle.touches(300, 1800, 400, 200))
    }

    @Test
    fun readsSystemUisDump() {
        val registered = "  allFingerprintAuthenticatorsRegistered=true\n"
        assertEquals(
            SensorLocator.Dump.Box(453, 1967, 627, 2141),
            SensorLocator.parseDump("  udfpsBounds=Rect(453, 1967 - 627, 2141)\n$registered"),
        )
        assertEquals(SensorLocator.Dump.NoSensor, SensorLocator.parseDump("  udfpsBounds=null\n$registered"))
        assertEquals(
            SensorLocator.Dump.Unknown,
            SensorLocator.parseDump("  udfpsBounds=null\n  allFingerprintAuthenticatorsRegistered=false\n"),
        )
        assertEquals(SensorLocator.Dump.Unknown, SensorLocator.parseDump("No dumpables found"))
        assertEquals(SensorLocator.Dump.Unknown, SensorLocator.parseDump("udfpsBounds=Rect(0, 0 - 0, 0)"))
    }

    @Test
    fun readsXiaomisProperties() {
        val spot = SensorLocator.parseXiaomi("445,1931", "190,190", 1080, 2400)!!
        assertEquals(0.5, spot.x, 0.0001)
        assertEquals(2026.0 / 2400, spot.y, 0.0001)
        assertEquals(95.0 / 1080, spot.radius, 0.0001)
        assertNull(SensorLocator.parseXiaomi("", "", 1080, 2400))
        assertNull(SensorLocator.parseXiaomi("445,3000", "190,190", 1080, 2400))
    }

    @Test
    fun aSpotOutOfThePanelIsNotTaken() {
        assertNull(SensorLocator.spot(0.0, 100.0, 50.0, 1080, 2400))
        assertNull(SensorLocator.spot(540.0, 2500.0, 50.0, 1080, 2400))
        assertNull(SensorLocator.spot(540.0, 2000.0, 0.0, 1080, 2400))
    }

    @Test
    fun theSpotIsSavedAndAnOlderFileHasNone() {
        val config = WidfullConfig(udfpsCutout = UdfpsCutout(sensor = spot))
        assertEquals(spot, ConfigStore.parse(ConfigStore.toJson(config).toString()).udfpsCutout.sensor)

        val old = ConfigStore.parse("""{"udfpsCutout":{"enabled":true,"xPct":50,"yPct":70,"radiusDp":42}}""")
        assertNull(old.udfpsCutout.sensor)
        assertTrue(old.udfpsCutout.moved)
        assertFalse(UdfpsCutout().moved)

        val broken = ConfigStore.parse("""{"udfpsCutout":{"sensor":{"x":0.5,"y":7,"radius":0.1}}}""")
        assertNull(broken.udfpsCutout.sensor)
    }
}
