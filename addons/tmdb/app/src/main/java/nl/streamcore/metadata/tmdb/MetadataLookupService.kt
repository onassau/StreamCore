package nl.streamcore.metadata.tmdb

import android.app.Service
import android.content.Intent
import android.os.*
import nl.streamcore.ipc.MetadataWire as W
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors

/** No Activity launches, no background scheduler; one authorized interactive request at a time. */
class MetadataLookupService:Service(){
    private data class Candidate(val handle:String,val match:Match)
    private data class Session(val uid:Int,val owner:IBinder,val id:String,val query:Lookup,
        val expires:Long,val candidates:Map<String,Candidate>)
    private data class Request(val uid:Int,val id:String,val op:Int,val reply:Messenger,val data:Bundle)
    private data class Result(val status:String,val data:Bundle=Bundle(),val session:Session?=null)
    private lateinit var pairing:HostPairing
    private lateinit var credentials:CredentialStore
    private val api=TmdbClient()
    private val artwork=ArtworkClient()
    private val worker=Executors.newSingleThreadExecutor()
    private val main=Handler(Looper.getMainLooper())
    private var active:Request?=null
    @Volatile private var cancelled=false
    private var session:Session?=null
    @Volatile private var destroyed=false
    private var death:IBinder.DeathRecipient?=null
    private var owner:IBinder?=null
    private val messenger=Messenger(object:Handler(Looper.getMainLooper()){
        override fun handleMessage(msg:Message){receive(msg)}
    })
    override fun onCreate(){
        super.onCreate()
        pairing=HostPairing(this)
        credentials=CredentialStore(this)
    }
    override fun onBind(intent:Intent?):IBinder?=if(intent?.action==W.SERVICE)messenger.binder else null
    private fun configured()=File(filesDir,"approved_logo.png").isFile &&
        getSharedPreferences("acceptance_policy",MODE_PRIVATE).getBoolean("reviewed",false)
    private fun respond(r:Request,result:Result){
        try{
            val data=Bundle(result.data).apply{
                putInt("version",W.VERSION);putString("id",r.id);putInt("operation",r.op);putString("status",result.status)
            }
            r.reply.send(Message.obtain(null,W.RESPONSE).apply{this.data=data})
        }catch(_:Exception){/* Caller disappeared. No retry or logging. */}
    }
    private fun receive(msg:Message){
        val reply=msg.replyTo ?: return
        val b=runCatching{msg.data}.getOrNull() ?: return
        val id=runCatching{b.getString("id")}.getOrNull() ?: return
        if(!W.validId(id))return
        val r=Request(msg.sendingUid,id,msg.what,reply,b)
        try{
            if(b.getInt("version",-1)!=W.VERSION){respond(r,Result(W.INCOMPATIBLE));return}
            if(!pairing.authorized(r.uid)){respond(r,Result(W.UNPAIRED));return}
            if(r.op==W.CANCEL){
                if(active?.let{it.uid==r.uid && it.reply.binder==reply.binder && it.id==b.getString("target")}==true){
                    cancelled=true;api.cancel();artwork.cancel()
                }
                respond(r,Result(W.OK));return
            }
            if(r.op==W.STATUS){
                // Credential decryption is performed on the worker, not the Binder handler.
                if(active!=null){respond(r,Result(W.BUSY));return}
                start(r){token->
                    Result(if(token!=null)W.OK else W.SETUP_REQUIRED,Bundle().apply{putString("capabilities",W.CAPABILITIES)})
                };return
            }
            if(r.op !in setOf(W.SEARCH,W.DETAILS,W.ARTWORK)){respond(r,Result(W.INVALID));return}
            if(active!=null){respond(r,Result(W.BUSY));return}
            if(r.op==W.SEARCH){
                val q=Lookup(b.getString("title").orEmpty(),b.getString("kind").orEmpty(),
                    b.getInt("year",0).takeIf{it!=0},b.getString("language").orEmpty())
                if(!q.valid()){respond(r,Result(W.INVALID));return}
                session=null
                start(r){token->if(token==null)Result(W.SETUP_REQUIRED) else search(r,q,token)}
                return
            }
            val s=session
            val handle=b.getString("handle")
            val candidate=handle?.let{s?.candidates?.get(it)}
            if(s==null || s.uid!=r.uid || s.owner!=reply.binder || s.id!=b.getString("session") ||
                SystemClock.elapsedRealtime()>=s.expires || candidate==null){
                respond(r,Result(W.EXPIRED));return
            }
            if(r.op==W.ARTWORK){
                start(r){token->
                    if(token==null)Result(W.SETUP_REQUIRED) else Result(W.OK,Bundle().apply{
                        putString("handle",candidate.handle)
                        artwork.fetch(candidate.match.posterPath,false)?.let{putByteArray("poster",it)}
                    })
                }
            }else start(r){token->if(token==null)Result(W.SETUP_REQUIRED) else details(s,candidate,token)}
        }catch(_:Exception){respond(r,Result(W.INVALID))}
    }
    private fun watch(binder:IBinder){
        if(owner==binder)return
        death?.let{old->runCatching{owner?.unlinkToDeath(old,0)}}
        session=null
        owner=binder
        val recipient=IBinder.DeathRecipient{main.post{
            if(owner==binder){
                session=null;cancelled=true;api.cancel();artwork.cancel();owner=null;death=null
            }
        }}
        try{binder.linkToDeath(recipient,0);death=recipient}
        catch(e:Exception){owner=null;death=null;throw e}
    }
    private fun start(r:Request,task:(String?)->Result){
        watch(r.reply.binder)
        active=r;cancelled=false
        worker.execute{
            val result=runCatching{
                val token=if(configured())credentials.read() else null
                if(cancelled || destroyed)Result(W.CANCELLED) else task(token)
            }.getOrElse{Result(W.FAILED)}
            main.post{
                if(destroyed)return@post
                active=null
                if(cancelled || !pairing.authorized(r.uid) || !r.reply.binder.isBinderAlive){
                    session=null
                    if(!cancelled)respond(r,Result(W.UNPAIRED))
                }else{
                    result.session?.let{session=it}
                    respond(r,result)
                }
            }
        }
    }
    private fun search(r:Request,q:Lookup,token:String):Result=when(val outcome=api.search(q,token)){
        is SearchOutcome.Results->{
            val candidates=outcome.matches.take(W.MAX_CANDIDATES).map{Candidate(UUID.randomUUID().toString(),it)}
            val s=Session(r.uid,r.reply.binder,UUID.randomUUID().toString(),q,
                SystemClock.elapsedRealtime()+W.SESSION_MS,candidates.associateBy{it.handle})
            val rows=JSONArray(candidates.map{c->
                val m=c.match
                JSONObject().put("handle",c.handle).put("title",m.title).put("kind",m.kind)
                    .put("year",m.year ?: JSONObject.NULL).put("overview",m.overview.take(240))
                    .put("originalTitle",m.originalTitle ?: JSONObject.NULL)
                    .put("rating",m.rating ?: JSONObject.NULL).put("votes",m.votes ?: JSONObject.NULL)
            }).toString()
            if(rows.length>W.MAX_CANDIDATE_JSON)Result(W.FAILED)
            else Result(W.OK,Bundle().apply{putString("session",s.id);putString("candidates",rows)},s)
        }
        is SearchOutcome.Backoff->Result(W.RATE_LIMIT,Bundle().apply{putLong("retrySeconds",outcome.seconds)})
        SearchOutcome.Rejected->Result(W.REJECTED)
        SearchOutcome.Failed->Result(W.FAILED)
    }
    private fun details(s:Session,c:Candidate,token:String):Result=when(val response=api.details(c.match,s.query.language,token)){
        is ApiOutcome.Data->{
            val detail=mapDetails(c.match,response.json,s.query.language)
            val m=detail.match
            // Images use fixed origin, bounded bytes and no token. Failure does not discard text.
            val poster=if(!cancelled && !destroyed)artwork.fetch(detail.posterPath,false) else null
            val backdrop=if(!cancelled && !destroyed)artwork.fetch(detail.backdropPath,true) else null
            Result(W.OK,Bundle().apply{
                putString("handle",c.handle);putString("provider","TMDB");putString("externalId",m.id)
                putString("title",m.title);putString("kind",m.kind);putInt("year",m.year ?: 0)
                putString("overview",m.overview);putString("details",detail.details);putString("extended",detail.extended)
                m.rating?.let{putDouble("rating",it)};m.votes?.let{putInt("votes",it)}
                poster?.let{putByteArray("poster",it)};backdrop?.let{putByteArray("backdrop",it)}
            })
        }
        is ApiOutcome.Backoff->Result(W.RATE_LIMIT,Bundle().apply{putLong("retrySeconds",response.seconds)})
        ApiOutcome.Rejected->Result(W.REJECTED)
        ApiOutcome.Failed->Result(W.FAILED)
    }
    override fun onUnbind(intent:Intent?):Boolean{
        session=null;cancelled=true;api.cancel();artwork.cancel()
        death?.let{d->runCatching{owner?.unlinkToDeath(d,0)}}
        owner=null;death=null
        return false
    }
    override fun onDestroy(){
        destroyed=true;api.cancel();artwork.cancel();worker.shutdownNow()
        death?.let{d->runCatching{owner?.unlinkToDeath(d,0)}}
        owner=null;death=null
        super.onDestroy()
    }
}
