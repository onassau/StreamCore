package nl.streamcore

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import nl.streamcore.ipc.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.spec.SecretKeySpec

/** Real databases, synthetic films, no network. */
@RunWith(AndroidJUnit4::class)
class FilmSeriesDeviceTest{
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
    private val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
    private val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
    private var now=1_000_000_000_000L
    private val engine=CollectionEngine(db,md,crypto,{listOf("s","t")}){now}
    private val moves=mutableListOf<Pair<String,String>>()
    private val library=SeriesLibrary(db,crypto,engine,{from,to->moves+=from to to}){now}
    @After fun close(){db.close();md.close()}

    private fun film(id:String,title:String,source:String="s")=Media(id,source,title,MediaKind.MOVIE,url="https://stream.invalid/$id",group="NL | Films")
    private suspend fun catalog(vararg films:Media,source:String="s",generation:String="g1"){
        db.catalog().insert(films.map{crypto.row(it,generation)});db.catalog().activate(ActiveCatalog(source,"MOVIE",generation))
    }
    private fun item(id:String,title:String,year:Int)=ExternalListItem("synthetic",id,"MOVIE",title,null,year,"$year-05-01")
    private val saga=ExternalSeries("f.saga","Voorbeeldreeks","",listOf(item("1","Voorbeeldfilm",2000),item("2","Tweede film",2001),item("3","Derde film",2002)),listOf(ExternalMoment("3","1942"),ExternalMoment("1")),"",true,"Bron")

    @Test fun contentsLinkToTheBundleAndFollowTheCatalog()=runBlocking{
        catalog(film("a","NL | Voorbeeldfilm (2000)"));catalog(film("a2","Voorbeeldfilm (2000)","t"),source="t")
        library.storeIndex("ext",listOf(ExternalSeriesRef("f.saga","Voorbeeldreeks")),"nl-NL")
        assertTrue("Named but not read yet",library.read().isEmpty())
        val key=library.store("ext",saga,"nl-NL");var s=library.read().single()
        assertEquals(key,s.key);assertEquals(0,s.rank);assertEquals(1,s.available);assertEquals(listOf(null,1,0),listOf(s.films[1].story,s.films[0].story,s.films[2].story));assertEquals("1942",s.films[2].label)
        assertEquals(listOf(PhysicalCatalogKey("s","a"),PhysicalCatalogKey("t","a2")),s.films[0].links)
        assertEquals("a",library.media(s.films[0],listOf("s","t"))!!.id)
        assertEquals("The version that was started wins","a2",library.media(s.films[0],listOf("s","t"),setOf(PhysicalCatalogKey("t","a2")))!!.id)
        assertEquals("a2",library.media(s.films[0],listOf("t"))!!.id);assertNull(library.media(s.films[1],listOf("s","t")))
        val ref=s.films[0].ref
        assertEquals(listOf(SeriesPlace(key,0)),library.dao.seriesOf(ref));assertEquals(ref,library.dao.refOf("t","a2"));assertNull(library.dao.refOf("s","other"))
        catalog(film("a","Voorbeeldfilm (2000)"),film("b","Tweede film (2001)"),generation="g2");engine.resolveAll()
        s=library.read().single();assertEquals(2,s.available)
        // Lists come and go; films of a series stay.
        engine.prune();assertEquals(3,library.read().single().films.size)
    }
    /** What a lookup that the regular matching accepted leaves behind. */
    private suspend fun match(row:VisibleCatalog,id:String,title:String,year:Int){
        val m=crypto.media(row);val pinned=ExtensionChoice(android.content.ComponentName("fixture","fixture.Service"),"pin","fixture");val record=MetadataRecord("synthetic",id,title,"MOVIE",year,"",7.0,10)
        assertTrue(MetadataCache(md,crypto,db).save(metadataCacheKey(m,"nl-NL"),record,identity=MetadataFilterIdentity.from(m),language="nl-NL",match=RememberedMetadataMatch.from(pinned,record,m.identity().year,"AUTO_TITLE")))
    }
    @Test fun possibleFilmsAreLookedUpWithoutOpeningThem()=runBlocking{
        // No year at the source: the title alone does not prove which film it is.
        catalog(film("a","Voorbeeldfilm (2000)"),film("b","Tweede film"),film("b2","Tweede film"),film("c","Derde film"))
        library.store("ext",saga,"nl-NL");var s=library.read().single()
        assertEquals(listOf(false,true,true),s.films.map{it.possible});assertEquals(1,s.available)
        val asked=mutableListOf<String>()
        SeriesMetadata.recognise(engine,s.films,listOf("s","t")){_,row->
            asked+=row.id;if(row.id=="c")match(row,"77","Derde film",1950) else match(row,"2","Tweede film",2001);true
        }
        s=library.read().single();assertEquals(setOf("b","b2","c"),asked.toSet());assertEquals("Each once",3,asked.size)
        assertEquals("The second version of a film waits for the other films",1,asked.indexOf("c"))
        assertEquals(listOf(PhysicalCatalogKey("s","b"),PhysicalCatalogKey("s","b2")),s.films[1].links)
        // It turned out to be another film with the same name.
        assertFalse(s.films[2].available);assertFalse(s.films[2].possible)
    }
    @Test fun theFilmsOnScreenAreLookedUpFirstAlsoAfterScrolling()=runBlocking{
        catalog(film("a","Voorbeeldfilm"),film("b","Tweede film"),film("c","Derde film"));library.store("ext",saga,"nl-NL")
        val films=library.read().single().films;var shown=setOf(films[2].ref);val asked=mutableListOf<String>()
        SeriesMetadata.recogniseTitles(engine,films.map{it.ref},listOf("s"),{shown}){_,row->asked+=row.id;shown=setOf(films[1].ref);true}
        assertEquals(listOf("c","b","a"),asked)
    }
    @Test fun anUncertainFilmStaysPossibleAndARefusalStops()=runBlocking{
        catalog(film("b","Tweede film"),film("c","Derde film"));library.store("ext",saga,"nl-NL")
        val asked=mutableListOf<String>();val films=library.read().single().films
        SeriesMetadata.recognise(engine,films,listOf("s")){_,row->asked+=row.id;true}
        assertEquals(listOf("b","c"),asked);assertEquals(listOf(false,true,true),library.read().single().films.map{it.possible})
        asked.clear();SeriesMetadata.recognise(engine,films,listOf("s")){_,row->asked+=row.id;false};assertEquals(listOf("b"),asked)
        // A source that is off is not asked about, and a stored match needs no question.
        asked.clear();SeriesMetadata.recognise(engine,films,listOf("t")){_,row->asked+=row.id;true};assertTrue(asked.isEmpty())
        match(db.catalog().playableRow("s","MOVIE","b")!!,"2","Tweede film",2001)
        SeriesMetadata.recognise(engine,films,listOf("s")){_,row->asked+=row.id;true};assertEquals(listOf("c"),asked);assertTrue(library.read().single().films[1].available)
    }
    @Test fun readsWhatIsMissingFirstAndRefreshesLater()=runBlocking{
        library.storeIndex("ext",listOf(ExternalSeriesRef("f.saga","Voorbeeldreeks"),ExternalSeriesRef("f.next","Volgende")),"nl-NL")
        assertEquals(listOf("f.saga","f.next"),library.due("ext","nl-NL",9).map{it.second});assertTrue(library.due("other","nl-NL",9).isEmpty())
        library.store("ext",saga,"nl-NL");assertEquals(listOf("f.next"),library.due("ext","nl-NL",9).map{it.second})
        library.dao.attempted(library.key("ext","f.next"),now);assertTrue(library.due("ext","nl-NL",9).isEmpty())
        now+=SeriesLibrary.RETRY+1;assertEquals(listOf("f.next"),library.due("ext","nl-NL",9).map{it.second})
        assertEquals("Another language is read again",2,library.due("ext","en-US",9).size)
        now+=SeriesLibrary.WEEK;assertEquals(listOf("f.next","f.saga"),library.due("ext","nl-NL",9).map{it.second})
        library.store("ext",saga.copy(complete=false),"nl-NL");now+=SeriesLibrary.DAY+1
        assertTrue("Incomplete is tried again after a day",library.due("ext","nl-NL",9).any{it.second=="f.saga"})
    }
    @Test fun onlyAnnouncedSeriesArePeriodicallyFetched()=runBlocking{
        val finished=saga.copy(id="f.finished",title="Afgerond",items=saga.items.take(2),timeline=emptyList())
        library.store("ext",finished,"nl-NL");library.store("ext",saga,"nl-NL")
        now+=SeriesLibrary.WEEK+1
        assertEquals(listOf("f.saga"),library.due("ext","nl-NL",9).map{it.second})
        now+=365*SeriesLibrary.DAY
        assertEquals("Release crossed since fetch",listOf("f.saga"),library.due("ext","nl-NL",9).map{it.second})
        library.store("ext",saga,"nl-NL");now+=SeriesLibrary.WEEK+1
        assertTrue("No more announced titles",library.due("ext","nl-NL",9).isEmpty())
        library.dao.expire(listOf(library.key("ext","f.finished")))
        assertEquals("Explicit or revision refresh remains",listOf("f.finished"),library.due("ext","nl-NL",9).map{it.second})
    }
    @Test fun aChangedMarkIsReadAgainAtOnceWhateverTheInterval()=runBlocking{
        val other=saga.copy(id="f.next",title="Volgende")
        library.storeIndex("ext",listOf(ExternalSeriesRef("f.saga","Voorbeeldreeks"),ExternalSeriesRef("f.next","Volgende")),"nl-NL");library.store("ext",saga,"nl-NL");library.store("ext",other,"nl-NL")
        val marks=mapOf("f.saga" to "a","f.next" to "b");val known=library.changed("ext",marks,emptyMap())
        assertEquals("nothing remembered yet",2,library.due("ext","nl-NL",9,null).size);assertEquals("still shown",2,library.read().size)
        library.store("ext",saga,"nl-NL");library.store("ext",other,"nl-NL")
        assertEquals(known,library.changed("ext",marks,known));assertTrue(library.due("ext","nl-NL",9,null).isEmpty())
        library.changed("ext",marks+("f.next" to "c"),known);assertEquals(listOf("f.next"),library.due("ext","nl-NL",9,null).map{it.second})
        library.store("ext",other,"nl-NL");now+=40*SeriesLibrary.DAY
        assertTrue("turned off",library.due("ext","nl-NL",9,null).isEmpty());assertEquals(2,library.due("ext","nl-NL",9,30*SeriesLibrary.DAY).size)
    }
    @Test fun theOwnOrderStaysPerProfileWhenTheSeriesIsReadAgain()=runBlocking{
        val key=library.store("ext",saga,"nl-NL");val mine=SeriesOwnOrders(context,ProfileContext.LOCAL);mine.clear(key)
        try{
            var s=library.read().single();val refs=s.films.map{it.ref};mine.save(key,listOf(refs[1],refs[2]))
            assertTrue(mine.active(key));assertEquals(listOf(refs[1],refs[2]),SeriesOwnOrders(context,ProfileContext.LOCAL).own(key))
            library.store("ext",saga.copy(timeline=listOf(ExternalMoment("1"),ExternalMoment("2"))),"nl-NL");s=library.read().single()
            assertEquals(listOf(refs[0],refs[1],refs[2]),ownOrder(s.films,mine.own(key)!!).map{it.ref})
            mine.activate(key,false);assertFalse(mine.active(key));assertNotNull(mine.own(key))
        }finally{mine.clear(key)}
        assertNull(mine.own(key))
    }
    @Test fun aSeriesThatLeavesTheOverviewKeepsItsContents()=runBlocking{
        library.storeIndex("ext",listOf(ExternalSeriesRef("f.saga","Voorbeeldreeks")),"nl-NL");library.store("ext",saga,"nl-NL")
        library.storeIndex("ext",emptyList(),"nl-NL");assertEquals(FilmSeries.UNRANKED,library.read().single().rank)
        library.store("ext",saga.copy(items=saga.items.take(2),timeline=emptyList()),"nl-NL")
        assertEquals(2,library.read().single().films.size);assertFalse(library.read().single().hasStory)
    }
    @Test fun anotherExtensionTakesTheSeriesOverInsteadOfAddingItAgain()=runBlocking{
        catalog(film("a","Voorbeeldfilm (2000)"));val index=listOf(ExternalSeriesRef("f.saga","Voorbeeldreeks"))
        library.storeIndex("ext",index,"nl-NL");val old=library.store("ext",saga,"nl-NL")
        library.storeIndex("test",index,"nl-NL");val key=library.key("test","f.saga")
        var s=library.read().single();assertEquals("Visible until it is read again",key,s.key);assertEquals(3,s.films.size);assertEquals(1,s.available)
        assertEquals(listOf(old to key),moves);assertEquals(listOf("f.saga"),library.due("test","nl-NL",9).map{it.second})
        library.store("test",saga,"nl-NL");assertEquals(key,library.read().single().key);assertEquals(key,library.dao.seriesOf(s.films[0].ref).single().seriesKey)
        // And back again.
        library.storeIndex("ext",index,"nl-NL");s=library.read().single();assertEquals(old,s.key);assertEquals(1,library.dao.all().size)
    }
    /** What earlier versions stored: the same series twice, both with contents. */
    @Test fun seriesThatWereStoredTwiceBecomeOne()=runBlocking{
        val index=listOf(ExternalSeriesRef("f.saga","Voorbeeldreeks"));library.storeIndex("test",index,"nl-NL");val key=library.store("test",saga,"nl-NL")
        val old=library.key("ext","f.saga");val row=library.dao.series(key)!!
        library.dao.put(row.copy(key=old,sealed=crypto.seal("external-series:$old",org.json.JSONObject().put("extension","ext").put("id","f.saga").toString())))
        library.dao.putItems(library.dao.items().map{ExternalSeriesItemRow(old,it.ref,it.position,it.story,it.label)})
        assertEquals(2,library.read().size)
        library.storeIndex("test",index,"nl-NL")
        assertEquals(key,library.read().single().key);assertEquals(3,library.dao.items().size);assertEquals(listOf(old to key),moves)
    }
    @Test fun aSeriesFoundThroughAFilmIsAlsoTakenOver()=runBlocking{
        val old=library.store("ext",saga,"nl-NL");val key=library.store("test",saga.copy(items=saga.items.take(2),timeline=emptyList()),"nl-NL")
        assertEquals(key,library.read().single().key);assertEquals(2,library.dao.items().size);assertEquals(listOf(old to key),moves)
    }
    /** The well-known series does not hide the smaller collection of the same film, whichever of the two was found first. */
    @Test fun aFilmStandsInEveryCollectionThatHoldsIt()=runBlocking{
        fun rated(id:String,title:String,year:Int,votes:Int)=item(id,title,year).copy(votes=votes)
        val whole=saga.copy(items=listOf(rated("1","Voorbeeldfilm",2000,900),rated("2","Tweede film",2001,800),rated("3","Derde film",2002,70)))
        val part=ExternalSeries("c.9","Voorlopers","",listOf(rated("3","Derde film",2002,70),rated("4","Vierde film",2003,60)),emptyList())
        val small=library.store("ext",part,"nl-NL");val ref=library.read().single().films[0].ref
        library.storeIndex("ext",listOf(ExternalSeriesRef("f.saga","Voorbeeldreeks")),"nl-NL");val large=library.store("ext",whole,"nl-NL")
        assertEquals(listOf(SeriesPlace(large,0),SeriesPlace(small,FilmSeries.UNRANKED)),library.dao.seriesOf(ref))
        assertEquals(listOf(large,small),collectionsOf(ref,library.read()).map{it.key})
        assertEquals("Only in the smaller one",listOf(small),collectionsOf(library.read().single{it.key==small}.films[1].ref,library.read()).map{it.key})
    }
    /** Changes belong to one profile, survive a new list from the source, follow the series to another extension and can be undone. */
    @Test fun ownChangesInTheContentsStay()=runBlocking{
        catalog(film("n","Vijfde film (2001)"));val index=listOf(ExternalSeriesRef("f.saga","Voorbeeldreeks"));library.storeIndex("ext",index,"nl-NL")
        val key=library.store("ext",saga,"nl-NL");val refs=library.read("one").single().films.map{it.ref}
        library.edit("one",key,refs[2],false);library.add("one",key,item("5","Vijfde film",2001))
        fun titles(p:String?)=runBlocking{library.read(p).single().films.map{it.entry.title}}
        assertEquals(listOf("Voorbeeldfilm","Tweede film","Vijfde film"),titles("one"));assertEquals("Compared with the catalog at once",1,library.read("one").single().available)
        assertEquals("Another profile",3,titles("two").size);assertEquals(listOf("Voorbeeldfilm","Tweede film","Derde film"),titles(null))
        engine.prune();assertEquals("Kept although no list holds it",3,titles("one").size);assertNotNull(library.dao.refOf("s","n"))
        library.store("ext",saga.copy(items=saga.items+item("6","Zesde film",2006)),"nl-NL");assertEquals(listOf("Voorbeeldfilm","Tweede film","Vijfde film","Zesde film"),titles("one"))
        library.storeIndex("test",index,"nl-NL");val next=library.key("test","f.saga");assertEquals(next,library.read("one").single().key);assertEquals(4,titles("one").size)
        library.edit("one",next,refs[2],true);assertEquals(5,titles("one").size);assertTrue(library.read("one").single().removed.isEmpty())
        library.restore("one",next);assertEquals(titles(null),titles("one"));assertTrue(library.dao.edits("one").isEmpty())
    }
    @Test fun theOwnOrderMovesAlong(){
        val mine=SeriesOwnOrders(context,ProfileContext.LOCAL);val keys=listOf("move-a","move-b","move-c");keys.forEach(mine::clear)
        try{
            mine.save("move-a",listOf("2","1"));mine.skip("move-a","3");SeriesOwnOrders.move(context,"move-a","move-b")
            assertNull(mine.own("move-a"));assertEquals(listOf("2","1"),mine.own("move-b"));assertTrue(mine.active("move-b"));assertEquals(setOf("3"),mine.skipped("move-b"))
            mine.save("move-c",listOf("1","2"));SeriesOwnOrders.move(context,"move-b","move-c");assertEquals("The newer order wins",listOf("1","2"),mine.own("move-c"))
        }finally{keys.forEach(mine::clear)}
    }
    /** Room itself checks the created tables against its entities. */
    @Test fun version18OpensAsTheNewestVersionWithEveryRecord()=runBlocking{
        val name="series-migration-test.db";context.deleteDatabase(name)
        val first=Room.databaseBuilder(context,CatalogDb::class.java,name).build()
        first.catalog().insert(listOf(crypto.row(film("a","Voorbeeldfilm (2000)"),"g1")));first.catalog().activate(ActiveCatalog("s","MOVIE","g1"));first.close()
        FrameworkSQLiteOpenHelperFactory().create(SupportSQLiteOpenHelper.Configuration.builder(context).name(name).callback(object:SupportSQLiteOpenHelper.Callback(22){
            override fun onCreate(db:androidx.sqlite.db.SupportSQLiteDatabase){}
            override fun onUpgrade(db:androidx.sqlite.db.SupportSQLiteDatabase,oldVersion:Int,newVersion:Int){}
        }).build()).use{h->for(t in listOf("external_series","external_series_item","external_series_check","external_series_edit"))h.writableDatabase.execSQL("DROP TABLE $t")
            withoutColumns(h.writableDatabase,"catalog",setOf("streamKey"));withoutColumns(h.writableDatabase,"active_catalog",setOf("copies","revision"))
            h.writableDatabase.version=18}
        val next=Room.databaseBuilder(context,CatalogDb::class.java,name).addMigrations(CatalogDb.MIGRATION_18_19,CatalogDb.MIGRATION_19_20,CatalogDb.MIGRATION_20_21,CatalogDb.MIGRATION_21_22).build()
        try{
            assertEquals("a",next.catalog().playableRow("s","MOVIE","a")!!.id);assertTrue(next.filmSeries().all().isEmpty())
        }finally{next.close();context.deleteDatabase(name)}
    }
    /** The table as it was before these columns came, with its rows and its other indexes. SQLite on Android 10 cannot drop a column. */
    private fun withoutColumns(db:androidx.sqlite.db.SupportSQLiteDatabase,table:String,gone:Set<String>){
        fun strings(sql:String)=db.query(sql).use{c->buildList{while(c.moveToNext())add(c.getString(0))}}
        val create=strings("SELECT sql FROM sqlite_master WHERE type='table' AND name='$table'").single()
        val indexes=strings("SELECT sql FROM sqlite_master WHERE type='index' AND tbl_name='$table' AND sql IS NOT NULL").filter{sql->gone.none{"`$it`" in sql}}
        val kept=db.query("PRAGMA table_info($table)").use{c->buildList{while(c.moveToNext())add(c.getString(1))}}.filter{it !in gone}.joinToString{"`$it`"}
        val before=gone.fold(create){sql,column->sql.replace(Regex("`$column` [^,]*, "),"")}
        assertTrue(gone.none{"`$it`" in before})
        db.execSQL("CREATE TEMP TABLE kept_rows AS SELECT $kept FROM $table");db.execSQL("DROP TABLE $table");db.execSQL(before)
        db.execSQL("INSERT INTO $table($kept) SELECT $kept FROM kept_rows");db.execSQL("DROP TABLE kept_rows");indexes.forEach(db::execSQL)
    }
}
