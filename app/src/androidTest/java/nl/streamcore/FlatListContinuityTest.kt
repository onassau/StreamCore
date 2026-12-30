package nl.streamcore

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The flat list of Films and Series: what was just matched slides together before the whole list is read again. */
@RunWith(AndroidJUnit4::class)
class FlatListContinuityTest{
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    // Everything on the main thread and in real time, as in the app; see CatalogViewsContinuityTest.
    private val main=CoroutineScope(AndroidUiDispatcher.Main)
    private val source="flat"
    private val session="first"
    private lateinit var engine:CatalogEngine
    private fun media(id:String,title:String)=Media(id,source,title,MediaKind.MOVIE,url="https://stream.invalid/$id",group="Studio")
    private val titles=listOf(media("a","Harbor One"),media("b","Harbor Two"),media("c","Other Name"))
    @Before fun fill()=runBlocking{
        engine=CatalogEngine(ApplicationProvider.getApplicationContext<Application>())
        engine.dao.insert(titles.map{engine.crypto.row(it,"gen")})
        engine.dao.activate(ActiveCatalog(source,"MOVIE","gen"))
    }
    @After fun empty()=runBlocking{
        ui.runOnUiThread{main.cancel()}
        engine.db.identityIndex().run{clearPublications();deleteSourceMembers(source)}
        engine.dao.deleteActive(source);engine.dao.purgeAbandoned(source)
    }
    private fun bundle(media:Media)=runBlocking{
        val dao=engine.db.identityIndex();val title=media.identity().key
        dao.putMembers(listOf(LogicalMember(source,media.id,"MOVIE",title,"canonical:harbor","CONFIRMED","seen")))
        dao.publish(LogicalPublication("MOVIE",title,"seen",session,dao.activeStamp(),"scope",android.os.SystemClock.elapsedRealtimeNanos()))
    }
    private fun count(title:String)=ui.onAllNodesWithText(title,substring=true).fetchSemanticsNodes().size
    private fun until(met:()->Boolean)=ui.waitUntil(20_000){Thread.sleep(10);ui.waitForIdle();met()}
    @Test fun aNewBundleJoinsBeforeTheListIsReadAgain(){
        // The complete read is slow on a large catalog, so here it never answers at all.
        val slow=java.lang.reflect.Proxy.newProxyInstance(CatalogDao::class.java.classLoader,arrayOf(CatalogDao::class.java)){_,method,args->
            if(method.name=="seamlessMembers")flow<List<SeamlessMember>>{awaitCancellation()} else method.invoke(engine.dao,*(args ?: emptyArray()))} as CatalogDao
        val scope=CatalogBrowseScope(listOf(source),MediaKind.MOVIE,BrowseChoice(),"",null,Long.MAX_VALUE,null)
        val pages=flowOf(PagingData.from(titles))
        val built=mutableSetOf<String>()
        ui.runOnUiThread{
            val recomposer=Recomposer(main.coroutineContext)
            main.launch{recomposer.runRecomposeAndApplyChanges()}
            ui.activity.setContent(recomposer){StreamTheme{
                val grid=rememberLazyGridState()
                val cards=rememberSeamlessProjection(pages.collectAsLazyPagingItems(),slow,scope,session,"scope",rememberLazyListState(),grid,CatalogLayout.GRID,
                    changes=engine.db.changes,identity=engine.db.identityIndex())
                LazyVerticalGrid(GridCells.Fixed(3),Modifier.fillMaxSize(),grid){items(cards,key={it.media.catalogKey()}){card->
                    remember{built.add(card.media.id)}
                    // One line, so every card is equally high: the one closest to the middle of the screen would stay otherwise.
                    Text(card.media.title+" "+card.media.variantCount,maxLines=1)
                }}
            }}
        }
        until{count("Harbor One 1")==1 && count("Harbor Two 1")==1}
        val before=built.toSet();built.clear()
        bundle(titles[0]);bundle(titles[1])
        until{count("Harbor")==1 && count("Harbor One 2")==1}
        assertEquals(1,count("Other Name 1"))
        assertEquals("The cards that stay are the same cards",setOf("a","b","c") to emptySet<String>(),before to built.toSet())
    }
}
