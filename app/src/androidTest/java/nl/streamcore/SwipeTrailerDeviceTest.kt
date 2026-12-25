package nl.streamcore

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** One player for the whole pile: a card shows its own trailer, and leaving the card stops it. */
class SwipeTrailerDeviceTest{
    @get:Rule val compose=createComposeRule()
    private val video=TrailerStream(Uri.parse("content://nl.streamcore.test.trailers/token/index.m3u8"),true)
    @Test fun trailerAppearsOnItsCardAndLeavesWithIt(){
        val trailers=SwipeTrailers(InstrumentationRegistry.getInstrumentation().targetContext,ProfileContext.LOCAL,false)
        var card by mutableStateOf("a")
        compose.setContent{if(trailers.loaded==card)TrailerSurface(trailers,card,Modifier.fillMaxWidth())}
        for(subject in listOf("a","b")){
            compose.runOnUiThread{trailers.clear();card=subject;trailers.start(subject,video)}
            compose.waitUntil(60_000){trailers.visible==subject}
            compose.runOnUiThread{trailers.playing(false);assertEquals(subject,trailers.loaded);trailers.playing(true)}
        }
        compose.runOnUiThread{trailers.close();assertNull(trailers.loaded);assertNull(trailers.visible)}
    }
    @Test fun missingTrailerLeavesTheCardAsItWas(){
        val trailers=SwipeTrailers(InstrumentationRegistry.getInstrumentation().targetContext,ProfileContext.LOCAL,false)
        compose.runOnUiThread{trailers.start("a",TrailerStream(Uri.parse("content://nl.streamcore.test.trailers/token/missing.mp4")))}
        compose.waitUntil(60_000){trailers.loaded==null}
        compose.runOnUiThread{assertNull(trailers.visible);trailers.close()}
    }
    @Test fun sliderSwitchesBetweenPlayAndPause(){
        var on by mutableStateOf(false)
        compose.setContent{TrailerSlider(on){on=it}}
        compose.onNodeWithTag("trailer-slider").performClick();compose.runOnIdle{assertTrue(on)}
        compose.onNodeWithTag("trailer-slider").performClick();compose.runOnIdle{assertFalse(on)}
    }
}
