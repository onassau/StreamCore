package nl.streamcore

import nl.streamcore.ipc.ExtrasVideo
import org.junit.Assert.*
import org.junit.Test

class TrailerRankingTest {
    private fun video(source:String,type:String="trailer",language:String?=null)=ExtrasVideo("00000000-0000-4000-8000-000000000000",source,"$source $type $language",type,language)
    @Test fun languageThenTypeThenUserOrder(){
        val ranked=rankedTrailers(listOf(video("a","teaser","en"),video("a"),video("b"),video("a","trailer","fr"),video("b","clip","nl")),listOf("b","a"),"nl-NL")
        assertEquals(listOf("b clip nl","b trailer null","a trailer null","a teaser en","a trailer fr"),ranked.map{it.title})
    }
    @Test fun unlistedSourcesComeLastAndSummaryIsReadable(){
        assertEquals(listOf("a","new"),rankedTrailers(listOf(video("new"),video("a")),listOf("a"),"en-US").map{it.source})
        assertEquals("Trailer · Seizoen 2 · 1:05 · EN · Source",trailerSummary(video("a",language="en").copy(season=2,seconds=65),"Source"))
    }
    @Test fun anotherAppIsOnlyTheFallback(){
        val outside=video("a",language="nl").copy(external=true);val inside=video("b","teaser","en")
        assertEquals(inside,bestTrailer(listOf(outside,inside)));assertEquals(outside,bestTrailer(listOf(outside,video("b","clip"))))
        assertNull(bestTrailer(listOf(video("b","clip"))))
        assertEquals("Trailer · NL · Source · opent buiten StreamCore",trailerSummary(outside,"Source"))
    }
}
