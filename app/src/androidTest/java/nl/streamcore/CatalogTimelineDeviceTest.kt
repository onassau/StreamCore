package nl.streamcore

import androidx.paging.PagingSource
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import javax.crypto.spec.SecretKeySpec

@RunWith(AndroidJUnit4::class)
class CatalogTimelineDeviceTest {
    private lateinit var db:CatalogDb
    private val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
    @Before fun setup(){db=Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext,CatalogDb::class.java).build()}
    @After fun close(){db.close()}
    private fun item(id:String,title:String=id)=Media(id,"demo",title,MediaKind.MOVIE,"https://example.test/media/$id","NL | Films")
    private suspend fun activate(gen:String,at:Long,portion:Boolean,vararg items:Media){
        val d=db.catalog()
        d.insert(items.map{crypto.row(it,gen)})
        db.withTransaction{
            if(portion)d.retainActive("demo",gen,"MOVIE")
            publishTimeline(db.timeline(),"demo","MOVIE",gen,at,portion,d.stagedCount("demo",gen,"MOVIE"))
            d.recordSeen("demo",gen,"MOVIE",at)
            d.activate(ActiveCatalog("demo","MOVIE",gen));d.prune("demo","MOVIE",gen)
        }
    }
    private suspend fun events(action:String):List<TimelineEvent>{
        val data=db.timeline().page(listOf("demo"),"MOVIE",0L,1000L,"",action)
            .load(PagingSource.LoadParams.Refresh(null,40,false)) as PagingSource.LoadResult.Page<Int,TimelineEvent>
        return data.data
    }
    @Test fun baselinePortionsFullChangesAndReturn()=runBlocking{
        val d=db.timeline()
        activate("base",10,false,item("a"),item("b"))
        assertTrue(d.observeCommits(listOf("demo"),"").first().single().baseline)
        assertTrue(events("ADDED").isEmpty())
        activate("portion",20,true,item("c"))
        assertEquals(10L,d.cursors("demo").single().fullAt)
        assertEquals(setOf("a","b","c"),db.catalog().activeIds("demo","MOVIE").toSet())
        assertEquals("c",events("ADDED").single().id)
        assertTrue(events("REMOVED").isEmpty())
        activate("full",30,false,item("a").copy(url="https://example.test/other/a"),item("c"))
        assertEquals(setOf("b"),events("REMOVED").map{it.id}.toSet())
        assertEquals("a",events("CHANGED").single().id)
        assertEquals(30L,d.cursors("demo").single().fullAt)
        activate("return",40,false,item("a").copy(url="https://example.test/other/a"),item("b"),item("c"))
        assertEquals("b",events("REAPPEARED").single().id)
        assertEquals(1,events("CHANGED").size)
        db.catalog().setVisibility(VisibilityRule("demo","MOVIE","GROUP","NL | Films",true))
        assertTrue(events("REMOVED").isEmpty());assertTrue(events("REAPPEARED").isEmpty())
        db.catalog().clearVisibility("demo","MOVIE","GROUP","NL | Films")
        db.withTransaction{d.clearEvents();d.clearCommits()}
        assertEquals(40L,d.cursors("demo").single().fullAt)
        assertEquals(3,db.catalog().activeIds("demo","MOVIE").size)
    }
    @Test fun dayCardsGroupOnlyCurrentConfirmedEventsAndKeepRawFacts()=runBlocking{
        val a=item("a","Example (2024)");val b=item("b","Example translated (2024)");val c=item("c","Example (2024)")
        activate("base",10,false,item("baseline"))
        activate("day",20,false,item("baseline"),a,b,c)
        val identity=db.identityIndex()
        for(m in listOf(a,b)){
            val title=m.identity().key
            identity.putMembers(listOf(LogicalMember(m.source,m.id,m.kind.name,title,"canonical:day","CONFIRMED","proof")))
            identity.publish(LogicalPublication(m.kind.name,title,"proof","session",identity.activeStamp(),"scope",1L))
        }
        val dao=db.timeline()
        suspend fun cards(session:String="session",action:String="ADDED",start:Long=0L,end:Long=1000L):List<TimelineCardRow>{
            val page=dao.groupedDayPage(listOf("demo"),"MOVIE",start,end,"",action,session,"scope")
            return (page.load(PagingSource.LoadParams.Refresh(null,40,false)) as PagingSource.LoadResult.Page<Int,TimelineCardRow>).data
        }
        val grouped=cards().single{it.presentationKey=="g:canonical:day"}
        assertEquals(2,grouped.variantCount);assertEquals(2,cards().size)
        assertEquals(3,events("ADDED").size)
        assertEquals(2,dao.observeGroupedDayCounts(listOf("demo"),"MOVIE",0L,1000L,"","session","scope").first().single{it.action=="ADDED"}.count)
        assertEquals(3,cards(session="expired").size);assertTrue(cards(start=30L).isEmpty())
        val engine=CardEngine(db){crypto}
        assertNotNull(engine.resolveTimeline(grouped.event,listOf("demo")))
        assertNull(engine.resolveTimeline(grouped.event,listOf("other")))
        assertNull(engine.resolveTimeline(grouped.event.copy(identityTitle="different"),listOf("demo")))
        db.catalog().setVisibility(VisibilityRule("demo","MOVIE","ITEM",grouped.event.id,true))
        val after=cards().single{it.presentationKey==grouped.presentationKey}
        assertEquals(1,after.variantCount);assertNotEquals(grouped.event.id,after.event.id)
        assertNull(engine.resolveTimeline(grouped.event,listOf("demo")))
        db.catalog().clearVisibility("demo","MOVIE","ITEM",grouped.event.id)
        activate("removed",30,false,item("baseline"),c)
        assertEquals(2,cards(action="REMOVED").size)
        assertTrue(cards(action="REMOVED").all{it.variantCount==1 && it.presentationKey.startsWith("s:")})
    }
    @Test fun firstPortionIsBaselineAndLaterPortionsNeverAdvanceCursor()=runBlocking{
        activate("p1",10,true,item("a"))
        assertTrue(events("ADDED").isEmpty());assertTrue(db.timeline().cursors("demo").isEmpty())
        activate("p2",20,true,item("b"))
        assertEquals("b",events("ADDED").single().id)
        db.withTransaction{publishTimeline(db.timeline(),"demo","MOVIE","p2",25,true,2)}
        assertEquals(1,events("ADDED").size);assertTrue(db.timeline().cursors("demo").isEmpty())
        activate("all",30,false,item("a"),item("b"))
        assertEquals(30L,db.timeline().cursors("demo").single().fullAt)
        assertTrue(events("REMOVED").isEmpty())
    }
    @Test fun dayCountsUseRetainedVisibleDistinctRecordsAndSeparateDateChurn()=runBlocking{
        val d=db.timeline()
        activate("base",10,false,item("a").copy(providerAdded=10L))
        activate("date1",20,false,item("a").copy(providerAdded=20L))
        activate("date2",30,false,item("a").copy(providerAdded=30L))
        assertEquals(1,events("DATE_ONLY").size)
        assertEquals("date2",events("DATE_ONLY").single().generation)
        assertTrue(events("CHANGED").isEmpty())
        assertEquals(2,d.observeCommits(listOf("demo"),"MOVIE").first().sumOf{it.changed})
        assertEquals(1,d.observeDayCounts(listOf("demo"),"MOVIE",0L,1000L,"").first().single{it.action=="DATE_ONLY"}.count)
        activate("change",40,false,item("a").copy(providerAdded=40L,url="https://example.test/other/a"))
        assertEquals(1,events("CHANGED").size)
        assertEquals(1,events("DATE_ONLY").size)
        db.catalog().setVisibility(VisibilityRule("demo","MOVIE","GROUP","NL | Films",true))
        assertTrue(d.observeDayCounts(listOf("demo"),"MOVIE",0L,1000L,"").first().isEmpty())
        assertTrue(events("CHANGED").isEmpty())
        assertTrue(events("DATE_ONLY").isEmpty())
    }
    @Test fun aDateThatWasNotReadBeforeIsNoChange()=runBlocking{
        activate("base",10,false,item("a"))
        activate("dated",20,false,item("a").copy(providerAdded=20L))
        assertTrue(events("DATE_ONLY").isEmpty());assertTrue(events("CHANGED").isEmpty())
        activate("episode",30,false,item("a").copy(providerAdded=30L))
        assertEquals(1,events("DATE_ONLY").size)
    }
    @Test fun stagedOrRolledBackImportCannotPublish()=runBlocking{
        activate("base",10,false,item("a"))
        val dao=db.catalog()
        dao.insert(listOf(crypto.row(item("b"),"cancelled")))
        dao.discard("demo","cancelled")
        assertTrue(events("ADDED").isEmpty())
        dao.insert(listOf(crypto.row(item("b"),"rollback")))
        try{
            db.withTransaction{
                publishTimeline(db.timeline(),"demo","MOVIE","rollback",20,false,1)
                error("synthetic rollback")
            }
        }catch(_:IllegalStateException){/* expected */}
        assertTrue(events("ADDED").isEmpty());assertTrue(events("REMOVED").isEmpty())
        assertEquals(10L,db.timeline().cursors("demo").single().fullAt)
        assertEquals(listOf("a"),dao.activeIds("demo","MOVIE"))
    }
}
