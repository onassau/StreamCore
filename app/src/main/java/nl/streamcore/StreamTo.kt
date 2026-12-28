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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.Closeable
import java.io.IOException

/** A title on its way to a TV, or waiting for the choice between TV and this device. */
internal data class TvRequest(val media:Media,val restart:Boolean,val scope:CatalogBrowseScope?,val fromPlayer:Boolean=false,val device:String="",val sameSource:Boolean=false)
internal enum class StreamToStage{CONNECTING,ASKING,OPENING,ACTIVE}
internal data class StreamToSession(val device:StreamToDevice,val item:StreamToItem,val stage:StreamToStage,val receiver:ReceiverState?=null,
    /** The screen answers now. Without it the title may simply play on. */
    val online:Boolean=false,val volume:Int?=null,val muted:Boolean=false,val subtitle:String?=null,val delay:Long=0L,val size:Double=4.4,
    val route:StreamToRoute?=null,val features:Set<StreamToFeature> =emptySet(),val otherRoute:Boolean=false){
    /** What is known about this title; before the first report that is where it starts. */
    val position get()=receiver?.takeIf{it.phase!=ReceiverPhase.LOADING || it.position>0}?.position ?: item.at
    val duration get()=receiver?.duration ?: 0L
    val playing get()=receiver?.phase in setOf(ReceiverPhase.PLAYING,ReceiverPhase.BUFFERING,ReceiverPhase.LOADING)
}

/**
 * Plays on a screen in the home while this device is the remote. The screen, or this device on its behalf,
 * uses the one connection of the provider account; everything else that needs it stays away.
 */
internal object StreamTo{
    val TV_KEYS=setOf("UP","DOWN","LEFT","RIGHT","ENTER","BACK")
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val state=MutableStateFlow<StreamToSession?>(null)
    val session:StateFlow<StreamToSession?> =state
    private val trouble=MutableStateFlow<String?>(null)
    val problem:StateFlow<String?> =trouble
    val active get()=state.value!=null
    /** Commands keep their order and never run on the main thread; the link handles one at a time. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class) private val orders=Dispatchers.IO.limitedParallelism(1)
    private val turn=Mutex()
    private var job:Job?=null
    private var ending:Job?=null
    private var reload:Job?=null
    @Volatile private var link:StreamToLink?=null
    @Volatile private var control:TvControl?=null
    @Volatile private var server:StreamToServer?=null
    @Volatile private var home:HomeNetwork?=null
    @Volatile private var cues:List<SubtitleCue> = emptyList()

    fun dismissProblem(){trouble.value=null}

    /** With [only], just that way is tried; otherwise the next one follows when a screen does not take the title. */
    @Synchronized fun start(context:Context,device:StreamToDevice,item:StreamToItem,only:StreamToRoute?=null,subtitle:Pair<String,List<SubtitleCue>>?=null){
        val app=context.applicationContext
        end();trouble.value=null;cues=subtitle?.second.orEmpty()
        state.value=StreamToSession(device,item,StreamToStage.CONNECTING,subtitle=subtitle?.first)
        StreamToService.start(app)
        job=scope.launch{
            try{run(app,device,item,only)}
            catch(e:CancellationException){throw e}
            catch(e:Exception){
                // A newer session is not touched by the end of an older one.
                currentCoroutineContext().ensureActive()
                val text=when(e){
                    is TvRefused->tr("De TV gaf geen toestemming. Kies op de TV voor toestaan en probeer het opnieuw.")
                    is TvChanged->tr("De TV heeft een andere sleutel dan eerst, bijvoorbeeld na een update. Vergeet het apparaat in de lijst en kies het opnieuw.")
                    is NoHomeNetwork->tr("Verbind dit apparaat met hetzelfde wifi-netwerk als de TV.")
                    is NoReceiver->tr("Dit apparaat biedt geen ondersteunde manier om te streamen. Zet op de TV het delen van media (DLNA, SmartShare of DMR) aan.")
                    is PageMissing->tr("De TV opende de pagina van StreamCore niet.")
                    is KeptTitleGone->tr("Deze titel kon niet worden geopend. Probeer het opnieuw of zet hem opnieuw klaar.")
                    is NotPlayable->if(item.kept!=null)refusedText(keptContent(app,item.kept),server?.fetched ?: 0) else tr("De TV accepteert deze stream niet.")
                    is TvUnreachable->tr("De TV is niet bereikbaar. Zet hem aan en controleer of hij in hetzelfde netwerk zit.")
                    else->tr("Streamen naar de TV is niet gelukt.")
                }
                currentCoroutineContext().ensureActive()
                trouble.value=text
                finish()
            }
        }
    }
    private class NoHomeNetwork:Exception()
    private class NoReceiver:Exception()

    private suspend fun run(app:Context,wanted:StreamToDevice,item:StreamToItem,only:StreamToRoute?){
        val network=HomeNetwork.current(app) ?: throw NoHomeNetwork();home=network
        if(!privateIpv4(wanted.host))throw TvUnreachable()
        val devices=StreamToDevices(app);val sockets=network.network.socketFactory
        // The former player must be gone first: ending it later could end the new one.
        ending?.join()
        // Ports change when a TV restarts, so what was remembered is checked.
        var description=if(wanted.dlna.isEmpty())null else DlnaDescription.fetch(sockets,wanted.dlna)
        val device=if(description!=null)wanted else identifyScreen(network,wanted.host)?.let(wanted::seenAs)?.also{if(it.dlna.isNotEmpty())description=DlnaDescription.fetch(sockets,it.dlna)}
            ?: if(wanted.webOs)wanted else throw TvUnreachable()
        val routes=device.routes(item.kept!=null)
        if(routes.isEmpty())throw NoReceiver()
        val page=app.assets.open("streamto/receiver.html").use{it.readBytes()}
        val files=StreamToServer(network.address,page);adopt(files);files.start()
        state.update{it?.copy(device=device,otherRoute=routes.size>1)}
        var last:Exception=NotPlayable()
        val order=only?.let(::listOf)?.filter{it in routes}?.ifEmpty{null} ?: routes
        for(route in order){
            state.update{it?.copy(route=route,stage=StreamToStage.CONNECTING,receiver=null,online=false,volume=null)}
            var opened:StreamToLink?=null
            try{
                val next=when(route){
                    StreamToRoute.DLNA,StreamToRoute.DLNA_RELAY->DlnaLink(sockets,description ?: throw TvUnreachable(),files,route==StreamToRoute.DLNA_RELAY)
                    StreamToRoute.FCAST->FcastLink.open(sockets,device.host,device.fcast,files)
                    StreamToRoute.PAGE->PageLink(permitted(app,sockets,device),files)
                }
                opened=next;adopt(next)
                state.update{it?.copy(stage=StreamToStage.OPENING,features=next.features)}
                turn.withLock{next.load(item,item.at,cues)}
                if(!plays(next,item.live || route==order.last()))throw NotPlayable()
                // What worked for a title of this device says nothing about a stream.
                (state.value?.device ?: device).let{d->devices.remember(d.copy(lastUsed=System.currentTimeMillis(),worked=if(item.kept==null)route else d.worked,streamCore=route==StreamToRoute.PAGE && next is PageLink && next.app))}
                state.update{it?.copy(stage=StreamToStage.ACTIVE)}
                follow(next)
            }catch(e:CancellationException){throw e}
            catch(e:Exception){
                if(e is KeptTitleGone)throw e
                last=e
                opened?.let{l->withTimeoutOrNull(5_000){turn.withLock{try{l.stop()}catch(_:IOException){}}};if(link===l)link=null;l.close()}
                // The provider needs a moment to release the former connection.
                delay(1_500)
            }
        }
        throw last
    }
    /**
     * Waits for the picture. Some players say that they play while the provider refused them, so without
     * [trusting] there has to be a length or a moving clock before the other ways are left aside.
     */
    private suspend fun plays(l:StreamToLink,trusting:Boolean):Boolean{
        val end=System.nanoTime()+40_000_000_000L;var since=0L;var from=Long.MAX_VALUE
        while(System.nanoTime()<end){
            val now=turn.withLock{l.poll()}
            if(now!=null){show(now);when(now.phase){
                ReceiverPhase.PAUSED->return true
                ReceiverPhase.PLAYING->{
                    if(since==0L)since=System.nanoTime();from=minOf(from,now.position)
                    if(trusting || now.duration>0 || now.position>=from+1_000)return true
                    if(System.nanoTime()-since>15_000_000_000L)return false
                }
                ReceiverPhase.ERROR->return false;else->if(now.blocked)return true
            }}
            delay(700)
        }
        return false
    }
    private suspend fun follow(l:StreamToLink):Nothing{
        var missed=0;var round=0
        while(true){
            val now=try{turn.withLock{l.poll()}}catch(e:CancellationException){throw e}catch(_:Exception){null}
            if(now!=null){missed=0;show(now)}else if(++missed>=3)state.update{it?.copy(online=false)}
            if(now!=null && round++%5==0)volume(l)
            delay(1_000)
        }
    }
    private fun show(now:ReceiverState){state.update{it?.copy(receiver=now,online=true)}}
    private suspend fun volume(l:StreamToLink){
        val v=try{turn.withLock{l.volume()}}catch(e:CancellationException){throw e}catch(_:Exception){null}
        state.update{it?.copy(volume=v?.first,muted=v?.second==true)}
    }
    /** Asks for the TV's permission once; only its browser and its remote keys need it. */
    private suspend fun permitted(app:Context,sockets:javax.net.SocketFactory,device:StreamToDevice):TvControl{
        control?.let{return it}
        val tv=TvControl.connect(sockets,device){state.update{it?.copy(stage=if(it.stage==StreamToStage.ACTIVE)it.stage else StreamToStage.ASKING)}}
        adopt(tv)
        val known=tv.device.let{t->(state.value?.device ?: device).copy(key=t.key,certificate=t.certificate,secure=t.secure)}
        StreamToDevices(app).remember(known.copy(lastUsed=System.currentTimeMillis()));state.update{it?.copy(device=known)}
        return tv
    }
    /** A session that ended meanwhile leaves nothing open. */
    private suspend fun adopt(part:Closeable){
        val owner=currentCoroutineContext()[Job]
        synchronized(this){
            if(owner?.isActive!=true || state.value==null){part.close();throw CancellationException()}
            when(part){is StreamToLink->link=part;is TvControl->control=part;is StreamToServer->server=part}
        }
    }
    /** Another title in the same session, for example the next episode. */
    fun play(item:StreamToItem){
        if(!active)return
        cues=emptyList()
        state.update{it?.copy(item=item,receiver=null,subtitle=null,delay=0L)}
        load(item,item.at)
    }
    private fun load(item:StreamToItem,at:Long)=order{l->
        // Until the screen reports again, nothing old is shown as if it belonged to this title.
        show(receiverState(ReceiverPhase.LOADING,at,state.value?.duration ?: 0))
        try{l.load(item,at,SubtitleFile.shifted(cues,if(StreamToFeature.INSTANT_SUBTITLES in l.features)0 else state.value?.delay ?: 0))}
        catch(e:IOException){if(e !is NotPlayable && e !is KeptTitleGone)throw e;show(receiverState(ReceiverPhase.ERROR,at))}
    }
    private fun order(block:suspend (StreamToLink)->Unit){
        val l=link ?: return
        scope.launch(orders){turn.withLock{if(link===l)try{block(l)}catch(e:CancellationException){throw e}catch(_:Exception){/* The next report shows what really happened. */}}}
    }
    fun toggle(){
        val s=state.value ?: return
        when{s.receiver?.phase in setOf(ReceiverPhase.IDLE,ReceiverPhase.ENDED,ReceiverPhase.ERROR)->retry();s.playing->order{it.pause()};else->order{it.play()}}
    }
    fun retry(){val s=state.value ?: return;load(s.item,if(s.item.live || s.receiver?.phase==ReceiverPhase.ENDED)0 else s.position)}
    /** The same title, asked in the next way that this screen knows. */
    fun otherRoute(context:Context){
        val s=state.value ?: return;val routes=s.device.copy(worked=null).routes(s.item.kept!=null);if(routes.size<2)return
        start(context,s.device,s.item.from(if(s.item.live)0 else s.position),routes[(routes.indexOf(s.route)+1)%routes.size],s.subtitle?.let{it to cues})
    }
    fun seek(ms:Long){val to=ms.coerceAtLeast(0L);state.update{s->s?.copy(receiver=s.receiver?.copy(position=to))};order{it.seek(to)}}
    fun audio(index:Int)=order{(it as? PageLink)?.audio(index)}
    fun text(index:Int){
        val had=cues.isNotEmpty();cues=emptyList();state.update{it?.copy(subtitle=null,delay=0)}
        if(link is PageLink)order{(it as? PageLink)?.text(index)} else if(had)again()
    }
    fun subtitles(name:String,list:List<SubtitleCue>){cues=list;state.update{it?.copy(subtitle=name,delay=0L)};changed()}
    fun shiftSubtitles(ms:Long){state.update{it?.copy(delay=(it.delay+ms).coerceIn(-60_000L,60_000L))};changed(1_500)}
    fun subtitleSize(value:Double){state.update{it?.copy(size=value)};changed()}
    /** A page takes new subtitles at once; other players only read them when a title starts. */
    @Synchronized private fun changed(wait:Long=0){
        val page=link as? PageLink
        if(page!=null)state.value?.let{s->order{page.subtitles(cues,s.delay,s.size)}}
        else{reload?.cancel();reload=scope.launch{delay(wait);again()}}
    }
    private fun again(){val s=state.value ?: return;if(s.stage==StreamToStage.ACTIVE)load(s.item,if(s.item.live)0 else s.position)}
    fun volume(up:Boolean)=order{it.volumeStep(up);readVolume(it)}
    fun mute(){val on=state.value?.muted!=true;order{it.mute(on);readVolume(it)}}
    private suspend fun readVolume(l:StreamToLink){val v=l.volume();state.update{it?.copy(volume=v?.first,muted=v?.second==true)}}
    /** Full screen in a browser needs a key press on the TV. */
    fun fullscreen()=order{(it as? PageLink)?.fullscreen()}
    fun key(context:Context,name:String){
        val network=home ?: return;val device=state.value?.device ?: return
        scope.launch(orders){
            try{permitted(context.applicationContext,network.network.socketFactory,device).press(name)}
            catch(e:CancellationException){throw e}
            catch(e:Exception){
                synchronized(this@StreamTo){control?.close();control=null}
                trouble.value=if(e is TvRefused)tr("De TV gaf geen toestemming voor de afstandsbediening. Kies op de TV voor toestaan.") else tr("De TV reageert niet op deze knop. Zet op de TV bij de netwerkinstellingen LG Connect Apps aan, als die keuze er is.")
            }
        }
    }
    fun stop()=finish()
    @Synchronized private fun finish(){end();state.value=null}
    /** Lets the screen stop first, so the provider connection is free, and closes what this session opened. */
    @Synchronized private fun end(){
        job?.cancel();job=null;reload?.cancel()
        val l=link;val s=server;val c=control;link=null;server=null;control=null
        val before=ending
        if(l!=null || s!=null || c!=null)ending=scope.launch{
            l?.interrupt();before?.join()
            withTimeoutOrNull(6_000){turn.withLock{try{l?.stop()}catch(_:IOException){}}}
            l?.close();s?.close();c?.close()
        }
    }
}

internal class PageMissing:Exception()
/** The last resort for a webOS TV without a player of its own on the network: a page in its browser. */
internal class PageLink(private val tv:TvControl,private val server:StreamToServer):StreamToLink{
    override val features=StreamToFeature.entries.toSet()
    private var number=0;private var item:StreamToItem?=null;private var at=0L;private var shown=false
    private var cues:List<SubtitleCue> = emptyList();private var delayed=0L;private var size=4.4
    private val hello=CompletableDeferred<Unit>()
    @Volatile private var state:ReceiverState?=null
    @Volatile var app=false
        private set
    init{server.received=::received}
    private fun received(raw:String){
        when(val m=ReceiverWire.decode(raw)){
            is ReceiverMessage.Hello->{
                app=m.app
                // A fresh or reloaded page knows nothing; one that only lost the connection plays on.
                item?.let{if(m.item!=number){server.send(ReceiverWire.load(number,it,state?.position?.takeIf{p->p>0} ?: at));sendSubtitles()}}
                hello.complete(Unit)
            }
            is ReceiverMessage.State->if(m.value.item==number)state=m.value
            null->Unit
        }
    }
    override suspend fun load(item:StreamToItem,at:Long,subtitles:List<SubtitleCue>){
        server.clear()
        val item=item.kept?.let{item.at(server.keep(it)?.url ?: throw KeptTitleGone())} ?: item
        this.item=item;this.at=at;number++;state=null;cues=subtitles;delayed=0
        if(!hello.isCompleted){
            tv.open(server.url)
            try{withTimeout(30_000){hello.await()}}catch(_:TimeoutCancellationException){throw PageMissing()}
        }else{server.send(ReceiverWire.load(number,item,at));sendSubtitles()}
        if(!shown){shown=true;delay(1_500);if(state?.fullscreen!=true)try{fullscreen()}catch(_:IOException){}}
    }
    private fun sendSubtitles(){server.send(ReceiverWire.cues(cues));server.send(ReceiverWire.size(size));server.send(ReceiverWire.delay(delayed))}
    fun subtitles(list:List<SubtitleCue>,delay:Long,size:Double){cues=list;delayed=delay;this.size=size;sendSubtitles()}
    fun audio(index:Int){server.send(ReceiverWire.audio(index))}
    fun text(index:Int){cues=emptyList();server.send(ReceiverWire.text(index))}
    suspend fun fullscreen(){server.send(ReceiverWire.simple("wake"));tv.press("ENTER")}
    override suspend fun play(){server.send(ReceiverWire.simple("play"))}
    override suspend fun pause(){server.send(ReceiverWire.simple("pause"))}
    override suspend fun seek(ms:Long){server.send(ReceiverWire.seek(ms))}
    override suspend fun stop(){server.send(ReceiverWire.simple("stop"));delay(300);tv.closeBrowser()}
    override suspend fun poll()=if(server.online)state ?: receiverState(ReceiverPhase.LOADING) else null
    override suspend fun volume()=tv.volume()
    override suspend fun volumeStep(up:Boolean)=tv.volumeStep(up)
    override suspend fun mute(on:Boolean)=tv.mute(on)
    override fun close(){server.received={}}
}
