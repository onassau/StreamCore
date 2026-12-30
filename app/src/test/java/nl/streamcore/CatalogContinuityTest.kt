package nl.streamcore

import androidx.paging.PagingConfig
import androidx.paging.PagingSource
import androidx.paging.PagingState
import org.junit.Assert.*
import org.junit.Test

class CatalogContinuityTest{
    private fun row(id:String,key:String="s:$id",count:Int=1)=CatalogRailRow("one","g",id,"Film $id","Studio",null,key,count)
    private val scope=CatalogBrowseScope(listOf("one"),MediaKind.MOVIE,BrowseChoice(),"harry",null,Long.MAX_VALUE,null)

    @Test fun onlyWhatTheUserAskedForStartsAListOver(){
        val asked=scope.request()
        assertEquals("Titles found under another name",asked,scope.copy(searchAliasKeys=KeyList.of("MOVIE:1")).request())
        assertEquals("Resolved filters",asked,scope.copy(metadataKeys=KeyList.of("a","b"),watchTokens="x").request())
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
    @Test fun newBundlesJoinInTheRowsThatWereRead(){
        fun member(id:String,bundle:String)=PublishedMember("one",id,bundle)
        val rows=listOf(row("a"),row("b","g:x",3),row("c"),row("d","g:old",2),row("e","g:old",2))
        assertSame("Nothing new",rows,withNewBundles(rows,emptyList()))
        assertSame("Already together, or not in this list",rows,withNewBundles(rows,listOf(member("b","x"),member("other","x"))))
        assertEquals("One version of x is outside this list and still counts",
            listOf(row("a","g:x",4),row("b","g:x",4),row("c"),row("d","g:old",2),row("e","g:old",2)),withNewBundles(rows,listOf(member("a","x"),member("b","x"))))
        assertEquals("From one bundle to a new one",
            listOf(row("a"),row("b","g:x",3),row("c","g:y",2),row("d","g:y",2),row("e","g:old",1)),withNewBundles(rows,listOf(member("c","y"),member("d","y"))))
    }
    @Test fun newBundlesJoinInAFlatList(){
        fun key(id:String)=PhysicalCatalogKey("one",id)
        fun member(id:String,bundle:String)=PublishedMember("one",id,bundle)
        fun link(id:String,bundle:String,count:Int)=SeamlessMember("one",id,"g:$bundle",count)
        val loaded=listOf("a","b","c","d").map(::key)
        assertTrue("Matched, but alone",withNewMembers(emptyList(),loaded,listOf(member("a","x"))).isEmpty())
        assertEquals(listOf(link("a","x",2),link("c","x",2)),withNewMembers(emptyList(),loaded,listOf(member("a","x"),member("c","x"))))
        val links=listOf(link("a","x",3))
        assertEquals("Two versions of x are not loaded and still count",listOf(link("a","x",4),link("b","x",4)),withNewMembers(links,loaded,listOf(member("a","x"),member("b","x"))))
        assertSame("Nothing new",links,withNewMembers(links,loaded,listOf(member("a","x"),member("d","y"),member("gone","x"))))
        assertSame("While it is compared again",links,withNewMembers(links,loaded,emptyList()))
    }
    @Test fun aFlatListKeepsOnlyTheBundlesOfTitlesItStillHolds(){
        val hold=BundleHold(100);val x=listOf(SeamlessMember("one","a","g:x",2),SeamlessMember("one","b","g:x",2))
        val loaded=setOf(PhysicalCatalogKey("one","a"),PhysicalCatalogKey("one","b"))
        assertEquals(x.toSet(),hold.members(x,emptyList(),loaded,0).toSet())
        assertEquals(listOf(x[0]),hold.members(x,emptyList(),setOf(PhysicalCatalogKey("one","a")),10))
        assertTrue(hold.members(x,emptyList(),loaded,500).size<2)
        assertSame(x,hold.members(emptyList(),x,loaded,510))
    }
    @Test fun aListThatGroupsItsOwnTitlesKeepsABundleWhileItIsCompared(){
        val hold=BundleHold(100);val a=PhysicalCatalogKey("one","a");val b=PhysicalCatalogKey("one","b")
        val together=mapOf<PhysicalCatalogKey,String?>(a to "x",b to "x");val apart=mapOf<PhysicalCatalogKey,String?>(a to null,b to null)
        assertSame(together,hold.bundles(emptyMap(),together,0))
        assertEquals(together,hold.bundles(together,apart,10))
        assertEquals("A title that left is not brought back",mapOf<PhysicalCatalogKey,String?>(b to "x"),hold.bundles(together,mapOf(b to null),20))
        assertEquals("And b is really apart by now",together+(b to null),hold.bundles(together,apart,115))
    }
    @Test fun aLongListIsReadAgainFromThePlaceOnScreen(){
        val source=object:PagingSource<Int,String>(){
            override suspend fun load(params:LoadParams<Int>):LoadResult<Int,String> =LoadResult.Page(emptyList(),null,null)
            override fun getRefreshKey(state:PagingState<Int,String>):Int?=null
        }.inPlace()
        fun page(from:Int)=PagingSource.LoadResult.Page(List(40){"t${from+it}"},from-40,from+40,from,1000)
        val config=PagingConfig(pageSize=40,initialLoadSize=40,enablePlaceholders=false,maxSize=160)
        fun key(pages:List<PagingSource.LoadResult.Page<Int,String>>,anchor:Int?)=source.getRefreshKey(PagingState(pages,anchor,config,0))
        assertEquals("Row 330 was on screen",310,key(listOf(page(280),page(320)),50))
        assertEquals(0,key(listOf(page(0)),10));assertNull(key(emptyList(),null))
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
    @Test fun aCardAtTheTopOfTheScreenLeavesBeforeItArrives(){
        val old=mapOf("here" to listOf("a"),"maybe" to listOf("b","c","d"))
        fun stay(next:Map<String,List<String>>,first:Any?)=cardsThatStay(old,next,first){it}
        val next=mapOf("here" to listOf("a","b"),"maybe" to listOf("c","d"))
        assertEquals(mapOf("here" to listOf("a"),"maybe" to listOf("c","d")),stay(next,"b"))
        assertNull("The page holds on to a card that stays",stay(next,"c"));assertNull("Or to a title",stay(next,"title:maybe"));assertNull(stay(next,null))
        assertNull("New cards push nothing away",stay(mapOf("here" to listOf("a","new"),"maybe" to listOf("b","c","d")),"b"))
        assertEquals("A group that is empty goes along",mapOf("here" to listOf("a")),stay(mapOf("here" to listOf("a","b","c","d")),"b"))
    }
    @Test fun titlesAreGroupedByWhatIsKnown(){
        val t=nl.streamcore.ipc.PersonTitle("1","MOVIE","Film",null,2000,null,null,emptyList())
        fun group(state:Availability,released:Long?)=workGroup(WorkEntry(t,"r",state,released),100L)
        assertEquals(WorkGroup.HERE,group(Availability.AVAILABLE,null));assertEquals(WorkGroup.POSSIBLE,group(Availability.POSSIBLE,200L))
        assertEquals(WorkGroup.REST,group(Availability.MISSING,100L));assertEquals(WorkGroup.COMING,group(Availability.SOON,200L));assertEquals(WorkGroup.COMING,group(Availability.MISSING,null))
    }
}
