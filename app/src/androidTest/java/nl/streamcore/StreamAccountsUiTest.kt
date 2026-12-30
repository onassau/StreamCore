package nl.streamcore

import android.content.Context
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/** Two accounts at one made-up provider on this device. It answers for the accounts and has no video. */
@OptIn(ExperimentalTestApi::class,ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class StreamAccountsUiTest{
    @get:Rule(order=0) val ready=ReadyApp()
    @get:Rule(order=1) val compose=createEmptyComposeRule(StandardTestDispatcher())
    private val context:Context=InstrumentationRegistry.getInstrumentation().targetContext
    private val server=ServerSocket(0,20,InetAddress.getByName("127.0.0.1"))
    /** How many watch through each account, by user name. */
    private val watching=ConcurrentHashMap<String,Int>()
    private val sources=listOf("one" to "u","two" to "v").map{(id,user)->Source("accounts-$id","iptv $id","http://127.0.0.1:${server.localPort}",SourceKind.XTREAM,user,"p",allowHttp=true)}
    /** Without a year, so only the address says that both are the same film. */
    private val films=sources.map{s->Media(stableId(s.id,"MOVIE","8352910"),s.id,"Harbor Lights",MediaKind.MOVIE,xtream(s)!!.stream("movie","8352910","mkv"))}
    private val series=sources.map{s->Media(stableId(s.id,"SERIES","77"),s.id,"Tides",MediaKind.SERIES,seriesId="77")}
    private var before=emptyList<Source>()

    @Before fun fill()=runBlocking{
        thread(isDaemon=true){while(!server.isClosed)runCatching{server.accept().use{socket->
            val line=socket.getInputStream().bufferedReader().readLine().orEmpty()
            val user=Regex("username=([a-z]+)").find(line)?.groupValues?.get(1)
            val body=if(user==null)"" else if("get_series_info" in line)"""{"episodes":{"1":[{"id":"501","title":"Tides S01E01","episode_num":"1","container_extension":"mkv"},{"id":"502","title":"Tides S01E02","episode_num":"2","container_extension":"mkv"}]}}""" else """{"user_info":{"auth":1,"status":"Active","active_cons":"${watching[user] ?: 0}","max_connections":"1"}}"""
            socket.getOutputStream().write("HTTP/1.1 ${if(user==null)"404 Not Found" else "200 OK"}\r\nContent-Type: application/json\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body".toByteArray())
        }}}
        val store=Store(context);before=store.sources();store.saveSources(sources)
        val dao=CatalogDb.open(context).catalog()
        for(m in films){dao.insert(listOf(store.catalogCrypto().row(m,"accounts")));dao.activate(ActiveCatalog(m.source,"MOVIE","accounts"));dao.migrated(MigratedSource(m.source))}
        for(m in series){dao.insert(listOf(store.catalogCrypto().row(m,"accounts")));dao.activate(ActiveCatalog(m.source,"SERIES","accounts"))}
    }
    @After fun restore()=runBlocking{
        CatalogDb.open(context).catalog().run{for(s in sources){deleteCatalog(s.id);deleteActive(s.id)}};Store(context).saveSources(before);server.close()
    }
    private fun shown(m:SemanticsMatcher)=compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    private fun until(what:String,condition:()->Boolean){try{compose.waitUntil(30_000){condition()}}catch(e:ComposeTimeoutException){throw AssertionError("Not reached: $what; on screen: "+compose.onAllNodes(SemanticsMatcher("any"){true}).fetchSemanticsNodes().mapNotNull{n->n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString()}.takeLast(30),e)}}
    private fun app(block:(ActivityScenario<MainActivity>,MainModel)->Unit){
        try{ActivityScenario.launch(MainActivity::class.java).use{scenario->
            until("the films"){shown(hasText("Films"))}
            lateinit var vm:MainModel;scenario.onActivity{vm=ViewModelProvider(it)[MainModel::class.java]}
            // The accounts are read right after the start; a series does not open until that is done.
            until("the sources"){vm.initialized && vm.sources.size==2 && !vm.busy}
            block(scenario,vm)
        }}finally{compose.mainClock.advanceTimeBy(1_000)}
    }

    @Test fun aTakenAccountGivesWayToTheFreeOne()=app{scenario,vm->
        watching["u"]=1
        scenario.onActivity{vm.play(films[0])}
        until("the player"){vm.playing!=null}
        assertEquals("accounts-two",vm.playing?.source)
        assertTrue(vm.accountNotice.contains("iptv two"))
        scenario.onActivity{vm.stop()}
        until("closed"){!shown(hasContentDescription("Playerinstellingen"))}
    }
    @Test fun whenBothAreTakenTheChoiceStaysAsItIs()=app{scenario,vm->
        watching["u"]=1;watching["v"]=1
        scenario.onActivity{vm.play(films[0])}
        until("the player"){vm.playing!=null}
        assertEquals("accounts-one",vm.playing?.source);assertEquals("",vm.accountNotice)
        scenario.onActivity{vm.stop()}
    }
    @Test fun aTvAlsoGetsTheAccountWithRoom()=app{scenario,vm->
        watching["u"]=1
        // No TV answers here, so the session is over at once: listen from the start instead of looking now and then.
        val asked=java.util.concurrent.CopyOnWriteArrayList<String>()
        val listener=CoroutineScope(Dispatchers.Unconfined).launch{StreamTo.session.collect{s->s?.let{asked+=it.item.media.source}}}
        try{
            scenario.onActivity{vm.pickTvFromPlayer(films[0]);vm.streamTo(StreamToDevice("test:tv","TV","127.0.0.1",fcast=9))}
            until("the TV"){asked.isNotEmpty()}
            assertEquals(setOf("accounts-two"),asked.toSet())
        }finally{listener.cancel();StreamTo.stop()}
    }
    @Test fun switchingGoesOnAtTheSamePlaceAndBothAccountsRememberIt()=app{scenario,vm->
        scenario.onActivity{vm.play(films[0])}
        until("the player"){vm.playing?.source=="accounts-one"}
        scenario.onActivity{vm.position(films[0],43*60_000L,7_200_000L)}
        until("the button"){shown(hasText("Kijken via een ander account"))}
        compose.onAllNodesWithText("Kijken via een ander account").onFirst().performClick()
        until("the accounts"){shown(hasText("Vrij · 0/1"))}
        compose.onNodeWithTag("account-accounts-two").performClick()
        until("the other account"){vm.playing?.source=="accounts-two"}
        assertEquals(43*60_000L,vm.playerResume(films[1]))
        scenario.onActivity{vm.position(films[1],50*60_000L,7_200_000L);vm.stop()}
        assertEquals("The first account goes on there too",50*60_000L,vm.resumePosition(films[0]))
        assertNull(vm.accountSwitch)
    }
    @Test fun anEpisodeTakesItsSeriesAlongSoTheNextOneFollows()=app{scenario,vm->
        scenario.onActivity{vm.openSeries(series[0])}
        until("the episodes"){vm.episodes.size==2}
        scenario.onActivity{vm.play(vm.episodes[0])}
        until("the player"){vm.playing?.source=="accounts-one"}
        until("the button"){shown(hasText("Kijken via een ander account"))}
        compose.onAllNodesWithText("Kijken via een ander account").onFirst().performClick()
        until("the accounts"){shown(hasText("Vrij · 0/1"))}
        compose.onNodeWithTag("account-accounts-two").performClick()
        until("the other account"){vm.playing?.source=="accounts-two"}
        assertEquals(series[1].id,vm.selectedSeries?.id)
        assertEquals("accounts-two" to 2,vm.nextEpisode(vm.playing!!)?.let{it.source to it.episode})
        scenario.onActivity{vm.stop()}
    }
    @Test fun theMatchingBundlesThemWithoutAYear()=runBlocking{
        val store=Store(context);val db=CatalogDb.open(context)
        val index=ProgressiveIdentityIndex(db,MetadataCacheDb.get(context),store.catalogCrypto())
        val found=index.candidatesFor(films[0],sources.map{it.id}).single()
        assertEquals(films[1].id,found.media.id);assertEquals(LocalVersionConfidence.CONFIRMED,found.confidence)
        assertTrue(index.process(PendingIdentity("MOVIE",films[0].identity().key,2,1L),sources.map{it.id}))
        assertEquals(films.map{it.id}.toSet(),index.validatedMembers("MOVIE",films[0].identity().key,sources.map{it.id}).map{it.id}.toSet())
    }
}
