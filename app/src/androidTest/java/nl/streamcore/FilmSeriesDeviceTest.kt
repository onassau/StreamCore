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
    private val library=SeriesLibrary(db,crypto,engine){now}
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
        assertEquals(key,library.dao.seriesOf(ref));assertEquals(ref,library.dao.refOf("t","a2"));assertNull(library.dao.refOf("s","other"))
        catalog(film("a","Voorbeeldfilm (2000)"),film("b","Tweede film (2001)"),generation="g2");engine.resolveAll()
        s=library.read().single();assertEquals(2,s.available)
        // Lists come and go; films of a series stay.
        engine.prune();assertEquals(3,library.read().single().films.size)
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
    /** Room itself checks the created tables against its entities. */
    @Test fun version18OpensAsVersion19WithEveryRecord()=runBlocking{
        val name="series-migration-test.db";context.deleteDatabase(name)
        val first=Room.databaseBuilder(context,CatalogDb::class.java,name).build()
        first.catalog().insert(listOf(crypto.row(film("a","Voorbeeldfilm (2000)"),"g1")));first.catalog().activate(ActiveCatalog("s","MOVIE","g1"));first.close()
        FrameworkSQLiteOpenHelperFactory().create(SupportSQLiteOpenHelper.Configuration.builder(context).name(name).callback(object:SupportSQLiteOpenHelper.Callback(19){
            override fun onCreate(db:androidx.sqlite.db.SupportSQLiteDatabase){}
            override fun onUpgrade(db:androidx.sqlite.db.SupportSQLiteDatabase,oldVersion:Int,newVersion:Int){}
        }).build()).use{h->for(t in listOf("external_series","external_series_item","external_series_check"))h.writableDatabase.execSQL("DROP TABLE $t");h.writableDatabase.version=18}
        val next=Room.databaseBuilder(context,CatalogDb::class.java,name).addMigrations(CatalogDb.MIGRATION_18_19).build()
        try{
            assertEquals("a",next.catalog().playableRow("s","MOVIE","a")!!.id);assertTrue(next.filmSeries().all().isEmpty())
        }finally{next.close();context.deleteDatabase(name)}
    }
}
