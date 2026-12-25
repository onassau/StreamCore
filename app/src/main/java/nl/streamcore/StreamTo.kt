package nl.streamcore

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/** A title on its way to a TV, or waiting for the choice between TV and this device. */
internal data class TvRequest(val media:Media,val restart:Boolean,val scope:CatalogBrowseScope?,val fromPlayer:Boolean=false,val device:String="",val sameSource:Boolean=false)
internal enum class StreamToStage{CONNECTING,ASKING,OPENING,ACTIVE}
internal data class StreamToSession(val device:StreamToDevice,val item:StreamToItem,val stage:StreamToStage,val receiver:ReceiverState?=null,
    /** The page answers now. Without it the TV simply plays on. */
    val online:Boolean=false,val volume:Int?=null,val muted:Boolean=false,val subtitle:String?=null,val delay:Long=0L,val size:Double=4.4){
    /** What is known about this title; before the first report that is where it starts. */
    val position get()=receiver?.takeIf{it.phase!=ReceiverPhase.LOADING || it.position>0}?.position ?: item.at
    val duration get()=receiver?.duration ?: 0L
    val playing get()=receiver?.phase in setOf(ReceiverPhase.PLAYING,ReceiverPhase.BUFFERING,ReceiverPhase.LOADING)
}

/**
 * Plays on a TV while this device is the remote. The TV fetches the stream itself, so it uses the one
 * connection of the provider account; everything on this device that needs that connection stays away.
 */
internal object StreamTo{
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val state=MutableStateFlow<StreamToSession?>(null)
    val session:StateFlow<StreamToSession?> =state
    private val trouble=MutableStateFlow<String?>(null)
    val problem:StateFlow<String?> =trouble
    val active get()=state.value!=null
    /** Messages keep their order, and never leave from the main thread. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class) private val outgoing=Dispatchers.IO.limitedParallelism(1)
    private var job:Job?=null
    private var ending:Job?=null
    @Volatile private var control:TvControl?=null
    @Volatile private var server:StreamToServer?=null
    @Volatile private var number=0
    @Volatile private var hello=CompletableDeferred<Unit>()
    private var cues:List<SubtitleCue> = emptyList()

    fun dismissProblem(){trouble.value=null}

    @Synchronized fun start(context:Context,device:StreamToDevice,item:StreamToItem){
        val app=context.applicationContext
        end();trouble.value=null
        state.value=StreamToSession(device,item,StreamToStage.CONNECTING);cues=emptyList();number++;hello=CompletableDeferred()
        StreamToService.start(app)
        job=scope.launch{
            try{run(app,device)}
            catch(e:CancellationException){throw e}
            catch(e:Exception){
                // A newer session is not touched by the end of an older one.
                currentCoroutineContext().ensureActive()
                trouble.value=when(e){
                    is TvRefused->"De TV gaf geen toestemming. Kies op de TV voor toestaan en probeer het opnieuw."
                    is TvChanged->"De TV heeft een andere sleutel dan eerst, bijvoorbeeld na een update. Vergeet het apparaat in de lijst en kies het opnieuw."
                    is NoHomeNetwork->"Verbind dit apparaat met hetzelfde wifi-netwerk als de TV."
                    is PageMissing->"De TV opende de pagina van StreamCore niet. Controleer of telefoon en TV in hetzelfde netwerk (VLAN) zitten en of het gastnetwerk apparaten niet van elkaar scheidt."
                    is TvUnreachable->"De TV is niet bereikbaar. Zet hem aan en controleer of hij in hetzelfde netwerk zit."
                    else->"Streamen naar de TV is niet gelukt."
                }
                finish()
            }
        }
    }
    private class NoHomeNetwork:Exception()
    private class PageMissing:Exception()

    private suspend fun run(app:Context,wanted:StreamToDevice){
        val home=HomeNetwork.current(app) ?: throw NoHomeNetwork()
        if(!privateIpv4(wanted.host))throw TvUnreachable()
        val devices=StreamToDevices(app)
        // The former page must be gone first: closing it later could close the new one.
        ending?.join()
        var tv=TvControl.connect(home.network.socketFactory,wanted){state.update{it?.copy(stage=StreamToStage.ASKING)}}
        adopt(currentCoroutineContext()[Job],tv)
        // The permission is worth keeping, also when the page does not open.
        var device=tv.device.copy(lastUsed=System.currentTimeMillis());devices.remember(device)
        state.update{it?.copy(device=device,stage=StreamToStage.OPENING)}
        val page=app.assets.open("streamto/receiver.html").use{it.readBytes()}
        lateinit var receiver:StreamToServer
        receiver=StreamToServer(home.address,page,{if(server===receiver)state.update{it?.copy(online=receiver.online)}}){if(server===receiver)received(it)}
        adopt(currentCoroutineContext()[Job],receiver);receiver.start()
        tv.open(receiver.url)
        try{withTimeout(30_000){hello.await()}}catch(_:TimeoutCancellationException){throw PageMissing()}
        state.value?.device?.let{d->if(d.streamCore!=device.streamCore){device=d;devices.remember(d)}}
        state.update{it?.copy(stage=StreamToStage.ACTIVE)}
        delay(1_500)
        if(state.value?.receiver?.fullscreen!=true)runCatching{receiver.send(ReceiverWire.simple("wake"));tv.pressOk()}
        while(true){
            try{tv.volume()?.let{(level,muted)->state.update{it?.copy(volume=level,muted=muted)}}}
            catch(e:CancellationException){throw e}
            catch(_:TvUnreachable){
                // Only volume and closing need this connection; the page has its own.
                state.update{it?.copy(volume=null)}
                try{val again=TvControl.connect(home.network.socketFactory,device){};again.continueFrom(tv);tv.close();tv=again;adopt(currentCoroutineContext()[Job],again)}
                catch(e:CancellationException){throw e}catch(_:Exception){delay(10_000)}
            }catch(_:Exception){}
            delay(5_000)
        }
    }
    /** A session that ended meanwhile leaves nothing open. */
    @Synchronized private fun adopt(owner:Job?,part:java.io.Closeable){
        if(owner?.isActive!=true){part.close();throw CancellationException()}
        when(part){is TvControl->control=part;is StreamToServer->server=part}
    }
    private fun received(raw:String){
        when(val m=ReceiverWire.decode(raw)){
            is ReceiverMessage.Hello->{
                val s=state.value ?: return
                if(m.app!=s.device.streamCore)state.update{it?.copy(device=it.device.copy(streamCore=m.app))}
                // A fresh or reloaded page knows nothing; one that only lost the connection plays on.
                if(m.item!=number){
                    server?.send(ReceiverWire.load(number,s.item,s.position))
                    if(cues.isNotEmpty())sendSubtitles()
                }
                hello.complete(Unit)
            }
            is ReceiverMessage.State->if(m.value.item==number)state.update{it?.copy(receiver=m.value,online=true)}
            null->Unit
        }
    }
    /** Another title in the same session, for example the next episode. */
    @Synchronized fun play(item:StreamToItem){
        if(!active)return
        number++;cues=emptyList()
        state.update{it?.copy(item=item,receiver=null,subtitle=null,delay=0L)}
        command(ReceiverWire.load(number,item,item.at))
    }
    private fun command(message:String){scope.launch(outgoing){server?.send(message)}}
    fun toggle(){command(ReceiverWire.simple(if(state.value?.playing==true)"pause" else "play"))}
    fun pause()=command(ReceiverWire.simple("pause"))
    fun retry(){state.value?.let{s->play(StreamToItem(s.item.media,s.item.title,s.item.urls,s.position,s.item.profile))}}
    fun seek(ms:Long)=command(ReceiverWire.seek(ms.coerceAtLeast(0L)))
    fun audio(index:Int)=command(ReceiverWire.audio(index))
    fun text(index:Int){cues=emptyList();state.update{it?.copy(subtitle=null)};command(ReceiverWire.text(index))}
    fun subtitles(name:String,list:List<SubtitleCue>){cues=list;state.update{it?.copy(subtitle=name,delay=0L)};scope.launch(outgoing){sendSubtitles()}}
    private fun sendSubtitles(){server?.send(ReceiverWire.cues(cues));state.value?.let{server?.send(ReceiverWire.size(it.size));if(it.delay!=0L)server?.send(ReceiverWire.delay(it.delay))}}
    fun shiftSubtitles(ms:Long){state.update{it?.copy(delay=(it.delay+ms).coerceIn(-60_000L,60_000L))};state.value?.let{command(ReceiverWire.delay(it.delay))}}
    fun subtitleSize(value:Double){state.update{it?.copy(size=value)};command(ReceiverWire.size(value))}
    fun volume(up:Boolean)=tv{it.volumeStep(up)}
    fun mute()=tv{it.mute(state.value?.muted!=true)}
    fun fullscreen()=tv{server?.send(ReceiverWire.simple("wake"));it.pressOk()}
    private fun tv(block:suspend (TvControl)->Unit){
        val c=control ?: return
        scope.launch{runCatching{block(c);c.volume()?.let{(level,muted)->state.update{it?.copy(volume=level,muted=muted)}}}}
    }
    fun stop()=finish()
    @Synchronized private fun finish(){end();state.value=null}
    /** Lets the page stop first, so the provider connection is free, and then closes what this session opened. */
    @Synchronized private fun end(){
        job?.cancel();job=null
        val s=server;val c=control;server=null;control=null
        if(s!=null || c!=null)ending=scope.launch{
            s?.send(ReceiverWire.simple("stop"));delay(300)
            runCatching{withTimeout(5_000){c?.closeBrowser()}}
            s?.close();c?.close()
        }
    }
}
