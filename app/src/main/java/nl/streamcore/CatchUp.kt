package nl.streamcore

import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest

/** A stored title that plays on a TV leaves the provider alone. On the charger this device has nothing better to do than its own work. */
internal fun catchUpMoment(session:StreamToSession?,plugged:Boolean):Boolean=
    plugged && session!=null && session.item.kept!=null && session.stage==StreamToStage.ACTIVE && session.online && !session.resting

/**
 * The best moment for what usually waits: somebody watches a stored title on the TV, and this device is on the charger.
 * Sources that are due are synchronized, and background work does not wait for ten quiet minutes. Every choice of the user
 * stays in force: what is switched off stays off, and a synchronization on Wi-Fi only still waits for Wi-Fi.
 */
internal object CatchUp{
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
    private val visible=MutableStateFlow(false)
    @Volatile var now=false
        private set
    private var job:Job?=null
    fun screen(shown:Boolean){visible.value=shown}
    /** A device without a battery is always on the mains. */
    @Synchronized fun follow(context:Context,session:StreamToSession?,plugged:Boolean=batteryState(context)?.second ?: true){
        val on=catchUpMoment(session,plugged)
        if(on==now)return
        now=on;job?.cancel();job=null
        if(!on)return
        val app=context.applicationContext
        job=scope.launch{
            launch{attempt{CatalogWorker.enqueueDue(app)}}
            // With the app on screen these run already.
            visible.collectLatest{shown->if(!shown)coroutineScope{
                attempt{IdentityBackground.catchUp(app)}
                launch{attempt{Collections.run(app)}}
                launch{attempt{KnowledgeAutoSync.run(app)}}
            }}
        }
    }
    private suspend fun attempt(block:suspend ()->Unit){try{block()}catch(e:CancellationException){throw e}catch(_:Exception){/* The next start of the app does it. */}}
}
