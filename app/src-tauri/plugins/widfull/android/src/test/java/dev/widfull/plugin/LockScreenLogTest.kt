package dev.widfull.plugin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockScreenLogTest {
    private val screen = Screen(1080, 2424, 0)
    private val sensor = Circle(540.0, 1900.0, 110.0)

    @Test
    fun tellsOnlyTheWindowsOverTheSensor() {
        val line = LockScreenLog.shown(
            screen,
            sensor,
            true,
            listOf(
                LockScreenLog.Placed("clock", false, 50, 140, 980, 480),
                LockScreenLog.Placed("action", false, 50, 1800, 980, 250),
                LockScreenLog.Placed("camera", true, 800, 2100, 230, 250),
            ),
        )

        assertEquals(
            "shown screen=1080x2424 rotation=0 sensor=540,1900 r=110 registered=true windows=3 " +
                "taking_over_sensor=0 over_sensor=[action passes 50,1800 980x250]",
            line,
        )
    }

    @Test
    fun countsAWindowWhichWouldTakeTheTouchOnTheSensor() {
        val line = LockScreenLog.shown(screen, sensor, false, listOf(LockScreenLog.Placed("app", true, 400, 1850, 200, 200)))

        assertTrue(line, "taking_over_sensor=1 over_sensor=[app takes 400,1850 200x200]" in line)
    }

    @Test
    fun saysWhereATakenTouchWasFromTheSensor() {
        assertEquals("touch taken by action at=540,2000 from_sensor=100 r=110", LockScreenLog.taken("action", 540f, 2000f, sensor))
        assertEquals("touch taken by action at=10,20", LockScreenLog.taken("action", 10f, 20f, null))
    }

    @Test
    fun aRegisteredSensorMeansTheOverlayEvenWithTheActivityChosen() {
        val spot = SensorSpot(0.5, 0.8, 0.1)
        val activity = WidfullConfig(overlayMode = "activity")

        assertTrue(activity.usesActivity)
        assertFalse(activity.copy(udfpsCutout = UdfpsCutout(sensor = spot)).usesActivity)
        assertTrue(activity.copy(udfpsCutout = UdfpsCutout(enabled = false, sensor = spot)).usesActivity)
        assertFalse(WidfullConfig().usesActivity)
    }
}
