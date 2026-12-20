package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class SeriesIntelligenceTest {
    private val parent=Media("series","source","Test show",MediaKind.SERIES,"")
    private fun episode(n:Int,season:Int=1)=Media("ep-$season-$n","source","Test S${season}E$n",MediaKind.EPISODE,"https://example.test/ep-$season-$n",seriesId=parent.id,season=season,episode=n)
    @Test fun baselineAndNewEpisodesArePhysical(){
        val a=episode(1);val b=episode(2);val c=episode(3)
        val first=observeSeries(parent,listOf(a,b),null,1)!!
        assertTrue(first.fresh.isEmpty())
        val next=observeSeries(parent,listOf(a,b,c),first,2)!!
        assertEquals(setOf(watchLocator(c)),next.fresh)
        assertNull(observeSeries(parent,emptyList(),next,3))
        val partial=observeSeries(parent,listOf(a,c),next,3)!!
        assertEquals(next.known,partial.known)
        assertFalse(watchLocator(b) in observeSeries(parent,listOf(a,b,c),partial,4)!!.fresh)
        assertTrue(observeSeries(parent.copy(title="Different show"),listOf(a,b,c),next,5)!!.fresh.isEmpty())
    }
    @Test fun seenStateIsLocatorBoundAndPartialCountsAreConservative(){
        val a=episode(1);val b=episode(2);val seen=watchCheckpoint(a,1000,1000,1)!!.copy(seen=true)
        val partial=watchCheckpoint(b,500,1000,2)!!
        val data=listOf(a,b).map(::episodeObservation)
        val watch=mapOf(watchKey(a) to seen,watchKey(b) to partial)
        val summary=summarizeSeries(data,watch,emptySet())
        assertEquals(1,summary.seen);assertEquals(1,summary.started);assertEquals(.75f,summary.fraction,.001f)
        assertEquals(.5f,summarizeSeries(data,watch,emptySet(),false).fraction,.001f)
        assertFalse(episodeIsSeen(a.copy(url="https://example.test/changed"),watch))
        assertEquals(b,nextUnseenEpisode(parent,listOf(a,b),watch))
    }
    @Test fun ambiguousAndForeignEpisodesCannotBeAutomaticallySelected(){
        val a=episode(1);val b=episode(2);val alt=b.copy(id="other-version")
        val seen=watchCheckpoint(a,1000,1000,1)!!.copy(seen=true)
        val watch=mapOf(watchKey(a) to seen)
        assertNull(nextUnseenEpisode(parent,listOf(a,b,alt,episode(3)),watch,a))
        assertEquals(episode(3),nextUnseenEpisode(parent,listOf(a,episode(3),b.copy(source="other")),watch,a))
        assertTrue(physicalEpisodes(parent,listOf(b,b.copy(url="https://example.test/conflict"))).isEmpty())
    }
}
