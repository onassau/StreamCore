package nl.streamcore

import androidx.paging.compose.LazyPagingItems

/** Only the bounded physical paging window is projected. No title-only grouping. */
internal data class PresentedCard(val media:Media,val physicalIndex:Int,val accessIndex:Int,
    val memberKeys:List<String> = emptyList(),val groupKey:String?=null,val suggestions:List<Media> = emptyList())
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
