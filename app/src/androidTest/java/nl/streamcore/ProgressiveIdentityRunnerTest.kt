package nl.streamcore

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetAddress
import java.net.ServerSocket

/** Titles that were just matched are compared at once; they do not stand in line behind the posters of other titles. */
@RunWith(AndroidJUnit4::class)
class ProgressiveIdentityRunnerTest{
    private val source="runner"
    private val app=ApplicationProvider.getApplicationContext<Application>()
    /** Takes every request for a poster and never answers. */
    private lateinit var silent:ServerSocket
    private lateinit var engine:CatalogEngine
    private var before=emptyList<Source>()
    private var posters=0
    private fun media(id:String,title:String)=Media(id,source,title,MediaKind.MOVIE,url="https://stream.invalid/$id",logo="http://127.0.0.1:${silent.localPort}/$id.jpg",providerYear=2024)
    private val matched get()=listOf(media("a","Harbor Lights 2"),media("b","Harbor_ Lights 2: The Return"))
    private val others get()=(1..6).map{media("slow$it","Another Film ${'A'+it}")}
    @Before fun fill()=runBlocking{
        silent=ServerSocket(0,50,InetAddress.getByName("127.0.0.1"))
        engine=CatalogEngine(app)
        before=Store(app).sources()
        // Another test can leave the comparison of posters switched off; without it nothing is slow here.
        ResourcePreferences(app).run{posters=posterSetting();setPosterMode(PosterMatching.AUTO)}
        Store(app).saveSources(listOf(Source(source,"Runner","http://127.0.0.1:${silent.localPort}",allowHttp=true)))
        engine.dao.insert((matched+others).map{engine.crypto.row(it,"gen")})
        engine.dao.activate(ActiveCatalog(source,"MOVIE","gen"))
    }
    @After fun empty()=runBlocking{
        val cache=MetadataCache(MetadataCacheDb.get(app),engine.crypto,engine.db)
        for(m in matched)MetadataFilterIdentity.from(m).let{cache.remove(it.key("nl-NL"),it,"nl-NL")}
        engine.db.identityIndex().run{clearPublications();deleteSourceMembers(source);next(512).forEach{complete(it.kind,it.identityTitle)}}
        engine.dao.deleteActive(source);engine.dao.purgeAbandoned(source)
        Store(app).saveSources(before);ResourcePreferences(app).setPosterMode(posters)
        silent.close()
    }
    /** What decides whether posters are looked for, to tell a wrong queue from a setting that another test left behind. */
    private suspend fun state():String{
        val needed=matched.map{m->runCatching{needsBucketEvidence(app,engine,PendingIdentity("MOVIE",m.identity().key,1,1L),listOf(source))}}
        return "waiting: ${engine.db.identityIndex().next(512).map{it.identityTitle+" "+it.priority}.take(12)}, needed: $needed, posters: ${ResourcePreferences(app).posterMode()}, "+
            "paused: ${PriorityExecution.paused.value}, busy: ${IdentityBackground.busy}, playing: ${IdentityBackground.playing}, sources: ${Store(app).sources().map{it.id}}"
    }
    @Test fun whatLeavesTheScreenMakesWay()=runBlocking{
        val dao=engine.db.identityIndex();val runner=ProgressiveIdentityRunner(app,engine)
        val list=Any();val card=Any();val (first,second)=others.take(3) to others.drop(3)
        suspend fun places()=others.map{dao.pending("MOVIE",it.identity().key)?.priority}
        // Left by an earlier visit.
        dao.putPending(first.map{PendingIdentity("MOVIE",it.identity().key,1,1L)})
        val work=launch(Dispatchers.IO){runner.run(listOf(source))}
        suspend fun expect(text:String,wanted:List<Int>){
            // Comparing a title takes it from the queue; nothing may stand in the wrong place.
            val end=System.nanoTime()+20_000_000_000L
            while(System.nanoTime()<end && places().zip(wanted).any{(now,want)->now!=null && now!=want})delay(50)
            for((now,want) in places().zip(wanted))if(now!=null)assertEquals("$text: ${places()}, ${state()}",want,now)
        }
        try{
            expect("Nothing on screen",listOf(-1,-1,-1,-1,-1,-1))
            runner.show(list,first)
            withTimeout(20_000){while(places().take(3).none{it==1})delay(20)}
            expect("The first screen",listOf(1,1,1,-1,-1,-1))
            runner.show(card,second.take(1));runner.show(list,second)
            withTimeout(20_000){while(places().drop(3).none{it==1})delay(20)}
            expect("After scrolling",listOf(-1,-1,-1,1,1,1))
            runner.hide(list)
            expect("One card still shows the fourth",listOf(-1,-1,-1,1,-1,-1))
        }finally{work.cancelAndJoin()}
    }
    @Test fun matchedTitlesJoinWhileOtherPostersAreStillLoading()=runBlocking{
        val dao=engine.db.identityIndex()
        assertEquals("Two titles that are compared apart",2,matched.map{it.identity().key}.distinct().size)
        val runner=ProgressiveIdentityRunner(app,engine)
        runner.offer(others)
        val work=launch(Dispatchers.IO){runner.run(listOf(source))}
        try{
            delay(1_500)
            val cache=MetadataCache(MetadataCacheDb.get(app),engine.crypto,engine.db)
            val record=MetadataRecord("Example","42","Harbor Lights 2","MOVIE",2024,"",5.8,12)
            val match=RememberedMetadataMatch("example/.Service","pin","Example","42","Harbor Lights 2","MOVIE",2024,2024)
            CatalogEngine.gate.lock()
            try{for(m in matched)MetadataFilterIdentity.from(m).let{cache.save(it.key("nl-NL"),record,identity=it,language="nl-NL",match=match)}}
            finally{CatalogEngine.gate.unlock()}
            val start=System.nanoTime()/1_000_000
            suspend fun joined()=dao.membersSince("MOVIE",listOf(source),IdentityPublication.session.value,identitySourceScope(listOf(source)),0L).filter{it.id=="a" || it.id=="b"}
            withTimeout(60_000){while(joined().let{it.size<2 || it.distinctBy{m->m.logicalId}.size!=1})delay(50)}
            val took=System.nanoTime()/1_000_000-start
            // Behind the posters of the others this took 23.6 seconds; what is left here is the speed of the machine.
            assertTrue("Together after $took ms",took<15_000)
            // The posters of these titles are evidence too, and get their turn right after.
            val queued=withTimeoutOrNull(5_000){while(matched.any{m->dao.pending("MOVIE",m.identity().key)==null})delay(20);true}
            assertEquals("Queued again for their posters; "+state(),true,queued)
        }finally{work.cancelAndJoin()}
    }
}
