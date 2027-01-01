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
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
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
    private val offered=mapOf("u" to 1..40,"v" to 21..50)
    private val sources=listOf("one" to "u","two" to "v").map{(id,user)->Source("accounts-$id","iptv $id","http://127.0.0.1:${server.localPort}",SourceKind.XTREAM,user,"p",allowHttp=true)}
    /** Without a year, so only the address says that both are the same film. */
    private val films=sources.map{s->Media(stableId(s.id,"MOVIE","8352910"),s.id,"Harbor Lights",MediaKind.MOVIE,xtream(s)!!.stream("movie","8352910","mkv"))}
    private val series=sources.map{s->Media(stableId(s.id,"SERIES","77"),s.id,"Tides",MediaKind.SERIES,seriesId="77")}
    private var before=emptyList<Source>()
    private val generation=java.util.UUID.randomUUID().toString()

    @Before fun fill()=runBlocking{
        thread(isDaemon=true){while(!server.isClosed)runCatching{server.accept().use{socket->
            val line=socket.getInputStream().bufferedReader().readLine().orEmpty()
            val user=Regex("username=([a-z]+)").find(line)?.groupValues?.get(1)
            val body=if(user==null)"" else if("_categories" in line)"[]" else if("get_vod_streams" in line)(offered[user] ?: IntRange.EMPTY).joinToString(",","[","]"){"""{"stream_id":"$it","name":"Import $it","container_extension":"mkv"}"""} else if("get_series_info" in line)"""{"episodes":{"1":[{"id":"501","title":"Tides S01E01","episode_num":"1","container_extension":"mkv"},{"id":"502","title":"Tides S01E02","episode_num":"2","container_extension":"mkv"}]}}""" else """{"user_info":{"auth":1,"status":"Active","active_cons":"${watching[user] ?: 0}","max_connections":"1"}}"""
            socket.getOutputStream().write("HTTP/1.1 ${if(user==null)"404 Not Found" else "200 OK"}\r\nContent-Type: application/json\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body".toByteArray())
        }}}
        val store=Store(context);before=store.sources();store.saveSources(sources)
        val dao=CatalogDb.open(context).catalog()
        OwnConnections.forget()
        for(m in films){dao.insert(listOf(store.catalogCrypto().row(m,generation)));dao.activate(ActiveCatalog(m.source,"MOVIE",generation));dao.migrated(MigratedSource(m.source))}
        for(m in series){dao.insert(listOf(store.catalogCrypto().row(m,generation)));dao.activate(ActiveCatalog(m.source,"SERIES",generation))}
    }
    @After fun restore()=runBlocking{
        CatalogDb.open(context).catalog().run{for(s in sources){deleteCatalog(s.id);deleteActive(s.id)}};Store(context).saveSources(before);server.close()
    }
    private fun shown(m:SemanticsMatcher)=compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    private fun until(what:String,condition:()->Boolean){try{compose.waitUntil(30_000){condition()}}catch(e:ComposeTimeoutException){throw AssertionError("Not reached: $what; "+state()+"; on screen: "+compose.onAllNodes(SemanticsMatcher("any"){true}).fetchSemanticsNodes().mapNotNull{n->n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString()}.takeLast(30),e)}}
    private var model:MainModel?=null
    /** What the screen does not say: whether the app is still at work, and what is really stored. */
    private fun state()=runBlocking{model?.let{vm->
        val stored=withTimeoutOrNull(5_000){CatalogDb.open(context).catalog().run{activeCatalogs().filter{it.source.startsWith("accounts-")}.map{it.source.takeLast(3)+" "+it.kind+" r"+it.revision+" copies "+(it.copies!=null)} to counts().first().filter{it.source.startsWith("accounts-")}}}
        "busy ${vm.busy}, catalog in use ${CatalogEngine.gate.isLocked}, on ${vm.sources.map{it.enabled}}, problem '${vm.problem}', counts ${vm.counts.filter{it.source.startsWith("accounts-")}}, stored $stored"
    }.orEmpty()}
    private fun app(block:(ActivityScenario<MainActivity>,MainModel)->Unit){
        try{ActivityScenario.launch(MainActivity::class.java).use{scenario->
            until("the films"){shown(hasText("Films"))}
            lateinit var vm:MainModel;scenario.onActivity{vm=ViewModelProvider(it)[MainModel::class.java]};model=vm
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
    /** Seasons are a list, not a stream: a series opens while somebody watches through every account. */
    @Test fun aSeriesOpensWhileEveryConnectionIsTaken(){
        watching["u"]=1;watching["v"]=1
        app{scenario,vm->
            assertEquals(1,vm.accountStatus("accounts-one")?.active)
            scenario.onActivity{vm.entryActions.start(CoroutineScope(Dispatchers.Main)){vm.playChecked(series[0])}}
            until("the episodes"){vm.episodes.size==2 || vm.problem!=null}
            assertNull(vm.problem);assertEquals(series[0].id,vm.selectedSeries?.id);assertNull(vm.playing)
            // Chosen on the page of the series: what was just read is there at once, in that season.
            scenario.onActivity{vm.closeSeries();vm.openSeries(series[0],"1");assertEquals(2,vm.episodes.size);assertFalse(vm.readingEpisodes)}
            until("the season"){shown(hasText("Seizoen 1"))}
        }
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
            // No TV answers here. Its message outlives this test, and would cover the screen of the next one.
        }finally{listener.cancel();StreamTo.stop();StreamTo.dismissProblem()}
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
    private fun MainModel.total(kind:String)=counts.filter{it.kind==kind && it.source.startsWith("accounts-")}.sumOf{it.count}
    /** These rows were stored without a key, like those of a version before this one. */
    @Test fun theCatalogShowsEachStreamOnceAndWhatWasKeptMovesAlong(){
        val db=CatalogDb.open(context);val entry=LibraryMediaRef.from(films[1])
        runBlocking{db.personalLibrary().put(LibraryEntryRow(ProfileContext.LOCAL.id,"FAVORITE",entry.source,entry.kind,entry.id))}
        app{scenario,vm->
            until("one film and one series"){vm.total("MOVIE")==1 && vm.total("SERIES")==1}
            assertEquals(setOf("accounts-two"),vm.copyCounts.filter{it.source.startsWith("accounts-")}.map{it.source}.toSet())
            until("the favorite on the film that is shown"){vm.isFavorite(films[0]) && !vm.isFavorite(films[1])}
            assertEquals(sources.map{it.id},runBlocking{vm.accountsWith(films[0])}.map{it.id})
            // Watched through the second account: one line, and it opens the stream that the catalog shows.
            // The newest one counts, by the clock: two in one millisecond have no newest.
            scenario.onActivity{vm.position(films[0],10*60_000L,7_200_000L)}
            val first=System.currentTimeMillis();while(System.currentTimeMillis()<=first)Thread.sleep(1)
            scenario.onActivity{vm.position(films[1],43*60_000L,7_200_000L)}
            val history=runBlocking{vm.visibleHistory(vm.watchProgress.values.filter{it.source.startsWith("accounts-")},true)}
            assertEquals(listOf("accounts-two"),history.map{it.source})
            assertEquals(films[0].id,runBlocking{vm.historyArtwork(history)}.values.single().id)
            // Without the first account the second one shows everything, with the favorite.
            scenario.onActivity{vm.toggle(vm.sources[0])}
            until("the second account alone"){!vm.busy && vm.counts.any{it.source=="accounts-two" && it.kind=="MOVIE"}}
            until("the favorite there"){vm.isFavorite(films[1])}
            assertEquals(43*60_000L,vm.resumePosition(films[1]))
            scenario.onActivity{vm.toggle(vm.sources[0])}
            until("one film again"){!vm.busy && vm.counts.none{it.source=="accounts-two" && it.kind=="MOVIE"} && vm.total("MOVIE")==1}
        }
        runBlocking{for(m in films)db.personalLibrary().remove(ProfileContext.LOCAL.id,"FAVORITE",m.source,m.kind.name,m.id)}
    }
    /** An import puts what the first account has straight away where nobody sees it twice. */
    @Test fun anImportOfTheSecondAccountOnlyAddsWhatIsNew()=runBlocking{
        val engine=CatalogEngine(context);val dao=engine.dao
        suspend fun shown()=dao.counts().first().filter{it.kind=="MOVIE" && it.source.startsWith("accounts-")}.associate{it.source to it.count}
        CatalogEngine.gate.withLock{
            for(s in sources)assertTrue(engine.sync(s,SyncSelection(SyncSelection.MOVIES)))
            assertEquals(mapOf("accounts-one" to 40,"accounts-two" to 10),shown())
            // The same again, and in portions: nothing comes twice and nothing gets lost.
            assertTrue(engine.sync(sources[1],SyncSelection(SyncSelection.MOVIES)));assertTrue(engine.sync(sources[1],SyncSelection(SyncSelection.MOVIES,true)))
            engine.alignAccounts(sources)
            assertEquals(mapOf("accounts-one" to 40,"accounts-two" to 10),shown())
            assertEquals(20,dao.copyCounts().single{it.source=="accounts-two" && it.kind=="MOVIE"}.count)
        }
    }
    @Test fun theSourcesScreenShowsOneProviderWithItsAccounts()=app{_,vm->
        until("one film"){vm.total("MOVIE")==1}
        compose.onAllNodesWithText("Bronnen").onFirst().performClick()
        until("the provider"){shown(hasTestTag("provider-accounts-one"))}
        assertTrue(shown(hasText("Eén provider, 2 accounts")))
        compose.onNodeWithTag("provider-accounts-one").onChildren().assertAny(hasText("127.0.0.1"))
        assertTrue(shown(hasTestTag("source-accounts-one")))
    }
    @Test fun whatThisDeviceJustClosedDoesNotCountAsSomebodyElse()=app{scenario,vm->
        // The start brings the two accounts together first, and reads their status before that.
        until("one film"){vm.total("MOVIE")==1 && !CatalogEngine.gate.isLocked}
        // The provider still counts the stream that was read a moment ago on the first account; the second one is certainly free.
        watching["u"]=1;OwnConnections.used("accounts-one")
        assertEquals("accounts-two",runBlocking{vm.roomToRead(films[0])}?.second?.id)
        watching["v"]=1;OwnConnections.used("accounts-two")
        scenario.onActivity{vm.refreshAccounts()}
        until("the status"){!vm.busy && vm.snapshots["accounts-one"]?.account?.active==1}
        assertNull("Nobody else is watching",accountBlock(vm.poolStatus()["accounts-one"]?.account,System.currentTimeMillis()))
        OwnConnections.forget()
        assertNotNull(accountBlock(vm.poolStatus()["accounts-one"]?.account,System.currentTimeMillis()))
    }
    /** Recognizing titles holds the catalog for a moment, again and again. */
    @Test fun theStatusIsAlsoReadWhenTheCatalogIsInUseForAMoment()=app{scenario,vm->
        until("one film"){vm.total("MOVIE")==1 && !CatalogEngine.gate.isLocked}
        watching["u"]=1
        runBlocking{CatalogEngine.gate.lock()}
        try{scenario.onActivity{vm.refreshAccounts()};Thread.sleep(700)}finally{CatalogEngine.gate.unlock()}
        until("the status"){!vm.busy && vm.snapshots["accounts-one"]?.account?.active==1}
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
