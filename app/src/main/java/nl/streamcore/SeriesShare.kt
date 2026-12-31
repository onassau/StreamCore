package nl.streamcore

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nl.streamcore.ipc.ExternalListItem
import nl.streamcore.ipc.ListsCodec
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Changes to a film series that several profiles have together: which films were added or left out, and the own order.
 * Every profile that shares, on this device and on linked ones, sees and edits the same set. The others keep their own.
 *
 * Between devices it travels like a message of [WatchOn], as an ordinary bundle under a key of its own. A film of the
 * series that both devices have carries it; a StreamCore that does not know it finds nothing in common and stops there.
 */
internal object SeriesShareWire{
    const val VERSION=1
    const val NAMESPACE="streamcore.series"
    const val EDIT="edit"
    private const val ROW="series-edit:"
    fun key(session:ByteArray):ByteArray=Mac.getInstance("HmacSHA256").run{init(SecretKeySpec(session,"HmacSHA256"));doFinal("SC-SERIES-1".toByteArray(Charsets.US_ASCII))}
    /** One bundle for each series, so a newer change takes the turn of an older one. */
    fun ref(series:String)=UUID.nameUUIDFromBytes("streamcore-series-share:$series".toByteArray()).toString()
    fun row(series:String)=ROW+ref(series)
    fun parse(row:String):String?=row.takeIf{it.startsWith(ROW)}?.removePrefix(ROW)?.takeIf(BundleWire::uuid)
}
/** A film as every device can name it. */
internal data class SharedFilm(val namespace:String,val id:String){
    override fun toString()="$namespace/$id"
    companion object{
        private val part=Regex("[A-Za-z0-9._-]{1,64}")
        fun of(item:ExternalListItem)=SharedFilm(item.namespace,item.externalId)
        fun parse(value:String)=value.split('/').let{require(it.size==2 && it.all(part::matches));SharedFilm(it[0],it[1])}
    }
}
/** The complete state of one series, so a later one replaces it as a whole. Without contents it is as the extension tells it. */
internal data class SharedSeries(val series:String,val at:Long,val device:String,val from:String,val added:List<ExternalListItem> = emptyList(),
    val removed:List<SharedFilm> = emptyList(),val order:List<SharedFilm> = emptyList()){
    val empty get()=added.isEmpty() && removed.isEmpty() && order.isEmpty()
    /** The same outcome on every device, also when two people changed it in the same millisecond. */
    fun newerThan(other:SharedSeries?)=other==null || at>other.at || at==other.at && device>other.device
    fun encode()=JSONObject().put("v",SeriesShareWire.VERSION).put("series",series).put("at",at).put("device",device).put("from",from)
        .put("added",JSONArray(added.map{ListsCodec.item(it)})).put("removed",JSONArray(removed.map{it.toString()})).put("order",JSONArray(order.map{it.toString()})).toString().toByteArray(Charsets.UTF_8)
    companion object{
        const val MAX_FILMS=400
        private fun <T> list(a:JSONArray,read:(Int)->T):List<T>{require(a.length()<=MAX_FILMS);return (0 until a.length()).map(read)}
        fun decode(bytes:ByteArray)=JSONObject(String(bytes,Charsets.UTF_8)).let{o->
            require(o.getInt("v")==SeriesShareWire.VERSION && o.getLong("at")>0 && o.getString("series").let{it.isNotBlank() && it.length<=200})
            val added=o.getJSONArray("added");val removed=o.getJSONArray("removed");val order=o.getJSONArray("order")
            SharedSeries(o.getString("series"),o.getLong("at"),WatchOnWire.device(o.getString("device")),WatchOnWire.label(o.getString("from")),
                list(added){ListsCodec.item(added.getJSONObject(it)).also{i->require(i.valid() && i.kind=="MOVIE")}},list(removed){SharedFilm.parse(removed.getString(it))},list(order){SharedFilm.parse(order.getString(it))})
        }
    }
}
/**
 * [key]: the series on this device, null until an extension here knows it. [source] and [media]: the film that carries it.
 * [sent]: the state that was last handed to the add-on, 0 for what came from elsewhere.
 */
internal data class SharedEntry(val state:SharedSeries,val here:Boolean,val key:String?=null,val source:String="",val media:String="",val sent:Long=0L){
    fun encode():JSONObject=JSONObject().put("state",String(state.encode())).put("here",here).put("key",key ?: "").put("source",source).put("media",media).put("sent",sent)
    companion object{fun decode(o:JSONObject)=SharedEntry(SharedSeries.decode(o.getString("state").toByteArray()),o.getBoolean("here"),o.getString("key").ifEmpty{null},o.getString("source"),o.getString("media"),o.getLong("sent"))}
}

internal object SeriesShare{
    /** Where the shared changes stand, next to those of the profiles. */
    val SCOPE=ProfileContext("shared-series")
    private const val SEAL="series-share"
    private val states=MutableStateFlow<Map<String,SharedEntry>?>(null)
    /** By series, null until it was read. */
    val state:StateFlow<Map<String,SharedEntry>?> get()=states
    private val gate=Mutex()
    private val background=CoroutineScope(SupervisorJob()+Dispatchers.Default)
    /** The way to the other devices; replaceable for tests without a second device. */
    @Volatile var devices:suspend (Context)->List<SyncDevice> = {KnowledgeSync.devices(it).devices}
    @Volatile var post:suspend (Context,KnowledgeRequestRow)->SyncStart = {context,row->KnowledgeSync.submit(context,row)}
    @Volatile internal var extension:suspend (Context)->String? = {Collections.extension(it)?.component?.packageName}

    private fun prefs(context:Context,profile:ProfileContext)=profilePrefs(context,"series-own",profile)
    /** Null as long as the profile did not choose. */
    fun choice(context:Context,profile:ProfileContext):Boolean?=prefs(context,profile).let{if(it.contains("share"))it.getBoolean("share",false) else null}
    fun sharing(context:Context,profile:ProfileContext)=choice(context,profile)==true
    /** Whose changes this profile sees and edits. */
    fun scope(context:Context,profile:ProfileContext)=if(sharing(context,profile))SCOPE else profile
    fun decline(context:Context,profile:ProfileContext){prefs(context,profile).edit().putBoolean("share",false).apply();SeriesOwnOrders.revision.intValue++}
    private fun self(context:Context)=synchronized(this){context.getSharedPreferences("series_share",Context.MODE_PRIVATE).let{p->
        p.getString("device",null) ?: ByteArray(8).also(SecureRandom()::nextBytes).joinToString(""){"%02x".format(it.toInt() and 255)}.also{p.edit().putString("device",it).commit()}}}

    private fun file(context:Context)=File(File(context.noBackupFilesDir,"series").apply{mkdirs()},"shared")
    suspend fun load(context:Context){if(states.value==null)gate.withLock{read(context)}}
    private suspend fun read(context:Context):Map<String,SharedEntry> = states.value ?: withContext(Dispatchers.IO){
        runCatching{file(context).takeIf{it.exists()}?.let{f->JSONArray(Store(context).catalogCrypto().open(SEAL,f.readBytes())).let{a->
            (0 until a.length()).mapNotNull{runCatching{SharedEntry.decode(a.getJSONObject(it))}.getOrNull()}.associateBy{it.state.series}}}}.getOrNull().orEmpty()
    }.also{states.value=it}
    private suspend fun write(context:Context,next:Map<String,SharedEntry>){
        if(next==states.value)return
        withContext(Dispatchers.IO+NonCancellable){
            val target=file(context);val part=File(target.parentFile,"shared.part")
            part.writeBytes(Store(context).catalogCrypto().seal(SEAL,JSONArray(next.values.map{it.encode()}).toString()));check(part.renameTo(target));states.value=next
        }
    }
    internal suspend fun clear(context:Context)=gate.withLock{read(context);write(context,emptyMap())}

    // Joining and leaving.

    /** What this profile changed itself goes along, except where something is shared already: that counts from now on. */
    suspend fun join(context:Context,profile:ProfileContext){
        val library=SeriesSync.library(context);val dao=library.dao
        val mine=gate.withLock{
            if(sharing(context,profile))return
            val taken=read(context).values.filter{!it.state.empty}.mapNotNullTo(HashSet()){it.key}
            val edits=dao.edits(profile.id).filter{it.seriesKey !in taken}
            val orders=SeriesOwnOrders.orders(context,profile).filterKeys{it !in taken}
            val keys=edits.mapTo(LinkedHashSet()){it.seriesKey}+orders.keys
            keys.forEach{dao.clearEdits(SCOPE.id,it)};edits.forEach{dao.putEdit(it.copy(profile=SCOPE.id))}
            SeriesOwnOrders.put(context,SCOPE,keys.associateWith{orders[it].orEmpty()})
            check(prefs(context,profile).edit().putBoolean("share",true).commit())
            keys
        }
        SeriesOwnOrders.changed()
        mine.forEach{changed(context,it)}
    }
    /** The profile goes on alone with what it sees now. */
    suspend fun leave(context:Context,profile:ProfileContext){
        gate.withLock{
            if(!sharing(context,profile))return
            val dao=SeriesSync.library(context).dao;val store=SeriesOwnOrders(context,profile)
            val orders=SeriesOwnOrders.orders(context,SCOPE);val active=orders.keys.filter(store::active)
            dao.edits(profile.id).mapTo(HashSet()){it.seriesKey}.forEach{dao.clearEdits(profile.id,it)}
            dao.edits(SCOPE.id).forEach{dao.putEdit(it.copy(profile=profile.id))}
            SeriesOwnOrders.put(context,profile,SeriesOwnOrders.orders(context,profile).mapValues{emptyList<String>()}+orders)
            check(prefs(context,profile).edit().apply{active.forEach{putBoolean("active:$it",true)}}.putBoolean("share",false).commit())
        }
        SeriesOwnOrders.changed()
    }
    fun choose(context:Context,profile:ProfileContext,on:Boolean){val app=context.applicationContext;background.launch{try{if(on)join(app,profile) else leave(app,profile)}catch(e:CancellationException){throw e}catch(_:Exception){}}}

    // This device changed something.

    private val waiting=mutableMapOf<String,Job>()
    /** After every change of a profile that shares. Dragging makes many of them; the other devices hear the outcome. */
    fun changedSoon(context:Context,profile:ProfileContext,key:String){
        if(!sharing(context,profile))return
        val app=context.applicationContext
        synchronized(waiting){waiting.remove(key)?.cancel();waiting[key]=background.launch{
            try{val series=stamp(app,key) ?: return@launch;delay(1500);send(app,series)}catch(e:CancellationException){throw e}catch(_:Exception){}
        }}
    }
    internal suspend fun changed(context:Context,key:String){stamp(context,key)?.let{send(context,it)}}
    /** Remembers the present state as the newest. Returns the series. */
    private suspend fun stamp(context:Context,key:String):String?=gate.withLock{withContext(Dispatchers.IO+NonCancellable){
        val library=SeriesSync.library(context);val row=library.dao.series(key) ?: return@withContext null
        val series=library.origin(row)?.second ?: return@withContext null
        val book=read(context);val old=book[series]
        val edits=library.dao.edits(SCOPE.id).filter{it.seriesKey==key};val order=SeriesOwnOrders.orders(context,SCOPE)[key].orEmpty()
        val items=(edits.map{it.ref}+order).distinct().chunked(400).flatMap{library.items(it)}.toMap()
        val next=SharedSeries(series,maxOf(System.currentTimeMillis(),(old?.state?.at ?: 0L)+1),self(context),WatchOn.label(context),edits.filter{it.added}.mapNotNull{items[it.ref]}.take(SharedSeries.MAX_FILMS),
            edits.filter{!it.added}.mapNotNull{items[it.ref]?.let(SharedFilm::of)}.take(SharedSeries.MAX_FILMS),order.mapNotNull{items[it]?.let(SharedFilm::of)}.take(SharedSeries.MAX_FILMS))
        if(old!=null && old.state.copy(at=next.at,device=next.device,from=next.from)==next && old.key==key)return@withContext series
        write(context,book+(series to SharedEntry(next,true,key)));series
    }}
    /** Hands the newest state to the add-on. Without one, or without a linked device, [catchUp] does it later. */
    private suspend fun send(context:Context,series:String){
        load(context);val entry=states.value?.get(series)?.takeIf{it.here} ?: return
        if(devices(context).isEmpty())return
        val key=entry.key ?: return
        val carrier=withContext(Dispatchers.IO){SeriesSync.library(context).read(SCOPE.id).firstOrNull{it.key==key}?.let{it.films+it.removed}.orEmpty().flatMap{it.links}.firstOrNull{WatchOn.comparable(context,it.source)}} ?: return
        gate.withLock{val book=read(context);val now=book[series]?.takeIf{it.state==entry.state} ?: return;write(context,book+(series to now.copy(source=carrier.source,media=carrier.id,sent=now.state.at)))}
        withContext(Dispatchers.IO){
            val dao=MetadataCacheDb.get(context).knowledge();val now=System.currentTimeMillis()
            val row=KnowledgeRequestRow(SeriesShareWire.ref(series),MediaKind.MOVIE.name,carrier.source,SeriesShareWire.row(series),now,now,"PLANNED")
            dao.clearPeers(row.ref);dao.putRequest(row);dao.trimRequests();dao.trimPeers()
            post(context,row)
        }
    }
    /** For a device that was linked or updated later, and for what could not be sent at the time. */
    suspend fun catchUp(context:Context){
        load(context);val mine=states.value.orEmpty().values.filter{it.here};if(mine.isEmpty())return
        val linked=devices(context).map{it.id};if(linked.isEmpty())return
        for(e in mine){
            val told=withContext(Dispatchers.IO){MetadataCacheDb.get(context).knowledge().peers(SeriesShareWire.ref(e.state.series)).filter{p->runCatching{PeerSyncState.valueOf(p.state).let{it.done || it.pending}}.getOrDefault(false)}.map{it.peer}}
            if(e.sent<e.state.at || linked.any{it !in told})send(context,e.state.series)
        }
    }

    // The bundle that carries it, on either side.

    internal suspend fun parcel(context:Context,row:String):Parcel?{
        val ref=SeriesShareWire.parse(row) ?: return null
        load(context);val e=states.value.orEmpty().values.firstOrNull{SeriesShareWire.ref(it.state.series)==ref && it.media.isNotEmpty()} ?: return null
        return Parcel(SeriesShareWire.NAMESPACE,SeriesShareWire.EDIT,e.media,e.state.encode(),true,SeriesShareWire::key)
    }
    suspend fun receive(context:Context,type:String,content:ByteArray):PeerApplied{
        require(type==SeriesShareWire.EDIT);val next=SharedSeries.decode(content)
        // A clock far ahead would win for good.
        require(next.at<=System.currentTimeMillis()+SeriesLibrary.DAY)
        val fresh=gate.withLock{
            val book=read(context)
            if(!next.newerThan(book[next.series]?.state))false else{write(context,book+(next.series to SharedEntry(next,false)));apply(context);true}
        }
        if(fresh)SeriesOwnOrders.changed()
        return PeerApplied(if(fresh)1 else 0,if(fresh)0 else 1,0,0,0)
    }
    /** Puts what was received in its place, once an extension here can say which series it is. */
    suspend fun settle(context:Context){load(context);if(states.value.orEmpty().values.none{it.key==null})return;if(gate.withLock{apply(context)})SeriesOwnOrders.changed()}
    private suspend fun apply(context:Context):Boolean=withContext(Dispatchers.IO+NonCancellable){
        val book=read(context);val open=book.values.filter{it.key==null}
        val extension=extension(context)
        if(open.isEmpty() || extension==null)return@withContext false
        val library=SeriesSync.library(context);val next=book.toMutableMap()
        for(e in open){
            val key=library.key(extension,e.state.series)
            library.replace(SCOPE.id,key,e.state)
            SeriesOwnOrders.put(context,SCOPE,mapOf(key to e.state.order.map(library::ref)))
            next[e.state.series]=e.copy(key=key)
        }
        write(context,next);true
    }
    /** The same series under the key of another extension. */
    fun move(context:Context,from:String,to:String){val app=context.applicationContext;background.launch{gate.withLock{val book=read(app);write(app,book.mapValues{(_,e)->if(e.key==from)e.copy(key=to) else e})}}}
    /** Somebody else changed this series and this profile never chose. Nothing is taken over without a tap. */
    fun offer(book:Map<String,SharedEntry>?,choice:Boolean?,key:String)=if(choice!=null)null else book?.values?.firstOrNull{it.key==key && !it.state.empty}
}

// --- screens ---------------------------------------------------------------------------------------------------
/** The question is asked once: whoever says not now finds the switch in the menu of the series. */
@Composable internal fun SharedSeriesCard(a:SeriesArrangement){
    val e=a.offer ?: return
    Card(Modifier.fillMaxWidth().testTag("series-shared"),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainerHigh)){
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            Text(if(e.here)tr("Een ander profiel heeft deze reeks aangepast") else tr("Aangepast op {0}",e.state.from),style=MaterialTheme.typography.titleSmall)
            SettingsNote(tr("Neem je dit over, dan delen jullie vanaf nu de films en volgorde van reeksen."))
            Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                TextButton(onClick={a.share(true)},modifier=Modifier.testTag("series-shared-accept")){Text(tr("Overnemen"))}
                TextButton(onClick={a.decline()}){Text(tr("Niet nu"))}
            }
        }
    }
}
