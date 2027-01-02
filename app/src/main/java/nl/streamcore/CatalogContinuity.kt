package nl.streamcore

import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.paging.*
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A list that is on screen is changed, never built again. This is what the user asked for: kind, sources, search and filters.
 * Everything that the app works out itself while metadata arrives (titles found under another name, resolved filters, the
 * current minute) stays out, so none of it is a reason to start the list over.
 */
internal fun CatalogBrowseScope.request()=copy(after=null,before=Long.MAX_VALUE,metadataKeys=null,watchTokens="",searchAliasKeys=KeyList.NONE)

/** What a read of the rails depends on besides the request. A change leads to a new read behind the rails that are shown. */
internal data class RailInputs(val scope:CatalogBrowseScope,val session:String,val sourceScope:String,val changes:Long)
/** New metadata comes in bursts; together they take at most a fifth of the time. */
internal fun railSettleDelay(readMillis:Long):Long=(readMillis*4).coerceIn(600L,15_000L)

/**
 * Saving metadata withdraws the bundle of that title until it has been compared again, moments later. A list that is read in
 * between would show the versions apart and then together. A bundle that disappears is therefore kept for a short while.
 */
internal class BundleHold(private val keep:Long=20_000L){
    private val since=HashMap<PhysicalCatalogKey,Long>()
    private fun held(lost:Set<PhysicalCatalogKey>,now:Long):Set<PhysicalCatalogKey>{
        since.keys.retainAll(lost)
        lost.forEach{since.getOrPut(it){now}}
        return lost.filterTo(HashSet()){now-since.getValue(it)<keep}
    }
    /** The rows to show: [next], with the bundles of [shown] that only just disappeared. */
    fun rows(shown:List<CatalogRailRow>?,next:List<CatalogRailRow>,now:Long):List<CatalogRailRow>{
        val before=shown.orEmpty().filter{it.presentationKey.startsWith("g:")}.associateBy{it.physicalKey}
        val held=held(next.filter{it.presentationKey.startsWith("s:") && it.physicalKey in before}.mapTo(HashSet()){it.physicalKey},now)
        if(held.isEmpty())return next
        val counts=held.associate{before.getValue(it).let{row->row.presentationKey to row.variantCount}}
        return next.map{row->
            val key=if(row.physicalKey in held)before.getValue(row.physicalKey).presentationKey else row.presentationKey
            counts[key]?.let{row.copy(presentationKey=key,variantCount=it)} ?: row
        }
    }
    /** The same for the bundles of the titles that a flat list has loaded. */
    fun members(shown:List<SeamlessMember>,next:List<SeamlessMember>,loaded:Set<PhysicalCatalogKey>,now:Long):List<SeamlessMember>{
        val present=next.mapTo(HashSet()){PhysicalCatalogKey(it.source,it.id)}
        val before=shown.associateBy{PhysicalCatalogKey(it.source,it.id)}
        val held=held(before.keys.filterTo(HashSet()){it in loaded && it !in present},now)
        return if(held.isEmpty())next else next+held.map(before::getValue)
    }
    /** The same for a list that groups its own titles: the bundle of each stream, null without one. */
    fun bundles(shown:Map<PhysicalCatalogKey,String?>,next:Map<PhysicalCatalogKey,String?>,now:Long):Map<PhysicalCatalogKey,String?>{
        val held=held(next.keys.filterTo(HashSet()){next[it]==null && shown[it]!=null},now)
        return if(held.isEmpty())next else next.mapValues{(key,bundle)->if(key in held)shown[key] else bundle}
    }
}
internal const val BUNDLE_RECHECK_MS=4_000L
/** Between two small reads for new bundles, so a burst of matches costs a few of them. */
internal const val BUNDLE_PATCH_MS=800L

/**
 * The rows of a list with the bundles that were made since it was read. Reading a large catalog again can take minutes to come
 * round; what the user just saw being matched belongs together right away. Returns [rows] itself when nothing changed.
 */
internal fun withNewBundles(rows:List<CatalogRailRow>,members:List<PublishedMember>):List<CatalogRailRow>{
    if(members.isEmpty())return rows
    val bundles=members.associate{PhysicalCatalogKey(it.source,it.id) to "g:"+it.logicalId}
    // A count can include versions that are not in this list, so it is changed and not counted again.
    val counts=HashMap<String,Int>();val moved=HashMap<PhysicalCatalogKey,String>()
    for(row in rows){
        val next=bundles[row.physicalKey]
        if(next!=null && next!=row.presentationKey)moved[row.physicalKey]=next
        else counts[row.presentationKey]=row.variantCount
    }
    if(moved.isEmpty())return rows
    val left=rows.filter{it.physicalKey in moved}.groupingBy{it.presentationKey}.eachCount()
    val joined=moved.values.groupingBy{it}.eachCount()
    return rows.map{row->
        val key=moved[row.physicalKey] ?: row.presentationKey
        if(key!=row.presentationKey || key in left || key in joined)
            row.copy(presentationKey=key,variantCount=((counts[key] ?: 0)-(left[key] ?: 0)+(joined[key] ?: 0)).coerceAtLeast(1))
        else row
    }
}

/** The same for a flat list that has [loaded] these streams; [members] is the current bundle of each of them that has one. */
internal fun withNewMembers(links:List<SeamlessMember>,loaded:List<PhysicalCatalogKey>,members:List<PublishedMember>):List<SeamlessMember>{
    val known=links.associateBy{PhysicalCatalogKey(it.source,it.id)}
    val rows=loaded.distinct().map{key->known[key].let{link->
        CatalogRailRow(key.source,"",key.id,"","",null,link?.presentationKey ?: "s:",link?.variantCount ?: 1)}}
    val next=withNewBundles(rows,members)
    if(next===rows)return links
    // A bundle of one is a title by itself.
    val result=next.filter{it.presentationKey!="s:" && it.variantCount>1}.map{SeamlessMember(it.source,it.id,it.presentationKey,it.variantCount)}
    return if(result.toSet()==links.toSet())links else result
}

internal val CatalogRailRow.physicalKey get()=PhysicalCatalogKey(source,id)
/** The place of a card in a list: the stream that it shows, so a card stays the same card when it becomes a bundle. */
internal val CollectionEntry.place:String get()=row?.let{seamlessPlace(it.source,it.id)} ?: key
private fun seamlessPlace(source:String,id:String)="r:"+stableId(source,id)

/** Titles that were read for one request, by stream. Whether a title may be shown is decided by the list that holds its row. */
internal class RailCards{
    private val known=LruCache<PhysicalCatalogKey,Pair<CatalogRailRow,Media>>(400)
    fun get(row:CatalogRailRow):Media?=known.get(row.physicalKey)?.takeIf{it.first.stream()==row.stream()}?.second?.inBundle(row)
    fun put(row:CatalogRailRow,media:Media){known.put(row.physicalKey,row to media)}
}
/** Without its bundle: the part that decides whether the title has to be read again. */
private fun CatalogRailRow.stream()=copy(presentationKey="",variantCount=0)
private fun Media.inBundle(row:CatalogRailRow)=copy(presentationKey=row.presentationKey,variantCount=row.variantCount)

/** The title of a card, and whether reading it is done. A changed bundle changes the card at once, without reading. */
@Composable internal fun rememberRailMedia(row:CatalogRailRow,kind:MediaKind,vm:MainModel,known:RailCards):Pair<Media?,Boolean>{
    val stream=row.stream()
    var media by remember(stream,known){mutableStateOf(known.get(row))}
    var resolved by remember(stream,known){mutableStateOf(false)}
    LaunchedEffect(stream,known){
        if(media==null)media=vm.engine.cards.resolve(row,kind)?.also{known.put(row,it)}
        resolved=true
    }
    return remember(media,row){media?.inBundle(row)} to resolved
}

private val appear:FiniteAnimationSpec<Float> =tween(220)
private val move:FiniteAnimationSpec<IntOffset> =tween(420)
private val vanish:FiniteAnimationSpec<Float> =tween(180)
/** Cards that come, go or move do so quietly; the same everywhere in the catalog. */
internal fun LazyItemScope.quietly(modifier:Modifier=Modifier):Modifier=with(this){modifier.animateItem(appear,move,vanish)}
internal fun LazyGridItemScope.quietly(modifier:Modifier=Modifier):Modifier=with(this){modifier.animateItem(appear,move,vanish)}

/**
 * For a page that puts its cards in groups, such as available and maybe available. A lookup settles them one by one, so the
 * groups follow a moment later and together, and never under a finger ([moving]). Something new for a [request] shows at once.
 * [between] can put a step in between, see [cardsThatStay].
 */
@Composable internal fun <T:Any> rememberSettled(request:Any?,value:T?,moving:()->Boolean,between:(T,T)->T? ={_,_->null}):T?{
    var settled by remember(request){mutableStateOf(value)}
    val latest by rememberUpdatedState(value)
    LaunchedEffect(request){
        snapshotFlow{latest}.collect{
            if(settled!=null){
                if(settled==latest)return@collect
                delay(GROUPS_SETTLE_MS)
                snapshotFlow{moving()}.first{!it}
                val from=settled;val to=latest
                if(from!=null && to!=null)between(from,to)?.let{settled=it;delay(CARDS_LEAVE_MS)}
            }
            settled=latest
        }
    }
    return settled ?: value
}
internal const val GROUPS_SETTLE_MS=1_200L
/** Longer than the movement of the cards that close up. */
internal const val CARDS_LEAVE_MS=500L

/**
 * A list follows its first card, also when that card goes to another group: it takes the page along. Then the cards that go
 * leave first and the rest closes up; a moment later they are in their new group. Null when the page can stay as it is.
 */
internal fun <G,T:Any> cardsThatStay(old:Map<G,List<T>>,next:Map<G,List<T>>,first:Any?,key:(T)->Any):Map<G,List<T>>?{
    val groups=HashMap<Any,G>()
    for((group,cards) in next)for(card in cards)groups[key(card)]=group
    if(old.none{(group,cards)->cards.any{key(it)==first} && groups[first].let{it!=null && it!=group}})return null
    return old.mapValues{(group,cards)->cards.filter{groups[key(it)]==group}}.filterValues{it.isNotEmpty()}
}

/** A short, small swell of the poster that other versions just joined. */
@Composable internal fun Modifier.joined(place:String,versions:Int):Modifier{
    val size=remember(place){Animatable(1f)}
    var known by remember(place){mutableIntStateOf(versions)}
    LaunchedEffect(place,versions){
        val grew=versions>known
        known=versions
        if(grew)size.animateTo(1.04f,tween(140))
        if(size.value!=1f)size.animateTo(1f,tween(260))
    }
    return graphicsLayer{scaleX=size.value;scaleY=size.value}
}

// --- for every list that is not made of rails ------------------------------------------------------------------

/** What happens to the catalog behind a list. [hidden]: somebody hid or moved something. [content]: an import or a new order. */
internal class CatalogChanges{
    var hidden by mutableLongStateOf(0L);internal set
    var content by mutableLongStateOf(0L);internal set
}
@Composable internal fun rememberCatalogChanges(db:CatalogDb):CatalogChanges{
    val changes=remember(db){CatalogChanges()}
    LaunchedEffect(db){db.invalidationTracker.createFlow("visibility_rules","country_overrides",emitInitialState=false).collect{changes.hidden++}}
    LaunchedEffect(db){db.invalidationTracker.createFlow("catalog","active_catalog","group_regions",emitInitialState=false).collect{changes.content++}}
    return changes
}

/** A result that was read; there is none only before the first read of a request. */
internal data class Kept<out T>(val value:T)
/** Set [again] when what was read is not final, such as a bundle that is held for a moment. */
internal class KeptRead{var again=false}

/**
 * What a list shows for one [request]. It stays until the next read of the same request replaces it, also when that fails.
 * [direct] is what somebody did; it is read at once. [behind] is what the app found out: it never cancels a read and takes
 * a small part of the time, however fast it changes.
 */
@Composable internal fun <T> rememberKept(request:Any?,direct:Any?,behind:Any?,failed:T,read:suspend KeptRead.(T?)->T):Kept<T>?{
    var kept by remember(request){mutableStateOf<Kept<T>?>(null)}
    val latest by rememberUpdatedState(behind)
    val reader by rememberUpdatedState(read)
    LaunchedEffect(request,direct){
        while(true){
            val wanted=latest
            val started=android.os.SystemClock.elapsedRealtime()
            val pass=KeptRead()
            try{kept=Kept(pass.reader(kept?.value))}
            catch(e:CancellationException){throw e}
            catch(_:Exception){if(kept==null)kept=Kept(failed)}
            delay(railSettleDelay(android.os.SystemClock.elapsedRealtime()-started))
            val next=snapshotFlow{latest}.filter{it!=wanted}
            if(pass.again)withTimeoutOrNull(BUNDLE_RECHECK_MS){next.first()} else next.first()
        }
    }
    return kept
}

/**
 * Pages for one [request]. [input] is what the app works out itself: a change reads the same place again behind the pages
 * that are shown, instead of starting a new list.
 */
@Composable internal fun <K,T:Any> rememberKeptPages(request:Any?,input:K,pages:(StateFlow<K>)->Flow<PagingData<T>>):LazyPagingItems<T>{
    val inputs=remember(request){MutableStateFlow(input)}
    SideEffect{inputs.value=input}
    return remember(request){pages(inputs)}.collectAsLazyPagingItems()
}
internal fun <K,T:Any> keptPager(config:PagingConfig,inputs:StateFlow<K>,source:(K)->PagingSource<Int,T>):Flow<PagingData<T>> = channelFlow{
    val used=MutableStateFlow<Kept<K>?>(null)
    val sources=InvalidatingPagingSourceFactory{val input=inputs.value;used.value=Kept(input);source(input).inPlace()}
    launch{inputs.collect{input->if(used.value?.let{it.value!=input}==true)sources.invalidate()}}
    Pager(config,pagingSourceFactory=sources).flow.collect{send(it)}
}

/**
 * Room reads a list again from the place that is on screen, but counts that place from the pages it still holds. Once the
 * first pages were dropped, a change in the catalog threw a long list back to another place.
 */
internal fun <T:Any> PagingSource<Int,T>.inPlace():PagingSource<Int,T> =InPlacePagingSource(this)
private class InPlacePagingSource<T:Any>(private val room:PagingSource<Int,T>):PagingSource<Int,T>(){
    init{
        room.registerInvalidatedCallback(::invalidate)
        registerInvalidatedCallback(room::invalidate)
    }
    override val jumpingSupported get()=room.jumpingSupported
    override suspend fun load(params:LoadParams<Int>)=room.load(params)
    override fun getRefreshKey(state:PagingState<Int,T>):Int?=state.anchorPosition?.let{anchor->
        val dropped=if(state.config.enablePlaceholders)0 else state.pages.firstOrNull()?.itemsBefore?.coerceAtLeast(0) ?: 0
        (dropped+anchor-state.config.initialLoadSize/2).coerceAtLeast(0)
    }
}
