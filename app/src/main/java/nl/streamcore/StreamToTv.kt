package nl.streamcore

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.net.SocketFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

/** The Wi-Fi or Ethernet network itself, so an active VPN does not carry local traffic away. */
internal class HomeNetwork(val network:Network,val address:Inet4Address,val prefix:Int){
    companion object{
        fun current(context:Context):HomeNetwork?{
            val manager=context.getSystemService(ConnectivityManager::class.java)
            @Suppress("DEPRECATION") val all=manager.allNetworks
            return all.firstNotNullOfOrNull{n->
                val c=manager.getNetworkCapabilities(n) ?: return@firstNotNullOfOrNull null
                if(c.hasTransport(NetworkCapabilities.TRANSPORT_VPN) || !(c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)))return@firstNotNullOfOrNull null
                manager.getLinkProperties(n)?.linkAddresses?.firstNotNullOfOrNull{link->(link.address as? Inet4Address)?.takeIf{privateIpv4(it.hostAddress.orEmpty())}?.let{HomeNetwork(n,it,link.prefixLength)}}
            }
        }
    }
}

internal data class TvSearch(val devices:List<StreamToDevice>,val own:String,val multicast:Boolean)

/**
 * Two ways at once: a question to the whole network, and a greeting to each address next to this device.
 * Many routers and access points hold back the first one; the second one does not depend on them.
 */
internal suspend fun findTvs(home:HomeNetwork):TvSearch=coroutineScope{
    val own=home.address.hostAddress.orEmpty()
    val asked=async(Dispatchers.IO){try{askNetwork(home)}catch(e:CancellationException){throw e}catch(_:Exception){null}}
    val greeted=async{greetNeighbours(home,own)}
    val answers=asked.await().orEmpty();val known=greeted.await()
    val http=OkHttpClient.Builder().socketFactory(home.network.socketFactory).proxy(java.net.Proxy.NO_PROXY).followRedirects(false).callTimeout(3,TimeUnit.SECONDS).build()
    val devices=withContext(Dispatchers.IO){(answers.keys+known.keys).map{host->
        val answer=answers[host]
        val name=answer?.location?.let{url->runCatching{http.newCall(Request.Builder().url(url).build()).execute().use{r->
            r.body?.source()?.let{s->s.request(64*1024);StreamToDiscovery.name(s.buffer.readUtf8(minOf(s.buffer.size,64L*1024)))}}}.getOrNull()}
        StreamToDevice(listOfNotNull(answer?.id?.takeIf{answer.exact},known[host],answer?.id).let{ids->ids.firstOrNull{it.startsWith("uuid:")} ?: ids.first()},name ?: "LG TV $host",host)
    }}
    TvSearch(devices.distinctBy{it.id},own,answers.isNotEmpty())
}
private suspend fun askNetwork(home:HomeNetwork):Map<String,StreamToDiscovery.Answer>{
    val answers=LinkedHashMap<String,StreamToDiscovery.Answer>()
    DatagramSocket(null).use{socket->
        socket.bind(InetSocketAddress(home.address,0));home.network.bindSocket(socket);socket.soTimeout=300
        val questions=listOf(StreamToDiscovery.TARGET,StreamToDiscovery.ANY).map(StreamToDiscovery::question);val group=InetAddress.getByName("239.255.255.250")
        val start=System.nanoTime();var rounds=0
        while(true){
            currentCoroutineContext().ensureActive()
            val elapsed=(System.nanoTime()-start)/1_000_000
            if(elapsed>4_500)break
            if(rounds<3 && elapsed>=rounds*800L){rounds++;questions.forEach{socket.send(DatagramPacket(it,it.size,group,1900))}}
            val packet=DatagramPacket(ByteArray(8192),8192)
            try{socket.receive(packet)}catch(_:java.net.SocketTimeoutException){continue}
            val host=packet.address.hostAddress ?: continue
            StreamToDiscovery.answer(String(packet.data,0,packet.length,Charsets.ISO_8859_1),host)?.let{if(answers.size<16 && (it.exact || host !in answers))answers[host]=it}
        }
    }
    return answers
}
@OptIn(ExperimentalCoroutinesApi::class)
private suspend fun greetNeighbours(home:HomeNetwork,own:String):Map<String,String>{
    val prefix=home.prefix;val sockets=home.network.socketFactory;val few=Dispatchers.IO.limitedParallelism(96)
    return coroutineScope{
        StreamToDiscovery.neighbours(own,prefix).map{host->async(few){
            val open=listOf(3001,3000).firstOrNull{port->runCatching{sockets.createSocket().use{it.connect(InetSocketAddress(host,port),700)}}.isSuccess}
            if(open==null)null else greetTv(sockets,host,open,open==3001)?.let{host to it}
        }}.awaitAll().filterNotNull().take(16).toMap()
    }
}
/** Asks who is there. Sends nothing about this device and needs no permission. */
internal suspend fun greetTv(sockets:SocketFactory,host:String,port:Int,secure:Boolean):String?{
    val any=RememberedCertificate("");val ssl=SSLContext.getInstance("TLS").apply{init(null,arrayOf(any),null)}
    val http=OkHttpClient.Builder().socketFactory(sockets).proxy(java.net.Proxy.NO_PROXY).followRedirects(false).connectTimeout(2,TimeUnit.SECONDS).readTimeout(3,TimeUnit.SECONDS)
        .connectionSpecs(listOf(ConnectionSpec.COMPATIBLE_TLS,ConnectionSpec.CLEARTEXT)).sslSocketFactory(ssl.socketFactory,any).hostnameVerifier{name,_->name==host}.build()
    val answer=CompletableDeferred<String?>()
    val socket=http.newWebSocket(Request.Builder().url((if(secure)"wss://" else "ws://")+host+":"+port).build(),object:WebSocketListener(){
        override fun onOpen(webSocket:WebSocket,response:Response){webSocket.send("{\"id\":\"hello\",\"type\":\"hello\",\"payload\":{}}")}
        override fun onMessage(webSocket:WebSocket,text:String){answer.complete(StreamToDiscovery.greeting(text,host))}
        override fun onFailure(webSocket:WebSocket,t:Throwable,response:Response?){answer.complete(null)}
        override fun onClosing(webSocket:WebSocket,code:Int,reason:String){webSocket.close(1000,null);answer.complete(null)}
    })
    try{return withTimeoutOrNull(4_000){answer.await()}}finally{socket.close(1000,null);http.dispatcher.executorService.shutdown()}
}

internal class TvRefused:IOException("Not allowed on the TV")
internal class TvUnreachable:IOException("TV not reachable")
internal class TvChanged:IOException("Another TV identity")

/** Remote control that the TV itself offers to phones: opens the receiver page and sets the volume.
 * The user confirms once on the TV; the resulting key is stored encrypted. */
internal class TvControl private constructor(private val http:OkHttpClient,private val socket:WebSocket,private val pending:ConcurrentHashMap<String,CompletableDeferred<JSONObject>>,
    val device:StreamToDevice):Closeable{
    private val number=AtomicInteger()
    private var browser:JSONObject?=null
    suspend fun request(uri:String,payload:JSONObject=JSONObject(),timeout:Long=6_000):JSONObject{
        val id="r"+number.incrementAndGet();val answer=CompletableDeferred<JSONObject>();pending[id]=answer
        try{
            if(!socket.send(JSONObject().put("type","request").put("id",id).put("uri","ssap://$uri").put("payload",payload).toString()))throw TvUnreachable()
            val reply=try{withTimeout(timeout){answer.await()}}catch(_:TimeoutCancellationException){throw TvUnreachable()}
            if(reply.optString("type")=="error")throw IOException("TV: "+reply.optString("error").take(80))
            return reply.optJSONObject("payload") ?: JSONObject()
        }finally{pending.remove(id)}
    }
    suspend fun open(url:String){browser=request("system.launcher/open",JSONObject().put("target",url),15_000)}
    fun continueFrom(old:TvControl){browser=old.browser}
    /** Closes only the browser window that this session opened. */
    suspend fun closeBrowser(){
        val id=browser?.optString("id")?.ifBlank{null} ?: return
        request("system.launcher/close",JSONObject().put("id",id).apply{browser?.optString("sessionId")?.ifBlank{null}?.let{put("sessionId",it)}});browser=null
    }
    suspend fun volume():Pair<Int,Boolean>?{
        val r=request("audio/getVolume");val v=r.optJSONObject("volumeStatus") ?: r
        val level=v.optInt("volume",-1);return if(level<0)null else level to (v.optBoolean("muteStatus") || v.optBoolean("muted") || v.optBoolean("mute"))
    }
    suspend fun volumeStep(up:Boolean){request(if(up)"audio/volumeUp" else "audio/volumeDown")}
    suspend fun mute(on:Boolean){request("audio/setMute",JSONObject().put("mute",on))}
    /** OK on the TV remote: a page may only go full screen after a key press. */
    suspend fun pressOk(){
        val path=request("com.webos.service.networkinput/getPointerInputSocket").getString("socketPath")
        val uri=java.net.URI(path);if(uri.host!=device.host || uri.scheme !in setOf("ws","wss"))throw IOException("Pointer address")
        val sent=CompletableDeferred<Unit>()
        val keys=http.newWebSocket(Request.Builder().url(path).build(),object:WebSocketListener(){
            override fun onOpen(webSocket:WebSocket,response:Response){webSocket.send("type:button\nname:ENTER\n\n");webSocket.close(1000,null);sent.complete(Unit)}
            override fun onFailure(webSocket:WebSocket,t:Throwable,response:Response?){sent.completeExceptionally(IOException("Pointer"))}
        })
        try{withTimeout(5_000){sent.await()}}catch(_:TimeoutCancellationException){keys.cancel();throw TvUnreachable()}
    }
    override fun close(){socket.close(1000,null);http.dispatcher.executorService.shutdown()}

    companion object{
        private val permissions=listOf("LAUNCH","LAUNCH_WEBAPP","APP_TO_APP","CLOSE","CONTROL_AUDIO","CONTROL_INPUT_MEDIA_PLAYBACK","CONTROL_MOUSE_AND_KEYBOARD","CONTROL_INPUT_TEXT","READ_RUNNING_APPS","READ_APP_STATUS")
        fun registration(key:String):String=JSONObject().put("type","register").put("id","register").put("payload",JSONObject().put("forcePairing",false).put("pairingType","PROMPT")
            .apply{if(key.isNotEmpty())put("client-key",key)}
            .put("manifest",JSONObject().put("manifestVersion",1).put("appVersion","1.0").put("permissions",JSONArray(permissions)))).toString()

        /** [asking] is called while the TV shows its question. */
        suspend fun connect(sockets:SocketFactory,device:StreamToDevice,securePort:Int=3001,plainPort:Int=3000,asking:()->Unit):TvControl{
            // Newer TVs only offer the encrypted port, older ones only the plain one. The last one that worked goes first.
            var last:IOException=TvUnreachable()
            for(secure in if(device.secure==false)listOf(false,true) else listOf(true,false)){
                try{return attempt(sockets,device,secure,if(secure)securePort else plainPort,asking)}
                catch(e:TvUnreachable){last=e}
            }
            throw last
        }
        private suspend fun attempt(sockets:SocketFactory,device:StreamToDevice,secure:Boolean,port:Int,asking:()->Unit):TvControl{
            val pin=RememberedCertificate(device.certificate)
            val ssl=SSLContext.getInstance("TLS").apply{init(null,arrayOf(pin),null)}
            val http=OkHttpClient.Builder().socketFactory(sockets).proxy(java.net.Proxy.NO_PROXY).followRedirects(false).connectTimeout(4,TimeUnit.SECONDS)
                .readTimeout(0,TimeUnit.SECONDS).pingInterval(15,TimeUnit.SECONDS).connectionSpecs(listOf(ConnectionSpec.COMPATIBLE_TLS,ConnectionSpec.CLEARTEXT))
                .sslSocketFactory(ssl.socketFactory,pin).hostnameVerifier{host,_->host==device.host}.build()
            val pending=ConcurrentHashMap<String,CompletableDeferred<JSONObject>>();val registered=CompletableDeferred<String>();val opened=CompletableDeferred<Unit>()
            val socket=http.newWebSocket(Request.Builder().url((if(secure)"wss://" else "ws://")+device.host+":"+port).build(),object:WebSocketListener(){
                override fun onOpen(webSocket:WebSocket,response:Response){opened.complete(Unit);webSocket.send(registration(device.key))}
                override fun onMessage(webSocket:WebSocket,text:String){
                    val j=runCatching{JSONObject(text)}.getOrNull() ?: return
                    when(j.optString("type")){
                        "registered"->registered.complete(j.optJSONObject("payload")?.optString("client-key")?.ifBlank{null} ?: device.key)
                        "error"->if(j.optString("id")=="register")registered.completeExceptionally(TvRefused()) else pending[j.optString("id")]?.complete(j)
                        "response"->if(j.optString("id")=="register")asking() else pending[j.optString("id")]?.complete(j)
                    }
                }
                override fun onFailure(webSocket:WebSocket,t:Throwable,response:Response?){
                    val cause=if(pin.changed)TvChanged() else TvUnreachable()
                    opened.completeExceptionally(cause);registered.completeExceptionally(cause);pending.values.forEach{it.completeExceptionally(TvUnreachable())}
                }
                override fun onClosing(webSocket:WebSocket,code:Int,reason:String){webSocket.close(1000,null)}
                override fun onClosed(webSocket:WebSocket,code:Int,reason:String){registered.completeExceptionally(TvRefused());pending.values.forEach{it.completeExceptionally(TvUnreachable())}}
            })
            try{
                try{withTimeout(6_000){opened.await()}}catch(_:TimeoutCancellationException){throw TvUnreachable()}
                val key=try{withTimeout(60_000){registered.await()}}catch(_:TimeoutCancellationException){throw TvRefused()}
                return TvControl(http,socket,pending,device.copy(key=key,secure=secure,certificate=pin.seen ?: device.certificate))
            }catch(e:Throwable){socket.cancel();http.dispatcher.executorService.shutdown();throw e}
        }
    }
}
/** TVs use a certificate of their own making. The first one is remembered; another one is refused. */
@SuppressLint("CustomX509TrustManager")
private class RememberedCertificate(private val expected:String):X509TrustManager{
    @Volatile var seen:String?=null
    @Volatile var changed=false
    override fun getAcceptedIssuers()=emptyArray<X509Certificate>()
    override fun checkClientTrusted(chain:Array<out X509Certificate>,authType:String){throw CertificateException("Not a server")}
    override fun checkServerTrusted(chain:Array<out X509Certificate>,authType:String){
        if(chain.isEmpty())throw CertificateException("No certificate")
        val print=MessageDigest.getInstance("SHA-256").digest(chain[0].encoded).joinToString(""){"%02x".format(it.toInt() and 255)}
        if(expected.isNotEmpty() && expected!=print){changed=true;throw CertificateException("Another TV identity")}
        seen=print
    }
}

internal class StreamToDevices(context:Context){
    private val app=context.applicationContext
    private val prefs=app.getSharedPreferences("stream_to_devices",Context.MODE_PRIVATE)
    private fun crypto()=Store(app).catalogCrypto()
    fun read():List<StreamToDevice> = synchronized(lock){
        val raw=prefs.getString("devices",null) ?: return emptyList()
        runCatching{val a=JSONArray(crypto().open(AAD,java.util.Base64.getDecoder().decode(raw)));(0 until a.length()).map{StreamToDevice.from(a.getJSONObject(it))}}.getOrDefault(emptyList())
    }
    private fun write(list:List<StreamToDevice>){prefs.edit().putString("devices",java.util.Base64.getEncoder().encodeToString(crypto().seal(AAD,JSONArray(list.map{it.json()}).toString()))).apply()}
    fun remember(device:StreamToDevice)=synchronized(lock){write((listOf(device)+read().filter{it.id!=device.id && it.host!=device.host}).take(16))}
    fun forget(id:String)=synchronized(lock){write(read().filter{it.id!=id})}
    private companion object{val lock=Any();const val AAD="stream-to-devices-v1"}
}
