package nl.streamcore

import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Back in an active search, one step at a time: an open keyboard closes first and the text stays; the next press runs
 * [clear], which empties the search and brings the list to its top. Call it for the whole page, so it also works after
 * scrolling. Normally the system keeps the first press for the keyboard and nothing arrives here, but not on every
 * phone, so the state of the keyboard is checked at the press itself.
 */
@Composable internal fun SearchBack(value:String,enabled:Boolean=true,keyboardOpen:(View)->Boolean=::isKeyboardOpen,clear:()->Unit){
    val focus=LocalFocusManager.current
    val keyboard=LocalSoftwareKeyboardController.current
    val view=LocalView.current
    BackHandler(enabled && value.isNotEmpty()){
        if(keyboardOpen(view))keyboard?.hide()
        else{clear();focus.clearFocus()}
    }
}
internal fun isKeyboardOpen(view:View)=ViewCompat.getRootWindowInsets(view)?.isVisible(WindowInsetsCompat.Type.ime())==true
/**
 * Scroll positions for a page that can start over: every new [top] has its own, so the page begins at the top whatever
 * it shows by then. Not key(top) around the regular ones: in the middle of a page that restarts every effect below it.
 */
@Composable internal fun rememberListFrom(top:Int):LazyListState=rememberSaveable(top,saver=LazyListState.Saver){LazyListState()}
@Composable internal fun rememberGridFrom(top:Int):LazyGridState=rememberSaveable(top,saver=LazyGridState.Saver){LazyGridState()}
@Composable internal fun rememberPagerFrom(top:Int,pages:()->Int):PagerState=key(top){rememberPagerState(pageCount=pages)}

/** Same accessible trailing clear action in all search fields; does not alter other filters. */
@Composable internal fun SearchClearAction(value:String,clear:()->Unit,enabled:Boolean=true){
    if(value.isNotEmpty())IconButton(onClick=clear,enabled=enabled){
        Icon(Icons.Default.Close,tr("Zoekopdracht wissen"),Modifier.size(18.dp))
    }
}
