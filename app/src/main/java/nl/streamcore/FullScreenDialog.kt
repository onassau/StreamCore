package nl.streamcore

import android.os.Build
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
 * Compose makes the content as tall as the screen of the configuration. From Android 15 that includes the system bars.
 * A window that leaves room for those bars itself then pushes its content down by the status bar, and the lowest strip,
 * with the process bar, falls off the screen. So from Android 15 the window takes the whole screen and the content
 * keeps clear of the bars with the safeDrawing insets. Before that, the screen height leaves the bars out and the
 * window has to do it; the insets are then zero, so content uses the same modifiers on both.
 */
@Composable internal fun FullScreenDialog(onDismissRequest:()->Unit,content:@Composable ()->Unit){
    val whole=wholeScreenWindow(Build.VERSION.SDK_INT)
    Dialog(onDismissRequest=onDismissRequest,properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=!whole)){
        val window=(LocalView.current.parent as? DialogWindowProvider)?.window
        // The insets already make room for the keyboard; the system must not push the page up as well.
        if(whole)DisposableEffect(window){
            @Suppress("DEPRECATION") window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            onDispose{}
        }
        content()
    }
}
internal fun wholeScreenWindow(sdk:Int)=sdk>=35
