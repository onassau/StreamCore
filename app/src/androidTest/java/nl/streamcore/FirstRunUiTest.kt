package nl.streamcore

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.*

/** A first start without the tour: name, language, preset, add-ons and then the app. */
class FirstRunUiTest{
    @get:Rule val compose=createEmptyComposeRule()
    private val context=InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private fun stage(next:FirstRunStage)=InstrumentationRegistry.getInstrumentation().runOnMainSync{FirstRun.move(context,next)}
    private fun await(tag:String)=compose.waitUntil(15_000){compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()}
    private fun tap(tag:String){await(tag);compose.onNodeWithTag(tag).performScrollTo().performClick()}
    @After fun done(){
        InstrumentationRegistry.getInstrumentation().runOnMainSync{AppLanguage.choose(context,"nl")}
        stage(FirstRunStage.DONE)
    }
    @Test fun setUpByYourself(){
        stage(FirstRunStage.WELCOME)
        ActivityScenario.launch(MainActivity::class.java).use{
            await("onboarding-name")
            tap("language-en");compose.onNodeWithText("Welcome to StreamCore").assertExists()
            tap("language-nl");compose.onNodeWithText("Welkom bij StreamCore").assertExists()
            compose.onNodeWithTag("onboarding-next").performClick()
            tap("onboarding-self");tap("preset-bare")
            await("onboarding-next");compose.onNodeWithTag("onboarding-next").performClick()
            compose.waitUntil(15_000){compose.onAllNodesWithText("Bron toevoegen").fetchSemanticsNodes().isNotEmpty()}
            Assert.assertEquals(FirstRunStage.DONE,FirstRun.stage)
        }
    }
    @Test fun helpFollowsTheTapAndClosesWithTheCross(){
        stage(FirstRunStage.DONE)
        ActivityScenario.launch(MainActivity::class.java).use{
            compose.waitUntil(15_000){compose.onAllNodesWithContentDescription("Instellingen").fetchSemanticsNodes().isNotEmpty()}
            compose.onNodeWithContentDescription("Instellingen").performClick()
            tap("settings-help");await("help-hint")
            compose.mainClock.autoAdvance=false
            compose.onAllNodesWithText("Films").onLast().performTouchInput{click()}
            compose.mainClock.advanceTimeBy(1500)
            compose.onNodeWithTag("help-story").assertExists();compose.onNodeWithTag("help-card").assertExists()
            compose.onNodeWithTag("help-close").performClick();compose.mainClock.advanceTimeBy(1500)
            compose.onNodeWithTag("help-story").assertDoesNotExist()
        }
    }
}
