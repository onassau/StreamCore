package nl.streamcore

import android.content.ComponentName
import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import nl.streamcore.ipc.ExternalScore
import nl.streamcore.ipc.RatingSourceInfo
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import javax.crypto.spec.SecretKeySpec

/** Scores of a second source and the limit on how long fetched texts are kept; all data is synthetic. */
@RunWith(AndroidJUnit4::class)
class RatingsDeviceTest{
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private val pinned=ExtensionChoice(ComponentName("fixture","fixture.Service"),"pin","fixture")
    private val own=RatingSourceInfo("fixture","Fixture","")
    private val other=RatingSourceInfo("scores","Scores","Notice of the source","scores","day-1")
    private val session=ByteArray(32){7}
    private val nodes=mutableListOf<Node>()
    private inner class Node(seed:Int){
        val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+seed).toByte()},"AES"));val source="source-$seed"
        val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build();val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        val cache=MetadataCache(md,crypto,db);val prefs=RatingPreferences(context)
        val knowledge=BundleKnowledge(db,md,crypto,{listOf(Source(source,"Fixture","https://provider-a.invalid"))},{"nl-NL"},{pinned},ratings=prefs)
        init{nodes+=this}
        suspend fun film(id:String="f"):Media{
            val m=Media(id,source,"Voorbeeldfilm (2014)",MediaKind.MOVIE,url="https://stream.invalid/$id")
            db.catalog().insert(listOf(crypto.row(m,"g1")));db.catalog().activate(ActiveCatalog(source,"MOVIE","g1"));return m
        }
        fun key(m:Media)=MetadataFilterIdentity.from(m).key("nl-NL")
        suspend fun save(m:Media,now:Long=System.currentTimeMillis(),identifier:String?="tt1"){
            val record=MetadataRecord("fixture","id-1","Voorbeeldfilm","MOVIE",2014,"Beschrijving",7.0,5,
                extended=MetadataExtended(identifiers=listOfNotNull(identifier?.let{MetadataOpaqueId("scores",it)})))
            val l=MetadataFilterIdentity.from(m)
            assertTrue(cache.save(l.key("nl-NL"),record,now=now,identity=l,language="nl-NL",match=RememberedMetadataMatch.from(pinned,record,2014,"AUTO_TITLE")))
        }
        suspend fun fetch(source:RatingSourceInfo,asked:MutableList<String>,vararg scores:ExternalScore)=
            TitleRatings.fetch(md,crypto,source){ids->asked+=ids;scores.filter{it.id in ids}}
        suspend fun shown(m:Media,vararg sources:RatingSourceInfo):MetadataRecord=
            RatingState(sources.toList(),mapOf(key(m) to md.ratings().of(key(m)).associateBy{it.source})).apply(key(m),cache.read(key(m))!!)
    }
    private fun forget()=context.getSharedPreferences("metadata_ratings",Context.MODE_PRIVATE).edit().clear().commit()
    @After fun close(){nodes.forEach{it.db.close();it.md.close()};forget()}

    @Test fun scoresAreAskedOncePerRevisionAndLeaveTheRecordAlone()=runBlocking{
        val n=Node(1);val film=n.film();n.save(film);val asked=mutableListOf<String>()
        n.fetch(other,asked,ExternalScore("tt1",8.4,1200));n.fetch(other,asked)
        assertEquals(listOf("tt1"),asked)
        n.shown(film,other,own).let{assertEquals(8.4,it.rating!!,.001);assertEquals(1200,it.votes);assertEquals("Scores",it.scoreSource)}
        n.shown(film,own,other).let{assertEquals(7.0,it.rating!!,.001);assertEquals(5,it.votes)}
        assertEquals(7.0,n.cache.read(n.key(film))!!.rating!!,.001)
        // New scores at the source, then a refreshed record: both are a reason to ask again.
        n.fetch(other.copy(revision="day-2"),asked,ExternalScore("tt1",8.5,1300));assertEquals(8.5,n.shown(film,other,own).rating!!,.001)
        n.save(film,System.currentTimeMillis()+1000);n.fetch(other.copy(revision="day-2"),asked,ExternalScore("tt1",8.6,1400))
        assertEquals(3,asked.size);assertEquals(8.6,n.shown(film,other,own).rating!!,.001)
        // Switched off in the add-on: what this device fetched goes.
        n.md.ratings().keepOwn(listOf("fixture"));assertTrue(n.md.ratings().of(n.key(film)).isEmpty())
    }
    @Test fun titleWithoutIdentifierIsNeverAskedAndKeepsItsOwnScore()=runBlocking{
        val n=Node(1);val film=n.film();n.save(film,identifier=null);val asked=mutableListOf<String>()
        n.fetch(other,asked);assertTrue(asked.isEmpty());assertEquals(7.0,n.shown(film,other,own).rating!!,.001)
    }
    @Test fun scoresTravelWithTheDescriptionAndKeepTheirDeliveryDate()=runBlocking{
        forget();val delivered=System.currentTimeMillis()-30*MetadataRetention.DAY
        val a=Node(1);val film=a.film();a.save(film,delivered);a.prefs.sources=listOf(other,own)
        a.fetch(other,mutableListOf(),ExternalScore("tt1",8.4,1200))
        val entries=a.knowledge.export("MOVIE",a.source,film.id,session)
        val content=KnowledgeContent.decode(a.knowledge.content("MOVIE",a.source,film.id)!!.encode()!!)!!
        assertEquals(listOf("scores"),content.scores!!.scores.map{it.source})
        forget() // the receiver has no source of its own
        val b=Node(50);val mine=b.film("r");assertEquals(1,b.knowledge.apply(entries,session,true,content).applied)
        assertEquals(delivered,b.cache.readState(b.key(mine))!!.savedAt)
        assertEquals("Notice of the source",b.prefs.ordered(setOf("scores")).first().notice)
        assertEquals(8.4,b.shown(mine,*b.prefs.ordered(setOf("scores")).toTypedArray()).rating!!,.001)
        // Its own source looks the title up once it is there, and does not lose the received score when it has none.
        val asked=mutableListOf<String>();b.fetch(other,asked);assertEquals(listOf("tt1"),asked);assertEquals(8.4,b.shown(mine,other,own).rating!!,.001)
    }
    @Test fun oldTextsAndScoresGoButTheMatchStays()=runBlocking{
        val now=System.currentTimeMillis();val n=Node(1);val old=n.film("old");val recent=Media("new",n.source,"Andere film (2015)",MediaKind.MOVIE,url="https://stream.invalid/new")
        n.save(old,now-151*MetadataRetention.DAY);n.save(recent,now-149*MetadataRetention.DAY);n.fetch(other,mutableListOf(),ExternalScore("tt1",8.4,1200))
        MetadataRetention.sweep(n.cache,n.md,n.db,now)
        assertNull(n.cache.readState(n.key(old)));assertNotNull(n.cache.match(n.key(old)));assertTrue(n.md.ratings().of(n.key(old)).isEmpty())
        assertNotNull(n.cache.readState(n.key(recent)));assertEquals(1,n.md.ratings().of(n.key(recent)).size)
    }
    @Test fun ratingsTableArrivesWithoutTouchingWhatIsStored()=runBlocking{
        val name="ratings-migrate-"+UUID.randomUUID()+".db"
        try{
            Room.databaseBuilder(context,MetadataCacheDb::class.java,name).build().also{
                it.cache().put(MetadataCacheRow("kept",Long.MAX_VALUE,1,ByteArray(1)));it.openHelper.writableDatabase.apply{execSQL("DROP TABLE metadata_rating");version=6};it.close()
            }
            val md=Room.databaseBuilder(context,MetadataCacheDb::class.java,name).addMigrations(MetadataCacheDb.MIGRATION_6_7,MetadataCacheDb.MIGRATION_7_8,MetadataCacheDb.MIGRATION_8_9,MetadataCacheDb.MIGRATION_9_10).build()
            try{assertEquals(listOf("kept"),md.cache().olderThan(2));assertTrue(md.ratings().of("kept").isEmpty())}finally{md.close()}
        }finally{context.deleteDatabase(name)}
    }
}
