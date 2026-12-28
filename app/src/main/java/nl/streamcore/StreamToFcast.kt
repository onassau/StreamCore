package nl.streamcore

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.DataInputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.SocketFactory
import kotlin.concurrent.thread

private fun seconds(j:JSONObject,name:String)=j.optDouble(name,0.0).let{if(it.isFinite() && it>0 && it<1e7)(it*1000).toLong() else 0L}

/** FCast: an open protocol with free receivers. The stream address goes directly to the screen. */
internal class FcastLink private constructor(private val socket:Socket,private val server:StreamToServer):StreamToLink{
    private val input=DataInputStream(socket.getInputStream());private val output=socket.getOutputStream()
    @Volatile private var state=receiverState(ReceiverPhase.LOADING)
    @Volatile private var level:Double?=null
    @Volatile private var before=0.0
    @Volatile private var heard=System.nanoTime()
    private var started=false;private var live=false
    private fun send(opcode:Int,body:JSONObject?=null)=synchronized(output){
        val bytes=body?.toString()?.toByteArray() ?: ByteArray(0);val size=bytes.size+1
        output.write(byteArrayOf(size.toByte(),(size shr 8).toByte(),(size shr 16).toByte(),(size shr 24).toByte(),opcode.toByte())+bytes);output.flush()
    }
    private suspend fun tell(opcode:Int,body:JSONObject?=null)=withContext(Dispatchers.IO){send(opcode,body)}
    private fun listen(){
        while(true){
            val size=Integer.reverseBytes(input.readInt());if(size !in 1..64*1024)throw IOException("Frame")
            val opcode=input.readUnsignedByte();val body=ByteArray(size-1).also(input::readFully);heard=System.nanoTime()
            val j=runCatching{JSONObject(String(body,Charsets.UTF_8))}.getOrDefault(JSONObject())
            when(opcode){
                UPDATE->{
                    val at=seconds(j,"time");val all=seconds(j,"duration")
                    state=when(j.optInt("state")){
                        1->{started=true;receiverState(ReceiverPhase.PLAYING,at,all)}
                        2->{started=true;receiverState(ReceiverPhase.PAUSED,at,all)}
                        else->if(!started)state else if(!live && state.duration>0 && state.position>=state.duration-maxOf(5_000L,state.duration/50))receiverState(ReceiverPhase.ENDED,state.duration,state.duration)
                            else receiverState(if(live)ReceiverPhase.ERROR else ReceiverPhase.IDLE,state.position,state.duration)
                    }
                }
                VOLUME->level=j.optDouble("volume",-1.0).takeIf{it in 0.0..1.0}
                FAILED->state=receiverState(ReceiverPhase.ERROR,state.position,state.duration)
                PING->send(PONG)
            }
        }
    }
    override suspend fun load(item:StreamToItem,at:Long,subtitles:List<SubtitleCue>){
        started=false;live=item.live;state=receiverState(ReceiverPhase.LOADING);server.clear()
        val own=item.kept?.let{server.keep(it) ?: throw KeptTitleGone()};val url=own?.url ?: item.direct
        // Version 2 has no field for a subtitle file.
        tell(PLAY,JSONObject().put("container",own?.type ?: mediaType(url,item.live)).put("url",url).put("time",at/1000.0).put("speed",1.0))
    }
    override suspend fun play()=tell(RESUME)
    override suspend fun pause()=tell(PAUSE)
    override suspend fun seek(ms:Long)=tell(SEEK,JSONObject().put("time",ms/1000.0))
    override suspend fun stop()=tell(STOP)
    override suspend fun poll():ReceiverState?{tell(PING);return if(System.nanoTime()-heard>15_000_000_000L || socket.isClosed)null else state}
    override suspend fun volume()=level?.let{(it*100).toInt() to (it==0.0)}
    override suspend fun volumeStep(up:Boolean){level?.let{tell(SET_VOLUME,JSONObject().put("volume",(it+if(up).04 else -.04).coerceIn(0.0,1.0)))}}
    override suspend fun mute(on:Boolean){val now=level ?: return;if(on)before=now;tell(SET_VOLUME,JSONObject().put("volume",if(on)0.0 else before.coerceAtLeast(.1)))}
    override fun close(){runCatching{socket.close()}}
    companion object{
        private const val PLAY=1;private const val PAUSE=2;private const val RESUME=3;private const val STOP=4;private const val SEEK=5;private const val UPDATE=6
        private const val VOLUME=7;private const val SET_VOLUME=8;private const val FAILED=9;private const val VERSION=11;private const val PING=12;private const val PONG=13
        suspend fun open(sockets:SocketFactory,host:String,port:Int,server:StreamToServer):FcastLink=withContext(Dispatchers.IO){
            val socket=try{sockets.createSocket().apply{connect(InetSocketAddress(host,port),4_000);tcpNoDelay=true}}catch(_:IOException){throw TvUnreachable()}
            FcastLink(socket,server).also{link->
                try{link.send(VERSION,JSONObject().put("version",2))}catch(_:IOException){link.close();throw TvUnreachable()}
                thread(name="stream-to-fcast",isDaemon=true){try{link.listen()}catch(_:Exception){}finally{link.close()}}
            }
        }
    }
}
