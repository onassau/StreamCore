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
        catch(_:CatalogMovedException){LoadResult.Invalid()}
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
        val key=Key(scope.copy(after=null,before=Long.MAX_VALUE,metadataKeys=null,watchTokens="",searchAliasKeys=KeyList.NONE),country,category)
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


/** The catalog was replaced between two pages of one list; the list starts again on the new one. */
internal class CatalogMovedException:Exception()

/**
 * One list, for as long as its [CatalogWindowPagingSource] lives. The first page is asked for by itself, so that it is there
 * soon. The second page brings the places of all titles in their order; every later page then only reads its own titles,
 * where each page used to sort the whole catalog again.
 */
internal class PhysicalPages(private val db:CatalogDb,scope:CatalogBrowseScope,navCountry:String?,navCategory:String?){
    private val selection=CatalogSelection(scope,navCountry,navCategory)
    private var places:LongArray?=null
    fun read(offset:Int,limit:Int):List<VisibleCatalog> = db.readCatalog{
        val part=if(offset==0 && places==null)places(limit) else all().let{all->
            if(offset>=all.size)LongArray(0) else all.copyOfRange(offset,minOf(all.size,offset+limit))
        }
        titles(part)
    }
    private fun CatalogReader.places(limit:Int?):LongArray{
        val rules=rows(selection.rulesSql,selection.args){cursor->buildSet{while(cursor.moveToNext())add(cursor.getString(0))}}
        return rows(selection.placesSql(rules,limit!=null),selection.args+("limit" to limit),windowBytes=if(limit==null)PLACES_WINDOW_BYTES else 0L){cursor->
            // Counting first would run the whole query once more.
            var found=LongArray(limit ?: 4096);var size=0
            while(cursor.moveToNext()){if(size==found.size)found=found.copyOf(size*2);found[size++]=cursor.getLong(0)}
            found.copyOf(size)
        }
    }
    @Synchronized private fun CatalogReader.all():LongArray=places ?: places(null).also{places=it}
    private fun CatalogReader.titles(part:LongArray):List<VisibleCatalog>{
        if(part.isEmpty())return emptyList()
        val found=HashMap<Long,VisibleCatalog>()
        rows(TITLES_SQL,mapOf("places" to part.toList())){cursor->
            while(cursor.moveToNext())found[cursor.getLong(20)]=decodeCatalogRow(cursor)
        }
        return part.map{found[it] ?: throw CatalogMovedException()}
    }
    private companion object{
        /** Room for the places of some 300,000 titles; more than fits is read in parts. */
        const val PLACES_WINDOW_BYTES=8L*1024*1024
        const val TITLES_SQL="SELECT c.source,c.generation,c.id,c.kind,c.title,c.category,c.epgId,c.seriesId,c.season,c.episode,c.hls,c.sealed,c.providerOrder,c.providerAdded,c.releaseDate,s.firstSeen,c.normalizedTitle,c.releaseYear,c.identityTitle,c.changeToken,c.rowid FROM catalog c INNER JOIN active_catalog a ON a.source=c.source AND a.kind=c.kind AND a.generation=c.generation LEFT JOIN catalog_seen s ON s.source=c.source AND s.id=c.id WHERE c.rowid IN (:places)"
    }
}

/**
 * Reads the titles after what a list has loaded, for work in advance. Loading them into the list itself would keep
 * hundreds of cards in memory and move the list. It uses the places that the list already has, so it only reads titles.
 */
internal class CatalogAhead{
    private data class End(val pages:PhysicalPages,val title:String,val next:Int)
    private val ends=ArrayDeque<End>()
    /** A page of the list ends with [title]; the title after it has place [next]. */
    @Synchronized fun loaded(pages:PhysicalPages,title:String,next:Int){ends.addLast(End(pages,title,next));while(ends.size>32)ends.removeFirst()}
    fun after(title:String,count:Int):List<VisibleCatalog>{
        val end=synchronized(this){ends.lastOrNull{it.title==title}} ?: return emptyList()
        return try{end.pages.read(end.next,count)}catch(_:CatalogMovedException){emptyList()}
    }
}
/** One page by itself, straight from the committed records. */
internal fun CatalogDb.readPhysicalWindow(scope:CatalogBrowseScope,navCountry:String?,navCategory:String?,offset:Int,limit:Int):List<VisibleCatalog> =
    PhysicalPages(this,scope,navCountry,navCategory).read(offset,limit)

/**
 * SQLiteCursor runs the complete query again for every window it fills. The default window of 2 MB
 * meant some twenty full sorts for 100,000 titles. Pages of this larger window are only used as needed.
 */
private val RAIL_WINDOW_BYTES=(if(android.os.Process.is64Bit())128L else 32L)*1024*1024
private val railReadLane=Dispatchers.IO.limitedParallelism(1)

internal suspend fun CatalogDb.readRailProjection(scope:CatalogBrowseScope,session:String,sourceScope:String,bundled:Boolean):List<RailProjectionRow> =
    withContext(railReadLane){
        val selection=CatalogSelection(scope)
        val args=selection.args+mapOf("session" to session,"sourceScope" to sourceScope)
        cancellableCatalogRead{signal->readCatalog{
            val rules=rows(selection.rulesSql,selection.args,signal){cursor->buildSet{while(cursor.moveToNext())add(cursor.getString(0))}}
            rows(selection.railsSql(rules,bundled),args,signal,RAIL_WINDOW_BYTES){cursor->
                // Sources, generations, categories and bundles repeat for many titles; keep one copy of each.
                val shared=HashMap<String,String>();val bundles=HashMap<String,String>();val singles=HashMap<String,String>()
                fun common(i:Int)=cursor.getString(i).let{value->shared.getOrPut(value){value}}
                buildList{
                    while(cursor.moveToNext()){
                        val source=common(0);val id=cursor.getString(2)
                        val key=if(cursor.isNull(6))singles.getOrPut(source){"s:"+sqlHex(source)+":"}+sqlHex(id)
                            else cursor.getString(6).let{logical->bundles.getOrPut(logical){"g:$logical"}}
                        add(RailProjectionRow(source,common(1),id,cursor.getString(3),common(4),if(cursor.isNull(5))null else cursor.getLong(5),key,cursor.getInt(7)!=0,
                            if(cursor.isNull(8))null else cursor.getLong(8),if(cursor.isNull(9))null else cursor.getInt(9)))
                    }
                }
            }
        }}
    }
/** What SQLite's hex() makes of a text. */
internal fun sqlHex(value:String):String{
    val bytes=value.toByteArray(Charsets.UTF_8);val out=CharArray(bytes.size*2)
    for(i in bytes.indices){val b=bytes[i].toInt() and 255;out[2*i]="0123456789ABCDEF"[b ushr 4];out[2*i+1]="0123456789ABCDEF"[b and 15]}
    return String(out)
}

internal suspend fun CatalogDb.readRailCard(row:CatalogRailRow,kind:MediaKind):VisibleCatalog?=withContext(catalogReadLane){
    cancellableCatalogRead{signal->
        readCatalog{rows(RAIL_CARD_SQL,mapOf("source" to row.source,"kind" to kind.name,"generation" to row.generation,"id" to row.id),signal){cursor->if(cursor.moveToNext())decodeCatalogRow(cursor) else null}}
    }
}

private suspend fun <T> cancellableCatalogRead(read:(CancellationSignal)->T):T=suspendCancellableCoroutine{continuation->
    val signal=CancellationSignal()
    continuation.invokeOnCancellation{signal.cancel()}
    continuation.resumeWith(runCatching{read(signal)})
}

private fun decodeCatalogRow(cursor:Cursor):VisibleCatalog{
    fun str(i:Int)=cursor.getString(i)
    fun long(i:Int)=if(cursor.isNull(i))null else cursor.getLong(i)
    return VisibleCatalog(str(0),str(1),str(2),str(3),str(4),str(5),str(6),str(7),
        cursor.getInt(8),cursor.getInt(9),cursor.getInt(10)!=0,cursor.getBlob(11),long(12),long(13),long(14),long(15),
        str(16),if(cursor.isNull(17))null else cursor.getInt(17),str(18),if(cursor.isNull(19))null else str(19))
}

private val namedParameter=Regex(":([A-Za-z][A-Za-z0-9_]*)")
/** One connection for one reader at a time. Without [direct] it goes through Room, for a database that lives in memory. */
internal class CatalogReader(private val db:CatalogDb,internal val direct:SQLiteDatabase?){
    fun <T> rows(template:String,args:Map<String,Any?>,signal:CancellationSignal?=null,windowBytes:Long=0L,decode:(Cursor)->T):T{
        val bind=mutableListOf<Any?>()
        val sql=namedParameter.replace(template){match->
            val name=match.groupValues[1]
            check(args.containsKey(name))
            val value=args[name]
            if(value is List<*>){
                if(value.isEmpty())"SELECT NULL WHERE 0" else{
                    bind.addAll(value);value.joinToString(","){"?"}
                }
            }else{bind.add(if(value is KeyList)value.bytes else value);"?"}
        }
        if(direct==null){
            val query=SimpleSQLiteQuery(sql,bind.toTypedArray())
            val room=db.openHelper.readableDatabase
            return (if(signal==null)room.query(query) else room.query(query,signal)).use(decode)
        }
        return direct.rawQueryWithFactory({_,driver,table,query->
            bind.forEachIndexed{i,v->when(v){
                null->query.bindNull(i+1)
                is Number->query.bindLong(i+1,v.toLong())
                is String->query.bindString(i+1,v)
                is ByteArray->query.bindBlob(i+1,v)
                else->error("Unsupported catalog query parameter")
            }}
            SQLiteCursor(driver,table,query).apply{if(windowBytes>0)window=CursorWindow("catalog",windowBytes)}
        },sql,emptyArray<String>(),"",signal).use(decode)
    }
}

/**
 * Independent read-only connections avoid the Room/SupportSQLite primary connection pool, including its transaction affinity
 * on Android 10. Only the active committed snapshot is queried. Opening one reads the whole schema again, so the few that are
 * needed at the same time stay open for the next card or page.
 */
internal class CatalogReaders{
    private val idle=ArrayDeque<SQLiteDatabase>()
    private var closed=false
    fun <T> use(db:CatalogDb,read:CatalogReader.()->T):T{
        // In-memory databases are only used by test fixtures and cannot have a second file handle.
        val path=db.openHelper.readableDatabase.path.orEmpty()
        if(path.isBlank() || path==":memory:")return CatalogReader(db,null).read()
        val reader=synchronized(this){idle.removeLastOrNull()} ?:
            SQLiteDatabase.openDatabase(path,null,SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS)
        var healthy=false
        try{
            return CatalogReader(db,reader).read().also{healthy=true}
        }finally{
            val kept=healthy && synchronized(this){(!closed && idle.size<MAX_IDLE).also{if(it)idle.addLast(reader)}}
            if(!kept)reader.close()
        }
    }
    fun close(){val open=synchronized(this){closed=true;idle.toList().also{idle.clear()}};open.forEach{it.close()}}
    private companion object{const val MAX_IDLE=3}
}
private fun <T> CatalogDb.readCatalog(read:CatalogReader.()->T):T=readers.use(this,read)
