package nl.streamcore

import nl.streamcore.ipc.*
import org.junit.Assert.*
import org.junit.Test

class FilmSeriesTest{
    private val now=1_700_000_000_000L
    private fun key(id:String)=PhysicalCatalogKey("s",id)
    private fun film(ref:String,position:Int,story:Int?=null,available:Boolean=true,rating:Double?=7.0,votes:Int?=9000,date:Long?=1L,genres:List<String> = listOf("Avontuur"),backdrop:Boolean=true)=
        SeriesFilm(ExternalEntry(ref,"MOVIE","Film $ref","film$ref",2000+position,date,if(available)Availability.AVAILABLE else Availability.MISSING),position,story,"",rating,votes,genres,backdrop,if(available)listOf(key(ref),key("$ref-4k")) else emptyList())
    private fun series(id:String,vararg films:SeriesFilm,rank:Int=0)=FilmSeries(id,"Reeks $id","",rank,"","",films.toList())
    private val saga=series("saga",film("a",0,1),film("b",1,0),film("c",2,null,available=false),film("d",3,2))

    @Test fun releaseAndStoryOrderDifferAndUnplacedFilmsComeLast(){
        assertEquals(listOf("a","b","c","d"),saga.ordered(SeriesOrder.RELEASE).map{it.ref})
        assertEquals(listOf("b","a","d","c"),saga.ordered(SeriesOrder.STORY).map{it.ref});assertEquals(1,saga.unplaced)
        val plain=series("p",film("a",0),film("b",1))
        assertFalse(plain.hasStory);assertEquals(listOf("a","b"),plain.ordered(SeriesOrder.STORY).map{it.ref});assertEquals(0,plain.unplaced)
    }
    @Test fun theOwnOrderDecidesAndNewFilmsAppearAtTheirRelease(){
        fun own(vararg r:String)=ownOrder(saga.films,r.toList()).map{it.ref}
        assertEquals(listOf("d","c","b","a"),own("d","c","b","a"));assertEquals("gone and double films are skipped",listOf("d","a","b","c"),own("d","x","d","a"))
        assertEquals("nothing before it",listOf("a","d","b","c"),own("d","b","c"));assertEquals(listOf("a","b","c","d"),own())
        val films=ownOrder(saga.films,listOf("d","a","b","c"));assertEquals("d",seriesProgress(saga,emptySet(),SeriesOrder.OWN,now,films).next!!.ref)
        assertEquals(listOf("b","c","a"),listOf("a","b","c").moved(0,2));assertEquals(listOf("a"),listOf("a").moved(0,1));assertEquals(listOf("c","a","b"),listOf("a","b","c").moved(2,0))
    }
    @Test fun aNewFilmIsOnlySuggestedAndOnePerTime(){
        val s=seriesSuggestion(saga,null,emptySet())!!
        assertEquals("c",s.film.ref);assertEquals("after the film released before it, wherever that is in the story","b",s.after!!.ref);assertEquals(listOf("b","c","a","d"),s.result);assertFalse(s.own)
        assertNull(seriesSuggestion(saga,s.result,emptySet()));assertNull(seriesSuggestion(saga,null,setOf("c")))
        val o=seriesSuggestion(saga,listOf("d","b"),emptySet())!!;assertTrue(o.own);assertEquals("a",o.film.ref);assertNull(o.after);assertEquals(listOf("a","d","b"),o.result)
        assertNull("only years, so nothing to decide",seriesSuggestion(series("p",film("a",0),film("b",1)),null,emptySet()))
    }
    @Test fun marksOfTheIndexAreBoundedAndOptional(){
        val m=mapOf("f.x" to "0a1b");assertEquals(m,ListsCodec.revisions(ListsCodec.revisions(m)))
        for(bad in listOf("[]","{\"f.x\":\"a b\"}","{\"f x\":\"a\"}","{\"f.x\":\"${"a".repeat(65)}\"}"))assertTrue(bad,runCatching{ListsCodec.revisions(bad)}.isFailure)
    }
    @Test fun anyVersionCountsAsSeenAndNextFollowsTheChosenOrder(){
        val p=seriesProgress(saga,setOf(key("b-4k"),key("elsewhere")),SeriesOrder.STORY,now)
        assertEquals(1,p.seen);assertEquals(3,p.available);assertEquals("a",p.next!!.ref);assertFalse(p.finished);assertFalse(p.completeCatalog)
        assertEquals("3 van 4 beschikbaar · 1 gezien",p.label())
        assertEquals("b",seriesProgress(saga,emptySet(),SeriesOrder.STORY,now).next!!.ref);assertEquals("a",seriesProgress(saga,emptySet(),now=now).next!!.ref)
    }
    @Test fun announcedFilmsDoNotKeepASeriesUnfinished(){
        val s=series("x",film("a",0),film("b",1),film("c",2,available=false,date=now+1))
        val p=seriesProgress(s,setOf(key("a"),key("b")),now=now)
        assertEquals(3,p.total);assertEquals(2,p.released);assertTrue(p.finished);assertTrue(p.completeCatalog);assertEquals(1f,p.fraction);assertNull(p.next)
        val none=seriesProgress(series("y",film("a",0,available=false,date=now+1),film("b",1,available=false,date=now+1)),emptySet(),now=now)
        assertFalse(none.finished);assertFalse(none.completeCatalog);assertEquals(0f,none.fraction)
    }
    @Test fun filtersCombine(){
        val long=series("long",*Array(8){film("l$it",it,rating=6.0,votes=100)},rank=2)
        val good=series("good",film("g1",0,rating=8.5),film("g2",1,rating=8.1,genres=listOf("Drama")),rank=1)
        val missing=series("missing",film("m1",0,available=false),film("m2",1,available=false),rank=3)
        val all=listOf(long,good,missing,saga)
        fun ids(f:SeriesFilter,seen:Set<PhysicalCatalogKey> = emptySet())=filterSeries(all,seen,f,now).map{it.key}
        assertEquals(listOf("saga","good","long","missing"),ids(SeriesFilter()))
        assertEquals(listOf("saga","long"),ids(SeriesFilter(minFilms=4)));assertEquals(listOf("good"),ids(SeriesFilter(minRating=8.0)))
        assertEquals(listOf("saga","good","missing"),ids(SeriesFilter(popular=true)));assertEquals(listOf("saga","good","long"),ids(SeriesFilter(inCatalog=true)))
        assertEquals(listOf("good","long"),ids(SeriesFilter(complete=true)));assertEquals(listOf("saga"),ids(SeriesFilter(story=true)));assertEquals(listOf("good"),ids(SeriesFilter(genre="Drama")))
        val seen=setOf(key("g1"),key("g2"),key("a"))
        assertEquals(listOf("saga"),ids(SeriesFilter(watch=SeriesWatch.STARTED),seen));assertEquals(listOf("good"),ids(SeriesFilter(watch=SeriesWatch.FINISHED),seen))
        assertEquals(listOf("long","missing"),ids(SeriesFilter(watch=SeriesWatch.FRESH),seen))
        assertEquals("good",ids(SeriesFilter(sort=SeriesSort.RATING)).first());assertEquals("long",ids(SeriesFilter(sort=SeriesSort.FILMS)).first())
        assertEquals("good",ids(SeriesFilter(sort=SeriesSort.PROGRESS),seen).first());assertEquals(listOf("missing"),ids(SeriesFilter(query="film m2")))
        assertFalse(SeriesFilter(query="x",sort=SeriesSort.TITLE).active);assertTrue(SeriesFilter(popular=true).active)
    }
    @Test fun railShowsOnlySeriesWithSomethingToWatchAndDisappearsWhenEmpty(){
        assertNull(seriesRail(emptyList()));assertNull(seriesRail(listOf(series("m",film("a",0,available=false),film("b",1,available=false)))))
        val single=series("single",film("a",0),film("b",1,available=false));val rail=seriesRail(listOf(single,saga))!!
        assertEquals(listOf("saga","single"),rail.series.map{it.key});assertNull(seriesRail(listOf(saga),"onbekend"))
        val channel=CatalogRail("Kanaal",emptyList(),"c:1")
        assertEquals(listOf(SERIES_RAIL,"c:1"),arrangeRails(listOf(channel,rail),RailLayout()).map{it.key})
        assertEquals(listOf(SERIES_RAIL,"c:1"),arrangeRails(listOf(channel,rail),RailLayout(listOf("c:1"))).map{it.key})
        assertEquals(listOf("c:1",SERIES_RAIL),arrangeRails(listOf(rail,channel),RailLayout(listOf("c:1",SERIES_RAIL))).map{it.key})
        assertEquals(listOf("c:1"),arrangeRails(listOf(rail,channel),RailLayout(hidden=setOf(SERIES_RAIL))).map{it.key})
    }
    @Test fun coverAveragesAndYearsComeFromTheFilms(){
        val s=series("x",film("a",0,votes=10,rating=6.0),film("b",1,votes=50,rating=8.0),film("c",2,available=false,votes=900,rating=null),film("d",3,votes=99,backdrop=false,rating=null))
        assertEquals("b",s.cover!!.ref);assertEquals(7.0,s.average!!,.001);assertEquals("2000–2003",s.years)
        assertNull(series("n",film("a",0,rating=null),film("b",1,rating=null)).average)
    }
    @Test fun backFromACollectionLeadsToTheOverviewAndThenHome(){
        for(r in listOf(DiscoveryRoute.SeriesOverview,DiscoveryRoute.Series("abc")))assertEquals(r,DiscoveryRoute.decode(r.encode()))
        val n=DiscoveryNavigator();n.open(MediaKind.MOVIE,DiscoveryRoute.SeriesOverview);n.push(DiscoveryRoute.Series("abc"))
        n.back();assertEquals(DiscoveryRoute.SeriesOverview,n.route);n.back();assertFalse(n.isOpen)
        n.open(MediaKind.MOVIE,DiscoveryRoute.Series("abc"));n.back();assertFalse("Opened from the rail, so back is the rail",n.isOpen)
    }
    @Test fun hoursAreReadable(){assertEquals("45 min",hours(45));assertEquals("2 u",hours(120));assertEquals("19 u 38 min",hours(1178))}

    @Test fun wireRejectsAStoryOrderThatDoesNotMatchItsFilms(){
        fun item(id:String,kind:String="MOVIE")=ExternalListItem("synthetic",id,kind,"Film $id",null,2000,"2000-01-01")
        val s=ExternalSeries("f.x","Reeks","",listOf(item("1"),item("2")),listOf(ExternalMoment("2","1942"),ExternalMoment("1")),"Toelichting",true,"Bron")
        assertEquals(s,ListsCodec.series(ListsCodec.series(s)))
        for(bad in listOf(s.copy(timeline=listOf(ExternalMoment("3"))),s.copy(timeline=listOf(ExternalMoment("1"),ExternalMoment("1"))),s.copy(items=listOf(item("1"),item("1"))),s.copy(items=listOf(item("1"),item("2","SERIES")))))assertFalse(bad.valid())
        val index=listOf(ExternalSeriesRef("f.x","Reeks"));assertEquals(index,ListsCodec.seriesIndex(ListsCodec.seriesIndex(index)))
    }
}
