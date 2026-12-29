package nl.streamcore

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProcessGroupUiTest{
    @get:Rule val compose=createComposeRule()
    private val context get()=ApplicationProvider.getApplicationContext<android.content.Context>()
    private var before=emptySet<Int>()
    @Before fun remember(){PriorityExecution.load(context);before=PriorityExecution.paused.value;(0..4).forEach{PriorityExecution.set(context,it,it>=3)}}
    @After fun restore(){(0..4).forEach{PriorityExecution.set(context,it,it in before)}}

    @Test fun oneSwitchPausesAWholeGroupAndSaysWhatThatMeans(){
        compose.setContent{StreamTheme{Column(Modifier.verticalScroll(rememberScrollState())){ProcessGroupSettings()}}}
        val warning=tr("Details en posters blijven leeg zolang dit uit staat.")
        compose.onNodeWithText(warning).assertDoesNotExist()
        compose.onNode(isToggleable() and hasContentDescription(tr("Nu nodig"))).assertIsOn().performClick()
        compose.onNodeWithText(warning).assertExists()
        assertEquals(setOf(0,1,3,4),PriorityExecution.paused.value)
        compose.onNode(isToggleable() and hasContentDescription(tr("Nu nodig"))).performClick()
        compose.onNode(isToggleable() and hasContentDescription(tr("Op de achtergrond"))).assertIsOff().performClick()
        assertEquals(emptySet<Int>(),PriorityExecution.paused.value)
        // The choice is still there after a restart.
        PriorityExecution.load(context);assertEquals(emptySet<Int>(),PriorityExecution.paused.value)
    }
    @Test fun theTasksUnfoldInPlainWords(){
        compose.setContent{StreamTheme{Column(Modifier.verticalScroll(rememberScrollState())){ProcessGroupSettings()}}}
        compose.onNodeWithText(tr("Rest van je catalogus")).assertDoesNotExist()
        compose.onNodeWithText(tr("Op de achtergrond")).performClick()
        compose.onNodeWithText(tr("Rest van je catalogus")).assertExists()
        compose.onAllNodesWithText("P4",substring=true).assertCountEquals(0)
    }
}
