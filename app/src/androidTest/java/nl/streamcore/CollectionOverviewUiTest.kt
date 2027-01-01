package nl.streamcore

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.*
import nl.streamcore.ipc.ExternalListItem
import nl.streamcore.ipc.ExternalSeries
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The overview of collections is left and found again at the same place. Made-up collections, no add-on and no network. */
@RunWith(AndroidJUnit4::class)
class CollectionOverviewUiTest{
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val main=CoroutineScope(AndroidUiDispatcher.Main)
    private val app get()=ApplicationProvider.getApplicationContext<Application>()
    private val nav=DiscoveryNavigator()
    private lateinit var vm:MainModel
    private fun name(number:Int)="Saga ${number.toString().padStart(2,'0')}"
    private suspend fun clear()=SeriesSync.library(app).dao.let{dao->dao.all().forEach{dao.clearItems(it.key);dao.remove(it.key)}}

    @Before fun open(){
        runBlocking{
            clear();val library=SeriesSync.library(app)
            (1..40).forEach{n->library.store("fixture",ExternalSeries("f.$n",name(n),"",(1..2).map{ExternalListItem("synthetic","${n*10+it}","MOVIE","${name(n)} part $it",null,2000+it,"${2000+it}-05-01")},emptyList(),"",true,"Example"),"nl-NL")}
        }
        ui.runOnUiThread{
            vm=MainModel(app);nav.open(MediaKind.MOVIE,DiscoveryRoute.SeriesOverview)
            // The way the app does it, in real time; see CatalogViewsContinuityTest.
            val recomposer=Recomposer(main.coroutineContext);main.launch{recomposer.runRecomposeAndApplyChanges()}
            ui.activity.setContent(recomposer){StreamTheme{if(nav.isOpen)DiscoveryScreen(vm,nav){}}}
        }
    }
    @After fun clean(){ui.runOnUiThread{main.cancel()};runBlocking{clear()}}
    private fun until(met:()->Boolean)=ui.waitUntil(20_000){Thread.sleep(10);ui.waitForIdle();met()}
    private fun there(text:String)=ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun top(title:String)=ui.onNodeWithText(title).fetchSemanticsNode().boundsInRoot.top

    @Test fun backFromACollectionLeadsToTheSamePlace(){
        until{there(tr("In mijn catalogus"))}
        // Nothing here is in a catalog.
        ui.onNodeWithText(tr("In mijn catalogus")).performClick();until{there(name(1))}
        // Not performScrollToNode: with animations off, as on the test device, it fails here or never ends.
        ui.onNodeWithTag("series-overview").performScrollToIndex(30);until{there(name(30)) && there(name(31))};ui.waitForIdle()
        val place=top(name(30))
        ui.onNodeWithText(name(30)).performClick()
        until{nav.route is DiscoveryRoute.Series && !there(name(31))}
        Thread.sleep(600);ui.waitForIdle()
        ui.runOnUiThread{nav.back()}
        until{there(name(31)) || there(name(1))}
        assertTrue("The overview started over",there(name(30)))
        assertEquals(place,top(name(30)),1f)
    }
}
