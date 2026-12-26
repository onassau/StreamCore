package nl.streamcore

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CatalogSettingsUiTest {
    @get:Rule(order=0) val ready=ReadyApp()
    @get:Rule(order=1) val compose=createAndroidComposeRule<MainActivity>()

    @Test fun metadataConfigurationIsAccessibleWithoutOpeningMedia(){
        openPage("Metadata, trailers en processen","Metadata ophalen")
        compose.onNodeWithText("Metadata automatisch ophalen bij zichtbare kaarten").assertExists()
        compose.onNodeWithText("Add-on instellen").performScrollTo().performClick()
        compose.onNodeWithText("Metadata-app koppelen").assertExists()
        compose.onNodeWithText("Status: ",substring=true).assertExists()
    }

    @Test fun pagesReturnToTheirGroupAndCloseLeavesSettings(){
        openPage("Synchronisatie","Synchronisatie tussen apparaten")
        compose.onNodeWithText("Zoek add-ons").assertExists()
        compose.onNodeWithContentDescription("Terug").performClick()
        compose.onNodeWithText("Zoek add-ons").assertDoesNotExist()
        compose.onNodeWithText("Synchronisatie tussen apparaten").assertExists()
        compose.onNodeWithContentDescription("Instellingen importeren of exporteren").assertExists()
        compose.onNodeWithContentDescription("Sluiten").performClick()
        compose.onNodeWithContentDescription("Instellingen").assertExists()
    }

    private fun openPage(group:String,page:String){
        compose.onNodeWithContentDescription("Instellingen").performClick()
        compose.onNodeWithText(group).performScrollTo().performClick()
        compose.onNodeWithText(page).performScrollTo().performClick()
    }

    @Test fun matchingHasOneSwitchAndDoesNotChangePresentation() {
        openPage("Uiterlijk","Films en series bundelen")
        val presentation=compose.onNodeWithContentDescription("Slim films en series bundelen").fetchSemanticsNode().config[SemanticsProperties.ToggleableState]
        compose.onNodeWithContentDescription("Terug").performClick()
        compose.onNodeWithText("Catalogus en herkenning").performScrollTo().performClick()
        compose.onNodeWithText("Titels en posters herkennen").performScrollTo().performClick()

        compose.onAllNodesWithContentDescription("Lokale streammatching (PMII)").assertCountEquals(1)
        compose.onNodeWithContentDescription("Lokale media-identiteitsindex (PMII)").assertDoesNotExist()
        compose.onNodeWithText("PMII-opslagbudget (zachte grens)").assertDoesNotExist()

        val matching=compose.onNodeWithContentDescription("Lokale streammatching (PMII)")
        val previous=matching.fetchSemanticsNode().config[SemanticsProperties.ToggleableState]
        try {
            matching.performScrollTo().performClick()
            if(previous==ToggleableState.On)matching.assertIsOff() else matching.assertIsOn()
        } finally {
            if(matching.fetchSemanticsNode().config[SemanticsProperties.ToggleableState]!=previous)
                matching.performScrollTo().performClick()
        }
        compose.onNodeWithText("Instellingen en statistieken openen ▼").performScrollTo().performClick()
        compose.onNodeWithText("PMII-opslagbudget (zachte grens)").assertExists()
        compose.onNodeWithContentDescription("Terug").performClick()
        val bundling=compose.onNodeWithText("Films en series bundelen").performScrollTo().performClick()
            .let{compose.onNodeWithContentDescription("Slim films en series bundelen")}
        if(presentation==ToggleableState.On)bundling.assertIsOn() else bundling.assertIsOff()
    }
}
