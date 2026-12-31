package nl.streamcore

import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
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
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeFalse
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
                SearchBack(query){query="";top++}
                LazyColumn(Modifier.height(400.dp).testTag("list"),state=rememberListFrom(top)){
                    item{OutlinedTextField(query,{query=it},Modifier.testTag("field"))}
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
    /** A page that starts over while its list is away, as the rows do behind the flat list, does not get its old place back. */
    @Test fun aNewStartWhileTheListIsAwayBeginsAtTheTop(){
        var top by mutableIntStateOf(0);var shown by mutableStateOf(true)
        compose.setContent{
            val holder=androidx.compose.runtime.saveable.rememberSaveableStateHolder()
            if(shown)holder.SaveableStateProvider("rows"){LazyColumn(Modifier.height(400.dp).testTag("list"),state=rememberListFrom(top)){items(80,key={it}){Text("Film $it",Modifier.height(48.dp))}}}
        }
        compose.onNodeWithTag("list").performScrollToIndex(60)
        compose.runOnIdle{shown=false};compose.waitForIdle();compose.runOnIdle{shown=true};compose.waitForIdle()
        compose.onNodeWithText("Film 60").assertIsDisplayed()
        compose.runOnIdle{shown=false};compose.waitForIdle();compose.runOnIdle{top++;shown=true};compose.waitForIdle()
        compose.onNodeWithText("Film 0").assertIsDisplayed()
    }
    /** Some phones offer back to the page although the keyboard is open: then the words stay, too. */
    @Test fun backWithAnOpenKeyboardKeepsTheWords(){
        var left=0;var open=true
        compose.setContent{
            var query by remember{mutableStateOf("Harry")}
            BackHandler{left++}
            SearchBack(query,keyboardOpen={open}){query=""}
            OutlinedTextField(query,{query=it})
        }
        back()
        compose.onNodeWithText("Harry").assertIsDisplayed()
        open=false
        back()
        compose.onNodeWithText("Harry").assertDoesNotExist()
        assertEquals("Both presses belong to the search",0,left)
        back()
        assertEquals(1,left)
    }
    /** The same with the keyboard of the device and the key itself, on the path that a person uses. */
    @Test fun theKeyClosesTheKeyboardBeforeItClearsTheSearch(){
        assumeFalse("Robolectric has no keyboard",Build.FINGERPRINT=="robolectric")
        val test=InstrumentationRegistry.getInstrumentation()
        test.uiAutomation.executeShellCommand("settings put secure show_ime_with_hard_keyboard 1").use{ParcelFileDescriptor.AutoCloseInputStream(it).readBytes()}
        var left=0
        compose.setContent{
            var query by remember{mutableStateOf("Harry")}
            BackHandler{left++}
            SearchBack(query){query=""}
            OutlinedTextField(query,{query=it},Modifier.testTag("field"))
        }
        val root=compose.activity.window.decorView
        fun open()=compose.runOnUiThread{isKeyboardOpen(root)}
        // A tap is lost while the window has no focus or the input method is not bound yet, as on a busy emulator.
        compose.waitUntil("The window has focus",15_000){compose.runOnUiThread{root.hasWindowFocus()}}
        var tapped=0L
        compose.waitUntil("The keyboard opens",60_000){
            open() || run{
                if(SystemClock.uptimeMillis()-tapped>3_000){compose.onNodeWithTag("field").performClick();tapped=SystemClock.uptimeMillis()}
                false
            }
        }
        test.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitUntil("The keyboard closes",15_000){!open()}
        compose.onNodeWithText("Harry").assertIsDisplayed()
        test.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitUntil("The search empties",15_000){compose.onAllNodesWithText("Harry").fetchSemanticsNodes().isEmpty()}
        assertEquals(0,left)
    }
    @Test fun aSearchThatIsNotInViewLeavesBackAlone(){
        var left=0;var cleared=0
        compose.setContent{BackHandler{left++};SearchBack("Harry",enabled=false){cleared++}}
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
        compose.onNodeWithContentDescription("Zoekfilters uitklappen").performClick()
        compose.onNodeWithText("Weergave").assertIsDisplayed();assertEquals("A tap on the filters ends the typing",before,width())
        compose.onNodeWithTag("field").assertTextContains("Koraal").performClick()
        compose.onNodeWithText("Weergave").assertDoesNotExist()
        compose.onNodeWithTag("field").performImeAction()
        compose.onNodeWithText("Weergave").assertIsDisplayed()
        compose.onNodeWithTag("field").performTextClearance()
        compose.onNodeWithText("Weergave").assertIsDisplayed();assertEquals(before,width())
        compose.onNodeWithContentDescription("Zoekfilters uitklappen").assertIsDisplayed()
    }
}
