package nl.streamcore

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
 * Offers one page and one WebSocket to a TV on the home network, only while a session runs. The random
 * path is the permission: without it every request ends in 404. Owner decision, 25 December 2026: plain
 * HTTP inside the home network is accepted for this first version.
 */
internal class StreamToServer(address:InetAddress,private val page:ByteArray,private val connected:()->Unit={},private val received:(String)->Unit):Closeable{
    private val key=ByteArray(16).also{SecureRandom().nextBytes(it)}.joinToString(""){"%02x".format(it.toInt() and 255)}
    private val server=ServerSocket().apply{reuseAddress=true;bind(InetSocketAddress(address,0),8)}
    val url="http://${address.hostAddress}:${server.localPort}/$key/"
    private val slots=Semaphore(8)
    private val pings=Executors.newSingleThreadScheduledExecutor{Thread(it,"stream-to-ping").apply{isDaemon=true}}
    private inner class Peer(val socket:Socket,val output:OutputStream){
        fun send(opcode:Int,body:ByteArray)=synchronized(this){WebSocketFrames.write(output,opcode,body)}
        fun close(){runCatching{socket.close()}}
    }
    @Volatile private var peer:Peer?=null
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
    override fun close(){pings.shutdownNow();runCatching{server.close()};peer?.close()}

    private fun serve(socket:Socket){
        socket.soTimeout=5_000;socket.tcpNoDelay=true
        val input=socket.getInputStream();val output=socket.getOutputStream()
        val head=head(input);val request=head.first().split(' ')
        val fields=head.drop(1).mapNotNull{val i=it.indexOf(':');if(i<1)null else it.substring(0,i).trim().lowercase() to it.substring(i+1).trim()}.toMap()
        val path=request.getOrNull(1).orEmpty()
        fun matches(expected:String)=MessageDigest.isEqual(path.toByteArray(),expected.toByteArray())
        when{
            request.first()=="GET" && matches("/$key/")->reply(output,"200 OK","text/html; charset=utf-8",page)
            request.first()=="GET" && matches("/$key/ws") && fields["upgrade"].equals("websocket",true) && fields["sec-websocket-key"]!=null->{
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
            connected()
            while(true){
                val frame=WebSocketFrames.read(input)
                when(frame.first){
                    WebSocketFrames.TEXT->if(peer===p)received(String(frame.second,Charsets.UTF_8))
                    WebSocketFrames.PING->p.send(WebSocketFrames.PONG,frame.second)
                    WebSocketFrames.CLOSE->return
                }
            }
        }finally{if(peer===p){peer=null;connected()}}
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
    private fun reply(output:OutputStream,status:String,type:String,body:ByteArray){
        output.write(("HTTP/1.1 $status\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n\r\n").toByteArray(Charsets.US_ASCII))
        output.write(body);output.flush()
    }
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
