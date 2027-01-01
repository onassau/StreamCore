package nl.streamcore

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/** One collection whose films are looked up now: the [films] that still have something to gain. Priority 1 is on screen, 2 is ahead. */
internal data class CollectionJob(val key:String,val title:String,val films:List<SeriesFilm>,val priority:Int)

/** A collection banner virtually exposes its local films. The window has the same bound as ordinary posters. */
internal class CollectionQueue{
    var shown by mutableStateOf<List<String>>(emptyList())
    var visible by mutableStateOf<Set<String>>(emptySet())
    var current by mutableStateOf<String?>(null)
    var off by mutableStateOf(false)
    var limit by mutableIntStateOf(25)
    /** Actual eligible references from the durable metadata cache, not a per-visit done list. */
    var pending by mutableStateOf<Set<String>>(emptySet())
    fun look(keys:List<String>){visible=keys.toSet()}
    fun window(all:List<FilmSeries>):List<CollectionJob>{
        if(visible.isEmpty())return emptyList()
        val known=all.associateBy{it.key}
        val list=shown.mapNotNull(known::get)
        val at=list.indexOfLast{it.key in visible}
        if(at<0)return emptyList()
        val seen=hashSetOf<String>()
        var remaining=limit.coerceAtLeast(0)
        return (list.filter{it.key in visible}+list.drop(at+1)).mapNotNull{s->
            val priority=if(s.key in visible)1 else 2
            val candidates=s.films.filter{(it.available || it.possible) && seen.add(it.ref)}
            val films=if(priority==1)candidates else candidates.take(remaining).also{remaining-=it.size}
            films.takeIf{it.isNotEmpty()}?.let{CollectionJob(s.key,s.title,it,priority)}
        }
    }
    fun jobs(all:List<FilmSeries>)=window(all).mapNotNull{job->
        job.films.filter{it.ref in pending}.takeIf{it.isNotEmpty()}?.let{job.copy(films=it)}
    }
    fun next(all:List<FilmSeries>)=jobs(all).firstOrNull()
    fun overtaken(job:CollectionJob,all:List<FilmSeries>)=
        window(all).none{it.key==job.key && it.priority==job.priority} ||
            (job.priority>1 && next(all)?.priority==1)
}

/** The active screen is the only one that requests its virtual titles. */
@Composable internal fun rememberCollectionQueue(vm:MainModel,all:List<FilmSeries>?,screenActive:Boolean=true):CollectionQueue{
    val context=LocalContext.current.applicationContext
    val sources=vm.sources.filter{it.enabled}.map{it.id}
    val revision by MetadataPreferences.changes.collectAsState()
    val language=remember(context,revision){MetadataPreferences(context).language()}
    val queue=remember(sources,language){CollectionQueue()}
    val owner=remember(queue){Any()}
    val plan=remember(owner){"collections:"+System.identityHashCode(owner)}
    val latest by rememberUpdatedState(all.orEmpty())
    val active=screenActive && all!=null && sources.isNotEmpty() && !vm.busy && !vm.importing
    LaunchedEffect(queue,revision){queue.off=!MetadataPreferences(context).visibleAutomatic()}
    LaunchedEffect(queue,active,revision){
        if(!active)return@LaunchedEffect
        val cache=withContext(Dispatchers.IO){MetadataCacheDb.get(context)}
        val catalog=withContext(Dispatchers.IO){CatalogDb.open(context)}
        // Same committed catalog changes that underpin Time Machine, even when history is disabled.
        val updates=merge(snapshotFlow{queue.window(latest)}.map{},catalog.invalidationTracker.createFlow("active_catalog","external_link","external_title").map{},
            cache.invalidationTracker.createFlow("metadata_match","metadata_cache","metadata_check").map{},flow{while(true){delay(60_000);emit(Unit)}})
        updates.conflate().collect{
            delay(350)
            queue.pending=try{SeriesMetadata.pending(context,queue.window(latest).flatMap{it.films},sources)}
            catch(e:CancellationException){throw e}catch(_:Exception){emptySet()}
        }
    }
    LaunchedEffect(queue,active){
        try{snapshotFlow{if(!active || queue.off)emptyList() else queue.jobs(latest).toList()}.collect{jobs->
            ProcessQueueState.collections(owner,jobs.filter{it.priority==1}.sumOf{it.films.size},jobs.filter{it.priority==2}.sumOf{it.films.size})
            ProcessTrace.plan(plan,jobs.take(4).map{TraceTask("collection:${it.key}","P${it.priority}",TraceType.METADATA,it.title)})
        }}finally{ProcessQueueState.collections(owner,0,0);ProcessTrace.plan(plan,emptyList())}
    }
    LaunchedEffect(queue,active){
        if(!active)return@LaunchedEffect
        try{while(true){
            queue.limit=withContext(Dispatchers.IO){lookAheadTitles(context)}
            // Looked at again after a while: Wi-Fi or a charger can have come.
            val job=withTimeoutOrNull(30_000){snapshotFlow{if(queue.off)null else queue.next(latest)}.first{it!=null}} ?: continue
            if(!PriorityExecution.enabled(job.priority)){delay(1000);continue}
            queue.current=job.key
            val finished=try{unless({queue.overtaken(job,latest)}){lookUp(context,job,sources)}}
                catch(e:TimeoutCancellationException){false}catch(e:CancellationException){throw e}catch(_:Exception){false}
            queue.current=null
            if(finished==true){
                // Recheck because recognition can have made a formerly possible film available.
                queue.pending=try{SeriesMetadata.pending(context,queue.window(latest).flatMap{it.films},sources)}catch(e:CancellationException){throw e}catch(_:Exception){emptySet()}
                if(queue.next(latest)?.films?.map{it.ref}==job.films.map{it.ref})delay(1500)
            }
            // The extension asked for a pause, or this kind of work was switched off meanwhile.
            else if(finished==false)delay(5000)
        }}finally{queue.current=null}
    }
    return queue
}
/** False: not done, and worth another try later. */
private suspend fun lookUp(context:android.content.Context,job:CollectionJob,sources:List<String>)=
    SeriesMetadata.recognise(context,job.films,sources,job.priority) && SeriesMetadata.complete(context,job.films.filter{it.available},sources,job.priority)
/** The result of [work], or null when [stop] became true before it was done. */
internal suspend fun <T:Any> unless(stop:()->Boolean,work:suspend ()->T):T?=coroutineScope{
    val task=async{work()}
    val watch=launch{snapshotFlow(stop).first{it};task.cancel()}
    try{task.await()}catch(e:CancellationException){currentCoroutineContext().ensureActive();if(e is TimeoutCancellationException)throw e;null}finally{watch.cancel()}
}
