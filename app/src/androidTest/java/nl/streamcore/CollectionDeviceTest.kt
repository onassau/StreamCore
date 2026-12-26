package nl.streamcore

import android.content.ComponentName
import android.os.SystemClock
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import nl.streamcore.ipc.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.spec.SecretKeySpec
import nl.streamcore.ipc.MetadataWire as W

/** Real databases, synthetic lists and catalogs, no network. */
@RunWith(AndroidJUnit4::class)
class CollectionDeviceTest{
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
    private val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
    private val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
    private var now=1_000_000_000_000L
    private val engine=CollectionEngine(db,md,crypto,{listOf("s","t")}){now}
    @After fun close(){db.close();md.close()}

    private fun film(id:String,title:String,source:String="s")=Media(id,source,title,MediaKind.MOVIE,url="https://stream.invalid/secret/$id",group="NL | Films")
    private suspend fun catalog(vararg films:Media,source:String="s",generation:String="g1"){
        db.catalog().insert(films.map{crypto.row(it,generation)});db.catalog().activate(ActiveCatalog(source,"MOVIE",generation))
    }
    private fun item(id:String,title:String,year:Int?=2000,original:String?=null,released:String?=year?.let{"$it-05-01"})=ExternalListItem("synthetic",id,"MOVIE",title,original,year,released)
    private suspend fun list(id:String,vararg items:ExternalListItem):CollectionSource{
        val source=engine.remember("ext",ExternalListInfo("lists",id,"Lijst $id","",ListKind.LIST),"Bron","nl-NL")
        engine.publish(source.value,items.toList(),items.size,true);return source
    }
    private suspend fun state(item:ExternalListItem)=engine.title(engine.ref(item))!!.state

    @Test fun importUpdatesAvailabilityWithoutReadingTheListAgain()=runBlocking{
        val a=item("1","Voorbeeldfilm");val b=item("2","Andere film",2001);val c=item("3","Toekomst",2099)
        catalog(film("a","NL | Voorbeeldfilm (2000)"))
        val source=list("x",a,b,c);val fetched=db.collections().list(source.value)!!.fetchedAt
        assertEquals(listOf(Availability.AVAILABLE,Availability.MISSING,Availability.SOON),listOf(state(a),state(b),state(c)))
        now+=1000
        catalog(film("a2","Voorbeeldfilm (2000)"),film("b","EN | Andere film (2001)"),generation="g2")
        assertEquals(1,engine.resolveAll())
        assertEquals(Availability.AVAILABLE,state(b));assertEquals(listOf("a2"),engine.links(engine.ref(a)).map{it.row.id})
        assertEquals(fetched,db.collections().list(source.value)!!.fetchedAt)
        assertEquals("Nothing changed, so nothing is written",0,engine.resolveAll())
        catalog(film("b","Andere film (2001)"),generation="g3");engine.resolveAll()
        assertEquals(Availability.REMOVED,state(a))
    }
    @Test fun oneTitleInManyListsAndSourcesStaysOneBundle()=runBlocking{
        catalog(film("a","Voorbeeldfilm (2000)"),film("b","Example (2000)"));catalog(film("a","Voorbeeldfilm (2000)","t"),source="t")
        val t=item("1","Voorbeeldfilm",original="Example")
        val sources=listOf(list("x",t),list("y",t,item("2","Weg")));val c=engine.save("local",MediaCollection("","Mix",sources))
        assertEquals(2,db.collections().titleCount());assertEquals(3,engine.links(engine.ref(t)).size)
        val rows=listOf("s" to "a","t" to "a","s" to "b").map{(s,id)->CatalogRailRow(s,"g1",id,"Voorbeeldfilm","NL",null,"bundle",3)}
        val data=engine.data("local",listOf(c)).single();val index=CollectionRows(rows,CatalogRailIndex(emptyList(),emptyList(),rows),"MOVIE")
        assertEquals(listOf("bundle","x:"+engine.ref(item("2","Weg"))),collectionEntries(data,index).map{it.key})
        // Only references were stored: the catalog itself did not grow.
        assertEquals(3,db.catalog().counts().first().sumOf{it.count})
    }
    @Test fun decisionsOfTheUserSurviveRefreshAndImport()=runBlocking{
        val wrong=item("1","Voorbeeldfilm");val near=item("2","Bijna",2005);catalog(film("a","Voorbeeldfilm (2000)"),film("n","Bijna (2006)"));list("x",wrong,near)
        assertEquals(Availability.POSSIBLE,state(near))
        engine.decide(engine.ref(wrong),engine.links(engine.ref(wrong)).single().row,false);engine.decide(engine.ref(near),engine.links(engine.ref(near)).single().row,true)
        assertNotEquals(Availability.AVAILABLE,state(wrong));assertEquals(Availability.AVAILABLE,state(near))
        list("x",wrong,near);catalog(film("a","Voorbeeldfilm (2000)"),film("n","Bijna (2006)"),generation="g2");engine.resolveAll()
        assertNotEquals(Availability.AVAILABLE,state(wrong));assertEquals(Availability.AVAILABLE,state(near))
        // The provider reuses the number for another film: the confirmation does not move along.
        catalog(film("a","Voorbeeldfilm (2000)"),film("n","Iets heel anders (1999)"),generation="g3");engine.resolveAll()
        assertEquals(Availability.REMOVED,state(near))
    }
    @Test fun acceptedMatchIsReusedUnderAnyTitle()=runBlocking{
        val m=film("a","Totaal andere titel (2000)");catalog(m,film("b","Voorbeeldfilm (2000)"))
        val pinned=ExtensionChoice(ComponentName("fixture","fixture.Service"),"pin","fixture");val cache=MetadataCache(md,crypto,db)
        suspend fun match(media:Media,id:String,title:String){
            val record=MetadataRecord("synthetic",id,title,"MOVIE",2000,"",null,null);val l=MetadataFilterIdentity.from(media)
            assertTrue(cache.save(l.key("nl-NL"),record,identity=l,language="nl-NL",match=RememberedMetadataMatch.from(pinned,record,2000,"MANUAL")))
        }
        match(m,"1","Totaal andere titel");match(film("b","Voorbeeldfilm (2000)"),"9","Voorbeeldfilm")
        val t=item("1","Voorbeeldfilm");list("x",t)
        // The stored identity wins from an equal title that is known to be another work.
        assertEquals(listOf("a"),engine.links(engine.ref(t)).filter{it.confirmed}.map{it.row.id})
        // Matches made before links existed are found once more.
        md.openHelper.writableDatabase.execSQL("DELETE FROM metadata_link");engine.resolveAll()
        assertEquals(0,md.links().unlinked().size);assertEquals(listOf("a"),engine.links(engine.ref(t)).filter{it.confirmed}.map{it.row.id})
    }
    @Test fun profilesKeepTheirOwnCollectionsAndDeletingRemovesNoMedia()=runBlocking{
        catalog(film("a","Voorbeeldfilm (2000)"));val t=item("1","Voorbeeldfilm");val source=list("x",t)
        val mine=engine.save("one",MediaCollection("","Mijn",listOf(source)));engine.save("two",MediaCollection("","Jouw",listOf(source)))
        assertEquals(listOf("Mijn"),engine.collections("one").map{it.name})
        assertTrue(runCatching{engine.save("two",mine.copy(name="Gekaapt"))}.isFailure)
        engine.delete("two",mine.id);assertEquals(1,engine.collections("one").size)
        engine.delete("one",mine.id);now+=2*86_400_000L;engine.prune()
        assertNotNull(db.collections().list(source.value)) // still used by the other profile
        engine.delete("two",engine.collections("two").single().id);engine.prune()
        assertNull(db.collections().list(source.value));assertEquals(0,db.collections().titleCount())
        assertEquals(1,db.catalog().counts().first().single().count)
    }
    @Test fun watchlistReportsATitleOnce()=runBlocking{
        val t=item("1","Voorbeeldfilm");val ref=engine.keep(t);engine.watch("one",ref,true)
        assertTrue(db.collections().newlyAvailable().isEmpty())
        catalog(film("a","Voorbeeldfilm (2000)"));engine.resolveAll();assertEquals(listOf(ref),db.collections().newlyAvailable().map{it.ref})
        db.collections().notified("one",ref,now);db.collections().rearm();assertTrue(db.collections().newlyAvailable().isEmpty())
        // Gone and back again is news again. The title outlives every list because it is on a watchlist.
        catalog(film("z","Iets anders"),generation="g2");engine.resolveAll();db.collections().rearm();engine.prune()
        catalog(film("a","Voorbeeldfilm (2000)"),generation="g3");engine.resolveAll();assertEquals(1,db.collections().newlyAvailable().size)
        engine.watch("one",ref,false);engine.prune();assertNull(engine.title(ref))
    }
    @Test fun dueFollowsTheShortestIntervalAndBacksOff()=runBlocking{
        val source=list("x",item("1","A"));val dao=db.collections();val c=engine.save("one",MediaCollection("","Dag",listOf(source),refreshHours=24));engine.save("two",MediaCollection("","Week",listOf(source),refreshHours=168))
        assertNull(dao.due(now,1000));now+=25*3_600_000L;assertEquals(source.value,dao.due(now,1000)!!.key)
        dao.attempted(source.value,now,"Niet bereikbaar");assertNull(dao.due(now+500,1000));assertNotNull(dao.due(now+1500,1000))
        assertEquals("Contents stay after a failure",1,dao.entries(source.value).size)
        engine.save("one",c.copy(refreshHours=0));assertNull(dao.due(now+1500,1000))
    }
    @Test fun swipeSessionSurvivesAndBelongsToOneProfile()=runBlocking{
        val store=SwipeStore(db,crypto){now++};val people=listOf(SwipeParticipant("p:a","Paul"),SwipeParticipant("g:b","Gast"))
        val s=store.create("one","Avond",people,listOf("x","y").map{SwipeCandidate(it,"MOVIE",it,null,PhysicalCatalogKey("s",it))})
        store.vote(s.id,"p:a","x",1);store.vote(s.id,"g:b","x",1);store.vote(s.id,"p:a","y",-1);store.vote(s.id,"g:b","y",0)
        val read=SwipeStore(db,crypto).session("one",s.id)!!
        assertTrue(read.finished);assertEquals(listOf("x"),read.matches().map{it.subject});assertEquals(people,read.participants)
        assertNull(store.session("two",s.id));assertEquals(setOf("x","y"),store.rated("one",listOf("p:a")));assertEquals(setOf("x"),store.rated("one",listOf("g:b")));assertTrue(store.rated("two",listOf("p:a")).isEmpty())
        val raw=db.openHelper.readableDatabase.query("SELECT sealed FROM swipe_session").use{it.moveToFirst();String(it.getBlob(0),Charsets.ISO_8859_1)};assertFalse(raw.contains("Paul"))
        store.vote(s.id,"g:b","x",null);assertFalse(store.session("one",s.id)!!.finished);store.delete("one",s.id);assertTrue(store.sessions("one").isEmpty())
    }
    @Test fun largeListsResolveInBatches()=runBlocking{
        val template=crypto.row(film("x","Synthetic Film 0 (2001)"),"g1")
        (0 until 6000).chunked(1000).forEach{part->db.catalog().insert(part.map{i->template.copy(id="m$i",title="Synthetic Film $i (2001)",identityTitle=mediaIdentity("MOVIE","Synthetic Film $i (2001)",null).key,releaseYear=2001)})}
        db.catalog().activate(ActiveCatalog("s","MOVIE","g1"))
        val items=(0 until 2000).map{item("$it","Synthetic Film ${it*4}",2001)}
        val started=SystemClock.elapsedRealtime();val source=list("big",*items.toTypedArray());engine.resolveAll();val elapsed=SystemClock.elapsedRealtime()-started
        assertEquals(1500,db.collections().entries(source.value).count{it.state=="AVAILABLE"});assertTrue("$elapsed ms",elapsed<20_000)
    }

    @Test fun scheduleIsComparedWithEverySourceAndFollowsTheWatchlist()=runBlocking{
        val schedules=ScheduleEngine(db,md,crypto,engine){now}
        fun series(source:String)=Media("s1",source,"Synthetic Voyage (2020)",MediaKind.SERIES,seriesId="1",group="NL | Series")
        fun episode(n:Int)=Media("e$n","s","Deel $n",MediaKind.EPISODE,url="https://stream.invalid/secret/$n",seriesId="s1",season=1,episode=n)
        val dao=db.catalog()
        dao.insert((listOf(series("s"))+listOf(1,3).map(::episode)).map{crypto.row(it,"g1")}+crypto.row(series("t"),"g1"))
        dao.activate(ActiveCatalog("s","SERIES","g1"));dao.activate(ActiveCatalog("s","EPISODE","g1"));dao.activate(ActiveCatalog("t","SERIES","g1"))
        val item=ExternalListItem("synthetic","7","SERIES","Synthetic Voyage",year=2020,released="2020-01-01")
        val ref=engine.keep(item);engine.resolve(listOf(ref));engine.watch("local",ref,true)
        assertEquals(Availability.AVAILABLE,state(item))
        assertEquals(listOf(ref),schedules.followed("local"));assertTrue(schedules.followed("other").isEmpty())
        assertEquals(listOf(ref),schedules.due(listOf(ref)))
        schedules.publish(ref,ExternalSchedule(false,true,(1..4).map{ExternalEpisode(1,it,"Deel $it","2020-01-0$it")}+ExternalEpisode(2,1,"","2021-06-01")))
        assertTrue(schedules.due(listOf(ref)).isEmpty())
        val today=java.time.LocalDate.of(2021,1,1)
        val stock=schedules.inventory(ref){null}
        assertEquals(setOf("t"),stock.unchecked.map{it.source}.toSet())
        val status=seriesStatus(schedules.plan(ref)!!.episodes,stock.found.keys,today)
        assertEquals(listOf(2,4),status.seasons.first().missing);assertEquals(EpisodeKey(2,1),status.next!!.key)
        assertEquals(setOf(EpisodeKey(1,1),EpisodeKey(1,2),EpisodeKey(1,3)),schedules.inventory(ref){setOf(EpisodeKey(1,2))}.found.keys)
        val june=schedules.calendar("local",java.time.LocalDate.of(2021,6,1),java.time.LocalDate.of(2021,7,1),today,listOf(ref)){null}
        assertEquals("S2 A1" to CalendarState.UPCOMING,june.single().let{it.detail to it.state})
        // An incomplete answer keeps the seasons it does not mention; a failure keeps everything.
        schedules.publish(ref,ExternalSchedule(false,false,listOf(ExternalEpisode(2,1,"Start","2021-06-02"))));schedules.failed(ref,"weg")
        assertEquals(5,schedules.plan(ref)!!.episodes.size);assertEquals("weg",schedules.plan(ref)!!.row.problem)
        engine.watch("local",ref,false);engine.prune()
        assertNotNull("A known schedule keeps its title",engine.title(ref))
    }
    @Test fun suggestionsUseOnlyWhatIsOnTheDevice()=runBlocking{
        val dawn=film("1","Dawn (2001)");val made=film("2","Made Later (2005)");val suggested=film("3","Suggested (2003)");val copy=film("4","Dawn (2001)","t");val seen=film("5","Seen Before (2004)")
        catalog(dawn,made,suggested,seen);catalog(copy,source="t")
        val cache=MetadataCache(md,crypto)
        suspend fun known(m:Media,id:String,name:String,year:Int,related:List<MetadataRelated> = emptyList()){
            val identity=MetadataFilterIdentity.from(m)
            cache.save(identity.key("nl-NL"),MetadataRecord("SYNTHETIC",id,name,"MOVIE",year,"",7.0,100,details=MetadataDetails(listOf("Drama")),extended=MetadataExtended(crew=listOf(MetadataCredit("Maker","Director")),related=related)),now,identity,"nl-NL")
        }
        known(dawn,"1","Dawn",2001,listOf(MetadataRelated("Suggested","MOVIE",2003)));known(copy,"1","Dawn",2001);known(made,"2","Made Later",2005);known(seen,"5","Seen Before",2004)
        PersonalLibraryRepository(db,ProfileContext.LOCAL).toggle(LibraryCollection.FAVORITE,LibraryMediaRef.from(dawn))
        db.watchProgress().put(watchCheckpoint(seen,90,100,now)!!.copy(seen=true).toRow(crypto,ProfileContext.LOCAL.id))
        val suggestions=RecommendationEngine(db,md,crypto,{listOf("s","t")}){now}
        assertEquals("A title without its own description, then the same maker",listOf("3","2"),suggestions.compute(ProfileContext.LOCAL.id,true).map{it.key.id})
        assertEquals("Without history the watched film is only one of the same maker",setOf("3","2","5"),suggestions.compute(ProfileContext.LOCAL.id,false).map{it.key.id}.toSet())
        assertTrue(suggestions.compute("other",true).isEmpty())
    }
    private fun extension(state:String)=context.contentResolver.call(android.net.Uri.parse("content://nl.streamcore.test.trailers"),"lists",state,null)
    @Test fun syntheticExtensionSpeaksTheVersionedContract()=runBlocking{
        assertNotNull(extension("on"))
        try{
            val option=withTimeout(10_000){var found:ExtensionChoice?=null;while(found==null){found=discoverMetadataServices(context).firstOrNull{it.component.className.endsWith("SyntheticListService")};if(found==null)kotlinx.coroutines.delay(100)};found!!}
            withContext(Dispatchers.Main.immediate){
                val client=MetadataServiceClient(context,option)
                try{
                    client.connect()
                    assertEquals("Synthetische bron",client.listSources("nl-NL").single().attribution)
                    assertEquals("one",client.browseLists("lists","science",emptyMap(),"nl-NL").single().id)
                    val pages=(1..3).map{client.listItems("lists","one",it,"nl-NL")};assertEquals(300,pages.sumOf{it.items.size});assertEquals(300,pages.first().total)
                    assertEquals(W.RATE_LIMIT,(runCatching{client.list("lists","limited","nl-NL")}.exceptionOrNull() as MetadataServiceError).status)
                    assertEquals(W.FAILED,(runCatching{client.listItems("lists","broken",2,"nl-NL")}.exceptionOrNull() as MetadataServiceError).status)
                    assertTrue(runCatching{withTimeout(1500){client.list("lists","slow","nl-NL")}}.exceptionOrNull() is TimeoutCancellationException)
                    // The connection is usable again after a timeout.
                    assertEquals("one",client.list("lists","one","nl-NL").id)
                    client.extrasProviders()
                    assertTrue("Not asked for, so not offered",client.extrasSearch(listOf("Synthetic"),"MOVIE",2001,"nl-NL",null).videos.isEmpty())
                    val outside=client.extrasSearch(listOf("Synthetic"),"MOVIE",2001,"nl-NL",null,links=true).videos.single();assertTrue(outside.external)
                    assertEquals(option.component.packageName,client.extrasLink(outside.ref).creatorPackage)
                    assertTrue("A handover is never played",runCatching{client.extrasOpen(outside.ref)}.isFailure)
                    val schedule=client.episodes("synthetic","7","nl-NL");assertEquals(listOf(1 to 1,1 to 2,2 to 1),schedule.episodes.map{it.season to it.number});assertFalse(schedule.ended)
                    assertEquals("A number of another source is never guessed",W.INVALID,(runCatching{client.episodes("other","7","nl-NL")}.exceptionOrNull() as MetadataServiceError).status)
                    val ref=client.seriesIndex("nl-NL").single();val series=client.series(ref.id,"nl-NL")!!
                    assertEquals(listOf("1","2"),series.items.map{it.externalId});assertEquals(listOf("2","1"),series.timeline.map{it.externalId})
                    assertEquals(series,client.seriesOf("synthetic","1","nl-NL"));assertNull("In no series",client.seriesOf("synthetic","9","nl-NL"))
                    assertEquals(W.INVALID,(runCatching{client.seriesOf("other","1","nl-NL")}.exceptionOrNull() as MetadataServiceError).status)
                }finally{client.close()}
            }
        }finally{extension("off")}
    }
}
