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
class MetadataDigestDeviceTest{
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
    private val identity=MetadataFilterIdentity("private-source","private-id","Original title","MOVIE",null)
    private val key=identity.key("nl-NL")
    private fun record(votes:Int)=MetadataRecord("Example","42","Synthetic title","MOVIE",2001,"Text",8.0,votes,details=MetadataDetails(genres=listOf("Drama")))
    private suspend fun MetadataCache.all()=digests(stamps().first())

    @Test fun aDigestFollowsItsDescription()=runBlocking{
        val name="digest-"+UUID.randomUUID()+".db"
        fun open()=Room.databaseBuilder(context,MetadataCacheDb::class.java,name).addMigrations(MetadataCacheDb.MIGRATION_8_9).build()
        try{
            var db=open();var cache=MetadataCache(db,crypto)
            cache.save(key,record(100),1000,identity,"nl-NL");cache.save("legacy",record(5),1000)
            assertEquals(setOf(key,"legacy"),cache.all().keys)
            assertEquals(cache.filterEntry(key,1001),cache.all()[key]);assertEquals(2,db.digests().count())
            assertFalse(String(db.digests().current(listOf(key)).single().sealed,Charsets.ISO_8859_1).contains("private-source"))
            // Saved again, also within the same millisecond, the old one is gone everywhere.
            cache.save(key,record(200),1000,identity,"nl-NL");assertEquals(1,db.digests().count())
            assertEquals(200,cache.all().getValue(key).record.votes)
            // After a restart they are read from the store.
            db.close();db=open();cache=MetadataCache(db,crypto)
            assertEquals(2,db.digests().count());assertEquals(200,cache.digest(key)?.record?.votes)
            cache.remove(key,identity,"nl-NL");assertNull(cache.digest(key));assertEquals(1,db.digests().count())
            cache.clear();assertTrue(cache.all().isEmpty());assertEquals(0,db.digests().count())
            db.close()
        }finally{context.deleteDatabase(name)}
    }
    @Test fun theTableArrivesWithoutTouchingWhatIsStored()=runBlocking{
        val name="digest-migrate-"+UUID.randomUUID()+".db"
        try{
            Room.databaseBuilder(context,MetadataCacheDb::class.java,name).build().also{
                MetadataCache(it,crypto).save(key,record(7),1000,identity,"nl-NL")
                it.openHelper.writableDatabase.apply{execSQL("DROP TABLE metadata_digest");version=8};it.close()
            }
            val db=Room.databaseBuilder(context,MetadataCacheDb::class.java,name).addMigrations(MetadataCacheDb.MIGRATION_8_9).build()
            try{assertEquals(7,MetadataCache(db,crypto).all().getValue(key).record.votes);assertEquals(1,db.digests().count())}finally{db.close()}
        }finally{context.deleteDatabase(name)}
    }
}
