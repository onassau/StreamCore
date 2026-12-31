package nl.streamcore

import android.content.*
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.*
import android.system.ErrnoException
import android.system.Os
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nl.streamcore.ipc.*
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException

/** One bound service that answers [IOfflineCall]; binds again by itself after the other side was updated or stopped. */
private class OfflineLine(private val context:Context){
    private val gate=Mutex()
    private var connection:ServiceConnection?=null
    private var live:IOfflineCall?=null
    suspend fun call(target:ComponentName,action:String,operation:Int,request:Bundle):Bundle?=withContext(Dispatchers.IO){
        val service=gate.withLock{live?.takeIf{it.asBinder().isBinderAlive} ?: bind(target,action)} ?: return@withContext null
        try{service.call(operation,request).also{it.classLoader=ParcelFileDescriptor::class.java.classLoader}.takeIf(OfflineWire::ok)}catch(_:RemoteException){null}catch(_:RuntimeException){null}
    }
    private suspend fun bind(target:ComponentName,action:String):IOfflineCall?{
        release()
        val ready=CompletableDeferred<IOfflineCall?>()
        val c=object:ServiceConnection{
            override fun onServiceConnected(name:ComponentName,binder:IBinder){ready.complete(IOfflineCall.Stub.asInterface(binder))}
            override fun onServiceDisconnected(name:ComponentName){}
            override fun onNullBinding(name:ComponentName){ready.complete(null)}
            override fun onBindingDied(name:ComponentName){ready.complete(null)}
        }
        connection=c
        // An app on the screen lends its rights to the add-on, so that Android accepts a transfer that the user starts here.
        val flags=Context.BIND_AUTO_CREATE or if(Build.VERSION.SDK_INT>=34)Context.BIND_ALLOW_ACTIVITY_STARTS else 0
        if(!runCatching{context.bindService(Intent(action).setComponent(target),c,flags)}.getOrDefault(false))return null
        return withTimeoutOrNull(8_000){ready.await()}.also{live=it}
    }
    fun release(){connection?.let{runCatching{context.unbindService(it)}};connection=null;live=null}
}

/** [linked]: an add-on is chosen and present. [answered]: it told what it has; until then nothing is known. */
internal data class OfflineView(val linked:Boolean=false,val answered:Boolean=false,val items:List<OfflineItem> = emptyList(),val free:Long=0,val used:Long=0,val wifiOnly:Boolean=true,val chargingOnly:Boolean=false){
    private val byId by lazy{items.associateBy{it.id}}
    fun item(m:Media)=byId[offlineId(m)]
    val ready get()=items.filter{it.ready}
    val active get()=items.any{it.state in setOf(OfflineState.QUEUED,OfflineState.LOADING,OfflineState.WAITING)}
}
internal fun offlineId(m:Media)=offlineId(m.source,m.kind,m.id)
internal fun offlineId(source:String,kind:MediaKind,id:String)=stableId("offline-v1",source,kind.name,id)
/** What this app gets back with a stored title: enough to recognise it, to keep its progress and to play the next one. */
internal fun offlineCard(m:Media,series:Media?)=OfflineCard(m.displayTitle().ifBlank{m.title}.take(300),series?.displayTitle()?.take(300).orEmpty(),episodeNumber(m).season?.takeIf{series!=null} ?: 0,episodeNumber(m).episode?.takeIf{series!=null} ?: 0,
    m.identity().year ?: 0,m.url.substringBefore('?').substringBefore('#').substringAfterLast('/').substringAfterLast('.',"").lowercase().takeIf{it.matches(Regex("[a-z0-9]{1,8}"))}.orEmpty(),
    JSONObject().put("k",m.kind.name).put("s",m.source).put("m",m.id).put("t",m.title.take(600)).put("p",m.seriesId).put("n",m.season).put("e",m.episode).apply{m.releaseDate?.let{put("r",it)};m.providerYear?.let{put("y",it)}}.toString())
internal fun offlineMedia(item:OfflineItem,url:String=""):Media?=runCatching{
    val o=JSONObject(item.card.own)
    Media(o.getString("m"),o.getString("s"),o.getString("t"),MediaKind.valueOf(o.getString("k")),url,seriesId=o.optString("p"),season=o.optInt("n"),episode=o.optInt("e"),
        releaseDate=if(o.has("r"))o.getLong("r") else null,providerYear=if(o.has("y"))o.getInt("y") else null).takeIf{offlineId(it)==item.id}
}.getOrNull()
/** The next stored episode of the same series, also when one in between is not here. */
internal fun nextStored(current:Media,items:List<OfflineItem>):OfflineItem?{
    val now=items.firstOrNull{it.id==offlineId(current)} ?: return null
    if(current.kind!=MediaKind.EPISODE)return null
    return items.filter{it.ready && it.id!=now.id && offlineMedia(it)?.let{m->m.source==current.source && m.seriesId==current.seriesId}==true}
        .filter{compareValuesBy(it,now,{i->i.card.season},{i->i.card.episode})>0}.minWithOrNull(compareBy({it.card.season},{it.card.episode}))
}

/** Three seconds between two questions, or five without the add-on, slowly up to ten while nothing changes. */
internal fun shelfPause(linked:Boolean,quiet:Int):Long=((if(linked)3_000L else 5_000L)+quiet*1_000L).coerceAtMost(10_000L)
/** The titles on this device, as the add-on reports them. Everything here stands still when no add-on is chosen. */
internal object OfflineShelf{
    private val states=MutableStateFlow(OfflineView())
    val state:StateFlow<OfflineView> get()=states
    private var shelf:OfflineLine?=null
    private var host:OfflineLine?=null
    private val owner=Binder()
    private var choice:OfflineChoice?=null
    private var revision=-1L
    private val busy=Mutex()
    private val playing=java.util.concurrent.atomic.AtomicInteger();@Volatile private var followed=false
    private val sizes=java.util.concurrent.ConcurrentHashMap<String,Long>()

    /** A stored title is open: it plays here, on a TV, or in the departure check. */
    val inUse get()=playing.get()>0
    /** Runs while the app is on the screen; asks often when something moves and seldom when nothing does. */
    suspend fun follow(context:Context){
        val app=context.applicationContext
        followed=true
        // Nothing moves: the questions come further apart. An order of the user changes the answer, and that ends the pause.
        var quiet=0;var before=states.value
        try{while(true){
            refresh(app);val now=states.value
            quiet=if(now==before)quiet+1 else 0;before=now
            if(now.active)delay(1_000) else withTimeoutOrNull(shelfPause(now.linked,quiet)){states.first{it!=now}}
        }}
        // Without a screen nobody looks, unless the film that plays comes from the add-on.
        finally{followed=false;if(playing.get()==0)withContext(NonCancellable+Dispatchers.Main.immediate){shelf?.release()}}
    }
    suspend fun refresh(context:Context)=busy.withLock{
        val app=context.applicationContext
        OfflineTrips.load(app)
        val now=withContext(Dispatchers.IO){runCatching{OfflineSelection(app).read()}.getOrNull()}
        if(now!=choice){choice=now;revision=-1;shelf?.release();states.value=OfflineView(linked=now!=null)}
        if(now==null)return@withLock
        val found=mutableListOf<OfflineItem>();var from=0;var first:Bundle?=null
        while(true){
            val part=send(app,OfflineWire.LIST){putLong(OfflineWire.KNOWN,if(from==0)revision else -1);putInt(OfflineWire.FROM,from)} ?: return@withLock
            @Suppress("DEPRECATION")
            val rows=part.getParcelableArrayList<Bundle>(OfflineWire.ITEMS) ?: return@withLock
            rows.mapNotNullTo(found,OfflineItem::from);if(first==null)first=part
            from=part.getInt(OfflineWire.NEXT,-1);if(from<=0 || found.size>5_000)break
        }
        val b=first ?: return@withLock
        revision=b.getLong(OfflineWire.REVISION)
        states.value=OfflineView(true,true,found,b.getLong(OfflineWire.FREE),b.getLong(OfflineWire.USED),b.getBoolean(OfflineWire.WIFI_ONLY,true),b.getBoolean(OfflineWire.CHARGING_ONLY))
        OfflineTrips.keep(app,found.map{it.id}.toSet())
    }
    private suspend fun send(app:Context,operation:Int,fill:Bundle.()->Unit):Bundle?{
        val target=choice ?: return null
        val line=shelf ?: OfflineLine(app).also{shelf=it}
        return line.call(target.component,OfflineWire.SHELF_SERVICE,operation,OfflineWire.request().apply(fill))
    }
    private suspend fun ask(context:Context,operation:Int,fill:Bundle.()->Unit):Bundle?{
        if(choice==null)refresh(context)
        return send(context.applicationContext,operation,fill).also{refresh(context)}
    }
    suspend fun add(context:Context,media:Media,series:Media?,source:Source,poster:ByteArray?):Boolean{
        val id=offlineId(media)
        withContext(Dispatchers.IO){OfflineTickets(context).save(id,OfflineTicket.of(media,source))}
        return ask(context,OfflineWire.ADD){putString(OfflineWire.ID,id);putString(OfflineWire.CARD,offlineCard(media,series).encode());poster?.let{putByteArray(OfflineWire.POSTER,it)}}!=null
    }
    suspend fun remove(context:Context,items:List<OfflineItem>){for(i in items)if(ask(context,OfflineWire.REMOVE){putString(OfflineWire.ID,i.id)}!=null)withContext(Dispatchers.IO){OfflineTickets(context).remove(i.id)}}
    suspend fun pause(context:Context,items:List<OfflineItem>){for(i in items)ask(context,OfflineWire.PAUSE){putString(OfflineWire.ID,i.id)}}
    suspend fun resume(context:Context,items:List<OfflineItem>){for(i in items)ask(context,OfflineWire.RESUME){putString(OfflineWire.ID,i.id)}}
    suspend fun rules(context:Context,wifi:Boolean,charging:Boolean){ask(context,OfflineWire.RULES){putBoolean(OfflineWire.WIFI_ONLY,wifi);putBoolean(OfflineWire.CHARGING_ONLY,charging)}}
    suspend fun poster(context:Context,id:String):ByteArray?=send(context.applicationContext,OfflineWire.POSTER_OF){putString(OfflineWire.ID,id)}?.getByteArray(OfflineWire.POSTER)
    suspend fun open(context:Context,item:OfflineItem):OfflineFile?{
        val answer=ask(context,OfflineWire.OPEN){putString(OfflineWire.ID,item.id)} ?: return null
        @Suppress("DEPRECATION")
        val file=answer.getParcelable<ParcelFileDescriptor>(OfflineWire.FILE) ?: return null
        playing.incrementAndGet()
        // The last one that closes, long after the screen went away, lets the add-on rest.
        return OfflineFile(file,answer.getLong(OfflineWire.TOTAL)){if(playing.decrementAndGet()==0 && !followed)android.os.Handler(android.os.Looper.getMainLooper()).post{if(playing.get()==0 && !followed)shelf?.release()}}
    }
    /** The address as it would be now, so that progress of a stored title and of the stream are one and the same. */
    suspend fun media(context:Context,item:OfflineItem,sources:List<Source>):Media?=withContext(Dispatchers.IO){
        val m=offlineMedia(item) ?: return@withContext null
        val address=runCatching{OfflineTickets(context).read(item.id)?.let{t->sources.firstOrNull{it.id==t.source}?.let(t::address)}}.getOrNull()
        m.copy(url=address.orEmpty())
    }

    private var asked=emptySet<String>()
    /** Tells the process that opens the streams through which accounts somebody is watching. */
    suspend fun watching(context:Context,sources:List<Source>){
        val accounts=if(states.value.linked && states.value.active)sources.map(::offlineAccount).toSet() else emptySet()
        if(accounts==asked)return
        val app=context.applicationContext;val line=host ?: OfflineLine(app).also{host=it}
        withTimeoutOrNull(3_000){line.call(ComponentName(app,OfflineSourceService::class.java),OfflineWire.SOURCE_SERVICE,OfflineSourceService.HOLD,Bundle().apply{putBinder("owner",owner);putStringArray("accounts",accounts.toTypedArray())})}
        asked=accounts;if(accounts.isEmpty())line.release()
    }
    /** Somebody watches, or a transfer runs, through this account. */
    fun busy(source:Source)=asked.isNotEmpty() || states.value.items.any{it.state==OfflineState.LOADING && offlineMedia(it)?.source==source.id}
    /** The real size, asked once per title and never while the account is in use. Null: not known. */
    suspend fun size(m:Media,source:Source):Long?{
        val id=offlineId(m);sizes[id]?.let{return it.takeIf{n->n>0}}
        if(busy(source))return null
        return withContext(Dispatchers.IO){
            try{openOfflineStream(m.url,source.allowHttp,0).use{it.total}.also{sizes[id]=it}}
            catch(e:OfflineHalt){if(!e.reason.again)sizes[id]=-1;null}
        }
    }
}

/** A stored title, opened to play. Blocks are unsealed one by one, when the player asks for them. */
internal class OfflineFile(private val file:ParcelFileDescriptor,override val size:Long,private val closed:()->Unit):KeptFile{
    private val open=java.util.concurrent.atomic.AtomicBoolean(true)
    @UnstableApi fun source()=DataSource.Factory{Reader()}
    override fun close(){if(open.compareAndSet(true,false)){runCatching{file.close()};closed()}}
    override fun read(at:Long,into:ByteArray,length:Int)=pread(into,0,length,at)
    private fun pread(into:ByteArray,offset:Int,length:Int,at:Long)=try{Os.pread(file.fileDescriptor,into,offset,length,at)}catch(e:ErrnoException){throw IOException("Stored title cannot be read",e)}
    @UnstableApi private inner class Reader:BaseDataSource(false){
        private var at=0L;private var left=0L;private var uri:Uri?=null
        override fun open(spec:DataSpec):Long{
            transferInitializing(spec);uri=spec.uri;at=spec.position
            if(at>size)throw androidx.media3.datasource.DataSourceException(androidx.media3.common.PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
            left=if(spec.length==C.LENGTH_UNSET.toLong())size-at else minOf(spec.length,size-at)
            transferStarted(spec);return left
        }
        override fun read(buffer:ByteArray,offset:Int,length:Int):Int{
            if(length==0)return 0
            if(left<=0)return C.RESULT_END_OF_INPUT
            val n=pread(buffer,offset,minOf(length.toLong(),left).toInt(),at)
            if(n<=0)throw IOException("Stored title ended early")
            at+=n;left-=n;bytesTransferred(n);return n
        }
        override fun getUri()=uri
        override fun close(){if(uri!=null){uri=null;transferEnded()}}
    }
}

/** A small picture that travels with the title, so the shelf looks the same without internet. */
internal fun offlinePoster(picture:Bitmap?):ByteArray?{
    val soft=picture?.let{if(it.config==Bitmap.Config.HARDWARE)it.copy(Bitmap.Config.ARGB_8888,false) else it} ?: return null
    val scale=minOf(1f,360f/maxOf(soft.width,1));val small=if(scale<1f)Bitmap.createScaledBitmap(soft,360,(soft.height*scale).toInt().coerceAtLeast(1),true) else soft
    for(quality in listOf(85,70,50)){val out=ByteArrayOutputStream();small.compress(Bitmap.CompressFormat.JPEG,quality,out);if(out.size()<=OfflineWire.MAX_POSTER)return out.toByteArray()}
    return null
}
internal fun hasInternet(context:Context)=context.getSystemService(ConnectivityManager::class.java).run{getNetworkCapabilities(activeNetwork)}?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)==true
internal object OfflinePreferences{
    private fun prefs(context:Context)=context.applicationContext.getSharedPreferences("offline",Context.MODE_PRIVATE)
    /** Shows "Lokaal bewaren" at stored titles. */
    fun save(context:Context)=prefs(context).getBoolean("save",false)
    fun setSave(context:Context,on:Boolean){prefs(context).edit().putBoolean("save",on).apply()}
}
