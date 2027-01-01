package nl.streamcore

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/** Strict admission; paused queues are deliberately excluded to allow diagnostic isolation. */
internal fun priorityAllowed(priority:Int,paused:Set<Int>,demand:Set<Int>,foreground:Boolean,idleMillis:Long,
    /** Nobody uses this device and it is on the charger, see [CatchUp]. */
    catchUp:Boolean=false):Boolean =
    priority !in paused && demand.none{it<priority && it !in paused} &&
        (priority<3 || catchUp || (!foreground && idleMillis>=600_000L))

/** Which work steps back for a running task. An exchange with other devices ranks after P2, so only P3 and P4 wait for it. */
internal fun demandLevel(id:String):Int?=if(id==PROCESS_MESH)2 else id.removePrefix("P").toIntOrNull()

/** Cleanup can suspend and throw (including cancellation on dispatcher return). Always release. */
internal suspend fun releaseAfterCleanup(cleanup:suspend ()->Unit,release:()->Unit){
    try{cleanup()}finally{release()}
}

/** Background levels: switched on by whoever wants them. */
internal val DEFAULT_PAUSED=setOf("3","4")

/** One metadata request at a time. When it is free, the screen the user looks at goes first; equal levels keep their order. */
internal class PriorityGate{
    private class Waiter(val priority:Int){val turn=CompletableDeferred<Unit>()}
    private val waiters=mutableListOf<Waiter>()
    private var held=false
    fun tryLock():Boolean=synchronized(waiters){!held.also{held=true}}
    suspend fun lock(priority:Int){
        val me=synchronized(waiters){if(!held){held=true;null} else Waiter(priority).also{waiters+=it}} ?: return
        try{me.turn.await()}
        // Cancelled at the moment of its turn: the next one must not wait for ever.
        catch(e:CancellationException){if(!synchronized(waiters){waiters.remove(me)})unlock();throw e}
    }
    fun unlock(){synchronized(waiters){
        val next=waiters.minByOrNull{it.priority}
        if(next==null)held=false else{waiters.remove(next);next.turn.complete(Unit)}
    }}
    /** Something on screen waits for work that is not. */
    fun wanted():Boolean=synchronized(waiters){waiters.any{it.priority<=1}}
    suspend fun <T> withLock(priority:Int,block:suspend ()->T):T{lock(priority);return try{block()}finally{unlock()}}
}

/** The same request can wait for quota without owning the gate. Cancellation while parked never releases another owner. */
internal class MetadataTurn(private val gate:PriorityGate,private val priority:Int){
    private var held=false
    suspend fun enter(){check(!held);gate.lock(priority);held=true}
    fun tryEnter():Boolean{check(!held);return gate.tryLock().also{held=it}}
    fun leave(){if(held){held=false;gate.unlock()}}
    suspend fun <T> park(wait:suspend ()->T):T{
        check(held);leave()
        val result=wait()
        enter()
        return result
    }
}
internal object PriorityExecution {
    val paused=MutableStateFlow<Set<Int>>(emptySet())
    @Volatile private var lastHigh=SystemClock.elapsedRealtime()
    fun load(context:Context){
        paused.value=context.getSharedPreferences("process_queue",Context.MODE_PRIVATE)
            .getStringSet("execution_paused",DEFAULT_PAUSED).orEmpty().mapNotNull{it.toIntOrNull()?.takeIf{p->p in 0..4}}.toSet()
    }
    fun set(context:Context,priority:Int,value:Boolean){
        val next=if(value)paused.value+priority else paused.value-priority
        paused.value=next
        context.getSharedPreferences("process_queue",Context.MODE_PRIVATE).edit()
            .putStringSet("execution_paused",next.map{it.toString()}.toSet()).apply()
    }
    fun resetIdle(){lastHigh=SystemClock.elapsedRealtime()}
    fun demand():Set<Int>{
        val q=ProcessQueueState.state.value
        val current=IdentityBackground.activeKind
        val trace=ProcessTrace.state.value
        return buildSet{
            if(q.detail)add(0)
            if(q.visible>0 || q.collectionsVisible>0 || q.viewportActive==1 || ExternalArt.wanted)add(1)
            if(q.ahead>0 || q.collections>0 || q.viewportActive==2)add(2)
            q.buckets.filter{it.count>0}.forEach{add(bucketPriority(it.kind,it.priority,current))}
            q.identityActive?.let{add(ProcessTrace.identityPriority(it,current))}
            trace.active.filter{it.phase!=tr("Wacht op beoordeling")}.mapNotNullTo(this){demandLevel(it.priority)}
        }
    }
    fun enabled(priority:Int)=priority !in paused.value && !ProcessTrace.executionPaused.value
    fun allowed(priority:Int):Boolean{
        val now=SystemClock.elapsedRealtime()
        val pending=demand()
        if(IdentityBackground.foreground || pending.any{it<=2 && it !in paused.value})lastHigh=now
        return enabled(priority) && priorityAllowed(priority,paused.value,pending,IdentityBackground.foreground,now-lastHigh,CatchUp.now)
    }
    /** Each operation owns an isolated child. Cancellation unwinds resources, not the queue owner. */
    @OptIn(ExperimentalCoroutinesApi::class) suspend fun <T> run(priority:Int,block:suspend CoroutineScope.()->T):T?=coroutineScope{
        if(!allowed(priority))return@coroutineScope null
        if(priority<=2)resetIdle()
        val task=async(start=CoroutineStart.LAZY,block=block)
        val watcher=launch{
            // Looks again when something changed. What does not report itself, such as leaving the app, is seen within a quarter of a second.
            merge(ProcessQueueState.state.map{},ProcessTrace.state.map{},paused.map{},ProcessTrace.executionPaused.map{}).conflate().transformLatest{
                while(true){emit(allowed(priority));delay(250)}
            }.first{!it}
            task.cancel()
        }
        try{task.start();task.await()}
        catch(e:CancellationException){currentCoroutineContext().ensureActive();if(e is TimeoutCancellationException)throw e;null}
        finally{watcher.cancel()}
    }
}
