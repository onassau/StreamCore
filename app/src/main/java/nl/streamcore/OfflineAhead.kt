package nl.streamcore

import android.content.Context
import androidx.work.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nl.streamcore.ipc.OfflineState
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** How many episodes that were not seen yet stay ready. */
internal const val AHEAD=3
private const val MAX_AHEAD=50

/**
 * A series that stays [AHEAD] episodes ahead of the one who watches. [clear]: what was watched since [since] goes.
 * [put]: what this rule placed. An episode that somebody removed by hand is known by it, and does not come back.
 */
internal data class AheadSeries(val profile:String,val source:String,val id:String,val title:String,val clear:Boolean,val since:Long,val put:Set<String> = emptySet()){
    fun same(m:Media)=source==m.source && id==m.id
    fun encode()=JSONObject().put("profile",profile).put("source",source).put("id",id).put("title",title).put("clear",clear).put("since",since).put("put",JSONArray(put.toList()))
    companion object{
        fun decode(o:JSONObject)=AheadSeries(o.getString("profile"),o.getString("source"),o.getString("id"),o.getString("title"),o.getBoolean("clear"),o.getLong("since"),o.getJSONArray("put").let{a->(0 until a.length()).map(a::getString).toSet()})
    }
}
internal fun encodeAhead(list:List<AheadSeries>)=JSONObject().put("series",JSONArray(list.map{it.encode()})).toString()
internal fun decodeAhead(raw:String)=JSONObject(raw).getJSONArray("series").let{a->(0 until a.length()).mapNotNull{runCatching{AheadSeries.decode(a.getJSONObject(it))}.getOrNull()}}

/** Seen to the end, or so close to it that only the credits were left. */
internal fun aheadSeen(w:WatchProgress?)=w!=null && !w.deleted && (w.seen || (w.fraction() ?: 0f)>=.95f)
/** The next episodes after the place where somebody is, each with all its versions; the one that is half seen comes first. */
internal fun aheadWindow(parent:Media,episodes:List<Media>,watch:Map<String,WatchProgress>,count:Int=AHEAD):List<List<Media>>{
    val groups=physicalEpisodes(parent,episodes).filter{val n=episodeNumber(it);!it.hls && (n.season ?: 0)>0 && (n.episode ?: 0)>0}.groupBy(::episodeNumber).values.toList()
    fun rows(group:List<Media>)=group.mapNotNull{watch[watchKey(it)]?.takeIf{w->aheadSeen(w) || w.resume()>0}}
    val last=groups.indices.filter{rows(groups[it]).isNotEmpty()}.maxWithOrNull(compareBy({i->rows(groups[i]).maxOf{it.lastPlayed}},{it})) ?: 0
    return groups.drop(last).filter{g->rows(g).none(::aheadSeen)}.take(count)
}
internal data class AheadStep(val add:List<Media>,val remove:Set<String>)
internal fun aheadStep(rule:AheadSeries,parent:Media,episodes:List<Media>,watch:Map<String,WatchProgress>,here:Map<String,OfflineState>):AheadStep{
    val add=aheadWindow(parent,episodes,watch).mapNotNull{g->g.first().takeIf{g.none{m->offlineId(m).let{it in here || it in rule.put}}}}
    val remove=if(!rule.clear)emptySet() else episodes.filter{m->watch[watchKey(m)]?.let{aheadSeen(it) && maxOf(it.lastPlayed,it.revision)>=rule.since}==true}.map(::offlineId).filter{here[it]==OfflineState.READY}.toSet()
    return AheadStep(add,remove)
}

/** Keeps series ahead: at once while the app is open, and otherwise when Android gives a turn and there is a network. */
internal object OfflineAhead{
    private const val SEAL="offline-ahead"
    internal const val WORK="streamcore-offline-ahead"
    private val states=MutableStateFlow<List<AheadSeries>?>(null)
    /** Null until it was read. */
    val state:StateFlow<List<AheadSeries>?> get()=states
    private val gate=Mutex();private val working=Mutex()
    private fun file(context:Context)=File(File(context.noBackupFilesDir,"offline").apply{mkdirs()},"ahead")
    suspend fun load(context:Context)=gate.withLock{read(context)}
    private suspend fun read(context:Context):List<AheadSeries> = states.value ?: withContext(Dispatchers.IO){
        runCatching{file(context).takeIf{it.exists()}?.let{decodeAhead(Store(context).catalogCrypto().open(SEAL,it.readBytes()))}}.getOrNull().orEmpty()
    }.also{states.value=it}
    private suspend fun change(context:Context,step:(List<AheadSeries>)->List<AheadSeries>)=gate.withLock{
        val old=read(context);val next=step(old)
        if(next!=old)withContext(Dispatchers.IO+NonCancellable){
            val target=file(context);val part=File(target.parentFile,"ahead.part")
            part.writeBytes(Store(context).catalogCrypto().seal(SEAL,encodeAhead(next)));check(part.renameTo(target));states.value=next
        }
    }
    /** Switching it on again forgets what was removed by hand before. */
    suspend fun keep(context:Context,profile:ProfileContext,series:Media,clear:Boolean){
        change(context){l->(l.filterNot{it.same(series)}+AheadSeries(profile.id,series.source,series.id,series.displayTitle().take(300),clear,System.currentTimeMillis())).takeLast(MAX_AHEAD)}
        schedule(context)
    }
    suspend fun stop(context:Context,source:String,id:String)=change(context){l->l.filterNot{it.source==source && it.id==id}}

    /** False when no series asks for it. */
    suspend fun work(context:Context):Boolean=working.withLock{
        val rules=load(context);if(rules.isEmpty())return@withLock false
        val shelf=OfflineAway.shelf;if(!shelf.ready(context))return@withLock true
        for(rule in rules)try{one(context,rule,shelf)}catch(e:CancellationException){throw e}catch(_:Exception){/* A source that does not answer now gets its turn later. */}
        true
    }
    private suspend fun one(context:Context,rule:AheadSeries,shelf:AwayShelf){
        val here=shelf.items(context) ?: return
        val found=withContext(Dispatchers.IO){
            val store=Store(context);val source=store.sources().firstOrNull{it.id==rule.source && it.enabled} ?: return@withContext null
            val db=CatalogDb.open(context);val dao=db.catalog();val crypto=store.catalogCrypto()
            val parent=dao.playableRow(rule.source,MediaKind.SERIES.name,rule.id)?.let(crypto::media) ?: return@withContext null
            val watch=db.watchProgress().read(rule.profile).mapNotNull{runCatching{it.decode(crypto)}.getOrNull()}.filter{it.source==rule.source && it.kind==MediaKind.EPISODE}.associateBy{watchKey(it.source,it.id)}
            Triple(source,parent,aheadStep(rule,parent,sourceEpisodes(dao,crypto,Provider(),source,parent),watch,here))
        } ?: return
        val (source,parent,step)=found
        suspend fun put(edit:(Set<String>)->Set<String>)=change(context){l->l.map{if(it.source==rule.source && it.id==rule.id)it.copy(put=edit(it.put)) else it}}
        // Nothing is taken away while a stored title plays.
        if(step.remove.isNotEmpty() && !OfflineShelf.inUse){shelf.remove(context,step.remove);put{it-step.remove}}
        for(m in step.add){
            if(state.value.orEmpty().none{it.source==rule.source && it.id==rule.id} || !shelf.add(context,m,parent,source))return
            put{it+offlineId(m)};OfflineTrips.join(context,listOf(offlineId(m)))
        }
    }
    fun schedule(context:Context){
        val wm=WorkManager.getInstance(context);val rules=Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        wm.enqueueUniqueWork("$WORK-now",ExistingWorkPolicy.REPLACE,OneTimeWorkRequestBuilder<OfflineAheadWorker>().setInitialDelay(2,TimeUnit.SECONDS).setConstraints(rules).build())
        wm.enqueueUniquePeriodicWork(WORK,ExistingPeriodicWorkPolicy.KEEP,PeriodicWorkRequestBuilder<OfflineAheadWorker>(6,TimeUnit.HOURS).setConstraints(rules).build())
    }
}
class OfflineAheadWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    override suspend fun doWork():Result{
        if(!OfflineAhead.work(applicationContext))WorkManager.getInstance(applicationContext).cancelUniqueWork(OfflineAhead.WORK)
        return Result.success()
    }
}
