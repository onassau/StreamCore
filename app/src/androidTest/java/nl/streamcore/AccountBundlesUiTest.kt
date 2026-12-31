package nl.streamcore

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * With two accounts at one provider the catalog offers them as one choice, while versions are bundled over both. The list and the
 * index have to mean the same sources, or every version stays a card of its own. The whole app runs here: every version gets the same
 * match, and the loop of the app bundles them.
 */
@OptIn(ExperimentalTestApi::class,ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class AccountBundlesUiTest{
    @get:Rule(order=0) val ready=ReadyApp()
    @get:Rule(order=1) val compose=createEmptyComposeRule(StandardTestDispatcher())
    private val context:Context=InstrumentationRegistry.getInstrumentation().targetContext
    // Nothing answers there: the catalog is already on the device.
    private val sources=listOf("one" to "u","two" to "v").map{(id,user)->Source("bundles-$id","iptv $id","http://127.0.0.1:9",SourceKind.XTREAM,user,"p",allowHttp=true)}
    private val generation=java.util.UUID.randomUUID().toString()
    private val versions=listOf("DE| Harbor Lights (2024)","MULTI| Harbor Lights (2024)","EN| Harbor Lights (2024)")
    private var before=emptyList<Source>()
    private var modes=emptyMap<MediaKind,CatalogRailMode>()

    private fun media(s:Source,i:Int,kind:MediaKind):Media{
        val number="${8352910+i}"
        return if(kind==MediaKind.MOVIE)Media(stableId(s.id,"MOVIE",number),s.id,versions[i],kind,xtream(s)!!.stream("movie",number,"mkv"),group="Studio")
            else Media(stableId(s.id,"SERIES",number),s.id,versions[i],kind,seriesId=number,group="Studio")
    }
    private val kinds=listOf(MediaKind.MOVIE,MediaKind.SERIES)
    private val everything get()=sources.flatMap{s->versions.indices.flatMap{i->kinds.map{media(s,i,it)}}}

    @Before fun fill()=runBlocking{
        val store=Store(context);before=store.sources();store.saveSources(sources)
        val dao=CatalogDb.open(context).catalog();val crypto=store.catalogCrypto()
        dao.insert(everything.map{crypto.row(it,generation)})
        for(s in sources){
            for(kind in listOf("MOVIE","SERIES"))dao.activate(ActiveCatalog(s.id,kind,generation))
            dao.migrated(MigratedSource(s.id))
        }
    }
    @After fun restore()=runBlocking{
        val db=CatalogDb.open(context)
        val cache=MetadataCache(MetadataCacheDb.get(context),Store(context).catalogCrypto(),db)
        for(m in everything)MetadataFilterIdentity.from(m).let{cache.remove(it.key("nl-NL"),it,"nl-NL")}
        db.identityIndex().run{clearPublications();for(s in sources)deleteSourceMembers(s.id);next(512).forEach{complete(it.kind,it.identityTitle)}}
        for(s in sources){db.catalog().deleteCatalog(s.id);db.catalog().deleteActive(s.id)}
        val prefs=BrowsePreferences(context,ProfileContext.LOCAL);modes.forEach{(kind,mode)->prefs.setRailMode(kind,mode)}
        Store(context).saveSources(before)
    }
    /** What decides whether versions join, to tell a wrong scope from a setting that another test left behind. */
    private fun state():String=runBlocking{
        val db=CatalogDb.open(context);val dao=db.identityIndex()
        fun rows(sql:String)=db.openHelper.readableDatabase.query(sql).use{c->buildList{while(c.moveToNext())add((0 until c.columnCount).map{c.getString(it)?.take(24)})}}
        "cards ${compose.onAllNodes(hasText("Harbor Lights",substring=true)).fetchSemanticsNodes().map{it.boundsInRoot}}, members ${rows("SELECT source,kind,identityTitle,logicalId,confidence FROM logical_member")}, "+
            "publications ${rows("SELECT kind,identityTitle,session,catalogStamp,sourceScope FROM logical_publication")}, stamp ${dao.activeStamp().take(24)}, session ${IdentityPublication.session.value}, scope ${bundleScope(sources)}, "+
            "waiting ${dao.next(20)}, enabled ${ProgressiveIdentityRunner(context.applicationContext as android.app.Application,CatalogEngine(context)).enabled()}, posters ${ResourcePreferences(context).posterMode()}, paused ${PriorityExecution.paused.value}, "+
            "gate ${CatalogEngine.gate.isLocked}, loading ${IdentityBackground.browseLoading}, busy ${IdentityBackground.busy}, playing ${IdentityBackground.playing}"
    }
    private fun until(what:String,condition:()->Boolean){try{compose.waitUntil(60_000){condition()}}catch(e:ComposeTimeoutException){throw AssertionError("Not reached: $what; now ${state()}")}}
    /** What a screen does when it finds a title: the same description for every version. */
    private fun match(kind:MediaKind)=runBlocking{
        val cache=MetadataCache(MetadataCacheDb.get(context),Store(context).catalogCrypto(),CatalogDb.open(context))
        val record=MetadataRecord("Example","42","Harbor Lights",kind.name,2024,"",5.8,12)
        val match=RememberedMetadataMatch("example/.Service","pin","Example","42","Harbor Lights",kind.name,2024,2024)
        CatalogEngine.gate.withLock{for(m in everything.filter{it.kind==kind})MetadataFilterIdentity.from(m).let{cache.save(it.key("nl-NL"),record,identity=it,language="nl-NL",match=match)}}
    }
    private fun cards()=compose.onAllNodes(hasText("Harbor Lights",substring=true)).fetchSemanticsNodes().size
    private fun app(mode:CatalogRailMode,block:(MainModel)->Unit){
        val prefs=BrowsePreferences(context,ProfileContext.LOCAL)
        modes=kinds.associateWith(prefs::railMode);modes.keys.forEach{prefs.setRailMode(it,mode)}
        try{ActivityScenario.launch(MainActivity::class.java).use{scenario->
            until("the app"){compose.onAllNodes(hasText("Films")).fetchSemanticsNodes().isNotEmpty()}
            lateinit var vm:MainModel;scenario.onActivity{vm=ViewModelProvider(it)[MainModel::class.java]}
            until("the sources"){vm.initialized && vm.sources.size==2 && !vm.busy}
            // The test clock stops the loop that the app starts itself ("Flow invariant is violated"), so the same one runs here.
            val work=CoroutineScope(Dispatchers.IO).launch{vm.identityRunner.run(bundleSources(vm.sources))}
            try{block(vm)}finally{runBlocking{work.cancelAndJoin()}}
        }}finally{compose.mainClock.advanceTimeBy(1_000)}
    }
    private fun open(tab:String)=compose.onAllNodes(hasText(tab) and hasClickAction()).onLast().performClick()

    @Test fun theFlatListShowsOneCard()=app(CatalogRailMode.FLAT){_->
        for((tab,kind) in listOf("Films","Series").zip(kinds)){
            open(tab)
            // The film above the list is one of them.
            until("$tab: three versions"){cards()==1+3}
            match(kind)
            until("$tab: one card for three versions"){cards()==1+1}
        }
    }
    @Test fun theRowsShowOneCard()=app(CatalogRailMode.CHANNEL){vm->
        for((tab,kind) in listOf("Films","Series").zip(kinds)){
            open(tab)
            fun rows()=vm.shelves[kind]?.index?.rows.orEmpty()
            until("$tab: three versions"){rows().distinctBy{it.presentationKey}.size==3}
            match(kind)
            until("$tab: one bundle of three"){rows().size==3 && rows().distinctBy{it.presentationKey}.size==1}
        }
    }
}
