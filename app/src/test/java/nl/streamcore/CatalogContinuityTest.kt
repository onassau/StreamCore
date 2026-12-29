package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class CatalogContinuityTest{
    private fun row(id:String,key:String="s:$id",count:Int=1)=CatalogRailRow("one","g",id,"Film $id","Studio",null,key,count)
    private val scope=CatalogBrowseScope(listOf("one"),MediaKind.MOVIE,BrowseChoice(),"harry",null,Long.MAX_VALUE,null)

    @Test fun onlyWhatTheUserAskedForStartsAListOver(){
        val asked=scope.request()
        assertEquals("Titles found under another name",asked,scope.copy(searchAliasKeys="MOVIE:1,").request())
        assertEquals("Resolved filters",asked,scope.copy(metadataKeys="a,b",watchTokens="x").request())
        assertEquals("The next minute",asked,scope.copy(after=5L,before=9L).request())
        assertNotEquals(asked,scope.copy(search="harry p").request())
        assertNotEquals(asked,scope.copy(sources=listOf("two")).request())
        assertNotEquals(asked,scope.copy(choice=BrowseChoice(favorites=true)).request())
        assertNotEquals(asked,scope.copy(watchMode=1).request())
    }
    @Test fun aBundleThatIsComparedAgainStaysTogether(){
        val hold=BundleHold(100);val bundled=listOf(row("a","g:x",2),row("b","g:x",2),row("c"))
        assertSame("A first read has nothing to keep",bundled,hold.rows(null,bundled,0))
        val apart=listOf(row("a"),row("b"),row("c"))
        assertEquals(bundled,hold.rows(bundled,apart,10))
        assertEquals("Still within the time",bundled,hold.rows(bundled,apart,100))
        assertSame("Really apart",apart,hold.rows(bundled,apart,110))
        assertSame("And that stays so",apart,hold.rows(apart,apart,120))
    }
    @Test fun aNewBundleIsShownAtOnceAndEveryLossHasItsOwnTime(){
        val hold=BundleHold(100);val apart=listOf(row("a"),row("b"))
        val bundled=listOf(row("a","g:x",2),row("b","g:x",2))
        assertSame(bundled,hold.rows(apart,bundled,0))
        assertEquals(bundled,hold.rows(bundled,apart,10))
        assertSame("Compared again in time",bundled,hold.rows(bundled,bundled,20))
        assertEquals("A later loss starts counting anew",bundled,hold.rows(bundled,apart,115))
        val other=listOf(row("a","g:y",3),row("b","g:y",3))
        assertSame("Another bundle is not a loss",other,hold.rows(bundled,other,116))
    }
    @Test fun aPartOfABundleKeepsTheNumberOfTheWhole(){
        val shown=listOf(row("a","g:x",3),row("b","g:x",3),row("c","g:x",3))
        assertEquals(shown,BundleHold(100).rows(shown,listOf(row("a","g:x",2),row("b","g:x",2),row("c")),0))
    }
    @Test fun aFlatListKeepsOnlyTheBundlesOfTitlesItStillHolds(){
        val hold=BundleHold(100);val x=listOf(SeamlessMember("one","a","g:x",2),SeamlessMember("one","b","g:x",2))
        val loaded=setOf(PhysicalCatalogKey("one","a"),PhysicalCatalogKey("one","b"))
        assertEquals(x.toSet(),hold.members(x,emptyList(),loaded,0).toSet())
        assertEquals(listOf(x[0]),hold.members(x,emptyList(),setOf(PhysicalCatalogKey("one","a")),10))
        assertTrue(hold.members(x,emptyList(),loaded,500).size<2)
        assertSame(x,hold.members(emptyList(),x,loaded,510))
    }
    @Test fun aCardKeepsItsPlaceWhenItBecomesABundle(){
        assertEquals(CollectionEntry(row("a"),null).place,CollectionEntry(row("a","g:x",3),null).place)
        assertNotEquals(CollectionEntry(row("a"),null).place,CollectionEntry(row("b"),null).place)
    }
    @Test fun refreshingStaysASmallPartOfTheTime(){
        assertEquals(600L,railSettleDelay(20))
        assertEquals(8_000L,railSettleDelay(2_000))
        for(read in listOf(10L,900L,5_000L,40_000L))assertTrue(railSettleDelay(read)<=railRefreshDelay(read))
    }
}
