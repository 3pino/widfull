package dev.widfull.plugin

import android.app.Notification

/** How much of a notification the lock screen shows. */
enum class Shown { FULL, HIDDEN, NOT }

/**
 * What Android's own lock screen would show, from its settings ([showNotifications], [showContent]) and what the app
 * asks for ([visibility]) or the user set for the app or its channel ([userVisibility]). A device without a screen
 * lock has nothing to keep from others.
 */
fun lockScreenShown(
    visibility: Int,
    userVisibility: Int,
    showNotifications: Boolean,
    showContent: Boolean,
    secure: Boolean,
): Shown = when {
    !showNotifications -> Shown.NOT
    !secure -> Shown.FULL
    visibility == Notification.VISIBILITY_SECRET || userVisibility == Notification.VISIBILITY_SECRET -> Shown.NOT
    !showContent &&
        (visibility == Notification.VISIBILITY_PRIVATE || userVisibility == Notification.VISIBILITY_PRIVATE) ->
        Shown.HIDDEN
    else -> Shown.FULL
}

/** One card of the list: a notification alone, or those of one group, with the group's [summary] if it has one. */
data class CardOf<T>(val children: List<T>, val summary: T?)

/** Cards in the order in which the first notification of each comes. */
fun <T> cardsOf(notifications: List<T>, groupKey: (T) -> String, isSummary: (T) -> Boolean): List<CardOf<T>> =
    notifications.groupBy(groupKey).values.map { group ->
        val (summaries, children) = group.partition(isSummary)
        // Some apps post only a summary, which then is what there is to show
        if (children.isEmpty()) CardOf(summaries, null) else CardOf(children, summaries.firstOrNull())
    }

fun ago(postTime: Long, now: Long): String {
    val minutes = (now - postTime).coerceAtLeast(0) / 60_000
    return when {
        minutes < 1 -> "今"
        minutes < 60 -> "${minutes}分"
        minutes < 60 * 24 -> "${minutes / 60}時間"
        else -> "${minutes / (60 * 24)}日"
    }
}
