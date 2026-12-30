package nl.streamcore

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

/** The titles whose poster is on screen now. Each poster reports itself, so a list needs no bookkeeping of its own. */
internal class PosterShelf{
    private val shown=mutableStateMapOf<Any,Media>()
    // Not observed: scrolling moves every poster, but only coming and going changes what is asked.
    private val places=HashMap<Any,Offset>()
    fun moved(poster:Any,media:Media,bounds:Rect){
        if(bounds.width<=0f || bounds.height<=0f){gone(poster);return}
        places[poster]=bounds.topLeft
        if(shown[poster]!=media)shown[poster]=media
    }
    /** What comes after the posters on screen, for a list that knows it. */
    var ahead by mutableStateOf<List<Media>>(emptyList())
    fun gone(poster:Any){places.remove(poster);shown.remove(poster)}
    /** In reading order: the top row first. */
    fun visible():List<Media> =shown.entries.map{(places[it.key] ?: Offset.Zero) to it.value}.sortedWith(compareBy({it.first.y},{it.first.x})).map{it.second}
}
internal val LocalPosterShelf=staticCompositionLocalOf<PosterShelf?>{null}

/** Tells the list around it, if there is one, that this poster is on screen. */
@Composable internal fun Modifier.onPosterShelf(media:Media):Modifier{
    val shelf=LocalPosterShelf.current
    if(shelf==null || media.kind!=MediaKind.MOVIE && media.kind!=MediaKind.SERIES)return this
    val poster=remember{Any()}
    DisposableEffect(shelf,media){onDispose{shelf.gone(poster)}}
    return onGloballyPositioned{shelf.moved(poster,media,it.boundsInWindow())}
}

/**
 * Around every list with posters that has no lookup of its own: what is on screen gets its metadata before all other work,
 * except the details that somebody opened. [active]: nothing lies over this list.
 */
@Composable internal fun OnScreenPosters(vm:MainModel,active:Boolean,content:@Composable ()->Unit){
    val shelf=remember{PosterShelf()}
    VisibleCardEnrichment(active=active && vm.titleSearches.size<=LocalSearchLayer.current && !vm.busy && !vm.importing,media=null,projection=null,
        grid=rememberLazyGridState(),sources=vm.sources.filter{it.enabled}.map{it.id},railCandidates=shelf::visible,railAhead=shelf::ahead)
    CompositionLocalProvider(LocalPosterShelf provides shelf,content=content)
}

/** As many titles after the screen as the catalog itself looks ahead. */
internal const val LOOK_AHEAD=50
/** The titles of a grid after the last one on screen. [first]: how many places come before the first title. */
internal fun <T> afterScreen(entries:List<T>,last:Int,first:Int):List<T> =if(last<0)emptyList() else entries.drop((last-first+1).coerceAtLeast(0)).take(LOOK_AHEAD)
/** Tells the list around it what comes after the screen, once scrolling stops. A poster that is on screen reports itself. */
@Composable internal fun <T> LookAhead(grid:LazyGridState,entries:List<T>,first:Int,read:suspend (T)->Media?){
    val shelf=LocalPosterShelf.current ?: return
    val latest by rememberUpdatedState(entries)
    val reader by rememberUpdatedState(read)
    DisposableEffect(shelf){onDispose{shelf.ahead=emptyList()}}
    LaunchedEffect(shelf,grid){
        snapshotFlow{if(grid.isScrollInProgress)null else afterScreen(latest,grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1,first)}.distinctUntilChanged().collectLatest{next->
            if(next==null)return@collectLatest
            delay(300)
            shelf.ahead=next.mapNotNull{reader(it)}
        }
    }
}

/** Takes the next one to look up: what is on screen at this moment first, otherwise the order of the list. */
internal fun takeOnScreenFirst(left:MutableList<String>,onScreen:Set<String>):String=left.removeAt(left.indexOfFirst{it in onScreen}.coerceAtLeast(0))
