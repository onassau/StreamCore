package nl.streamcore

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KnownTitlesDeviceTest{
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
    private val identity=MetadataFilterIdentity("private-source","private-id","Original title","MOVIE",null)
    private val key=identity.key("nl-NL")
    private fun record(votes:Int)=MetadataRecord("Example","42","Synthetic title","MOVIE",2001,"Text",8.0,votes,details=MetadataDetails(genres=listOf("Drama")))
    private suspend fun MetadataCache.all()=known().rows
    private suspend fun <T> stores(block:suspend (CatalogDb,MetadataCacheDb,MetadataCache)->T):T{
        val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build();val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        try{return block(db,md,MetadataCache(md,crypto))}finally{db.close();md.close()}
    }

    @Test fun whatIsKnownFollowsTheDescription()=runBlocking{
        val name="known-"+UUID.randomUUID()+".db"
        fun open()=Room.databaseBuilder(context,MetadataCacheDb::class.java,name).build()
        try{
            var db=open();var cache=MetadataCache(db,crypto)
            cache.save(key,record(100),1000,identity,"nl-NL");cache.save("legacy",record(5),1000)
            assertEquals(setOf(key,"legacy"),cache.all().keys)
            assertEquals(KnownTitle.of(key,cache.filterEntry(key,1001)!!),cache.all()[key]);assertEquals(cache.known(key),cache.all()[key]);assertEquals(2,db.digests().count())
            assertFalse(String(db.digests().some(listOf(key)).single().sealed,Charsets.ISO_8859_1).contains("private-source"))
            val before=cache.known();assertSame("Nothing new, nothing done",before.rows,cache.known().rows)
            // Saved again, also within the same millisecond, the old one is gone everywhere.
            cache.save(key,record(200),1000,identity,"nl-NL");assertEquals(2,db.digests().count())
            assertEquals(200,cache.all().getValue(key).votes);assertNotEquals(before.revision,cache.known().revision)
            // The last one that was written keeps its number.
            cache.save(key,record(300),1000,identity,"nl-NL");assertEquals(300,cache.all().getValue(key).votes)
            // After a restart they are read from the store.
            db.close();db=open();cache=MetadataCache(db,crypto)
            assertEquals(2,cache.all().size);assertEquals(300,cache.all().getValue(key).votes)
            cache.remove(key,identity,"nl-NL");assertNull(cache.known(key));assertEquals(setOf("legacy"),cache.all().keys);assertEquals(1,db.digests().count())
            cache.clear();assertTrue(cache.all().isEmpty());assertEquals(0,db.digests().count())
            db.close()
        }finally{context.deleteDatabase(name)}
    }
    @Test fun numbersThatAreUsedAgainAreNotTakenForTheOldTitle()=runBlocking{stores{_,db,cache->
        for(k in listOf("a","b","c"))cache.save(k,record(1),1000)
        assertEquals(3,cache.all().size)
        cache.remove("b");cache.remove("c");cache.save("c",record(2),1000);cache.save("b",record(3),1000)
        assertEquals(listOf(1,3,2),listOf("a","b","c").map{cache.all().getValue(it).votes})
        cache.clear();for(k in listOf("a","b","c"))cache.save(k,record(9),1000)
        assertEquals(setOf(9),cache.all().values.map{it.votes}.toSet())
        // Also when another part of the app removes one without telling.
        db.cache().remove("a");assertEquals(setOf("b","c"),cache.all().keys)
        // A description that cannot be used is passed over, and not read again each time.
        db.cache().put(MetadataCacheRow("broken",Long.MAX_VALUE,1000L,ByteArray(40)))
        assertEquals(setOf("b","c"),cache.all().keys);assertEquals(3,db.digests().count())
    }}
    @Test fun whatWasStoredByEarlierVersionsIsReadOnce()=runBlocking{
        val name="known-migrate-"+UUID.randomUUID()+".db"
        fun build()=Room.databaseBuilder(context,MetadataCacheDb::class.java,name).addMigrations(MetadataCacheDb.MIGRATION_8_9,MetadataCacheDb.MIGRATION_9_10).build()
        try{
            for(from in listOf(8,9)){
                build().also{
                    MetadataCache(it,crypto).save(key,record(7),1000,identity,"nl-NL")
                    it.openHelper.writableDatabase.apply{if(from==8)execSQL("DROP TABLE metadata_digest") else execSQL("UPDATE metadata_digest SET sealed=x'00'");version=from};it.close()
                }
                val db=build()
                try{assertEquals(7,MetadataCache(db,crypto).all().getValue(key).votes);assertEquals(1,db.digests().count())}finally{db.close()}
                context.deleteDatabase(name)
            }
        }finally{context.deleteDatabase(name)}
    }
    private fun film(i:Int)=Media("f$i","s","Film ${"n${i}n"}, 'é' (2001)",MediaKind.MOVIE,"")
    @Test fun filtersSearchAndRecommendationsUseEverythingThatIsStored()=runBlocking{stores{db,_,cache->
        val dao=db.catalog();val n=2500;val ids=listOf("s")
        dao.insert((1..n).map{crypto.row(film(it),"g")});dao.activate(ActiveCatalog("s","MOVIE","g"))
        for(i in 1..n){
            val id=MetadataFilterIdentity.from(film(i));val title="Vertaling ${i}x"
            val record=MetadataRecord("Example","$i",title,"MOVIE",2001,"",if(i==1)9.5 else 5.0,100,
                details=MetadataDetails(genres=listOf(if(i<=2)"Western" else "Drama")),extended=MetadataExtended(crew=listOf(MetadataCredit(if(i<=2)"Maker" else "Maker $i","Director"))))
            assertTrue(cache.save(id.key("nl-NL"),record,1000L+i,id,"nl-NL",RememberedMetadataMatch("app/.Service","pin","Example","$i",title,"MOVIE",2001,2001)))
        }
        val generations=dao.metadataGenerations(ids,"MOVIE").first()
        suspend fun keys(f:MetadataFilterChoice)=resolveMetadataTokens(cache.known().rows.values,dao,generations,"MOVIE","nl-NL",f)
        suspend fun count(keys:KeyList?=null,search:String="",aliases:KeyList=KeyList.NONE)=dao.resultCount(ids,"MOVIE","",search,false,metadataKeys=keys,searchAliasKeys=aliases).first()
        // The first two were stored longest ago.
        assertEquals(1,count(keys(MetadataFilterChoice(minRating=9.0))))
        assertEquals(2,count(keys(MetadataFilterChoice(genre="western"))))
        assertEquals(n-2,count(keys(MetadataFilterChoice(genre="Drama"))))
        assertEquals(0,count(KeyList.NONE))
        // Both ways of asking the catalog agree on a long list.
        val drama=keys(MetadataFilterChoice(genre="Drama"))
        val scope=CatalogBrowseScope(ids,MediaKind.MOVIE,BrowseChoice(sort=BrowseSort.TITLE_ASC),"",null,Long.MAX_VALUE,drama)
        assertEquals(n-2,(0 until n step 160).flatMap{db.readPhysicalWindow(scope,null,null,it,160)}.map{it.id}.toSet().size)
        val documents=resolveSearchAliases(cache,ids.toSet(),"MOVIE")
        assertEquals(0,count(search="vertaling 1x"))
        assertEquals("1, 11, 21 and so on",n/10,count(search="vertaling 1x",aliases=searchAliasKeys("vertaling 1x",documents)))
        assertEquals(n,count(search="vertaling",aliases=searchAliasKeys("vertaling",documents)))
        PersonalLibraryRepository(db,ProfileContext.LOCAL).toggle(LibraryCollection.FAVORITE,LibraryMediaRef.from(film(1)))
        val found=RecommendationEngine(db,cache.db,crypto,{ids}).compute(ProfileContext.LOCAL.id,false)
        assertEquals("f2",found.first().key.id)
    }}
}
