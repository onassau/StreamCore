package nl.streamcore

import android.app.Service
import android.content.*
import android.os.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nl.streamcore.ipc.SigningIdentity
import java.util.UUID

/** Generic bundle-knowledge contract v1, independent of any add-on package or transport.
 * The original STATUS, synthetic and single-item operations stay byte-for-byte unchanged. */
internal object BundleWire{
    const val VERSION=1
    const val MAX_ITEMS=64
    const val MAX_PROVIDERS=16
    // Core -> add-on, on the existing discovered capability service.
    const val CAPABILITIES=110
    /** Optional field "priority", 0 to 2; see [KnowledgeSync.priority]. */
    const val SYNC=111
    const val SYNC_STATUS=112
    const val DEVICES=113
    const val PRESENCE=114
    // Live rooms: opaque frames between StreamCore on two devices.
    const val LIVE_ATTACH=115
    const val LIVE_OPEN=116
    const val LIVE_SEND=117
    const val LIVE_CLOSE=118
    /** Add-on -> Core, on the reply target of LIVE_ATTACH. */
    const val LIVE_EVENT=130
    const val CAPABILITY="bundle-sync"
    // Add-on -> Core, on the Core host service.
    const val HOST_SERVICE="nl.streamcore.action.KNOWLEDGE_HOST"
    const val EXPORT=121
    const val PROVIDERS=122
    const val OVERLAP=123
    const val APPLY=124
    const val PROGRESS=125
    /** Whether the user pushed this reference, and the description that goes with it. */
    const val CONTENT=126
    const val APPLY_CONTENT=127
    /** Leaves room for the other fields inside one Binder transaction. */
    const val MAX_CONTENT=400*1024
    const val MAX_WRITES=MAX_ITEMS*BundleKnowledge.MAX_COPIES*8
    const val HOST_RESPONSE=120
    private val peer=Regex("[0-9a-f]{16}")
    fun uuid(value:String?)=value!=null && value.length==36 && runCatching{UUID.fromString(value).toString()==value}.getOrDefault(false)
    fun validPeer(value:String)=peer.matches(value)
    fun device(raw:String):SyncDevice{
        val p=raw.split('|',limit=4);require(raw.length<=200 && p.size==4 && validPeer(p[0]))
        return SyncDevice(p[0],PeerSyncState.valueOf(p[1]),p[2].toLong(),p[3].filterNot{it.isISOControl()}.take(60).ifBlank{p[0].take(4).uppercase()})
    }
    fun devices(values:List<String>?):List<SyncDevice>{
        require(values!=null && values.size<=64)
        return values.map(::device).also{require(it.distinctBy{d->d.id}.size==it.size)}
    }
}
/** Transport progress and durable application are deliberately different states. */
internal enum class PeerSyncState{IDLE,PLANNED,WAITING,ACTIVE,SENT,APPLIED,SAME,NO_MATCH,NO_KNOWLEDGE,CONFLICT,FAILED;
    val done get()=this in setOf(APPLIED,SAME)
    val pending get()=this in setOf(PLANNED,WAITING,ACTIVE,SENT)
}
internal data class SyncDevice(val id:String,val state:PeerSyncState,val updatedAt:Long,val label:String)

/** Bound endpoint for the one add-on that the owner explicitly selected and whose current signer
 * is pinned. It only answers questions about opaque session tokens and applies verified entries
 * through Core policy; the add-on never receives a database handle, title, URL or profile. */
class KnowledgeHostService:Service(){
    private lateinit var worker:HandlerThread
    private lateinit var messenger:Messenger
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val gate=Mutex()
    private val queued=java.util.concurrent.atomic.AtomicInteger()
    internal companion object{
        /** For tests: which question of the add-on got which status, never what it was about. */
        @Volatile var answered:((Int,String)->Unit)?=null
    }
    override fun onCreate(){
        super.onCreate()
        worker=HandlerThread("knowledge-host").apply{start()}
        messenger=Messenger(object:Handler(worker.looper){override fun handleMessage(msg:Message){receive(msg)}})
    }
    override fun onBind(intent:Intent?):IBinder?=if(intent?.action==BundleWire.HOST_SERVICE)messenger.binder else null
    override fun onDestroy(){scope.cancel();worker.quitSafely();super.onDestroy()}

    private fun authorized(uid:Int):Boolean=runCatching{
        val choice=KnowledgeSelection(this).read() ?: return false
        SigningIdentity.ownsUid(this,choice.component.packageName,uid)
    }.getOrDefault(false)

    private fun receive(msg:Message){
        // The pinned caller is verified before any payload is unparcelled.
        val uid=msg.sendingUid;val reply=msg.replyTo ?: return;val op=msg.what
        if(!authorized(uid))return
        val data=Bundle(msg.data)
        val id=runCatching{data.getString("id")}.getOrNull()
        if(!BundleWire.uuid(id))return
        fun send(body:Bundle){
            if(!authorized(uid))return
            body.putString("id",id);body.putInt("version",BundleWire.VERSION);body.putInt("operation",op)
            answered?.invoke(op,body.getString("status").orEmpty())
            runCatching{reply.send(Message.obtain(null,BundleWire.HOST_RESPONSE).apply{this.data=body})}
        }
        fun status(value:String)=Bundle().apply{putString("status",value)}
        if(data.getInt("version")!=BundleWire.VERSION){send(status("INCOMPATIBLE"));return}
        if(queued.incrementAndGet()>8){queued.decrementAndGet();send(status("BUSY"));return}
        scope.launch{
            try{
                val body=withTimeout(25_000L){gate.withLock{handle(op,data)}}
                send(body ?: status("REJECTED"))
            }catch(_:TimeoutCancellationException){send(status("BUSY"))}
            catch(e:CancellationException){throw e}
            catch(_:IllegalArgumentException){send(status("INVALID"))}
            catch(_:Exception){send(status("FAILED"))}
            finally{queued.decrementAndGet();data.getByteArray("key")?.fill(0)}
        }
    }
    private suspend fun handle(op:Int,data:Bundle):Bundle?{
        fun ok()=Bundle().apply{putString("status","OK")}
        val base=setOf("id","version")
        fun fields(vararg names:String)=require(data.keySet()==base+names)
        fun key()=requireNotNull(data.getByteArray("key")).also{require(it.size==32)}
        fun list(name:String,max:Int)=requireNotNull(data.getStringArrayList(name)).also{require(it.size<=max && it.all{v->v.length<=400})}
        val dao=MetadataCacheDb.get(this).knowledge()
        return when(op){
            BundleWire.EXPORT->{
                fields("ref","key")
                val ref=requireNotNull(data.getString("ref"));require(BundleWire.uuid(ref))
                val row=dao.request(ref)
                val entries=if(row==null)emptyList() else if(Parcel.known(row.id))Parcel.of(this,row.id)?.let{BundleKnowledge.open(this).exportAway(row.kind,row.source,it.media,it.type,key(),it.namespace,it.wide)}.orEmpty()
                    else BundleKnowledge.open(this).export(row.kind,row.source,row.id,key())
                ok().apply{putStringArrayList("entries",ArrayList(entries.map{it.encode()}))}
            }
            BundleWire.PROVIDERS->{
                fields("key","providers")
                val common=BundleKnowledge.open(this).commonProviders(list("providers",BundleWire.MAX_PROVIDERS).toSet(),key())
                ok().apply{putStringArrayList("providers",ArrayList(common))}
            }
            BundleWire.OVERLAP->{
                fields("key","items")
                val items=list("items",BundleWire.MAX_ITEMS).map{raw->raw.split(':').let{require(it.size==2 && it.all(ProviderIntersection::validToken));it[0] to it[1]}}.toSet()
                ok().apply{putStringArrayList("items",ArrayList(BundleKnowledge.open(this@KnowledgeHostService).overlap(items,key())))}
            }
            BundleWire.CONTENT->{
                fields("ref")
                val ref=requireNotNull(data.getString("ref"));require(BundleWire.uuid(ref))
                val row=dao.request(ref);val push=row!=null && KnowledgeBatch.ids(row.id)==null
                ok().apply{
                    putBoolean("push",push)
                    if(push && Parcel.known(row!!.id))Parcel.of(this@KnowledgeHostService,row.id)?.let{putByteArray("content",it.content)}
                    else if(push)BundleKnowledge.open(this@KnowledgeHostService).content(row!!.kind,row.source,row.id)?.encode()?.let{putByteArray("content",it)}
                }
            }
            BundleWire.APPLY,BundleWire.APPLY_CONTENT->{
                val extended=op==BundleWire.APPLY_CONTENT
                if(!extended)fields("key","entries") else if(data.containsKey("content"))fields("key","entries","push","content") else fields("key","entries","push")
                val push=!extended || data.getBoolean("push")
                val entries=list("entries",BundleWire.MAX_ITEMS).map(KnowledgeEntry::decode)
                if(entries.any{it.namespace in Parcel.namespaces}){
                    require(entries.distinctBy{it.namespace to it.externalId}.size==1 && entries.distinctBy{it.kind}.size==1)
                    val body=requireNotNull(data.getByteArray("content"));val rows=BundleKnowledge.open(this).locateAway(entries,key())
                    val space=entries[0].namespace;val type=entries[0].externalId;val kind=entries[0].kind
                    val r=ProcessTrace.run(meshReceived(space,type),AppLanguage.context(this).getString(R.string.knowledge_state_active),{r:PeerApplied->TraceResult.SUCCESS to if(r.applied>0)tr("Ontvangen") else tr("Geen wijzigingen")}){when(space){
                        SeriesShareWire.NAMESPACE->SeriesShare.receive(this,type,body)
                        WatchOnWire.NAMESPACE->WatchOn.receive(this,type,body,kind,rows)
                        else->OfflineAway.receive(this,type,body,kind,rows)
                    }}
                    return ok().apply{putInt("applied",r.applied);putInt("same",r.same);putInt("conflict",r.conflict);putInt("rejected",r.rejected);putInt("unavailable",r.unavailable)}
                }
                val content=if(extended && push)data.getByteArray("content")?.let(KnowledgeContent::decode) else null
                val result=ProcessTrace.run(TraceTask("knowledge-receive",PROCESS_MESH,TraceType.SYNC,AppLanguage.context(this).getString(R.string.knowledge_title)),
                    AppLanguage.context(this).getString(R.string.knowledge_state_active),{r:PeerApplied->TraceResult.SUCCESS to "${r.applied} · ${r.same} · ${r.conflict}"}){
                    BundleKnowledge.open(this).apply(entries,key(),push,content)
                }
                ok().apply{putInt("applied",result.applied);putInt("same",result.same);putInt("conflict",result.conflict)
                    putInt("rejected",result.rejected);putInt("unavailable",result.unavailable)}
            }
            BundleWire.PROGRESS->{
                fields("ref","devices")
                val ref=requireNotNull(data.getString("ref"));require(BundleWire.uuid(ref))
                KnowledgeSync.progress(dao,ref,BundleWire.devices(data.getStringArrayList("devices")))
                ok()
            }
            else->null
        }
    }
}
