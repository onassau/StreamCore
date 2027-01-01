package nl.streamcore

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Both sides of sending a film, one device at a time. The add-on and the other device are stand-ins; all data is synthetic. */
@OptIn(ExperimentalTestApi::class,ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class WatchOnUiTest{
    @get:Rule(order=0) val ready=ReadyApp()
    @get:Rule(order=1) val compose=createEmptyComposeRule(StandardTestDispatcher())
    private val context:Context=InstrumentationRegistry.getInstrumentation().targetContext
    private val source="watch-source";private val film=Media("film-1",source,"Voorbeeldfilm (2014)",MediaKind.MOVIE,url="https://stream.invalid/film.mp4")
    private val posted=java.util.concurrent.CopyOnWriteArrayList<KnowledgeRequestRow>()
    private val devices=WatchOn.devices;private val post=WatchOn.post;private var before=emptyList<Source>();private val directory get()=context.getSharedPreferences("local_profiles",Context.MODE_PRIVATE);private var profiles:String?=null
    private val tablet=SyncDevice("0123456789abcdef",PeerSyncState.IDLE,0,"Tablet")

    @Before fun fill()=runBlocking{
        val store=Store(context);before=store.sources();profiles=directory.getString("directory",null);store.saveSources(listOf(Source(source,"Bron","https://provider-a.invalid",SourceKind.M3U)))
        val db=CatalogDb.open(context);db.catalog().insert(listOf(store.catalogCrypto().row(film,"watch")));db.catalog().activate(ActiveCatalog(source,"MOVIE","watch"));db.catalog().migrated(MigratedSource(source))
        WatchOn.clear(context);WatchOnNews.tapped.value=null
        WatchOn.devices={listOf(tablet)}
        WatchOn.post={c,row->posted+=row;MetadataCacheDb.get(c).knowledge().let{it.requestState(row.ref,"SUBMITTED",row.updatedAt);it.putPeers(listOf(KnowledgePeerRow(row.ref,tablet.id,"Tablet",PeerSyncState.APPLIED.name,row.updatedAt)))};SyncStart.PLANNED}
    }
    @After fun restore()=runBlocking{
        WatchOn.devices=devices;WatchOn.post=post;WatchOn.clear(context);directory.edit().putString("directory",profiles).commit();CatalogDb.open(context).catalog().run{deleteCatalog(source);deleteActive(source)};Store(context).saveSources(before)
    }
    private inline fun app(block:()->Unit){
        try{ActivityScenario.launch(MainActivity::class.java).use{scenario->
            lateinit var vm:MainModel
            scenario.onActivity{vm=androidx.lifecycle.ViewModelProvider(it)[MainModel::class.java]}
            // Do not navigate through a transient initial catalog while the fixture is loading.
            until("the fixture source"){vm.initialized && !vm.busy && vm.sources.singleOrNull()?.id==source}
            block()
        }}finally{compose.mainClock.advanceTimeBy(1_000)}
    }
    private fun until(what:String,condition:()->Boolean){try{compose.waitUntil(30_000){condition()}}catch(e:ComposeTimeoutException){throw AssertionError("Not reached: $what. On screen: "+runCatching{compose.onAllNodes(isRoot()).fetchSemanticsNodes().joinToString(" || "){root->words(root).joinToString(" | ").take(1500)}}.getOrDefault("nothing, the app is closed"),e)}}
    /** Synthetic screens only. */
    private fun words(n:SemanticsNode):List<String> = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map{it.text}+n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()+n.children.flatMap(::words)
    private fun shown(m:SemanticsMatcher)=compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    private data class MenuPlacement(val index:Int,val button:Rect,val viewport:Rect,val strip:Rect?){
        val exposed get()=button.width>0 && button.height>0 &&
            button.left>=viewport.left-1 && button.right<=viewport.right+1 &&
            button.top>=viewport.top-1 && button.bottom<=viewport.bottom+1 &&
            (strip==null || button.bottom<=strip.top+1)
    }
    private fun placements(matcher:SemanticsMatcher):List<MenuPlacement>{
        val viewport=compose.onAllNodesWithTag("catalog-rails-list").fetchSemanticsNodes().firstOrNull()?.boundsInRoot ?: return emptyList()
        val strip=compose.onAllNodesWithTag("process-strip",useUnmergedTree=true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot
        return compose.onAllNodes(matcher).fetchSemanticsNodes().mapIndexed{i,node->MenuPlacement(i,node.boundsInRoot,viewport,strip)}
    }
    /** The fixture is one film in the first rail, after the billboard. Make its real menu reachable. */
    private fun open(what:String,button:String,goal:SemanticsMatcher){
        val matcher=hasContentDescription(button) and hasClickAction()
        val rails=compose.onNodeWithTag("catalog-rails-list")
        until("the catalog rail"){shown(hasTestTag("catalog-rails-list"))}
        var last=emptyList<MenuPlacement>()
        // A precomposed lazy item can have a semantics node before it has visible bounds.
        // ScrollToIndex posts the scroll to the list; wait for its layout and the rail's entry
        // animation. Never run an unbounded scroll search or mutate the screen inside waitUntil.
        repeat(3){attempt->
            if(shown(goal))return
            if(attempt==1){
                // A real vertical gesture also works when a new rail snapshot reset the scroll.
                rails.performTouchInput{swipeUp(startY=height*.85f,endY=height*.15f,durationMillis=400)}
            }else rails.performScrollToIndex(1)
            compose.mainClock.advanceTimeBy(350)
            var previous:MenuPlacement?=null
            var ready:MenuPlacement?=null
            try{
                compose.waitUntil(7_500){
                    last=placements(matcher)
                    val current=last.firstOrNull{it.exposed}
                    if(current!=null && current==previous)ready=current
                    previous=current
                    ready!=null
                }
            }catch(_:ComposeTimeoutException){return@repeat}
            val placed=ready ?: return@repeat
            // Recheck the actual geometry just before the touch; a new snapshot may replace it.
            val now=placements(matcher).getOrNull(placed.index) ?: return@repeat
            if(now!=placed || !now.exposed)return@repeat
            val target=compose.onAllNodes(matcher)[now.index]
            assertTrue("The menu is inside its scrollable viewport and above the process strip: $now",now.exposed)
            target.assertIsDisplayed().performTouchInput{click(center)}
            // A rebuild can close a menu opened on an older row. Give the popup time to settle.
            try{compose.waitUntil(3_000){shown(goal)};return}catch(_:ComposeTimeoutException){/* try again */}
        }
        throw AssertionError("Not reached: $what. Last menu placements: $last")
    }
    private suspend fun row()=CatalogDb.open(context).catalog().playableRow(source,"MOVIE",film.id)!!
    private fun arrives(type:String,content:ByteArray)=runBlocking{WatchOn.receive(context,type,content,"MOVIE",listOf(row()))}
    private val id="00000000-0000-4000-8000-0000000000aa"
    private fun ask(revision:Int=1,stop:Boolean=false)=WatchAsk(id,revision,WatchSpot(null,43*60_000L,7_200_000L),System.currentTimeMillis(),"Telefoon",stop)

    @Test fun sendingShowsTheReplyOfTheOtherDevice()=app{
        until("films"){shown(hasText("Films"))};compose.onAllNodesWithText("Films").onLast().performClick()
        open("the menu","Media-opties",hasText("Details"));compose.onAllNodesWithText("Details").onLast().performClick()
        until("the details"){shown(hasContentDescription("Afspeelopties"))};compose.onAllNodesWithContentDescription("Afspeelopties").onFirst().performClick()
        until("the choice"){shown(hasTestTag("watch-on-add"))};compose.onNodeWithTag("watch-on-add").performClick()
        until("the device"){shown(hasTestTag("watch-on-send"))};compose.onNodeWithTag("watch-on-send").performClick()
        until("the question over there"){shown(hasText(tr("Staat daar op het scherm, wacht op antwoord")))}
        assertEquals(tablet.id,posted.single().targets);assertTrue(posted.single().id.startsWith("watch:"))
        val sent=WatchOn.state.value.sent.single()
        assertEquals(1,arrives(WatchOnWire.ANSWER,WatchAnswer(sent.ask.id,1,WatchReply.WATCHING).encode()).applied)
        until("the reply"){shown(hasText(tr("Speelt daar verder")))}
    }
    @Test fun aQuestionCanBeRefusedAndTakenBack()=app{
        until("the app"){shown(hasText("Films"))}
        assertEquals(1,arrives(WatchOnWire.ASK,ask().encode()).applied)
        until("the question"){shown(hasTestTag("watch-call"))};assertTrue(shown(hasText("43:00",substring=true)));assertTrue(shown(hasText("Telefoon",substring=true)))
        compose.onNodeWithTag("watch-call-no").performClick()
        until("the refusal"){!shown(hasTestTag("watch-call")) && posted.isNotEmpty()}
        assertEquals(WatchReply.LATER,WatchOn.state.value.calls.single().reply);assertEquals(WatchOnWire.answerRef(id),posted.single().ref);assertEquals("All devices hear it, one uses it","",posted.single().targets)
        arrives(WatchOnWire.ASK,ask(2).encode());until("asked again"){shown(hasTestTag("watch-call"))}
        arrives(WatchOnWire.ASK,ask(3,true).encode());until("taken back"){!shown(hasTestTag("watch-call"))}
    }
    /** Opens the question with yes, and hands over the model once the player is there. */
    private fun yes(block:(MainModel)->Unit){
        try{ActivityScenario.launch(MainActivity::class.java).use{scenario->
            until("the app"){shown(hasText("Films"))}
            arrives(WatchOnWire.ASK,ask().encode())
            until("the question"){shown(hasTestTag("watch-call"))};compose.onNodeWithTag("watch-call-yes").performClick()
            until("the player"){!shown(hasTestTag("watch-call")) && IdentityBackground.playing}
            assertNull("Opening is not watching yet",WatchOn.state.value.calls.single().reply);assertTrue(posted.isEmpty())
            scenario.onActivity{block(androidx.lifecycle.ViewModelProvider(it)[MainModel::class.java])}
        }}finally{compose.mainClock.advanceTimeBy(1_000)}
    }
    @Test fun yesStartsWhereTheOtherDeviceWasAndSaysSoOnceItPlays(){
        yes{vm->assertEquals(43*60_000L,vm.playerResume(film));vm.position(film,43*60_000L+1_000,7_200_000L)}
        // The app closed right after the first picture: the other device hears it all the same.
        // Half a second later the place follows as a message of its own; on a slow device both are there by now.
        fun reply()=posted.filter{it.ref==WatchOnWire.answerRef(id)}
        until("the reply"){WatchOn.state.value.calls.single().reply==WatchReply.WATCHING && reply().isNotEmpty()}
        assertNotNull(runBlocking{WatchOn.parcel(context,reply().single().id)})
        assertEquals("The same question a second time",1,arrives(WatchOnWire.ASK,ask().encode()).same)
        assertEquals("Nothing is asked again",WatchReply.WATCHING,WatchOn.state.value.calls.single().reply)
    }
    @Test fun aFilmThatNeverPlayedIsNotReportedAsWatching(){
        yes{it.stop()}
        until("the reply"){WatchOn.state.value.calls.single().reply==WatchReply.UNABLE}
    }
    @Test fun nothingArrivesWhereTheOwnerDoesNotWantIt()=runBlocking{
        WatchOn.setAllowed(context,false)
        try{assertEquals(1,arrives(WatchOnWire.ASK,ask().encode()).rejected);assertTrue(WatchOn.state.value.calls.isEmpty())}finally{WatchOn.setAllowed(context,true)}
        val place=WatchPlace("00112233aabbccdd","Tablet",WatchSpot(null,600_000,7_200_000),System.currentTimeMillis(),false,WatchOnWire.who("Sam")).encode()
        val sam=LocalProfiles(context).run{val me=read().active;save(me,null,"Sam",false).profiles.first{it.name=="Sam"}.context}
        assertEquals("Not asked for",1,arrives(WatchOnWire.PLACE,place).rejected)
        WatchOn.setSharing(context,sam,true);assertEquals(1,arrives(WatchOnWire.PLACE,place).applied)
        val known=WatchOn.state.value.far.single();assertEquals("Only in the profile of that name",sam.id,known.profile);assertEquals("Voorbeeldfilm",known.title.take(13))
        assertTrue(watchOffers(WatchOn.state.value,emptyList()).isEmpty())
    }
    @Test fun aSentTitleTellsWhereItWasLeftAndNothingElseDoes()=runBlocking{
        fun progress(position:Long)=watchCheckpoint(film,position,7_200_000,System.currentTimeMillis())!!
        WatchOn.moved(film,progress(600_000));WatchOn.flush(context);assertTrue("Nobody asked",posted.isEmpty())
        arrives(WatchOnWire.ASK,ask().encode());WatchOn.reply(context,id,WatchReply.WATCHING);posted.clear()
        WatchOn.moved(film,progress(3_600_000));WatchOn.flush(context)
        val row=posted.single();assertEquals("Only the device that sent it",tablet.id,row.targets)
        assertEquals(3_600_000L,WatchPlace.decode(WatchOn.parcel(context,row.id)!!.content).spot.position)
        WatchOn.moved(film,progress(3_610_000));WatchOn.flush(context);assertEquals("Ten seconds is no news",1,posted.size)
    }
}
