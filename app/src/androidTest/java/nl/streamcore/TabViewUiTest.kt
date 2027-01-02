package nl.streamcore

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The whole app, with a few films, series and channels: a tab comes back as it was left and starts over at a second tap,
 * and a view that is chosen while searching goes away with the search.
 */
@OptIn(ExperimentalTestApi::class,ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class TabViewUiTest{
    @get:Rule(order=0) val ready=ReadyApp()
    @get:Rule(order=1) val compose=createEmptyComposeRule(StandardTestDispatcher())
    private val context:Context=InstrumentationRegistry.getInstrumentation().targetContext
    // Nothing answers there: the catalog is already on the device.
    private val source=Source("tab-view","iptv tab","http://127.0.0.1:9",SourceKind.XTREAM,"u","p",allowHttp=true)
    private val generation=java.util.UUID.randomUUID().toString()
    private val kinds=listOf(MediaKind.MOVIE,MediaKind.SERIES,MediaKind.TV)
    private var before=emptyList<Source>()
    private var modes=emptyMap<MediaKind,CatalogRailMode>()
    private var tvView=TvView.CHANNELS
    private val prefs get()=BrowsePreferences(context,ProfileContext.LOCAL)

    private fun media(kind:MediaKind,i:Int):Media{
        val name=listOf("Harbor Lights","Paper Moons","Glass Rivers")[i];val number="${7352910+i}"
        return Media(stableId(source.id,kind.name,number),source.id,name,kind,
            if(kind==MediaKind.SERIES)"" else xtream(source)!!.stream(if(kind==MediaKind.MOVIE)"movie" else "live",number,if(kind==MediaKind.MOVIE)"mkv" else "ts"),
            group="Studio",seriesId=if(kind==MediaKind.SERIES)number else "")
    }
    @Before fun fill()=runBlocking{
        modes=kinds.associateWith(prefs::railMode);tvView=prefs.tvView();prefs.setTvView(TvView.CHANNELS)
        val store=Store(context);before=store.sources();store.saveSources(listOf(source))
        val dao=CatalogDb.open(context).catalog();val crypto=store.catalogCrypto()
        dao.insert(kinds.flatMap{k->(0..2).map{crypto.row(media(k,it),generation)}})
        for(kind in kinds)dao.activate(ActiveCatalog(source.id,kind.name,generation))
        dao.migrated(MigratedSource(source.id))
    }
    @After fun restore()=runBlocking{
        val dao=CatalogDb.open(context).catalog();dao.deleteCatalog(source.id);dao.deleteActive(source.id)
        for(kind in kinds)prefs.startOver(kind)
        modes.forEach{(kind,mode)->prefs.setRailMode(kind,mode)};prefs.setTvView(tvView)
        Store(context).saveSources(before)
    }
    private fun shown(m:SemanticsMatcher)=compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    private fun until(what:String,condition:()->Boolean){try{compose.waitUntil(60_000){condition()}}catch(e:ComposeTimeoutException){throw AssertionError("Not reached: $what")}}
    private fun app(block:(ActivityScenario<MainActivity>)->Unit){
        try{ActivityScenario.launch(MainActivity::class.java).use{scenario->
            until("the app"){shown(hasText("Films"))}
            lateinit var vm:MainModel;scenario.onActivity{vm=ViewModelProvider(it)[MainModel::class.java]}
            until("the source"){vm.initialized && vm.sources.size==1 && !vm.busy}
            block(scenario)
        }}finally{compose.mainClock.advanceTimeBy(1_000)}
    }
    private fun tab(name:String){compose.onAllNodes(hasText(name) and hasClickAction()).onLast().performClick();compose.waitForIdle()}
    private val field=hasSetTextAction()
    private fun view(mode:CatalogRailMode)=hasContentDescription("Weergavemodus: "+mode.label)
    private fun choose(mode:CatalogRailMode){
        compose.onNode(hasContentDescription("Weergavemodus: ",substring=true)).performClick()
        compose.onNode(hasText(mode.label) and hasClickAction()).performClick();until(mode.label){shown(view(mode))}
    }
    private fun type(words:String){compose.onNode(field).performClick();compose.onNode(field).performTextReplacement(words)}
    private fun filters()=compose.onNode(hasContentDescription("Zoekfilters",substring=true)).performClick()
    private fun back(scenario:ActivityScenario<MainActivity>){scenario.onActivity{it.onBackPressedDispatcher.onBackPressed()};compose.waitForIdle()}
    /** The first press may be for the keyboard. */
    private fun leaveSearch(scenario:ActivityScenario<MainActivity>,words:String){back(scenario);if(shown(field and hasText(words))){compose.waitForIdle();until("the keyboard is gone"){var open=true;scenario.onActivity{open=isKeyboardOpen(it.window.decorView)};!open};back(scenario)}}

    @Test fun aTabComesBackAsItWasLeftAndStartsOverAtTheSecondTap()=app{_->
        tab("Films");until("the rows"){shown(view(CatalogRailMode.CHANNEL))}
        choose(CatalogRailMode.FLAT);type("Harbor");until("the hit"){!shown(hasText("Paper Moons")) && shown(hasText("Harbor Lights"))}
        tab("Series");until("series have a view of their own"){shown(view(CatalogRailMode.CHANNEL))}
        choose(CatalogRailMode.GENRE)
        tab("Films");until("films as they were left"){shown(view(CatalogRailMode.FLAT)) && shown(field and hasText("Harbor"))}
        tab("Bibliotheek");tab("Series");until("series as they were left"){shown(view(CatalogRailMode.GENRE))}
        tab("Series");until("series start over"){shown(view(CatalogRailMode.CHANNEL))}
        tab("Films");until("another tab keeps its own"){shown(view(CatalogRailMode.FLAT))}
        tab("Films");until("films start over"){shown(view(CatalogRailMode.CHANNEL)) && !shown(field and hasText("Harbor"))}
    }
    @Test fun aNewStartOfTheAppBeginsWithTheRows(){
        prefs.setRailMode(MediaKind.MOVIE,CatalogRailMode.FLAT)
        app{_->tab("Films");until("the rows"){shown(view(CatalogRailMode.CHANNEL))}}
    }
    @Test fun aViewForTheHitsGoesAwayWithTheSearch()=app{scenario->
        tab("Films");until("the rows"){shown(view(CatalogRailMode.CHANNEL))}
        choose(CatalogRailMode.GENRE)
        type("Harbor");until("the words have the room"){!shown(view(CatalogRailMode.GENRE))}
        filters();until("the view can be chosen"){shown(view(CatalogRailMode.GENRE))}
        choose(CatalogRailMode.FLAT);until("the hit"){shown(hasText("Harbor Lights")) && !shown(hasText("Paper Moons"))}
        assertEquals("The tab keeps its own view",CatalogRailMode.GENRE,prefs.railMode(MediaKind.MOVIE))
        leaveSearch(scenario,"Harbor")
        until("the view from before the search"){shown(view(CatalogRailMode.GENRE)) && !shown(field and hasText("Harbor"))}
        until("the filters are closed again"){shown(hasContentDescription("Zoekfilters uitklappen"))}
    }
    @Test fun theGuideForTheHitsGoesAwayWithTheSearch()=app{scenario->
        tab("TV");until("the channels"){shown(hasContentDescription(TvView.CHANNELS.label) and isSelected())}
        type("Harbor");until("the words have the room"){!shown(hasContentDescription(TvView.GUIDE.label))}
        filters();until("the view can be chosen"){shown(hasContentDescription(TvView.GUIDE.label))}
        compose.onNode(hasContentDescription(TvView.GUIDE.label)).performClick()
        until("the guide"){shown(hasContentDescription(TvView.GUIDE.label) and isSelected())}
        leaveSearch(scenario,"Harbor")
        until("the channels again"){shown(hasContentDescription(TvView.CHANNELS.label) and isSelected())}
        assertEquals(TvView.CHANNELS,prefs.tvView())
    }
    /** Words in the field suggest films and series over the page; the search key shows them all, and back goes the same way. */
    @Test fun oneSearchForFilmsAndSeries()=app{scenario->
        fun group(kind:SearchKind)=hasTestTag("search-group:"+kind)
        tab("Films");until("the rows"){shown(view(CatalogRailMode.CHANNEL))}
        type("Harbor");until("the suggestions"){shown(hasTestTag("search-suggestions")) && shown(group(SearchKind.MOVIE) and isEnabled())}
        assertEquals("The page below is out of reach",0,compose.onAllNodes(hasText("Paper Moons")).fetchSemanticsNodes().size)
        compose.onNode(field).performImeAction();until("everything"){shown(hasTestTag("search-results")) && shown(group(SearchKind.MOVIE) and isEnabled())}
        compose.onNode(group(SearchKind.MOVIE)).performClick();until("the whole list"){!shown(hasTestTag("search-over")) && shown(hasText("Harbor Lights"))}
        leaveSearch(scenario,"nothing");until("the results again"){shown(hasTestTag("search-results")) && shown(field and hasText("Harbor"))}
        compose.onNode(hasTestTag("search-results")).performScrollToIndex(2);until("the series below"){shown(group(SearchKind.SERIES) and isEnabled())};compose.onNode(group(SearchKind.SERIES)).performClick();until("the series, in a list of their own"){shown(hasTestTag("title-search"))}
        back(scenario);until("still the results"){!shown(hasTestTag("title-search")) && shown(hasTestTag("search-results"))}
        back(scenario);until("the page as it was"){!shown(hasTestTag("search-over")) && !shown(field and hasText("Harbor")) && shown(view(CatalogRailMode.CHANNEL))}
    }
}
