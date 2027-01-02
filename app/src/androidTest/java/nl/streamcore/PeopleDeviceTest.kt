package nl.streamcore

import android.content.ComponentName
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import nl.streamcore.ipc.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import javax.crypto.spec.SecretKeySpec

/** Real databases, invented people and titles, no network. */
@RunWith(AndroidJUnit4::class)
class PeopleDeviceTest{
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
    private val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
    private val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
    private var now=1_700_000_000_000L
    private var sources=listOf("s","t")
    private val engine=CollectionEngine(db,md,crypto,{sources}){now}
    private val store=PeopleStore(md,crypto){now}
    @After fun close(){db.close();md.close()}

    private fun media(id:String,title:String,source:String="s",kind:MediaKind=MediaKind.MOVIE)=Media(id,source,title,kind,url="https://stream.invalid/$id",group="NL")
    private suspend fun catalog(vararg items:Media,source:String="s",generation:String="g1"){
        db.catalog().insert(items.map{crypto.row(it,generation)});for(k in items.map{it.kind.name}.distinct())db.catalog().activate(ActiveCatalog(source,k,generation))
    }
    private fun title(id:String,name:String,year:Int=2000,kind:String="MOVIE",original:String?=null)=PersonTitle(id,kind,name,original,year,"$year-05-01","/p$id.jpg",listOf("Rol"))

    @Test fun workIsCountedAgainstTheCatalogAndAddsNothingToIt()=runBlocking{
        // The same film at two sources and twice at one of them is still one film.
        catalog(media("a","NL | Voorbeeldfilm (2000)"),media("a2","Voorbeeldfilm (2000)"),media("x","Example (2001)"),media("n","Bijna (2006)"),media("v","Verhaal (2003)",kind=MediaKind.SERIES))
        catalog(media("a","Voorbeeldfilm (2000)","t"),source="t")
        val work=PersonWork(listOf(title("1","Voorbeeldfilm"),title("2","Voorbeeld",2001,original="Example"),title("3","Bijna",2005),title("4","Weg"),title("5","Later",2099),title("1","Verhaal",2003,"SERIES")))
        val s=engine.shelf("synthetic",work)
        assertEquals(WorkCount(2,4),s.films);assertEquals(WorkCount(1,1),s.series)
        assertEquals(listOf(Availability.AVAILABLE,Availability.AVAILABLE,Availability.POSSIBLE,Availability.MISSING,Availability.SOON,Availability.AVAILABLE),s.entries.map{it.state})
        assertEquals("x",s.entries[1].found!!.id);assertNull(s.entries[2].found)
        assertEquals(0,db.collections().titleCount())
        sources=listOf("t");assertEquals(WorkCount(1,4),engine.shelf("synthetic",work).films)
    }
    @Test fun anAcceptedMatchCountsWhateverTheListingIsCalled()=runBlocking{
        val m=media("a","Heel andere naam (2000)");catalog(m)
        val record=MetadataRecord("synthetic","1","Voorbeeldfilm","MOVIE",2000,"",null,null);val l=MetadataFilterIdentity.from(m)
        MetadataCache(md,crypto,db).save(l.key("nl-NL"),record,identity=l,language="nl-NL",match=RememberedMetadataMatch.from(ExtensionChoice(ComponentName("f","f.S"),"pin","f"),record,2000,"MANUAL"))
        assertEquals(WorkCount(1,1),engine.shelf("synthetic",PersonWork(listOf(title("1","Voorbeeldfilm")))).films)
        assertEquals("Another source of metadata has other numbers",WorkCount(0,1),engine.shelf("elsewhere",PersonWork(listOf(title("1","Voorbeeldfilm")))).films)
    }
    @Test fun twoFilmsWithOneNameAndYearAreNotBothAvailable()=runBlocking{
        catalog(media("a","Dubbel (2000)"))
        assertEquals(WorkCount(0,2),engine.shelf("synthetic",PersonWork(listOf(title("1","Dubbel"),title("2","Dubbel")))).films)
    }
    @Test fun openingATitleKeepsItAndFindsItsVersions()=runBlocking{
        catalog(media("n","Bijna (2006)"));val item=title("3","Bijna",2005).item("synthetic");val ref=engine.openTitle(item)
        assertEquals(Availability.POSSIBLE,engine.title(ref)!!.state);assertEquals(listOf("n"),engine.links(ref).map{it.row.id});assertEquals(ref,engine.openTitle(item))
    }
    @Test fun currentLinkedCardsRespectSourceScopeVisibilityAndPreference()=runBlocking{
        catalog(media("a","Voorbeeldfilm (2000)"))
        catalog(media("b","Voorbeeldfilm (2000)","t"),source="t")
        val item=title("1","Voorbeeldfilm").item("synthetic")
        val ref=engine.openTitle(item)
        val a=PhysicalCatalogKey("s","a");val b=PhysicalCatalogKey("t","b")
        assertEquals(setOf("a","b"),engine.links(ref).map{it.row.id}.toSet())
        assertEquals("b",engine.cards.resolveLinked("MOVIE",listOf(a,b),sources,setOf(b))?.id)
        sources=listOf("s")
        assertEquals(listOf("a"),engine.links(ref).map{it.row.id})
        assertEquals("a",engine.cards.resolveLinked("MOVIE",listOf(a,b),sources,setOf(b))?.id)
        assertNull(engine.cards.resolveLinked("SERIES",listOf(a),sources))
        db.catalog().setVisibility(VisibilityRule("s","MOVIE","ITEM","a",true))
        assertTrue(engine.links(ref).isEmpty())
        assertNull(engine.cards.resolveLinked("MOVIE",listOf(a,b),sources))
    }
    @Test fun aPossibleTitleIsConfirmedOrRejectedAndCountsAtOnce()=runBlocking{
        // No year at the source, and two versions of the same name.
        catalog(media("n","Bijna"),media("m","Bijna"),media("w","Weg"));val work=PersonWork(listOf(title("3","Bijna",2005),title("4","Weg")))
        assertEquals(WorkCount(0,2),engine.shelf("synthetic",work).films)
        val ref=engine.openTitle(work.titles[0].item("synthetic"));suspend fun read(id:String)=SameTitle.read(engine,ref,"s",id)!!
        assertEquals(SameTitleState.Answer.OPEN,read("n").answer);assertEquals(listOf("m"),read("n").others.map{it.id});assertEquals(SameTitleState.Answer.DIFFERENT,read("w").answer)
        val row=db.catalog().playableRow("s","MOVIE","n")!!
        engine.decide(ref,row,false);assertEquals(SameTitleState.Answer.DIFFERENT,read("n").answer);assertEquals(listOf("m"),read("n").others.map{it.id})
        assertEquals("The other one may still be it",Availability.POSSIBLE,engine.shelf("synthetic",work).entries[0].state)
        engine.decide(ref,row,true);assertEquals(SameTitleState.Answer.CONFIRMED,read("n").answer)
        val shelf=engine.shelf("synthetic",work);assertEquals(WorkCount(1,2),shelf.films);assertEquals("n",shelf.entries[0].found!!.id)
    }
    @Test fun possibleTitlesOfAPersonAreRecognisedWithoutOpeningThem()=runBlocking{
        catalog(media("n","Bijna"),media("w","Weg"),media("l","Los"));val work=PersonWork(listOf(title("3","Bijna",2005),title("4","Weg"),title("5","Los")))
        val possible=engine.shelf("synthetic",work).entries.filter{it.state==Availability.POSSIBLE};assertEquals(3,possible.size)
        engine.keepAll(possible.map{it.title.item("synthetic")});engine.keepAll(possible.map{it.title.item("synthetic")});assertEquals(3,db.collections().titleCount())
        SeriesMetadata.recogniseTitles(engine,possible.map{it.ref},listOf("s")){_,row->
            // One is it, one is another film with the same name, one stays unsure.
            val id=mapOf("n" to "3","w" to "99")[row.id] ?: return@recogniseTitles true
            val m=crypto.media(row);val record=MetadataRecord("synthetic",id,row.title,"MOVIE",2005,"",null,null);val l=MetadataFilterIdentity.from(m)
            MetadataCache(md,crypto,db).save(l.key("nl-NL"),record,identity=l,language="nl-NL",match=RememberedMetadataMatch.from(ExtensionChoice(ComponentName("f","f.S"),"pin","f"),record,m.identity().year,"AUTO_TITLE"))
        }
        assertEquals(listOf(Availability.AVAILABLE,Availability.MISSING,Availability.POSSIBLE),engine.shelf("synthetic",work).entries.map{it.state})
        assertEquals(SameTitleState.Answer.RECOGNISED,SameTitle.read(engine,possible[0].ref,"s","n")!!.answer)
    }
    @Test fun storedWorkIsSealedFreshForAMonthAndBounded()=runBlocking{
        val work=PersonWork(listOf(title("1","Geheime titel")),2,1,"Bron");val key=store.key("synthetic","7","nl-NL");store.save(key,work)
        assertEquals(PeopleStore.Known(work,false),store.read(key));assertNull(store.read(store.key("synthetic","7","en-US")))
        assertFalse("Geheime titel" in String(md.people().get(key)!!.sealed));assertFalse("7" == key)
        now+=31*MetadataRetention.DAY;assertTrue(store.read(key)!!.stale)
        for(i in 1..PeopleStore.MAX_PEOPLE){now+=1000;store.save(store.key("synthetic","p$i","nl-NL"),PersonWork(emptyList()))}
        assertEquals(PeopleStore.MAX_PEOPLE,md.people().count())
        assertNull("Longest unused goes first",store.read(key))
        MetadataRetention.sweep(MetadataCache(md,crypto,db),md,db,now+151*MetadataRetention.DAY);assertEquals(0,md.people().count())
    }
    @Test fun clearingMetadataAlsoClearsPeople()=runBlocking{
        store.save("k",PersonWork(emptyList()));MetadataCache(md,crypto,db).clear();assertEquals(0,md.people().count())
    }
    @Test fun theTableArrivesWithoutTouchingWhatIsStored()=runBlocking{
        val name="people-migrate-"+UUID.randomUUID()+".db"
        try{
            Room.databaseBuilder(context,MetadataCacheDb::class.java,name).build().also{
                it.cache().put(MetadataCacheRow("kept",Long.MAX_VALUE,1,ByteArray(1)));it.openHelper.writableDatabase.apply{execSQL("DROP TABLE metadata_person");version=7};it.close()
            }
            val old=Room.databaseBuilder(context,MetadataCacheDb::class.java,name).addMigrations(MetadataCacheDb.MIGRATION_7_8,MetadataCacheDb.MIGRATION_8_9,MetadataCacheDb.MIGRATION_9_10).build()
            try{assertEquals(listOf("kept"),old.cache().olderThan(2));assertEquals(0,old.people().count())}finally{old.close()}
        }finally{context.deleteDatabase(name)}
    }
}
