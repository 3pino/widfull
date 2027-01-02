package dev.widfull.plugin

import android.media.session.PlaybackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MusicRulesTest {
    @Test
    fun showsThePlayingOneBeforeAPausedOne() {
        val states = listOf(PlaybackState.STATE_PAUSED, PlaybackState.STATE_PLAYING)

        assertEquals(1, nowPlaying(states))
        assertEquals(0, nowPlaying(listOf(PlaybackState.STATE_PAUSED, PlaybackState.STATE_STOPPED)))
        assertEquals(1, nowPlaying(listOf(null, PlaybackState.STATE_SKIPPING_TO_NEXT)))
    }

    @Test
    fun showsNothingWhileNothingPlays() {
        assertNull(nowPlaying(emptyList()))
        assertNull(nowPlaying(listOf(null, PlaybackState.STATE_NONE, PlaybackState.STATE_STOPPED, PlaybackState.STATE_ERROR)))
    }
}
