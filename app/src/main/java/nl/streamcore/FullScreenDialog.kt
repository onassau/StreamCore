package nl.streamcore

import android.os.Build
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

/**
 * A page in a window of its own, over the whole screen. Every such page goes through here.
 *
 * Compose makes the content as tall as the screen of the configuration. From Android 15 that includes the system bars,
 * while Android still places the window of a dialog below the status bar. The lowest strip, with the process bar, then
 * falls off the screen. So from Android 15 the window takes the whole screen and the content keeps clear of the bars
 * with the safeDrawing insets. Before that, the screen height leaves the bars out and the window fits between them;
 * the insets are then zero, so content uses the same modifiers on both.
 */
@Composable internal fun FullScreenDialog(onDismissRequest:()->Unit,content:@Composable ()->Unit){
    val whole=wholeScreenWindow(Build.VERSION.SDK_INT)
    Dialog(onDismissRequest=onDismissRequest,properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=!whole)){
        val window=(LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(window){
            if(window!=null)coverWholeScreen(window)
            onDispose{}
        }
        content()
    }
}
internal fun wholeScreenWindow(sdk:Int)=sdk>=Build.VERSION_CODES.VANILLA_ICE_CREAM
/** Lets the window of a dialog lie behind the system bars, the camera and the keyboard, where its content is measured for. */
internal fun coverWholeScreen(window:Window){
    if(Build.VERSION.SDK_INT<Build.VERSION_CODES.VANILLA_ICE_CREAM)return
    window.attributes=window.attributes.apply{
        fitInsetsTypes=0
        layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }
    // The insets already make room for the keyboard; the system must not push the page up as well.
    @Suppress("DEPRECATION") window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
}
