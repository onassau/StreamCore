package nl.streamcore

import androidx.activity.ComponentActivity
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.StandardTestDispatcher
import nl.streamcore.ipc.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/** Titles of a person that are recognised one by one while somebody looks at the page. Invented titles, no network. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class GroupsThatMoveTest{
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>(StandardTestDispatcher())
    private val titles=(1..24).map{PersonTitle("$it","MOVIE","Film $it",null,2000,"2000-05-01",null,listOf("Rol"))}
    private fun shelf(available:Set<Int>)=PersonShelf.of(titles.mapIndexed{i,t->WorkEntry(t,"ref${i+1}",if(i+1 in available)Availability.AVAILABLE else Availability.POSSIBLE,957_139_200_000L,null)},PersonWork(titles),1_700_000_000_000L)
    private var shelf by mutableStateOf<PersonShelf?>(shelf((1..12).toSet()))
    private val grid=LazyGridState()
    private fun card(n:Int)=grid.layoutInfo.visibleItemsInfo.firstOrNull{it.key=="ref$n"}?.offset
    private fun drawn(n:Int)=ui.onNodeWithTag("work:Film $n").getUnclippedBoundsInRoot().let{it.left to it.top}
    private fun show(first:Int){
        ui.setContent{StreamTheme{WorkGrid(shelf,false,WorkKind.ALL,{},grid,Modifier.size(360.dp,640.dp),{Spacer(Modifier.height(120.dp))}){}}}
        ui.waitForIdle()
        // Head, the title of the first group, its films, the title of the second group.
        ui.runOnIdle{grid.requestScrollToItem(first)};ui.waitForIdle()
        ui.mainClock.autoAdvance=false
    }
    private fun advance(millis:Long){ui.mainClock.advanceTimeBy(millis);ui.runOnIdle{};ui.waitForIdle()}

    /** Every place where a card is drawn, frame by frame, while the groups change. */
    private fun steps(n:Int):List<Pair<Float,Float>>{
        val steps=mutableListOf(drawn(n))
        repeat(150){ui.mainClock.advanceTimeByFrame();ui.waitForIdle();steps+=drawn(n)}
        return steps.map{(x,y)->x.value to y.value}
    }
    private fun glides(steps:List<Pair<Float,Float>>){
        val largest=steps.zipWithNext{a,b->abs(b.first-a.first)+abs(b.second-a.second)}.max()
        assertNotEquals("It took another place",steps.first(),steps.last())
        assertTrue("Largest step $largest",largest<60f)
    }

    @Test fun thePageDoesNotFollowACardToAnotherGroup(){
        // The even ones are there, so the first one goes far up, before all of them.
        val even=(2..24 step 2).toSet()
        shelf=shelf(even)
        show(2+12+1)
        assertEquals("The card that goes is the first one on screen","ref1",grid.layoutInfo.visibleItemsInfo.first().key)
        val stays=card(3);assertNotNull(card(7))
        ui.runOnUiThread{shelf=shelf(even+1)}
        advance(100)
        ui.onNode(hasTestTag("work:Film 1") and hasText(Availability.AVAILABLE.label)).assertExists("The card says so at once")
        assertEquals("The groups follow later",stays,card(3))
        glides(steps(3))
        assertNull("The card is in the group above",card(1))
        assertEquals("The next one took its place","ref3",grid.layoutInfo.visibleItemsInfo.first().key)
        assertNotNull(card(7))
    }
    @Test fun cardsGlideToTheirNewPlace(){
        show(2+12)
        ui.runOnUiThread{shelf=shelf((1..13).toSet())}
        glides(steps(16))
    }
    @Test fun titlesThatFollowEachOtherMoveTogether(){
        show(2+12)
        val counts=mutableListOf<Int>();val places=mutableListOf<Int>()
        fun look(){
            grid.layoutInfo.visibleItemsInfo.firstOrNull{it.key=="title:POSSIBLE"}?.index?.let{if(places.lastOrNull()!=it)places+=it}
            listOf(12,11,10,9,8).filter{n->ui.onAllNodesWithText(WorkGroup.POSSIBLE.label+" · $n").fetchSemanticsNodes().isNotEmpty()}.forEach{if(counts.lastOrNull()!=it)counts+=it}
        }
        look()
        for(n in 13..16){
            ui.runOnUiThread{shelf=shelf((1..n).toSet())}
            repeat(18){ui.mainClock.advanceTimeByFrame();ui.waitForIdle();look()}
        }
        repeat(150){ui.mainClock.advanceTimeByFrame();ui.waitForIdle();look()}
        assertEquals("Four titles, one movement",listOf(14,18),places)
        assertEquals("The number keeps up with the totals at the top",listOf(12,11,10,9,8),counts)
        assertNull(card(16));assertNotNull(card(17));assertEquals("title:POSSIBLE",grid.layoutInfo.visibleItemsInfo.first().key)
    }
    private fun exists(text:String)=ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun tapGroup(group:WorkGroup){ui.onNodeWithTag("group:"+group.name).performClick();advance(700)}
    @Test fun aGroupOpensAndClosesByItself(){
        show(0)
        assertNotNull("Open by default",card(1))
        tapGroup(WorkGroup.HERE)
        assertNull("Its cards are gone",card(1))
        assertTrue("Its title and number stay",exists(WorkGroup.HERE.label+" · 12"))
        assertNotNull("The next group stays open and moves up",card(13))
        // What is recognised meanwhile counts, and stays closed.
        ui.runOnUiThread{shelf=shelf((1..13).toSet())};advance(100)
        assertTrue(exists(WorkGroup.HERE.label+" · 13"))
        repeat(25){advance(100)}
        assertNull(card(13));assertNotNull(card(14))
        tapGroup(WorkGroup.POSSIBLE)
        assertNull(card(14))
        tapGroup(WorkGroup.HERE)
        assertNotNull(card(1))
        ui.runOnIdle{grid.requestScrollToItem(grid.layoutInfo.totalItemsCount-1)};advance(100)
        assertNull("The other one is still closed",card(14))
        assertTrue(exists(WorkGroup.POSSIBLE.label+" · 11"))
    }
    @Test fun aClosedGroupStaysClosedAfterTheScreenIsBuiltAgain(){
        val restore=StateRestorationTester(ui)
        restore.setContent{StreamTheme{WorkGrid(shelf,false,WorkKind.ALL,{},grid,Modifier.size(360.dp,640.dp),{Spacer(Modifier.height(120.dp))}){}}}
        ui.onNodeWithTag("group:HERE").performClick();ui.waitForIdle()
        restore.emulateSavedInstanceStateRestore()
        ui.waitForIdle()
        assertNull(card(1));assertNotNull(card(13))
    }
}
