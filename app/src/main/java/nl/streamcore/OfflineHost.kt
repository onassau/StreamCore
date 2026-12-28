package nl.streamcore

import android.app.Service
import android.content.*
import android.os.*
import nl.streamcore.ipc.*
import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** An add-on that keeps titles on this device, whatever it is called. */
internal data class OfflineChoice(val component:ComponentName,val fingerprint:String,val label:String)
internal fun discoverOfflineAddons(context:Context):List<OfflineChoice> =
    context.packageManager.queryIntentServices(Intent(OfflineWire.SHELF_SERVICE),0).mapNotNull{info->
        val service=info.serviceInfo?.takeIf{it.exported && it.enabled && it.packageName!=context.packageName} ?: return@mapNotNull null
        val uid=SigningIdentity.uid(context,service.packageName) ?: return@mapNotNull null
        if(!SigningIdentity.ownsUid(context,service.packageName,uid))return@mapNotNull null
        OfflineChoice(ComponentName(service.packageName,service.name),SigningIdentity.fingerprint(context,service.packageName) ?: return@mapNotNull null,info.loadLabel(context.packageManager).toString().take(100))
    }.distinctBy{it.component}.take(16)

/** The process that opens the streams reads this too, and shared preferences do not carry over between processes. */
private fun offlineFolder(context:Context)=File(context.noBackupFilesDir,"offline").apply{mkdirs()}
private fun File.replace(bytes:ByteArray){
    val part=File(parentFile,"$name.part")
    FileOutputStream(part).use{it.write(bytes);it.fd.sync()}
    check(part.renameTo(this))
}
internal class OfflineSelection(private val context:Context){
    private val file=File(offlineFolder(context),"addon")
    private fun saved()=runCatching{file.readLines()}.getOrNull()?.takeIf{it.size==2}
    fun read():OfflineChoice?=saved()?.let{(component,pin)->discoverOfflineAddons(context).firstOrNull{it.component.flattenToString()==component && it.fingerprint==pin}}
    fun choose(choice:OfflineChoice)=choice in discoverOfflineAddons(context) && runCatching{file.replace((choice.component.flattenToString()+"\n"+choice.fingerprint).toByteArray())}.isSuccess
    fun clear(){file.delete()}
    fun authorized(uid:Int):Boolean=read()?.let{SigningIdentity.ownsUid(context,it.component.packageName,uid)} ?: false
}

/**
 * What stands behind the id of a stored title: its source and, for an account, only which stream it is. The address is
 * made at the moment of use, so a new password or server keeps working and a removed source closes the door.
 */
internal data class OfflineTicket(val source:String,val type:String="",val stream:String="",val extension:String="",val url:String=""){
    fun address(from:Source):String?=if(type.isEmpty())url.takeIf{it.isNotEmpty()} else xtream(from)?.stream(type,stream,extension)
    fun encode()=JSONObject().put("source",source).put("type",type).put("stream",stream).put("ext",extension).put("url",url).toString()
    companion object{
        private val account=Regex(""".*/(movie|series)/[^/]+/[^/]+/([^/]+)\.([A-Za-z0-9]{1,8})""")
        fun of(m:Media,from:Source):OfflineTicket{
            val known=runCatching{xtream(from)}.getOrNull();val match=account.matchEntire(m.url)
            if(known!=null && match!=null){
                val (type,stream,extension)=match.destructured
                val id=java.net.URLDecoder.decode(stream,"UTF-8")
                if(known.stream(type,id,extension)==m.url)return OfflineTicket(m.source,type,id,extension)
            }
            return OfflineTicket(m.source,url=m.url)
        }
        fun decode(raw:String)=JSONObject(raw).run{OfflineTicket(getString("source"),optString("type"),optString("stream"),optString("ext"),optString("url"))}
    }
}
internal class OfflineTickets(context:Context,private val crypto:()->CatalogCrypto={Store(context).catalogCrypto()}){
    private val folder=File(offlineFolder(context),"tickets").apply{mkdirs()}
    private fun file(id:String)=File(folder,id.also{require(OfflineWire.validId(it))})
    fun save(id:String,ticket:OfflineTicket)=file(id).replace(crypto().seal("offline-ticket:$id",ticket.encode()))
    fun read(id:String):OfflineTicket?=file(id).takeIf{it.exists()}?.let{f->runCatching{OfflineTicket.decode(crypto().open("offline-ticket:$id",f.readBytes()))}.getOrNull()}
    fun remove(id:String){file(id).delete()}
}
internal fun offlineAccount(source:Source)=runCatching{xtream(source)?.accountKey()}.getOrNull() ?: source.id

/** One answer of a provider. Failures carry a reason and never an address. */
internal class OfflineHalt(val reason:OfflineReason):IOException(reason.name)
internal class OfflineStream(private val call:Call,private val response:Response,val offset:Long,val total:Long,val resumable:Boolean):AutoCloseable{
    val input get()=response.body!!.byteStream()
    /** Broken off and not read to the end: then the connection is free at once. */
    override fun close(){call.cancel();runCatching{response.close()}}
}
internal fun openOfflineStream(address:String,allowHttp:Boolean,offset:Long,register:(Call)->Unit={}):OfflineStream{
    // No connection is kept for later: an account often has only one.
    val client=playbackHttpClient(allowHttp){connectionPool(ConnectionPool(0,1,TimeUnit.SECONDS));connectTimeout(15,TimeUnit.SECONDS);readTimeout(30,TimeUnit.SECONDS)}
    try{
        val call=client.newCall(Request.Builder().url(address).header("User-Agent",PROVIDER_USER_AGENT).header("Accept-Encoding","identity").header("Range","bytes=$offset-").build())
        register(call)
        val r=call.execute()
        if(r.code==416 && offset>0){r.close();return openOfflineStream(address,allowHttp,0,register)}
        fun stop(reason:OfflineReason):Nothing{call.cancel();r.close();throw OfflineHalt(reason)}
        if(!r.isSuccessful)stop(when(r.code){401,403,456->OfflineReason.DENIED;404,410->OfflineReason.GONE;429,458->OfflineReason.LIMIT;else->OfflineReason.SERVER})
        val type=r.header("Content-Type").orEmpty().lowercase()
        if("mpegurl" in type || "dash+xml" in type || type.startsWith("text/"))stop(OfflineReason.UNSUPPORTED)
        val range=Regex("""bytes (\d+)-\d+/(\d+)""").find(r.header("Content-Range").orEmpty())
        val partial=r.code==206
        // A server that delivers another place than asked would damage the film without a sound.
        if(partial && range?.groupValues?.get(1)?.toLongOrNull()!=offset)stop(OfflineReason.UNSUPPORTED)
        val total=if(partial)range!!.groupValues[2].toLong() else r.body?.contentLength() ?: -1L
        if(total<=0)stop(OfflineReason.UNSUPPORTED)
        return OfflineStream(call,r,if(partial)offset else 0L,total,partial)
    }catch(e:OfflineHalt){throw e}
    catch(_:StreamPolicyException){throw OfflineHalt(OfflineReason.DENIED)}
    catch(_:IllegalArgumentException){throw OfflineHalt(OfflineReason.UNKNOWN)}
    catch(_:java.net.SocketTimeoutException){throw OfflineHalt(OfflineReason.SERVER)}
    catch(_:IOException){throw OfflineHalt(OfflineReason.NETWORK)}
}

/**
 * Opens a title for the chosen add-on and passes on the content. It runs in a process of its own: Android puts a
 * process that ever showed a screen to sleep a minute after the screen goes off, even while another app is using it.
 */
class OfflineSourceService:Service(){
    private class Running(val account:String){@Volatile var call:Call?=null;@Volatile var stopped:OfflineReason?=null
        fun stop(why:OfflineReason){stopped=why;call?.cancel()}}
    private val held=mutableMapOf<IBinder,Set<String>>()
    private var running:Running?=null
    private val binder=object:IOfflineCall.Stub(){
        override fun call(operation:Int,request:Bundle):Bundle{
            val uid=Binder.getCallingUid()
            if(uid==android.os.Process.myUid() && operation==HOLD)return hold(request)
            if(!OfflineSelection(this@OfflineSourceService).authorized(uid) || !OfflineWire.compatible(request))return OfflineWire.answer(OfflineWire.REFUSED)
            if(operation!=OfflineWire.FETCH)return OfflineWire.answer(OfflineWire.INVALID)
            val token=Binder.clearCallingIdentity()
            return try{fetch(request)}
                catch(e:OfflineHalt){OfflineWire.answer(OfflineWire.FAILED,e.reason)}
                catch(_:IllegalArgumentException){OfflineWire.answer(OfflineWire.INVALID,OfflineReason.UNKNOWN)}
                catch(_:Exception){OfflineWire.answer(OfflineWire.FAILED,OfflineReason.HOST)}
                finally{Binder.restoreCallingIdentity(token)}
        }
    }
    override fun onBind(intent:Intent?):IBinder=binder
    override fun onDestroy(){synchronized(held){running?.stop(OfflineReason.HOST)};super.onDestroy()}

    /** Watching comes first: a transfer through the same account stops at once, until the viewer or its process is gone. */
    private fun hold(request:Bundle):Bundle{
        val owner=requireNotNull(request.getBinder("owner"));val accounts=request.getStringArray("accounts").orEmpty().toSet()
        synchronized(held){
            if(accounts.isEmpty())held.remove(owner) else{
                if(owner !in held)runCatching{owner.linkToDeath({synchronized(held){held.remove(owner)}},0)}
                held[owner]=accounts
            }
            running?.takeIf{it.account in accounts}?.stop(OfflineReason.WATCHING)
        }
        return OfflineWire.answer()
    }
    private fun fetch(request:Bundle):Bundle{
        val id=requireNotNull(request.getString(OfflineWire.ID));val offset=request.getLong(OfflineWire.OFFSET);require(offset>=0)
        val ticket=OfflineTickets(this).read(id) ?: throw OfflineHalt(OfflineReason.UNKNOWN)
        val source=Store(this).sourcesElsewhere().firstOrNull{it.id==ticket.source && it.enabled} ?: throw OfflineHalt(OfflineReason.UNKNOWN)
        val address=ticket.address(source) ?: throw OfflineHalt(OfflineReason.UNKNOWN)
        val mine=Running(offlineAccount(source))
        synchronized(held){
            running?.stop(OfflineReason.HOST);running=null
            if(held.values.any{mine.account in it})throw OfflineHalt(OfflineReason.WATCHING)
            running=mine
        }
        val stream=try{openOfflineStream(address,source.allowHttp,offset){mine.call=it;if(mine.stopped!=null)it.cancel()}}
            catch(e:OfflineHalt){done(mine);throw mine.stopped?.let(::OfflineHalt) ?: e}
        val pipe=ParcelFileDescriptor.createReliablePipe()
        thread(name="offline-source"){
            val out=pipe[1]
            try{
                stream.use{s->
                    val target=FileOutputStream(out.fileDescriptor);val buffer=ByteArray(64*1024)
                    while(true){val n=s.input.read(buffer);if(n<0)break;target.write(buffer,0,n)}
                }
                if(mine.stopped!=null)throw OfflineHalt(mine.stopped!!)
                out.close()
            }catch(e:Exception){runCatching{out.closeWithError((mine.stopped ?: (e as? OfflineHalt)?.reason ?: OfflineReason.NETWORK).name)}}
            finally{done(mine)}
        }
        return OfflineWire.answer().apply{putParcelable(OfflineWire.FILE,pipe[0]);putLong(OfflineWire.OFFSET,stream.offset);putLong(OfflineWire.TOTAL,stream.total);putBoolean(OfflineWire.RESUMABLE,stream.resumable)}
    }
    private fun done(r:Running){synchronized(held){if(running===r)running=null}}
    internal companion object{
        /** Only for the main process of this app. */
        const val HOLD=900
    }
}
