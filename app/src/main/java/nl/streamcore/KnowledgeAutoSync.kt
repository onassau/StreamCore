package nl.streamcore

import android.content.Context
import kotlinx.coroutines.*
import org.json.JSONArray
import java.util.UUID

/** One automatic delivery holds independent items of one source and kind. It is stored as an ordinary
 * request, so queueing, retries, trust and scope are exactly those of a manual synchronization. */
internal object KnowledgeBatch{
    private const val PREFIX="batch:"
    fun id(ids:List<String>):String{require(ids.size in 1..BundleWire.MAX_ITEMS);return PREFIX+JSONArray(ids)}
    fun ids(value:String):List<String>?=if(!value.startsWith(PREFIX))null else runCatching{
        val a=JSONArray(value.removePrefix(PREFIX));List(a.length()){a.getString(it)}.takeIf{it.size in 1..BundleWire.MAX_ITEMS}
    }.getOrNull()
}

/** Optional: shares every own match with the paired devices in bounded batches while StreamCore is on
 * screen. Received knowledge is not passed on, and a different identity on the receiver simply stays. */
internal object KnowledgeAutoSync{
    private const val MAX_OPEN=4
    private const val INTERVAL=15_000L
    private fun prefs(context:Context)=context.getSharedPreferences("knowledge_auto_v1",Context.MODE_PRIVATE)
    fun enabled(context:Context)=prefs(context).getBoolean("enabled",false)
    fun set(context:Context,value:Boolean){prefs(context).edit().putBoolean("enabled",value).apply()}

    suspend fun run(context:Context){
        while(currentCoroutineContext().isActive){
            if(enabled(context) && PriorityExecution.enabled(2))try{withContext(Dispatchers.IO){step(context)}}
            catch(e:CancellationException){throw e}catch(_:Exception){}
            delay(INTERVAL)
        }
    }
    private suspend fun step(context:Context){
        val md=MetadataCacheDb.get(context);val dao=md.knowledge()
        if(KnowledgeSelection(context).read()==null)return
        if(!prefs(context).getBoolean("collected",false) && !ProcessTrace.executionPaused.value){
            collect(md,CatalogDb.open(context),Store(context).sources().filter{it.enabled}.map{it.id})
            prefs(context).edit().putBoolean("collected",true).apply()
        }
        repeat(MAX_OPEN){
            val row=plan(dao,MAX_OPEN,System.currentTimeMillis()) ?: return
            if(KnowledgeSync.submit(context,row)!=SyncStart.PLANNED)return
        }
    }
    /** Finished batches are forgotten; at most [limit] wait, so an absent device cannot fill the queue. */
    internal suspend fun plan(dao:KnowledgeDao,limit:Int,now:Long):KnowledgeRequestRow?{
        var open=0
        for(row in dao.batches()){
            val states=dao.peers(row.ref).mapNotNull{runCatching{PeerSyncState.valueOf(it.state)}.getOrNull()}
            // The other device must be updated first; offer it again the next time StreamCore opens.
            if(PeerSyncState.FAILED in states){dao.requestState(row.ref,"PLANNED",now);open++}
            else if(states.isNotEmpty() && states.none{it.pending}){dao.removeRequest(row.ref);dao.clearPeers(row.ref)} else open++
        }
        if(open>=limit)return null
        val first=dao.firstChange() ?: return null
        val ids=dao.changes(first.kind,first.source,BundleWire.MAX_ITEMS).map{it.id}
        val row=KnowledgeRequestRow(UUID.randomUUID().toString(),first.kind,first.source,KnowledgeBatch.id(ids),now,now,"PLANNED")
        // Request first: a stop in between repeats a harmless batch, but never loses one.
        dao.putRequest(row);dao.removeChanges(first.kind,first.source,ids)
        return row
    }
    /** Matches from before this option was switched on. A match row has no locator, so its key is
     * recomputed from the visible catalog. */
    internal suspend fun collect(md:MetadataCacheDb,db:CatalogDb,sources:List<String>){
        val known=md.cache().matchKeys().toHashSet()
        if(known.isEmpty())return
        for(source in sources)for(kind in listOf("MOVIE","SERIES")){
            var after=""
            while(true){
                currentCoroutineContext().ensureActive()
                val page=db.catalog().knowledgeRows(source,kind,after,1000)
                val rows=page.filter{r->val m=MetadataFilterIdentity(r.source,r.id,r.title,r.kind,r.releaseDate);metadataLanguages.keys.any{m.key(it) in known}}
                if(rows.isNotEmpty())md.knowledge().putChanges(rows.map{KnowledgeChangeRow(kind,source,it.id,0L)})
                if(page.size<1000)break
                after=page.last().id
                yield()
            }
        }
    }
}
