package nl.streamcore

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

/** Strict admission; paused queues are deliberately excluded to allow diagnostic isolation. */
internal fun priorityAllowed(priority:Int,paused:Set<Int>,demand:Set<Int>,foreground:Boolean,idleMillis:Long):Boolean =
    priority !in paused && demand.none{it<priority && it !in paused} &&
        (priority<3 || (!foreground && idleMillis>=600_000L))

/** Cleanup can suspend and throw (including cancellation on dispatcher return). Always release. */
internal suspend fun releaseAfterCleanup(cleanup:suspend ()->Unit,release:()->Unit){
    try{cleanup()}finally{release()}
}

/** Background levels: switched on by whoever wants them. */
internal val DEFAULT_PAUSED=setOf("3","4")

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
            if(q.visible>0 || q.viewportActive==1)add(1)
            if(q.ahead>0 || q.viewportActive==2)add(2)
            q.buckets.filter{it.count>0}.forEach{add(bucketPriority(it.kind,it.priority,current))}
            q.identityActive?.let{add(ProcessTrace.identityPriority(it,current))}
            trace.active.filter{it.phase!=tr("Wacht op beoordeling")}.mapNotNullTo(this){it.priority.removePrefix("P").toIntOrNull()}
        }
    }
    fun enabled(priority:Int)=priority !in paused.value && !ProcessTrace.executionPaused.value
    fun allowed(priority:Int):Boolean{
        val now=SystemClock.elapsedRealtime()
        val pending=demand()
        if(IdentityBackground.foreground || pending.any{it<=2 && it !in paused.value})lastHigh=now
        return enabled(priority) && priorityAllowed(priority,paused.value,pending,IdentityBackground.foreground,now-lastHigh)
    }
    /** Each operation owns an isolated child. Cancellation unwinds resources, not the queue owner. */
    suspend fun <T> run(priority:Int,block:suspend CoroutineScope.()->T):T?=coroutineScope{
        if(!allowed(priority))return@coroutineScope null
        if(priority<=2)resetIdle()
        val task=async(start=CoroutineStart.LAZY,block=block)
        val watcher=launch{
            while(!task.isCompleted){
                if(!allowed(priority)){task.cancel();break}
                delay(50)
            }
        }
        try{task.start();task.await()}
        catch(e:CancellationException){currentCoroutineContext().ensureActive();if(e is TimeoutCancellationException)throw e;null}
        finally{watcher.cancel()}
    }
}
