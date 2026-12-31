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
import kotlinx.coroutines.withContext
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
    val route:StreamToRoute?=null,val features:Set<StreamToFeature> =emptySet(),val otherRoute:Boolean=false,val matroska:Boolean=false,
    /** What a stored MKV holds; [text] and [sound] are the chosen numbers, [reading] is how far the subtitles are. */
    val texts:List<MkvTrack> =emptyList(),val pictureTexts:Boolean=false,val sounds:List<MkvTrack> =emptyList(),val text:Long=0,val sound:Long=0,val reading:Float?=null,
    /** Extra subtitles are looked for; [extra]: those are the ones on screen. */
    val finding:Boolean=false,val extra:Boolean=false,
    /** Nothing has moved for a while: this device may sleep. See [tvCalm]. */
    val resting:Boolean=false){
    /** What is known about this title; before the first report that is where it starts. */
    val position get()=receiver?.takeIf{it.phase!=ReceiverPhase.LOADING || it.position>0}?.position ?: item.at
    val duration get()=receiver?.duration ?: 0L
    val playing get()=receiver?.phase in setOf(ReceiverPhase.PLAYING,ReceiverPhase.BUFFERING,ReceiverPhase.LOADING)
    /** The film itself passes through this device; otherwise the screen gets it from the provider and this is only the remote. */
    val serving get()=item.kept!=null || stage!=StreamToStage.ACTIVE || route !in setOf(StreamToRoute.DLNA,StreamToRoute.FCAST)
}

/** How long a session without movement keeps this device awake, and when it is over. */
internal enum class TvCalm{BUSY,RESTING,OVER}
/** [still]: how long the screen has not played, or has not answered. A paused film may wait for the evening to go on. */
internal fun tvCalm(phase:ReceiverPhase?,online:Boolean,still:Long):TvCalm{
    val done=online && phase in setOf(ReceiverPhase.ENDED,ReceiverPhase.IDLE,ReceiverPhase.ERROR)
    val paused=online && phase==ReceiverPhase.PAUSED
    return when{
        still>=(if(paused)3*3_600_000L else 1_800_000L)->TvCalm.OVER
        still>=(if(done)120_000L else 600_000L)->TvCalm.RESTING
        else->TvCalm.BUSY
    }
}
/** How often the screen is asked. Looking at the remote needs every second; a dark phone only keeps the place, and is quick again near the end. */
internal fun tvPause(watched:Boolean,resting:Boolean,left:Long?):Long=when{
    watched->1_000L
    resting->15_000L
    left!=null && left<15_000L->1_000L
    else->5_000L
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
    /** The screen takes the one connection of an account. A title of this device needs none. */
    val usesProvider get()=state.value?.let{it.item.kept==null}==true
    /** Something changed here, so the next question to the screen does not wait. */
    private val nudge=kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    fun look(){nudge.trySend(Unit)}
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
    /** Reading the subtitles of a stored title; a new choice ends the former one. */
    private var textJob:Job?=null
    /** Chosen on the remote: null follows the player settings, empty means none. It holds for the next episode too. */
    @Volatile private var wish:String?=null
    @Volatile private var withoutText=false

    fun dismissProblem(){trouble.value=null}

    /** With [only], just that way is tried; otherwise the next one follows when a screen does not take the title. */
    @Synchronized fun start(context:Context,device:StreamToDevice,item:StreamToItem,only:StreamToRoute?=null,subtitle:Pair<String,List<SubtitleCue>>?=null){
        val app=context.applicationContext
        val before=state.value?.takeIf{only!=null && it.item.media.id==item.media.id}
        end();trouble.value=null;cues=subtitle?.second.orEmpty();if(before==null)wish=null
        state.value=StreamToSession(device,item,StreamToStage.CONNECTING,subtitle=subtitle?.first,extra=subtitle!=null && before?.extra==true,text=before?.text ?: 0,sound=before?.sound ?: 0)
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
                    is NotRepackable->refusedText(item.kept?.let{keptContent(app,it)},0,false)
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
        val page=app.assets.open("streamto/receiver.html").use{it.readBytes()}
        val files=StreamToServer(network.address,page);adopt(files);files.start()
        val matroska=isMatroska(item)
        // Many screens tell what they take. That decides for this session; only what really played is remembered.
        val takes=device.mkv ?: if(matroska)description?.let{d->DlnaLink(sockets,d,files,true).use{takesMatroska(it.accepted())}} else null
        val routes=device.copy(mkv=takes).routes(item.kept!=null,matroska)
        if(routes.isEmpty())throw NoReceiver()
        val language=playbackPreferences(app,item.profile).audio.takeIf{it!="original" && it!="off"}.orEmpty()
        state.update{it?.copy(device=device,otherRoute=routes.size>1,matroska=matroska)}
        if(item.kept!=null && matroska)describe(item)
        if(cues.isEmpty() && routes.first()!=StreamToRoute.FCAST)firstText(app,item)
        var last:Exception=NotPlayable()
        val order=only?.let(::listOf)?.filter{it in routes}?.ifEmpty{null} ?: routes
        for(route in order){
            state.update{it?.copy(route=route,stage=StreamToStage.CONNECTING,receiver=null,online=false,volume=null)}
            var opened:StreamToLink?=null
            try{
                val next=when(route){
                    StreamToRoute.DLNA,StreamToRoute.DLNA_RELAY,StreamToRoute.DLNA_TS->DlnaLink(sockets,description ?: throw TvUnreachable(),files,route!=StreamToRoute.DLNA,route==StreamToRoute.DLNA_TS || takes==false,language)
                    StreamToRoute.FCAST->FcastLink.open(sockets,device.host,device.fcast,files)
                    StreamToRoute.PAGE->PageLink(permitted(app,sockets,device),files,takes,language)
                }
                opened=next;adopt(next);(next as? DlnaLink)?.sound=state.value?.sound ?: 0
                state.update{it?.copy(stage=StreamToStage.OPENING,features=next.features)}
                turn.withLock{next.load(item,item.at,cues)}
                if(!plays(next,item.live || route==order.last()))throw NotPlayable()
                // What worked for a title of this device says nothing about a stream.
                (state.value?.device ?: device).let{d->devices.remember(d.copy(lastUsed=System.currentTimeMillis(),worked=if(item.kept==null && route!=StreamToRoute.DLNA_TS)route else d.worked,
                    mkv=d.mkv ?: when{!matroska->null;route==StreamToRoute.DLNA_TS->false;route==StreamToRoute.DLNA || route==StreamToRoute.DLNA_RELAY->true;else->null},streamCore=route==StreamToRoute.PAGE && next is PageLink && next.app))}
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
        var missed=0;var round=0;var moved=android.os.SystemClock.elapsedRealtime();var taken=0L
        while(true){
            val now=try{turn.withLock{l.poll()}}catch(e:CancellationException){throw e}catch(_:Exception){null}
            if(now!=null){missed=0;show(now)}else if(++missed>=3)state.update{it?.copy(online=false)}
            if(now!=null && round++%5==0)volume(l)
            val s=state.value;val clock=android.os.SystemClock.elapsedRealtime();val sent=server?.fetched ?: 0L
            // A screen that no longer answers but still fetches the film is playing it.
            if(s!=null && (s.online && s.playing || sent!=taken))moved=clock
            taken=sent
            val calm=tvCalm(s?.receiver?.phase,s?.online==true,clock-moved)
            if(calm==TvCalm.OVER){currentCoroutineContext().ensureActive();finish();throw CancellationException()}
            if(s?.resting!=(calm==TvCalm.RESTING))state.update{it?.copy(resting=calm==TvCalm.RESTING)}
            val pause=if(now==null && missed<3)1_000L else tvPause(IdentityBackground.foreground,calm==TvCalm.RESTING,
                s?.takeIf{it.playing && it.duration>0}?.let{it.duration-it.position})
            withTimeoutOrNull(pause){nudge.receive()}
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
    fun play(context:Context,item:StreamToItem){
        if(!active)return
        cues=emptyList()
        state.update{it?.copy(item=item,receiver=null,resting=false,subtitle=null,extra=false,finding=false,delay=0L,texts=emptyList(),pictureTexts=false,sounds=emptyList(),text=0,sound=0,reading=null)}
        val app=context.applicationContext
        synchronized(this){
            textJob?.cancel()
            textJob=scope.launch{
                val matroska=try{isMatroska(item)}catch(_:IOException){false}
                state.update{it?.copy(matroska=matroska)}
                if(item.kept!=null && matroska)describe(item)
                if(state.value?.route!=StreamToRoute.FCAST)firstText(app,item)
                currentCoroutineContext().ensureActive()
                order{(it as? DlnaLink)?.sound=0};load(item,item.at)
            }
        }
    }
    /** Subtitles to start with: chosen for this title, else from the title itself, else from a source of the add-on. */
    private suspend fun firstText(app:Context,item:StreamToItem){
        val kept=if(wish=="")null else ExtraSubtitles.kept(app,item.profile,item.media)
        if(kept is KeptSubtitle.Text && kept.subtitle.chosen){show(item,kept.subtitle);return}
        val own=if(state.value?.texts.isNullOrEmpty())null else wishedText(app,item)
        if(own!=null && ownText(item,own))return
        if(wish=="" || item.live || state.value?.texts.orEmpty().any{t->wish==null && subtitleWish(app,item.profile).any{it==subtitleLanguage(t.language)}})return
        withoutText=false;state.update{it?.copy(finding=true)}
        try{
            val sound=state.value?.sounds?.let{l->l.firstOrNull{it.default} ?: l.firstOrNull()}?.language ?: Store(app).readStreamTracks(listOf(item.media)).values.firstOrNull()?.audio?.singleOrNull()
            // The film does not wait long for them; the remote can still add them later.
            withTimeoutOrNull(FIND_MILLIS){kotlinx.coroutines.coroutineScope{
                val search=launch{ExtraSubtitles.automatic(app,item.profile,item.media,sound)?.let{if(wish!="" && cues.isEmpty())show(item,it)}}
                while(search.isActive){if(withoutText)search.cancel();delay(150)}
            }}
        }finally{state.update{it?.copy(finding=false)}}
    }
    private const val FIND_MILLIS=20_000L
    private fun show(item:StreamToItem,s:ExtraSubtitle){
        if(state.value?.item!==item)return
        cues=SubtitleFile.shifted(s.cues,s.delay);state.update{it?.copy(subtitle=s.title(),text=0,delay=0,extra=true)}
    }
    /** Extra subtitles picked on the remote; the next episode looks for the same language. */
    fun extra(s:ExtraSubtitle){
        if(wish=="")wish=null
        subtitles(s.title(),SubtitleFile.shifted(s.cues,s.delay));state.update{it?.copy(extra=true)}
    }
    /** Finds the subtitles and sounds of a stored MKV. A film without them still plays. */
    private suspend fun describe(item:StreamToItem){
        val film=try{item.kept?.open?.invoke()?.use(MkvFile::open)}catch(_:IOException){null} ?: return
        state.update{it?.copy(texts=film.texts,pictureTexts=film.pictureTexts,sounds=film.sounds.filter(MkvToTs::fits))}
    }
    private fun wishedText(app:Context,item:StreamToItem):MkvTrack?{
        val s=state.value ?: return null;val player=playbackPreferences(app,item.profile)
        val languages=when(val w=wish){
            ""->return null
            null->{
                if(profilePrefs(app,"player-preferences",item.profile).getBoolean("textOff",false))return null
                listOf(player.subtitles,player.subtitles2).filter{it.isNotEmpty() && it!="original" && it!="off"}.ifEmpty{listOf(AppLanguage.code)}
            }
            else->listOf(w)
        }
        // The TV starts with the wished sound when there is one, and otherwise with the first or the marked one.
        val sound=s.sounds.firstOrNull{it.number==s.sound} ?: s.sounds.firstOrNull{player.audio.isNotEmpty() && baseLanguage(it.language)==baseLanguage(player.audio)} ?: s.sounds.firstOrNull{it.default} ?: s.sounds.firstOrNull()
        return wishedText(s.texts,languages,if(wish==null)sound?.language.orEmpty() else "")
    }
    private class Skipped:IOException()
    /** Reads one subtitle track out of the title. False: there is nothing to show, or it was skipped. */
    private suspend fun ownText(item:StreamToItem,track:MkvTrack):Boolean{
        withoutText=false;state.update{it?.copy(reading=0f)}
        val job=currentCoroutineContext()[Job]
        val list=try{
            item.kept?.open?.invoke()?.use{f->MkvFile.open(f).subtitles(track){p->job?.ensureActive();if(withoutText)throw Skipped();state.update{it?.copy(reading=p)}}}
        }catch(_:IOException){null}finally{state.update{it?.copy(reading=null)}}
        currentCoroutineContext().ensureActive()
        if(list.isNullOrEmpty() || state.value?.item!==item)return false
        cues=list;state.update{it?.copy(subtitle=track.title(),text=track.number,extra=false,delay=0)};return true
    }
    /** The film may start before its subtitles are read. */
    fun skipText(){withoutText=true}
    /** Shows a subtitle track of the title itself; the film plays on until it is read. */
    @Synchronized fun ownText(number:Long){
        val s=state.value ?: return;val track=s.texts.firstOrNull{it.number==number} ?: return
        wish=track.language;textJob?.cancel()
        textJob=scope.launch{if(ownText(s.item,track))changed()}
    }
    /** Another sound of the title: it goes out alone, so the TV has no other to start with. */
    fun sound(context:Context,number:Long){
        val s=state.value?.takeIf{it.sound!=number} ?: return;state.update{it?.copy(sound=number)}
        if(s.route==StreamToRoute.DLNA_TS)order{(it as? DlnaLink)?.sound=number;again()}
        else start(context,s.device,s.item.from(s.position),StreamToRoute.DLNA_TS,s.subtitle?.let{it to cues})
    }
    private fun load(item:StreamToItem,at:Long)=order{l->
        // Until the screen reports again, nothing old is shown as if it belonged to this title.
        show(receiverState(ReceiverPhase.LOADING,at,state.value?.duration ?: 0))
        try{l.load(item,at,SubtitleFile.shifted(cues,if(StreamToFeature.INSTANT_SUBTITLES in l.features)0 else state.value?.delay ?: 0))}
        catch(e:IOException){if(e !is NotPlayable && e !is KeptTitleGone && e !is NotRepackable)throw e;show(receiverState(ReceiverPhase.ERROR,at))}
    }
    private fun order(block:suspend (StreamToLink)->Unit){
        val l=link ?: return
        scope.launch(orders){turn.withLock{if(link===l)try{block(l)}catch(e:CancellationException){throw e}catch(_:Exception){/* The next report shows what really happened. */}};look()}
    }
    fun toggle(){
        val s=state.value ?: return
        when{s.receiver?.phase in setOf(ReceiverPhase.IDLE,ReceiverPhase.ENDED,ReceiverPhase.ERROR)->retry();s.playing->order{it.pause()};else->order{it.play()}}
    }
    fun retry(){val s=state.value ?: return;load(s.item,if(s.item.live || s.receiver?.phase==ReceiverPhase.ENDED)0 else s.position)}
    /** The same title, asked in the next way that this screen knows. */
    fun otherRoute(context:Context){
        val s=state.value ?: return;val routes=s.device.copy(worked=null,mkv=null).routes(s.item.kept!=null,s.matroska);if(routes.size<2)return
        start(context,s.device,s.item.from(if(s.item.live)0 else s.position),routes[(routes.indexOf(s.route)+1)%routes.size],s.subtitle?.let{it to cues})
    }
    fun seek(ms:Long){val to=ms.coerceAtLeast(0L);state.update{s->s?.copy(receiver=s.receiver?.copy(position=to))};order{it.seek(to)}}
    fun audio(index:Int)=order{(it as? PageLink)?.audio(index)}
    fun text(index:Int){
        if(index<0)wish="";synchronized(this){textJob?.cancel()}
        val had=cues.isNotEmpty();cues=emptyList();state.update{it?.copy(subtitle=null,text=0,extra=false,delay=0)}
        if(link is PageLink)order{(it as? PageLink)?.text(index)} else if(had)again()
    }
    fun subtitles(name:String,list:List<SubtitleCue>){synchronized(this){textJob?.cancel()};cues=list;state.update{it?.copy(subtitle=name,text=0,extra=false,delay=0L)};changed()}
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
        job?.cancel();job=null;reload?.cancel();textJob?.cancel();withoutText=false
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
/**
 * What the page gets. The browser of a TV uses the same player inside, so an MKV can go out as MPEG-TS here too.
 * A stored title offers both when nothing is known; a stream never does, because that takes two connections.
 */
internal suspend fun pageItem(server:StreamToServer,item:StreamToItem,mkv:Boolean?,language:String):StreamToItem{
    val change=mkv!=true && (item.kept!=null || mkv==false) && isMatroska(item)
    val changed=if(!change)null else withContext(Dispatchers.IO){
        try{server.repack(item.kept?.let{it.open() ?: throw KeptTitleGone()} ?: ProviderFile(item.direct,item.allowHttp),language,null)?.url}catch(_:NotRepackable){null}
    }
    if(item.kept==null)return changed?.let{item.at(listOf(it))} ?: item
    val same=if(changed!=null && mkv==false)null else server.keep(item.kept)?.url ?: throw KeptTitleGone()
    return item.at(listOfNotNull(same,changed))
}
/** The last resort for a webOS TV without a player of its own on the network: a page in its browser. */
internal class PageLink(private val tv:TvControl,private val server:StreamToServer,private val mkv:Boolean?=null,private val language:String=""):StreamToLink{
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
        val item=pageItem(server,item,mkv,language)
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
