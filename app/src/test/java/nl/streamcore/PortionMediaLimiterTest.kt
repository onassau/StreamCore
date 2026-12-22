package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class PortionMediaLimiterTest {
    private fun movie(i:Int)=Media("m$i","source","Movie $i",MediaKind.MOVIE)
    @Test fun repeatedPortionsKeepDistinctPhysicalIds(){
        val existing=mutableSetOf<String>()
        val first=PortionMediaLimiter(mapOf("MOVIE" to existing))
        assertEquals(500,(0..1199).map(::movie).count(first::accept))
        val next=PortionMediaLimiter(mapOf("MOVIE" to existing))
        assertEquals(500,(0..1199).map(::movie).count(next::accept))
        assertEquals(1000,existing.size)
        assertFalse(next.accept(movie(0)))
    }
    @Test fun m3uEpisodeAndParentRemainLinked(){
        val series=mutableSetOf<String>()
        val episodes=mutableSetOf<String>()
        val p=PortionMediaLimiter(mapOf("SERIES" to series,"EPISODE" to episodes),limit=1)
        val ep=Media("e1","source","Episode",MediaKind.EPISODE,seriesId="s1")
        assertTrue(p.accept(ep))
        assertTrue(p.accept(Media("s1","source","Series",MediaKind.SERIES)))
        assertFalse(p.accept(ep.copy(id="e2",seriesId="s2")))
        assertFalse(p.accept(Media("s2","source","Series 2",MediaKind.SERIES)))
    }
    @Test fun defaultNamesDoNotCollide(){
        assertEquals("iptv1",nextProviderName(emptyList()))
        assertEquals("iptv3",nextProviderName(listOf("IPTV1","iptv2","Custom")))
        assertEquals("iptv2",nextProviderName(listOf("iptv1","iptv3")))
    }
}
