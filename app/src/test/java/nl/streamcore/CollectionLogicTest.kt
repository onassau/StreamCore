package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class CollectionLogicTest{
    private fun row(id:String,key:String=id,category:String="NL | Studio",title:String="Film $id",source:String="s")=CatalogRailRow(source,"g",id,title,category,null,key,1)
    private fun title(ref:String,state:Availability=Availability.AVAILABLE,kind:String="MOVIE",year:Int?=2000)=ExternalEntry(ref,kind,"Titel $ref","titel$ref",year,null,state)
    private fun rows(vararg r:CatalogRailRow,seen:Set<PhysicalCatalogKey> = emptySet())=CollectionRows(r.toList(),buildCatalogRails(r.toList(),parseGenreRules(defaultGenreRulesText)!!,emptyMap(),"MOVIE"),"MOVIE",seen)
    private fun external(key:String="list")=CollectionSource(CollectionSourceType.EXTERNAL,key,"Lijst")
    private fun channel(label:String)=CollectionSource(CollectionSourceType.CHANNEL,label,label)
    private fun data(d:MediaCollection,titles:List<ExternalEntry>,links:Map<String,List<PhysicalCatalogKey>> = emptyMap())=CollectionData(d,mapOf("list" to titles),links)
    private val a=PhysicalCatalogKey("s","a")

    @Test fun listAndLocalSourceBecomeOneOrderedCollectionWithoutDuplicates(){
        val d=MediaCollection("c","Mix",listOf(external(),channel("Studio")))
        val list=listOf(title("2",Availability.MISSING),title("1"),title("3",Availability.POSSIBLE))
        val entries=collectionEntries(data(d,list,mapOf("1" to listOf(PhysicalCatalogKey("s","a2")))),rows(row("a","bundle"),row("a2","bundle"),row("b")))
        assertEquals(listOf("x:2","bundle","x:3","b"),entries.map{it.key})
        // Any version of the bundle leads to the same card.
        assertEquals("a",entries[1].row!!.id)
        assertEquals(CollectionCount(4,2,1,true),collectionCount(entries,true))
        assertEquals("2 van 4 beschikbaar",collectionCount(entries,true).label())
        assertEquals(listOf("bundle","b"),collectionEntries(data(d,list,mapOf("1" to listOf(a))),rows(row("a","bundle"),row("b")),AvailabilityFilter.AVAILABLE).map{it.key})
        assertEquals(listOf("x:2","x:3"),collectionEntries(data(d,list,mapOf("1" to listOf(a))),rows(row("a","bundle"),row("b")),AvailabilityFilter.UNAVAILABLE).map{it.key})
    }
    @Test fun titleOutsideTheActiveFiltersIsNotCalledUnavailable(){
        val d=MediaCollection("c","Mix",listOf(external()))
        assertTrue(collectionEntries(data(d,listOf(title("1")),mapOf("1" to listOf(PhysicalCatalogKey("s","filtered")))),rows(row("b"))).isEmpty())
    }
    @Test fun otherKindAndSeenTitlesStayOut(){
        val d=MediaCollection("c","Mix",listOf(external(),channel("Studio")),hideSeen=true)
        val entries=collectionEntries(data(d,listOf(title("9",Availability.MISSING,"SERIES"))),rows(row("a"),row("b"),seen=setOf(a)))
        assertEquals(listOf("b"),entries.map{it.key})
    }
    @Test fun sortingKeepsTheSourceOrderAsDefault(){
        val list=listOf(title("b",Availability.MISSING,year=1990),title("a",Availability.MISSING,year=null),title("c",Availability.MISSING,year=2010))
        fun order(s:CollectionSort)=collectionEntries(data(MediaCollection("c","x",listOf(external()),sort=s),list),rows()).map{it.title!!.ref}
        assertEquals(listOf("b","a","c"),order(CollectionSort.SOURCE));assertEquals(listOf("a","b","c"),order(CollectionSort.TITLE))
        assertEquals(listOf("c","b","a"),order(CollectionSort.YEAR_NEW));assertEquals(listOf("b","c","a"),order(CollectionSort.YEAR_OLD))
    }
    @Test fun definitionsAreBounded(){
        val ok=MediaCollection("c","Naam",listOf(external()));assertTrue(ok.valid())
        assertFalse(ok.copy(name=" ").valid());assertFalse(ok.copy(sources=emptyList()).valid());assertFalse(ok.copy(sources=listOf(external(),external())).valid())
        assertFalse(ok.copy(refreshHours=1).valid());assertFalse(ok.copy(sources=List(21){channel("k$it")}).valid())
        assertTrue(ok.copy(sources=listOf(CollectionSource(CollectionSourceType.WATCHLIST,"","Watchlist"))).valid())
    }

    @Test fun linksFollowUserThenAcceptedIdentityThenTitleAndYear(){
        val c=ExternalCandidate("s","a","film",2000);val keys=setOf("film","movie")
        assertEquals(LinkBasis.CONFIRMED,externalLink(keys,2000,c))
        assertEquals(LinkBasis.CONFIRMED,externalLink(keys,2000,c.copy(identityTitle="movie")))
        assertEquals(LinkBasis.POSSIBLE,externalLink(keys,2000,c,ambiguous=true))
        assertEquals(LinkBasis.POSSIBLE,externalLink(keys,2001,c));assertEquals(LinkBasis.POSSIBLE,externalLink(keys,null,c));assertEquals(LinkBasis.NONE,externalLink(keys,2002,c))
        assertEquals(LinkBasis.NONE,externalLink(keys,2000,c.copy(identityTitle="other")))
        assertEquals(LinkBasis.CONFIRMED,externalLink(keys,1950,c.copy(identityTitle="other",same=true)))
        assertEquals(LinkBasis.NONE,externalLink(keys,2000,c.copy(different=true)));assertEquals(LinkBasis.NONE,externalLink(keys,2000,c.copy(rejectedPeer=true)))
        assertEquals(LinkBasis.NONE,externalLink(keys,2000,c.copy(same=true,decision="REJECT")))
        assertEquals(LinkBasis.CONFIRMED,externalLink(keys,2000,c.copy(different=true,decision="CONFIRM")))
    }
    @Test fun statesExplainWhyNothingCanBePlayed(){
        assertEquals(Availability.AVAILABLE,externalState(listOf(LinkBasis.POSSIBLE,LinkBasis.CONFIRMED),false,null,10))
        assertEquals(Availability.POSSIBLE,externalState(listOf(LinkBasis.POSSIBLE),true,20,10))
        assertEquals(Availability.REMOVED,externalState(emptyList(),true,20,10));assertEquals(Availability.SOON,externalState(emptyList(),false,20,10))
        assertEquals(Availability.MISSING,externalState(emptyList(),false,5,10));assertNull(releaseMillis("nope"));assertEquals(86_400_000L,releaseMillis("1970-01-02"))
    }

    @Test fun railsOfEveryOriginShareOneOrder(){
        val c=MediaCollection("1","Mijn lijst",listOf(external()))
        val rails=listOf(CatalogRail("Studio",emptyList(),"c:Studio"),CatalogRail("Kanaal",emptyList(),"c:Kanaal"),CatalogRail(c.name,emptyList(),"x:1",c))
        assertEquals(listOf("x:1","c:Studio","c:Kanaal"),arrangeRails(rails,RailLayout()).map{it.key})
        val layout=RailLayout(listOf("c:Studio","x:1","c:Kanaal"),setOf("c:Kanaal"))
        assertEquals(listOf("c:Studio","x:1"),arrangeRails(rails,layout).map{it.key});assertEquals(3,arrangeRails(rails,layout,true).size)
        assertEquals(layout,parseRailLayout(formatRailLayout(layout)));assertEquals(RailLayout(),parseRailLayout("garbage\n\n?x"))
        // A new provider category does not push itself between placed rails; a new collection is visible at once.
        val later=rails+CatalogRail("Nieuw",emptyList(),"c:Nieuw")+CatalogRail("Tweede",emptyList(),"x:2",c.copy(id="2"))
        assertEquals(listOf("x:2","c:Studio","x:1","c:Nieuw"),arrangeRails(later,layout).map{it.key})
    }
    @Test fun railShowsPlayableTitlesFirstAndCountsTheWholeList(){
        val d=MediaCollection("1","Lijst",listOf(external()));val list=listOf(title("1",Availability.MISSING),title("2"),title("3",Availability.SOON))
        val rail=collectionRails(listOf(data(d,list,mapOf("2" to listOf(a)))),rows(row("a"))).single()
        assertEquals("1 van 3 beschikbaar",rail.count!!.label());assertEquals(3,rail.entries.size);assertEquals(listOf("a"),railEntries(rail).map{it.key})
        assertTrue(collectionRails(listOf(data(d.copy(visible=false),list)),rows(row("a"))).isEmpty())
        assertTrue(collectionRails(listOf(data(d,emptyList())),rows(row("a"))).isEmpty());assertEquals(1,collectionRails(listOf(data(d,emptyList())),rows(row("a")),includeEmpty=true).size)
    }
    @Test fun routesSurviveProcessRecreation(){
        for(r in listOf(DiscoveryRoute.Home,DiscoveryRoute.Rail("c:NL | X"),DiscoveryRoute.Lists,DiscoveryRoute.ListPreview("k"),DiscoveryRoute.Edit(null),DiscoveryRoute.Edit("a","b"),DiscoveryRoute.Watchlist,DiscoveryRoute.SwipeSetup(emptyList()),DiscoveryRoute.SwipeSetup(listOf("x:1","g:Drama"),true),DiscoveryRoute.Swipe("s")))
            assertEquals(r,DiscoveryRoute.decode(r.encode()))
    }
    /** Synthetic scale: many lists over one large catalog use the same prepared rows. */
    @Test fun manyListsOverALargeCatalogStayFast(){
        val all=(0 until 40_000).map{row("i$it","k${it/2}","NL | Group ${it%100}")}
        val index=rows(*all.toTypedArray())
        val lists=(0 until 40).map{n->
            val titles=(0 until 500).map{title("$n-$it",if(it%2==0)Availability.AVAILABLE else Availability.MISSING)}
            data(MediaCollection("$n","L$n",listOf(external())),titles,titles.filter{it.state==Availability.AVAILABLE}.associate{it.ref to listOf(PhysicalCatalogKey("s","i${it.ref.substringAfter('-').toInt()*7}"))})
        }
        collectionRails(lists.take(2),index)
        val started=System.nanoTime();val rails=collectionRails(lists,index);val ms=(System.nanoTime()-started)/1_000_000
        assertEquals(40,rails.size);assertEquals("250 van 500 beschikbaar",rails[0].count!!.label());assertTrue("$ms ms",ms<1500)
    }
}
