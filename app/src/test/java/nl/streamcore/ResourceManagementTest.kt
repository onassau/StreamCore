package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class ResourceManagementTest{
    @Test fun liveUiUsesValidatedMembershipNotTitleAndKeepsWindowOrder(){
        val a=Media("a","one","Film (2026)",MediaKind.MOVIE)
        val b=a.copy(id="b",source="two")
        val unrelated=a.copy(id="c")
        val old=a.copy(id="d",title="Film (2012)")
        val rows=listOf(a,old,b,unrelated)
        val links=listOf(PublishedMember("one","a","logical"),PublishedMember("two","b","logical"))
        val result=projectLoaded(rows,links)
        assertEquals(listOf("a","d","c"),result.map{it.media.id})
        assertEquals(2,result[0].media.variantCount)
        assertEquals(2,result[0].accessIndex)
        assertEquals(0,result[0].physicalIndex)
        assertEquals(4,projectLoaded(rows,emptyList()).size)
        assertEquals(1,projectLoaded(listOf(a),links).single().media.variantCount)
        assertEquals(2,projectLoaded(listOf(a,b),emptyList()).size)
        assertEquals(4,projectLoaded(rows,emptyList()).map{it.media.catalogKey()}.distinct().size)
    }

    @Test fun liveUiWindowExpansionAndEvictionPreservePhysicalIdentity(){
        val a=Media("same","one","Film (2026)",MediaKind.MOVIE)
        val b=a.copy(source="two")
        val unrelated=a.copy(source="three")
        val links=listOf(PublishedMember("one","same","film-group"),PublishedMember("two","same","film-group"))
        val first=projectLoaded(listOf(a,unrelated),links)
        val expanded=projectLoaded(listOf(a,unrelated,b),links)
        assertEquals(first.map{it.media.catalogKey()},expanded.map{it.media.catalogKey()})
        assertEquals(2,expanded.first().media.variantCount)
        assertEquals(2,expanded.first().accessIndex)
        val shifted=projectLoaded(listOf(unrelated,b),links)
        assertEquals(expanded.first().media.catalogKey(),shifted.last().media.catalogKey())
        assertEquals("two",shifted.last().media.source)
        assertEquals(1,shifted.last().media.variantCount)
        val invalidated=projectLoaded(listOf(a,unrelated,b),emptyList())
        assertEquals(3,invalidated.size)
        assertEquals(3,invalidated.map{it.media.catalogKey()}.distinct().size)
    }
    @Test fun estimatedBudgetBlocksExpansionAndCanBeRaised(){
        val budget=IndexBudget(25*MIB,25*MIB-100)
        assertTrue(budget.allows(100))
        assertFalse(budget.allows(101))
        budget.charge(100)
        assertFalse(budget.allows(1))
        assertTrue(IndexBudget(50*MIB,budget.used).allows(1024))
    }
}
