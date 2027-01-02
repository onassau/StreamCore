package nl.streamcore

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.*
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** While metadata and bundles arrive, a list that is on screen changes in place: it never goes back to its placeholder. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class CatalogContinuityUiTest{
    // Effects run on the main thread, as in the app. The rule's own dispatcher goes on with them on the thread of a database
    // read, where a change that comes in while a list is being drawn can stay invisible.
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>(StandardTestDispatcher())
    private val source="continuity"
    private lateinit var vm:MainModel
    private var scope by mutableStateOf(CatalogBrowseScope(listOf(source),MediaKind.MOVIE,BrowseChoice(),"harbor",null,Long.MAX_VALUE,null))
    private var session by mutableStateOf("first")
    private val empty=mutableListOf<String>()
    private fun media(id:String,title:String)=Media(id,source,title,MediaKind.MOVIE,url="https://stream.invalid/$id",group="Studio")
    @Before fun fill()=runBlocking{
        val app=ApplicationProvider.getApplicationContext<Application>()
        ui.runOnUiThread{vm=MainModel(app)}
        vm.engine.dao.insert(listOf(media("a","Harbor One"),media("b","Harbor Two"),media("c","Other Name")).map{vm.engine.crypto.row(it,"gen")})
        vm.engine.dao.activate(ActiveCatalog(source,"MOVIE","gen"))
    }
    // Bundles outlive the catalog that they were made from: every test uses the same titles and would start with them joined.
    @After fun empty()=runBlocking{vm.engine.db.identityIndex().run{clearPublications();deleteSourceMembers(source)};vm.engine.dao.deleteVisibility(source);vm.engine.dao.deleteActive(source);vm.engine.dao.purgeAbandoned(source)}
    private fun show(initial:CatalogRailIndex?=null){
        ui.setContent{StreamTheme{
            val load=rememberCatalogRails(vm,scope,session,"scope",true,emptyList(),emptyList(),true,initial)
            var shown by remember{mutableStateOf(false)}
            // Every value that is drawn, also one that lasts a single frame.
            SideEffect{if(load.index!=null){shown=true} else if(shown)empty+=scope.toString()}
            CatalogRailContent(load,CatalogRailMode.CHANNEL,vm,scope,{_,_->},{},rememberSaveableStateHolder(),active=false)
        }}
        ui.waitUntil(20_000){there("Harbor One") && there("Harbor Two")}
    }
    private fun bundle(title:String,vararg ids:String)=runBlocking{
        val dao=vm.engine.db.identityIndex()
        dao.putMembers(ids.map{LogicalMember(source,it,"MOVIE",title,"canonical:harbor","CONFIRMED","seen")})
        dao.publish(LogicalPublication("MOVIE",title,"seen",session,dao.activeStamp(),"scope",android.os.SystemClock.elapsedRealtimeNanos()))
    }
    private fun cards()=ui.onAllNodesWithText("Harbor",substring=true).fetchSemanticsNodes().size
    /** A page of Discover starts with the rails of the catalog under it, and used to keep them as they were. */
    @Test fun aNewBundleJoinsOnAPageThatStartedFromTheRailsOfAnother(){
        val index=runBlocking{buildCatalogRails(collapseRailProjection(vm.engine.db.readRailProjection(scope,session,"scope",true)),emptyList(),emptyMap(),"MOVIE",emptyList())}
        show(index)
        assertEquals(2,cards())
        // Two titles with the same metadata, each compared by itself.
        bundle(media("a","Harbor One").identity().key,"a");bundle(media("b","Harbor Two").identity().key,"b")
        ui.waitUntil(20_000){cards()==1}
        assertEquals("The placeholder never came back",emptyList<String>(),empty)
    }
    @Test fun aNewBundleJoinsInTheRowsOnScreen(){
        show()
        bundle(media("a","Harbor One").identity().key,"a");bundle(media("b","Harbor Two").identity().key,"b")
        ui.waitUntil(20_000){cards()==1}
        assertEquals("The placeholder never came back",emptyList<String>(),empty)
    }
    /** Nothing else offers these titles: the sweep over the whole catalog waits until the phone has been idle. */
    @Test fun aCollectionHasTheTitlesOnScreenCompared()=runBlocking{
        vm.engine.dao.insert(listOf("e","f").map{vm.engine.crypto.row(media(it,"Lantern Bay").copy(providerYear=2024),"gen")})
        val rows=collapseRailProjection(vm.engine.db.readRailProjection(scope.copy(search="lantern"),session,"scope",true))
        assertEquals("Apart at first",listOf(1,1),rows.map{it.variantCount})
        val page=DiscoveryContext(vm,DiscoveryNavigator(),MediaKind.MOVIE,scope,null,false,emptyList(),RailCards(),{_,_->},{})
        ui.setContent{StreamTheme{EntryGrid(rows.map{CollectionEntry(it,null)},page,false,CollectionSort.SOURCE,AvailabilityFilter.ALL){}}}
        ui.waitUntil(20_000){there("Lantern Bay")}
        val work=launch(Dispatchers.IO){vm.identityRunner.run(listOf(source))}
        try{
            suspend fun together()=vm.engine.db.identityIndex().membersSince("MOVIE",listOf(source),IdentityPublication.session.value,identitySourceScope(listOf(source)),0L).filter{it.id in setOf("e","f")}
            // The clock of the screen stands still by itself, and a title counts once scrolling has rested.
            withTimeout(20_000){while(together().size<2){ui.mainClock.advanceTimeBy(SCREEN_REST);delay(200)}}
            assertEquals(1,together().map{it.logicalId}.distinct().size)
        }finally{work.cancelAndJoin()}
    }
    private fun there(title:String)=ui.onAllNodesWithText(title,substring=true).fetchSemanticsNodes().isNotEmpty()

    @Test fun metadataThatFindsMoreTitlesAddsThemInPlace(){
        show()
        assertFalse(there("Other Name"))
        ui.runOnUiThread{scope=scope.copy(searchAliasKeys=KeyList.of(media("c","Other Name").let{MetadataFilterIdentity.from(it).searchAliasToken(it.identity().year)}))}
        ui.waitUntil(20_000){there("Other Name")}
        assertTrue(there("Harbor One"));assertEquals("The placeholder never came back",emptyList<String>(),empty)
    }
    @Test fun withdrawnBundlesAndAFinishedImportKeepTheList(){
        show()
        ui.runOnUiThread{session="second"};ui.waitForIdle()
        assertTrue(there("Harbor One"))
        runBlocking{
            vm.engine.dao.insert(listOf(media("a","Harbor One"),media("b","Harbor Two"),media("d","Harbor Three")).map{vm.engine.crypto.row(it,"next")})
            vm.engine.dao.activate(ActiveCatalog(source,"MOVIE","next"))
        }
        ui.waitUntil(20_000){there("Harbor Three")}
        assertTrue(there("Harbor One"));assertEquals("The placeholder never came back",emptyList<String>(),empty)
    }
    @Test fun aHiddenTitleLeavesAtOnceAndAnotherSearchStartsOver(){
        show()
        runBlocking{vm.engine.dao.setVisibility(VisibilityRule(source,"MOVIE","ITEM","b",true))}
        ui.waitUntil(20_000){!there("Harbor Two") && there("Harbor One")}
        assertTrue("What somebody hides is not kept until the next read",empty.isNotEmpty())
        empty.clear()
        ui.runOnUiThread{scope=scope.copy(search="other")}
        ui.waitUntil(20_000){there("Other Name")}
        assertFalse(there("Harbor One"));assertTrue(empty.isNotEmpty())
    }
    /** The featured title of an earlier visit is read by itself, so it has to pass the same choices as the rows. */
    @Test fun aFeaturedTitleOfAnEarlierVisitObeysWhatIsHiddenAndFiltered()=runBlocking{
        val all=scope.copy(search="");val ref=FeaturedRef(source,"b",2)
        suspend fun kept(ref:FeaturedRef,scope:CatalogBrowseScope)=vm.engine.cards.resolveRetained(PhysicalCatalogKey(ref.source,ref.id),scope,ref.versions)
        assertEquals("Harbor Two",kept(ref,all)?.title);assertEquals(2,kept(ref,all)?.variantCount)
        assertNull("Another source",kept(ref,all.copy(sources=listOf("other"))))
        assertNull("Another group",kept(ref,all.copy(choice=BrowseChoice(group="Elsewhere"))))
        assertNull("Only favorites",kept(ref,all.copy(choice=BrowseChoice(favorites=true))))
        assertNull("Gone from the source",kept(ref.copy(id="gone"),all))
        vm.engine.dao.setVisibility(VisibilityRule(source,"MOVIE","ITEM","b",true))
        assertNull("Hidden",kept(ref,all))
        assertNotNull(kept(ref.copy(id="a"),all))
    }
}
