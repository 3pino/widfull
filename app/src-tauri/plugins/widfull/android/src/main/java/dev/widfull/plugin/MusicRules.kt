package dev.widfull.plugin

import android.media.session.PlaybackState

/** Whether a player in [state] is playing, also while it is on the way to the next of what it plays. */
fun isPlaying(state: Int?): Boolean = when (state) {
    PlaybackState.STATE_PLAYING,
    PlaybackState.STATE_BUFFERING,
    PlaybackState.STATE_FAST_FORWARDING,
    PlaybackState.STATE_REWINDING,
    PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
    PlaybackState.STATE_SKIPPING_TO_NEXT,
    PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM,
    -> true
    else -> false
}

/**
 * The one of the players, by their [states] in the system's order, which a music item shows: one which plays, else one
 * which is paused. Null when there is nothing to show.
 */
fun nowPlaying(states: List<Int?>): Int? =
    states.indexOfFirst(::isPlaying).takeIf { it >= 0 }
        ?: states.indexOfFirst { it == PlaybackState.STATE_PAUSED || it == PlaybackState.STATE_CONNECTING }
            .takeIf { it >= 0 }
