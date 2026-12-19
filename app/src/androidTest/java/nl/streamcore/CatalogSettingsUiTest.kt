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
    @get:Rule val compose=createAndroidComposeRule<MainActivity>()

    @Test fun metadataConfigurationIsAccessibleWithoutOpeningMedia(){
        compose.onNodeWithContentDescription("Instellingen").performClick()
        compose.onNodeWithText("Metadata-instellingen").performScrollTo().performClick()
        compose.onNodeWithText("Metadata-app koppelen").assertExists()
        compose.onNodeWithText("Status: ",substring=true).assertExists()
        compose.onNodeWithText("Metadata automatisch ophalen bij zichtbare kaarten").assertExists()
    }

    @Test fun matchingHasOneSwitchAndDoesNotChangePresentation() {
        compose.onNodeWithContentDescription("Instellingen").performClick()
        compose.onNodeWithContentDescription("Lokale streammatching").assertDoesNotExist()
        compose.onNodeWithContentDescription("Lokale streammatching (PMII)").assertDoesNotExist()
        compose.onNodeWithText("Catalogus & resources").performScrollTo().performClick()

        compose.onAllNodesWithContentDescription("Lokale streammatching (PMII)").assertCountEquals(1)
        compose.onNodeWithContentDescription("Lokale media-identiteitsindex (PMII)").assertDoesNotExist()
        compose.onNodeWithText("PMII-opslagbudget (zachte grens)").assertDoesNotExist()

        val matching=compose.onNodeWithContentDescription("Lokale streammatching (PMII)")
        val bundling=compose.onNodeWithContentDescription("Slim films en series bundelen")
        val previous=matching.fetchSemanticsNode().config[SemanticsProperties.ToggleableState]
        val presentation=bundling.fetchSemanticsNode().config[SemanticsProperties.ToggleableState]
        try {
            matching.performScrollTo().performClick()
            if(previous==ToggleableState.On)matching.assertIsOff() else matching.assertIsOn()
            if(presentation==ToggleableState.On)bundling.assertIsOn() else bundling.assertIsOff()
        } finally {
            if(matching.fetchSemanticsNode().config[SemanticsProperties.ToggleableState]!=previous)
                matching.performScrollTo().performClick()
        }
        compose.onNodeWithText("Instellingen en statistieken openen ▼").performScrollTo().performClick()
        compose.onNodeWithText("PMII-opslagbudget (zachte grens)").assertExists()
        compose.onNodeWithContentDescription("Slim afspelen").assertExists()
    }
}
