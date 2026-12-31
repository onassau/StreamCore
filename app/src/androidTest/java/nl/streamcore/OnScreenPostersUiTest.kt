package nl.streamcore

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Every poster reports itself, whatever list it is in. */
@RunWith(AndroidJUnit4::class)
class OnScreenPostersUiTest{
    @get:Rule val ui=createComposeRule()
    private fun media(id:String,kind:MediaKind=MediaKind.MOVIE)=Media(id,"s",id,kind,url="https://stream.invalid/$id",group="Films")
    @Test fun onlyPostersOnScreenAreReported(){
        val shelf=PosterShelf();var films by mutableStateOf((0..29).map{media("f$it")})
        ui.setContent{CompositionLocalProvider(LocalPosterShelf provides shelf){
            LazyColumn(Modifier.height(300.dp).fillMaxWidth().testTag("list")){items(films.size){Box(Modifier.height(100.dp).fillMaxWidth().onPosterShelf(films[it]))}}
        }}
        ui.runOnIdle{assertEquals(listOf("f0","f1","f2"),shelf.visible().map{it.id})}
        ui.onNodeWithTag("list").performScrollToIndex(10)
        ui.runOnIdle{assertEquals(listOf("f10","f11","f12"),shelf.visible().map{it.id})}
        ui.runOnIdle{films=films.map{if(it.id=="f11")media("other") else it}}
        ui.runOnIdle{assertEquals("Another title in the same place",listOf("f10","other","f12"),shelf.visible().map{it.id})}
    }
    @Test fun aGridTellsWhatComesAfterTheScreen(){
        val shelf=PosterShelf();var shown by mutableStateOf(true);val films=(0..99).map{media("f$it")}
        ui.setContent{CompositionLocalProvider(LocalPosterShelf provides shelf){if(shown){
            val grid=rememberLazyGridState()
            LookAhead(grid,films,1){it.takeIf{m->m.id!="f7"}}
            LazyVerticalGrid(GridCells.Fixed(2),Modifier.height(300.dp).fillMaxWidth().testTag("grid"),grid){
                item(span={GridItemSpan(maxLineSpan)}){Box(Modifier.height(100.dp))}
                items(films.size){Box(Modifier.height(100.dp).onPosterShelf(films[it]))}
            }
        }}}
        // How far depends on the charger and the network of the device that runs this.
        val far=lookAheadTitles(ApplicationProvider.getApplicationContext<android.content.Context>())
        ui.waitUntil(5_000){shelf.ahead.isNotEmpty()}
        assertEquals((0..3).map{"f$it"},shelf.visible().map{it.id})
        assertEquals("Without the one that is gone from the catalog",(4..99).take(far).filter{it!=7}.map{"f$it"},shelf.ahead.map{it.id})
        ui.onNodeWithTag("grid").performScrollToIndex(21)
        ui.waitUntil(5_000){shelf.ahead.firstOrNull()?.id=="f26"}
        ui.runOnIdle{shown=false}
        ui.runOnIdle{assertTrue("The page is gone",shelf.ahead.isEmpty())}
    }
    @Test fun channelsAndRemovedPostersDoNotCount(){
        val shelf=PosterShelf();var shown by mutableStateOf(true)
        ui.setContent{CompositionLocalProvider(LocalPosterShelf provides shelf){Column{
            Box(Modifier.size(50.dp).onPosterShelf(media("tv",MediaKind.TV)))
            if(shown)Box(Modifier.size(50.dp).onPosterShelf(media("film")))
            Box(Modifier.size(50.dp).onPosterShelf(media("series",MediaKind.SERIES)))
        }}}
        ui.runOnIdle{assertEquals(listOf("film","series"),shelf.visible().map{it.id});shown=false}
        ui.runOnIdle{assertEquals(listOf("series"),shelf.visible().map{it.id})}
    }
}
