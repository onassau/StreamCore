package nl.streamcore

import android.content.Context
import androidx.work.*
import kotlinx.coroutines.*
import java.util.concurrent.TimeUnit

/** Bounded continuation using the existing worker; minimized network work is a separate opt-in. */
internal object IdentityBackground{
    private const val NAME="streamcore-pmii-local"
    private const val NOW="streamcore-pmii-minimized"
    @Volatile var foreground=false
    /** A TV that plays for this device uses the same provider connection. */
    @Volatile var playing=false
        get()=field || StreamTo.active
    @Volatile var busy=false
    @Volatile var browseLoading=false
        private set
    private var browseOwner:Any?=null
    @Synchronized fun setBrowseGate(owner:Any,loading:Boolean){browseOwner=owner;browseLoading=loading}
    @Synchronized fun clearBrowseGate(owner:Any){if(browseOwner===owner){browseOwner=null;browseLoading=false}}
    @Volatile var detailOpen=false
    @Volatile var visibleDemand=false
    @Volatile var activeKind=""
    private fun session(context:Context)=context.getSharedPreferences("logical_catalog",Context.MODE_PRIVATE)
    private fun closed(context:Context)=session(context).getBoolean("explicit_exit",false)
    fun opened(context:Context){PriorityExecution.load(context);PriorityExecution.resetIdle();session(context).edit().putBoolean("explicit_exit",false).apply();WorkManager.getInstance(context).cancelUniqueWork(NOW)}
    fun explicitExit(context:Context){session(context).edit().putBoolean("explicit_exit",true).apply();WorkManager.getInstance(context).let{it.cancelUniqueWork(NOW);it.cancelUniqueWork(NAME)}}
    fun metadataAllowed(context:Context)=foreground || (!closed(context) && MetadataPreferences(context).minimizedAutomatic())
    private fun network(context:Context)=MetadataPreferences(context).let{it.automatic() && it.minimizedAutomatic() && !closed(context)}
    private fun constraints(prefs:ResourcePreferences,net:Boolean)=Constraints.Builder().setRequiresBatteryNotLow(true)
        .setRequiresStorageNotLow(true).setRequiresCharging(prefs.charging()).apply{if(net)setRequiredNetworkType(NetworkType.CONNECTED)}.build()
    fun schedule(context:Context){
        val prefs=ResourcePreferences(context);val wm=WorkManager.getInstance(context)
        val net=network(context)
        if(!prefs.enabled()||(!prefs.background()&&!net)){wm.cancelUniqueWork(NAME);wm.cancelUniqueWork(NOW);return}
        val request=PeriodicWorkRequestBuilder<IdentityBackgroundWorker>(15,TimeUnit.MINUTES)
            .setConstraints(constraints(prefs,net)).build()
        wm.enqueueUniquePeriodicWork(NAME,ExistingPeriodicWorkPolicy.UPDATE,request)
    }
    fun minimized(context:Context){
        PriorityExecution.resetIdle()
        val prefs=ResourcePreferences(context)
        if(!prefs.enabled() || (!network(context) && !prefs.background()))return
        WorkManager.getInstance(context).enqueueUniqueWork(NOW,ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<IdentityBackgroundWorker>().setInitialDelay(10,TimeUnit.MINUTES).setConstraints(constraints(prefs,network(context))).build())
    }
    fun mayRun(prefs:ResourcePreferences)=prefs.enabled()&&prefs.background()&&!foreground&&!playing&&!busy
    fun mayEnrich(context:Context)=network(context)&&ResourcePreferences(context).enabled()&&!foreground&&!playing&&!busy
}
class IdentityBackgroundWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    override suspend fun doWork():Result=withContext(Dispatchers.IO){
        val prefs=ResourcePreferences(applicationContext)
        PriorityExecution.load(applicationContext)
        fun allowed()=!ProcessTrace.executionPaused.value && (IdentityBackground.mayRun(prefs)||IdentityBackground.mayEnrich(applicationContext))
        if(!allowed())return@withContext Result.success()
        val wm=WorkManager.getInstance(applicationContext)
        val importing=wm.getWorkInfosByTag(CatalogWorker.TAG).get().any{!it.state.isFinished}
        if(importing)return@withContext Result.success()
        try{
            val engine=CatalogEngine(applicationContext)
            val sources=Store(applicationContext).sources().filter{it.enabled}.map{it.id}
            if(sources.isEmpty()||sources.size>900)return@withContext Result.success()
            val dao=engine.db.identityIndex()
            val index=ProgressiveIdentityIndex(engine.db,MetadataCacheDb.get(applicationContext),engine.crypto,{if(MetadataPreferences(applicationContext).automatic())ExtensionPreference(applicationContext).read() else null}){ResourcePreferences(applicationContext).posterMode()}
            if(IdentityBackground.mayEnrich(applicationContext) && CatalogEngine.gate.tryLock()){
                try{seedCatalogBuckets(applicationContext,engine,index,sources,prefs.posterMode())}finally{CatalogEngine.gate.unlock()}
            }
            val tasks=dao.next(512,IdentityBackground.activeKind)
            ProcessTrace.plan("background",tasks.map{ProcessTrace.identity(it,IdentityBackground.activeKind)})
            ProcessQueueState.identityCounts(dao.queueCounts())
            for(task in tasks.filter{PriorityExecution.enabled(ProcessTrace.identityPriority(it,IdentityBackground.activeKind))}.take(4)){
                ensureActive()
                if(!allowed())break
                val priority=ProcessTrace.identityPriority(task,IdentityBackground.activeKind)
                if(!PriorityExecution.allowed(priority))break
                val completed=PriorityExecution.run(priority){
                ProcessQueueState.identityActive(task)
                val more=if(IdentityBackground.mayEnrich(applicationContext) && needsBucketEvidence(applicationContext,engine,task,sources))ProcessTrace.run(ProcessTrace.identity(task,IdentityBackground.activeKind,TraceType.POSTER),tr("Origineel artwork / bewijs verzamelen"),
                    {_:Boolean->TraceResult.SUCCESS to tr("Bewijsronde afgerond")}){collectBucketEvidence(applicationContext,engine,task,sources)} else false
                if(!allowed() || !CatalogEngine.gate.tryLock())return@run false
                try{
                    val budget=IndexBudget(prefs.budgetMiB()*MIB,dao.estimatedBytes())
                    val processed=if(index.recentlyBundled(task,sources)){dao.complete(task.kind,task.identityTitle);true}else ProcessTrace.run(ProcessTrace.identity(task,IdentityBackground.activeKind),tr("Identiteiten vergelijken / opslaan"),
                        {ok->if(ok)TraceResult.SUCCESS to tr("Verwerkt") else TraceResult.CANCELLED to tr("Budget of scope blokkeert")}){index.process(task,sources,budget)}
                    if(processed && more)dao.putPending(listOf(task))
                }finally{CatalogEngine.gate.unlock()}
                ProcessQueueState.identityCounts(dao.queueCounts())
                true
                }
                ProcessQueueState.identityActive(null)
                if(completed!=true)break
            }
            Result.success()
        }catch(e:CancellationException){throw e}
        catch(_:Exception){Result.retry()}
        finally{ProcessQueueState.identityActive(null);ProcessQueueState.identityCounts(emptyList());ProcessTrace.plan("background",emptyList())}
    }
}
