package nl.streamcore

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

import kotlinx.coroutines.isActive
import kotlinx.coroutines.currentCoroutineContext

private val optionalCatalogReads=Mutex()

/** Representative keeps its physical key when a positive grouping appears or disappears. */
internal fun seamlessPhysicalKey(m:Media)="s:"+stableId(m.source,m.id,m.kind.name)

/** Full eligible group size is queried for the loaded title buckets, not inferred from loaded rows. */
internal data class CardVisibility(val fraction:Double,val centerDistance:Double)
internal fun cardVisibility(offset:Int,size:Int,start:Int,end:Int):CardVisibility?{
    if(size<=0 || end<=start)return null
    val overlap=(minOf(offset.toLong()+size,end.toLong())-maxOf(offset.toLong(),start.toLong())).coerceAtLeast(0)
    if(overlap==0L)return null
    return CardVisibility(overlap.toDouble()/size,kotlin.math.abs(offset+size/2.0-(start+end)/2.0))
}
internal fun visibleCardScores(list:LazyListState,grid:LazyGridState,layout:CatalogLayout):Map<String,CardVisibility>{
    return if(layout==CatalogLayout.GRID){
        val info=grid.layoutInfo
        info.visibleItemsInfo.mapNotNull{item->
            val key=item.key as? String ?: return@mapNotNull null
            cardVisibility(item.offset.y,item.size.height,info.viewportStartOffset,info.viewportEndOffset)?.let{key to it}
        }.toMap()
    }else{
        val info=list.layoutInfo
        info.visibleItemsInfo.mapNotNull{item->
            val key=item.key as? String ?: return@mapNotNull null
            cardVisibility(item.offset,item.size,info.viewportStartOffset,info.viewportEndOffset)?.let{key to it}
        }.toMap()
    }
}

/** Choose a visible representative only when membership changes; ordinary scrolling never reorders cards. */
internal fun projectSeamless(rows:List<Media>,members:List<SeamlessMember>,
    visibility:Map<String,CardVisibility> = emptyMap(),previous:List<PresentedCard> = emptyList()):List<PresentedCard>{
    val links=members.associateBy{it.source to it.id}
    val groups=linkedMapOf<String,MutableList<Pair<Int,Media>>>()
    for((i,m) in rows.withIndex()){
        val link=links[m.source to m.id]
        val key=link?.presentationKey ?: seamlessPhysicalKey(m)
        groups.getOrPut(key){mutableListOf()}.add(i to m)
    }
    val previousGroups=previous.mapNotNull{card->card.groupKey?.let{it to card}}.toMap()
    return groups.map{(key,items)->
        val old=previousGroups[key]
        val keys=items.map{seamlessPhysicalKey(it.second)}
        val unchanged=old!=null && keys.toSet()==old.memberKeys.toSet()
        val retained=if(unchanged)items.firstOrNull{seamlessPhysicalKey(it.second)==old?.media?.catalogKey()} else null
        val prominent=items.filter{visibility.containsKey(seamlessPhysicalKey(it.second))}.minWithOrNull(
            compareByDescending<Pair<Int,Media>>{visibility.getValue(seamlessPhysicalKey(it.second)).fraction}
                .thenBy{visibility.getValue(seamlessPhysicalKey(it.second)).centerDistance}.thenBy{it.first})
        val (i,m)=retained ?: prominent ?: items.first()
        val link=links[m.source to m.id]
        PresentedCard(m.copy(presentationKey=seamlessPhysicalKey(m),variantCount=link?.variantCount ?: 1),
            i,items.last().first,keys,key.takeIf{link!=null})
    }.sortedBy{it.physicalIndex}
}

@Composable internal fun rememberSeamlessProjection(media:LazyPagingItems<Media>,dao:CatalogDao,
    scope:CatalogBrowseScope,session:String,sourceScope:String,
    list:LazyListState,grid:LazyGridState,layout:CatalogLayout,large:Boolean=false,enabled:Boolean=true):List<PresentedCard>{
    val rows=media.itemSnapshotList.items
    if(!enabled)return remember(rows){projectSeamless(rows,emptyList())}
    val ids=remember(rows){rows.map{it.id}.distinct()}
    val titles=remember(rows){rows.map{it.identity().key}.distinct()}
    val c=scope.choice
    // Fail closed on new window/query/session. No previous membership reused after invalidation.
    val links by key(scope,ids,titles,session,sourceScope){
        remember(scope,ids,titles,session,sourceScope){
            if(ids.isEmpty() || titles.isEmpty() || scope.sources.isEmpty() ||
                ids.size+titles.size+scope.sources.size+c.excludedRegions.size>950)flowOf(emptyList())
            else dao.seamlessMembers(scope.sources,scope.kind.name,c.group,scope.search,c.favorites,
                c.excludedRegions.sorted(),c.groupRegion,c.yearFrom,c.yearTo,scope.after,scope.before,
                metadataKeys=scope.metadataKeys,watchMode=scope.watchMode,watchTokens=scope.watchTokens,profile=scope.profile.id,searchAliasKeys=scope.searchAliasKeys,session=session,sourceScope=sourceScope,titles=titles,loadedIds=ids)
                .sampledCatalogSnapshot().catch{e->if(e is CancellationException)throw e;emit(emptyList())}
        }.collectAsState(initial=emptyList())
    }
    val languageRows by key(scope,ids,titles,session,sourceScope,large){
        remember(scope,ids,titles,session,sourceScope,large){
            if(!large || ids.isEmpty() || titles.isEmpty() || scope.sources.isEmpty() ||
                ids.size+titles.size+scope.sources.size+c.excludedRegions.size>950)flowOf(emptyList())
            else dao.seamlessLanguageRows(scope.sources,scope.kind.name,c.group,scope.search,c.favorites,
                c.excludedRegions.sorted(),c.groupRegion,c.yearFrom,c.yearTo,scope.after,scope.before,
                metadataKeys=scope.metadataKeys,watchMode=scope.watchMode,watchTokens=scope.watchTokens,profile=scope.profile.id,searchAliasKeys=scope.searchAliasKeys,session=session,sourceScope=sourceScope,titles=titles,loadedIds=ids)
                .sampledCatalogSnapshot().catch{e->if(e is CancellationException)throw e;emit(emptyList())}
        }.collectAsState(initial=emptyList())
    }
    val previous=remember(scope,session,sourceScope){PreviousCards()}
    // Sample the currently rendered viewport at a data change, not on every scroll frame.
    val result=remember(rows,links,scope,session,sourceScope){
        projectSeamless(rows,links,visibleCardScores(list,grid,layout),previous.value)
    }
    SideEffect{previous.value=result}
    val summarized=remember(result,languageRows){
        val summaries=variantLanguageSummaries(languageRows)
        result.map{card->
            val summary=card.groupKey?.let{summaries[it]}?.takeIf{it.first==card.media.variantCount}
            if(summary==null)card else card.copy(media=card.media.copy(variantLanguages=summary.second))
        }
    }
    val context=LocalContext.current.applicationContext
    val reviewRevision=if(scope.search.isBlank())0L else IdentityPublication.scopedChanges.collectAsState().value
    // Only attach independently reviewed possible peers that are already in the current
    // filtered search page. A candidate with multiple possible hosts remains separate.
    val anchors=remember(summarized,scope.search){if(scope.search.isBlank())emptyList() else
        summarized.filter{card->card.media.variantCount>1 && summarized.any{other->
            other.media.variantCount==1 && other.media.identity().key==card.media.identity().key
        }}.take(20)}
    var attached by remember(scope,session,summarized){mutableStateOf<Map<String,List<Media>>>(emptyMap())}
    LaunchedEffect(anchors,reviewRevision,scope,session,summarized){
        if(anchors.isEmpty()){attached=emptyMap();return@LaunchedEffect}
        delay(300)
        attached=try{withContext(Dispatchers.IO){
            val db=CatalogDb.open(context);val crypto=Store(context).catalogCrypto()
            val index=ProgressiveIdentityIndex(db,MetadataCacheDb.get(context),crypto){ResourcePreferences(context).posterMode()}
            val pairs=mutableListOf<Pair<String,Media>>()
            for(card in anchors){
                val peers=index.candidatesFor(card.media,scope.sources)
                if(peers.none{it.confidence in setOf(LocalVersionConfidence.CONFIRMED,LocalVersionConfidence.USER_CONFIRMED,LocalVersionConfidence.POSTER_CONFIRMED)})continue
                for(peer in peers.filter{it.confidence==LocalVersionConfidence.POSSIBLE && it.reviewAllowed}){
                    val candidate=summarized.firstOrNull{it.media.variantCount==1 && it.media.source==peer.media.source && it.media.id==peer.media.id} ?: continue
                    pairs+=card.media.catalogKey() to candidate.media
                }
            }
            pairs.groupBy{it.second.catalogKey()}.values.filter{it.size==1}.flatten().groupBy({it.first},{it.second})
        }}catch(e:CancellationException){throw e}catch(_:Exception){emptyMap()}
    }
    return remember(summarized,attached){
        if(attached.isEmpty())summarized else {
            val hidden=attached.values.flatten().map{it.catalogKey()}.toSet()
            summarized.filterNot{it.media.catalogKey() in hidden}.map{card->
                val suggestions=attached[card.media.catalogKey()].orEmpty()
                if(suggestions.isEmpty())card else card.copy(suggestions=suggestions,accessIndex=maxOf(card.accessIndex,
                    summarized.filter{it.media.catalogKey() in suggestions.map{m->m.catalogKey()}}.maxOfOrNull{it.accessIndex} ?: card.accessIndex))
            }
        }
    }
}

/** Observe only one query per interval rather than rerunning SQL for every individual index write. */
internal fun <T> Flow<T>.sampledCatalogSnapshot(interval:Long=5000L):Flow<T> = flow{
    delay(350)
    while(currentCoroutineContext().isActive){
        if(!IdentityBackground.browseLoading)emit(optionalCatalogReads.withLock{this@sampledCatalogSnapshot.first()})
        delay(interval)
    }
}.distinctUntilChanged()

/** Independent, lifecycle-bound snapshot; at most one expensive count at a time, never gates paging. */
@Composable internal fun rememberSeamlessCount(dao:CatalogDao,scope:CatalogBrowseScope,session:String,
    sourceScope:String,active:Boolean,scrolling:()->Boolean):Int?{
    var value by remember(scope,session,sourceScope,active){mutableStateOf<Int?>(null)}
    val currentScrolling by rememberUpdatedState(scrolling)
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(dao,scope,session,sourceScope,active,lifecycle){
        if(!active || scope.sources.isEmpty())return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED){
            // Physical browsing is primary; global grouped totals can arrive later.
            delay(2500)
            while(isActive){
                if(!currentScrolling() && !IdentityBackground.browseLoading){
                    val c=scope.choice
                    try{
                        value=optionalCatalogReads.withLock{dao.groupedCount(scope.sources,scope.kind.name,c.group,scope.search,c.favorites,
                            c.excludedRegions.sorted(),c.groupRegion,c.yearFrom,c.yearTo,scope.after,scope.before,
                            metadataKeys=scope.metadataKeys,watchMode=scope.watchMode,watchTokens=scope.watchTokens,profile=scope.profile.id,searchAliasKeys=scope.searchAliasKeys,session=session,sourceScope=sourceScope).first()}
                    }catch(e:CancellationException){throw e}
                    catch(_:Exception){/* keep last successful snapshot for this query only */}
                }
                delay(30000)
            }
        }
    }
    return value
}

/** Map a removed representative to a surviving physical member or the same validated group. */
internal fun seamlessAnchorIndex(previous:List<PresentedCard>,next:List<PresentedCard>,anchor:String):Int?{
    val direct=next.indexOfFirst{it.media.catalogKey()==anchor}
    if(direct>=0)return direct
    val old=previous.firstOrNull{it.media.catalogKey()==anchor} ?: return null
    val index=next.indexOfFirst{anchor in it.memberKeys ||
        old.memberKeys.any{key->key in it.memberKeys} ||
        (old.groupKey!=null && old.groupKey==it.groupKey)}
    return index.takeIf{it>=0}
}

internal data class CatalogReturnAnchor(val key:String?,val index:Int,val offset:Int,val layout:CatalogLayout,val previous:List<PresentedCard>)
internal fun resolveReturnAnchor(anchor:CatalogReturnAnchor,projection:List<PresentedCard>?,rows:List<Media>,size:Int):Int{
    val match=anchor.key?.let{key->
        if(projection!=null)seamlessAnchorIndex(anchor.previous,projection,key)
        else rows.indexOfFirst{it.catalogKey()==key}.takeIf{it>=0}
    }
    return (match ?: anchor.index).coerceIn(0,(size-1).coerceAtLeast(0))
}

private class PreviousCards(var value:List<PresentedCard> = emptyList())

@Composable internal fun SeamlessAnchors(cards:List<PresentedCard>,list:LazyListState,grid:LazyGridState,layout:CatalogLayout){
    val previous=remember(layout){PreviousCards()}
    // Stable keys handle ordinary moves. When idle, repair the exceptional removed anchor.
    SideEffect{
        val old=previous.value
        if(old!==cards && old.isNotEmpty() && cards.isNotEmpty()){
            val isGrid=layout==CatalogLayout.GRID
            val scrolling=if(isGrid)grid.isScrollInProgress else list.isScrollInProgress
            val index=if(isGrid)grid.firstVisibleItemIndex else list.firstVisibleItemIndex
            val offset=if(isGrid)grid.firstVisibleItemScrollOffset else list.firstVisibleItemScrollOffset
            val anchor=if(isGrid)grid.layoutInfo.visibleItemsInfo.firstOrNull{it.index==index}?.key as? String
                else list.layoutInfo.visibleItemsInfo.firstOrNull{it.index==index}?.key as? String
            if(!scrolling && anchor!=null && cards.none{it.media.catalogKey()==anchor}){
                seamlessAnchorIndex(old,cards,anchor)?.let{next->
                    if(isGrid)grid.requestScrollToItem(next,offset) else list.requestScrollToItem(next,offset)
                }
            }
        }
        if(old!==cards)previous.value=cards
    }
}

/** Existing eligible rows remain rendered during refresh in the fourth mode. */
@Composable internal fun CatalogRefreshFrame(count:Int,refresh:LoadState,preserve:Boolean,retry:()->Unit,
    empty:@Composable ()->Unit,loading:@Composable ()->Unit={LinearProgressIndicator(Modifier.fillMaxWidth())},content:@Composable ()->Unit){
    Box(Modifier.fillMaxSize()){
        when{
            refresh is LoadState.Loading && (!preserve || count==0)->loading()
            refresh is LoadState.Error && (!preserve || count==0)->TextButton(onClick=retry){Text("Laden mislukt · opnieuw proberen")}
            count==0->empty()
            else->{
                content()
                if(preserve && refresh is LoadState.Loading)LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
                if(preserve && refresh is LoadState.Error)Surface(Modifier.align(Alignment.TopCenter)){
                    TextButton(onClick=retry){Text("Vernieuwen mislukt · opnieuw proberen")}
                }
            }
        }
    }
}

/** No partial language breakdown when a result limit truncates a group. */
internal fun variantLanguageSummaries(rows:List<SeamlessLanguageRow>):Map<String,Pair<Int,List<String>>> =
    rows.take(2000).groupBy{it.presentationKey}.mapNotNull{(key,group)->
        val count=group.first().variantCount
        if(count!=group.size || group.any{it.variantCount!=count})null
        else key to (count to group.flatMap{providerVariantLabels(it.title,it.category)}.distinct()
            .sortedWith(compareBy<String>{if(it=="Multi")0 else if(it=="Onbekend")2 else 1}.thenBy{it}))
    }.toMap()
internal fun variantSummary(media:Media,large:Boolean):String=
    "${media.variantCount} versies"+if(large && media.variantLanguages.isNotEmpty())": "+media.variantLanguages.joinToString(", ") else ""
