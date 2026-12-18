package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class CatalogReturnAnchorTest{
    @Test fun returnUsesKeyOrSurvivingGroupBeforeIndexFallback(){
        val a=Media("a","one","Film (2026)",MediaKind.MOVIE)
        val b=a.copy(id="b")
        val c=a.copy(id="c",title="Other")
        val before=projectSeamless(listOf(c,a,b),emptyList())
        val anchor=CatalogReturnAnchor(before.last().media.catalogKey(),2,35,CatalogLayout.GRID,before)
        val links=listOf(SeamlessMember("one","a","g:film",2),SeamlessMember("one","b","g:film",2))
        val after=projectSeamless(listOf(c,a,b),links)
        assertEquals(1,resolveReturnAnchor(anchor,after,emptyList(),after.size))
        assertEquals(0,resolveReturnAnchor(anchor,projectSeamless(listOf(c),emptyList()),emptyList(),1))
    }
}
