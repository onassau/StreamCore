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

/**
 * A list that is on screen is changed, never built again. This is what the user asked for: kind, sources, search and filters.
 * Everything that the app works out itself while metadata arrives (titles found under another name, resolved filters, the
 * current minute) stays out, so none of it is a reason to start the list over.
 */
internal fun CatalogBrowseScope.request()=copy(after=null,before=Long.MAX_VALUE,metadataKeys=null,watchTokens="",searchAliasKeys="")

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
}
internal const val BUNDLE_RECHECK_MS=4_000L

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
        if(media==null)media=vm.railMedia(row,kind)?.also{known.put(row,it)}
        resolved=true
    }
    return remember(media,row){media?.inBundle(row)} to resolved
}

private val appear:FiniteAnimationSpec<Float> =tween(220)
private val move:FiniteAnimationSpec<IntOffset> =tween(260)
private val vanish:FiniteAnimationSpec<Float> =tween(180)
/** Cards that come, go or move do so quietly; the same everywhere in the catalog. */
internal fun LazyItemScope.quietly(modifier:Modifier=Modifier):Modifier=with(this){modifier.animateItem(appear,move,vanish)}
internal fun LazyGridItemScope.quietly(modifier:Modifier=Modifier):Modifier=with(this){modifier.animateItem(appear,move,vanish)}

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
