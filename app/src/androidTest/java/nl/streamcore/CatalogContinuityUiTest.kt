package nl.streamcore

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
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
    @After fun empty()=runBlocking{vm.engine.dao.deleteVisibility(source);vm.engine.dao.deleteActive(source);vm.engine.dao.purgeAbandoned(source)}
    private fun show(){
        ui.setContent{StreamTheme{
            val load=rememberCatalogRails(vm,scope,session,"scope",true,emptyList(),emptyList(),true)
            var shown by remember{mutableStateOf(false)}
            // Every value that is drawn, also one that lasts a single frame.
            SideEffect{if(load.index!=null){shown=true} else if(shown)empty+=scope.toString()}
            CatalogRailContent(load,CatalogRailMode.CHANNEL,vm,scope,{_,_->},{},rememberSaveableStateHolder(),active=false)
        }}
        ui.waitUntil(20_000){there("Harbor One") && there("Harbor Two")}
    }
    private fun there(title:String)=ui.onAllNodesWithText(title,substring=true).fetchSemanticsNodes().isNotEmpty()

    @Test fun metadataThatFindsMoreTitlesAddsThemInPlace(){
        show()
        assertFalse(there("Other Name"))
        ui.runOnUiThread{scope=scope.copy(searchAliasKeys=MetadataFilterIdentity.from(media("c","Other Name")).searchAliasToken("gen")+",")}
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
        assertEquals("Harbor Two",vm.keptMedia(ref,all)?.title);assertEquals(2,vm.keptMedia(ref,all)?.variantCount)
        assertNull("Another source",vm.keptMedia(ref,all.copy(sources=listOf("other"))))
        assertNull("Another group",vm.keptMedia(ref,all.copy(choice=BrowseChoice(group="Elsewhere"))))
        assertNull("Only favorites",vm.keptMedia(ref,all.copy(choice=BrowseChoice(favorites=true))))
        assertNull("Gone from the source",vm.keptMedia(ref.copy(id="gone"),all))
        vm.engine.dao.setVisibility(VisibilityRule(source,"MOVIE","ITEM","b",true))
        assertNull("Hidden",vm.keptMedia(ref,all))
        assertNotNull(vm.keptMedia(ref.copy(id="a"),all))
    }
}
