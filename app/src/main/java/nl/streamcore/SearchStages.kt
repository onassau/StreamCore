package nl.streamcore

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch

/** Fixed anchors: an exact match in a secondary kind never displaces the category being browsed. */
internal fun searchOrder(tab:SearchKind):List<SearchKind>{
    val kinds=if(tab==SearchKind.CHANNEL)SearchKind.entries else listOf(SearchKind.MOVIE,SearchKind.SERIES,SearchKind.PERSON)
    return listOf(tab)+kinds.filter{it!=tab}
}
internal fun pendingSearch(query:String,tab:SearchKind)=SearchAnswer(query,searchOrder(tab).map{SearchGroup(it,0,0,emptyList(),pending=true)})

/** A people group and the index which owns its person references must be published together. */
internal data class SearchUpdate(val group:SearchGroup,val index:SearchIndex?=null)
internal fun SearchAnswer.updated(update:SearchUpdate)=copy(groups=groups.map{if(it.kind==update.group.kind)update.group else it})

/** Start only the active lane; after its first answer, secondary lanes progress independently.
 * A slow or broken lane never fails another one, and closing the query cancels all of them. */
internal fun searchStages(tab:SearchKind,lane:(SearchKind)->Flow<SearchUpdate>):Flow<SearchUpdate> = channelFlow{
    val primary=CompletableDeferred<Unit>()
    fun start(kind:SearchKind)=launch{
        var last:SearchUpdate?=null
        try{
            lane(kind).collect{update->
                send(update);last=update
                if(kind==tab)primary.complete(Unit)
            }
        }catch(e:CancellationException){throw e}
        catch(_:Exception){
            val previous=last
            send(SearchUpdate(previous?.group?.copy(pending=false,failed=true) ?: SearchGroup(kind,0,0,emptyList(),failed=true),previous?.index))
        }finally{if(kind==tab)primary.complete(Unit)}
    }
    start(tab)
    primary.await()
    for(kind in searchOrder(tab).drop(1))start(kind)
}

/** One result per actual presentation key in the SQL selection. Unlike the credits index,
 * unvalidated descriptions cannot add titles to this selection. The same cards and aliases are used on the full page. */
internal suspend fun catalogSearchGroup(query:String,kind:SearchKind,rows:List<CatalogRailRow>,
    documents:List<SearchAliasDocument> = emptyList(),known:Collection<KnownTitle> = emptyList()):SearchGroup{
    val question=SearchQuestion(query)
    if(!question.valid)return SearchGroup(kind,0,0,emptyList())
    val media=when(kind){SearchKind.MOVIE->MediaKind.MOVIE;SearchKind.SERIES->MediaKind.SERIES;else->MediaKind.TV}
    fun identity(row:CatalogRailRow)=MetadataFilterIdentity(row.source,row.id,row.title,media.name,row.releaseDate)
    val ids=rows.mapTo(hashSetOf(),::identity)
    val aliases=documents.filter{it.row.identity in ids}.groupBy{it.row}
    val records=known.filter{it.identity?.let(ids::contains)==true}.groupBy{it.identity}
    val scores=TitleRatings.state.value
    data class Rated(val hit:SearchHit.Title,val votes:Int)
    val grouped=linkedMapOf<String,Rated>()
    for((i,row) in rows.withIndex()){
        if(i%256==0)currentCoroutineContext().ensureActive()
        val id=identity(row)
        val name=if(media==MediaKind.TV)stripMediaTitleTags(row.title).ifBlank{row.title} else mediaIdentity(media.name,row.title,row.releaseDate).title
        val names=aliases[SearchAliasRow(id,row.year)].orEmpty().flatMap{it.normalizedTitles}
        val own=question.fit(name)
        val other=names.maxByOrNull{question.fit(it)}
        val fit=maxOf(Fit.INSIDE,own,other?.let(question::fit) ?: 0)
        val recordsForRow=records[id].orEmpty()
        val votes=recordsForRow.maxOfOrNull{scores.score(it.key,it.rating,it.votes).votes ?: 0} ?: 0
        val also=other?.takeIf{question.fit(it)>own}?.let{alias->recordsForRow.firstOrNull{SearchNormalizer.normalize(it.title)==alias}?.title ?: alias}
        val hit=SearchHit.Title(kind,row,name,row.year,also,fit)
        val old=grouped[row.presentationKey]
        if(old==null || fit>old.hit.fit || fit==old.hit.fit && votes>old.votes)grouped[row.presentationKey]=Rated(hit,votes)
    }
    val order=compareByDescending<Rated>{it.hit.fit}.thenByDescending{it.votes}.thenBy{it.hit.name.length}.thenBy{it.hit.name}.thenByDescending{it.hit.year ?: 0}
    val heap=java.util.PriorityQueue(SearchIndex.LIMIT+1,order.reversed())
    for(rated in grouped.values){
        if(heap.size<SearchIndex.LIMIT)heap.add(rated)
        else if(order.compare(rated,heap.peek())<0){heap.poll();heap.add(rated)}
    }
    val best=heap.sortedWith(order)
    return SearchGroup(kind,best.firstOrNull()?.hit?.fit ?: 0,grouped.size,best.map{it.hit})
}
