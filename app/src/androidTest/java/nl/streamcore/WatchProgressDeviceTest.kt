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
class WatchProgressDeviceTest {
    @Test fun encryptedCheckpointSurvivesReopeningAndIsProfileScoped():Unit=runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val name="watch-${java.util.UUID.randomUUID()}.db"
        val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
        val movie=Media("m","s","Example film",MediaKind.MOVIE,"https://example.test/watch")
        val first=watchCheckpoint(movie,500,2000,111)!!
        var db=Room.databaseBuilder(context,CatalogDb::class.java,name).build()
        try{
            db.watchProgress().put(first.toRow(crypto))
            db.watchProgress().put(first.copy(position=1000).toRow(crypto,"other"))
            db.close()
            db=Room.databaseBuilder(context,CatalogDb::class.java,name).build()
            val row=db.watchProgress().read(DEFAULT_WATCH_PROFILE).single()
            assertEquals(first,row.decode(crypto))
            assertEquals(1000L,db.watchProgress().read("other").single().decode(crypto).position)
            assertFalse(String(row.sealed,Charsets.UTF_8).contains("Example film"))
            assertTrue(runCatching{row.copy(profile="other").decode(crypto)}.isFailure)
            db.watchProgress().put(first.copy(position=200,lastPlayed=222).toRow(crypto))
            assertEquals(200L,db.watchProgress().read(DEFAULT_WATCH_PROFILE).single().decode(crypto).position)
            val removed=watchEdit(first,WatchEdit.REMOVE,333)
            db.watchProgress().put(removed.toRow(crypto))
            assertEquals(removed,db.watchProgress().read(DEFAULT_WATCH_PROFILE).single().decode(crypto))
        }finally{db.close();context.deleteDatabase(name)}
    }
}
