package nl.streamcore

import androidx.room.Room
import androidx.room.withTransaction
import androidx.paging.PagingSource
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import javax.crypto.spec.SecretKeySpec

@RunWith(AndroidJUnit4::class)
class CatalogIntegrationTest {
    private lateinit var db:CatalogDb
    private lateinit var dao:CatalogDao
    private val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
    @Before fun setup() {
        db=Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext,CatalogDb::class.java).build()
        dao=db.catalog()
    }
    @After fun close(){db.close()}
    private fun media(i:Int):Media=Media("id-$i","demo","Movie "+i.toString().padStart(6,'0'),MediaKind.MOVIE,"https://example.test/movie/u/p/$i.mp4","Films")
    @Test fun hundredThousandRecordsRemainPagedAndPrivate()=runBlocking {
        val gen="large"
        for(start in 0 until 100000 step CatalogEngine.BATCH){
            val rows=(start until minOf(start+CatalogEngine.BATCH,100000)).map{crypto.row(media(it),gen)}
            db.withTransaction { dao.insert(rows) }
        }
        assertEquals(100000,dao.stagedCount("demo",gen,"MOVIE"))
        assertTrue(dao.counts().first().isEmpty())
        db.withTransaction { dao.activate(ActiveCatalog("demo","MOVIE",gen));dao.prune("demo","MOVIE",gen) }
        assertEquals(100000,dao.counts().first().single().count)
        val page=dao.page(listOf("demo"),"MOVIE","","",false).load(PagingSource.LoadParams.Refresh(null,40,false))
        assertTrue(page is PagingSource.LoadResult.Page)
        val rows=(page as PagingSource.LoadResult.Page).data
        assertEquals(40,rows.size)
        assertFalse(String(rows.first().sealed,Charsets.ISO_8859_1).contains("example.test"))
        assertEquals(media(0),crypto.media(rows.first()))
    }
    @Test fun failedGenerationDoesNotReplaceVisibleCatalog()=runBlocking {
        dao.insert(listOf(crypto.row(media(1),"old")))
        dao.activate(ActiveCatalog("demo","MOVIE","old"))
        dao.insert(listOf(crypto.row(media(2),"incomplete"),crypto.row(media(2),"incomplete")))
        assertEquals(1,dao.stagedCount("demo","incomplete","MOVIE"))
        dao.discard("demo","incomplete")
        assertEquals(1,dao.counts().first().single().count)
        assertEquals(0,dao.stagedCount("demo","incomplete","MOVIE"))
        val page=dao.page(listOf("demo"),"MOVIE","","",false).load(PagingSource.LoadParams.Refresh(null,40,false))
        assertEquals("id-1",(page as PagingSource.LoadResult.Page).data.single().id)
    }
    @Test fun authenticatedCiphertextRejectsWrongRow() {
        val sealed=crypto.seal("media:source:one","secret")
        assertTrue(runCatching{crypto.open("media:source:two",sealed)}.isFailure)
    }
}
