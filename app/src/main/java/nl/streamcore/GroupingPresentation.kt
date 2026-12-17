package nl.streamcore

import androidx.compose.runtime.*
import androidx.paging.compose.LazyPagingItems

/** Only the bounded physical paging window is projected. No title-only grouping. */
internal data class PresentedCard(val media:Media,val physicalIndex:Int,val accessIndex:Int,
    val memberKeys:List<String> = emptyList(),val groupKey:String?=null)
internal fun projectLoaded(rows:List<Media>,published:List<PublishedMember>):List<PresentedCard>{
    val logical=published.associateBy{it.source to it.id}
    val groups=linkedMapOf<String,MutableList<Pair<Int,Media>>>()
    rows.forEachIndexed{i,m->
        val link=logical[m.source to m.id]
        val key=link?.let{"g:"+it.logicalId} ?: "s:"+stableId(m.source,m.id,m.kind.name)
        groups.getOrPut(key){mutableListOf()}.add(i to m)
    }
    return groups.map{(key,items)->
        val (i,m)=items.first()
        PresentedCard(m.copy(presentationKey=key,variantCount=items.size),i,items.last().first)
    }
}
@Composable internal fun rememberLiveProjection(media:LazyPagingItems<Media>,dao:ProgressiveIdentityDao,
    kind:MediaKind,sources:List<String>,session:String,scope:String,active:Boolean):List<PresentedCard>?{
    if(!active)return null
    val rows=media.itemSnapshotList.items
    val ids=remember(rows){rows.map{it.id}.distinct()}
    val links by key(kind,sources,ids,session,scope){
        remember(kind,sources,ids,session,scope){
            if(ids.isEmpty()||sources.isEmpty()||ids.size+sources.size>990)kotlinx.coroutines.flow.flowOf(emptyList())
            else dao.publishedMembers(kind.name,sources,ids,session,scope)
        }.collectAsState(initial=emptyList())
    }
    return remember(rows,links){projectLoaded(rows,links)}
}
internal fun presentedItem(media:LazyPagingItems<Media>,projection:List<PresentedCard>?,index:Int):Media?{
    if(projection==null)return if(index in 0 until media.itemCount)media[index] else null
    val entry=projection.getOrNull(index) ?: return null
    if(entry.physicalIndex !in 0 until media.itemCount || entry.accessIndex !in 0 until media.itemCount)return null
    val actual=media[entry.physicalIndex] ?: return null
    if(actual.source!=entry.media.source || actual.id!=entry.media.id)return null
    // Normal paging demand at the edge of a visible collapsed group, not a catalog sweep.
    if(entry.accessIndex!=entry.physicalIndex)media[entry.accessIndex]
    return entry.media
}
internal fun peekPresented(media:LazyPagingItems<Media>,projection:List<PresentedCard>?,index:Int):Media?=
    if(projection!=null)projection.getOrNull(index)?.media else index.takeIf{it in 0 until media.itemCount}?.let{media.peek(it)}
