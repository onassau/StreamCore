package nl.streamcore

import android.content.*
import android.os.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nl.streamcore.ipc.SigningIdentity
import java.util.UUID

internal enum class KnowledgeAccess{ABSENT,SETUP,CONSENT,INCOMPATIBLE,READY,UNREACHABLE}
internal data class KnowledgeDevices(val access:KnowledgeAccess,val devices:List<SyncDevice> = emptyList())
internal enum class SyncStart{PLANNED,NO_METADATA,UNAVAILABLE,NO_DEVICE,SETUP,INCOMPATIBLE,DEFERRED}

/** One bounded call; the add-on is optional, so every failure is an ordinary outcome. */
internal suspend fun bundleCall(context:Context,choice:KnowledgeChoice,operation:Int,extras:Bundle=Bundle(),timeout:Long=5_000L):Bundle=
    withContext(Dispatchers.Main.immediate){
        require(choice.trusted(context))
        val expected=requireNotNull(SigningIdentity.uid(context,choice.component.packageName))
        require(SigningIdentity.ownsUid(context,choice.component.packageName,expected))
        val id=UUID.randomUUID().toString()
        val ready=CompletableDeferred<Messenger>();val response=CompletableDeferred<Bundle>()
        val reply=Messenger(object:Handler(Looper.getMainLooper()){
            override fun handleMessage(msg:Message){
                if(msg.what!=KnowledgeWire.RESPONSE || msg.sendingUid!=expected || !SigningIdentity.ownsUid(context,choice.component.packageName,expected))return
                runCatching{msg.data.takeIf{it.getString("id")==id && it.getInt("operation")==operation}}.getOrNull()?.let{response.complete(it)}
            }
        })
        val connection=object:ServiceConnection{
            override fun onServiceConnected(name:ComponentName,binder:IBinder){
                if(name==choice.component && choice.trusted(context))ready.complete(Messenger(binder)) else ready.completeExceptionally(IllegalStateException("Capability changed"))
            }
            override fun onServiceDisconnected(name:ComponentName){val e=IllegalStateException("Capability stopped");ready.completeExceptionally(e);response.completeExceptionally(e)}
            override fun onBindingDied(name:ComponentName)=onServiceDisconnected(name)
            override fun onNullBinding(name:ComponentName)=onServiceDisconnected(name)
        }
        val app=context.applicationContext
        try{
            check(app.bindService(Intent(KnowledgeWire.SERVICE).setComponent(choice.component),connection,Context.BIND_AUTO_CREATE))
            withTimeout(timeout){
                ready.await().send(Message.obtain(null,operation).apply{replyTo=reply;data=Bundle(extras).apply{putInt("version",BundleWire.VERSION);putString("id",id)}})
                response.await()
            }
        }finally{runCatching{app.unbindService(connection)}}
    }

/** User intent from a film bundle. Persisted first, then handed to the optional capability; a
 * missing or stopped add-on therefore never loses the request and never blocks Core. */
internal object KnowledgeSync{
    private val lock=Mutex()
    /** An unauthorized caller gets no answer at all, which is indistinguishable from a stopped add-on. */
    suspend fun devices(context:Context):KnowledgeDevices{
        if(withContext(Dispatchers.IO){discoverKnowledgeCapabilities(context)}.isEmpty())return KnowledgeDevices(KnowledgeAccess.ABSENT)
        val choice=withContext(Dispatchers.IO){KnowledgeSelection(context).read()} ?: return KnowledgeDevices(KnowledgeAccess.SETUP)
        return try{
            val r=bundleCall(context,choice,BundleWire.DEVICES)
            when(r.getString("status")){
                "OK"->KnowledgeDevices(KnowledgeAccess.READY,BundleWire.devices(r.getStringArrayList("devices")))
                "CONSENT_REQUIRED"->KnowledgeDevices(KnowledgeAccess.CONSENT)
                else->KnowledgeDevices(KnowledgeAccess.INCOMPATIBLE)
            }
        }catch(e:TimeoutCancellationException){KnowledgeDevices(KnowledgeAccess.UNREACHABLE)}
        catch(e:CancellationException){throw e}
        catch(_:Exception){KnowledgeDevices(KnowledgeAccess.UNREACHABLE)}
    }

    /** Synchronize all authorized devices unless the user picked a subset. Repeating is safe. */
    suspend fun start(context:Context,kind:String,source:String,id:String,targets:Set<String> = emptySet()):SyncStart=lock.withLock{
        withContext(Dispatchers.IO){
            require(targets.all(BundleWire::validPeer) && targets.size<=64)
            val knowledge=BundleKnowledge.open(context)
            when(knowledge.evidence(kind,source,id).state){
                BundleEvidenceState.NO_METADATA->return@withContext SyncStart.NO_METADATA
                BundleEvidenceState.UNAVAILABLE->return@withContext SyncStart.UNAVAILABLE
                BundleEvidenceState.READY->Unit
            }
            val dao=MetadataCacheDb.get(context).knowledge()
            val now=System.currentTimeMillis()
            val old=dao.requests(kind,listOf(source),listOf(id)).firstOrNull()
            val row=KnowledgeRequestRow(old?.ref ?: UUID.randomUUID().toString(),kind,source,id,old?.createdAt ?: now,now,"PLANNED",targets.sorted().joinToString(","))
            dao.putRequest(row);dao.trimRequests();dao.trimPeers()
            submit(context,row)
        }
    }
    /** How soon somebody expects this on the other device. It only decides about the order, never about whether it arrives. */
    internal fun priority(row:String)=when{
        // Somebody holds a device in the hand and waits: "Watch here?" and the reply to it.
        WatchOnWire.parse(row)?.first.let{it==WatchOnWire.ASK || it==WatchOnWire.ANSWER}->2
        // Goes along in the background: automatic batches, changes to a film series, and where somebody stopped.
        KnowledgeBatch.ids(row)!=null || SeriesShareWire.parse(row)!=null || WatchOnWire.parse(row)!=null || AwayWire.parse(row).let{it!=null && it.first!=AwayWire.WISH}->0
        // Somebody pressed a button for this one title.
        else->1
    }
    internal suspend fun submit(context:Context,row:KnowledgeRequestRow):SyncStart{
        val dao=MetadataCacheDb.get(context).knowledge()
        val choice=KnowledgeSelection(context).read() ?: return SyncStart.SETUP
        val result=try{
            suspend fun ask(priority:Int)=bundleCall(context,choice,BundleWire.SYNC,Bundle().apply{
                putString("ref",row.ref);putStringArrayList("targets",ArrayList(row.targets.split(',').filter{it.isNotBlank()}))
                if(priority>0)putInt("priority",priority)
            })
            val priority=priority(row.id)
            // An add-on that does not know the field refuses it before it stores anything; there the request waits its turn.
            ask(priority).let{if(priority>0 && it.getString("status")=="INVALID")ask(0) else it}
        }catch(e:TimeoutCancellationException){return SyncStart.DEFERRED}
        catch(e:CancellationException){throw e}
        catch(_:Exception){return SyncStart.DEFERRED}
        return when(result.getString("status")){
            "OK"->{
                val devices=runCatching{BundleWire.devices(result.getStringArrayList("devices"))}.getOrNull() ?: return SyncStart.INCOMPATIBLE
                dao.requestState(row.ref,"SUBMITTED",System.currentTimeMillis())
                progress(dao,row.ref,devices)
                SyncStart.PLANNED
            }
            // Stays planned: it is submitted automatically once a device has been paired.
            "NO_DEVICE"->SyncStart.NO_DEVICE
            "CONSENT_REQUIRED"->SyncStart.SETUP
            else->SyncStart.INCOMPATIBLE
        }
    }
    suspend fun progress(dao:KnowledgeDao,ref:String,devices:List<SyncDevice>){
        if(dao.request(ref)==null)return
        val known=dao.peers(ref).associateBy{it.peer}
        val rows=devices.filter{d->d.state!=PeerSyncState.IDLE && (known[d.id]?.updatedAt ?: 0L)<=d.updatedAt}
            .map{KnowledgePeerRow(ref,it.id,it.label,it.state.name,it.updatedAt)}
        if(rows.isNotEmpty())dao.putPeers(rows)
    }
    suspend fun resubmit(context:Context)=lock.withLock{
        withContext(Dispatchers.IO){
            for(row in MetadataCacheDb.get(context).knowledge().unsubmitted())if(submit(context,row)!=SyncStart.PLANNED)break
        }
    }
}

/** While Core is on screen the add-on may receive and deliver for it. This is a plain binding:
 * Core does not start, wait for or depend on the add-on and keeps no lock while it is absent. */
internal class KnowledgePresence(context:Context){
    private val app=context.applicationContext
    private var connection:ServiceConnection?=null
    private var job:Job?=null
    private var automatic:Job?=null
    fun start(scope:CoroutineScope){
        if(connection!=null || job?.isActive==true)return
        job=scope.launch{
            val choice=withContext(Dispatchers.IO){runCatching{KnowledgeSelection(app).read()}.getOrNull()} ?: return@launch
            val link=object:ServiceConnection{
                override fun onServiceConnected(name:ComponentName,binder:IBinder){
                    if(name!=choice.component || !choice.trusted(app))return
                    runCatching{Messenger(binder).send(Message.obtain(null,BundleWire.PRESENCE).apply{
                        // A reply target is part of the contract; presence itself needs no answer.
                        replyTo=Messenger(Handler(Looper.getMainLooper()))
                        data=Bundle().apply{putInt("version",BundleWire.VERSION);putString("id",UUID.randomUUID().toString())}
                    })}
                    LiveSwipe.connected(app,Messenger(binder),choice)
                    automatic?.cancel()
                    automatic=scope.launch{
                        try{KnowledgeSync.resubmit(app)}catch(e:CancellationException){throw e}catch(_:Exception){}
                        try{SeriesShare.catchUp(app)}catch(e:CancellationException){throw e}catch(_:Exception){}
                        KnowledgeAutoSync.run(app)
                    }
                }
                override fun onServiceDisconnected(name:ComponentName)=LiveSwipe.disconnected()
                /** After an update or a forced stop the old binding never returns by itself. */
                override fun onBindingDied(name:ComponentName){
                    if(connection!==this)return
                    stop();job=scope.launch{delay(2_000);job=null;start(scope)}
                }
            }
            if(runCatching{app.bindService(Intent(KnowledgeWire.SERVICE).setComponent(choice.component),link,Context.BIND_AUTO_CREATE)}.getOrDefault(false))connection=link
            else runCatching{app.unbindService(link)}
        }
    }
    fun stop(){
        job?.cancel();job=null;automatic?.cancel();automatic=null
        connection?.let{runCatching{app.unbindService(it)};LiveSwipe.disconnected()};connection=null
    }
}
