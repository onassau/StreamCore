package nl.streamcore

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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreInterceptKeyBeforeSoftKeyboard
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp

/**
 * Back in an active search leaves that search first: [clear] empties it and brings the list to its top.
 * Call it for the whole page, so it also works after scrolling; the result belongs on the search field, because
 * with an open keyboard the system would otherwise use the first press for the keyboard alone.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable internal fun rememberSearchBack(value:String,enabled:Boolean=true,clear:()->Unit):Modifier{
    val focus=LocalFocusManager.current
    val on=enabled && value.isNotEmpty()
    fun leave(){clear();focus.clearFocus()}
    BackHandler(on){leave()}
    return if(!on)Modifier else Modifier.onPreInterceptKeyBeforeSoftKeyboard{event->
        if(event.key!=Key.Back)false
        else{if(event.type==KeyEventType.KeyUp && !event.nativeKeyEvent.isCanceled)leave();true}
    }
}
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
