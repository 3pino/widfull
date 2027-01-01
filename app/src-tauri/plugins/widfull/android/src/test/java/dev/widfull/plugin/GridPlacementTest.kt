package dev.widfull.plugin

import org.junit.Assert.assertEquals
import org.junit.Test

class GridPlacementTest {
    private fun item(col: Int, row: Int, colSpan: Int = 1, rowSpan: Int = 1) =
        LockItem("a", "app", "a", col, row, colSpan, rowSpan)

    @Test
    fun theDefaultLengthsKeep20dpAtTheSides52AtTheTopAnd40AtTheBottom() {
        val all = SurfaceLayout().place(item(0, 0, 4, 8), 824, 1830, 2f)
        assertEquals(Placement(40, 104, 744, 1646), all)
    }

    @Test
    fun itemsWithNoGapMeetWithoutASeam() {
        val layout = SurfaceLayout(columns = 7, rows = 13, gap = 0, paddingSide = 0, paddingTop = 0, paddingBottom = 0)
        val across = (0 until 7).map { layout.place(item(it, 0), 1080, 2400, 2.625f) }
        across.zipWithNext { a, b -> assertEquals(a.x + a.width, b.x) }
        assertEquals(0, across.first().x)
        assertEquals(1080, across.last().x + across.last().width)
        val down = (0 until 13).map { layout.place(item(0, it), 1080, 2400, 2.625f) }
        down.zipWithNext { a, b -> assertEquals(a.y + a.height, b.y) }
        assertEquals(2400, down.last().y + down.last().height)
    }

    @Test
    fun isCutShortOfTheSensorOnItsLargerSide() {
        val list = Placement(0, 100, 1000, 1000)
        assertEquals(Placement(0, 100, 1000, 700), list.without(Circle(500.0, 900.0, 100.0)))
        assertEquals(Placement(0, 400, 1000, 700), list.without(Circle(500.0, 300.0, 100.0)))
        assertEquals(list, list.without(Circle(500.0, 1500.0, 100.0)))
        assertEquals(list, list.without(Circle(500.0, 600.0, 600.0)))
    }

    @Test
    fun lengthsWhichLeaveNoRoomStillGiveAWindowASize() {
        val at = SurfaceLayout(paddingTop = 5000).place(item(0, 0), 1080, 2400, 2.625f)
        assertEquals(1, at.height)
    }
}
