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
    @Test fun theBestKnownCollectionOfAFilmComesFirst(){
        val x=film("x",4,votes=200);val whole=series("whole",film("a",0,votes=900),film("b",1,votes=800),x);val part=series("part",x,film("y",5,votes=600),rank=FilmSeries.UNRANKED)
        val other=series("other",film("a",0,votes=9_000_000))
        assertEquals("the votes of all films together",listOf("whole","part"),collectionsOf("x",listOf(part,other,whole)).map{it.key})
        // A part of a larger collection stays behind it, whatever is not known.
        fun FilmSeries.without(vararg refs:String)=copy(films=films.map{if(refs.isEmpty() || it.ref in refs)it.copy(votes=null) else it})
        val inside=series("a-inside",film("b",1,votes=800),x)
        for(gone in listOf(arrayOf("a"),arrayOf("b"),arrayOf("x"),arrayOf("a","b"),emptyArray()))
            assertEquals(gone.toList().toString(),listOf("whole","a-inside"),collectionsOf("x",listOf(inside.without(*gone),whole.without(*gone))).map{it.key})
        assertTrue(collectionsOf("unknown",listOf(whole,part)).isEmpty())
    }
    @Test fun anAddedFilmGetsThePlaceOfItsReleaseAndALeftOutOneStaysOut(){
        val new=film("n",9).let{it.copy(entry=it.entry.copy(year=2001,releaseDate=null))}
        val e=editedSeries(saga,listOf(new),setOf("c"))
        assertEquals(listOf("a","b","n","d"),e.films.map{it.ref});assertEquals(listOf(0,1,2,3),e.films.map{it.position});assertEquals(listOf("c"),e.removed.map{it.ref});assertEquals(setOf("n"),e.added)
        assertEquals("also in the order of the story, behind what has a place",listOf("b","a","d","n"),e.ordered(SeriesOrder.STORY).map{it.ref})
        assertEquals("the own order takes it in",listOf("d","b","n","a"),ownOrder(e.films,listOf("d","b","a")).map{it.ref})
        // The source knows it later too: once, and no longer something of the user.
        val later=editedSeries(saga,listOf(film("a",0)),emptySet());assertSame(saga,later)
        assertEquals("what the source adds is simply there",listOf("a","b","n","d","z"),editedSeries(saga.copy(films=saga.films+film("z",7)),listOf(new),setOf("c")).films.map{it.ref})
        val dated=saga.copy(films=saga.films.mapIndexed{i,f->f.copy(entry=f.entry.copy(releaseDate=i*100L))})
        assertEquals("the day decides within a year",listOf("a","b","n","c","d"),editedSeries(dated,listOf(new.copy(entry=new.entry.copy(releaseDate=150L))),emptySet()).films.map{it.ref})
    }
    @Test fun filmsOfRelatedCollectionsAreOfferedFirst(){
        val part=series("part",film("d",3),film("y",5));val other=series("other",film("q",0),film("r",1))
        assertEquals(listOf("y"),relatedFilms(saga,listOf(saga,other,part)).map{it.ref})
        assertTrue("not what was left out",relatedFilms(editedSeries(part,emptyList(),setOf("d")),listOf(series("x",film("d",3),film("y",5)))).isEmpty())
    }
    @Test fun theExtensionIsAskedOnceForWhatIsNotKnown(){
        fun ask(vararg ranks:Int,supported:Boolean=true,at:Long?=null)=SeriesSync.seriesQuestion(ranks.map{SeriesPlace("k$it",it)},supported,at,now)
        assertEquals("in none yet",false,ask());assertEquals("also at an older extension",false,ask(supported=false))
        assertEquals("known series, own collection unknown",true,ask(3));assertNull("an older extension would send the same series again",ask(3,supported=false))
        assertNull("both are known",ask(3,FilmSeries.UNRANKED));assertNull(ask(FilmSeries.UNRANKED))
        assertNull("asked this month",ask(at=now-SeriesLibrary.DAY));assertNull(ask(3,at=now-SeriesLibrary.DAY));assertEquals(true,ask(3,at=now-31*SeriesLibrary.DAY))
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
    @Test fun announcementsUseThreeCalendarMonths(){
        val today=java.time.LocalDate.of(2027,1,1)
        fun date(y:Int,m:Int,d:Int)=java.time.LocalDate.of(y,m,d).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        assertFalse(announcedRelease(date(2027,4,1),today))
        assertTrue(announcedRelease(date(2027,4,2),today))
        assertTrue(announcedRelease(date(2030,1,1),today))
        assertTrue(announcedRelease(null,today))
    }
}
