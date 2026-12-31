package nl.streamcore

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock

/** A synchronization that waits for Wi-Fi or the charger does nothing yet, so nothing else has to wait for it. */
internal fun List<WorkInfo>.synchronizing()=any{it.state==WorkInfo.State.RUNNING}
/** Planned at the start of the app under the user's own conditions. What somebody asks for by hand never has these. */
internal fun WorkInfo.waitsForMoment()=!state.isFinished && state!=WorkInfo.State.RUNNING &&
    (constraints.requiredNetworkType==NetworkType.UNMETERED || constraints.requiresCharging())
/** What a synchronization in the queue is waiting for. */
internal fun WorkInfo.waitingFor():String{
    val wifi=constraints.requiredNetworkType==NetworkType.UNMETERED
    return when{
        wifi && constraints.requiresCharging()->tr("Wacht op wifi en de oplader")
        wifi->tr("Wacht op wifi")
        constraints.requiresCharging()->tr("Wacht op de oplader")
        constraints.requiredNetworkType==NetworkType.CONNECTED->tr("Wacht op internet")
        else->tr("In wachtrij")
    }
}

/** What Android said about going on with a notification. [REFUSED]: from the background it may say no, or after six hours a day. */
internal enum class LongRun{ALLOWED,REFUSED}
internal suspend fun askLongRun(ask:suspend ()->Unit):LongRun=try{ask();LongRun.ALLOWED}
    catch(e:CancellationException){throw e}
    // ForegroundServiceStartNotAllowedException, which exists since Android 12 only.
    catch(_:IllegalStateException){currentCoroutineContext().ensureActive();LongRun.REFUSED}
/** Without the notification Android gives a short time only. An import that never fits in must not start all over for ever. */
internal const val SHORT_RUNS=3

class CatalogWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params) {
    override suspend fun doWork():Result = withContext(Dispatchers.IO) {
        val id=inputData.getString("source") ?: return@withContext Result.failure()
        val guide=inputData.getBoolean("guide",false)
        var selection=runCatching{SyncSelection.fromInput(if(inputData.hasKeyWithValueOfType<Int>("selection"))inputData.getInt("selection",0) else null,guide).copy(portion=inputData.getBoolean("portion",false))}.getOrElse{return@withContext Result.failure()}
        val metrics=if(ImportDiagnostics.enabled(applicationContext))ImportMetrics() else null
        val entered=android.os.SystemClock.elapsedRealtimeNanos()
        val enqueued=inputData.getLong("enqueueElapsed",-1L)
        if(enqueued>=0 && enqueued<=entered)metrics?.add(tr("Wachtrij tot workerstart"),entered-enqueued)
        var outcome=tr("Geannuleerd")
        if(inputData.getBoolean("startup",false))ProcessTrace.awaitExecution()
        val trace=ProcessTrace.begin(TraceTask("sync:"+id,"sync",TraceType.SYNC,tr("Catalogussynchronisatie")),tr("Wacht op catalogusmutex"))
        try{
        CatalogEngine.gate.withLock {
            metrics?.add(tr("Wachttijd catalogus-Mutex"),android.os.SystemClock.elapsedRealtimeNanos()-entered)
            try {
                val s=Store(applicationContext).sources().find{it.id==id && it.enabled} ?: run{outcome=tr("Bron niet actief");return@withLock Result.success()}
                if(inputData.getBoolean("startup",false)){
                    val prefs=TimelinePreferences(applicationContext)
                    val due=dueTimelineMask(prefs.startupMask(id) and selection.mask,CatalogDb.open(applicationContext).timeline().cursors(id),System.currentTimeMillis(),prefs.interval())
                    if(due==0){outcome=tr("Nog niet nodig");return@withLock Result.success()}
                    selection=SyncSelection(due)
                }
                ProcessTrace.phase(trace,tr("Catalogus / EPG importeren"))
                // The import itself does not need the permission; the previous catalog stays in use until the new one is complete.
                if(askLongRun{setForeground(getForegroundInfo())}==LongRun.REFUSED && runAttemptCount>=SHORT_RUNS)
                    throw GuideImportException(tr("Android gaf op de achtergrond te weinig tijd. Je catalogus is behouden; met StreamCore open lukt het wel."))
                val engine=CatalogEngine(applicationContext,metrics)
                val complete=engine.sync(s,selection)
                if(selection.mediaKinds.isNotEmpty())engine.alignAccounts()
                if(complete){outcome=tr("Geslaagd");if(!DemoProvider.matches(s) && selection.mediaKinds.isNotEmpty())DemoProvider.replace(applicationContext,engine);Result.success()} else {outcome=tr("Onvolledig");Result.failure()}
            } catch(e:CancellationException) {
                withContext(NonCancellable){CatalogDb.open(applicationContext).catalog().cancelRunning(id)}
                throw e
            }
            catch(e:Exception) {
                outcome=tr("Mislukt")
                val dao=CatalogDb.open(applicationContext).catalog()
                dao.interrupt(id)
                dao.progress(ImportProgress(id,if(selection.mediaKinds.isEmpty()) "EPG" else "IMPORT",0,"failed",syncError(tr("Import"),e)))
                Result.failure()
            }
        }
        // New or vanished titles reach every collection without fetching an external list again.
        .also{if(outcome==tr("Geslaagd"))try{Collections.updateAvailability(applicationContext)}catch(e:CancellationException){throw e}catch(_:Exception){}}
        }finally{ProcessTrace.finish(trace,when(outcome){tr("Geslaagd"),tr("Bron niet actief"),tr("Nog niet nodig")->TraceResult.SUCCESS;tr("Geannuleerd")->TraceResult.CANCELLED;else->TraceResult.FAILED},outcome);metrics?.let{ImportDiagnostics.save(applicationContext,it.report(outcome))}}
    }
    override suspend fun getForegroundInfo():ForegroundInfo {
        val mgr=applicationContext.getSystemService(NotificationManager::class.java)
        val channel="catalog-sync"
        mgr.createNotificationChannel(NotificationChannel(channel,tr("Catalogussynchronisatie"),NotificationManager.IMPORTANCE_LOW))
        val notification=Notification.Builder(applicationContext,channel)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(tr("StreamCore synchroniseert"))
            .setContentText(tr("Catalogus of EPG importeren"))
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null,tr("Annuleren"),WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)).build())
            .build()
        val number=0x53000000 or (id.hashCode() and 0x00ffffff)
        return if(Build.VERSION.SDK_INT>=29) ForegroundInfo(number,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else ForegroundInfo(number,notification)
    }
    companion object {
        const val TAG="streamcore-catalog"
        fun name(id:String)="catalog-$id"
        fun enqueue(context:Context,source:Source,guide:Boolean)=enqueue(context,source,SyncSelection.legacy(guide))
        /** [replace]: what waits for its moment makes way, because somebody asked for a synchronization now. */
        fun enqueue(context:Context,source:Source,selection:SyncSelection,startup:Boolean=false,replace:Boolean=false) {
            val prefs=TimelinePreferences(context)
            val request=OneTimeWorkRequestBuilder<CatalogWorker>()
                .setInputData(workDataOf("source" to source.id,"selection" to selection.mask,"portion" to selection.portion,"startup" to startup,"enqueueElapsed" to android.os.SystemClock.elapsedRealtimeNanos()))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(if(DemoProvider.matches(source))NetworkType.NOT_REQUIRED else if(startup && prefs.unmetered())NetworkType.UNMETERED else NetworkType.CONNECTED).setRequiresCharging(startup && prefs.charging()).build())
                .addTag(TAG).addTag(name(source.id)).build()
            WorkManager.getInstance(context).enqueueUniqueWork(name(source.id),if(replace)ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,request)
        }
        /** What the user wants to be kept up to date, and has not been for long enough. Its own conditions stay in force. */
        internal suspend fun enqueueDue(context:Context)=withContext(Dispatchers.IO){
            val app=context.applicationContext;val prefs=TimelinePreferences(app);val now=System.currentTimeMillis()
            val timeline=CatalogDb.open(app).timeline()
            val due=CatalogEngine.gate.withLock{
                pruneTimeline(timeline,now,prefs.days())
                Store(app).sources().filter{it.enabled}.mapNotNull{source->
                    val mask=dueTimelineMask(prefs.startupMask(source.id),timeline.cursors(source.id),now,prefs.interval())
                    if(mask==0)null else source to SyncSelection(mask)
                }
            }
            for((source,selection) in due)enqueue(app,source,selection,startup=true)
        }
        fun cancel(context:Context,id:String) { WorkManager.getInstance(context).cancelUniqueWork(name(id)) }
    }
}
