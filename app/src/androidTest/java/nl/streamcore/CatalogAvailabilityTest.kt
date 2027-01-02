package nl.streamcore

import androidx.paging.PagingSource
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.spec.SecretKeySpec

@RunWith(AndroidJUnit4::class)
class CatalogAvailabilityTest{
    @Test fun physicalReaderIgnoresStagingAndLogicalWritesAndReadsDuringWalWriter()=runBlocking{
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val name="catalog-availability-"+java.util.UUID.randomUUID()+".db"
        val db=Room.databaseBuilder(context,CatalogDb::class.java,name)
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING).build()
        val dao=db.catalog()
        val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+2).toByte()},"AES"))
        try{
            val rows=(0 until 84).map{Media("id-$it","demo","Film $it",MediaKind.MOVIE)}
            dao.insert(rows.map{crypto.row(it,"committed")})
            dao.activate(ActiveCatalog("demo","MOVIE","committed"))
            // Flush preceding invalidations before registering the reader.
            delay(300)
            val cards=CardEngine(db){crypto};val ahead=CatalogAhead()
            val scope=CatalogBrowseScope(listOf("demo"),MediaKind.MOVIE,BrowseChoice(sort=BrowseSort.TITLE_ASC),"",null,Long.MAX_VALUE,null)
            val source=cards.physicalSource(scope,null,null,ahead)
            val first=source.load(PagingSource.LoadParams.Refresh(null,40,false)) as PagingSource.LoadResult.Page<Int,Media>
            assertEquals(40,first.data.size)
            val entered=CompletableDeferred<Unit>()
            val release=CompletableDeferred<Unit>()
            val writer=launch(Dispatchers.IO){
                db.withTransaction{
                    dao.insert(listOf(crypto.row(rows.first().copy(title="Uncommitted"),"staged")))
                    db.identityIndex().putPending(listOf(PendingIdentity("MOVIE","film",0,1L)))
                    entered.complete(Unit)
                    withTimeout(12000){release.await()}
                }
            }
            var expected=emptyList<String>()
            try{
                assertTrue("Writer never entered its real Room transaction",withTimeoutOrNull(8000){entered.await();true}==true)
                println("Catalog WAL regression: writer entered, requesting physical append")
                val loaded=withTimeoutOrNull(8000){source.load(PagingSource.LoadParams.Append(40,40,false))}
                assertNotNull("Physical reader did not complete while writer held the transaction",loaded)
                println("Catalog WAL regression: append completed")
                val second=loaded as PagingSource.LoadResult.Page<Int,Media>
                assertEquals(40,second.data.size)
                assertFalse(second.data.any{it.title=="Uncommitted"})
                assertTrue(first.data.map{it.id}.toSet().intersect(second.data.map{it.id}.toSet()).isEmpty())
                expected=second.data.take(4).map{it.id}
                assertFalse(source.invalid)
            }finally{release.complete(Unit);writer.join()}
            delay(300)
            assertEquals(expected,cards.physicalAfter(first.data.last(),4,ahead).map{it.id})
            assertFalse(source.invalid)
            dao.setVisibility(VisibilityRule("demo","MOVIE","ITEM","id-0",true))
            withTimeout(5000){while(!source.invalid)delay(20)}
            assertTrue(source.invalid)
        }finally{db.close();context.deleteDatabase(name)}
    }
}
