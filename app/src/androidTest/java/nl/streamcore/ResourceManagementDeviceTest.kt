package nl.streamcore

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.spec.SecretKeySpec

@RunWith(AndroidJUnit4::class)
class ResourceManagementDeviceTest{
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
    @Test fun deferredOnlyDelaysNewPositiveLinksAndNeverOverridesRejection()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
        val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        val a=Media("a","one","NL | Film (2026)",MediaKind.MOVIE)
        val b=a.copy(id="b",title="MULTI | Film (2026)")
        val c=a.copy(id="c",title="Other (2026)")
        val d=c.copy(id="d",title="NL | Other (2026)")
        val sources=listOf("one");val scope=identitySourceScope(sources)
        val dao=db.identityIndex();val index=ProgressiveIdentityIndex(db,md,crypto)
        try{
            db.catalog().insert(listOf(a,b,c,d).map{crypto.row(it,"gen")})
            db.catalog().activate(ActiveCatalog("one","MOVIE","gen"))
            assertTrue(index.process(PendingIdentity("MOVIE","film",2,1L),sources))
            val cutoff=android.os.SystemClock.elapsedRealtimeNanos()
            suspend fun count(at:Long)=db.catalog().groupedCount(sources,"MOVIE","","",false,session=IdentityPublication.session.value,sourceScope=scope,cutoff=at).first()
            assertEquals(3,count(cutoff))
            assertTrue(index.process(PendingIdentity("MOVIE","other",2,1L),sources))
            assertEquals(3,count(cutoff))
            assertEquals(2,count(Long.MAX_VALUE))
            assertEquals(1,dao.newerPublications("MOVIE",IdentityPublication.session.value,scope,cutoff).first())
            val links=dao.publishedMembers("MOVIE",sources,listOf("a","b","c","d"),IdentityPublication.session.value,scope).first()
            assertEquals(2,projectLoaded(listOf(a,b,c,d),links).size)
            index.review(a,b,sources,"REJECT")
            assertEquals(4,count(cutoff))
            assertEquals(3,count(Long.MAX_VALUE)) // unrelated later publication survives scoped rejection
            val after=dao.publishedMembers("MOVIE",sources,listOf("a","b","c","d"),IdentityPublication.session.value,scope).first()
            assertTrue(after.none{it.id=="a"||it.id=="b"})
            assertEquals(setOf("c","d"),after.map{it.id}.toSet())
            resetDerivedIndex(db)
            assertEquals(0,dao.memberCount());assertEquals(0,dao.bucketCount());assertEquals(1,dao.reviewCount())
            assertTrue(index.candidatesFor(a,sources).any{it.media.id=="b" && it.confidence==LocalVersionConfidence.REJECTED})
            assertEquals(4,db.catalog().resultCount(sources,"MOVIE","","",false).first())
        }finally{db.close();md.close()}
    }
    @Test fun budgetStopsNewCheckpointsWithoutDeletingReviews()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
        val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        val a=Media("a","one","Film (2026)",MediaKind.MOVIE)
        val b=a.copy(id="b")
        val ids=listOf("one")
        val task=PendingIdentity("MOVIE","film",2,1L)
        val dao=db.identityIndex();val index=ProgressiveIdentityIndex(db,md,crypto)
        try{
            db.catalog().insert(listOf(a,b).map{crypto.row(it,"gen")})
            db.catalog().activate(ActiveCatalog("one","MOVIE","gen"))
            dao.putPending(listOf(task))
            assertFalse(index.process(task,ids,IndexBudget(1L,1L)))
            assertEquals(1,dao.pendingCount())
            assertEquals(0,dao.bucketCount())
            assertTrue(index.process(task,ids,IndexBudget(25*MIB,dao.estimatedBytes())))
            assertEquals(2,dao.memberCount())
            assertTrue(dao.estimatedBytes()>0)
            index.review(a,b,ids,"CONFIRM")
            assertEquals(1,dao.reviewCount())
            resetDerivedIndex(db)
            assertEquals(1,dao.reviewCount())
            assertEquals(0,dao.memberCount())
            assertTrue(index.process(task,ids,IndexBudget(25*MIB,dao.estimatedBytes())))
            assertTrue(index.validatedMembers("MOVIE","film",ids).all{it.confidence=="USER_CONFIRMED"})
        }finally{db.close();md.close()}
    }
    @Test fun stalePayloadSurvivesUnrelatedWritesAndCannotOverwriteNewDecision()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        try{
            val cache=MetadataCache(db,crypto)
            val record=MetadataRecord("Example","42","Film","MOVIE",2026,"old",7.0,12)
            val match=RememberedMetadataMatch("example/.Service","pin","Example","42","Film","MOVIE",2026,2026)
            val now=1000L+MetadataProtocol.TTL
            cache.save("key",record,1000L,match=match)
            val stale=cache.readState("key",now)!!
            assertTrue(stale.stale)
            cache.save("unrelated",record,now)
            assertEquals(record,cache.read("key",now))
            assertEquals(match,cache.match("key"))
            cache.save("key",record.copy(overview="fresh"),now,match=match,refreshOf=stale,expectedMatch=match,requireUnchanged=true)
            assertFalse(cache.readState("key",now)!!.stale)
            assertEquals("fresh",cache.read("key",now)!!.overview)
            cache.save("key",record.copy(overview="outdated result"),now+1L,match=match,refreshOf=stale,expectedMatch=match,requireUnchanged=true)
            assertEquals("fresh",cache.read("key",now)!!.overview)
            cache.remove("key")
            cache.save("key",record,now+2L,match=match,refreshOf=stale,expectedMatch=match,requireUnchanged=true)
            assertNull(cache.read("key",now))
        }finally{db.close()}
    }
}
