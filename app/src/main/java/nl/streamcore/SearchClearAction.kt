package nl.streamcore

import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.listSaver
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
 * it shows by then. The number is in the saved name too: a page that comes back would otherwise get the place of before the
 * new start. Not key(top) around the regular ones: in the middle of a page that restarts every effect below it.
 */
@Composable internal fun rememberListFrom(top:Int):LazyListState=rememberSaveable(top,key="list:$top",saver=LazyListState.Saver){LazyListState()}
@Composable internal fun rememberGridFrom(top:Int):LazyGridState=rememberSaveable(top,key="grid:$top",saver=LazyGridState.Saver){LazyGridState()}
/** The first item in view when a page was left. A number alone is not enough: rows and bundles arrive one after another. */
internal data class LeftAt(val key:String,val index:Int,val offset:Int)
internal fun LazyListState.leftAt()=layoutInfo.visibleItemsInfo.firstOrNull{it.index==firstVisibleItemIndex}?.let{LeftAt(it.key as? String ?: "",it.index,firstVisibleItemScrollOffset)}
internal fun LazyGridState.leftAt()=layoutInfo.visibleItemsInfo.firstOrNull{it.index==firstVisibleItemIndex}?.let{LeftAt(it.key as? String ?: "",it.index,firstVisibleItemScrollOffset)}
private class Left(val at:LeftAt?)
/** Where the page with this [top] was left, when it comes back; null on a first visit. [now] tells the place at the moment of leaving. */
@Composable internal fun rememberLeftAt(top:Int,now:()->LeftAt?):LeftAt? =rememberSaveable(top,key="left:$top",
    saver=listSaver<Left,Any>({now()?.let{listOf(it.key,it.index,it.offset)} ?: emptyList()},{Left(if(it.isEmpty())null else LeftAt(it[0] as String,it[1] as Int,it[2] as Int))})){Left(null)}.at
@Composable internal fun rememberPagerFrom(top:Int,pages:()->Int):PagerState=key(top){rememberPagerState(pageCount=pages)}

/** Same accessible trailing clear action in all search fields; does not alter other filters. */
@Composable internal fun SearchClearAction(value:String,clear:()->Unit,enabled:Boolean=true){
    if(value.isNotEmpty())IconButton(onClick=clear,enabled=enabled){
        Icon(Icons.Default.Close,tr("Zoekopdracht wissen"),Modifier.size(18.dp))
    }
}
