package nl.streamcore

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ListWatchTest{
    private val name="catalog-changes-test.db"
    private fun row(id:String)=CatalogRow("s","staged",id,"MOVIE","Title $id","","","",0,0,false,byteArrayOf(1))
    private fun use(block:suspend (CatalogDb)->Unit)=runBlocking{
        val context=InstrumentationRegistry.getInstrumentation().targetContext;context.deleteDatabase(name)
        val db=Room.databaseBuilder(context,CatalogDb::class.java,name).build()
        try{block(db)}finally{db.close();context.deleteDatabase(name)}
    }
    @Test fun aBundleCountsAndAnImportOnItsWayDoesNot()=use{db->
        val mark=db.changes.mark()
        db.catalog().insertRows((1..20).map{row("$it")})
        assertNull(withTimeoutOrNull(1500){db.changes.after(mark).first()})
        db.identityIndex().publish(LogicalPublication("MOVIE","title","e","session","stamp","scope",1L))
        withTimeout(10_000){db.changes.awaitAfter(mark)}
        // Every later mark waits for the next change again.
        delay(300);val next=db.changes.mark()
        assertNull(withTimeoutOrNull(500){db.changes.after(next).first()})
        db.catalog().activate(ActiveCatalog("s","MOVIE","staged"))
        withTimeout(10_000){db.changes.awaitAfter(next)}
    }
    @Test fun aListIsReadAgainOnlyAfterAChange()=use{db->
        val reads=AtomicInteger()
        val list=flow{emit(reads.incrementAndGet())}
        val job=kotlinx.coroutines.CoroutineScope(Dispatchers.Default).launch{list.sampledCatalogSnapshot(50,db.changes).collect{}}
        withTimeout(10_000){while(reads.get()==0)delay(20)}
        delay(1000);assertEquals(1,reads.get())
        db.identityIndex().publish(LogicalPublication("MOVIE","title","e","session","stamp","scope",1L))
        withTimeout(10_000){while(reads.get()<2)delay(20)}
        job.cancel()
    }
}
