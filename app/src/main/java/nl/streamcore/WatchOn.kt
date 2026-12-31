package nl.streamcore

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Watching on with another device of the household. A message names a title that both devices have in their own
 * catalogue, and where somebody was. The other device asks its user, and plays from its own source with its own account.
 * No address, password or name of a title goes along.
 *
 * Like the wishes of [OfflineAway] it travels as an ordinary bundle of [KnowledgeSync], under a key of its own: a
 * StreamCore that does not know it finds nothing in common and stops there. Fields that a reader does not know are ignored.
 */
internal object WatchOnWire{
    const val VERSION=1
    const val NAMESPACE="streamcore.watch"
    /** "Watch this, from here", the reply to it, and where somebody is without a question. */
    const val ASK="ask"
    const val ANSWER="answer"
    const val PLACE="place"
    private val rows=mapOf(ASK to "watch:",ANSWER to "watch-answer:",PLACE to "watch-place:")
    fun key(session:ByteArray):ByteArray=Mac.getInstance("HmacSHA256").run{init(SecretKeySpec(session,"HmacSHA256"));doFinal("SC-WATCH-ON-1".toByteArray(Charsets.US_ASCII))}
    fun row(type:String,id:String)=rows.getValue(type)+id
    fun parse(row:String):Pair<String,String>?=rows.entries.firstOrNull{row.startsWith(it.value)}?.let{it.key to row.removePrefix(it.value)}?.takeIf{BundleWire.uuid(it.second)}
    /** The bundle that carries the reply to a question. */
    fun answerRef(id:String)=name("answer:$id")
    /** One bundle for each title and profile, so that a newer place takes the turn of an older one. */
    fun placeRef(kind:String,source:String,media:String,profile:String)=name("place:"+JSONArray(listOf(kind,source,media,profile)))
    /** The same name is the same person on every device. This only saves sending the name; it is no secret. */
    fun who(profile:String)=name("who:"+java.text.Normalizer.normalize(profile.trim(),java.text.Normalizer.Form.NFC).lowercase(java.util.Locale.ROOT))
    private fun name(value:String)=UUID.nameUUIDFromBytes(("streamcore-watch-on:"+value).toByteArray()).toString()
    private val device=Regex("[0-9a-f]{16}")
    fun device(value:String)=value.also{require(device.matches(it))}
    fun label(value:String)=value.filterNot{it.isISOControl()}.trim().take(60)
}
/** Where to start: null for a film, otherwise the episode of the series that the bundle names. */
internal data class WatchSpot(val episode:EpisodeKey?,val position:Long,val duration:Long){
    fun write(o:JSONObject):JSONObject=o.put("position",position).put("duration",duration).apply{episode?.let{put("episode",AwayWire.code(it))}}
    companion object{
        fun read(o:JSONObject)=WatchSpot(o.optString("episode").takeIf{it.isNotEmpty()}?.let{requireNotNull(AwayWire.episode(it))},o.getLong("position"),o.getLong("duration"))
            .also{require(it.position>=0 && it.duration>=0 && (it.duration==0L || it.position<=it.duration))}
    }
}
internal enum class WatchReply{
    /** It plays there. */ WATCHING,
    /** Not now, said by somebody. */ LATER,
    /** The title could not be opened there. */ UNABLE
}
internal data class WatchAsk(val id:String,val revision:Int,val spot:WatchSpot,val at:Long,val from:String,val stop:Boolean=false){
    fun encode()=spot.write(JSONObject().put("v",WatchOnWire.VERSION).put("id",id).put("rev",revision).put("at",at).put("from",from).put("stop",stop)).toString().toByteArray(Charsets.UTF_8)
    companion object{fun decode(bytes:ByteArray)=JSONObject(String(bytes,Charsets.UTF_8)).let{o->
        require(o.getInt("v")==WatchOnWire.VERSION && BundleWire.uuid(o.getString("id")) && o.getInt("rev")>0 && o.getLong("at")>0)
        WatchAsk(o.getString("id"),o.getInt("rev"),WatchSpot.read(o),o.getLong("at"),WatchOnWire.label(o.getString("from")),o.optBoolean("stop"))
    }}
}
internal data class WatchAnswer(val id:String,val revision:Int,val reply:WatchReply){
    fun encode()=JSONObject().put("v",WatchOnWire.VERSION).put("id",id).put("rev",revision).put("reply",reply.name).toString().toByteArray(Charsets.UTF_8)
    companion object{fun decode(bytes:ByteArray)=JSONObject(String(bytes,Charsets.UTF_8)).let{o->
        require(o.getInt("v")==WatchOnWire.VERSION && BundleWire.uuid(o.getString("id")))
        WatchAnswer(o.getString("id"),o.getInt("rev"),WatchReply.valueOf(o.getString("reply")))
    }}
}
/** [device] is a random name that only tells two devices with the same label apart. [who]: the profile, or nothing when only the sent title is about. */
internal data class WatchPlace(val device:String,val from:String,val spot:WatchSpot,val at:Long,val seen:Boolean,val who:String=""){
    fun encode()=spot.write(JSONObject().put("v",WatchOnWire.VERSION).put("device",device).put("from",from).put("at",at).put("seen",seen).put("who",who)).toString().toByteArray(Charsets.UTF_8)
    companion object{fun decode(bytes:ByteArray)=JSONObject(String(bytes,Charsets.UTF_8)).let{o->
        require(o.getInt("v")==WatchOnWire.VERSION && o.getLong("at")>0)
        WatchPlace(WatchOnWire.device(o.getString("device")),WatchOnWire.label(o.getString("from")),WatchSpot.read(o),o.getLong("at"),o.getBoolean("seen"),o.optString("who").also{require(it.isEmpty() || BundleWire.uuid(it))})
    }}
}

/** What this device asked of another one, with the reply. */
internal data class WatchSent(val ask:WatchAsk,val peer:String,val label:String,val kind:String,val source:String,val media:String,val title:String,val reply:WatchReply?=null,val profile:String=DEFAULT_WATCH_PROFILE){
    fun over(now:Long)=now-ask.at>WATCH_WAIT
    fun encode():JSONObject=JSONObject().put("ask",String(ask.encode())).put("peer",peer).put("profile",profile).put("label",label).put("kind",kind).put("source",source).put("media",media).put("title",title).apply{reply?.let{put("reply",it.name)}}
    companion object{fun decode(o:JSONObject)=WatchSent(WatchAsk.decode(o.getString("ask").toByteArray()),o.getString("peer"),o.getString("label"),o.getString("kind"),o.getString("source"),o.getString("media"),o.getString("title"),
        o.optString("reply").takeIf{it.isNotEmpty()}?.let(WatchReply::valueOf),o.getString("profile"))}
}
/** What another device asked here. The title is the one of this catalogue. */
internal data class WatchCall(val ask:WatchAsk,val kind:String,val source:String,val media:String,val title:String,val got:Long,val reply:WatchReply?=null){
    val id get()=ask.id
    fun open(now:Long)=reply==null && !ask.stop && now-ask.at<=WATCH_WAIT && now-got<=WATCH_WAIT
    fun encode():JSONObject=JSONObject().put("ask",String(ask.encode())).put("kind",kind).put("source",source).put("media",media).put("title",title).put("got",got).apply{reply?.let{put("reply",it.name)}}
    companion object{fun decode(o:JSONObject)=WatchCall(WatchAsk.decode(o.getString("ask").toByteArray()),o.getString("kind"),o.getString("source"),o.getString("media"),o.getString("title"),o.getLong("got"),
        o.optString("reply").takeIf{it.isNotEmpty()}?.let(WatchReply::valueOf))}
}
/** A place that is known by title, for one profile of this device. [others]: more streams of this catalogue that are the same title; empty for the own places. */
internal data class WatchKnown(val place:WatchPlace,val kind:String,val source:String,val media:String,val title:String,val others:List<Pair<String,String>> = emptyList(),val profile:String=DEFAULT_WATCH_PROFILE){
    fun of(m:Media)=kind==m.kind.name && (source==m.source && media==m.id || (m.source to m.id) in others)
    fun encode():JSONObject=JSONObject().put("profile",profile).put("place",String(place.encode())).put("kind",kind).put("source",source).put("media",media).put("title",title).put("others",JSONArray(others.map{JSONArray(listOf(it.first,it.second))}))
    companion object{fun decode(o:JSONObject)=WatchKnown(WatchPlace.decode(o.getString("place").toByteArray()),o.getString("kind"),o.getString("source"),o.getString("media"),o.getString("title"),
        o.getJSONArray("others").let{a->(0 until a.length()).map{i->a.getJSONArray(i).let{it.getString(0) to it.getString(1)}}},o.getString("profile"))}
}
internal data class WatchBook(val sent:List<WatchSent> = emptyList(),val calls:List<WatchCall> = emptyList(),val far:List<WatchKnown> = emptyList(),val own:List<WatchKnown> = emptyList(),val loaded:Boolean=false){
    /** The newest question that waits for somebody here. */
    fun call(now:Long)=calls.filter{it.open(now)}.maxByOrNull{it.got}
    fun encode()=JSONObject().put("sent",JSONArray(sent.map{it.encode()})).put("calls",JSONArray(calls.map{it.encode()})).put("far",JSONArray(far.map{it.encode()})).put("own",JSONArray(own.map{it.encode()})).toString()
    companion object{
        private fun <T> list(a:JSONArray,read:(JSONObject)->T)=(0 until a.length()).mapNotNull{runCatching{read(a.getJSONObject(it))}.getOrNull()}
        fun decode(raw:String)=JSONObject(raw).let{o->WatchBook(list(o.getJSONArray("sent"),WatchSent::decode),list(o.getJSONArray("calls"),WatchCall::decode),list(o.getJSONArray("far"),WatchKnown::decode),list(o.getJSONArray("own"),WatchKnown::decode),true)}
    }
}
/** After this a question says nothing about tonight any more. */
internal const val WATCH_WAIT=12*60*60_000L
/** How long a title that was sent here keeps telling where it is. */
private const val WATCH_BACK=21L*24*60*60_000L
private const val WATCH_KEPT=100

/** The newest revision counts. True when there is something new to ask or to take back. */
internal fun watchReceive(book:WatchBook,ask:WatchAsk,kind:String,source:String,media:String,title:String,now:Long):Pair<WatchBook,Boolean>{
    val old=book.calls.firstOrNull{it.id==ask.id}
    if(old!=null && ask.revision<=old.ask.revision || old==null && ask.stop)return book to false
    val call=WatchCall(ask,kind,source,media,title,now)
    return book.copy(calls=(book.calls.filterNot{it.id==ask.id}+call).takeLast(WATCH_KEPT)) to (ask.stop || call.open(now))
}
/** True when it changed something, null when this device asked nothing like it. */
internal fun watchAnswer(book:WatchBook,answer:WatchAnswer):Pair<WatchBook,Boolean?>{
    val mine=book.sent.firstOrNull{it.ask.id==answer.id} ?: return book to null
    if(answer.revision!=mine.ask.revision || answer.reply==mine.reply)return book to false
    return book.copy(sent=book.sent.map{if(it===mine)it.copy(reply=answer.reply) else it}) to true
}
/** One place for each profile, device and title, the newest. */
internal fun watchKeep(book:WatchBook,known:WatchKnown):Pair<WatchBook,Boolean>{
    fun same(k:WatchKnown)=k.profile==known.profile && k.place.device==known.place.device && k.kind==known.kind && k.source==known.source && k.media==known.media
    if(book.far.any{same(it) && it.place.at>=known.place.at})return book to false
    return book.copy(far=(book.far.filterNot(::same)+known).takeLast(WATCH_KEPT)) to true
}
/** Worth a message: finished, another episode, or a minute further or back. */
internal fun watchMoved(old:WatchPlace?,now:WatchPlace)=old==null || old.seen!=now.seen || old.spot.episode!=now.spot.episode || kotlin.math.abs(old.spot.position-now.spot.position)>=60_000L
/** What is worth going on with here: not finished there, and nothing newer of that title on this device. */
internal fun watchOffers(book:WatchBook,progress:Collection<WatchProgress>,profile:ProfileContext=ProfileContext.LOCAL):List<WatchKnown> = book.far.filter{k->
    k.profile==profile.id && !k.place.seen && k.place.spot.position>=60_000L && progress.none{p->!p.deleted && p.lastPlayed>=k.place.at && p.source==k.source && (if(k.kind==MediaKind.SERIES.name)p.seriesId==k.media else p.id==k.media && p.kind.name==k.kind)}
}.sortedByDescending{it.place.at}

/** What goes along with a stored request that is not metadata. [wide]: other versions of the title help a device with another source. */
internal class Parcel(val namespace:String,val type:String,val media:String,val content:ByteArray,val wide:Boolean,val key:(ByteArray)->ByteArray){
    companion object{
        fun known(row:String)=AwayWire.parse(row)!=null || WatchOnWire.parse(row)!=null || SeriesShareWire.parse(row)!=null
        suspend fun of(context:Context,row:String):Parcel?=OfflineAway.parcel(context,row)?.let{(type,media,content)->Parcel(AwayWire.NAMESPACE,type,media,content,type==AwayWire.WISH,AwayWire::key)} ?: WatchOn.parcel(context,row) ?: SeriesShare.parcel(context,row)
        val namespaces=mapOf<String,(ByteArray)->ByteArray>(AwayWire.NAMESPACE to AwayWire::key,WatchOnWire.NAMESPACE to WatchOnWire::key,SeriesShareWire.NAMESPACE to SeriesShareWire::key)
    }
}

internal object WatchOn{
    private const val SEAL="watch-on"
    private val states=MutableStateFlow(WatchBook())
    val state:StateFlow<WatchBook> get()=states
    private val gate=Mutex()
    /** The way to the other devices; replaceable for tests without a second device. */
    @Volatile var devices:suspend (Context)->List<SyncDevice> = {KnowledgeSync.devices(it).devices}
    @Volatile var post:suspend (Context,KnowledgeRequestRow)->SyncStart = {context,row->KnowledgeSync.submit(context,row)}

    private fun prefs(context:Context)=context.applicationContext.getSharedPreferences("watch_on",Context.MODE_PRIVATE)
    /** Whether other devices of the household may send something to watch here. */
    fun allowed(context:Context)=prefs(context).getBoolean("allowed",true)
    fun setAllowed(context:Context,on:Boolean){prefs(context).edit().putBoolean("allowed",on).apply()}
    /** Tells the other devices where somebody is, without a question. Off until the owner wants it. */
    fun sharing(context:Context,profile:ProfileContext)=profilePrefs(context,"watch_on_profile",profile).getBoolean("sharing",false)
    fun setSharing(context:Context,profile:ProfileContext,on:Boolean){profilePrefs(context,"watch_on_profile",profile).edit().putBoolean("sharing",on).apply()}
    /** The first profile of every StreamCore has the same name, which therefore says nothing about who it is. */
    fun named(profile:LocalProfile)=!profile.owner || listOf("Eigenaar","Owner").none{it.equals(profile.name,true)}
    /** The profiles of this device that tell their places and hear those of the same name. */
    private fun shared(context:Context)=LocalProfiles(context).read().profiles.filter{sharing(context,it.context) && named(it)}
    private fun self(context:Context)=synchronized(this){prefs(context).getString("device",null) ?: ByteArray(8).also(SecureRandom()::nextBytes).joinToString(""){"%02x".format(it.toInt() and 255)}.also{prefs(context).edit().putString("device",it).commit()}}
    /** The name that the owner gave this device in Android. */
    internal fun label(context:Context)=WatchOnWire.label(runCatching{Settings.Global.getString(context.contentResolver,"device_name")}.getOrNull().orEmpty()).ifBlank{WatchOnWire.label(Build.MODEL.orEmpty())}.ifBlank{"StreamCore"}

    private fun file(context:Context)=File(File(context.noBackupFilesDir,"watch").apply{mkdirs()},"on")
    suspend fun load(context:Context)=gate.withLock{read(context)}
    private suspend fun read(context:Context){
        if(states.value.loaded)return
        states.value=withContext(Dispatchers.IO){runCatching{file(context).takeIf{it.exists()}?.let{WatchBook.decode(Store(context).catalogCrypto().open(SEAL,it.readBytes()))}}.getOrNull() ?: WatchBook(loaded=true)}
    }
    /** Safe on the disk before anybody hears that it arrived. */
    private suspend fun <T> change(context:Context,step:(WatchBook)->Pair<WatchBook,T>):T=gate.withLock{
        read(context);val (next,result)=step(states.value)
        if(next!=states.value)withContext(Dispatchers.IO+NonCancellable){
            val target=file(context);val part=File(target.parentFile,"on.part")
            part.writeBytes(Store(context).catalogCrypto().seal(SEAL,next.encode()));check(part.renameTo(target));states.value=next
        }
        result
    }
    internal suspend fun clear(context:Context)=change(context){WatchBook(loaded=true) to Unit}

    // This device sends.

    /** [media] is a film, or an episode with its number. Sending the same title again asks again. */
    suspend fun send(context:Context,device:SyncDevice,media:Media,title:String,position:Long,duration:Long,profile:ProfileContext=ProfileContext.LOCAL):SyncStart{
        val (kind,id,episode)=watchTitle(media) ?: return SyncStart.UNAVAILABLE
        if(!comparable(context,media.source))return SyncStart.UNAVAILABLE
        val at=position.coerceAtLeast(0);val length=duration.coerceAtLeast(0)
        val sent=change(context){book->
            val old=book.sent.firstOrNull{it.peer==device.id && it.profile==profile.id && it.kind==kind && it.source==media.source && it.media==id}
            val ask=WatchAsk(old?.ask?.id ?: UUID.randomUUID().toString(),(old?.ask?.revision ?: 0)+1,WatchSpot(episode,if(length>0)at.coerceAtMost(length) else at,length),System.currentTimeMillis(),label(context))
            val next=WatchSent(ask,device.id,device.label,kind,media.source,id,title.take(300),profile=profile.id)
            book.copy(sent=(book.sent.filterNot{it.ask.id==ask.id}+next).takeLast(WATCH_KEPT)) to next
        }
        return submit(context,KnowledgeRequestRow(sent.ask.id,kind,media.source,WatchOnWire.row(WatchOnWire.ASK,sent.ask.id),sent.ask.at,sent.ask.at,"PLANNED",device.id))
    }
    /** The question disappears on the other device. What plays there already goes on. */
    suspend fun stop(context:Context,id:String){
        val sent=change(context){book->
            val old=book.sent.firstOrNull{it.ask.id==id};val next=old?.copy(ask=old.ask.copy(revision=old.ask.revision+1,stop=true),reply=null)
            book.copy(sent=book.sent.mapNotNull{if(it.ask.id==id)next else it}) to next
        } ?: return
        submit(context,KnowledgeRequestRow(id,sent.kind,sent.source,WatchOnWire.row(WatchOnWire.ASK,id),sent.ask.at,System.currentTimeMillis(),"PLANNED",sent.peer))
    }
    /** The devices recognise a source by the name of its server; without one there is nothing to compare. */
    internal suspend fun comparable(context:Context,source:String)=withContext(Dispatchers.IO){Store(context).sources().firstOrNull{it.id==source && it.enabled}?.let{ProviderIntersection.domain(it.url)}}!=null
    private suspend fun submit(context:Context,row:KnowledgeRequestRow):SyncStart=withContext(Dispatchers.IO){
        val dao=MetadataCacheDb.get(context).knowledge()
        // The state of an earlier round says nothing about this one.
        dao.clearPeers(row.ref);dao.putRequest(row);dao.trimRequests();dao.trimPeers()
        post(context,row)
    }

    // The bundle that carries it, on either side.

    /** Null when what it is about no longer exists. */
    internal suspend fun parcel(context:Context,row:String):Parcel?{
        val (type,id)=WatchOnWire.parse(row) ?: return null
        load(context);val book=states.value
        fun made(media:String,content:ByteArray)=Parcel(WatchOnWire.NAMESPACE,type,media,content,type!=WatchOnWire.ANSWER,WatchOnWire::key)
        return when(type){
            WatchOnWire.ASK->book.sent.firstOrNull{it.ask.id==id}?.let{made(it.media,it.ask.encode())}
            WatchOnWire.ANSWER->book.calls.firstOrNull{it.id==id}?.let{c->c.reply?.let{made(c.media,WatchAnswer(id,c.ask.revision,it).encode())}}
            else->book.own.firstOrNull{WatchOnWire.placeRef(it.kind,it.source,it.media,it.profile)==id}?.let{made(it.media,it.place.encode())}
        }
    }
    /** [rows]: the title as this catalogue has it, the preferred version first. */
    suspend fun receive(context:Context,type:String,content:ByteArray,kind:String,rows:List<VisibleCatalog>):PeerApplied{
        fun result(changed:Boolean?)=PeerApplied(if(changed==true)1 else 0,if(changed==false)1 else 0,0,if(changed==null)1 else 0,0)
        val now=System.currentTimeMillis()
        if(type==WatchOnWire.ANSWER){val answer=WatchAnswer.decode(content);return result(change(context){watchAnswer(it,answer)})}
        val row=rows.firstOrNull() ?: return PeerApplied(0,0,0,0,1)
        val title=withContext(Dispatchers.IO){Store(context).catalogCrypto().media(row)}.displayTitle()
        if(type==WatchOnWire.PLACE){
            val place=WatchPlace.decode(content);require((kind==MediaKind.SERIES.name)==(place.spot.episode!=null))
            load(context);val book=states.value
            // A title that was sent from here may always tell how it went on, to the profile that sent it.
            val profile=shared(context).firstOrNull{WatchOnWire.who(it.name)==place.who}?.context?.id
                ?: book.sent.filter{s->s.kind==kind && now-s.ask.at<WATCH_BACK && rows.any{it.source==s.source && it.id==s.media}}.maxByOrNull{it.ask.at}?.profile ?: return result(null)
            return result(change(context){watchKeep(it,WatchKnown(place,kind,row.source,row.id,title,rows.drop(1).take(16).map{r->r.source to r.id},profile))})
        }
        require(type==WatchOnWire.ASK);val ask=WatchAsk.decode(content)
        require((kind==MediaKind.SERIES.name)==(ask.spot.episode!=null))
        KidsMode.load(context)
        if(!ask.stop && (!allowed(context) || KidsMode.on))return result(null)
        val fresh=change(context){watchReceive(it,ask,kind,row.source,row.id,title,now)}
        if(fresh)states.value.calls.firstOrNull{it.id==ask.id}?.let{if(ask.stop)WatchOnNews.clear(context,it.id) else if(!IdentityBackground.foreground || IdentityBackground.playing)WatchOnNews.show(context,it)}
        return result(fresh)
    }

    // This device was asked.

    suspend fun reply(context:Context,id:String,reply:WatchReply){
        WatchOnNews.clear(context,id)
        val call=change(context){book->
            val next=book.calls.firstOrNull{it.id==id && it.reply!=reply}?.copy(reply=reply)
            book.copy(calls=book.calls.map{if(next!=null && it.id==id)next else it}) to next
        } ?: return
        // Which device asked is only known to the add-on: all of them get the reply, and only that one uses it.
        val now=System.currentTimeMillis()
        submit(context,KnowledgeRequestRow(WatchOnWire.answerRef(id),call.kind,call.source,WatchOnWire.row(WatchOnWire.ANSWER,id),now,now,"PLANNED"))
    }

    // Where somebody is, without a question.

    private val moved=LinkedHashMap<String,Triple<Media,WatchProgress,ProfileContext>>()
    /** Remembered while something plays, and told once it stops. */
    fun moved(m:Media,progress:WatchProgress,profile:ProfileContext=ProfileContext.LOCAL){val (kind,id)=watchTitle(m) ?: return;synchronized(moved){moved[WatchOnWire.placeRef(kind,m.source,id,profile.id)]=Triple(m,progress,profile)}}
    private fun told(book:WatchBook,m:Media,now:Long)=watchTitle(m)?.let{(kind,id)->book.calls.lastOrNull{it.reply==WatchReply.WATCHING && it.kind==kind && it.source==m.source && it.media==id && now-it.got<WATCH_BACK}}
    suspend fun flush(context:Context){
        val list=synchronized(moved){moved.toMap().also{moved.clear()}}
        if(list.isEmpty())return
        load(context);val shared=shared(context);val now=System.currentTimeMillis()
        for((ref,entry) in list){
            val (m,p,profile)=entry;val (kind,id,episode)=watchTitle(m) ?: continue
            val who=shared.firstOrNull{it.context==profile}?.let{WatchOnWire.who(it.name)}.orEmpty();val all=who.isNotEmpty()
            val call=told(states.value,m,now)
            if(!all && call==null || p.deleted || !p.seen && p.position<=0 || !comparable(context,m.source))continue
            // Without the setting only the device that sent the title hears it: the one that took the reply.
            val asker=if(all || call==null)"" else withContext(Dispatchers.IO){MetadataCacheDb.get(context).knowledge().peers(WatchOnWire.answerRef(call.id)).firstOrNull{runCatching{PeerSyncState.valueOf(it.state).done}.getOrDefault(false)}?.peer} ?: continue
            val place=WatchPlace(self(context),label(context),WatchSpot(episode,p.position,p.duration ?: 0),now,p.seen,who)
            val news=change(context){book->
                val old=book.own.firstOrNull{it.profile==profile.id && it.kind==kind && it.source==m.source && it.media==id}
                if(watchMoved(old?.place,place))book.copy(own=(book.own.filterNot{it===old}+WatchKnown(place,kind,m.source,id,"",profile=profile.id)).takeLast(WATCH_KEPT)) to true else book to false
            }
            if(!news)continue
            submit(context,KnowledgeRequestRow(ref,kind,m.source,WatchOnWire.row(WatchOnWire.PLACE,ref),now,now,"PLANNED",asker))
        }
    }
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
    /** Outlives the screen that stopped. */
    fun flushSoon(context:Context){val app=context.applicationContext;scope.launch{try{delay(500);flush(app)}catch(e:CancellationException){throw e}catch(_:Exception){}}}
    /** Not tied to a screen: who closes StreamCore right after the choice, still answers. */
    internal fun answer(context:Context,id:String,reply:WatchReply,done:(Exception?)->Unit){val app=context.applicationContext;scope.launch{
        var failed:Exception?=null
        try{reply(app,id,reply)}catch(e:CancellationException){throw e}catch(e:Exception){failed=e}finally{done(failed)}
    }}
}
/** The kind and id that a message is about, and the episode; null for what cannot be named elsewhere, such as live TV. */
internal fun watchTitle(m:Media):Triple<String,String,EpisodeKey?>?=when(m.kind){
    MediaKind.MOVIE->Triple(m.kind.name,m.id,null)
    MediaKind.EPISODE->episodeNumber(m).let{n->if(m.seriesId.isBlank() || n.season==null || n.episode==null)null else Triple(MediaKind.SERIES.name,m.seriesId,EpisodeKey(n.season,n.episode))}
    else->null
}

/** The question while StreamCore is not on screen, or while something else plays. */
internal object WatchOnNews{
    private const val CHANNEL="watch-on"
    private const val EXTRA_CALL="nl.streamcore.extra.WATCH_CALL"
    private const val EXTRA_PLAY="nl.streamcore.extra.WATCH_PLAY"
    data class Tap(val id:String,val play:Boolean)
    /** What was tapped, until the screen has dealt with it. */
    val tapped=MutableStateFlow<Tap?>(null)
    /** Only the id of a question that waits here means anything; another app cannot know one. */
    fun opened(intent:Intent?){val id=runCatching{intent?.getStringExtra(EXTRA_CALL)}.getOrNull()?.takeIf(BundleWire::uuid) ?: return;tapped.value=Tap(id,intent?.getBooleanExtra(EXTRA_PLAY,false)==true)}
    internal fun call(intent:Intent?)=runCatching{intent?.getStringExtra(EXTRA_CALL)}.getOrNull()?.takeIf(BundleWire::uuid)
    private fun number(id:String)="watch-on:$id".hashCode()
    fun show(context:Context,call:WatchCall){
        if(!WatchlistNews.permitted(context))return
        val manager=context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL,tr("Verder kijken vanaf een ander toestel"),NotificationManager.IMPORTANCE_HIGH))
        fun open(play:Boolean)=PendingIntent.getActivity(context,number(call.id)+(if(play)1 else 0),Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .setAction(if(play)"play" else "open").putExtra(EXTRA_CALL,call.id).putExtra(EXTRA_PLAY,play),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val later=PendingIntent.getBroadcast(context,number(call.id),Intent(context,WatchOnReceiver::class.java).putExtra(EXTRA_CALL,call.id),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        runCatching{manager.notify(number(call.id),Notification.Builder(context,CHANNEL).setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(watchName(call)).setContentText(watchFrom(call)).setVisibility(Notification.VISIBILITY_PRIVATE).setCategory(Notification.CATEGORY_RECOMMENDATION)
            .addAction(Notification.Action.Builder(null,watchStart(call),open(true)).build()).addAction(Notification.Action.Builder(null,tr("Niet nu"),later).build())
            .setAutoCancel(true).setTimeoutAfter(WATCH_WAIT).setContentIntent(open(false)).build())}
    }
    fun clear(context:Context,id:String)=context.getSystemService(NotificationManager::class.java).cancel(number(id))
}
internal fun watchName(call:WatchCall)=call.title+(call.ask.spot.episode?.let{" · "+tr("S{0} A{1}",it.season,it.number)} ?: "")
internal fun watchFrom(call:WatchCall)=if(call.ask.spot.position<60_000)tr("Gestuurd vanaf {0}",call.ask.from) else tr("Gestuurd vanaf {0} · gebleven bij {1}",call.ask.from,playbackClock(call.ask.spot.position))
internal fun watchStart(call:WatchCall)=if(call.ask.spot.position<60_000)tr("Kijken") else tr("Verder kijken")
class WatchOnReceiver:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){val id=WatchOnNews.call(intent) ?: return;val wait=goAsync();WatchOn.answer(context,id,WatchReply.LATER){wait.finish()}}
}
