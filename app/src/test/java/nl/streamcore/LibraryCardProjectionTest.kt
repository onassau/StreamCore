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
    @Test fun confirmedWatchBadgeUsesNewestRelativeProgressButNeverInheritsEpisodeOrRemovedEvidence(){
        val a=WatchMoviePeer("s","a","g","canonical:fixture","a")
        val b=WatchMoviePeer("s","b","g","canonical:fixture","b")
        val other=WatchMoviePeer("s","other","g","canonical:other","other")
        val seeds=mapOf(watchFilterToken("s","a","g") to entry("a",time=5).copy(seen=true),
            watchFilterToken("s","b","g") to entry("b",time=6).copy(position=70),
            watchFilterToken("s","other","g") to entry("other",kind=MediaKind.EPISODE))
        val cards=movieWatchCards(seeds,listOf(a,b,other))
        assertEquals(2,cards.size);assertTrue(cards.all{it.seen && it.fraction==0.7f})
        assertTrue(movieWatchCards(mapOf(watchFilterToken("s","a","g") to entry("a").copy(deleted=true)),listOf(a,b)).isEmpty())
        assertTrue(movieWatchCards(mapOf(watchFilterToken("s","a","old") to entry("a")),listOf(a,b)).isEmpty())
    }
    @Test fun mostRecentDecisionControlsBundleBadgeAndFilterWithoutChangingPhysicalHistory(){
        val a=WatchMoviePeer("s","a","g","canonical:fixture","a")
        val b=WatchMoviePeer("s","b","g","canonical:fixture","b")
        val aKey=watchFilterToken("s","a","g");val bKey=watchFilterToken("s","b","g")
        val old=entry("a",time=5).copy(seen=true,seenDecisionAt=5)
        val unseen=watchEdit(entry("b",time=6),WatchEdit.UNSEEN,10)
        val later=observedWatch(old,old.copy(lastPlayed=20),true)
        val seeds=mapOf(aKey to later,bKey to unseen)
        val cards=movieWatchCards(seeds,listOf(a,b))
        assertTrue(cards.all{!it.seen});assertTrue(movieSeenFilterTokens(seeds,cards).isEmpty())
        assertTrue(later.seen);assertEquals(20L,later.position)
        val watchedAgain=seeds+(aKey to completedWatch(later,30))
        val next=movieWatchCards(watchedAgain,listOf(a,b))
        assertTrue(next.all{it.seen});assertEquals(setOf(aKey,bKey),movieSeenFilterTokens(watchedAgain,next))
        assertEquals(setOf(aKey),movieSeenFilterTokens(seeds,emptyList()))
    }
    @Test fun absentOrRevokedPublicationDoesNotInferIdentityFromTitle(){
        val a=entry("a");val b=entry("b")
        assertEquals(2,historyCards(listOf(a,b),emptyMap()).size)
        val proven=mapOf(PhysicalCatalogKey("s","a") to "canonical:fixture",PhysicalCatalogKey("s","b") to "canonical:fixture")
        assertEquals(1,historyCards(listOf(a,b),proven).size)
        assertEquals(2,historyCards(listOf(a,b),proven-PhysicalCatalogKey("s","b")).size)
    }
}
