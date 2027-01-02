package nl.streamcore

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class CardEngineTest{
    @Test fun matchingCanonicalCardCountsEveryEligiblePeerWithoutShowingAnotherCard()=runBlocking{
        val a=RailProjectionRow("s","g","1","Harbor Lights","Studio",null,"g:canonical:test",true)
        val rows=listOf(a,a.copy(id="2",source="t",title="Havenlichten",matched=false),
            a.copy(id="3",presentationKey="s:3",matched=true),a.copy(id="4",presentationKey="s:4",matched=false))
        val cards=publishedCards(rows)
        val locators=collapseRailProjection(rows)
        assertEquals(locators.distinctBy{it.presentationKey},cards.map{it.locator})
        assertEquals(listOf(2,1),cards.map{it.locator.variantCount})
        assertEquals(listOf(PhysicalCatalogKey("s","1"),PhysicalCatalogKey("t","2")),cards.first().versions)
        val search=catalogSearchGroup("Harbor",SearchKind.MOVIE,locators)
        assertEquals(cards.size,search.total)
        assertEquals(cards.associate{it.key to it.locator.variantCount},search.hits.associate{(it as SearchHit.Title).row.presentationKey to it.row.variantCount})
        val rails=buildCatalogRails(locators,emptyList(),emptyMap(),"MOVIE")
        assertEquals(cards.associate{it.key to it.locator.variantCount},rails.channels.single().cards.associate{it.presentationKey to it.variantCount})
    }
}
