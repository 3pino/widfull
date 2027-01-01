package dev.widfull.plugin

import android.app.Notification.VISIBILITY_PRIVATE
import android.app.Notification.VISIBILITY_PUBLIC
import android.app.Notification.VISIBILITY_SECRET
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationRulesTest {
    private val noOverride = -1000

    private fun shown(
        visibility: Int,
        channel: Int = noOverride,
        notifications: Boolean = true,
        content: Boolean = true,
        secure: Boolean = true,
    ) = lockScreenShown(visibility, channel, notifications, content, secure)

    @Test
    fun followsAndroidsLockScreenSettings() {
        assertEquals(Shown.FULL, shown(VISIBILITY_PRIVATE))
        assertEquals(Shown.HIDDEN, shown(VISIBILITY_PRIVATE, content = false))
        assertEquals(Shown.HIDDEN, shown(VISIBILITY_PUBLIC, channel = VISIBILITY_PRIVATE, content = false))
        assertEquals(Shown.FULL, shown(VISIBILITY_PUBLIC, content = false))
        assertEquals(Shown.NOT, shown(VISIBILITY_PUBLIC, notifications = false))
        assertEquals(Shown.NOT, shown(VISIBILITY_SECRET))
        assertEquals(Shown.NOT, shown(VISIBILITY_PUBLIC, channel = VISIBILITY_SECRET))
        assertEquals(Shown.FULL, shown(VISIBILITY_SECRET, content = false, secure = false))
    }

    @Test
    fun groupsAreOneCardInTheOrderOfTheirFirstNotification() {
        // (group, name, is a summary)
        val list = listOf(
            Triple("chat", "a", false),
            Triple("mail", "summary", true),
            Triple("mail", "b", false),
            Triple("alone", "only a summary", true),
            Triple("mail", "c", false),
        )
        val cards = cardsOf(list, { it.first }, { it.third })
        assertEquals(listOf(listOf("a"), listOf("b", "c"), listOf("only a summary")), cards.map { c -> c.children.map { it.second } })
        assertEquals(listOf(null, "summary", null), cards.map { it.summary?.second })
    }

    @Test
    fun saysHowLongAgo() {
        val minute = 60_000L
        val now = 3 * 24 * 60 * minute
        assertEquals("今", ago(now - 59_000, now))
        assertEquals("59分", ago(now - 59 * minute, now))
        assertEquals("23時間", ago(now - 23 * 60 * minute - 59 * minute, now))
        assertEquals("2日", ago(now - 2 * 24 * 60 * minute, now))
        assertEquals("今", ago(now + minute, now))
    }
}
