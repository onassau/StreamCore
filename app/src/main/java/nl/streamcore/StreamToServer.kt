package nl.streamcore

import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * What a screen on the home network may fetch from this device while a session runs: subtitles, the
 * stream itself when this device passes it on, and the page with its WebSocket for a TV browser. The
 * random path is the permission: without it every request ends in 404. Owner decision, 25 December 2026:
 * plain HTTP inside the home network is accepted.
 */
internal class StreamToServer(address:InetAddress,private val page:ByteArray?=null,@Volatile var received:(String)->Unit={}):Closeable{
    private val key=ByteArray(16).also{SecureRandom().nextBytes(it)}.joinToString(""){"%02x".format(it.toInt() and 255)}
    private val server=ServerSocket().apply{reuseAddress=true;bind(InetSocketAddress(address,0),8)}
    val url="http://${address.hostAddress}:${server.localPort}/$key/"
    private val slots=Semaphore(24)
    private val pings=Executors.newSingleThreadScheduledExecutor{Thread(it,"stream-to-ping").apply{isDaemon=true}}
    private inner class Peer(val socket:Socket,val output:OutputStream){
        fun send(opcode:Int,body:ByteArray)=synchronized(this){WebSocketFrames.write(output,opcode,body)}
        fun close(){runCatching{socket.close()}}
    }
    @Volatile private var peer:Peer?=null
    private class Upstream(val url:String,val type:String,val allowHttp:Boolean,val live:Boolean,val part:Boolean)
    private class Published(val type:String,val body:ByteArray)
    /** The file stays open until the last screen that reads it has let go. */
    private class Kept(val file:KeptFile,val type:String):Closeable{
        private val readers=HashSet<Socket>();private var over=false
        @Synchronized fun enter(s:Socket)=!over && readers.add(s)
        fun leave(s:Socket){if(synchronized(this){readers.remove(s) && over && readers.isEmpty()})file.close()}
        override fun close(){if(synchronized(this){if(over)return;over=true;readers.forEach{runCatching{it.close()}};readers.isEmpty()})file.close()}
    }
    /** Path to what it stands for. Bounded: a live playlist keeps adding addresses. */
    private val offered=object:LinkedHashMap<String,Any>(){override fun removeEldestEntry(eldest:MutableMap.MutableEntry<String,Any>?)=size>4000}
    private val names=HashMap<String,String>();private var count=0
    private val clients=HashMap<Boolean,OkHttpClient>()
    /** One connection per account: a new request for the file ends the former one. */
    private var current:Call?=null
    @Synchronized private fun offer(what:Any,extension:String):String{val path="/$key/${++count}.$extension";offered[path]=what;return path}
    @Synchronized private fun find(path:String)=offered[path]
    @Synchronized fun clear(){offered.values.forEach{(it as? Kept)?.close()};offered.clear();names.clear();current?.cancel();current=null}
    private fun address(path:String)=url.removeSuffix("/$key/")+path
    fun publish(extension:String,type:String,body:ByteArray)=address(offer(Published(type,body),extension))
    /** The screen gets an address of this device; the provider only sees this device. */
    fun relay(source:String,type:String,allowHttp:Boolean,live:Boolean):String=address(relayPath(source,type,allowHttp,live,false))
    @Synchronized private fun relayPath(source:String,type:String,allowHttp:Boolean,live:Boolean,part:Boolean):String{
        names[source]?.let{if(it in offered)return it}
        val extension=source.substringBefore('?').substringAfterLast('/').substringAfterLast('.',"").lowercase().takeIf{it.length in 2..4 && it.all(Char::isLetterOrDigit)} ?: "bin"
        return offer(Upstream(source,type,allowHttp,live,part),extension).also{names[source]=it}
    }
    /** Gives a title of this device an address of its own. Null: it can no longer be opened. */
    suspend fun keep(title:KeptTitle,accepted:String?=null):Offer?{
        val file=title.open() ?: return null
        // What is inside decides; the name comes from the provider and can be wrong.
        val head=ByteArray(FORMAT_HEAD);val n=try{file.read(0,head,head.size)}catch(_:IOException){0}
        val extension=fileExtension(head.copyOf(maxOf(n,0))) ?: title.extension.ifEmpty{"mp4"}
        val kept=Kept(file,typeFor(mediaType("title.$extension",false),accepted))
        val path=synchronized(this){if(server.isClosed)null else offer(kept,extension)}
        if(path==null)kept.close()
        return path?.let{Offer(address(it),kept.type,file.size)}
    }
    /** The same for an MKV that the screen gets as MPEG-TS, from this device or passed on from the provider. */
    fun repack(source:KeptFile,language:String,accepted:String?,sound:Long=0):Offer?{
        val film=try{MkvToTs.open(source,language,sound)}catch(e:Exception){source.close();throw e}
        val kept=Kept(film,typeFor("video/mp2t",accepted))
        val path=synchronized(this){if(server.isClosed)null else offer(kept,"ts")}
        if(path==null)kept.close()
        return path?.let{Offer(address(it),kept.type,film.size,film.duration)}
    }
    class Offer(val url:String,val type:String,val size:Long,val duration:Long=0)
    private val sent=java.util.concurrent.atomic.AtomicLong()
    /** How much of the titles of this device the screens took in this session. */
    val fetched get()=sent.get()
    val online get()=peer!=null

    fun start(){
        thread(name="stream-to",isDaemon=true){
            while(!server.isClosed){
                val socket=try{server.accept()}catch(_:IOException){if(server.isClosed)break else continue}
                if(!slots.tryAcquire()){runCatching{socket.close()};continue}
                thread(name="stream-to-client",isDaemon=true){try{socket.use(::serve)}catch(_:Exception){}finally{slots.release()}}
            }
        }
        pings.scheduleWithFixedDelay({peer?.let{p->try{p.send(WebSocketFrames.TEXT,"{\"c\":\"ping\"}".toByteArray())}catch(_:Exception){p.close()}}},5,5,TimeUnit.SECONDS)
    }
    /** False when the TV is not connected right now. */
    fun send(message:String):Boolean{
        val p=peer ?: return false
        return try{p.send(WebSocketFrames.TEXT,message.toByteArray(Charsets.UTF_8));true}catch(_:Exception){p.close();false}
    }
    override fun close(){clear();pings.shutdownNow();runCatching{server.close()};peer?.close()}

    private fun serve(socket:Socket){
        socket.soTimeout=5_000;socket.tcpNoDelay=true
        val input=socket.getInputStream();val output=socket.getOutputStream()
        val head=head(input);val request=head.first().split(' ')
        val fields=head.drop(1).mapNotNull{val i=it.indexOf(':');if(i<1)null else it.substring(0,i).trim().lowercase() to it.substring(i+1).trim()}.toMap()
        val path=request.getOrNull(1).orEmpty()
        when{
            request.first()=="OPTIONS" && find(path)!=null->reply(output,"204 No Content","text/plain",ByteArray(0))
            request.first()=="GET" || request.first()=="HEAD"->when(val what=find(path)){
                is Published->reply(output,"200 OK",what.type,what.body,request.first()=="HEAD")
                is Kept->if(what.enter(socket))try{read(output,what,request.first()=="HEAD",fields["range"])}finally{what.leave(socket)}
                is Upstream->pass(output,what,request.first()=="HEAD",fields["range"])
                else->if(request.first()=="GET")own(socket,input,output,path,fields) else reply(output,"404 Not Found","text/plain",ByteArray(0))
            }
            else->reply(output,"404 Not Found","text/plain",ByteArray(0))
        }
    }
    private fun own(socket:Socket,input:InputStream,output:OutputStream,path:String,fields:Map<String,String>){
        fun matches(expected:String)=MessageDigest.isEqual(path.toByteArray(),expected.toByteArray())
        when{
            page!=null && matches("/$key/")->reply(output,"200 OK","text/html; charset=utf-8",page)
            page!=null && matches("/$key/ws") && fields["upgrade"].equals("websocket",true) && fields["sec-websocket-key"]!=null->{
                output.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: "+
                    WebSocketFrames.accept(fields.getValue("sec-websocket-key"))+"\r\n\r\n").toByteArray(Charsets.US_ASCII));output.flush()
                socket.soTimeout=20_000
                talk(Peer(socket,output),DataInputStream(input))
            }
            else->reply(output,"404 Not Found","text/plain",ByteArray(0))
        }
    }
    private fun talk(p:Peer,input:DataInputStream){
        // A reloaded page replaces its former connection.
        val old=peer;peer=p;old?.close()
        try{
            while(true){
                val frame=WebSocketFrames.read(input)
                when(frame.first){
                    WebSocketFrames.TEXT->if(peer===p)received(String(frame.second,Charsets.UTF_8))
                    WebSocketFrames.PING->p.send(WebSocketFrames.PONG,frame.second)
                    WebSocketFrames.CLOSE->return
                }
            }
        }finally{if(peer===p)peer=null}
    }
    private fun head(input:InputStream):List<String>{
        val bytes=ByteArrayOutputStream();var tail=0
        while(true){
            val b=input.read();if(b<0 || bytes.size()>=8192)throw IOException("Request")
            bytes.write(b);tail=(tail shl 8) or b
            if(tail==0x0D0A0D0A)break
        }
        return bytes.toString("ISO-8859-1").trimEnd().split("\r\n")
    }
    /** A title of this device: any part, as often as the screen likes, without a provider. */
    private fun read(output:OutputStream,what:Kept,head:Boolean,range:String?){
        val size=what.file.size;val part=byteRange(range,size)
        if(part!=null && part.isEmpty()){head(output,"416 Range Not Satisfiable",what.type,false,listOf("Content-Range: bytes */$size","Content-Length: 0"));return}
        val bytes=part ?: (0L until size)
        head(output,if(part!=null)"206 Partial Content" else "200 OK",what.type,false,listOfNotNull("Content-Length: ${bytes.last-bytes.first+1}","Accept-Ranges: bytes",part?.let{"Content-Range: bytes ${it.first}-${it.last}/$size"}))
        if(head)return
        val buffer=ByteArray(256*1024);var at=bytes.first
        while(at<=bytes.last){
            val n=what.file.read(at,buffer,minOf(buffer.size.toLong(),bytes.last-at+1).toInt());if(n<=0)throw IOException("Stored title ended early")
            // Counted first: a screen can have the last bytes before this thread goes on.
            sent.addAndGet(n.toLong());output.write(buffer,0,n);at+=n
        }
        output.flush()
    }
    /** Passes on one request. Seeking works because the range goes to the provider unchanged. */
    private fun pass(output:OutputStream,what:Upstream,head:Boolean,range:String?){
        if(head && what.live){head(output,"200 OK",what.type,true,emptyList());return}
        val client=synchronized(this){clients.getOrPut(what.allowHttp){playbackHttpClient(what.allowHttp){connectTimeout(15,TimeUnit.SECONDS);readTimeout(30,TimeUnit.SECONDS)}}}
        val request=Request.Builder().url(what.url).header("User-Agent",PROVIDER_USER_AGENT).header("Accept-Encoding","identity")
        (if(head)"bytes=0-0" else range?.takeIf{it.startsWith("bytes=") && it.length<60})?.let{request.header("Range",it)}
        val call=client.newCall(request.build());val list=what.type==HLS_TYPE
        if(!list && !what.part)synchronized(this){current?.cancel();current=call}
        val response=try{call.execute()}catch(_:IOException){reply(output,"502 Bad Gateway","text/plain",ByteArray(0));return}
        response.use{r->
            if(!r.isSuccessful){reply(output,"${r.code} Provider","text/plain",ByteArray(0));return}
            if(list){
                val source=r.body!!.source();source.request(2L*1024*1024)
                val text=source.buffer.readUtf8(minOf(source.buffer.size,2L*1024*1024))
                // Where the list came from after redirects decides what its addresses mean.
                reply(output,"200 OK",HLS_TYPE,rewrite(text,r.request.url.toString(),what).toByteArray(),head);return
            }
            if(head){
                val total=r.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull() ?: r.body!!.contentLength().takeIf{r.code==200 && it>=0}
                head(output,"200 OK",what.type,what.live,listOfNotNull(total?.let{"Content-Length: $it"},if(r.code==206)"Accept-Ranges: bytes" else null));return
            }
            head(output,if(r.code==206)"206 Partial Content" else "200 OK",what.type,what.live,listOfNotNull(r.body!!.contentLength().takeIf{it>=0}?.let{"Content-Length: $it"},
                r.header("Content-Range")?.let{"Content-Range: $it"},if(r.code==206 || r.header("Accept-Ranges")=="bytes")"Accept-Ranges: bytes" else null))
            val input=r.body!!.byteStream();val part=ByteArray(64*1024)
            while(true){val n=input.read(part);if(n<0)break;output.write(part,0,n)}
            output.flush()
        }
    }
    private fun rewrite(text:String,base:String,what:Upstream):String{
        val from=java.net.URI(base)
        fun local(entry:String):String{
            val full=runCatching{from.resolve(entry.trim()).toString()}.getOrNull()?.takeIf{it.startsWith("http")} ?: return entry
            val path=full.substringBefore('?')
            return address(relayPath(full,if(path.endsWith(".m3u8",true) || path.endsWith(".m3u",true))HLS_TYPE else if(path.endsWith(".vtt",true))"text/vtt" else if(path.endsWith(".mp4",true) || path.endsWith(".m4s",true))"video/mp4" else if(path.endsWith(".aac",true))"audio/aac" else if(path.endsWith(".ts",true))"video/mp2t" else "application/octet-stream",what.allowHttp,false,true))
        }
        return text.lineSequence().joinToString("\n"){line->when{
            line.isBlank()->line
            line.startsWith("#")->uri.replace(line){"URI=\""+local(it.groupValues[1])+"\""}
            else->local(line)
        }}
    }
    private fun head(output:OutputStream,status:String,type:String,live:Boolean,more:List<String>){
        output.write((listOf("HTTP/1.1 $status","Content-Type: $type")+more+listOf("transferMode.dlna.org: Streaming","contentFeatures.dlna.org: ${dlnaFeatures(live)}",
            "Access-Control-Allow-Origin: *","Cache-Control: no-store","Connection: close")).joinToString("\r\n",postfix="\r\n\r\n").toByteArray(Charsets.US_ASCII))
        output.flush()
    }
    private fun reply(output:OutputStream,status:String,type:String,body:ByteArray,head:Boolean=false){
        output.write(("HTTP/1.1 $status\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\nAccess-Control-Allow-Origin: *\r\nAccess-Control-Allow-Headers: *\r\nConnection: close\r\n\r\n").toByteArray(Charsets.US_ASCII))
        if(!head)output.write(body);output.flush()
    }
    private companion object{val uri=Regex("URI=\"([^\"]+)\"")}
}
/** The small part of RFC 6455 that one browser page needs: single frames, masked by the client. */
internal object WebSocketFrames{
    const val TEXT=1;const val CLOSE=8;const val PING=9;const val PONG=10
    const val MAX_RECEIVED=64*1024
    fun accept(key:String):String=Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key+"258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray(Charsets.US_ASCII)))
    fun write(output:OutputStream,opcode:Int,body:ByteArray){
        val head=when{
            body.size<126->byteArrayOf((0x80 or opcode).toByte(),body.size.toByte())
            body.size<65536->byteArrayOf((0x80 or opcode).toByte(),126,(body.size shr 8).toByte(),body.size.toByte())
            else->byteArrayOf((0x80 or opcode).toByte(),127,0,0,0,0,(body.size shr 24).toByte(),(body.size shr 16).toByte(),(body.size shr 8).toByte(),body.size.toByte())
        }
        output.write(head);output.write(body);output.flush()
    }
    fun read(input:DataInputStream):Pair<Int,ByteArray>{
        val first=input.readUnsignedByte();val second=input.readUnsignedByte()
        if(first and 0x80==0 || first and 0x70!=0 || second and 0x80==0)throw IOException("Frame")
        val size=when(val n=second and 127){126->input.readUnsignedShort();127->throw IOException("Frame size");else->n}
        if(size>MAX_RECEIVED)throw IOException("Frame size")
        val mask=ByteArray(4).also(input::readFully);val body=ByteArray(size).also(input::readFully)
        for(i in body.indices)body[i]=(body[i].toInt() xor mask[i and 3].toInt()).toByte()
        return (first and 15) to body
    }
}
