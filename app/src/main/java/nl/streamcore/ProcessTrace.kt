package nl.streamcore

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

internal enum class TraceType { METADATA, MATCHING, POSTER, SYNC, OFFLINE }
internal enum class TraceResult { PLANNED, ACTIVE, SUCCESS, FAILED, CANCELLED }
internal data class TraceTask(val key:String,val priority:String,val type:TraceType,val title:String,
    val result:TraceResult=TraceResult.PLANNED,val phase:String="",val started:Long=0,val ended:Long=0,val phaseStarted:Long=started)
internal data class TraceSnapshot(val active:List<TraceTask> = emptyList(),
    val history:List<TraceTask> = emptyList(),val plans:Map<String,List<TraceTask>> = emptyMap()){
    fun upcoming(priority:String)=plans.values.flatten().filter{it.priority==priority && active.none{a->a.key.substringBeforeLast("#")==it.key}}.distinctBy{it.key}.take(3)
    fun previous(priority:String)=previous(setOf(priority))
    fun previous(priorities:Set<String>)=history.filter{it.priority in priorities}.takeLast(3)
    fun upcoming(priorities:Set<String>)=plans.values.flatten().filter{it.priority in priorities && active.none{a->a.key.substringBeforeLast("#")==it.key}}.distinctBy{it.key}.sortedBy{processOrder.indexOf(it.priority)}.take(3)
}

/** Process-local, bounded structured events. Never store URLs, identifiers from IPC or exception messages. */
internal object ProcessTrace {
    private val serial=AtomicLong()
    private val mutable=MutableStateFlow(TraceSnapshot())
    val state=mutable.asStateFlow()
    private val paused=MutableStateFlow(false)
    val executionPaused=paused.asStateFlow()
    fun pause(value:Boolean){paused.value=value}
    suspend fun awaitExecution(){paused.first{!it}}
    fun plan(owner:String,tasks:List<TraceTask>){mutable.update{s->s.copy(plans=if(tasks.isEmpty())s.plans-owner else s.plans+(owner to tasks.take(64)))}}
    fun begin(task:TraceTask,phase:String):String{
        val id=task.key+"#"+serial.incrementAndGet()
        val now=System.currentTimeMillis()
        val active=task.copy(result=TraceResult.ACTIVE,phase=phase,started=now,phaseStarted=now)
        // Keep the scheduler's key separate from the per-attempt identifier.
        mutable.update{s->s.copy(active=s.active+active.copy(key=id))}
        return id
    }
    /** [restart]: a new step has its own clock; a percentage does not. */
    fun phase(id:String,phase:String,restart:Boolean=true){mutable.update{s->s.copy(active=s.active.map{if(it.key==id)it.copy(phase=phase,phaseStarted=if(it.phase==phase || !restart)it.phaseStarted else System.currentTimeMillis()) else it})}}
    fun retryFailure(id:String,e:Exception){mutable.update{s->
        val task=s.active.firstOrNull{it.key==id} ?: return@update s
        s.copy(history=(s.history+task.copy(result=TraceResult.FAILED,phase=failure(e),ended=System.currentTimeMillis())).takeLast(64))
    }}
    fun artworkFailure(id:String,e:Exception){mutable.update{s->
        val task=s.active.firstOrNull{it.key==id} ?: return@update s
        s.copy(history=(s.history+task.copy(type=TraceType.POSTER,result=TraceResult.FAILED,phase=failure(e),ended=System.currentTimeMillis())).takeLast(64))
    }}
    fun finish(id:String,result:TraceResult,phase:String){mutable.update{s->
        val task=s.active.firstOrNull{it.key==id} ?: return@update s
        s.copy(active=s.active.filterNot{it.key==id},history=(s.history+task.copy(result=result,phase=phase,ended=System.currentTimeMillis())).takeLast(64))
    }}
    fun media(media:Media,priority:String,language:String)=TraceTask(metadataCacheKey(media,language),priority,TraceType.METADATA,safeTitle(media.displayTitle()))
    fun identity(task:PendingIdentity,current:String,type:TraceType=TraceType.MATCHING)=TraceTask(
        stableId("trace-identity",task.kind,task.identityTitle), "P"+identityPriority(task,current),type,safeTitle(task.identityTitle))
    fun identityPriority(task:PendingIdentity,current:String)=bucketPriority(task.kind,task.priority,current)
    private fun safeTitle(title:String)=title.replace(Regex("(?i)https?://\\S+"),"[URL]").replace(Regex("[\\p{Cntrl}]")," ").take(120)
    suspend fun <T> run(task:TraceTask,phase:String,completed:(T)->Pair<TraceResult,String>,block:suspend ()->T):T{
        val id=begin(task,phase)
        try{
            val result=block()
            val (status,message)=completed(result)
            finish(id,status,message)
            return result
        }catch(e:kotlinx.coroutines.CancellationException){
            finish(id,if(e is kotlinx.coroutines.TimeoutCancellationException)TraceResult.FAILED else TraceResult.CANCELLED,
                if(e is kotlinx.coroutines.TimeoutCancellationException)tr("Timeout") else tr("Geannuleerd"))
            throw e
        }catch(e:Exception){finish(id,TraceResult.FAILED,failure(e));throw e}
    }
    fun failure(e:Throwable):String=when(e){
        is kotlinx.coroutines.TimeoutCancellationException->tr("Timeout")
        is MetadataServiceError->when(e.status){
            "rate_limit"->tr("(rate limit) · retry ") + e.retrySeconds.coerceIn(0,3600) + " s"
            "busy"->tr("Companion bezet")
            "unpaired"->tr("Companion niet gekoppeld")
            "setup_required"->tr("Companion configuratie nodig")
            "incompatible"->tr("Companion incompatibel")
            "expired"->tr("Sessie verlopen")
            "rejected"->tr("Verzoek afgewezen")
            "invalid"->tr("Ongeldig antwoord")
            "cancelled"->tr("Geannuleerd")
            else->tr("Companion-fout")
        }
        else->tr("Interne fout")
    }
}
