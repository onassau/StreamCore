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
    @Test fun literalPhysicalCacheKeyIgnoresPresentationButNotStreamOrLocale() {
        val media=Media("fixture-item","fixture-source","NL | Fictional title - 2020",MediaKind.MOVIE)
        val row=VisibleCatalog(media.source,"generation-a",media.id,"MOVIE",media.title,"Fixture",
            "","",0,0,false,byteArrayOf(),releaseYear=2020,changeToken="fixture-revision")
        val item=RealLocalItem(RealSelection(media.source,"MOVIE",SearchNormalizer.normalize(media.title),2020),
            row,"example.invalid","fixture","nl-NL",null)
        assertEquals(metadataCacheKey(media,"nl-NL"),item.cacheKey)
        assertEquals(item.cacheKey,metadataCacheKey(media.copy(presentationKey="bundle",variantCount=3),"nl-NL"))
        assertNotEquals(item.cacheKey,metadataCacheKey(media.copy(id="other-stream"),"nl-NL"))
        assertNotEquals(item.cacheKey,metadataCacheKey(media.copy(source="other-source"),"nl-NL"))
        assertNotEquals(item.cacheKey,metadataCacheKey(media,"en-US"))
    }
    @Test fun validationAndExportRequireExactManualProvenanceYearTypeAndTrust() {
        val s=RealSelection("fixture-source","MOVIE","fictional title",2020)
        val row=VisibleCatalog(s.source,"generation-a","fixture-item","MOVIE","Fictional title","Fixture",
            "","",0,0,false,byteArrayOf(),releaseYear=2020,changeToken="fixture-revision")
        val match=RememberedMetadataMatch("fixture/.Service","fixture-pin","fixture","fixture-id",
            "Fictional title","MOVIE",2020,2020,"MANUAL")
        val item=RealLocalItem(s,row,"example.invalid","fixture","nl-NL",match)
        assertEquals(RealMatchStatus.READY,realMatchStatus(item,true))
        assertEquals(RealMatchStatus.MISSING,realMatchStatus(item.copy(match=null),true))
        for(origin in listOf("AUTO_TITLE","AUTO_VISUAL","DERIVED","LEGACY")){
            assertEquals(RealMatchStatus.NOT_MANUAL,realMatchStatus(item.copy(match=match.copy(origin=origin)),true))
        }
        assertEquals(RealMatchStatus.UNTRUSTED,realMatchStatus(item,false))
        assertEquals(RealMatchStatus.YEAR_OR_KIND,realMatchStatus(item.copy(match=match.copy(year=2019)),true))
        assertEquals(RealMatchStatus.YEAR_OR_KIND,realMatchStatus(item.copy(match=match.copy(sourceYear=null)),true))
        assertEquals(RealMatchStatus.YEAR_OR_KIND,realMatchStatus(item.copy(match=match.copy(kind="SERIES")),true))
        assertEquals(RealMatchStatus.INVALID_ID,realMatchStatus(item.copy(match=match.copy(externalId="bad/id")),true))
        assertFalse(item.sameRevision(item.copy(match=match.copy(origin="DERIVED"))))
    }
    @Test fun candidateIdentifierMustBeBoundedAndOpaque() {
        assertEquals("fixture-id",RealMetadataCandidate("fixture","fixture-id").externalId)
        assertTrue(runCatching{RealMetadataCandidate("fixture","bad/id")}.isFailure)
        assertTrue(runCatching{RealMetadataCandidate("fixture","x".repeat(65))}.isFailure)
    }
}
