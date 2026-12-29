package nl.streamcore

import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import nl.streamcore.ipc.OfflineState

/** An exchange reports every step. Without news for this long it stopped half-way, and no longer counts as running. */
internal const val DEVICE_SILENCE=120_000L

internal data class DeviceWork(val asks:Int,val shared:Int,val running:List<KnowledgeUnderway>,val waiting:List<KnowledgeUnderway>,val device:String="")
/** What waits for a device that is away does nothing yet: it is counted, but only a real exchange is running. */
internal fun deviceWork(rows:List<KnowledgeUnderway>,now:Long):DeviceWork{
    // A question says nothing about tonight any more after a while.
    fun runs(row:KnowledgeUnderway)=row.moving && now-row.updatedAt<DEVICE_SILENCE
    val (asks,shared)=rows.filter{when{
        it.block!=PROCESS_ASK || runs(it)->true
        // The reply goes to every device, because only the add-on knows who asked: nobody waits for the others.
        WatchOnWire.parse(it.item)?.first==WatchOnWire.ANSWER->false
        else->now-it.createdAt<=WATCH_WAIT
    }}.partition{it.block==PROCESS_ASK}
    val running=(asks+shared).filter(::runs)
    return DeviceWork(asks.size,shared.size,running,asks-running.toSet(),asks.map{it.label}.distinct().singleOrNull().orEmpty())
}
/** The block follows the order in which the add-on sends: what somebody waits for goes first. */
internal val KnowledgeUnderway.block get()=if(KnowledgeSync.priority(item)==2)PROCESS_ASK else PROCESS_MESH
private val KnowledgeUnderway.moving get()=state==PeerSyncState.ACTIVE.name || state==PeerSyncState.SENT.name
private val KnowledgeUnderway.key get()=ref+":"+peer
internal fun meshReceived(space:String,type:String)=when{
    space==SeriesShareWire.NAMESPACE->TraceTask("device-receive",PROCESS_MESH,TraceType.SYNC,tr("Wijziging in een filmreeks"))
    space==WatchOnWire.NAMESPACE && type==WatchOnWire.ASK->TraceTask("device-receive",PROCESS_ASK,TraceType.SYNC,tr("Kijkverzoek"))
    space==WatchOnWire.NAMESPACE && type==WatchOnWire.ANSWER->TraceTask("device-receive",PROCESS_ASK,TraceType.SYNC,tr("Antwoord op je kijkverzoek"))
    space==WatchOnWire.NAMESPACE->TraceTask("device-receive",PROCESS_MESH,TraceType.SYNC,tr("Kijkpositie"))
    else->TraceTask("device-receive",PROCESS_MESH,TraceType.SYNC,tr("Klaarzetten op een ander toestel"))
}

/** Tells the process bar what runs between the devices and what is stored on this one. It only reads; nothing waits for it. */
internal object DeviceTasks{
    /** Runs while the app is on the screen. */
    suspend fun follow(context:Context)=coroutineScope{
        launch{exchange(context.applicationContext)}
        launch{storing()}
        Unit
    }
    private suspend fun exchange(app:Context){
        val dao=withContext(Dispatchers.IO){MetadataCacheDb.get(app).knowledge()}
        val traces=mutableMapOf<String,Pair<String,KnowledgeUnderway>>()
        try{
            dao.watchUnderway().collectLatest{rows->
                while(true){
                    val now=System.currentTimeMillis();val work=deviceWork(rows,now);val keys=work.running.map{it.key}.toSet()
                    for(key in traces.keys-keys){val (id,row)=traces.getValue(key);finish(app,dao,id,row);traces.remove(key)}
                    for(row in work.running){
                        val phase=phase(app,row)
                        traces[row.key]?.let{ProcessTrace.phase(it.first,phase)} ?: run{traces[row.key]=ProcessTrace.begin(TraceTask(row.key,row.block,TraceType.SYNC,title(app,row)),phase) to row}
                    }
                    ProcessTrace.plan("devices",work.waiting.map{TraceTask(it.key,it.block,TraceType.SYNC,title(app,it),phase=phase(app,it))})
                    ProcessQueueState.mesh(work.asks,work.device,work.shared)
                    // A step that never comes brings no new rows either.
                    if(work.running.isEmpty())break
                    delay((work.running.minOf{it.updatedAt}+DEVICE_SILENCE-now).coerceIn(1_000L,DEVICE_SILENCE))
                }
            }
        }finally{
            traces.values.forEach{ProcessTrace.finish(it.first,TraceResult.CANCELLED,"")}
            ProcessTrace.plan("devices",emptyList());ProcessQueueState.mesh(0,"",0)
        }
    }
    private suspend fun finish(app:Context,dao:KnowledgeDao,id:String,row:KnowledgeUnderway){
        val state=dao.peers(row.ref).firstOrNull{it.peer==row.peer}?.let{runCatching{PeerSyncState.valueOf(it.state)}.getOrNull()}
        // Still open: it waits for its next turn, or nothing was heard of it any more. A request that is gone was finished.
        ProcessTrace.finish(id,when{state==null->TraceResult.SUCCESS;state.pending->TraceResult.CANCELLED;state==PeerSyncState.FAILED->TraceResult.FAILED;else->TraceResult.SUCCESS},
            if(state==null)"" else if(state.done && row.block==PROCESS_ASK)tr("Aangekomen") else AppLanguage.context(app).getString(peerStateText(state)))
    }
    private fun phase(app:Context,row:KnowledgeUnderway)=row.label+" · "+if(row.block==PROCESS_ASK)(if(row.moving)tr("Wordt verstuurd") else tr("Wacht op het toestel")) else AppLanguage.context(app).getString(peerStateText(PeerSyncState.valueOf(row.state)))
    private suspend fun title(app:Context,row:KnowledgeUnderway):String{
        val watch=WatchOnWire.parse(row.item);val batch=KnowledgeBatch.ids(row.item)
        return when{
            watch?.first==WatchOnWire.ASK->{WatchOn.load(app);WatchOn.state.value.sent.firstOrNull{it.ask.id==watch.second}?.title ?: tr("Kijkverzoek")}
            watch?.first==WatchOnWire.ANSWER->tr("Antwoord op het verzoek")
            watch!=null->tr("Kijkpositie")
            SeriesShareWire.parse(row.item)!=null->tr("Wijziging in een filmreeks")
            AwayWire.parse(row.item)!=null->tr("Klaarzetten op een ander toestel")
            batch!=null->AppLanguage.context(app).getString(R.string.knowledge_title)+" · "+tr("{0} titels",batch.size)
            else->AppLanguage.context(app).getString(R.string.knowledge_title)
        }
    }
    private suspend fun storing(){
        val traces=mutableMapOf<String,String>()
        try{
            OfflineShelf.state.collect{view->
                val loading=view.items.filter{it.state==OfflineState.LOADING};val keys=loading.map{it.id}.toSet()
                for(id in traces.keys-keys){
                    val ready=view.items.firstOrNull{it.id==id}?.state
                    ProcessTrace.finish(traces.getValue(id),when(ready){OfflineState.READY->TraceResult.SUCCESS;OfflineState.FAILED->TraceResult.FAILED;else->TraceResult.CANCELLED},when(ready){OfflineState.READY->tr("Klaar");OfflineState.FAILED->tr("Mislukt");else->""})
                    traces.remove(id)
                }
                for(item in loading){
                    val phase=if(item.total>0)"${(item.fraction*100).toInt()}%" else ""
                    traces[item.id]?.let{ProcessTrace.phase(it,phase,restart=false)} ?: run{traces[item.id]=ProcessTrace.begin(TraceTask("offline:"+item.id,PROCESS_OFFLINE,TraceType.OFFLINE,listOf(item.card.series,item.card.title).filter{it.isNotBlank()}.joinToString(" · ")),phase)}
                }
                ProcessQueueState.keeping(view.items.count{it.state in setOf(OfflineState.QUEUED,OfflineState.LOADING,OfflineState.WAITING)},loading.firstOrNull{it.total>0}?.let{(it.fraction*100).toInt()})
            }
        }finally{traces.values.forEach{ProcessTrace.finish(it,TraceResult.CANCELLED,"")};ProcessQueueState.keeping(0,null)}
    }
}
