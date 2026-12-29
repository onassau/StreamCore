package nl.streamcore

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.activity.ComponentActivity
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SearchBackUiTest{
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    private fun back(){compose.runOnUiThread{compose.activity.onBackPressedDispatcher.onBackPressed()};compose.waitForIdle()}

    @Test fun backAfterScrollingEmptiesTheSearchAndStartsAtTheTop(){
        var left=0
        compose.setContent{
            StreamTheme{
                var query by remember{mutableStateOf("Harry")}
                var top by remember{mutableIntStateOf(0)}
                BackHandler{left++}
                // The field scrolls along, as in Discover: back must work when it is out of sight.
                val back=rememberSearchBack(query){query="";top++}
                LazyColumn(Modifier.height(400.dp).testTag("list"),state=rememberListFrom(top)){
                    item{OutlinedTextField(query,{query=it},Modifier.testTag("field").then(back))}
                    items(80,key={it}){Text("Film $it",Modifier.height(48.dp))}
                }
            }
        }
        compose.onNodeWithTag("list").performScrollToIndex(60)
        compose.onNodeWithTag("field").assertDoesNotExist()
        back()
        compose.onNodeWithTag("field").assertIsDisplayed()
        compose.onNodeWithText("Harry").assertDoesNotExist()
        compose.onNodeWithText("Film 0").assertIsDisplayed()
        assertEquals("The first press belongs to the search",0,left)
        back()
        assertEquals("Without a search back does what it did before",1,left)
    }
    /** With an open keyboard the system offers the press to the field before it closes the keyboard. */
    @Test fun oneBackWhileTypingIsEnough(){
        var left=0
        compose.setContent{
            var query by remember{mutableStateOf("Harry")}
            BackHandler{left++}
            OutlinedTextField(query,{query=it},Modifier.testTag("field").then(rememberSearchBack(query){query=""}))
        }
        compose.onNodeWithTag("field").requestFocus()
        fun press()=compose.runOnUiThread{listOf(KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP).map{compose.activity.window.decorView.dispatchKeyEventPreIme(KeyEvent(it,KeyEvent.KEYCODE_BACK))}.all{it}}
        assertTrue(press());compose.waitForIdle()
        compose.onNodeWithText("Harry").assertDoesNotExist()
        assertEquals(0,left)
        compose.onNodeWithTag("field").requestFocus()
        assertFalse("An empty field leaves the press to the keyboard",press())
    }
    @Test fun aSearchThatIsNotInViewLeavesBackAlone(){
        var left=0;var cleared=0
        compose.setContent{BackHandler{left++};rememberSearchBack("Harry",enabled=false){cleared++}}
        back()
        assertEquals(1,left);assertEquals(0,cleared)
    }
    @Test fun aTabStartsWithoutFiltersButKeepsSwitchedOffCountries(){
        val prefs=BrowsePreferences(ApplicationProvider.getApplicationContext(),ProfileContext("start-over-test"))
        val excluded=setOf("DE")
        prefs.write(MediaKind.MOVIE,"",BrowseChoice(sort=BrowseSort.TITLE_ASC,excludedRegions=excluded))
        prefs.write(MediaKind.MOVIE,"s",BrowseChoice(group="Actie",favorites=true,yearFrom=2001,layout=CatalogLayout.GRID,density=CardDensity.COMPACT))
        prefs.write(MediaKind.SERIES,"",BrowseChoice(favorites=true))
        prefs.setSource(MediaKind.MOVIE,"s");prefs.setRailMode(MediaKind.MOVIE,CatalogRailMode.FLAT)
        prefs.startOver(MediaKind.MOVIE)
        assertEquals("",prefs.source(MediaKind.MOVIE))
        assertEquals(CatalogRailMode.CHANNEL,prefs.railMode(MediaKind.MOVIE))
        assertEquals(BrowseChoice(excludedRegions=excluded),prefs.read(MediaKind.MOVIE,""))
        assertEquals(BrowseChoice(layout=CatalogLayout.GRID,density=CardDensity.COMPACT),prefs.read(MediaKind.MOVIE,"s"))
        assertTrue("Another tab keeps its own choices",prefs.read(MediaKind.SERIES,"").favorites)
    }
    @Test fun theFeaturedTitleHasAPlaceWhileItLoads(){
        compose.mainClock.autoAdvance=false
        var billboard by mutableStateOf(true)
        compose.setContent{StreamTheme{RailSkeleton(MediaKind.MOVIE,billboard)}}
        compose.onNodeWithContentDescription("Uitgelichte film laden…").assertIsDisplayed()
        compose.runOnIdle{billboard=false};compose.waitForIdle();compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag("billboard-placeholder").assertDoesNotExist()
    }
    @Test fun wordsGetTheRoomOfTheViewButtons(){
        compose.setContent{
            StreamTheme{
                var query by remember{mutableStateOf("")}
                Box(Modifier.width(360.dp)){CatalogSearchPanel(query,{query=it},"Zoeken",emptyList(),"",{},fieldModifier=Modifier.testTag("field"),endAction={Text("Weergave",Modifier.width(96.dp))})}
            }
        }
        fun width()=compose.onNodeWithTag("field").fetchSemanticsNode().size.width
        val before=width()
        compose.onNodeWithTag("field").performTextInput("Koraal")
        compose.onNodeWithText("Weergave").assertDoesNotExist();compose.onNodeWithContentDescription("Zoekfilters uitklappen").assertIsDisplayed()
        assertTrue("The field grows",width()>before)
        compose.onNodeWithTag("field").performTextClearance()
        compose.onNodeWithText("Weergave").assertIsDisplayed();assertEquals(before,width())
    }
}
