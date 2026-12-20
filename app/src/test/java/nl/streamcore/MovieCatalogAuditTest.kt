package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class MovieCatalogAuditTest {
    private val first=Media("first","demo","Film (2026)",MediaKind.MOVIE,"https://example.test/movie/100.mp4","NL | Films")
    private fun key(movie:Media)=movieImportKey(movie){it.joinToString("\u0000")}
    @Test fun auditSeparatesAliasesAndCandidatesAndRetainsOtherGroups(){
        val index=MovieAuditIndex()
        listOf(first,first.copy(id="alias",title="Renamed film"),first.copy(id="different",url=first.url+"?edition=2"),
            first.copy(id="other-group",group="BE | Films"),first.copy(id="unknown",url=""))
            .forEach{index.observe(key(it),true)}
        assertEquals(5,index.scanned)
        assertEquals(1,index.exact)
        assertEquals(1,index.candidates)
        assertEquals(1,index.unknown)
        assertEquals(listOf(MovieAuditPair(MovieAuditFinding.EXACT_ENDPOINT,"first","alias"),
            MovieAuditPair(MovieAuditFinding.SAME_TITLE_DIFFERENT_ENDPOINT,"first","different")),index.pairs)
    }
    @Test fun filterDoesNotLimitTotalAuditOrLoseRenamedCounterpart(){
        val index=MovieAuditIndex()
        index.observe(key(first),false)
        index.observe(key(first.copy(id="alias",title="Renamed film")),true)
        index.observe(key(first.copy(id="another",url=first.url+"?edition=3")),false)
        assertEquals(1,index.exact)
        assertEquals(1,index.candidates)
        assertEquals(1,index.matchingExact)
        assertEquals(0,index.matchingCandidates)
        assertEquals("first",index.pairs.single().firstId)
    }
    @Test fun exampleCapDoesNotLimitCounts(){
        val index=MovieAuditIndex(limitPerKind=1)
        index.observe(key(first),true)
        for(i in 0..5){
            index.observe(key(first.copy(id="alias"+i)),true)
            index.observe(key(first.copy(id="candidate"+i,url=first.url+"?edition="+i)),true)
        }
        assertEquals(13,index.scanned)
        assertEquals(6,index.exact)
        assertEquals(6,index.candidates)
        assertEquals(6,index.matchingExact)
        assertEquals(6,index.matchingCandidates)
        assertEquals(2,index.pairs.size)
    }
}
