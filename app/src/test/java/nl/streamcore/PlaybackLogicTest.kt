package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class PlaybackLogicTest {
    @Test fun fullscreenFollowsOrientationAndExplicitPortraitChoice() {
        assertFalse(playerFullscreen(false,false))
        assertTrue(playerFullscreen(false,true))
        assertTrue(playerFullscreen(true,false))
        assertTrue(playerFullscreen(true,true))
        // On return to portrait the UI starts with a fresh manual selection.
        assertFalse(playerFullscreen(false,false))
    }
    @Test fun zonesUseOuterQuarters() {
        assertEquals(GestureZone.BRIGHTNESS,gestureZone(24f,100f))
        assertEquals(GestureZone.SEEK,gestureZone(25f,100f))
        assertEquals(GestureZone.SEEK,gestureZone(74f,100f))
        assertEquals(GestureZone.VOLUME,gestureZone(75f,100f))
    }
    @Test fun gesturesClampLevelsAndSeek() {
        assertEquals(1f,adjustedLevel(.5f,-100f,100f),.001f)
        assertEquals(0f,adjustedLevel(.5f,100f,100f),.001f)
        assertEquals(0L,seekTarget(1000,-10000,5000,true))
        assertEquals(5000L,seekTarget(1000,10000,5000,true))
        assertNull(seekTarget(1000,1000,5000,false))
        assertNull(seekTarget(1000,1000,-1,true))
        assertEquals(120000L,horizontalSeekDelta(100f,100f))
    }
    @Test fun trackLabelsDisambiguateAndDoNotInventLanguage() {
        assertTrue(trackTitle("nl",2,null,true,false,0).contains("Track 2"))
        assertTrue(trackTitle("nl",2,null,true,false,0).contains("Forced"))
        assertTrue(trackTitle("und",3,null,false,true,0).contains("Onbekende taal"))
        assertTrue(trackTitle("en",1,null,false,false,6).contains("5.1"))
    }
    @Test fun retriesAreBoundedAndNotForAuthorizationErrors() {
        assertEquals(1000L,retryDelayMillis(0))
        assertEquals(4000L,retryDelayMillis(2))
        assertNull(retryDelayMillis(3))
        assertTrue(retryablePlaybackError(2001))
        assertFalse(retryablePlaybackError(2004))
    }
    @Test fun nextEpisodeUsesSeasonAndEpisodeWithinSource() {
        val one=Media("1","source","One",MediaKind.EPISODE,seriesId="s",season=1,episode=1)
        val two=one.copy(id="2",episode=2)
        val three=one.copy(id="3",season=2)
        assertEquals(two,followingEpisode(one,listOf(three,two,one,two.copy(source="other"))))
        assertEquals(three,followingEpisode(two,listOf(three,two,one)))
        assertNull(followingEpisode(three,listOf(three,two,one)))
    }
}
