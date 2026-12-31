package nl.streamcore

import android.content.Context
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nl.streamcore.ipc.OfflineItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One journey: when it starts, how long it takes, and which stored titles go along. Only StreamCore knows it. */
internal data class OfflineTrip(val name:String,val departure:Long,val minutes:Int,val titles:Set<String> = emptySet(),val language:String=""){
    val arrival get()=departure+minutes*60_000L
    fun under(now:Long)=now in departure until arrival
    fun over(now:Long)=now>=arrival
    fun encode()=JSONObject().put("name",name).put("departure",departure).put("minutes",minutes).put("titles",JSONArray(titles.toList())).put("language",language)
    companion object{
        val LENGTHS=5..2_880
        fun decode(o:JSONObject)=OfflineTrip(o.getString("name").take(80),o.getLong("departure"),o.getInt("minutes").coerceIn(LENGTHS),o.getJSONArray("titles").let{a->(0 until a.length()).map(a::getString).toSet()},o.optString("language").takeIf{it.length<=8}.orEmpty())
    }
}
/** What a title showed when a piece of it really played from this device. [size] ties it to that one file. */
internal data class OfflineCheck(val plays:Boolean,val duration:Long,val audio:List<String>,val size:Long){
    fun encode()=JSONObject().put("plays",plays).put("duration",duration).put("audio",JSONArray(audio)).put("size",size)
    companion object{fun decode(o:JSONObject)=OfflineCheck(o.getBoolean("plays"),o.getLong("duration"),o.getJSONArray("audio").let{a->(0 until a.length()).map(a::getString)},o.getLong("size"))}
}
internal data class OfflineTravel(val trip:OfflineTrip?=null,val checks:Map<String,OfflineCheck> = emptyMap(),val loaded:Boolean=false){
    fun check(item:OfflineItem)=checks[item.id]?.takeIf{item.ready && it.size==item.total}
    fun encode()=JSONObject().apply{trip?.let{put("trip",it.encode())};put("checks",JSONObject().also{o->checks.forEach{(id,c)->o.put(id,c.encode())}})}.toString()
    companion object{
        fun decode(raw:String)=JSONObject(raw).let{o->OfflineTravel(o.optJSONObject("trip")?.let(OfflineTrip::decode),o.optJSONObject("checks")?.let{c->c.keys().asSequence().associateWith{OfflineCheck.decode(c.getJSONObject(it))}}.orEmpty(),true)}
    }
}

/** Watching time of a list. [exact]: every length is known; otherwise the usual length of a film or an episode counts. */
internal data class OfflineSpan(val minutes:Int,val exact:Boolean)
internal const val USUAL_FILM=100
internal const val USUAL_EPISODE=30
internal fun offlineMinutes(item:OfflineItem,travel:OfflineTravel,progress:WatchProgress?):Int?=
    (travel.check(item)?.duration?.takeIf{it>0} ?: progress?.duration?.takeIf{it>0})?.let{((it+30_000)/60_000).toInt().coerceAtLeast(1)}
internal fun offlineSpan(items:List<OfflineItem>,minutes:(OfflineItem)->Int?):OfflineSpan{
    var sum=0;var exact=true
    for(i in items)sum+=minutes(i) ?: (if(i.card.series.isBlank())USUAL_FILM else USUAL_EPISODE).also{exact=false}
    return OfflineSpan(sum,exact)
}
/** Bytes that still have to come in, and whether that is all: a title in the queue has no size yet. */
internal fun offlineToCome(items:List<OfflineItem>)=items.filter{!it.ready}.let{l->l.sumOf{(it.total-it.have).coerceAtLeast(0)} to l.all{it.total>0}}

/** Where a title of the journey stands. Only [GOOD] was really played from the device. */
internal enum class OfflineVerdict{GOOD,CHECK,BUSY,BAD}
internal fun offlineVerdict(item:OfflineItem,travel:OfflineTravel)=when{
    item.state==nl.streamcore.ipc.OfflineState.FAILED->OfflineVerdict.BAD
    !item.ready->OfflineVerdict.BUSY
    else->travel.check(item)?.let{if(it.plays)OfflineVerdict.GOOD else OfflineVerdict.BAD} ?: OfflineVerdict.CHECK
}

/** The journey and the checks, sealed on this device like the tickets. */
internal object OfflineTrips{
    private const val SEAL="offline-travel"
    private val states=MutableStateFlow(OfflineTravel())
    val state:StateFlow<OfflineTravel> get()=states
    private val gate=Mutex()
    private fun file(context:Context)=File(File(context.noBackupFilesDir,"offline").apply{mkdirs()},"travel")
    suspend fun load(context:Context)=gate.withLock{read(context)}
    private suspend fun read(context:Context){
        if(states.value.loaded)return
        states.value=withContext(Dispatchers.IO){
            // An unreadable plan costs a plan, never a film.
            runCatching{file(context).takeIf{it.exists()}?.let{OfflineTravel.decode(Store(context).catalogCrypto().open(SEAL,it.readBytes()))}}.getOrNull() ?: OfflineTravel(loaded=true)
        }
    }
    private suspend fun change(context:Context,step:(OfflineTravel)->OfflineTravel)=gate.withLock{
        read(context);val next=step(states.value)
        if(next==states.value)return@withLock
        states.value=next
        withContext(Dispatchers.IO+NonCancellable){runCatching{
            val target=file(context);val part=File(target.parentFile,"travel.part")
            part.writeBytes(Store(context).catalogCrypto().seal(SEAL,next.encode()));check(part.renameTo(target))
        }}
        Unit
    }
    suspend fun plan(context:Context,trip:OfflineTrip?)=change(context){it.copy(trip=trip)}
    /** What is put ready while a journey is planned goes along by itself. */
    suspend fun join(context:Context,ids:Collection<String>)=change(context){t->t.copy(trip=t.trip?.let{if(it.over(System.currentTimeMillis()))it else it.copy(titles=it.titles+ids)})}
    suspend fun checked(context:Context,id:String,check:OfflineCheck)=change(context){it.copy(checks=it.checks+(id to check))}
    /** The next check starts anew for a title that did not play. */
    suspend fun forget(context:Context,ids:List<String>)=change(context){t->t.copy(checks=t.checks.filterNot{(id,c)->id in ids && !c.plays})}
    /** Forgets what the add-on no longer has. */
    suspend fun keep(context:Context,ids:Set<String>)=change(context){t->t.copy(trip=t.trip?.let{it.copy(titles=it.titles intersect ids)},checks=t.checks.filterKeys{it in ids})}

    /** Plays a piece at the start, the middle and the end, without sound or picture on the screen. */
    var probe:suspend (Context,OfflineItem)->OfflineCheck?={context,item->
        // No answer: the add-on may just be updated, and that says nothing about the film.
        OfflineShelf.open(context,item)?.let{playPieces(context,item.total,it)}
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal suspend fun playPieces(context:Context,size:Long,file:OfflineFile):OfflineCheck=withContext(Dispatchers.Main.immediate){
    val player=ExoPlayer.Builder(context).setMediaSourceFactory(DefaultMediaSourceFactory(file.source())).build()
    fun result(plays:Boolean)=OfflineCheck(plays,player.duration.takeIf{it!=C.TIME_UNSET && it>0} ?: 0L,
        player.currentTracks.groups.filter{it.type==C.TRACK_TYPE_AUDIO}.flatMap{g->(0 until g.length).mapNotNull{g.getTrackFormat(it).language}}.filter{it!="und"}.distinct().take(12),size)
    try{
        player.volume=0f;player.setMediaItem(MediaItem.fromUri("offline:/title"));player.prepare()
        suspend fun reaches(condition:()->Boolean):Boolean{
            val until=SystemClock.elapsedRealtime()+15_000
            while(player.playerError==null && SystemClock.elapsedRealtime()<until){if(condition())return true;delay(60)}
            return false
        }
        if(!reaches{player.playbackState==Player.STATE_READY})return@withContext result(false)
        // Something to see or hear that this device cannot play is found here and not on the road.
        val groups=player.currentTracks.groups
        for(type in listOf(C.TRACK_TYPE_VIDEO,C.TRACK_TYPE_AUDIO))if(groups.any{it.type==type} && groups.none{it.type==type && it.isSupported})return@withContext result(false)
        val length=player.duration.takeIf{it!=C.TIME_UNSET && it>0}
        for(place in if(length==null || length<20_000)listOf(0.0) else listOf(0.0,.5,.95)){
            val from=((length ?: 0L)*place).toLong()
            if(place>0){
                if(!player.isCurrentMediaItemSeekable)break
                player.seekTo(from)
            }
            player.play()
            if(!reaches{player.playbackState==Player.STATE_ENDED || player.playbackState==Player.STATE_READY && player.currentPosition>=from+400})return@withContext result(false)
            player.pause()
        }
        result(true)
    }finally{player.release();file.close()}
}

/** How much still fits before arrival; null outside a journey or when the length is not known. */
internal fun offlineFits(trip:OfflineTrip?,now:Long,minutes:Int?):Int?=if(trip?.under(now)!=true || minutes==null || minutes<=0)null else ((trip.arrival-now)/60_000/minutes).toInt()
