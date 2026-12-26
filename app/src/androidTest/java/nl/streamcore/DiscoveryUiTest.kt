package nl.streamcore

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Discovery without an add-on: reachable, explained and never a dead end. */
@RunWith(AndroidJUnit4::class)
class DiscoveryUiTest{
    @get:Rule(order=0) val ready=ReadyApp()
    @get:Rule(order=1) val compose=createAndroidComposeRule<MainActivity>()
    private fun await(text:String)=compose.waitUntil(10_000){compose.onAllNodesWithText(text,substring=true).fetchSemanticsNodes().isNotEmpty()}
    private fun home()=compose.waitUntil(10_000){compose.onAllNodesWithTag("discover-home").fetchSemanticsNodes().isNotEmpty()}
    @Test fun everyPageOpensAndReturnsWithoutAnExtension(){
        await("Films");compose.onAllNodesWithText("Films").onLast().performClick()
        compose.waitUntil(10_000){compose.onAllNodesWithContentDescription("Ontdekken").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithContentDescription("Ontdekken").performClick()
        await("Swipe en kies")
        compose.onNodeWithTag("discover-home").performScrollToNode(hasText("Filmreeksen"));compose.onNodeWithText("Filmreeksen").performClick()
        // Without an extension the page explains itself and the filters stay out of the way of going back.
        await("Nog geen collecties");compose.onNodeWithContentDescription("Terug").performClick();home()
        compose.onNodeWithTag("discover-home").performScrollToNode(hasText("Lijsten ontdekken"));compose.onNodeWithText("Lijsten ontdekken").performClick()
        await("nog niet gekoppeld");compose.onNodeWithText("Opnieuw proberen").assertExists()
        compose.onNodeWithContentDescription("Terug").performClick();home()
        compose.onNodeWithTag("discover-home").performScrollToNode(hasText("Eigen collectie maken"));compose.onNodeWithText("Eigen collectie maken").performClick()
        // A collection needs a name and at least one source.
        await("Bron toevoegen");compose.onNodeWithTag("collection-name").performTextInput("Test")
        compose.onNodeWithTag("save-collection").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithContentDescription("Terug").performClick();home()
        compose.onNodeWithTag("discover-home").performScrollToNode(hasTestTag("discover-swipe"));compose.onNodeWithTag("discover-swipe").performClick();await("Wie doen er mee?")
        compose.onNodeWithContentDescription("Sluiten").performClick()
        compose.onNodeWithContentDescription("Instellingen").assertExists()
    }
}
