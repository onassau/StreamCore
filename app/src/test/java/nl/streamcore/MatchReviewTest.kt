package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class MatchReviewTest{
    private fun e(key:String,year:Int?=2026,id:String?=null)=IdentityEvidence(key,year,id,id,year)
    @Test fun negativeEdgeCannotBeBypassedTransitively(){
        val rows=listOf(e("a"),e("b"),e("c"))
        assertTrue(reviewedGroups(rows,listOf(ReviewEdge("a","b","REJECT"))).isEmpty())
        val result=reviewedGroups(rows,listOf(ReviewEdge("a","b","CONFIRM"),ReviewEdge("b","c","CONFIRM"),ReviewEdge("a","c","REJECT")))
        assertEquals(1,result.size)
        assertEquals(listOf("a","b"),result.single().keys)
        assertEquals("USER_CONFIRMED",result.single().confidence)
    }
    @Test fun explicitReviewCanConfirmUnknownYearButNotConflicts(){
        assertEquals("USER_CONFIRMED",reviewedGroups(listOf(e("a",null),e("b")),listOf(ReviewEdge("a","b","CONFIRM"))).single().confidence)
        assertTrue(reviewedGroups(listOf(e("a",2012),e("b",2025)),listOf(ReviewEdge("a","b","CONFIRM"))).isEmpty())
        assertTrue(reviewedGroups(listOf(e("a",id="id1"),e("b",id="id2")),listOf(ReviewEdge("a","b","CONFIRM"))).isEmpty())
        assertTrue(reviewedGroups(listOf(e("a"),e("b")),listOf(ReviewEdge("a","b","REVIEW_REQUIRED"))).isEmpty())
    }
    @Test fun manualEquivalenceDoesNotMakeOtherProvisionalMembersVerified(){
        val groups=reviewedGroups(listOf(e("a"),e("b"),e("c"),e("d")),listOf(ReviewEdge("a","b","CONFIRM")))
        assertEquals(setOf("USER_CONFIRMED","PROVISIONAL"),groups.map{it.confidence}.toSet())
    }
    @Test fun aRefusedStreamLeavesTheOthersTogether(){
        val out=IdentityEvidence("c",2026,refused=setOf("id"))
        val rows=listOf(e("a",id="id"),e("b"),out)
        assertEquals(listOf("a","b"),reviewedGroups(rows,emptyList()).single().keys)
        assertFalse(pairCompatible(rows[0],out));assertTrue(pairCompatible(rows[1],out))
        val poster=PosterFingerprint(List(6){123456789L},67)
        val year=listOf(e("a",null,"id"),e("b",null),IdentityEvidence("c",null,refused=setOf("id")))
        assertEquals(listOf("a","b"),posterGroups(year,emptyList(),year.associate{it.key to poster},emptyList()).single().keys)
    }
}
