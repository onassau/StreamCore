package nl.streamcore

import android.os.SystemClock
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.spec.SecretKeySpec

/** A file database: in-memory fixtures bypass the cursor windows that real catalogs go through. */
@RunWith(AndroidJUnit4::class)
class LargeCatalogRailTest{
    @Test fun everyTitleArrivesInOrderAcrossManyDefaultWindows()=runBlocking{
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val name="large-rails.db"
        context.deleteDatabase(name)
        val db=Room.databaseBuilder(context,CatalogDb::class.java,name).build()
        try{
            val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
            val template=crypto.row(Media("x","one","Title",MediaKind.MOVIE,group="NL | Action"),"gen")
            val total=24_000
            (0 until total).chunked(2_000).forEach{part->
                db.catalog().insert(part.map{i->template.copy(id=stableId("synthetic",i.toString()),title="Title %05d".format(i),category="NL | Group ${i%200}")})
            }
            db.catalog().activate(ActiveCatalog("one","MOVIE","gen"))
            val scope=CatalogBrowseScope(listOf("one"),MediaKind.MOVIE,BrowseChoice(sort=BrowseSort.TITLE_ASC),"",null,Long.MAX_VALUE,null)
            val started=SystemClock.elapsedRealtime()
            val rows=collapseRailProjection(db.readRailProjection(scope,"none","none",true))
            val elapsed=SystemClock.elapsedRealtime()-started
            assertEquals(total,rows.size)
            assertEquals((0 until total).map{"Title %05d".format(it)},rows.map{it.title})
            assertSame(rows.first().source,rows.last().source)
            assertEquals(200,buildCatalogRails(rows,parseGenreRules(defaultGenreRulesText)!!,emptyMap(),"MOVIE").channels.size)
            assertTrue("Rail read took $elapsed ms",elapsed<20_000)
        }finally{db.close();context.deleteDatabase(name)}
    }
}
