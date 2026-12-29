package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class SeamlessFailoverTest {
    private val a=Media("a","s1","Film (2025)",MediaKind.MOVIE,"https://example.test/a")
    private val b=a.copy(id="b",source="s2",url="https://example.test/b")
    private val candidate=LocalStreamVersion(b,LocalVersionConfidence.USER_CONFIRMED)
    @Test fun onlyTransientFailuresMayRecover(){
        assertTrue(recoverableStreamFailure(2001))
        assertTrue(recoverableStreamFailure(2002))
        assertTrue(recoverableStreamFailure(2004,503))
        for(status in listOf(401,403,404,429,501))assertFalse(recoverableStreamFailure(2004,status))
        assertFalse(recoverableStreamFailure(2001,securityFailure=true))
        assertFalse(recoverableStreamFailure(2000))
        assertFalse(recoverableStreamFailure(4001))
        assertFalse(recoverableStreamFailure(4003))
        assertTrue(recoverableStreamFailure(4006))
        assertTrue(decoderTaken(4006))
        assertFalse(decoderTaken(4001))
        assertNull(retryDelayMillis(3))
    }
    @Test fun onlyConfirmedDistinctEligibleMoviesAreAlternatives(){
        assertTrue(failoverEligible(a,candidate))
        assertFalse(failoverEligible(a,candidate.copy(outsideFilters=true)))
        for(confidence in listOf(LocalVersionConfidence.POSSIBLE,LocalVersionConfidence.REJECTED,LocalVersionConfidence.REVIEW_REQUIRED))
            assertFalse(failoverEligible(a,candidate.copy(confidence=confidence)))
        assertFalse(failoverEligible(a,candidate.copy(media=b.copy(title="Film (2016)"))))
        assertFalse(failoverEligible(a,candidate.copy(media=b.copy(url=a.url))))
        assertFalse(failoverEligible(a.copy(kind=MediaKind.EPISODE),candidate))
    }
    @Test fun automaticHandoffNeedsPhysicallyObservedCompatibleTimeline(){
        val observed=watchCheckpoint(b,1000,600000,1)
        assertTrue(candidateAutomatic(a,candidate,120000,600000,observed))
        assertFalse(candidateAutomatic(a,candidate,120000,600000,null))
        assertFalse(candidateAutomatic(a,candidate,120000,600000,observed?.copy(duration=610000)))
        assertFalse(candidateAutomatic(a,candidate,120000,600000,observed?.copy(locator="stale")))
        assertFalse(candidateAutomatic(a,candidate.copy(confidence=LocalVersionConfidence.POSTER_CONFIRMED),120000,600000,observed))
        assertFalse(candidateAutomatic(a.copy(title="Film extended (2025)"),candidate,120000,600000,observed))
        assertFalse(compatibleTimeline(120000,600000,0,true))
        assertFalse(compatibleTimeline(120000,600000,600000,false))
        assertFalse(compatibleTimeline(600000,600000,600000,true))
        assertTrue(compatibleTimeline(120000,600000,600500,true))
    }
}
