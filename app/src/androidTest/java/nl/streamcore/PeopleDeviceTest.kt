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
            val old=Room.databaseBuilder(context,MetadataCacheDb::class.java,name).addMigrations(MetadataCacheDb.MIGRATION_7_8).build()
            try{assertEquals(listOf("kept"),old.cache().olderThan(2));assertEquals(0,old.people().count())}finally{old.close()}
        }finally{context.deleteDatabase(name)}
    }
}
