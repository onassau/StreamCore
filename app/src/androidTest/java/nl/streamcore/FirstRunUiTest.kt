package nl.streamcore

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.junit.*

/** A first start without the tour: name, language, preset, add-ons and then the app. */
class FirstRunUiTest{
    @get:Rule val compose=createEmptyComposeRule()
    private val context=InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private fun stage(next:FirstRunStage)=InstrumentationRegistry.getInstrumentation().runOnMainSync{FirstRun.move(context,next)}
    // The app opens its screen again at the end of the first start; for a moment there is none.
    private fun await(tag:String)=await(tag,hasTestTag(tag))
    /** A failure names the step and what was on screen, because the build log shows nothing else. */
    private fun await(step:String,wanted:SemanticsMatcher)=try{compose.waitUntil(15_000){compose.onAllNodes(wanted).fetchSemanticsNodes(false).isNotEmpty()}}
        catch(_:ComposeTimeoutException){
            val texts=compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes(false).flatMap{it.config[SemanticsProperties.Text]}.joinToString("|").take(600)
            throw AssertionError("No '$step' in stage ${FirstRun.stage}; on screen: $texts")
        }
    private fun tap(tag:String){await(tag);compose.onNodeWithTag(tag).performScrollTo().performClick()}
    @After fun done(){
        InstrumentationRegistry.getInstrumentation().runOnMainSync{AppLanguage.choose(context,"nl")}
        stage(FirstRunStage.DONE)
        // The scenario does not know the screen that the app opened by itself; left open it takes memory from later tests.
        InstrumentationRegistry.getInstrumentation().runOnMainSync{
            Stage.entries.filter{it!=Stage.DESTROYED}.flatMap{ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(it)}.forEach{it.finish()}
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
    }
    @Test fun setUpByYourself(){
        stage(FirstRunStage.WELCOME)
        ActivityScenario.launch(MainActivity::class.java).use{
            await("onboarding-name")
            tap("language-en");compose.onNodeWithText("Welcome to StreamCore").assertExists()
            tap("language-nl");compose.onNodeWithText("Welkom bij StreamCore").assertExists()
            compose.onNodeWithTag("onboarding-next").performClick()
            tap("onboarding-self");tap("preset-bare")
            await("addon-METADATA")
            await("search for add-ons",hasTestTag("onboarding-next") and isEnabled())
            // With an add-on on the device the main button pairs it; this test is about StreamCore alone.
            val later=compose.onAllNodesWithTag("onboarding-skip").fetchSemanticsNodes(false).isNotEmpty()
            compose.onNodeWithTag(if(later)"onboarding-skip" else "onboarding-next").performClick()
            // The button has its name on the icon: Material hides the text of this kind of button from screen readers.
            await("Bron toevoegen",hasContentDescription("Bron toevoegen"))
            Assert.assertEquals(FirstRunStage.DONE,FirstRun.stage)
        }
    }
    @Test fun helpFollowsTheTapAndClosesWithTheCross(){
        stage(FirstRunStage.DONE)
        ActivityScenario.launch(MainActivity::class.java).use{
            compose.waitUntil(15_000){compose.onAllNodesWithContentDescription("Instellingen").fetchSemanticsNodes(false).isNotEmpty()}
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
