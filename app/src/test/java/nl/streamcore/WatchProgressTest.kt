package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class WatchProgressTest {
    private val movie=Media("a","source","Example (2025)",MediaKind.MOVIE,"https://example.test/a")
    @Test fun physicalLocatorAndDurationAreConservative(){
        val p=watchCheckpoint(movie,400,1000,123)!!
        assertEquals(400L,p.resume())
        assertEquals(0.4f,p.fraction()!!,0.001f)
        assertTrue(p.matches(movie.copy(group="Other")))
        assertFalse(p.matches(movie.copy(url="https://example.test/other")))
        assertFalse(p.matches(movie.copy(source="other")))
        assertFalse(p.matches(movie.copy(title="Example (1990)")))
        assertNull(watchCheckpoint(movie.copy(kind=MediaKind.TV),400,1000,123))
        assertNull(watchCheckpoint(movie,-1,1000,123))
    }
    @Test fun unknownDurationAndEndDoNotInventWatchedState(){
        val unknown=watchCheckpoint(movie,400,-9223372036854775807L,123)!!
        assertEquals(400L,unknown.resume())
        assertNull(unknown.fraction())
        val atEnd=watchCheckpoint(movie,1100,1000,123)!!
        assertEquals(1000L,atEnd.position)
        assertEquals(0L,atEnd.resume())
        assertEquals(1f,atEnd.fraction()!!,0.001f)
    }
    @Test fun episodeNumberAndParentArePartOfLocator(){
        val ep=movie.copy(kind=MediaKind.EPISODE,seriesId="series",season=1,episode=2)
        val p=watchCheckpoint(ep,200,1000,123)!!
        assertFalse(p.matches(ep.copy(episode=3)))
        assertFalse(p.matches(ep.copy(seriesId="another")))
    }

    @Test fun manualStatusAndTombstoneAreIndependentOfPlayback(){
        val original=watchCheckpoint(movie,400,1000,123)!!
        val seen=watchEdit(original,WatchEdit.SEEN,124)
        assertTrue(seen.seen)
        assertEquals(0L,seen.resume())
        val removed=watchEdit(seen,WatchEdit.REMOVE,125)
        assertTrue(removed.deleted)
        assertFalse(removed.recorded)
        assertNull(removed.fraction())
        val replay=observedWatch(removed,original.copy(lastPlayed=126),true)
        assertFalse(replay.deleted)
        assertFalse(replay.seen)
        assertTrue(replay.recorded)
        assertTrue(replay.revision>removed.revision)
    }
    @Test fun noHistoryRecordingAndNoCrossLocatorSeenState(){
        val first=watchCheckpoint(movie,400,1000,123)!!
        val seen=watchEdit(first,WatchEdit.SEEN,124)
        val later=observedWatch(seen,first.copy(lastPlayed=130),false)
        assertTrue(later.seen)
        assertEquals(first.lastPlayed,later.lastPlayed)
        val other=watchCheckpoint(movie.copy(url="https://example.test/other"),100,1000,140)!!
        assertFalse(observedWatch(seen,other,true).seen)
        assertFalse(observedWatch(null,other,false).recorded)
    }
}
