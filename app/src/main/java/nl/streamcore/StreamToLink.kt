package nl.streamcore

import okhttp3.OkHttpClient
import java.io.Closeable
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory

internal enum class StreamToFeature{TRACKS,INSTANT_SUBTITLES,FULLSCREEN}
/** The screen answers, but does not take this title. */
internal class KeptTitleGone:IOException("Stored title cannot be opened")
internal class NotPlayable:IOException("Not played by this screen")

/**
 * One way to play on a screen. Every call belongs to the session's own queue, so an implementation
 * never handles two at once. [poll] tells what the screen does now, or null when it does not answer.
 */
internal interface StreamToLink:Closeable{
    val features:Set<StreamToFeature> get()=emptySet()
    suspend fun load(item:StreamToItem,at:Long,subtitles:List<SubtitleCue>)
    suspend fun play()
    suspend fun pause()
    suspend fun seek(ms:Long)
    suspend fun stop()
    /** Breaks off a slow answer, so that [stop] can follow at once. */
    fun interrupt(){}
    suspend fun poll():ReceiverState?
    suspend fun volume():Pair<Int,Boolean>?=null
    suspend fun volumeStep(up:Boolean){}
    suspend fun mute(on:Boolean){}
}
internal fun receiverState(phase:ReceiverPhase,position:Long=0,duration:Long=0,error:Int=0)=ReceiverState(0,phase,position,duration,emptyList(),emptyList(),false,false,error)

/** For devices inside the home network only: no proxy, no redirects, no cookies. */
internal fun localHttp(sockets:SocketFactory,seconds:Long=5):OkHttpClient=OkHttpClient.Builder().socketFactory(sockets).proxy(java.net.Proxy.NO_PROXY).followRedirects(false)
    .connectTimeout(3,TimeUnit.SECONDS).readTimeout(seconds,TimeUnit.SECONDS).callTimeout(seconds,TimeUnit.SECONDS).build()
