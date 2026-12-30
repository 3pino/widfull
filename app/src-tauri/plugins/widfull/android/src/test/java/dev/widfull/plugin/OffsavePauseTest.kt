package dev.widfull.plugin

import dev.threepino.shizuku.PermissionWatch.Watched
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OffsavePauseTest {
    private val accessibility = Watched("accessibility:dev.widfull.plugin.WidfullAccessibilityService", "ユーザー補助サービス")
    private val overlay = Watched("overlay", "他のアプリの上に重ねて表示")
    private val battery = Watched("battery", "電池の最適化から除外")

    @Test
    fun onlyTheAccessibilityServiceIsLeftOutWhilePaused() {
        val (kept, hidden) = OffsavePause.split(listOf(accessibility, overlay, battery))
        assertEquals(listOf(overlay, battery), kept)
        assertEquals(listOf(accessibility), hidden)
        assertEquals(listOf(accessibility, overlay, battery), OffsavePause.merge(kept, hidden))
    }

    @Test
    fun nothingIsDoubledWhenTheScreenSavedTheListMeanwhile() {
        val all = listOf(accessibility, overlay)
        assertEquals(all, OffsavePause.merge(all, listOf(accessibility)))
        assertTrue(OffsavePause.split(listOf(overlay)).second.isEmpty())
    }
}
