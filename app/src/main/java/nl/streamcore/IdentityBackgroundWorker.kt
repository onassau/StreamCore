package nl.streamcore

import android.content.Context
import androidx.work.*
import kotlinx.coroutines.*
import java.util.concurrent.TimeUnit

/** Best-effort continuation of existing queued local work, never a network sweep. */
internal object IdentityBackground{
    private const val NAME="streamcore-pmii-local"
    @Volatile var foreground=false
    @Volatile var playing=false
    @Volatile var busy=false
    fun schedule(context:Context){
        val prefs=ResourcePreferences(context);val wm=WorkManager.getInstance(context)
        if(!prefs.enabled()||!prefs.background()){wm.cancelUniqueWork(NAME);return}
        val request=PeriodicWorkRequestBuilder<IdentityBackgroundWorker>(15,TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).setRequiresStorageNotLow(true)
                .setRequiresCharging(prefs.charging()).build()).build()
        wm.enqueueUniquePeriodicWork(NAME,ExistingPeriodicWorkPolicy.UPDATE,request)
    }
    fun mayRun(prefs:ResourcePreferences)=prefs.enabled()&&prefs.background()&&!foreground&&!playing&&!busy
}
class IdentityBackgroundWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    override suspend fun doWork():Result=withContext(Dispatchers.IO){
        val prefs=ResourcePreferences(applicationContext)
        if(!IdentityBackground.mayRun(prefs))return@withContext Result.success()
        val wm=WorkManager.getInstance(applicationContext)
        val importing=wm.getWorkInfosByTag(CatalogWorker.TAG).get().any{!it.state.isFinished}
        if(importing || !CatalogEngine.gate.tryLock())return@withContext Result.success()
        try{
            val engine=CatalogEngine(applicationContext)
            val sources=Store(applicationContext).sources().filter{it.enabled}.map{it.id}
            if(sources.isEmpty()||sources.size>900)return@withContext Result.success()
            val dao=engine.db.identityIndex()
            seedCatalogBuckets(applicationContext,dao,sources,prefs.posterMode())
            val tasks=dao.next(8)
            if(tasks.isEmpty())return@withContext Result.success()
            val index=ProgressiveIdentityIndex(engine.db,MetadataCacheDb.get(applicationContext),engine.crypto,{if(MetadataPreferences(applicationContext).automatic())ExtensionPreference(applicationContext).read() else null}){ResourcePreferences(applicationContext).posterMode()}
            val budget=IndexBudget(prefs.budgetMiB()*MIB,dao.estimatedBytes())
            for(task in tasks){
                ensureActive()
                if(!IdentityBackground.mayRun(prefs))break
                index.process(task,sources,budget)
            }
            Result.success()
        }catch(e:CancellationException){throw e}
        catch(_:Exception){Result.retry()}
        finally{CatalogEngine.gate.unlock()}
    }
}
