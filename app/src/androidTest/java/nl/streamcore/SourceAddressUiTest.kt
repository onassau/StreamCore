package nl.streamcore

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SourceAddressUiTest{
    @get:Rule val compose=createComposeRule()
    private var saved:Source?=null
    private fun open(existing:Source?=null)=compose.setContent{MaterialTheme{SourceDialog(existing,"Test",{}){s,_->saved=s}}}
    private fun save(){compose.onNodeWithText("Opslaan en testen").performClick();compose.waitForIdle()}
    private val warning="Je staat http toe, maar dit adres begint met https."

    @Test fun pastedHttpsIsNoticedAndOneTapMakesItHttp(){
        open()
        compose.onNodeWithTag("source-address").performTextInput("https://example.test:8080/list.m3u")
        compose.onNodeWithTag("source-address-https").assertIsSelected()
        compose.onNodeWithText("Dit adres begint met https.").assertExists()
        compose.onNodeWithTag("source-allow-http").performScrollTo().performClick()
        compose.onNodeWithText(warning).assertExists()
        compose.onNodeWithText("Maak er http van").performScrollTo().performClick()
        compose.onNodeWithTag("source-address-http").assertIsSelected()
        compose.onNodeWithText(warning).assertDoesNotExist()
        save()
        assertEquals("http://example.test:8080/list.m3u",saved!!.url);assertTrue(saved!!.allowHttp)
    }
    @Test fun anHttpAddressIsItsOwnPermission(){
        open()
        compose.onNodeWithTag("source-address").performTextInput("http://example.test/list.m3u")
        compose.onNodeWithTag("source-allow-http").assertIsOn().assertIsNotEnabled()
        save()
        assertTrue(saved!!.allowHttp)
    }
    @Test fun httpsStaysHttpsWhenThatIsRight(){
        open()
        compose.onNodeWithTag("source-address").performTextInput("https://example.test/list.m3u")
        compose.onNodeWithText("https klopt").performScrollTo().performClick()
        compose.onNodeWithText("Dit adres begint met https.").assertDoesNotExist()
        save()
        assertEquals("https://example.test/list.m3u",saved!!.url);assertFalse(saved!!.allowHttp)
    }
    @Test fun anExistingSourceOpensQuietlyAndUnchanged(){
        val source=Source("s","Test","https://example.test/list.m3u",allowHttp=true)
        open(source)
        compose.onNodeWithText(warning).assertDoesNotExist()
        save()
        assertEquals(source,saved)
    }
}
