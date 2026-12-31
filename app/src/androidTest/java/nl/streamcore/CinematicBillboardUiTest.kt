package nl.streamcore

import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CinematicBillboardUiTest{
    @get:Rule val compose=createComposeRule()
    @Test fun actionsBelongToTheTitleInView(){
        val heroes=listOf("Eerste","Tweede").mapIndexed{i,t->HeroTitle(Media("$i","s","$t (2025)",MediaKind.MOVIE),null,null)}
        val events=mutableListOf<String>()
        compose.setContent{
            StreamTheme{
                val pager=rememberPagerState{heroes.size}
                Billboard(heroes,pager,running=false,play={events+="play:"+it.id},details={events+="details:"+it.id})
            }
        }
        compose.onNodeWithText("Afspelen").performClick()
        compose.onNodeWithText("Meer info").performClick()
        compose.onRoot().performTouchInput{swipeLeft()}
        compose.waitForIdle()
        compose.onNodeWithText("Tweede").assertIsDisplayed()
        compose.onNodeWithText("Meer info").performClick()
        compose.runOnIdle{assertEquals(listOf("play:0","details:0","details:1"),events)}
        // The title itself does the same.
        compose.onNodeWithText("Tweede").performClick()
        compose.runOnIdle{assertEquals("details:1",events.last());assertEquals(4,events.size)}
    }
    private fun hero(id:String,kept:Boolean=false)=HeroTitle(Media(id,"s","Film $id (2025)",MediaKind.MOVIE),null,null,kept)
    private lateinit var pager:PagerState
    private var heroes by mutableStateOf(emptyList<HeroTitle>())
    private val events=mutableListOf<String>()
    private fun show(vararg titles:HeroTitle,motion:Boolean=true){
        heroes=titles.toList()
        compose.mainClock.autoAdvance=false
        compose.setContent{StreamTheme{
            pager=rememberPagerState{heroes.size}
            Billboard(heroes,pager,running=true,play={events+="play:"+it.id},details={events+="details:"+it.id},Modifier.testTag("featured"),motion=motion)
        }}
        pass(100)
    }
    private fun pass(millis:Long){compose.runOnIdle{};compose.waitForIdle();compose.mainClock.advanceTimeBy(millis);compose.waitForIdle()}
    private fun inView()=compose.runOnIdle{heroes[pager.currentPage].media.id}

    @Test fun theTitleInViewStaysWhenNewOnesArriveAndThenTheyFollow(){
        show(hero("kept",true))
        pass(20_000)
        assertEquals("One title has nowhere to go","kept",inView())
        compose.runOnIdle{heroes=listOf(hero("1"),hero("2"),hero("kept",true))}
        pass(500)
        assertEquals("kept",inView())
        compose.onNodeWithText("Film kept").assertIsDisplayed()
        compose.onNodeWithContentDescription("Uitgelicht 3 van 3").assertExists()
        pass(5_000);assertEquals("It gets its whole turn","kept",inView())
        pass(3_500);assertEquals("1",inView())
        compose.onNodeWithText("Film 1").assertIsDisplayed()
        pass(8_000);assertEquals("2",inView())
        pass(8_000);assertEquals("kept",inView())
        pass(8_500);assertEquals("It goes round and does not stop","1",inView())
    }
    @Test fun holdingPausesAndLettingGoPressesNothing(){
        show(hero("1"),hero("2"))
        pass(4_000)
        compose.onNodeWithText("Meer info").performTouchInput{down(center)}
        pass(20_000)
        assertEquals("1",inView())
        compose.onNodeWithText("Meer info").performTouchInput{up()}
        pass(1_000)
        assertEquals("The rest of its turn is still there","1",inView())
        compose.runOnIdle{assertEquals(emptyList<String>(),events)}
        pass(4_000)
        assertEquals("2",inView())
        compose.onNodeWithText("Meer info").performClick()
        compose.runOnIdle{assertEquals(listOf("details:2"),events)}
    }
    @Test fun withoutAnimationsNothingMovesByItself(){
        show(hero("1"),hero("2"),motion=false)
        pass(30_000)
        assertEquals("1",inView())
    }
}
