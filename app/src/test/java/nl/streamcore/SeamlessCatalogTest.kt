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
}
