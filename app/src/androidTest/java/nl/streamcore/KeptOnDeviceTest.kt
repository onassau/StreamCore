package nl.streamcore

import android.content.ComponentName
import android.graphics.Bitmap
import android.util.Base64
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import coil.decode.DataSource
import coil.fetch.SourceResult
import coil.request.Options
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import javax.crypto.spec.SecretKeySpec

/** What was fetched once stays, and what was answered once is not asked again before there is a reason to. */
@RunWith(AndroidJUnit4::class)
class KeptOnDeviceTest{
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
    private val folder=File(context.cacheDir,"kept-"+java.util.UUID.randomUUID())
    private val address="https://pictures.invalid/account/word/poster.jpg"
    private var now=1_800_000_000_000L
    private var limit=64*MIB
    private val store=PictureStore(folder,crypto,{limit},{now})
    @After fun clean(){folder.deleteRecursively()}

    private fun picture(color:Int=0xff336699.toInt()):ByteArray{
        val bitmap=Bitmap.createBitmap(8,12,Bitmap.Config.ARGB_8888).apply{eraseColor(color)}
        return ByteArrayOutputStream().also{bitmap.compress(Bitmap.CompressFormat.PNG,100,it);bitmap.recycle()}.toByteArray()
    }
    /** A provider that counts. */
    private inner class Provider(var code:Int=200,var body:ByteArray=picture(),var mark:String="\"one\"",var down:Boolean=false){
        val asked=java.util.Collections.synchronizedList(mutableListOf<Request>());var sent=0
        val client=OkHttpClient.Builder().addInterceptor{chain->
            asked+=chain.request();Thread.sleep(30)
            if(down)throw IOException("No connection")
            val same=code==200 && chain.request().header("If-None-Match")==mark
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).message("Fixture").code(if(same)304 else code)
                .apply{if(mark.isNotEmpty())header("ETag",mark)}.body((if(same)ByteArray(0) else body.also{sent++}).toResponseBody(null)).build()
        }.build()
        suspend fun ask(url:String=address):Pair<ByteArray,DataSource>{
            val result=PosterFetcher(url,Options(context),client){store}.fetch() as SourceResult
            return result.source.source().readByteArray() to result.dataSource
        }
    }

    @Test fun posterIsDownloadedOnceAndAfterAWeekOnlyAskedWhetherItChanged()=runBlocking{
        val provider=Provider()
        assertEquals(DataSource.NETWORK,provider.ask().second)
        now+=6*PictureStore.DAY
        assertEquals(DataSource.DISK,provider.ask().second);assertEquals(1,provider.asked.size)
        now+=2*PictureStore.DAY
        assertArrayEquals(provider.body,provider.ask().first)
        assertEquals("\"one\"",provider.asked.last().header("If-None-Match"));assertEquals(2,provider.asked.size);assertEquals(1,provider.sent)
        // That answer is good for another week.
        now+=6*PictureStore.DAY;provider.ask();assertEquals(2,provider.asked.size)
        now+=2*PictureStore.DAY;provider.body=picture(0xffcc2200.toInt());provider.mark="\"two\""
        assertArrayEquals(provider.body,provider.ask().first);assertEquals(2,provider.sent)
    }
    @Test fun oldPosterStaysWhenTheProviderIsAwayOrAnswersWithAPage()=runBlocking{
        val provider=Provider();val kept=provider.ask().first
        now+=8*PictureStore.DAY;provider.down=true
        assertArrayEquals(kept,provider.ask().first)
        provider.down=false;provider.mark="";provider.body="<html>Try again</html>".toByteArray()
        assertArrayEquals(kept,provider.ask().first)
        // Without an older one the page is not kept as if it were a poster.
        provider.ask("https://pictures.invalid/other.jpg");provider.ask("https://pictures.invalid/other.jpg")
        assertEquals(5,provider.asked.size)
        provider.code=404
        assertTrue(runCatching{provider.ask("https://pictures.invalid/none.jpg")}.exceptionOrNull() is ArtworkRefused)
    }
    @Test fun placesThatNeedTheSamePosterAtOnceDownloadItOnce()=runBlocking{
        val provider=Provider()
        List(6){async{provider.ask()}}.awaitAll()
        assertEquals(1,provider.asked.size)
    }
    @Test fun posterThatFliesPastIsNotAskedFor()=runBlocking{
        val provider=Provider()
        val card=launch{store.picture(address,POSTER_SETTLE_MS,{true}){provider.asked+=Request.Builder().url(address).build();null}}
        delay(20);card.cancel();card.join();delay(POSTER_SETTLE_MS)
        assertTrue(provider.asked.isEmpty())
    }
    @Test fun filesTellNothingAndTheOldestGoesFirst()=runBlocking{
        assertTrue(store.write(address,picture()))
        val file=folder.listFiles()!!.single()
        assertFalse(file.name.contains("poster"));assertFalse(String(file.readBytes(),Charsets.ISO_8859_1).let{it.contains("account") || it.contains("PNG")})
        // A file under another name does not open.
        file.copyTo(File(folder,file.name.reversed()));folder.listFiles()!!.filter{it!=file}.forEach{it.delete()}
        store.clear()
        val block=ByteArray(100_000)
        for(i in 1..4){now+=1000;store.write("p$i",block)}
        now+=1000;store.write(PictureStore.WIDE+"b",block)
        now+=2*PictureStore.DAY;assertNotNull(store.read("p1"))
        limit=250_000;store.trim()
        assertTrue(store.has("p1"));assertTrue(store.has("p4"));assertFalse(store.has("p2"));assertFalse(store.has(PictureStore.WIDE+"b"))
        now+=MetadataRetention.KEEP;assertNull(store.read("p1"))
    }

    private fun film(i:Int)=MetadataRecord("Example","$i","Film $i","MOVIE",2001,"Beschrijving van film $i. ".repeat(8),7.0,100)
    private suspend fun <T> metadata(pictures:Boolean=false,block:suspend (MetadataCacheDb,MetadataCache)->T):T{
        val db=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        if(pictures)db.pictures={store}
        try{return block(db,MetadataCache(db,crypto))}finally{db.close()}
    }
    @Test fun moreThanAThousandDescriptionsStayAndTheOldestGoesFirst()=runBlocking{metadata{db,cache->
        for(i in 1..1200)cache.save("k$i",film(i),1000L+i)
        assertEquals(film(1),cache.read("k1"));assertEquals(film(1200),cache.read("k1200"))
        assertEquals("Everything that is stored is looked through",1200,cache.known().rows.size)
        cache.save("k1",film(1),9000L)
        val beyond=db.cache().beyond(1000).toSet()
        assertEquals(200,beyond.size);assertFalse("k1" in beyond);assertTrue("k2" in beyond)
    }}
    @Test fun textIsPackedAndWhatWasStoredBeforeStillOpens()=runBlocking{metadata{db,cache->
        val json=MetadataCache.encodeJson(film(1)).toString()
        assertTrue(sealMetadata(crypto,"k",json).size<json.length)
        assertEquals(json,openMetadata(crypto,"k",sealMetadata(crypto,"k",json)))
        val record=film(1).copy(posterBase64=Base64.encodeToString(picture(),Base64.NO_WRAP))
        db.cache().put(MetadataCacheRow("old",Long.MAX_VALUE,1000L,crypto.seal("metadata:old",MetadataCache.encodeJson(record).toString())))
        assertEquals(record,cache.read("old"));assertTrue(cache.complete("old"))
    }}
    @Test fun picturesLiveBesideTheTextAndCanGoWithoutLosingIt()=runBlocking{metadata(true){db,cache->
        val record=film(1).copy(posterBase64=Base64.encodeToString(picture(),Base64.NO_WRAP),
            details=MetadataDetails(listOf("Drama"),90,backdropBase64=Base64.encodeToString(picture(0xff112233.toInt()),Base64.NO_WRAP)))
        val time=System.currentTimeMillis()
        cache.save("nl",record,time);cache.save("en",record,time)
        assertEquals(record,cache.read("nl"));assertEquals(2,folder.listFiles()!!.size)
        assertTrue(db.cache().retained("nl")!!.sealed.size<1000)
        assertTrue(cache.complete("nl"))
        folder.listFiles()!!.single{it.name.endsWith("-w")}.delete()
        cache.readState("nl")!!.let{assertTrue(it.complete);assertFalse(it.backdrop);assertEquals(record.overview,it.record.overview)}
        folder.listFiles()!!.forEach{it.delete()}
        cache.readState("nl")!!.let{assertFalse(it.complete);assertFalse(it.stale);assertNull(it.record.posterBase64)}
        assertFalse(cache.complete("nl"))
        // A title that has no poster at all is complete without one.
        cache.save("bare",film(2),time);assertTrue(cache.complete("bare"))
        assertFalse(cache.complete("bare",time+31*PictureStore.DAY));assertFalse(cache.complete("missing"))
    }}
    @Test fun cardHearsOnlyAboutItsOwnTitle()=runBlocking{metadata{_,cache->
        cache.save("a",film(1),1000L);val heard=mutableListOf<MetadataRowChange?>()
        val card=launch{cache.changes("a").collect{heard+=it}}
        suspend fun until(n:Int)=withTimeout(10_000){while(heard.size<n)delay(10)}
        until(1)
        for(i in 1..5){cache.save("b$i",film(i),1000L);delay(40)}
        assertEquals(1,heard.size)
        cache.save("a",film(1),2000L);until(2);cache.remove("a");until(3);assertNull(heard.last())
        card.cancel()
    }}
    @Test fun oldFilmsStayFreshLongerThanNewOnes(){
        val time=java.time.Instant.parse("2026-12-30T12:00:00Z").toEpochMilli()
        assertEquals(30*PictureStore.DAY,metadataFresh(film(1),time))
        for(record in listOf(film(1).copy(year=2025),film(1).copy(year=null),film(1).copy(kind="SERIES")))assertEquals(7*PictureStore.DAY,metadataFresh(record,time))
    }

    @Test fun undecidedTitleWaitsAWeekUnlessItGetsAnotherStream()=runBlocking{metadata{db,_->
        val choice=ExtensionChoice(ComponentName("fixture","fixture.Service"),"pin","fixture")
        val media=Media("a","one","Zemsta [Revenge]",MediaKind.MOVIE,url="https://stream.invalid/a")
        val catalog=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
        try{
            suspend fun keys()=RecentMetadataChecks.keys(context,media,choice,"nl-NL",emptySet(),
                stableId("company",*catalog.catalog().titleStreams("MOVIE",media.identity().key).toTypedArray()))
            suspend fun put(vararg items:Media){catalog.catalog().insert(items.map{crypto.row(it,"g")});for(s in items.map{it.source}.distinct())catalog.catalog().activate(ActiveCatalog(s,"MOVIE","g"))}
            put(media);val before=keys();val day=PictureStore.DAY
            RecentMetadataChecks.undecided(db,before,settled=true,now)
            assertTrue(RecentMetadataChecks.recentAutomatic(db,keys(),now+6*day))
            // Whoever opens the title is still offered the choice.
            assertFalse(RecentMetadataChecks.recent(db,keys(),now+1))
            assertFalse(RecentMetadataChecks.recentAutomatic(db,keys(),now+7*day))
            put(media.copy(id="other",title="Another title"));assertEquals(before,keys())
            put(media.copy(id="b",source="two"));assertFalse(RecentMetadataChecks.recentAutomatic(db,keys(),now+1))
            // Broken off halfway: an hour, not a week.
            RecentMetadataChecks.undecided(db,keys(),settled=false,now)
            assertTrue(RecentMetadataChecks.recentAutomatic(db,keys(),now+RecentMetadataChecks.RETRY-1))
            assertFalse(RecentMetadataChecks.recentAutomatic(db,keys(),now+RecentMetadataChecks.RETRY))
        }finally{catalog.close()}
    }}
    @Test fun sameStreamsAreNotComparedAgainAfterADayButNewEvidenceIs()=runBlocking{metadata{md,cache->
        val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
        try{
            val a=Media("a","one","NL | Bunt (2026)",MediaKind.SERIES);val b=a.copy(id="b",source="two",title="MULTI | Bunt [2026]")
            db.catalog().insert(listOf(a,b).map{crypto.row(it,"g")});for(s in listOf("one","two"))db.catalog().activate(ActiveCatalog(s,"SERIES","g"))
            val index=ProgressiveIdentityIndex(db,md,crypto);val task=PendingIdentity("SERIES","bunt",2,1L);val sources=listOf("one","two")
            assertFalse(index.recentlyBundled(task,sources));assertTrue(index.process(task,sources));assertTrue(index.recentlyBundled(task,sources))
            val left=md.openHelper.readableDatabase.query("SELECT MAX(expiresAt-checkedAt) FROM metadata_check").use{it.moveToFirst();it.getLong(0)}
            assertEquals(MetadataRetention.KEEP,left)
            // An import that changed nothing gives the same evidence, and the comparison itself still holds.
            val checks=md.openHelper.readableDatabase.query("SELECT COUNT(*) FROM metadata_check").use{it.moveToFirst();it.getInt(0)}
            db.catalog().insert(listOf(crypto.row(a,"h")));db.catalog().activate(ActiveCatalog("one","SERIES","h"));db.catalog().prune("one","SERIES","h")
            assertTrue(index.process(task,sources));assertTrue(index.recentlyBundled(task,sources))
            assertEquals(checks,md.openHelper.readableDatabase.query("SELECT COUNT(*) FROM metadata_check").use{it.moveToFirst();it.getInt(0)})
            val record=MetadataRecord("Example","42","Bunt","SERIES",2026,"",8.0,100)
            cache.save(metadataCacheKey(a,"nl-NL"),record,1000L,match=RememberedMetadataMatch("example/.Service","pin","Example","42","Bunt","SERIES",2026,2026))
            assertFalse(index.recentlyBundled(task,sources))
        }finally{db.close()}
    }}
    @Test fun storedScoresAreReadOnceAndThenOnlyWhatIsNew()=runBlocking{metadata{db,_->
        val dao=db.ratings();val book=RatingBook(dao);val prefs=RatingPreferences(context)
        fun row(key:String,rating:Double?)=MetadataRatingRow(key,"scores",rating,rating?.let{10},1L,"r",5L,false,null)
        dao.put(listOf(row("a",7.0),row("b",null)));val first=book.read(prefs)
        assertEquals(7.0,first.scores.getValue("a").getValue("scores").rating,.001);assertEquals(setOf("scores"),first.without["b"])
        // The row that was written last keeps its number.
        dao.put(listOf(row("b",6.0)));dao.put(listOf(row("a",null)));dao.put(listOf(row("a",8.0),row("c",5.0)))
        val next=book.read(prefs)
        assertEquals(mapOf("a" to 8.0,"b" to 6.0,"c" to 5.0),next.scores.mapValues{it.value.getValue("scores").rating});assertTrue(next.without.isEmpty())
        assertSame(next.scores,book.read(prefs).scores);assertEquals(7.0,first.scores.getValue("a").getValue("scores").rating,.001)
        dao.keepOwn(emptyList());assertTrue(book.read(prefs).scores.isEmpty())
    }}
}
