package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class SeamlessCatalogTest{
    @Test fun representativeKeySurvivesMergeSplitAndOffPageVariants(){
        val a=Media("same","one","Film (2026)",MediaKind.MOVIE)
        val b=a.copy(source="two")
        val c=a.copy(id="other")
        val before=projectSeamless(listOf(a,c,b),emptyList())
        val links=listOf(SeamlessMember("one","same","g:film",3),SeamlessMember("two","same","g:film",3))
        val after=projectSeamless(listOf(a,c,b),links)
        assertEquals(2,after.size)
        assertEquals(before.first().media.catalogKey(),after.first().media.catalogKey())
        assertEquals(3,after.first().media.variantCount)
        assertEquals(2,after.first().accessIndex)
        assertEquals(0,seamlessAnchorIndex(before,after,before.last().media.catalogKey()))
        assertEquals(3,projectSeamless(listOf(a),links).single().media.variantCount)
        val split=projectSeamless(listOf(a,c,b),emptyList())
        assertEquals(before.map{it.media.catalogKey()},split.map{it.media.catalogKey()})
        assertTrue(split.all{it.media.variantCount==1})
        assertNull(seamlessAnchorIndex(before,projectSeamless(listOf(c),emptyList()),before.first().media.catalogKey()))
    }

    @Test fun mostVisibleMemberWinsMergeAndRemainsStableWhileScrolling(){
        val a=Media("a","one","Film (2026)",MediaKind.MOVIE)
        val b=a.copy(id="b")
        val unrelated=a.copy(id="x",title="Other")
        val rows=listOf(a,unrelated,b)
        val links=listOf(SeamlessMember("one","a","g:film",2),SeamlessMember("one","b","g:film",2))
        val scores=mapOf(seamlessPhysicalKey(a) to CardVisibility(0.2,80.0),seamlessPhysicalKey(b) to CardVisibility(1.0,10.0))
        val after=projectSeamless(rows,links,scores)
        assertEquals(listOf("x","b"),after.map{it.media.id})
        assertEquals(2,after.last().media.variantCount)
        assertEquals(2,after.last().physicalIndex)
        assertEquals(2,after.last().accessIndex)
        assertEquals("a",projectSeamless(rows,links).first().media.id)
        assertEquals("b",projectSeamless(rows,links,mapOf(seamlessPhysicalKey(a) to CardVisibility(1.0,0.0)),after).last().media.id)
        val tied=mapOf(seamlessPhysicalKey(a) to CardVisibility(1.0,50.0),seamlessPhysicalKey(b) to CardVisibility(1.0,10.0))
        assertEquals("b",projectSeamless(rows,links,tied).last().media.id)
    }
    @Test fun visibilityClipsCardToActualViewport(){
        assertEquals(0.5,cardVisibility(-50,100,0,200)!!.fraction,0.001)
        assertEquals(1.0,cardVisibility(50,100,0,200)!!.fraction,0.001)
        assertNull(cardVisibility(200,100,0,200))
        assertNull(cardVisibility(0,0,0,200))
    }
}
