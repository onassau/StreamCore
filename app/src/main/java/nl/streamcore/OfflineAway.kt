package nl.streamcore

import android.content.Context
import androidx.work.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nl.streamcore.ipc.OfflineReason
import nl.streamcore.ipc.OfflineState
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Making titles ready on another device of the household. A wish names a title that both devices have in their own
 * catalogue, and the other device fetches it itself, with its own account. No address, password or video goes along.
 *
 * It travels as an ordinary bundle of [KnowledgeSync], so trust, queueing and retries are those of every synchronization.
 * Its tokens are made under a key of their own: a version of StreamCore that does not know wishes finds nothing in common
 * and ends there, instead of taking one for metadata.
 */
internal object AwayWire{
    const val VERSION=1
    const val NAMESPACE="streamcore.offline"
    const val WISH="wish"
    const val REPORT="report"
    const val MAX_EPISODES=400
    private const val WISH_ROW="away:"
    private const val REPORT_ROW="away-report:"
    fun key(session:ByteArray):ByteArray=Mac.getInstance("HmacSHA256").run{init(SecretKeySpec(session,"HmacSHA256"));doFinal("SC-OFFLINE-AWAY-1".toByteArray(Charsets.US_ASCII))}
    fun wishRow(id:String)=WISH_ROW+id
    fun reportRow(id:String)=REPORT_ROW+id
    /** The bundle that carries the answer to a wish. */
    fun reportRef(id:String)=UUID.nameUUIDFromBytes((REPORT_ROW+id).toByteArray(Charsets.US_ASCII)).toString()
    /** Kind of message and wish behind a stored request; null for every other request. */
    fun parse(row:String):Pair<String,String>?=when{
        row.startsWith(WISH_ROW)->WISH to row.removePrefix(WISH_ROW)
        row.startsWith(REPORT_ROW)->REPORT to row.removePrefix(REPORT_ROW)
        else->null
    }?.takeIf{BundleWire.uuid(it.second)}
    fun code(e:EpisodeKey)="${e.season}x${e.number}"
    private val episode=Regex("([0-9]{1,5})x([0-9]{1,5})")
    fun episode(code:String)=episode.matchEntire(code)?.destructured?.let{(s,n)->EpisodeKey(s.toInt(),n.toInt())}
}

/** Where one film (code "") or episode stands on the other device. */
internal enum class AwayState{SEARCHING,QUEUED,LOADING,PAUSED,WAITING,READY,FAILED,MISSING,REMOVED;
    /** Nothing more happens by itself. */
    val settled get()=this in setOf(READY,MISSING,REMOVED)
}
internal data class AwayAsk(val id:String,val revision:Int,val episodes:Set<EpisodeKey>,val trip:OfflineTrip?=null,val stop:Boolean=false){
    fun encode()=JSONObject().put("v",AwayWire.VERSION).put("id",id).put("rev",revision).put("episodes",JSONArray(episodes.map(AwayWire::code))).put("stop",stop)
        .apply{trip?.let{put("trip",JSONObject().put("name",it.name).put("departure",it.departure).put("minutes",it.minutes).apply{if(it.language.isNotBlank())put("language",it.language)})}}.toString().toByteArray(Charsets.UTF_8)
    companion object{
        fun decode(bytes:ByteArray)=JSONObject(String(bytes,Charsets.UTF_8)).let{o->
            require(o.getInt("v")==AwayWire.VERSION && BundleWire.uuid(o.getString("id")))
            val list=o.getJSONArray("episodes");require(list.length()<=AwayWire.MAX_EPISODES)
            AwayAsk(o.getString("id"),o.getInt("rev").also{require(it>0)},(0 until list.length()).map{requireNotNull(AwayWire.episode(list.getString(it)))}.toSet(),
                o.optJSONObject("trip")?.let{t->OfflineTrip(t.getString("name").take(80),t.getLong("departure"),t.getInt("minutes").coerceIn(OfflineTrip.LENGTHS),language=t.optString("language").takeIf{it.matches(Regex("[a-z]{2,3}"))}.orEmpty())},o.optBoolean("stop"))
        }
    }
}
/** Where somebody was on the other device. An older StreamCore does not read it. */
internal data class AwayPlace(val position:Long,val duration:Long,val at:Long,val seen:Boolean){
    fun encode()=JSONArray(listOf(position,duration,at,if(seen)1 else 0))
    companion object{
        fun decode(a:JSONArray)=AwayPlace(a.getLong(0),a.getLong(1),a.getLong(2),a.getInt(3)==1).also{require(a.length()==4 && it.position>=0 && it.duration>=0 && it.at>0 && (it.duration==0L || it.position<=it.duration))}
        fun map(o:JSONObject?)=o?.keys()?.asSequence()?.associateWith{code->require(code.isEmpty() || AwayWire.episode(code)!=null);decode(o.getJSONArray(code))}.orEmpty()
        fun json(m:Map<String,AwayPlace>)=JSONObject().also{o->m.forEach{(code,p)->o.put(code,p.encode())}}
    }
}
internal data class AwayReport(val id:String,val revision:Int,val items:Map<String,AwayState>,val places:Map<String,AwayPlace> = emptyMap()){
    val ready get()=items.values.count{it==AwayState.READY}
    fun encode()=JSONObject().put("v",AwayWire.VERSION).put("id",id).put("rev",revision).put("items",JSONObject().also{o->items.forEach{(code,s)->o.put(code,s.name)}}).apply{if(places.isNotEmpty())put("places",AwayPlace.json(places))}.toString().toByteArray(Charsets.UTF_8)
    companion object{
        fun decode(bytes:ByteArray)=JSONObject(String(bytes,Charsets.UTF_8)).let{o->
            require(o.getInt("v")==AwayWire.VERSION && BundleWire.uuid(o.getString("id")))
            val items=o.getJSONObject("items");require(items.length() in 1..AwayWire.MAX_EPISODES)
            AwayReport(o.getString("id"),o.getInt("rev"),items.keys().asSequence().associateWith{code->require(code.isEmpty() || AwayWire.episode(code)!=null);AwayState.valueOf(items.getString(code))},AwayPlace.map(o.optJSONObject("places")))
        }
    }
}

/** What this device asked of another one, with the last answer. */
internal data class AwayWish(val ask:AwayAsk,val peer:String,val label:String,val kind:String,val source:String,val media:String,val title:String,val at:Long,val report:AwayReport?=null,val taken:Long=0){
    val id get()=ask.id
    val size get()=if(kind==MediaKind.MOVIE.name)1 else ask.episodes.size
    val current get()=report?.takeIf{it.revision==ask.revision}
    /** What was watched there since the last time that it was taken over here. */
    val news get()=current?.places.orEmpty().filterValues{it.at>taken}
    fun encode()=JSONObject().put("ask",String(ask.encode())).put("peer",peer).put("label",label).put("kind",kind).put("source",source).put("media",media).put("title",title).put("at",at).put("taken",taken).apply{report?.let{put("report",String(it.encode()))}}
    companion object{fun decode(o:JSONObject)=AwayWish(AwayAsk.decode(o.getString("ask").toByteArray()),o.getString("peer"),o.getString("label"),o.getString("kind"),o.getString("source"),o.getString("media"),o.getString("title"),o.getLong("at"),
        o.optString("report").takeIf{it.isNotEmpty()}?.let{AwayReport.decode(it.toByteArray())},o.optLong("taken"))}
}
/** What another device asked of this one. [stored]: the title on the shelf for each part that was put in the queue here. */
internal data class AwayTask(val ask:AwayAsk,val kind:String,val source:String,val media:String,val at:Long,val stored:Map<String,String> = emptyMap(),val states:Map<String,AwayState> = emptyMap(),val told:Boolean=false,val closed:Boolean=false,val places:Map<String,AwayPlace> = emptyMap()){
    val id get()=ask.id
    val codes get()=if(kind==MediaKind.MOVIE.name)setOf("") else ask.episodes.map(AwayWire::code).toSet()
    fun encode()=JSONObject().put("ask",String(ask.encode())).put("kind",kind).put("source",source).put("media",media).put("at",at).put("stored",JSONObject(stored)).put("states",JSONObject(states.mapValues{it.value.name})).put("told",told).put("closed",closed).put("places",AwayPlace.json(places))
    companion object{fun decode(o:JSONObject)=AwayTask(AwayAsk.decode(o.getString("ask").toByteArray()),o.getString("kind"),o.getString("source"),o.getString("media"),o.getLong("at"),
        o.getJSONObject("stored").let{s->s.keys().asSequence().associateWith(s::getString)},o.getJSONObject("states").let{s->s.keys().asSequence().associateWith{AwayState.valueOf(s.getString(it))}},o.optBoolean("told"),o.optBoolean("closed"),AwayPlace.map(o.optJSONObject("places")))}
}
internal data class AwayBook(val wishes:List<AwayWish> = emptyList(),val tasks:List<AwayTask> = emptyList(),val loaded:Boolean=false){
    /** A wish that was called off stays only until the other device knows. */
    val shown get()=wishes.filter{!it.ask.stop}
    fun encode()=JSONObject().put("wishes",JSONArray(wishes.map{it.encode()})).put("tasks",JSONArray(tasks.map{it.encode()})).toString()
    companion object{
        private fun <T> list(a:JSONArray,read:(JSONObject)->T)=(0 until a.length()).mapNotNull{runCatching{read(a.getJSONObject(it))}.getOrNull()}
        fun decode(raw:String)=JSONObject(raw).let{o->AwayBook(list(o.getJSONArray("wishes"),AwayWish::decode),list(o.getJSONArray("tasks"),AwayTask::decode),true)}
    }
}

/** A wish that arrives. The newest revision counts; what was removed here comes back only when it is asked again. */
internal fun awayReceive(book:AwayBook,ask:AwayAsk,kind:String,source:String,media:String,now:Long,here:Set<String>):Pair<AwayBook,Boolean>{
    val old=book.tasks.firstOrNull{it.id==ask.id}
    if(old!=null && ask.revision<=old.ask.revision)return book to false
    if(old==null && ask.stop)return book to false
    val task=AwayTask(ask,kind,source,media,now,old?.stored.orEmpty().filterValues{it in here})
    return book.copy(tasks=(book.tasks.filterNot{it.id==ask.id}+task).takeLast(MAX_AWAY)) to true
}
/** An answer that arrives: true when it changed something, null when this device asked nothing like it. */
internal fun awayAnswer(book:AwayBook,report:AwayReport):Pair<AwayBook,Boolean?>{
    val wish=book.wishes.firstOrNull{it.id==report.id} ?: return book to null
    if(report.revision!=wish.ask.revision || report==wish.report)return book to false
    return book.copy(wishes=book.wishes.map{if(it===wish)it.copy(report=report) else it}) to true
}
/** Where every part of a task stands now. [missing]: the catalogue here has no such episode. */
internal fun awayStates(task:AwayTask,missing:Set<String>,items:Map<String,OfflineState>):Map<String,AwayState> = task.codes.associateWith{code->
    val id=task.stored[code]
    when{
        code in missing->AwayState.MISSING
        id==null->AwayState.SEARCHING
        else->when(items[id]){null->AwayState.REMOVED;OfflineState.READY->AwayState.READY;OfflineState.LOADING->AwayState.LOADING;OfflineState.QUEUED->AwayState.QUEUED
            OfflineState.PAUSED->AwayState.PAUSED;OfflineState.WAITING->AwayState.WAITING;OfflineState.FAILED->AwayState.FAILED}
    }
}
/** What was watched here of a title that another device asked for, since it was asked. [watch] is by title on the shelf. */
internal fun awayPlaces(task:AwayTask,watch:Map<String,WatchProgress>):Map<String,AwayPlace> = task.stored.mapNotNull{(code,id)->
    watch[id]?.takeIf{!it.deleted && it.lastPlayed>=task.at && (it.seen || it.position>0)}?.let{code to AwayPlace(it.position,it.duration ?: 0,it.lastPlayed,it.seen)}
}.toMap()
/** Worth a message: something was finished, or whoever was watching has stopped for a while. */
internal fun awayMoved(old:Map<String,AwayPlace>,now:Map<String,AwayPlace>,time:Long)=
    now.any{(code,p)->old[code].let{o->o!=p && (p.seen && o?.seen!=true || time-p.at>REST)}}
private const val REST=10*60_000L
internal const val MAX_AWAY=200
private const val PATIENCE=21L*24*60*60*1000

/** The part of this device that keeps titles; replaceable, so that two devices can be tested without the add-on. */
internal interface AwayShelf{
    suspend fun ready(context:Context):Boolean
    suspend fun items(context:Context):Map<String,OfflineState>?
    suspend fun add(context:Context,media:Media,series:Media?,source:Source):Boolean
    suspend fun remove(context:Context,ids:Set<String>)
}
private object AddonShelf:AwayShelf{
    override suspend fun ready(context:Context)=withContext(Dispatchers.IO){OfflineSelection(context).read()!=null}
    override suspend fun items(context:Context):Map<String,OfflineState>?{OfflineShelf.refresh(context);return OfflineShelf.state.value.takeIf{it.answered}?.items?.associate{it.id to it.state}}
    override suspend fun add(context:Context,media:Media,series:Media?,source:Source):Boolean{
        val poster=withContext(Dispatchers.IO){runCatching{offlinePoster(offlineArtwork(context,series ?: media,source))}.getOrNull()}
        return OfflineShelf.add(context,media,series,source,poster)
    }
    override suspend fun remove(context:Context,ids:Set<String>)=OfflineShelf.remove(context,OfflineShelf.state.value.items.filter{it.id in ids})
}
/** The episodes that play, as the source has them now. */
internal suspend fun sourceEpisodes(dao:CatalogDao,crypto:CatalogCrypto,provider:Provider,source:Source,parent:Media):List<Media>{
    val raw=dao.episodes(source.id,parent.id)
    return physicalEpisodes(parent,if(raw.isNotEmpty())dao.playableEpisodes(source.id,parent.id).map{crypto.media(it)} else provider.episodes(source,parent,Snapshot()))
}

internal object OfflineAway{
    private const val SEAL="offline-away"
    private val states=MutableStateFlow(AwayBook())
    val state:StateFlow<AwayBook> get()=states
    private val gate=Mutex();private val working=Mutex()
    @Volatile var shelf:AwayShelf=AddonShelf
    /** The way to the other devices; replaceable for tests without a second device. */
    @Volatile var devices:suspend (Context)->List<SyncDevice> = {KnowledgeSync.devices(it).devices}
    @Volatile var post:suspend (Context,KnowledgeRequestRow)->SyncStart = {context,row->KnowledgeSync.submit(context,row)}
    private val tried=mutableMapOf<String,Long>()

    private fun prefs(context:Context)=context.applicationContext.getSharedPreferences("offline",Context.MODE_PRIVATE)
    /** Whether other devices of the household may make titles ready here. */
    fun allowed(context:Context)=prefs(context).getBoolean("away",true)
    fun setAllowed(context:Context,on:Boolean){prefs(context).edit().putBoolean("away",on).apply()}
    /** Shows the button on a device that keeps no titles itself. */
    fun wanted(context:Context)=prefs(context).getBoolean("awaySend",false)
    fun setWanted(context:Context,on:Boolean){prefs(context).edit().putBoolean("awaySend",on).apply()}

    private fun file(context:Context)=File(File(context.noBackupFilesDir,"offline").apply{mkdirs()},"away")
    suspend fun load(context:Context)=gate.withLock{read(context)}
    private suspend fun read(context:Context){
        if(states.value.loaded)return
        states.value=withContext(Dispatchers.IO){runCatching{file(context).takeIf{it.exists()}?.let{AwayBook.decode(Store(context).catalogCrypto().open(SEAL,it.readBytes()))}}.getOrNull() ?: AwayBook(loaded=true)}
    }
    /** Safe on the disk before anybody hears that it arrived. */
    private suspend fun <T> change(context:Context,step:(AwayBook)->Pair<AwayBook,T>):T=gate.withLock{
        read(context);val (next,result)=step(states.value)
        if(next!=states.value)withContext(Dispatchers.IO+NonCancellable){
            val target=file(context);val part=File(target.parentFile,"away.part")
            part.writeBytes(Store(context).catalogCrypto().seal(SEAL,next.encode()));check(part.renameTo(target));states.value=next
        }
        result
    }
    internal suspend fun clear(context:Context)=change(context){AwayBook(loaded=true) to Unit}

    // This device asks.

    /** One wish for each device; asking again for a series adds to what was asked before. */
    suspend fun ask(context:Context,device:SyncDevice,media:Media,title:String,episodes:Set<EpisodeKey>,trip:OfflineTrip?=null):SyncStart{
        require(media.kind==MediaKind.MOVIE || media.kind==MediaKind.SERIES && episodes.size in 1..AwayWire.MAX_EPISODES)
        // The devices recognise a source by the name of its server; without one there is nothing to compare.
        if(withContext(Dispatchers.IO){Store(context).sources().firstOrNull{it.id==media.source && it.enabled}?.let{ProviderIntersection.domain(it.url)}}==null)return SyncStart.UNAVAILABLE
        val now=System.currentTimeMillis()
        val wish=change(context){book->
            val old=book.wishes.firstOrNull{it.peer==device.id && it.kind==media.kind.name && it.source==media.source && it.media==media.id}
            val all=(old?.takeIf{!it.ask.stop}?.ask?.episodes.orEmpty()+episodes).let{if(it.size>AwayWire.MAX_EPISODES)episodes else it}
            val next=AwayWish(AwayAsk(old?.id ?: UUID.randomUUID().toString(),(old?.ask?.revision ?: 0)+1,all,trip?.copy(titles=emptySet())?.takeIf{!it.over(now)}),device.id,device.label,media.kind.name,media.source,media.id,title.take(300),now,old?.report)
            book.copy(wishes=(book.wishes.filterNot{it.id==next.id}+next).takeLast(MAX_AWAY)) to next
        }
        return send(context,wish)
    }
    /** What is ready on the other device stays there. */
    suspend fun stop(context:Context,id:String){
        val wish=change(context){book->
            val old=book.wishes.firstOrNull{it.id==id};val next=old?.copy(ask=old.ask.copy(revision=old.ask.revision+1,stop=true,trip=null))
            book.copy(wishes=book.wishes.mapNotNull{if(it.id==id)next else it}) to next
        } ?: return
        send(context,wish)
    }
    private suspend fun send(context:Context,wish:AwayWish)=submit(context,KnowledgeRequestRow(wish.id,wish.kind,wish.source,AwayWire.wishRow(wish.id),wish.at,System.currentTimeMillis(),"PLANNED",wish.peer))
    private suspend fun submit(context:Context,row:KnowledgeRequestRow):SyncStart=withContext(Dispatchers.IO){
        val dao=MetadataCacheDb.get(context).knowledge()
        // The state of an earlier round says nothing about this one.
        dao.clearPeers(row.ref);dao.putRequest(row);dao.trimRequests();dao.trimPeers()
        post(context,row)
    }

    // The bundle that carries it, on either side.

    /** The title behind a stored request, and what goes along with it; null when it no longer exists. */
    suspend fun parcel(context:Context,row:String):Triple<String,String,ByteArray>?{
        val (type,id)=AwayWire.parse(row) ?: return null
        load(context);val book=states.value
        return if(type==AwayWire.WISH)book.wishes.firstOrNull{it.id==id}?.let{Triple(type,it.media,it.ask.encode())}
            else book.tasks.firstOrNull{it.id==id && it.states.isNotEmpty()}?.let{Triple(type,it.media,AwayReport(it.id,it.ask.revision,it.states,it.places).encode())}
    }
    /** [rows]: the title as this catalogue has it, the preferred version first. */
    suspend fun receive(context:Context,type:String,content:ByteArray,kind:String,rows:List<VisibleCatalog>):PeerApplied{
        fun result(changed:Boolean?)=PeerApplied(if(changed==true)1 else 0,if(changed==false)1 else 0,0,if(changed==null)1 else 0,0)
        val now=System.currentTimeMillis()
        if(type==AwayWire.REPORT){val report=AwayReport.decode(content);return result(change(context){awayAnswer(it,report)})}
        require(type==AwayWire.WISH);val ask=AwayAsk.decode(content)
        require(ask.stop || kind==MediaKind.MOVIE.name || ask.episodes.isNotEmpty())
        val row=rows.firstOrNull{!it.hls} ?: rows.firstOrNull() ?: return PeerApplied(0,0,0,0,1)
        if(!ask.stop && (!allowed(context) || !shelf.ready(context)))return result(null)
        val here=shelf.items(context)?.keys
        val fresh=change(context){book->awayReceive(book,ask,kind,row.source,row.id,now,here ?: book.tasks.flatMap{it.stored.values}.toSet())}
        if(fresh){
            ask.trip?.takeIf{!it.over(now)}?.let{t->OfflineTrips.load(context);if(OfflineTrips.state.value.trip?.over(now)!=false)OfflineTrips.plan(context,t)}
            schedule(context)
        }
        return result(fresh)
    }

    // This device makes ready.

    /** Goes on with everything that was asked of this device. True while something may still change. */
    suspend fun work(context:Context):Boolean=working.withLock{
        load(context)
        val now=System.currentTimeMillis()
        if(now-looked>LOOK_MS || now<looked){looked=now;runCatching{look(context,now)}.onFailure{if(it is CancellationException)throw it}}
        val open=states.value.tasks.filter{!it.closed}
        if(open.isEmpty())return@withLock false
        for(task in open)try{step(context,task,now)}catch(e:CancellationException){throw e}catch(_:Exception){}
        states.value.tasks.any{!it.closed}
    }
    /** What was watched here goes along with the answer, also after the title was ready. */
    private suspend fun look(context:Context,now:Long){
        if(states.value.tasks.none{!it.ask.stop && it.stored.isNotEmpty() && now-it.at<PATIENCE})return
        val watch=withContext(Dispatchers.IO){
            val db=CatalogDb.open(context);val crypto=Store(context).catalogCrypto()
            LocalProfiles(context).read().profiles.flatMap{db.watchProgress().read(it.context.id)}.mapNotNull{runCatching{it.decode(crypto)}.getOrNull()}
                .sortedBy{it.lastPlayed}.associateBy{offlineId(it.source,it.kind,it.id)}
        }
        change(context){book->book.copy(tasks=book.tasks.map{t->
            val places=if(t.ask.stop || now-t.at>=PATIENCE)t.places else awayPlaces(t,watch)
            if(awayMoved(t.places,places,now))t.copy(places=places,told=false,closed=false) else t
        }) to Unit}
    }
    /** Taken over here, so it is not offered again. */
    suspend fun taken(context:Context,peer:String)=change(context){book->book.copy(wishes=book.wishes.map{w->if(w.peer==peer)w.copy(taken=maxOf(w.taken,w.news.values.maxOfOrNull{it.at} ?: 0)) else w}) to Unit}
    private suspend fun step(context:Context,first:AwayTask,now:Long){
        var items=shelf.items(context) ?: return
        var task=first;val missing=task.states.filterValues{it==AwayState.MISSING}.keys.toMutableSet()
        suspend fun save(next:AwayTask){task=next;change(context){book->
            // A newer wish that came in meanwhile wins.
            book.copy(tasks=book.tasks.map{if(it.id==next.id && it.ask.revision==next.ask.revision)next else it}) to Unit
        }}
        if(task.ask.stop){
            shelf.remove(context,task.stored.values.filter{items[it].let{s->s!=null && s!=OfflineState.READY}}.toSet())
            save(task.copy(closed=true));return
        }
        val wanted=task.codes.filter{it !in task.stored && it !in missing}
        if(wanted.isNotEmpty() && (tried["${task.id}:${task.ask.revision}"] ?: 0L)<now-RETRY_MS){
            tried["${task.id}:${task.ask.revision}"]=now
            find(context,task,wanted)?.let{found->
                for(code in wanted){
                    val (media,series,source)=found[code] ?: run{missing+=code;null} ?: continue
                    val id=offlineId(media)
                    if(items[id]==null && !shelf.add(context,media,series,source))break
                    save(task.copy(stored=task.stored+(code to id)));OfflineTrips.join(context,listOf(id))
                }
                items=shelf.items(context) ?: items
            }
        }
        val states=awayStates(task,missing,items)
        // Nobody needs every step: only what came in, what went wrong and what is ready goes back.
        val news=awayNews(task.states)!=awayNews(states)
        val dao=MetadataCacheDb.get(context).knowledge();val ref=AwayWire.reportRef(task.id)
        suspend fun request()=withContext(Dispatchers.IO){dao.request(ref)}
        if(news || !task.told || request()==null){
            save(task.copy(states=states,told=true))
            // Whoever took the first answer is the device that asked. Until then all of them get it, and only that one uses it.
            val asker=withContext(Dispatchers.IO){dao.request(ref)?.targets?.takeIf{it.isNotEmpty()} ?: dao.peers(ref).firstOrNull{runCatching{PeerSyncState.valueOf(it.state).done}.getOrDefault(false)}?.peer.orEmpty()}
            submit(context,KnowledgeRequestRow(ref,task.kind,task.source,AwayWire.reportRow(task.id),task.at,now,"PLANNED",asker))
        }else{
            if(states!=task.states)save(task.copy(states=states))
            request()?.takeIf{it.state=="PLANNED"}?.let{post(context,it)}
        }
        val sent=request()?.let{it.state!="PLANNED"}==true
        if(sent && states.values.all{it.settled} || now-task.at>PATIENCE)save(task.copy(closed=true))
    }
    /** The parts that this catalogue has; null when the source does not answer now. */
    private suspend fun find(context:Context,task:AwayTask,wanted:List<String>):Map<String,Triple<Media,Media?,Source>>?=withContext(Dispatchers.IO){
        val source=Store(context).sources().firstOrNull{it.id==task.source && it.enabled} ?: return@withContext null
        val dao=CatalogDb.open(context).catalog();val crypto=Store(context).catalogCrypto()
        val title=dao.playableRow(task.source,task.kind,task.media)?.let(crypto::media) ?: return@withContext emptyMap()
        if(title.kind==MediaKind.MOVIE)return@withContext if(title.hls)emptyMap() else mapOf("" to Triple(title,null,source))
        val list=try{sourceEpisodes(dao,crypto,Provider(),source,title)}catch(e:CancellationException){throw e}catch(_:Exception){return@withContext null}
        if(list.isEmpty())return@withContext null
        list.filter{!it.hls}.mapNotNull{m->episodeNumber(m).let{n->if(n.season!=null && n.episode!=null)AwayWire.code(EpisodeKey(n.season,n.episode)) to Triple(m,title,source) else null}}
            .filter{it.first in wanted}.asReversed().toMap()
    }
    /** While the app is on the screen. In between, Android gives a turn now and then. */
    suspend fun follow(context:Context){var planned=false;while(true){val open=work(context);if(open && !planned)schedule(context,false);planned=open;delay(5_000)}}
    fun schedule(context:Context,now:Boolean=true){
        val wm=WorkManager.getInstance(context);val rules=Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        if(now)wm.enqueueUniqueWork("$WORK-now",ExistingWorkPolicy.APPEND_OR_REPLACE,OneTimeWorkRequestBuilder<OfflineAwayWorker>().setConstraints(rules).build())
        wm.enqueueUniquePeriodicWork(WORK,ExistingPeriodicWorkPolicy.KEEP,PeriodicWorkRequestBuilder<OfflineAwayWorker>(15,TimeUnit.MINUTES).setInitialDelay(5,TimeUnit.MINUTES).setConstraints(rules).build())
    }
    internal const val WORK="streamcore-offline-away"
    private const val RETRY_MS=60_000L
    private const val LOOK_MS=60_000L
    @Volatile internal var looked=0L
}
/** What the device that asked wants to hear. A turn in the queue or a wait for Wi-Fi all mean: on its way. */
internal fun awayNews(states:Map<String,AwayState>)=states.mapValues{(_,s)->if(s.settled || s==AwayState.FAILED || s==AwayState.PAUSED || s==AwayState.SEARCHING)s else AwayState.QUEUED}

class OfflineAwayWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    override suspend fun doWork():Result{
        if(!OfflineAway.work(applicationContext))WorkManager.getInstance(applicationContext).cancelUniqueWork(OfflineAway.WORK)
        return Result.success()
    }
}
