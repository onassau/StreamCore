package nl.streamcore

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import nl.streamcore.ipc.ExternalListItem
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Loading, known and unknown take the same space and say which of the three it is. */
class UpcomingTitleUiTest{
    @get:Rule val compose=createComposeRule()
    private val item=ExternalListItem("LIST","53","MOVIE","Het rooster 5",year=2027,released="2027-05-07",genres=listOf("Actie"))

    /** With a held clock and nothing animating, a change only reaches the screen once the main thread has seen it. */
    private fun change(block:()->Unit){compose.runOnIdle(block);compose.waitForIdle();compose.mainClock.advanceTimeBy(200)}

    @Test fun factsKeepTheirPlace(){
        compose.mainClock.autoAdvance=false
        var details by mutableStateOf(UpcomingDetails());var retries=0
        compose.setContent{StreamTheme{Column(Modifier.width(360.dp)){UpcomingFacts(item,details){retries++}}}}
        compose.mainClock.advanceTimeBy(200)
        fun height()=compose.onNodeWithTag("upcoming-facts").fetchSemanticsNode().size.height
        val loading=height()
        compose.onNodeWithText("7 mei 2027").assertExists();compose.onAllNodesWithText("Nog niet bekend").assertCountEquals(0)
        change{details=UpcomingDetails(MetadataRecord("LIST","53","Het rooster 5","MOVIE",2027,"",null,null,extended=MetadataExtended(crew=listOf(MetadataCredit("Fenna Vos","Director")))),false)}
        compose.onNodeWithText("Fenna Vos").assertExists();compose.onAllNodesWithText("Nog niet bekend").assertCountEquals(4);assertEquals(loading,height())
        change{details=UpcomingDetails(null,false,"Reden")}
        compose.onAllNodesWithText("Niet beschikbaar").assertCountEquals(5);compose.onNodeWithText("Opnieuw proberen").performClick();assertEquals(1,retries)
    }
    @Test fun trailerPlaceIsTheSameWithAndWithoutTrailer(){
        compose.mainClock.autoAdvance=false
        var play by mutableStateOf<(()->Unit)?>(null);var played=0
        compose.setContent{StreamTheme{Column(Modifier.width(320.dp)){TrailerStage(null,"Titel","Uitleg",play==null,play)}}}
        compose.mainClock.advanceTimeBy(200)
        val stage=compose.onNodeWithTag("trailer-stage");val before=stage.fetchSemanticsNode().size;stage.assertHasNoClickAction()
        change{play={played++}}
        stage.performClick();assertEquals(1,played);assertEquals(before,stage.fetchSemanticsNode().size)
    }
}
