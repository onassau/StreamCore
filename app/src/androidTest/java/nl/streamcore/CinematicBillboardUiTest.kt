package nl.streamcore

import androidx.compose.foundation.pager.rememberPagerState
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
}
