package nl.streamcore

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

/** One collection whose films are looked up now: the [films] that still have something to gain. Priority 1 is on screen, 2 is ahead. */
internal data class CollectionJob(val key:String,val title:String,val films:List<SeriesFilm>,val priority:Int)

/**
 * The collections of the overview, looked up one after another as if each of them was opened. What is on screen goes first, then
 * what follows below it, then what was scrolled past, and last the collections that the filters leave out: one of those
 * can get its first certain film this way. Holds nothing but what this visit already did; the results are stored by [SeriesMetadata].
 */
internal class CollectionQueue{
    /** The overview as it is filtered and sorted now. */
    var shown by mutableStateOf<List<String>>(emptyList())
    /** Empty while another page lies over the overview. */
    var visible by mutableStateOf<Set<String>>(emptySet())
    private var last by mutableStateOf<String?>(null)
    var current by mutableStateOf<String?>(null)
    /** The user switched automatic metadata off. */
    var off by mutableStateOf(false)
    /** How many titles below the screen may be looked up; null is all of them, and the rest as well. */
    var limit by mutableStateOf<Int?>(null)
    /** Per film whether it was in the catalog when it was done. One that gets there since has its details still to come. */
    private val done=mutableStateMapOf<String,Boolean>()
    /** [keys] in the order of the screen. */
    fun look(keys:List<String>){visible=keys.toSet();keys.lastOrNull()?.let{last=it}}
    fun finished(films:List<SeriesFilm>){films.forEach{done[it.ref]=it.available}}
    private fun left(s:FilmSeries)=s.films.filter{(it.available || it.possible) && done[it.ref]!=it.available}
    /** Everything that may be looked up now, the most urgent first. */
    fun jobs(all:List<FilmSeries>):Sequence<CollectionJob>{
        val known=all.associateBy{it.key}
        val list=shown.mapNotNull(known::get)
        val at=list.indexOfFirst{it.key==last}
        val room=limit
        val below=list.drop(at+1).filter{it.key !in visible}.let{next->room?.let{most->
            var titles=0
            next.takeWhile{s->(titles<most).also{titles+=s.films.count{it.available || it.possible}}}
        } ?: next}
        val rest=if(room!=null)emptyList() else{
            val listed=list.mapTo(HashSet()){it.key}
            list.take(at+1).filter{it.key !in visible}+all.filter{it.key !in listed}
        }
        return (list.asSequence().filter{it.key in visible}+below+rest).map{s->CollectionJob(s.key,s.title,left(s),if(s.key in visible)1 else 2)}.filter{it.films.isNotEmpty()}
    }
    fun next(all:List<FilmSeries>)=jobs(all).firstOrNull()
    /** Something on screen waits while [job] is not, or no longer, on screen. */
    fun overtaken(job:CollectionJob,all:List<FilmSeries>)=(job.priority>1 || job.key !in visible) && next(all)?.priority==1
    /** Collections with something left to look up, also the ones that have to wait for Wi-Fi. */
    fun waiting(all:List<FilmSeries>)=all.count{left(it).isNotEmpty()}
}
/** On mobile data, or with a battery that has to last, the queue stays near the screen. */
internal fun collectionLimit(titles:Int)=titles.takeIf{it<=50}

/** Works for as long as the overview is open, also under a collection or a film that was opened from it. */
@Composable internal fun rememberCollectionQueue(vm:MainModel,all:List<FilmSeries>?):CollectionQueue{
    val context=LocalContext.current.applicationContext
    val sources=vm.sources.filter{it.enabled}.map{it.id}
    val revision by MetadataPreferences.changes.collectAsState()
    val language=remember(context,revision){MetadataPreferences(context).language()}
    val queue=remember(sources,language){CollectionQueue()}
    val latest by rememberUpdatedState(all.orEmpty())
    val active=all!=null && sources.isNotEmpty() && !vm.busy && !vm.importing
    LaunchedEffect(queue,revision){queue.off=!MetadataPreferences(context).visibleAutomatic()}
    LaunchedEffect(queue,active){
        try{snapshotFlow{if(!active || queue.off)emptyList() else queue.jobs(latest).toList()}.collect{jobs->
            ProcessQueueState.collections(jobs.flatMap{it.films}.distinctBy{it.ref}.size)
            ProcessTrace.plan(PLAN,jobs.take(4).map{TraceTask("collection:${it.key}","P${it.priority}",TraceType.METADATA,it.title)})
        }}finally{ProcessQueueState.collections(0);ProcessTrace.plan(PLAN,emptyList())}
    }
    LaunchedEffect(queue,active){
        if(!active)return@LaunchedEffect
        try{while(true){
            queue.limit=collectionLimit(withContext(Dispatchers.IO){lookAheadTitles(context)})
            // Looked at again after a while: Wi-Fi or a charger can have come.
            val job=withTimeoutOrNull(30_000){snapshotFlow{if(queue.off)null else queue.next(latest)}.first{it!=null}} ?: continue
            if(!PriorityExecution.enabled(job.priority)){delay(1000);continue}
            queue.current=job.key
            val finished=try{unless({queue.overtaken(job,latest)}){lookUp(context,job,sources)}}
                catch(e:TimeoutCancellationException){true}catch(e:CancellationException){throw e}catch(_:Exception){true/* One collection never holds up the others. */}
            queue.current=null
            if(finished==true)queue.finished(job.films)
            // The extension asked for a pause, or this kind of work was switched off meanwhile.
            else if(finished==false)delay(5000)
        }}finally{queue.current=null}
    }
    return queue
}
private const val PLAN="collections"
/** False: not done, and worth another try later. */
private suspend fun lookUp(context:android.content.Context,job:CollectionJob,sources:List<String>)=
    SeriesMetadata.recognise(context,job.films,sources,job.priority) && SeriesMetadata.complete(context,job.films.filter{it.available},sources,job.priority)
/** The result of [work], or null when [stop] became true before it was done. */
internal suspend fun <T:Any> unless(stop:()->Boolean,work:suspend ()->T):T?=coroutineScope{
    val task=async{work()}
    val watch=launch{snapshotFlow(stop).first{it};task.cancel()}
    try{task.await()}catch(e:CancellationException){currentCoroutineContext().ensureActive();if(e is TimeoutCancellationException)throw e;null}finally{watch.cancel()}
}
