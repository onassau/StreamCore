package nl.streamcore

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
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

/** A card that only passes by while scrolling asks for nothing. */
internal const val SCREEN_REST=300L
/**
 * How many titles after the screen are looked up in advance, the same for every list. Far when it costs nothing: on the
 * charger and Wi-Fi. Less on mobile data, and little when the battery has to last.
 */
internal fun lookAheadTitles(charging:Boolean,unmetered:Boolean,saving:Boolean):Int=when{
    saving && !charging->25
    !unmetered->50
    charging->300
    else->150
}
private const val LOW_BATTERY=20
internal fun lookAheadTitles(context:android.content.Context):Int{
    val battery=batteryState(context);val charging=battery?.second ?: true
    val saving=(battery?.first ?: 100)<=LOW_BATTERY || context.getSystemService(android.os.PowerManager::class.java).isPowerSaveMode
    return lookAheadTitles(charging,!context.getSystemService(android.net.ConnectivityManager::class.java).isActiveNetworkMetered,saving)
}
/** Titles are looked at in parts, so the first ones start without waiting for the rest. */
internal const val AHEAD_PART=40
internal const val LOOK_AHEAD_MAX=300
/** The titles of a grid after the last one on screen. [first]: how many places come before the first title. */
internal fun <T> afterScreen(entries:List<T>,last:Int,first:Int,count:Int):List<T> =if(last<0)emptyList() else entries.drop((last-first+1).coerceAtLeast(0)).take(count)
/** Tells the list around it what comes after the screen, once scrolling stops. A poster that is on screen reports itself. */
@Composable internal fun <T> LookAhead(grid:LazyGridState,entries:List<T>,first:Int,read:suspend (T)->Media?){
    val shelf=LocalPosterShelf.current ?: return
    val latest by rememberUpdatedState(entries)
    val reader by rememberUpdatedState(read)
    val context=LocalContext.current
    DisposableEffect(shelf){onDispose{shelf.ahead=emptyList()}}
    LaunchedEffect(shelf,grid){
        snapshotFlow{if(grid.isScrollInProgress)null else afterScreen(latest,grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1,first,LOOK_AHEAD_MAX)}.distinctUntilChanged().collectLatest{next->
            if(next==null)return@collectLatest
            delay(300)
            shelf.ahead=next.take(lookAheadTitles(context)).mapNotNull{reader(it)}
        }
    }
}

/**
 * What comes next on a page of rows: the following titles of the rows in view, and then the first ones of the rows below.
 * [rows]: the rows from the first one in view; [inView]: how many of them are on screen.
 */
internal fun <T> afterRows(rows:List<List<T>>,inView:Int,onScreen:(T)->Boolean,count:Int):List<T>{
    if(count<=0 || inView<=0)return emptyList()
    val beside=rows.take(inView).map{row->row.drop(row.indexOfLast(onScreen)+1).take(ROW_AHEAD)}
    // Every row in view gets its next title before one of them gets a second.
    val turns=(0 until ROW_AHEAD).flatMap{i->beside.mapNotNull{it.getOrNull(i)}}
    return (turns+rows.drop(inView).flatMap{it.take(ROW_FIRST)}).take(count)
}
private const val ROW_AHEAD=12
private const val ROW_FIRST=5
@Composable internal fun RailsAhead(shelf:PosterShelf,list:LazyListState,rails:List<CatalogRail>?,read:suspend (CatalogRailRow)->Media?){
    val context=LocalContext.current
    val reader by rememberUpdatedState(read)
    DisposableEffect(shelf){onDispose{shelf.ahead=emptyList()}}
    LaunchedEffect(shelf,list,rails){
        if(rails.isNullOrEmpty())return@LaunchedEffect
        val rows=rails.associate{rail->"rail:"+rail.key to railEntries(rail).mapNotNull{it.row}};val order=rails.map{"rail:"+it.key}
        snapshotFlow{
            if(list.isScrollInProgress)null else{
                val seen=list.layoutInfo.visibleItemsInfo.map{it.key}.toSet();val first=order.indexOfFirst{it in seen}
                Triple(first,order.count{it in seen},shelf.visible().mapTo(HashSet()){it.source to it.id})
            }
        }.distinctUntilChanged().collectLatest{state->
            val (first,inView,onScreen)=state ?: return@collectLatest
            delay(300)
            // Reading a card is a small query of its own, so a page of rows looks less far than one long list.
            shelf.ahead=if(first<0)emptyList() else afterRows(order.drop(first).map{rows[it].orEmpty()},inView,{it.source to it.id in onScreen},lookAheadTitles(context).coerceAtMost(120)).mapNotNull{reader(it)}
        }
    }
}

/** Takes the next one to look up: what is on screen at this moment first, otherwise the order of the list. */
internal fun takeOnScreenFirst(left:MutableList<String>,onScreen:Set<String>):String=left.removeAt(left.indexOfFirst{it in onScreen}.coerceAtLeast(0))
