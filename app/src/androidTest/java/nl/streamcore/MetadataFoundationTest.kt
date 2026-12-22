package nl.streamcore

import android.content.Intent
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.spec.SecretKeySpec

@RunWith(AndroidJUnit4::class)
class MetadataFoundationTest {
    @Test fun completedChecksAreSharedAcrossPrioritiesAndExpire()=runBlocking{
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        try{
            val now=1_000_000L
            val keys=listOf("synthetic-stream","synthetic-confirmed-bundle")
            assertFalse(RecentMetadataChecks.recent(db,keys,now))
            RecentMetadataChecks.completed(db,keys,now)
            assertTrue(RecentMetadataChecks.recent(db,listOf("synthetic-confirmed-bundle"),now+1))
            assertFalse(RecentMetadataChecks.recent(db,listOf("changed-stream"),now+1))
            assertFalse(RecentMetadataChecks.recent(db,keys,now+RecentMetadataChecks.TTL))
            db.cache().clearChecks()
            assertFalse(RecentMetadataChecks.recent(db,keys,now+2))
        }finally{db.close()}
    }
    @Test fun requestContainsOnlyAllowedFieldsAndResponseRequiresNonce(){
        val q=MetadataQuery("Test","MOVIE",2001,"nl-NL")
        val request=metadataIntent(q,"nonce")
        assertEquals(setOf("version","nonce","title","kind","year","language"),request.extras!!.keySet())
        assertNull(request.data)
        val result=Intent().putExtra("version",1).putExtra("nonce","nonce").putExtra("kind","MOVIE")
            .putExtra("provider","Test provider").putExtra("externalId","42").putExtra("title","Test")
            .putExtra("year",2001).putExtra("rating",8.0)
        assertNotNull(metadataResult(result,"nonce","MOVIE"))
        assertNull(metadataResult(result,"wrong","MOVIE"))
        assertNull(metadataResult(result,"nonce","SERIES"))
        assertNull(metadataResult(result.putExtra("rating",99.0),"nonce","MOVIE"))
    }
    @Test fun optionalInlinePosterIsBoundedAndNeverAnExternalUrl(){
        val bitmap=android.graphics.Bitmap.createBitmap(32,48,android.graphics.Bitmap.Config.ARGB_8888)
        val out=java.io.ByteArrayOutputStream()
        try{
            assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out))
            val encoded=safePosterBase64(out.toByteArray())
            assertNotNull(encoded)
            val decoded=decodeMetadataPoster(encoded)
            assertNotNull(decoded)
            assertEquals(32,decoded!!.width)
            decoded.recycle()
            assertNull(safePosterBase64("https://example.test/a.jpg".toByteArray()))
            assertNull(safePosterBase64(ByteArray(MetadataProtocol.MAX_POSTER_BYTES+1)))
            assertNull(decodeMetadataPoster("not valid"))
            val result=Intent().putExtra("version",1).putExtra("nonce","nonce").putExtra("kind","MOVIE")
                .putExtra("provider","Example").putExtra("externalId","42").putExtra("title","Test")
                .putExtra("poster",out.toByteArray())
            assertEquals(encoded,metadataResult(result,"nonce","MOVIE")?.posterBase64)
        }finally{bitmap.recycle()}
    }
    @Test fun detailPayloadIsOptionalBoundedAndRoundTrips(){
        val details=MetadataDetails(listOf("Drama"),110,"en","12","NL")
        val encoded=MetadataDetailCodec.encode(details)
        assertEquals(details,MetadataDetailCodec.parse(encoded,"MOVIE"))
        assertNull(MetadataDetailCodec.parse("{\"runtime\":-1}","MOVIE"))
        assertNull(MetadataDetailCodec.parse("x".repeat(MetadataDetailCodec.MAX_JSON+1),"MOVIE"))
        val series=MetadataDetails(seasons=2,episodes=listOf(MetadataEpisode(1,1,"Pilot","Summary",42)))
        assertEquals(series,MetadataDetailCodec.parse(MetadataDetailCodec.encode(series),"SERIES"))
        assertNull(MetadataDetailCodec.parse(MetadataDetailCodec.encode(series),"MOVIE"))
        val result=Intent().putExtra("version",1).putExtra("nonce","nonce").putExtra("kind","MOVIE")
            .putExtra("provider","Example").putExtra("externalId","42").putExtra("title","Test")
            .putExtra("details",encoded)
        assertEquals(details,metadataResult(result,"nonce","MOVIE")?.details)
        result.removeExtra("details")
        assertNotNull(metadataResult(result,"nonce","MOVIE"))
    }
    @Test fun extendedPayloadRoundTripsAndTrailerRequestsDoNotCarryUrls(){
        val e=MetadataExtended(cast=listOf(MetadataCredit("Example Actor","Lead")),
            crew=listOf(MetadataCredit("Example Director","Director")),companies=listOf("Example Studio"),
            related=listOf(MetadataRelated("Another film","MOVIE",2002)),
            trailers=listOf(MetadataTrailer("Official preview","en")),
            identifiers=listOf(MetadataOpaqueId("example","abc42")))
        val raw=MetadataExtendedCodec.encode(e)
        assertEquals(e,MetadataExtendedCodec.parse(raw))
        assertNull(MetadataExtendedCodec.parse("x".repeat(MetadataExtendedCodec.MAX_JSON+1)))
        assertNull(MetadataExtendedCodec.parse("{\"related\":[{\"title\":\"X\",\"kind\":\"TV\"}]}"))
        assertNull(MetadataExtendedCodec.parse("{\"cast\":{}}"))
        val result=Intent().putExtra("version",1).putExtra("nonce","nonce").putExtra("kind","MOVIE")
            .putExtra("provider","Example").putExtra("externalId","42").putExtra("title","Test")
            .putExtra("extended",raw)
        assertEquals(e,metadataResult(result,"nonce","MOVIE")?.extended)
        result.putExtra("extended","invalid")
        assertNotNull(metadataResult(result,"nonce","MOVIE"))
        assertNull(metadataResult(result,"nonce","MOVIE")?.extended)
        val request=metadataTrailerIntent(MetadataQuery("Test","MOVIE",2001,"nl-NL"),e.trailers.first())
        assertEquals(MetadataProtocol.TRAILER_ACTION,request.action)
        assertEquals(setOf("version","title","kind","year","language","trailerTitle"),request.extras!!.keySet())
        assertNull(request.data)
        assertNull(request.component)
        assertNull(request.`package`)
    }
    @Test fun filterLocatorsRemainEncryptedAndBackwardCompatible()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext,MetadataCacheDb::class.java).build()
        try{
            val cache=MetadataCache(db,CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES")))
            val record=MetadataRecord("Example","42","Synthetic title","MOVIE",2001,"",8.0,100)
            val identity=MetadataFilterIdentity("private-source","private-id","Original title","MOVIE",null)
            val key=identity.key("nl-NL")
            cache.save(key,record,1000,identity,"nl-NL")
            assertEquals(identity,cache.filterEntry(key,1001)?.identity)
            assertEquals("nl-NL",cache.filterEntry(key,1001)?.language)
            assertFalse(String(db.cache().get(key,1001)!!.sealed,Charsets.ISO_8859_1).contains("private-source"))
            cache.save("legacy",record,1000)
            assertNull(cache.filterEntry("legacy",1001)?.identity)
            assertEquals(record,cache.filterEntry("legacy",1001)?.record)
            assertEquals(record,cache.filterEntry(key,1000+MetadataProtocol.TTL)?.record)
        }finally{db.close()}
    }
    @Test fun rememberedIdentitySurvivesExpiryAndIsRemovedWithMetadata()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext,MetadataCacheDb::class.java).build()
        try{
            val cache=MetadataCache(db,CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES")))
            val record=MetadataRecord("Example","42","Synthetic title","MOVIE",2012,"",8.0,100)
            val match=RememberedMetadataMatch("example/.Service","synthetic-pin","Example","42","Synthetic title","MOVIE",2012,null)
            cache.save("key",record,1000,match=match)
            assertEquals(match,cache.match("key"))
            assertEquals(record,cache.read("key",1000+MetadataProtocol.TTL))
            assertTrue(cache.readState("key",1000+MetadataProtocol.TTL)!!.stale)
            db.cache().prune(1000+MetadataProtocol.TTL)
            assertEquals(match,cache.match("key"))
            assertFalse(String(db.cache().match("key")!!.sealed,Charsets.ISO_8859_1).contains("Synthetic title"))
            cache.remove("key");assertNull(cache.match("key"))
            cache.save("key",record,1000,match=match)
            cache.clear();assertNull(cache.match("key"))
        }finally{db.close()}
    }
    @Test fun cacheIsEncryptedScopedRetainedAndRemovable()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext,MetadataCacheDb::class.java).build()
        try{
            val cache=MetadataCache(db,CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES")))
            val record=MetadataRecord("Example","42","Synthetic title","MOVIE",2001,"Synthetic overview",8.0,100)
            cache.save("key",record,1000)
            assertEquals(record,cache.read("key",1001))
            assertNull(cache.read("other",1001))
            assertEquals(record,cache.read("key",1000+MetadataProtocol.TTL))
            assertTrue(cache.readState("key",1000+MetadataProtocol.TTL)!!.stale)
            assertFalse(String(db.cache().get("key",1001)!!.sealed,Charsets.ISO_8859_1).contains("Synthetic"))
            cache.remove("key")
            assertNull(cache.read("key",1001))
            val posterRecord=record.copy(posterBase64="YWJjZA==")
            val detailRecord=posterRecord.copy(details=MetadataDetails(listOf("Drama"),90,"en","12","NL"))
            val extendedRecord=detailRecord.copy(extended=MetadataExtended(cast=listOf(MetadataCredit("Synthetic actor","Lead"))))
            cache.save("extended-key",extendedRecord,1000)
            assertEquals(extendedRecord,cache.read("extended-key",1001))
            assertFalse(String(db.cache().get("extended-key",1001)!!.sealed,Charsets.ISO_8859_1).contains("Synthetic actor"))
            cache.save("detail-key",detailRecord,1000)
            assertEquals(detailRecord,cache.read("detail-key",1001))
            cache.save("poster-key",posterRecord,1000)
            assertEquals(posterRecord,cache.read("poster-key",1001))
            cache.save("nl-key",record,1000)
            cache.save("en-key",record,1000)
            cache.clear()
            assertNull(cache.read("nl-key",1001))
            assertNull(cache.read("en-key",1001))
            assertNull(cache.read("poster-key",1001))
            assertNull(cache.read("detail-key",1001))
            assertNull(cache.read("extended-key",1001))
        }finally{db.close()}
    }
}
