package nl.streamcore

import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.paging.cachedIn
import androidx.room.InvalidationTracker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext

// Physical SQL executes on its own bounded lane, not the queued Room coroutine executor.
private val catalogReadLane=Dispatchers.IO.limitedParallelism(2)

/** Count-free paging. Only publication/eligibility changes invalidate the reader; staged import rows
 * and metadata/index writes must never restart an active physical page. */
internal class CatalogWindowPagingSource(
    private val db:CatalogDb,
    favorites:Boolean,
    manual:Boolean,
    private val window:(offset:Int,limit:Int)->List<Media>
):PagingSource<Int,Media>(){
    private var registered=false
    private val tables=buildList{
        addAll(listOf("active_catalog","catalog_seen","visibility_rules","group_regions","country_overrides"))
        if(favorites)add("personal_library_entries")
        if(manual)add("manual_order")
    }
    private val observer=object:InvalidationTracker.Observer(*tables.toTypedArray()){
        override fun onInvalidated(tables:Set<String>){invalidate()}
    }
    override suspend fun load(params:LoadParams<Int>):LoadResult<Int,Media> = withContext(catalogReadLane){
        try{
            // Weak observer is held strongly for the lifetime of this source; no permanent registration leak.
            if(!registered){db.invalidationTracker.addWeakObserver(observer);registered=true}
            if(invalid)return@withContext LoadResult.Invalid()
            val offset=params.key ?: 0
            val limit=params.loadSize
            val result=window(offset,limit+1)
            if(invalid)return@withContext LoadResult.Invalid()
            val rows=result.take(limit)
            LoadResult.Page(data=rows,prevKey=if(offset==0)null else (offset-limit).coerceAtLeast(0),
                nextKey=if(result.size>limit)offset+rows.size else null)
        }catch(e:CancellationException){throw e}
        catch(e:Exception){LoadResult.Error(e)}
    }
    override fun getRefreshKey(state:PagingState<Int,Media>):Int?=
        state.anchorPosition?.let{state.closestPageToPosition(it)}?.let{page->
            page.prevKey?.plus(state.config.pageSize) ?: 0
        }
}

/** At most two exact-query pagers per category (baseline + explicit search). No cross-profile reuse. */
internal class CatalogPagerCache(private val parent:CoroutineScope){
    private data class Key(val scope:CatalogBrowseScope,val country:String?,val category:String?)
    private data class Entry(val key:Key,val job:Job,val inputs:MutableStateFlow<CatalogBrowseScope>,val flow:Flow<PagingData<Media>>)
    private val entries=mutableMapOf<Pair<MediaKind,Boolean>,Entry>()
    @OptIn(ExperimentalCoroutinesApi::class)
    fun get(scope:CatalogBrowseScope,country:String?,category:String?,create:(CatalogBrowseScope)->Flow<PagingData<Media>>):Flow<PagingData<Media>>{
        val slot=scope.kind to scope.search.isNotBlank()
        val key=Key(scope.copy(after=null,before=Long.MAX_VALUE,metadataKeys=null,watchTokens="",searchAliasKeys=""),country,category)
        val old=entries[slot]
        if(old?.key==key){old.inputs.value=scope;return old.flow}
        old?.job?.cancel()
        val job=SupervisorJob(parent.coroutineContext[Job])
        val inputs=MutableStateFlow(scope)
        val flow=inputs.flatMapLatest(create).cachedIn(CoroutineScope(parent.coroutineContext+job))
        entries[slot]=Entry(key,job,inputs,flow)
        return flow
    }
}
