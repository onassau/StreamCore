package nl.streamcore

import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.paging.cachedIn
import androidx.room.InvalidationTracker
import androidx.sqlite.db.SimpleSQLiteQuery
import android.database.Cursor
import android.database.CursorWindow
import android.os.CancellationSignal
import kotlinx.coroutines.suspendCancellableCoroutine
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteCursor
import java.lang.ref.WeakReference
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
    private val observer=PhysicalObserver(db.invalidationTracker,tables.toTypedArray(),this)
    init{
        registerInvalidatedCallback{db.queryExecutor.execute{db.invalidationTracker.removeObserver(observer)}}
    }
    override suspend fun load(params:LoadParams<Int>):LoadResult<Int,Media> = withContext(catalogReadLane){
        try{
            // Public Room observer; unregister on invalidation. Registration precedes the snapshot.
            if(!registered){db.invalidationTracker.addObserver(observer);registered=true
                if(invalid)db.invalidationTracker.removeObserver(observer)
            }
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

private class PhysicalObserver(private val tracker:InvalidationTracker,tables:Array<String>,source:CatalogWindowPagingSource):
    InvalidationTracker.Observer(tables){
    private val target=WeakReference(source)
    override fun onInvalidated(tables:Set<String>){
        val source=target.get()
        if(source==null)tracker.removeObserver(this) else source.invalidate()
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


/** Read committed physical records via the framework WAL reader, not Room's coroutine
 * transaction connection. The exact SQL is also compiled/validated in CatalogDao. */
internal fun CatalogDb.readPhysicalWindow(scope:CatalogBrowseScope,navCountry:String?,navCategory:String?,offset:Int,limit:Int):List<VisibleCatalog>{
    val c=scope.choice
    val args=mapOf<String,Any?>(
        "sources" to scope.sources,"kind" to scope.kind.name,"groupName" to c.group,
        "search" to scope.search,"onlyFavorites" to if(c.favorites)1 else 0,"sort" to c.sort.query,
        "excludedRegions" to c.excludedRegions.sorted(),"groupRegion" to c.groupRegion,
        "yearFrom" to c.yearFrom.takeIf{scope.kind!=MediaKind.TV},"yearTo" to c.yearTo.takeIf{scope.kind!=MediaKind.TV},
        "addedAfter" to scope.after,"addedBefore" to scope.before,"normalizedSearch" to SearchNormalizer.normalize(scope.search),
        "metadataKeys" to scope.metadataKeys,"navCountry" to navCountry,"navCategory" to navCategory,
        "watchMode" to scope.watchMode,"watchTokens" to scope.watchTokens,"profile" to scope.profile.id,
        "queryTerms" to SearchNormalizer.encodedTerms(scope.search),"searchAliasKeys" to scope.searchAliasKeys,
        "limit" to limit,"offset" to offset)
    return readCatalogQuery(if(c.sort==BrowseSort.MANUAL)MANUAL_WINDOW_SQL else PHYSICAL_WINDOW_SQL,args,null,decode=::decodeCatalogRows)
}

/**
 * SQLiteCursor runs the complete query again for every window it fills. The default window of 2 MB
 * meant some twenty full sorts for 100,000 titles. Pages of this larger window are only used as needed.
 */
private val RAIL_WINDOW_BYTES=(if(android.os.Process.is64Bit())128L else 32L)*1024*1024
private val railReadLane=Dispatchers.IO.limitedParallelism(1)

internal suspend fun CatalogDb.readRailProjection(scope:CatalogBrowseScope,session:String,sourceScope:String,bundled:Boolean):List<RailProjectionRow> =
    withContext(railReadLane){
        val c=scope.choice
        val args=mapOf<String,Any?>(
            "sources" to scope.sources,"kind" to scope.kind.name,"groupName" to c.group,
            "search" to scope.search,"onlyFavorites" to if(c.favorites)1 else 0,"sort" to c.sort.query,
            "excludedRegions" to c.excludedRegions.sorted(),"groupRegion" to c.groupRegion,
            "yearFrom" to c.yearFrom,"yearTo" to c.yearTo,"addedAfter" to scope.after,"addedBefore" to scope.before,
            "normalizedSearch" to SearchNormalizer.normalize(scope.search),"metadataKeys" to scope.metadataKeys,
            "watchMode" to scope.watchMode,"watchTokens" to scope.watchTokens,"profile" to scope.profile.id,
            "queryTerms" to SearchNormalizer.encodedTerms(scope.search),"searchAliasKeys" to scope.searchAliasKeys,
            "session" to session,"sourceScope" to sourceScope,"bundled" to if(bundled)1 else 0)
        cancellableCatalogRead{signal->readCatalogQuery(RAIL_PROJECTION_SQL,args,signal,RAIL_WINDOW_BYTES){cursor->
            // Sources, generations and categories repeat for every title; keep one copy of each.
            val shared=HashMap<String,String>()
            fun common(i:Int)=cursor.getString(i).let{value->shared.getOrPut(value){value}}
            buildList{
                while(cursor.moveToNext())add(RailProjectionRow(common(0),common(1),cursor.getString(2),
                    cursor.getString(3),common(4),if(cursor.isNull(5))null else cursor.getLong(5),cursor.getString(6),cursor.getInt(7)!=0,
                    if(cursor.isNull(8))null else cursor.getLong(8),if(cursor.isNull(9))null else cursor.getInt(9)))
            }
        }}
    }

internal suspend fun CatalogDb.readRailCard(row:CatalogRailRow,kind:MediaKind):VisibleCatalog?=withContext(catalogReadLane){
    cancellableCatalogRead{signal->
        readCatalogQuery(RAIL_CARD_SQL,mapOf("source" to row.source,"kind" to kind.name,"generation" to row.generation,"id" to row.id),signal,decode=::decodeCatalogRows).singleOrNull()
    }
}

private suspend fun <T> cancellableCatalogRead(read:(CancellationSignal)->T):T=suspendCancellableCoroutine{continuation->
    val signal=CancellationSignal()
    continuation.invokeOnCancellation{signal.cancel()}
    continuation.resumeWith(runCatching{read(signal)})
}

private fun decodeCatalogRows(cursor:Cursor):List<VisibleCatalog>{
    fun str(i:Int)=cursor.getString(i)
    fun long(i:Int)=if(cursor.isNull(i))null else cursor.getLong(i)
    return buildList{
        while(cursor.moveToNext())add(VisibleCatalog(str(0),str(1),str(2),str(3),str(4),str(5),str(6),str(7),
            cursor.getInt(8),cursor.getInt(9),cursor.getInt(10)!=0,cursor.getBlob(11),long(12),long(13),long(14),long(15),
            str(16),if(cursor.isNull(17))null else cursor.getInt(17),str(18),if(cursor.isNull(19))null else str(19)))
    }
}

private fun <T> CatalogDb.readCatalogQuery(template:String,args:Map<String,Any?>,signal:CancellationSignal?,windowBytes:Long=0L,decode:(Cursor)->T):T{
    val bind=mutableListOf<Any?>()
    val sql=Regex(":([A-Za-z][A-Za-z0-9_]*)").replace(template){match->
        val name=match.groupValues[1]
        check(args.containsKey(name))
        val value=args[name]
        if(value is List<*>){
            if(value.isEmpty())"SELECT NULL WHERE 0" else{
                bind.addAll(value);value.joinToString(","){"?"}
            }
        }else{bind.add(value);"?"}
    }
    // In-memory databases are only used by test fixtures and cannot have a second file handle.
    val path=openHelper.readableDatabase.path.orEmpty()
    if(path.isBlank() || path==":memory:"){
        val query=SimpleSQLiteQuery(sql,bind.toTypedArray())
        val db=openHelper.readableDatabase
        return (if(signal==null)db.query(query) else db.query(query,signal)).use(decode)
    }
    // An independent read-only connection avoids the Room/SupportSQLite primary connection pool,
    // including its transaction affinity on Android 10. Only the active committed snapshot is queried.
    return SQLiteDatabase.openDatabase(path,null,SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use{reader->
        reader.rawQueryWithFactory({_,driver,table,query->
            bind.forEachIndexed{i,v->when(v){
                null->query.bindNull(i+1)
                is Number->query.bindLong(i+1,v.toLong())
                is String->query.bindString(i+1,v)
                else->error("Unsupported catalog query parameter")
            }}
            SQLiteCursor(driver,table,query).apply{if(windowBytes>0)window=CursorWindow("catalog",windowBytes)}
        },sql,emptyArray<String>(),"",signal).use(decode)
    }

}
