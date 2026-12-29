package nl.streamcore

import android.graphics.Rect
import android.view.View
import android.os.Build
import android.util.DisplayMetrics
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith

/** From Android 15 the bottom of a page in its own window, with the process bar, once fell off the screen. */
@RunWith(AndroidJUnit4::class)
class FullScreenDialogUiTest{
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()

    @Test fun theProcessBarStandsWholeAboveTheNavigationBar(){
        var bar=Rect();var title=Rect()
        fun Modifier.onScreen(view:View,found:(Rect)->Unit)=onGloballyPositioned{
            val at=IntArray(2).also(view::getLocationOnScreen)
            val place:Offset=it.positionInWindow()
            // The window's own offset on the screen, not that of the view inside it: positionInWindow already counts that.
            val inWindow=IntArray(2).also(view::getLocationInWindow)
            val x=place.x.toInt()+at[0]-inWindow[0];val y=place.y.toInt()+at[1]-inWindow[1]
            found(Rect(x,y,x+it.size.width,y+it.size.height))
        }
        compose.setContent{StreamTheme{FullScreenDialog({}){
            val view=LocalView.current
            Surface(Modifier.fillMaxSize()){Column(Modifier.safeDrawingPadding().fillMaxSize()){
                Text("Title",Modifier.onScreen(view){title=it})
                Spacer(Modifier.weight(1f))
                Box(Modifier.testTag("bar").onScreen(view){bar=it}){ProcessQueueBar(emptyList(),false,preview=true)}
            }}
        }}}
        compose.waitUntil(10_000){bar.height()>0}
        compose.waitForIdle()
        val decor=compose.activity.window.decorView
        val system=WindowInsetsCompat.toWindowInsetsCompat(decor.rootWindowInsets).getInsets(WindowInsetsCompat.Type.systemBars())
        val screen=DisplayMetrics().also{@Suppress("DEPRECATION") compose.activity.windowManager.defaultDisplay.getRealMetrics(it)}
        val text="API ${Build.VERSION.SDK_INT}, screen ${screen.widthPixels}x${screen.heightPixels}, bars $system, title $title, bar $bar"
        println(text)
        // Some test images have no system bars at all; there is nothing to stay clear of there.
        assumeTrue(text,system.top>0)
        assertTrue(text,title.top>=system.top)
        // One pixel of rounding between dp and the screen.
        assertEquals(text,(screen.heightPixels-system.bottom).toFloat(),bar.bottom.toFloat(),2f)
    }
}
