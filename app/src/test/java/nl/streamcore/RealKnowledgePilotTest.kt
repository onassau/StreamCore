package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class RealKnowledgePilotTest {
    @Test fun currentGenerationAndPhysicalChangeTokenAreRequired() {
        val s=RealSelection("fixture-source","MOVIE","fictional title",2020)
        val row=VisibleCatalog("fixture-source","generation-a","fixture-item","MOVIE","Fictional title","Fixture",
            "","",0,0,false,byteArrayOf(),releaseYear=2020,changeToken="fixture-revision")
        val item=RealLocalItem(s,row,"example.invalid","MOVIE|2020|en-US|fictional title","en-US",null)
        assertTrue(item.sameRevision(item.copy(row=row.copy())))
        assertFalse(item.sameRevision(item.copy(row=row.copy(generation="generation-b"))))
        assertFalse(item.sameRevision(item.copy(row=row.copy(changeToken="changed"))))
        assertFalse(item.sameRevision(item.copy(domain="different.invalid")))
        assertFalse(item.sameRevision(item.copy(language="nl-NL")))
    }
    @Test fun candidateIdentifierMustBeBoundedAndOpaque() {
        assertEquals("fixture-id",RealMetadataCandidate("fixture","fixture-id").externalId)
        assertTrue(runCatching{RealMetadataCandidate("fixture","bad/id")}.isFailure)
        assertTrue(runCatching{RealMetadataCandidate("fixture","x".repeat(65))}.isFailure)
    }
}
