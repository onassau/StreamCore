package nl.streamcore

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.spec.SecretKeySpec

/** One film stands with another one of the same name, because its title has no year. The user takes it out. */
@RunWith(AndroidJUnit4::class)
class WrongMatchDeviceTest{
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
    private val language="nl-NL"
    private val sources=listOf("one")
    private fun film(id:String,title:String)=Media(id,"one",title,MediaKind.MOVIE,"https://example.test/$id")
    private val dated=film("dated","NL | Gone by 60 Lights - 1974")
    private val plain=film("plain","NL | Gone by 60 Lights")
    private val english=film("english","EN | Gone by 60 Lights")
    private val wrong=film("wrong","NL | Gone by 60 Lights HEVC")
    private fun match(m:Media,id:String,title:String,year:Int,origin:String="AUTO_TITLE")=
        RememberedMetadataMatch("example/.Service","pin","Example",id,title,"MOVIE",year,m.identity().year,origin)
    private fun record(id:String,title:String,year:Int)=MetadataRecord("Example",id,title,"MOVIE",year,"",6.0,100)

    @Test fun aFilmThatTheUserTakesOutStaysOutAndIsFoundBesideTheOthers()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
        val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        try{
            db.catalog().insert(listOf(dated,plain,english,wrong).map{crypto.row(it,"a")})
            db.catalog().activate(ActiveCatalog("one","MOVIE","a"))
            val cache=MetadataCache(md,crypto,db);val index=ProgressiveIdentityIndex(db,md,crypto)
            val old=record("1974","Gone by 60 Lights",1974)
            suspend fun store(m:Media,r:MetadataRecord,origin:String="AUTO_TITLE")=
                cache.save(metadataCacheKey(m,language),r,identity=MetadataFilterIdentity.from(m),language=language,match=match(m,r.externalId,r.title,r.year!!,origin))
            suspend fun compare(){for(title in listOf(dated,wrong).map{it.identity().key}.distinct())assertTrue(index.process(PendingIdentity("MOVIE",title,2,1L),sources))}
            suspend fun versions(m:Media)=index.candidatesFor(m,sources).map{it.media.id}.toSet()
            suspend fun beside(m:Media,year:Int?)=WrongMatch.namesakes(db,cache,m,year,language,sources,versions(m).map{PhysicalCatalogKey("one",it)}.toSet())
            for(m in listOf(dated,plain,english,wrong))assertTrue(store(m,old))
            compare()
            assertNotEquals("Another title for the provider",dated.identity().key,wrong.identity().key)
            assertEquals(setOf("dated","plain","wrong"),versions(english))
            assertTrue(beside(english,1974).isEmpty())

            val locator=MetadataFilterIdentity.from(wrong)
            cache.refuse(locator,"Example","1974");compare()
            assertEquals("The others stay together",setOf("dated","plain"),versions(english))
            assertTrue(versions(wrong).isEmpty())
            assertNull(cache.match(metadataCacheKey(wrong,language)));assertNull(cache.read(metadataCacheKey(wrong,language)))
            assertTrue(md.links().byItem(listOf("wrong")).isEmpty())
            beside(english,1974).single().let{assertEquals("wrong",it.media.id);assertTrue(it.refused);assertNull(it.year)}
            assertTrue("Its own page leads back",beside(wrong,null).any{it.media.id=="dated"})

            // Nothing automatic brings it back, in no language and by no route.
            assertFalse(store(wrong,old));assertFalse(store(wrong,old,"PEER"));assertFalse(store(wrong,old,"DERIVED"))
            assertNull(cache.match(metadataCacheKey(wrong,language)))

            // The right film may be found by itself. It stays beside the others, now with its year.
            assertTrue(store(wrong,record("2000","Gone by Sixty Lights",2000)));compare()
            assertEquals(setOf("dated","plain"),versions(english))
            assertEquals(2000,beside(english,1974).single().year)
            assertFalse(beside(wrong,2000).isEmpty())

            // The user can come back on it.
            assertTrue(cache.accept(locator,language,old,match(english,"1974",old.title,1974),null));compare()
            assertEquals(setOf("dated","plain","wrong"),versions(english))
            assertTrue(cache.refused(locator).isEmpty())
            assertEquals("MANUAL",cache.match(metadataCacheKey(wrong,language))?.origin)
        }finally{db.close();md.close()}
    }
    @Test fun withTheSameProviderTitleTheOthersStayTogetherToo()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
        val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        try{
            db.catalog().insert(listOf(dated,plain,english).map{crypto.row(it,"a")})
            db.catalog().activate(ActiveCatalog("one","MOVIE","a"))
            val cache=MetadataCache(md,crypto,db);val index=ProgressiveIdentityIndex(db,md,crypto)
            for(m in listOf(dated,plain,english))cache.save(metadataCacheKey(m,language),record("1974","Gone by 60 Lights",1974),
                identity=MetadataFilterIdentity.from(m),language=language,match=match(m,"1974","Gone by 60 Lights",1974))
            cache.refuse(MetadataFilterIdentity.from(plain),"Example","1974")
            assertTrue(index.process(PendingIdentity("MOVIE",plain.identity().key,2,1L),sources))
            assertEquals(listOf("english"),index.candidatesFor(dated,sources).map{it.media.id})
            assertTrue(index.candidatesFor(plain,sources).isEmpty())
            assertEquals(setOf("dated","english"),index.validatedMembers("MOVIE",plain.identity().key,sources).map{it.id}.toSet())
        }finally{db.close();md.close()}
    }
}
