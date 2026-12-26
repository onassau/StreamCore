package nl.streamcore

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.spec.SecretKeySpec

@RunWith(AndroidJUnit4::class)
class RealKnowledgeCacheDeviceTest {
    @Test fun explicitPhysicalConfirmationSurvivesPayloadEvictionAndDoesNotPromotePeers() = runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
        val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
        try {
            val a=Media("fixture-a","fixture-source","NL | Fictional title - 2020",MediaKind.MOVIE)
            val b=a.copy(id="fixture-b",title="EN | Fictional title - 2020")
            db.catalog().insert(listOf(a,b).map{crypto.row(it,"fixture-generation")})
            db.catalog().activate(ActiveCatalog(a.source,"MOVIE","fixture-generation"))
            val row=db.catalog().knowledgePilotRows(listOf(a.source),"MOVIE",SearchNormalizer.normalize(a.title),2020).single()
            val selection=RealSelection(a.source,"MOVIE",SearchNormalizer.normalize(a.title),2020)
            val cache=MetadataCache(md,crypto,db)
            val record=MetadataRecord("fixture","fixture-id","Fictional title","MOVIE",2020,"",null,null)
            val manual=RememberedMetadataMatch("fixture/.Service","fixture-pin","fixture","fixture-id",
                record.title,"MOVIE",2020,2020,"MANUAL")
            val key=metadataCacheKey(a.copy(presentationKey="bundle"),"nl-NL")
            val peerKey=metadataCacheKey(b,"nl-NL")
            cache.save(key,record,identity=MetadataFilterIdentity.from(a),language="nl-NL")
            assertNull(cache.match(key)) // legacy payload is not authenticated confirmation
            val previous=cache.readState(key)
            assertTrue(cache.save(key,record,identity=MetadataFilterIdentity.from(a),language="nl-NL",match=manual,
                refreshOf=previous,expectedMatch=null,requireUnchanged=true))
            cache.save(peerKey,record,identity=MetadataFilterIdentity.from(b),language="nl-NL",match=manual.copy(origin="DERIVED"))
            val item=RealLocalItem(selection,row,"example.invalid","fixture","nl-NL",cache.match(key))
            assertEquals(key,item.cacheKey)
            assertEquals(RealMatchStatus.READY,realMatchStatus(item,true))
            assertNull(cache.match(metadataCacheKey(a,"en-US")))
            assertEquals("DERIVED",cache.match(peerKey)?.origin)
            md.cache().removePayloads(listOf(key))
            assertNull(cache.readState(key))
            assertEquals(manual,cache.match(key))
            // A stale CAS must not replace the human-confirmed choice.
            assertFalse(cache.save(key,record,identity=MetadataFilterIdentity.from(a),language="nl-NL",
                match=manual.copy(origin="AUTO_TITLE"),expectedMatch=null,requireUnchanged=true))
            assertFalse(cache.save(key,record,identity=MetadataFilterIdentity.from(a),language="nl-NL",
                match=manual,expectedMatch=manual,requireUnchanged=true,guard={false}))
            assertEquals(manual,cache.match(key))
        } finally { db.close();md.close() }
    }
}
