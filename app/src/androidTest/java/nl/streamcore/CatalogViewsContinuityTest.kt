package nl.streamcore

import android.app.Application
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.room.withTransaction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * One property for every screen with titles: while an import, metadata and bundles arrive, what is on screen stays there.
 * A new screen needs one line here, see [stays].
 */
@RunWith(AndroidJUnit4::class)
class CatalogViewsContinuityTest{
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val main=CoroutineScope(AndroidUiDispatcher.Main)
    /**
     * Shows [content] the way the app does, with everything on the main thread and in real time. The rule's own way goes on
     * with an effect on the thread of a database read, where a change can stay invisible while a list is being drawn.
     */
    private fun show(content:@Composable ()->Unit)=ui.runOnUiThread{
        val recomposer=Recomposer(main.coroutineContext)
        main.launch{recomposer.runRecomposeAndApplyChanges()}
        ui.activity.setContent(recomposer){StreamTheme{content()}}
    }
    private fun pause(millis:Long)=Thread.sleep(millis)
    private val app get()=ApplicationProvider.getApplicationContext<Application>()
    private val source=Source("views","Example",url="https://stream.invalid",kind=SourceKind.M3U)
    private var before=emptyList<Source>()
    private lateinit var vm:MainModel
    private val now=System.currentTimeMillis()
    private fun film(number:Int)=Media("f$number",source.id,"Harbor ${number.toString().padStart(3,'0')}",MediaKind.MOVIE,url="https://stream.invalid/$number",group="Studio")

    private fun open(films:Int){
        val store=Store(app);before=store.sources();store.saveSources(listOf(source))
        val db=CatalogDb.open(app);val crypto=store.catalogCrypto()
        runBlocking{
            val all=(1..films).map(::film)
            // Not a source from before the database: that would replace the titles once.
            db.catalog().migrated(MigratedSource(source.id))
            publish(db,crypto,"base",emptyList(),now-2000);publish(db,crypto,"g0",all,now-1000)
            val library=PersonalLibraryRepository(db,ProfileContext.LOCAL)
            all.forEach{library.toggle(LibraryCollection.WATCHLIST,LibraryMediaRef.from(it))}
            all.take(3).forEach{db.watchProgress().put(watchCheckpoint(it,1_800_000,6_000_000,now)!!.toRow(crypto,ProfileContext.LOCAL.id))}
        }
        ui.runOnUiThread{vm=MainModel(app)}
    }
    private suspend fun publish(db:CatalogDb,crypto:CatalogCrypto,generation:String,films:List<Media>,at:Long){
        val dao=db.catalog()
        dao.insert((films+film(900)).map{crypto.row(it,generation)})
        db.withTransaction{
            publishTimeline(db.timeline(),source.id,"MOVIE",generation,at,false,films.size+1)
            dao.recordSeen(source.id,generation,"MOVIE",at);dao.activate(ActiveCatalog(source.id,"MOVIE",generation));dao.prune(source.id,"MOVIE",generation)
        }
    }
    @After fun clean()=runBlocking{
        ui.runOnUiThread{main.cancel()}
        val db=CatalogDb.open(app)
        db.catalog().deleteVisibility(source.id);db.catalog().deleteActive(source.id);db.catalog().purgeAbandoned(source.id)
        db.timeline().deleteSourceEvents(source.id);db.timeline().deleteSourceCommits(source.id);db.timeline().deleteSourceCursor(source.id)
        db.openHelper.writableDatabase.execSQL("DELETE FROM personal_library_entries WHERE source='views'")
        db.openHelper.writableDatabase.execSQL("DELETE FROM watch_progress")
        db.catalog().deleteSeen(source.id)
        Store(app).saveSources(before)
    }
    private fun until(millis:Long,met:()->Boolean)=ui.waitUntil(millis){pause(10);ui.waitForIdle();met()}
    private fun there(title:String)=ui.onAllNodesWithText(title,substring=true).fetchSemanticsNodes().isNotEmpty()

    /** What the screen says now; for the main thread. */
    private fun texts():List<String>{
        fun roots(view:View):List<ViewRootForTest> =if(view is ViewRootForTest)listOf(view) else (view as? ViewGroup)?.let{g->(0 until g.childCount).flatMap{roots(g.getChildAt(it))}}.orEmpty()
        fun texts(node:SemanticsNode):List<String> =node.config.getOrNull(SemanticsProperties.Text).orEmpty().map{it.text}+node.children.flatMap(::texts)
        return roots(ui.activity.window.decorView).flatMap{texts(it.semanticsOwner.unmergedRootSemanticsNode)}
    }
    /** Shows [view] with [films] titles, lets everything happen that happens during an import, and looks at the screen all the time.
     * [never] is a text that would mean that a card lost what it showed. */
    private fun stays(films:Int=3,deep:Boolean=false,never:String?=null,view:@Composable ()->Unit){
        open(films)
        show(view)
        until(20_000){there("Harbor 0")}
        val list=ui.onAllNodes(hasScrollToIndexAction()).onLast()
        if(deep){
            // Far enough to drop the first pages.
            repeat(45){list.performTouchInput{swipeUp(durationMillis=60)};ui.waitForIdle();pause(150)}
            until(20_000){!there("Harbor 001")}
        }
        ui.waitForIdle();if(never!=null)until(20_000){!there(tr(never))}
        val title=ui.onAllNodesWithText("Harbor ",substring=true).fetchSemanticsNodes().let{it[it.size/2]}
            .config[SemanticsProperties.Text].first{"Harbor" in it.text}.text
        val missing=mutableListOf<String>();var event="";val lost=never?.let{tr(it)}
        // Every picture that is drawn, also one that lasts a single frame.
        val look=ViewTreeObserver.OnPreDrawListener{
            val texts=texts()
            if(texts.none{title in it} || lost!=null && texts.any{lost in it})missing+=event
            true
        }
        ui.runOnUiThread{ui.activity.window.decorView.viewTreeObserver.addOnPreDrawListener(look)}
        fun look(what:String,times:Int=25){
            event=what
            repeat(times){step->
                // A database that is as busy as on a phone during an import, so a card without its last result would show.
                repeat(if(step<6)12 else 2){vm.engine.db.queryExecutor.execute{Thread.sleep(60)}}
                ui.waitForIdle();pause(25)
            }
        }
        repeat(2){round->
            runBlocking{publish(vm.engine.db,vm.engine.crypto,"next$round",(1..films).map(::film),now-1000)};look("import $round")
            runBlocking{IdentityPublication.mutateScoped{}};look("metadata $round")
            runBlocking{IdentityPublication.mutate{}};look("bundles $round")
        }
        look("afterwards",60);assertTrue(there(title))
        assertEquals("$title left the screen (of $films)",emptyList<String>(),missing)
    }
    @Test fun watchlist()=stays{MyLibraryScreen(vm,LibrarySection.WATCHLIST.name,{},true)}
    @Test fun aLongWatchlistKeepsItsPlace()=stays(400,deep=true){MyLibraryScreen(vm,LibrarySection.WATCHLIST.name,{},true)}
    @Test fun continueWatching()=stays{MyLibraryScreen(vm,LibrarySection.CONTINUE.name,{},true)}
    @Test fun recentlyWatched()=stays{MyLibraryScreen(vm,LibrarySection.RECENT.name,{},true)}
    @Test fun timeMachine()=stays(never="Niet beschikbaar in deze momentopname"){CatalogTimelineScreen(vm,true){}}

    @Test fun whatSomebodyHidesLeavesTheHistory(){
        open(3)
        show{MyLibraryScreen(vm,LibrarySection.RECENT.name,{},true)}
        until(20_000){there("Harbor 002") && there("Harbor 001")}
        runBlocking{vm.engine.dao.setVisibility(VisibilityRule(source.id,"MOVIE","ITEM","f2",true))}
        until(20_000){!there("Harbor 002")};assertTrue(there("Harbor 001"))
    }
    @Test fun aReadThatFailsKeepsWhatWasThereAndAnotherRequestStartsOver(){
        var request by mutableStateOf("a");var behind by mutableIntStateOf(0);var fail=false
        val seen=mutableListOf<String?>()
        show{
            val kept=rememberKept(request,null,behind,"failed"){if(fail)error("offline") else "$request$behind"}
            SideEffect{seen+=kept?.value}
        }
        until(5_000){seen.last()=="a0"}
        ui.runOnUiThread{behind=1};until(20_000){seen.last()=="a1"}
        fail=true;ui.runOnUiThread{behind=2};repeat(40){ui.waitForIdle();pause(50)}
        assertEquals("Nothing empty in between",listOf(null,"a0","a1"),seen.distinct())
        ui.runOnUiThread{request="b"};until(5_000){seen.last()=="failed"}
        assertNull(seen[seen.lastIndexOf("a1")+1])
    }
}
