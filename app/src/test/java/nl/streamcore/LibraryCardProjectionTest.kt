package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class LibraryCardProjectionTest{
    private fun entry(id:String,source:String="s",kind:MediaKind=MediaKind.MOVIE,time:Long=1)=
        WatchProgress(source,id,kind,"locator",20,100,time,"Same title")

    @Test fun stableMovieCardRetainsEveryPhysicalEntryAndDoesNotGroupEpisodes(){
        val a=entry("a",time=5);val b=entry("b","t",time=6)
        val episode=entry("a","u",MediaKind.EPISODE);val removed=entry("removed").copy(deleted=true)
        val links=listOf(a,b,episode,removed).associate{PhysicalCatalogKey(it.source,it.id) to "canonical:fixture"}
        val first=historyCards(listOf(b,a,episode,removed),links)
        assertEquals(2,first.size);assertEquals("movie:canonical:fixture",first.first().key)
        assertEquals(listOf(b,a),first.first().entries)
        assertEquals(first.first().key,historyCards(listOf(a,b),links).single().key)
        assertEquals(listOf(episode),first.last().entries)
    }
    @Test fun absentOrRevokedPublicationDoesNotInferIdentityFromTitle(){
        val a=entry("a");val b=entry("b")
        assertEquals(2,historyCards(listOf(a,b),emptyMap()).size)
        val proven=mapOf(PhysicalCatalogKey("s","a") to "canonical:fixture",PhysicalCatalogKey("s","b") to "canonical:fixture")
        assertEquals(1,historyCards(listOf(a,b),proven).size)
        assertEquals(2,historyCards(listOf(a,b),proven-PhysicalCatalogKey("s","b")).size)
    }
}
