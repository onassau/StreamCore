package nl.streamcore

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory
import javax.net.ssl.SSLContext

internal data class StreamToFound(val devices:List<StreamToDevice>,val own:String)

/** Asks one kind of question on the network; answers come straight back to the asking socket. */
private suspend fun <T:Any> askNetwork(home:HomeNetwork,questions:List<Triple<ByteArray,String,Int>>,millis:Long,rounds:Int=3,pause:Long=800,read:(ByteArray,String)->T?):List<Pair<String,T>>{
    val found=ArrayList<Pair<String,T>>()
    try{DatagramSocket(null).use{socket->
        socket.bind(InetSocketAddress(home.address,0));home.network.bindSocket(socket);socket.soTimeout=250
        val start=System.nanoTime();var asked=0
        while(found.size<64){
            currentCoroutineContext().ensureActive()
            val elapsed=(System.nanoTime()-start)/1_000_000
            if(elapsed>millis)break
            if(asked<rounds && elapsed>=asked*pause){
                asked++
                // A single refused packet must not end the search.
                questions.forEachIndexed{i,(body,host,port)->runCatching{socket.send(DatagramPacket(body,body.size,InetAddress.getByName(host),port))};if(i%32==31)Thread.sleep(10)}
            }
            val packet=DatagramPacket(ByteArray(8192),8192)
            try{socket.receive(packet)}catch(_:java.net.SocketTimeoutException){continue}
            val host=packet.address.hostAddress?.takeIf(::privateIpv4) ?: continue
            runCatching{read(packet.data.copyOf(packet.length),host)}.getOrNull()?.let{found+=host to it}
        }
    }}catch(e:CancellationException){throw e}catch(_:Exception){}
    return found
}
/** Packets for absent neighbours wait in the send buffer until the system gives up on them, so this stays small and apart. */
private suspend fun askNear(home:HomeNetwork,near:List<String>)=askNetwork(home,near.map{Triple(StreamToDiscovery.question(StreamToDiscovery.RENDERER),it,1900)},4_500,2,3_200){b,h->StreamToDiscovery.answer(String(b,Charsets.ISO_8859_1),h)}
private const val SSDP="239.255.255.250"
private fun ssdp(hosts:List<String>)=hosts.flatMap{h->listOf(StreamToDiscovery.RENDERER,StreamToDiscovery.WEBOS).map{Triple(StreamToDiscovery.question(it),h,1900)}}

/**
 * Finds screens with open discovery: UPnP for DLNA and webOS, mDNS for FCast.
 * Many routers hold back questions to the whole network, so each neighbour is also asked directly.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal suspend fun findScreens(context:Context,home:HomeNetwork):StreamToFound{
    val own=home.address.hostAddress.orEmpty()
    // Without this, a phone may drop such packets to save power.
    val lock=context.applicationContext.getSystemService(WifiManager::class.java)?.createMulticastLock("StreamCore:stream-to")?.apply{setReferenceCounted(false);runCatching{acquire()}}
    try{return coroutineScope{
        val sockets=home.network.socketFactory;val near=StreamToDiscovery.neighbours(own,home.prefix)
        val upnp=async(Dispatchers.IO){askNetwork(home,ssdp(listOf(SSDP)),4_500){b,h->StreamToDiscovery.answer(String(b,Charsets.ISO_8859_1),h)}}
        val direct=async(Dispatchers.IO){askNear(home,near)}
        val mdns=async(Dispatchers.IO){askNetwork(home,listOf(Triple(MulticastDns.question(MulticastDns.FCAST),"224.0.0.251",5353)),4_500){b,_->MulticastDns.answers(b).ifEmpty{null}}}
        val few=Dispatchers.IO.limitedParallelism(96)
        val greeted=near.map{host->async(few){
            val open=listOf(3001,3000).firstOrNull{opens(sockets,host,it)};if(open==null)null else greetTv(sockets,host,open,open==3001)?.let{host to it}
        }}.awaitAll().filterNotNull().toMap()
        StreamToFound(assemble(sockets,upnp.await()+direct.await(),mdns.await().flatMap{(host,list)->list.map{host to it}},greeted),own)
    }}finally{runCatching{lock?.release()}}
}
/** Looks at one address: a typed one, or a remembered screen that moved to another port. */
internal suspend fun identifyScreen(home:HomeNetwork,host:String):StreamToDevice?=coroutineScope{
    val sockets=home.network.socketFactory
    val upnp=async(Dispatchers.IO){askNetwork(home,ssdp(listOf(host,SSDP)),3_000){b,h->if(h==host)StreamToDiscovery.answer(String(b,Charsets.ISO_8859_1),h) else null}}
    val open=async(Dispatchers.IO){opens(sockets,host,46899)}
    val webOs=async{listOf(true,false).firstNotNullOfOrNull{secure->greetTv(sockets,host,if(secure)3001 else 3000,secure)}}
    val services=if(open.await())listOf(host to MulticastDns.Service("",46899)) else emptyList()
    assemble(sockets,upnp.await(),services,webOs.await()?.let{mapOf(host to it)}.orEmpty()).firstOrNull()
}
private fun opens(sockets:SocketFactory,host:String,port:Int)=runCatching{sockets.createSocket().use{it.connect(InetSocketAddress(host,port),700)}}.isSuccess

private suspend fun assemble(sockets:SocketFactory,upnp:List<Pair<String,StreamToDiscovery.Answer>>,mdns:List<Pair<String,MulticastDns.Service>>,webOs:Map<String,String>):List<StreamToDevice> = coroutineScope{
    (upnp.map{it.first}+mdns.map{it.first}+webOs.keys).distinct().take(48).map{host->async{
        val answers=upnp.filter{it.first==host}.map{it.second}
        val dlna=answers.filter{it.target==StreamToDiscovery.RENDERER}.mapNotNull{it.location}.distinct().firstNotNullOfOrNull{at->DlnaDescription.fetch(sockets,at)?.let{at to it}}
        val tv=webOs[host] ?: answers.firstOrNull{it.target==StreamToDiscovery.WEBOS}?.id
        val fcast=mdns.firstOrNull{it.first==host}?.second
        if(dlna==null && tv==null && fcast==null)return@async null
        StreamToDevice(dlna?.second?.id ?: tv ?: "ip:$host",
            dlna?.second?.name ?: fcast?.name?.ifBlank{null} ?: if(tv!=null)"LG TV $host" else tr("Scherm {0}",host),host,
            dlna=dlna?.first.orEmpty(),fcast=fcast?.port ?: 0,webOs=tv!=null)
    }}.awaitAll().filterNotNull().distinctBy{it.id}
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

/** The few parts of mDNS (RFC 6762) that finding a receiver takes. Asking from another port gives a direct answer. */
internal object MulticastDns{
    const val FCAST="_fcast._tcp.local"
    data class Service(val name:String,val port:Int)
    fun question(type:String):ByteArray{
        val out=ByteArrayOutputStream();out.write(byteArrayOf(0,0,0,0,0,1,0,0,0,0,0,0))
        type.split('.').forEach{out.write(it.length);out.write(it.toByteArray())};out.write(byteArrayOf(0,0,12,0,1));return out.toByteArray()
    }
    fun answers(b:ByteArray):List<Service>{
        var i=0
        fun u8()=b[i++].toInt() and 255
        fun u16()=u8() shl 8 or u8()
        fun name():List<String>{
            val parts=ArrayList<String>();var back=-1;var hops=0
            while(true){
                val n=u8()
                if(n==0)break
                if(n and 0xC0==0xC0){val to=(n and 63 shl 8) or u8();if(back<0)back=i;require(++hops<16);i=to}
                else{require(n<64 && i+n<=b.size);parts+=String(b,i,n,Charsets.UTF_8);i+=n;require(parts.size<32)}
            }
            if(back>=0)i=back
            return parts
        }
        u16();require(u16() and 0x8000!=0);val questions=u16();val records=u16()+u16()+u16();require(questions<16 && records<200)
        repeat(questions){name();i+=4}
        val ports=LinkedHashMap<List<String>,Int>()
        repeat(records){
            val owner=name();val type=u16();i+=6;val size=u16();val end=i+size;require(end<=b.size)
            if(type==33){i+=4;ports[owner]=u16()}
            i=end
        }
        return ports.mapNotNull{(owner,port)->
            if(!owner.drop(1).joinToString(".").equals(FCAST,true))return@mapNotNull null
            Service(owner.first().filterNot(Char::isISOControl).trim().take(60),port)
        }
    }
}
