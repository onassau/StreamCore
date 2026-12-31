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
        set(value){field=value;StreamTo.look();CatchUp.screen(value)}
    /** A TV that plays for this device uses the same provider connection, unless the title is stored here. */
    @Volatile var playing=false
        get()=field || StreamTo.usesProvider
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
    /** Now instead of after ten quiet minutes, see [CatchUp]. [again]: this run ended because Android limits its time. */
    fun catchUp(context:Context,again:Boolean=false){
        val prefs=ResourcePreferences(context)
        if(!prefs.enabled() || (!network(context) && !prefs.background()))return
        WorkManager.getInstance(context).enqueueUniqueWork(NOW,if(again)ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<IdentityBackgroundWorker>().setConstraints(constraints(prefs,network(context))).build())
    }
    fun mayRun(prefs:ResourcePreferences)=prefs.enabled()&&prefs.background()&&!foreground&&!playing&&!busy
    fun mayEnrich(context:Context)=network(context)&&ResourcePreferences(context).enabled()&&!foreground&&!playing&&!busy
}
private const val CATCH_UP_MILLIS=8*60_000L
class IdentityBackgroundWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    override suspend fun doWork():Result=withContext(Dispatchers.IO){
        val prefs=ResourcePreferences(applicationContext)
        PriorityExecution.load(applicationContext)
        fun allowed()=!ProcessTrace.executionPaused.value && (IdentityBackground.mayRun(prefs)||IdentityBackground.mayEnrich(applicationContext))
        if(!allowed())return@withContext Result.success()
        val wm=WorkManager.getInstance(applicationContext)
        fun importing()=wm.getWorkInfosByTag(CatalogWorker.TAG).get().synchronizing()
        // An import comes first. While there is time to catch up, this work follows it.
        fun finished()=if(CatchUp.now && importing())Result.retry() else Result.success()
        if(importing())return@withContext finished()
        try{
            val engine=CatalogEngine(applicationContext)
            val sources=bundleSources(Store(applicationContext).sources())
            if(sources.isEmpty()||sources.size>900)return@withContext Result.success()
            val dao=engine.db.identityIndex()
            val index=ProgressiveIdentityIndex(engine.db,MetadataCacheDb.get(applicationContext),engine.crypto,{if(MetadataPreferences(applicationContext).automatic())ExtensionPreference(applicationContext).read() else null}){ResourcePreferences(applicationContext).posterMode()}
            // Four titles in a normal run. While a stored title plays on the TV it goes on for as long as Android lets it.
            val until=android.os.SystemClock.elapsedRealtime()+CATCH_UP_MILLIS
            var again:Boolean
            do{
            var done=0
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
                done++
            }
            again=CatchUp.now && done>0 && allowed()
            }while(again && android.os.SystemClock.elapsedRealtime()<until)
            if(again)IdentityBackground.catchUp(applicationContext,again=true)
            finished()
        }catch(e:CancellationException){throw e}
        catch(_:Exception){Result.retry()}
        finally{ProcessQueueState.identityActive(null);ProcessQueueState.identityCounts(emptyList());ProcessTrace.plan("background",emptyList())}
    }
}
