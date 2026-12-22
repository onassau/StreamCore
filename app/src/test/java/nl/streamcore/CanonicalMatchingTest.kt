package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class CanonicalMatchingTest{
    @Test fun strongerEvidenceCorrectsButCopiesNeverVote(){
        val votes=listOf(CanonicalVote("a","first","right","AUTO_VISUAL"),
            CanonicalVote("b","second","wrong","AUTO_TITLE"),
            CanonicalVote("c","third","wrong","DERIVED"))
        assertEquals("right",canonicalWinner(votes))
        assertNull(canonicalWinner(votes.filter{it.origin=="DERIVED"}))
    }
    @Test fun manualAndLegacyConflictCannotBeOverridden(){
        val a=CanonicalVote("a","first","right","MANUAL")
        val b=CanonicalVote("b","second","wrong","LEGACY")
        assertNull(canonicalWinner(listOf(a,b)))
        assertEquals("right",canonicalWinner(listOf(a,b.copy(origin="AUTO_VISUAL"))))
    }
    @Test fun repeatedProviderCopiesDoNotOutvoteIndependentSources(){
        val a=CanonicalVote("a","first","right","AUTO_TITLE")
        val b=CanonicalVote("b","second","wrong","AUTO_TITLE")
        assertNull(canonicalWinner(listOf(a,b,b.copy(member="c"))))
        assertEquals("wrong",canonicalWinner(listOf(a,b,b.copy(member="c",source="third"))))
    }
}
