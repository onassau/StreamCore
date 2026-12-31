package nl.streamcore

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong

/** One second after something happened, then slowly up to ten. */
internal fun idlePause(quiet:Int):Long=(quiet.coerceAtLeast(1)*1_000L).coerceAtMost(10_000L)
/** Foreground-only single writer. Persistent pending work survives process recreation. */
internal class ProgressiveIdentityRunner(context:Context,private val engine:CatalogEngine){
    private val app=context.applicationContext
    private val prefs=app.getSharedPreferences("logical_catalog",Context.MODE_PRIVATE)
    private data class Hint(val kind:String,val title:String,val date:Long?,val year:Int?,val priority:Int)
    private val inbox=linkedMapOf<Hint,Hint>()
    private val signal=Channel<Unit>(Channel.CONFLATED)
    private val epoch=AtomicLong()
    private val catalogEpoch=AtomicLong()
    private val recent=linkedMapOf<Pair<String,String>,Long>()
    private var prunedEpoch=-1L
    private var seenEpoch=-1L
    fun enabled()=prefs.getBoolean("progressive_matching",true)
    fun setEnabled(value:Boolean){prefs.edit().putBoolean("progressive_matching",value).apply();signal.trySend(Unit)}
    fun wake(){signal.trySend(Unit)}
    fun invalidate(catalogChanged:Boolean=false){epoch.incrementAndGet();if(catalogChanged)catalogEpoch.incrementAndGet();signal.trySend(Unit)}
    private val shown=HashMap<Any,List<Hint>>()
    private val left=linkedSetOf<Hint>()
    private fun hint(m:Media,priority:Int)=Hint(m.kind.name,m.title,m.releaseDate,m.providerYear,priority)
    /**
     * What [place], a list or one card, has on screen now. That goes first; what it no longer shows makes way at once.
     * A caller waits until scrolling stops, so a title that only passes by never stands in the queue.
     */
    fun show(place:Any,media:List<Media>){
        synchronized(inbox){
            val now=media.take(128).filter{(it.kind==MediaKind.MOVIE || it.kind==MediaKind.SERIES) && it.title.length<=2048}.map{hint(it,0)}
            val before=if(now.isEmpty())shown.remove(place) else shown.put(place,now)
            val still=shown.values.flatten().toHashSet()
            for(gone in before.orEmpty())if(gone !in still){left+=gone;if(inbox[gone]?.priority==1)inbox.remove(gone)}
            left-=still
            while(left.size>512)left.remove(left.first())
        }
        if(media.isEmpty())signal.trySend(Unit) else offer(media)
    }
    fun hide(place:Any)=show(place,emptyList())
    private fun key(h:Hint)=h.kind to mediaIdentity(h.kind,h.title,h.date,h.year).key
    private fun onScreen(kind:String,title:String)=synchronized(inbox){shown.values.flatten().filter{it.kind==kind}}.any{key(it).second==title}
    /** Somebody scrolled on: a slow poster of a title that is no longer on screen does not hold up the ones that are. */
    private fun passed(task:PendingIdentity)=when{
        task.priority>1->false
        task.priority==1->synchronized(inbox){left.isNotEmpty()} && !onScreen(task.kind,task.identityTitle)
        else->synchronized(inbox){inbox.values.any{it.priority>0}}
    }
    fun offer(media:List<Media>,priority:Int=1){
        if(!enabled())return
        synchronized(inbox){
            for(m in media.take(128)){
                if(m.kind!=MediaKind.MOVIE && m.kind!=MediaKind.SERIES)continue
                if(m.title.length>2048)continue
                val hint=hint(m,priority.coerceIn(0,2))
                val key=hint.copy(priority=0)
                val old=inbox.remove(key)
                inbox[key]=if(old!=null && old.priority>hint.priority)old else hint
            }
            while(inbox.size>512){
                val key=inbox.entries.minByOrNull{it.value.priority}?.key ?: break
                inbox.remove(key)
            }
        }
        signal.trySend(Unit)
    }
    /** A closed page no longer goes before the one that is open now. */
    suspend fun closed()=withContext(Dispatchers.IO){engine.db.identityIndex().lowerPending();signal.trySend(Unit)}
    suspend fun run(sources:List<String>)=withContext(Dispatchers.IO){
        if(sources.isEmpty() || sources.size>900 || !enabled())return@withContext
        val dao=engine.db.identityIndex()
        val index=ProgressiveIdentityIndex(engine.db,MetadataCacheDb.get(app),engine.crypto,{if(MetadataPreferences(app).automatic())ExtensionPreference(app).read() else null}){ResourcePreferences(app).posterMode()}
        val resource=ResourcePreferences(app)
        var budgetSample:IndexBudget?=null
        var sampledAt=0L
        var sampledEpoch=-1L
        // What an earlier visit left in front has to be on screen again to stay there.
        dao.leftScreen()
        synchronized(inbox){shown.values.flatten().forEach{h->if(inbox[h]==null)inbox[h]=h.copy(priority=1)}}
        var quiet=0
        val matched=launch{compareJustMatched(index,resource,sources)}
        try{while(isActive && enabled()){
            ProcessTrace.awaitExecution()
            if(IdentityBackground.browseLoading){delay(250);continue}
            val preferred=IdentityBackground.activeKind
            ProcessQueueState.identityCounts(dao.queueCounts())
            val pending=dao.next(512,preferred)
            ProcessTrace.plan("identity",pending.take(16).map{ProcessTrace.identity(it,preferred)})
            val prepared=if(resource.posterMode()==PosterMatching.AUTO)pending.firstOrNull{
                it.queuedAt!=0L && PriorityExecution.allowed(ProcessTrace.identityPriority(it,preferred))
            } else null
            val moreEvidence=if(prepared!=null){
                val priority=ProcessTrace.identityPriority(prepared,preferred)
                ProcessQueueState.identityActive(prepared)
                try{PriorityExecution.run(priority){
                    coroutineScope{
                        val job=async{if(!needsBucketEvidence(app,engine,prepared,sources))false else ProcessTrace.run(ProcessTrace.identity(prepared,preferred,TraceType.POSTER),tr("Origineel artwork / bewijs verzamelen"),
                            {more->TraceResult.SUCCESS to if(more)tr("Meer bewijs gepland") else tr("Bewijsronde afgerond")}){collectBucketEvidence(app,engine,prepared,sources)}}
                        val watcher=launch{while(job.isActive){if(IdentityBackground.browseLoading || IdentityBackground.busy || IdentityBackground.playing || DetailLookupGate.mutex.wanted() || passed(prepared)){job.cancel();break};delay(100)}}
                        try{job.await()}finally{watcher.cancel()}
                    }
                }}finally{ProcessQueueState.identityActive(null)}
            } else null
            if(IdentityBackground.browseLoading){delay(250);continue}
            if(!CatalogEngine.gate.tryLock()){delay(750);continue}
            var didWork=false
            var paused=false
            try{
                if(IdentityBackground.browseLoading)continue
                val generation=epoch.get()
                if(seenEpoch!=generation){recent.clear();seenEpoch=generation}
                val catalogGeneration=catalogEpoch.get()
                if(prunedEpoch!=catalogGeneration){
                    val start=android.os.SystemClock.elapsedRealtime()
                    index.prune()
                    ImportDiagnostics.prune(app,android.os.SystemClock.elapsedRealtime()-start)
                    prunedEpoch=catalogGeneration
                }
                val (hints,gone)=synchronized(inbox){(inbox.values.toList() to left.toList()).also{inbox.clear();left.clear()}}
                if(gone.isNotEmpty()){
                    // Two streams of one title can share its place in the queue.
                    val still=synchronized(inbox){shown.values.flatten()}.mapTo(HashSet(),::key)
                    val titles=gone.mapTo(LinkedHashSet(),::key)-still
                    if(titles.isNotEmpty())engine.db.withTransaction{for((kind,title) in titles)dao.leftScreen(kind,title)}
                }
                if(hints.isNotEmpty()){
                    val now=System.currentTimeMillis()
                    val offers=hints.mapNotNull{h->
                        val title=mediaIdentity(h.kind,h.title,h.date,h.year).key
                        if(title.isBlank() || title.length>512 ||
                            (recent[h.kind to title]==generation && h.priority<2))null
                        else PendingIdentity(h.kind,title,h.priority,now)
                    }.groupBy{it.kind to it.identityTitle}.values.map{it.maxBy{h->h.priority}}.filter{task->
                        !index.recentlyBundled(task,sources) || needsBucketEvidence(app,engine,task,sources)
                    }
                    if(offers.isNotEmpty())engine.db.withTransaction{
                        val pending=dao.next(512).associateBy{it.kind to it.identityTitle}
                        dao.putPending(offers.map{h->
                            val old=pending[h.kind to h.identityTitle]
                            if(old!=null)h.copy(priority=maxOf(old.priority,h.priority),queuedAt=old.queuedAt) else h
                        })
                        dao.trimQueue()
                    }
                }
                // Yield between small bounded batches; never hold the catalog gate while idle.
                if(IdentityBackground.browseLoading)continue
                seedCatalogBuckets(app,engine,index,sources,resource.posterMode())
                val tasks=if(resource.posterMode()==PosterMatching.AUTO){
                    if(prepared==null || moreEvidence==null){emptyList()}
                    else listOf(prepared)
                }else dao.next(512,IdentityBackground.activeKind).filter{it.queuedAt!=0L && PriorityExecution.enabled(ProcessTrace.identityPriority(it,preferred))}.take(8)
                try{ProcessQueueState.identityCounts(dao.queueCounts())}catch(e:CancellationException){throw e}catch(_:Exception){}
                val now=android.os.SystemClock.elapsedRealtime()
                if(tasks.isNotEmpty() && (budgetSample==null || sampledEpoch!=generation || now-sampledAt>=2000L || budgetSample?.limit!=resource.budgetMiB()*MIB)){
                    budgetSample=IndexBudget(resource.budgetMiB()*MIB,dao.estimatedBytes());sampledAt=now;sampledEpoch=generation
                }
                val budget=budgetSample
                for(task in tasks){
                    ensureActive()
                    if(!enabled() || IdentityBackground.browseLoading)break
                    val priority=ProcessTrace.identityPriority(task,preferred)
                    if(!PriorityExecution.allowed(priority))break
                    ProcessQueueState.identityActive(task)
                    val processed=PriorityExecution.run(priority){if(index.recentlyBundled(task,sources)){dao.complete(task.kind,task.identityTitle);true}else ProcessTrace.run(ProcessTrace.identity(task,preferred),tr("Identiteiten vergelijken / opslaan"),
                        {ok->if(ok)TraceResult.SUCCESS to tr("Verwerkt") else TraceResult.CANCELLED to tr("Budget of scope blokkeert")}){index.process(task,sources,budget)}}
                    if(processed==null)break
                    if(!processed){paused=true;continue}
                    if(moreEvidence==true && task==prepared)dao.putPending(listOf(task))
                    recent[task.kind to task.identityTitle]=generation
                    while(recent.size>2048)recent.remove(recent.keys.first())
                    didWork=true
                    ProcessQueueState.identityCounts(dao.queueCounts())
                }
            }catch(e:CancellationException){throw e}
            catch(_:Exception){paused=true}
            finally{ProcessQueueState.identityActive(null);CatalogEngine.gate.unlock()}
            try{ProcessQueueState.identityCounts(dao.queueCounts())}catch(e:CancellationException){throw e}catch(_:Exception){}
            if(didWork){quiet=0;delay(350)}
            else{
                // Something in view is waited for closely. Otherwise the pauses grow; a new title, match or list ends them at once.
                val waiting=paused || ProcessQueueState.state.value.buckets.any{it.count>0 && it.priority!=0 && PriorityExecution.enabled(bucketPriority(it.kind,it.priority,""))}
                quiet=if(waiting)0 else quiet+1
                if(withTimeoutOrNull(idlePause(quiet)){signal.receive()}!=null)quiet=0
            }
        }}finally{matched.cancel();ProcessQueueState.identityActive(null);ProcessQueueState.identityCounts(emptyList());ProcessTrace.plan("identity",emptyList())}
    }
    /**
     * What was just matched is what the user sees change. It is compared right away, next to the loop that collects posters:
     * that one can wait for a slow server, and stops as long as titles on screen are looked up. Reads nothing from the network.
     */
    private suspend fun compareJustMatched(index:ProgressiveIdentityIndex,resource:ResourcePreferences,sources:List<String>){
        val dao=engine.db.identityIndex()
        while(currentCoroutineContext().isActive && enabled()){
            val tasks=dao.justMatched().first{it.isNotEmpty()}
            ProcessTrace.awaitExecution()
            var done=0
            if(!IdentityBackground.browseLoading && PriorityExecution.allowed(1))try{CatalogEngine.gate.withLock{
                val preferred=IdentityBackground.activeKind
                val budget=IndexBudget(resource.budgetMiB()*MIB,dao.estimatedBytes())
                for(task in tasks){
                    // Matched again or completed while this waited for its turn.
                    if(IdentityBackground.browseLoading)break
                    if(dao.pending(task.kind,task.identityTitle)?.queuedAt!=0L)continue
                    val processed=PriorityExecution.run(ProcessTrace.identityPriority(task,preferred)){
                        ProcessTrace.run(ProcessTrace.identity(task,preferred),tr("Identiteiten vergelijken / opslaan"),
                            {ok->if(ok)TraceResult.SUCCESS to tr("Verwerkt") else TraceResult.CANCELLED to tr("Budget of scope blokkeert")}){index.process(task,sources,budget)}
                    } ?: break
                    if(!processed)continue
                    done++
                    // Posters that are still missing can join more versions; they have their turn in the ordinary queue.
                    if(dao.pending(task.kind,task.identityTitle)==null && needsBucketEvidence(app,engine,task,sources)){
                        // A match for a title further down the list does not go before what is on screen.
                        val place=if(task.priority==1 && !onScreen(task.kind,task.identityTitle))-1 else task.priority
                        dao.putPending(listOf(task.copy(priority=place,queuedAt=System.currentTimeMillis())));signal.trySend(Unit)
                    }
                }
            }}catch(e:CancellationException){throw e}catch(_:Exception){/* The queue keeps them. */}
            // Matches come in bursts; together they are read by the lists.
            delay(if(done>0)150 else 1_000)
        }
    }
}
