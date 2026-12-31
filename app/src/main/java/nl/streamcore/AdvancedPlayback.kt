package nl.streamcore

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.view.ViewTreeObserver
import android.media.AudioManager
import android.os.SystemClock
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.VideoSize
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.datasource.HttpDataSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlin.math.abs
import kotlin.math.roundToInt

internal tailrec fun Context.activity():Activity? = when(this) {
    is Activity -> this
    is ContextWrapper -> if(baseContext===this) null else baseContext.activity()
    else -> null
}
private data class PlayerTrack(val group:Tracks.Group,val index:Int,val number:Int)
private fun tracksFor(tracks:Tracks,type:Int):List<PlayerTrack> {
    var count=0
    return tracks.groups.filter{it.type==type}.flatMap{g->
        (0 until g.length).map{i->PlayerTrack(g,i,++count)}
    }
}
internal fun languageOptions():List<Pair<String,String>> = listOf("" to tr("Automatisch"),"nl" to tr("Nederlands"),"en" to tr("Engels"),"de" to tr("Duits"),"fr" to tr("Frans"),"es" to tr("Spaans"),"it" to tr("Italiaans"),"pt" to tr("Portugees"),"tr" to tr("Turks"),"ar" to tr("Arabisch"))
private val playerAccent=Color(0xFFA6D8B5)

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun Playback(m:Media,allowHttp:Boolean,resume:Long,save:(Long,Long)->Unit,close:()->Unit,nextTitle:String?=null,next:()->Unit={},languageMedia:Media=m,
    failoverEnabled:Boolean=false,handoff:FailoverOffer?=null,findAlternative:suspend (Long,Long)->FailoverOffer?={_,_->null},
    switchAlternative:(FailoverOffer)->Unit={},onReleased:()->Unit={},onCompleted:()->Unit={},originSource:Source?=null,profile:ProfileContext=ProfileContext.LOCAL,streamTo:(()->Unit)?=null,stored:OfflineFile?=null,
    accounts:(suspend ()->List<AccountOption>)?=null,switchAccount:(Media)->Unit={},notice:String="") {
    val context=LocalContext.current
    val activity=context.activity()
    val window=activity?.window
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val prefs=remember(context,profile){profilePrefs(context,"player-preferences",profile)}
    val audio=remember(context){context.getSystemService(Context.AUDIO_SERVICE) as AudioManager}
    val languageEnabled=remember{languagePreferencesEnabled(context,profile)}
    val smartEnabled=remember{smartPlaybackEnabled(context,profile)}
    val initialPreferences=remember{playbackPreferences(context,profile)}
    var original by remember(languageMedia){mutableStateOf<String?>(null)}
    LaunchedEffect(languageMedia){original=originalLanguage(context,languageMedia)}
    var preferredAudio by remember{mutableStateOf(initialPreferences.audio)}
    var preferredText by remember{mutableStateOf(initialPreferences.subtitles)}
    var subtitlesOff by remember{mutableStateOf(languageEnabled && prefs.getBoolean("textOff",false))}
    var autoNext by remember{mutableStateOf(prefs.getBoolean("autoNext",true))}
    var speed by remember{mutableFloatStateOf(1f)}
    var resize by remember{mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT)}
    val landscape=LocalConfiguration.current.orientation==Configuration.ORIENTATION_LANDSCAPE
    var portraitFullscreen by rememberSaveable(landscape){mutableStateOf(false)}
    val full=playerFullscreen(landscape,portraitFullscreen)
    val latestFullscreen by rememberUpdatedState(full)
    var orientation by rememberSaveable{mutableIntStateOf(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)}
    var controls by remember{mutableStateOf(true)}
    var touch by remember{mutableIntStateOf(0)}
    var locked by remember{mutableStateOf(false)}
    var dialog by remember{mutableStateOf("")}
    var message by remember{mutableStateOf(notice)}
    var gestureActive by remember{mutableStateOf(false)}
    var countdown by remember{mutableIntStateOf(-1)}
    var nextCancelled by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf<PlaybackException?>(null)}
    var retryCount by remember{mutableIntStateOf(0)}
    var recoveryCancelled by remember{mutableStateOf(false)}
    var offer by remember{mutableStateOf<FailoverOffer?>(null)}
    var handoffPending by remember{mutableStateOf(handoff!=null)}
    var handoffChoice by remember{mutableStateOf(false)}
    val latestReleased by rememberUpdatedState(onReleased)
    var totalRetries by remember{mutableIntStateOf(0)}
    var foreground by remember{mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))}
    val latestSave by rememberUpdatedState(save)
    val latestCompleted by rememberUpdatedState(onCompleted)
    val latestNext by rememberUpdatedState(next)
    val httpClient=remember(m.source,m.id,allowHttp){playbackHttpClient(allowHttp)}
    val player=remember(m.source,m.id,allowHttp,stored) {
        ExoPlayer.Builder(context).setBandwidthMeter(DefaultBandwidthMeter.Builder(context).build()).setMediaSourceFactory(DefaultMediaSourceFactory(stored?.source() ?: OkHttpDataSource.Factory(httpClient).setUserAgent(PROVIDER_USER_AGENT)).apply{
            if(failoverEnabled && m.kind in setOf(MediaKind.MOVIE,MediaKind.EPISODE))setLoadErrorHandlingPolicy(object:DefaultLoadErrorHandlingPolicy(0){
                override fun getRetryDelayMsFor(loadErrorInfo:LoadErrorHandlingPolicy.LoadErrorInfo):Long=C.TIME_UNSET
            })
        }).build().apply {
            trackSelectionParameters=trackSelectionParameters.buildUpon()
                .setPreferredAudioLanguages(*preferredLanguageOrder(preferredAudio,initialPreferences.audio2,original).toTypedArray())
                .setPreferredTextLanguages(*preferredLanguageOrder(preferredText,initialPreferences.subtitles2,original).toTypedArray())
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT,subtitlesOff).build()
            setMediaItem(MediaItem.Builder().setUri(if(stored!=null)"offline:/title" else m.url).apply{if(m.hls && stored==null)setMimeType(MimeTypes.APPLICATION_M3U8)}.build())
            if(handoff==null && m.kind!=MediaKind.TV && resume>0)seekTo(resume)
            prepare();playWhenReady=handoff==null
        }
    }
    LaunchedEffect(player,original){
        if(languageEnabled && (preferredAudio=="original" || initialPreferences.audio2=="original")){
            player.trackSelectionParameters=player.trackSelectionParameters.buildUpon()
                .setPreferredAudioLanguages(*preferredLanguageOrder(preferredAudio,initialPreferences.audio2,original).toTypedArray()).build()
        }
    }
    // Fetched subtitles are drawn by StreamCore itself, so choosing them never restarts the stream.
    var extra by remember(player){mutableStateOf<ExtraSubtitle?>(null)}
    var finding by remember(player){mutableStateOf(false)}
    var played by remember(player){mutableStateOf(false)}
    /** Something else was chosen here, so nothing appears by itself any more. */
    var declined by remember(player){mutableStateOf(false)}
    var extraRound by remember(player){mutableIntStateOf(0)}
    val extraSize=remember(context,profile){SubtitlePreferences(context,profile)}.size
    val background=rememberCoroutineScope()
    val experience=remember(player){PlaybackSession()}
    var didPlay by remember(player){mutableStateOf(player.isPlaying)}
    var lastValidPosition by remember(player){mutableLongStateOf(resume.coerceAtLeast(0L))}
    var lastValidDuration by remember(player){mutableLongStateOf(0L)}
    var wantsPlay by remember(player){mutableStateOf(player.playWhenReady)}
    fun observeCheckpoint(){
        if(!didPlay || player.playbackState==Player.STATE_IDLE || player.playerError!=null)return
        val p=player.currentPosition
        val d=player.duration
        if(p>=0 && (d<=0 || p<=d)){lastValidPosition=p;if(d>0)lastValidDuration=d}
    }
    fun saveCheckpoint(){
        if(didPlay && m.kind in setOf(MediaKind.MOVIE,MediaKind.EPISODE)){
            observeCheckpoint()
            latestSave(lastValidPosition,lastValidDuration)
        }
    }
    fun causes(e:PlaybackException)=generateSequence<Throwable>(e){it.cause?.takeUnless{cause->cause===it}}.take(12).toList()
    fun httpStatus(e:PlaybackException)=causes(e).filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.responseCode
    fun recoverable(e:PlaybackException):Boolean {
        val causes=causes(e)
        val http=httpStatus(e)
        val security=causes.any{it is javax.net.ssl.SSLException || it is java.security.cert.CertificateException || it is SecurityException || it is StreamPolicyException}
        return recoverableStreamFailure(e.errorCode,http,security)
    }
    var tracks by remember(player){mutableStateOf(player.currentTracks)}
    var position by remember(player){mutableLongStateOf(player.currentPosition)}
    var duration by remember(player){mutableLongStateOf(player.duration)}
    var seekable by remember(player){mutableStateOf(false)}
    var playing by remember(player){mutableStateOf(player.isPlaying)}
    var state by remember(player){mutableIntStateOf(player.playbackState)}
    var videoSize by remember(player){mutableStateOf(VideoSize.UNKNOWN)}
    var scrub by remember{mutableStateOf<Float?>(null)}
    var renderedFps by remember(player){mutableStateOf<Double?>(null)}
    var transferBps by remember(player){mutableStateOf<Double?>(null)}
    var transferAt by remember(player){mutableLongStateOf(0L)}
    var streamNow by remember(player){mutableLongStateOf(0L)}
    var droppedFrames by remember(player){mutableStateOf<Int?>(null)}
    var diagnosticEpoch by remember(player){mutableIntStateOf(0)}
    fun showControls(){controls=true;touch++}
    fun seek(delta:Long) {
        seekTarget(player.currentPosition,delta,player.duration,player.isCurrentMediaItemSeekable)?.let{player.seekTo(it)}
    }
    fun applyPreference(type:Int,value:String,off:Boolean=false) {
        val builder=player.trackSelectionParameters.buildUpon().clearOverridesOfType(type).setTrackTypeDisabled(type,off)
        if(type==C.TRACK_TYPE_AUDIO)builder.setPreferredAudioLanguages(*preferredLanguageOrder(value,initialPreferences.audio2,original).toTypedArray())
        else builder.setPreferredTextLanguages(*preferredLanguageOrder(value,initialPreferences.subtitles2,original).toTypedArray())
        player.trackSelectionParameters=builder.build()
    }
    fun selectTrack(type:Int,choice:PlayerTrack) {
        if(!choice.group.isTrackSupported(choice.index))return
        player.trackSelectionParameters=player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(type,false)
            .setOverrideForType(TrackSelectionOverride(choice.group.mediaTrackGroup,listOf(choice.index))).build()
    }
    /** Null takes them away, also for the next time that this title plays. */
    fun showExtra(value:ExtraSubtitle?){
        val had=extra!=null;extra=value;declined=value==null
        if(value!=null)player.trackSelectionParameters=player.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT,true).build()
        else if(had)background.launch{ExtraSubtitles.keep(context,profile,m,null)}
    }
    val wantsExtra=ExtraSubtitles.offered(m) && !subtitlesOff && !declined
    LaunchedEffect(player,state){if(state==Player.STATE_READY)played=true}
    // Once per title: buffering or seeking does not ask again.
    LaunchedEffect(player,played,wantsExtra,extraRound){
        if(!wantsExtra || !played || extra!=null)return@LaunchedEffect
        val wished=subtitleWish(context,profile)
        val kept=ExtraSubtitles.kept(context,profile,m)
        val texts=tracksFor(player.currentTracks,C.TRACK_TYPE_TEXT).filter{it.group.isTrackSupported(it.index)}
        // Subtitles of the stream itself go first, unless others were chosen by hand for this title.
        if((kept as? KeptSubtitle.Text)?.subtitle?.chosen!=true && texts.any{t->t.group.getTrackFormat(t.index).let{f->f.selectionFlags and C.SELECTION_FLAG_FORCED==0 && wished.any{subtitleLanguage(f.language)==it}}})return@LaunchedEffect
        finding=true
        try{
            val sound=tracksFor(player.currentTracks,C.TRACK_TYPE_AUDIO).firstOrNull{it.group.isTrackSelected(it.index)}?.let{it.group.getTrackFormat(it.index).language}
            val found=ExtraSubtitles.automatic(context,profile,m,sound)
            if(found!=null && extra==null){showExtra(found);message=found.title()}
        }finally{finding=false}
    }
    DisposableEffect(player,lifecycle) {
        val oldBrightness=window?.attributes?.screenBrightness
        val oldOrientation=activity?.requestedOrientation
        val wasKeepOn=window?.attributes?.flags?.and(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)!=0
        val bars=window?.let{WindowCompat.getInsetsController(it,it.decorView)}
        val oldBarsBehavior=bars?.systemBarsBehavior
        val decor=window?.decorView
        val focusListener=ViewTreeObserver.OnWindowFocusChangeListener { focused ->
            if(focused && latestFullscreen) bars?.hide(WindowInsetsCompat.Type.systemBars())
        }
        decor?.viewTreeObserver?.addOnWindowFocusChangeListener(focusListener)
        val listener=object:Player.Listener {
            override fun onPlayerError(e:PlaybackException){saveCheckpoint();error=e;controls=true}
            override fun onPlayWhenReadyChanged(value:Boolean,reason:Int){wantsPlay=value}
            override fun onTracksChanged(value:Tracks){tracks=value}
            override fun onPlaybackStateChanged(value:Int){
                if(value==Player.STATE_BUFFERING)experience.buffer(SystemClock.elapsedRealtime())
                if(value==Player.STATE_ENDED && didPlay && m.kind in setOf(MediaKind.MOVIE,MediaKind.EPISODE)){saveCheckpoint();latestCompleted()}
                state=value
            }
            override fun onIsPlayingChanged(value:Boolean){
                if(value){didPlay=true;observeCheckpoint();experience.started(SystemClock.elapsedRealtime())}
                else saveCheckpoint()
                playing=value
            }
            override fun onVideoSizeChanged(value:VideoSize){videoSize=value}
            override fun onPositionDiscontinuity(oldPosition:Player.PositionInfo,newPosition:Player.PositionInfo,reason:Int){
                if(reason==Player.DISCONTINUITY_REASON_SEEK)experience.seek(SystemClock.elapsedRealtime())
                diagnosticEpoch++;renderedFps=null
            }
        }
        val analytics=object:AnalyticsListener {
            override fun onBandwidthEstimate(eventTime:AnalyticsListener.EventTime,totalLoadTimeMs:Int,totalBytesLoaded:Long,bitrateEstimate:Long){
                transferRate(totalBytesLoaded,totalLoadTimeMs.toLong())?.let {
                    transferBps=it
                    transferAt=SystemClock.elapsedRealtime()
                }
            }
        }
        player.addAnalyticsListener(analytics)
        player.addListener(listener)
        val observer=LifecycleEventObserver{_,event->
            when(event) {
                Lifecycle.Event.ON_START -> foreground=true
                Lifecycle.Event.ON_STOP -> {foreground=false;recoveryCancelled=true;saveCheckpoint();player.pause();nextCancelled=true}
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            saveCheckpoint()
            lifecycle.removeObserver(observer);player.removeListener(listener);player.removeAnalyticsListener(analytics)
            httpClient.dispatcher.cancelAll()
            player.release();stored?.close()
            httpClient.dispatcher.cancelAll();httpClient.connectionPool.evictAll()
            if(!wasKeepOn)window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if(oldBrightness!=null)window?.let{it.attributes=it.attributes.apply{screenBrightness=oldBrightness}}
            if(oldOrientation!=null)activity?.requestedOrientation=oldOrientation
            decor?.viewTreeObserver?.takeIf{it.isAlive}?.removeOnWindowFocusChangeListener(focusListener)
            bars?.show(WindowInsetsCompat.Type.systemBars())
            if(oldBarsBehavior!=null)bars?.systemBarsBehavior=oldBarsBehavior
            latestReleased()
        }
    }
    LaunchedEffect(orientation,activity) {
        if(activity?.requestedOrientation!=orientation)activity?.requestedOrientation=orientation
    }
    LaunchedEffect(full,landscape,window,foreground) {
        if(!foreground)return@LaunchedEffect
        window?.let {
            val bars=WindowCompat.getInsetsController(it,it.decorView)
            bars.systemBarsBehavior=WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if(full)bars.hide(WindowInsetsCompat.Type.systemBars()) else bars.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    LaunchedEffect(player) {
        var ticks=0
        while(true){
            position=player.currentPosition;duration=player.duration;seekable=player.isCurrentMediaItemSeekable
            tracks=player.currentTracks;playing=player.isPlaying;state=player.playbackState
            if(playing)observeCheckpoint()
            if(++ticks%20==0 && playing && m.kind!=MediaKind.TV)saveCheckpoint()
            delay(500)
        }
    }
    // No probing or retries. One local sample, revised only on a stall or error.
    LaunchedEffect(player,playing,state,error,foreground){
        if(!foreground || m.kind!=MediaKind.MOVIE)return@LaunchedEffect
        val failure=error
        if(failure!=null && decoderTaken(failure.errorCode))return@LaunchedEffect
        val result=when{
            failure!=null->if(failure.errorCode in PlaybackException.ERROR_CODE_DECODER_INIT_FAILED..PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED)PlaybackOutcome.DECODER else PlaybackOutcome.FAILED
            playing->{delay(8000);PlaybackOutcome.SMOOTH}
            state==Player.STATE_BUFFERING && player.playWhenReady->{
                delay(2500)
                if(!experience.isStall(SystemClock.elapsedRealtime()))return@LaunchedEffect
                PlaybackOutcome.STALLED
            }
            else->return@LaunchedEffect
        }
        if(!experience.accept(result))return@LaunchedEffect
        val bps=transferBps?.takeIf{transferAt>0 && SystemClock.elapsedRealtime()-transferAt in 0L..15000L}
            ?.toLong()?.coerceIn(0,10_000_000_000L) ?: 0L
        val sample=PlaybackSample(streamTrackKey(m),providerSampleKey(m.source),System.currentTimeMillis(),result,bps)
        try{withContext(Dispatchers.IO){if(smartEnabled)Store(context.applicationContext).recordExperience(experience.start,sample)}}
        catch(e:CancellationException){throw e}
        catch(_:Exception){/* Playback always wins over a local hint. */}
    }
    // Persist only tracks already exposed by normal playback; never open a second stream.
    LaunchedEffect(player,tracks,state){
        if(state!=Player.STATE_READY)return@LaunchedEffect
        val observed=observedTrackSnapshot(tracks)?.withPlaybackFormats(player.videoFormat,player.audioFormat,tracks)
            ?: return@LaunchedEffect
        try{withContext(Dispatchers.IO){Store(context.applicationContext).saveStreamTracks(m,observed)}}
        catch(e:CancellationException){throw e}
        catch(_:Exception){/* Optional local hint must never interrupt playback. */}
    }
    // Sample renderer counters only while the diagnostics panel is open.
    // Measured output FPS is distinct from encoded source FPS.
    LaunchedEffect(player,dialog,playing,diagnosticEpoch) {
        renderedFps=null
        if(dialog!="stream")return@LaunchedEffect
        var lastCounters:androidx.media3.exoplayer.DecoderCounters?=null
        var lastFrames=0
        var lastAt=0L
        while(true){
            val now=SystemClock.elapsedRealtime()
            streamNow=now
            val counters=player.videoDecoderCounters
            counters?.ensureUpdated()
            droppedFrames=counters?.droppedBufferCount
            val count=counters?.renderedOutputBufferCount ?: 0
            renderedFps=if(player.isPlaying && counters!=null && counters===lastCounters)
                frameOutputRate(lastFrames,count,now-lastAt) else null
            lastCounters=if(player.isPlaying)counters else null
            lastFrames=count
            lastAt=now
            delay(2000)
        }
    }
    LaunchedEffect(controls,touch,playing,dialog,locked,scrub) {
        if(controls && playing && dialog.isBlank() && !locked && scrub==null){delay(4000);controls=false}
    }
    LaunchedEffect(message,gestureActive){if(message.isNotBlank()&&!gestureActive){delay(if(message==notice || message.startsWith(tr("Overgeschakeld")))3000L else 1000L);message=""}}
    // Bounded same-stream recovery; a switch consumes the session's one alternative.
    LaunchedEffect(error,foreground,recoveryCancelled) {
        val failure=error ?: return@LaunchedEffect
        if(!foreground || recoveryCancelled || handoff!=null || !recoverable(failure))return@LaunchedEffect
        if(!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))return@LaunchedEffect
        val wait=retryDelayMillis(retryCount)
        if(wait!=null){
            delay(wait)
            if(!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))return@LaunchedEffect
            retryCount++;totalRetries++
            error=null
            player.prepare()
            if(didPlay && lastValidPosition>0 && lastValidDuration>lastValidPosition)player.seekTo(lastValidPosition)
            player.play()
        }else if(failoverEnabled && didPlay && m.kind==MediaKind.MOVIE && !decoderTaken(failure.errorCode)){
            saveCheckpoint()
            val found=findAlternative(lastValidPosition,lastValidDuration) ?: return@LaunchedEffect
            offer=found
            if(found.automatic){
                delay(2500L)
                if(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))switchAlternative(found)
            }
        }
    }
    // A long mid-playback stall is eligible for the same finite recovery budget.
    LaunchedEffect(player,state,wantsPlay,foreground,error,recoveryCancelled){
        if(!failoverEnabled || handoff!=null || m.kind !in setOf(MediaKind.MOVIE,MediaKind.EPISODE) ||
            !foreground || !wantsPlay || !didPlay || recoveryCancelled || error!=null || state!=Player.STATE_BUFFERING)return@LaunchedEffect
        delay(25000L)
        if(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && player.playWhenReady && player.playbackState==Player.STATE_BUFFERING){
            saveCheckpoint()
            player.stop()
            error=PlaybackException(tr("Verbinding blijft bufferen"),null,PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT)
            controls=true
        }
    }
    // Do not play or seek a new physical stream until its actual timeline has been observed.
    LaunchedEffect(player,state,foreground,handoffPending,error){
        val transfer=handoff ?: return@LaunchedEffect
        if(!handoffPending || !foreground || error!=null || state!=Player.STATE_READY)return@LaunchedEffect
        if(!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))return@LaunchedEffect
        val actual=player.duration
        if(transfer.automatic && !recoveryCancelled && compatibleTimeline(transfer.position,transfer.duration,actual,player.isCurrentMediaItemSeekable)){
            player.seekTo(transfer.position)
            handoffPending=false
            player.play()
            message=tr("Overgeschakeld naar ")+transfer.sourceName
        }else handoffChoice=true
    }
    LaunchedEffect(state,autoNext,nextTitle,nextCancelled,foreground) {
        if(state==Player.STATE_ENDED && nextTitle!=null && autoNext && !nextCancelled && foreground) {
            for(i in 5 downTo 1){countdown=i;delay(1000)}
            countdown=-1
            nextCancelled=true
            player.stop()
            latestNext()
        } else countdown=-1
    }
    BackHandler { if(locked){locked=false;showControls()} else if(!landscape && full){portraitFullscreen=false;showControls()} else close() }

    Box(Modifier.fillMaxSize().background(Color.Black).then(if(full)Modifier else Modifier.safeDrawingPadding())){
        AndroidView(factory={PlayerView(it).apply{this.player=player;useController=false;setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)}},
            modifier=Modifier.fillMaxSize(),update={it.player=player;it.resizeMode=resize})
        extra?.let{SubtitleOverlay(it,extraSize,{player.currentPosition},Modifier.fillMaxSize().padding(bottom=if(controls && !locked)132.dp else 0.dp))}
        Box(Modifier.fillMaxSize()
            .pointerInput(player,locked,handoffPending) {
                detectTapGestures(onTap={if(locked){showControls()}else{controls=!controls;touch++}},onDoubleTap={p->
                    if(!locked && !handoffPending && player.isCurrentMediaItemSeekable && player.duration>0){
                        val delta=if(p.x<size.width/2f)-10000L else 10000L;seek(delta)
                        message=if(delta<0)"−10 s" else "+10 s";showControls()
                    }
                })
            }
            .pointerInput(player,locked,handoffPending) {
                if(locked || handoffPending)return@pointerInput
                var zone=GestureZone.SEEK;var startPosition=0L;var initial=0f;var dx=0f;var dy=0f;var target:Long?=null
                detectDragGestures(onDragStart={p->
                    zone=gestureZone(p.x,size.width.toFloat());dx=0f;dy=0f;target=null;startPosition=player.currentPosition
                    initial=when(zone){
                        GestureZone.BRIGHTNESS -> window?.attributes?.screenBrightness?.takeIf{it>=0f} ?: runCatching{android.provider.Settings.System.getInt(context.contentResolver,android.provider.Settings.System.SCREEN_BRIGHTNESS)/255f}.getOrDefault(0.5f)
                        GestureZone.VOLUME -> audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()/audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        GestureZone.SEEK -> 0f
                    }
                    gestureActive=true
                },onDragEnd={target?.let{player.seekTo(it)};gestureActive=false},onDragCancel={gestureActive=false;target=null}){change,drag->
                    change.consume();dx+=drag.x;dy+=drag.y
                    when(zone){
                        GestureZone.BRIGHTNESS -> if(abs(dy)>=abs(dx)){
                            val level=adjustedLevel(initial,dy,size.height.toFloat()).coerceAtLeast(0.01f)
                            window?.let{it.attributes=it.attributes.apply{screenBrightness=level}}
                            message=tr("Helderheid {0}%",(level*100).roundToInt())
                        }
                        GestureZone.VOLUME -> if(abs(dy)>=abs(dx)){
                            val level=adjustedLevel(initial,dy,size.height.toFloat())
                            val max=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val step=(level*max).roundToInt()
                            runCatching{audio.setStreamVolume(AudioManager.STREAM_MUSIC,step,0)}
                            message=tr("Volume {0}%",(step*100f/max).roundToInt())
                        }
                        GestureZone.SEEK -> if(abs(dx)>abs(dy)){
                            target=seekTarget(startPosition,horizontalSeekDelta(dx,size.width.toFloat()),player.duration,player.isCurrentMediaItemSeekable)
                            target?.let{message=playbackClock(it)}
                        }
                    }
                }
            })
        if(handoffPending && !handoffChoice && error==null)Text(tr("Alternatieve stream voorbereiden…"),color=Color.White,modifier=Modifier.align(Alignment.TopCenter).padding(20.dp))
        if(state==Player.STATE_BUFFERING && error==null)CircularProgressIndicator(Modifier.align(Alignment.Center),color=playerAccent)
        if(message.isNotBlank())Surface(color=Color.Black.copy(alpha=.75f),shape=MaterialTheme.shapes.medium,modifier=Modifier.align(Alignment.Center)){
            Text(message,color=Color.White,modifier=Modifier.padding(16.dp))
        }
        if((controls || locked) && !handoffPending) {
            Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().displayCutoutPadding().statusBarsPadding().background(Color.Black.copy(alpha=.65f)),verticalAlignment=Alignment.CenterVertically){
                if(!locked) {
                    IconButton(onClick=close){Icon(Icons.Default.ArrowBack,tr("Terug"),tint=Color.White)}
                    Text(m.displayTitle(),Modifier.weight(1f),color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis)
                    if(accounts!=null)IconButton(onClick={dialog="account";showControls()}){Icon(Icons.Default.SwitchAccount,tr("Kijken via een ander account"),tint=Color.White)}
                    if(streamTo!=null)IconButton(onClick=streamTo){Icon(Icons.Default.Cast,tr("Streamen naar TV"),tint=Color.White)}
                    IconButton(onClick={dialog="settings";showControls()}){Icon(Icons.Default.Settings,tr("Playerinstellingen"),tint=Color.White)}
                }else Spacer(Modifier.weight(1f))
                IconButton(onClick={locked=!locked;showControls()}){Icon(if(locked)Icons.Default.Lock else Icons.Default.LockOpen,if(locked)tr("Ontgrendelen") else tr("Vergrendelen"),tint=Color.White)}
            }
        }
        if(controls&&!locked&&!handoffPending)Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().displayCutoutPadding().navigationBarsPadding().background(Color.Black.copy(alpha=.75f)).padding(8.dp)){
            if(seekable && duration>0){
                Slider(value=scrub ?: (position.toFloat()/duration).coerceIn(0f,1f),onValueChange={scrub=it;showControls()},onValueChangeFinished={scrub?.let{player.seekTo((duration*it).toLong())};scrub=null},colors=SliderDefaults.colors(thumbColor=playerAccent,activeTrackColor=playerAccent))
                Text("${playbackClock(scrub?.let{(duration*it).toLong()} ?: position)} / ${playbackClock(duration)}",color=Color.White)
            }else Text(if(m.kind==MediaKind.TV)tr("● LIVE") else playbackClock(position),color=playerAccent)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
                IconButton(onClick={seek(-10000);showControls()},enabled=seekable&&duration>0){Icon(Icons.Default.Replay10,tr("10 seconden terug"),tint=if(seekable)Color.White else Color.Gray)}
                IconButton(onClick={if(player.isPlaying)player.pause() else {if(state==Player.STATE_ENDED){nextCancelled=true;player.seekTo(0)};player.play()};showControls()}){
                    Icon(if(playing)Icons.Default.Pause else Icons.Default.PlayArrow,if(playing)tr("Pauzeren") else tr("Afspelen"),tint=Color.White,modifier=Modifier.size(34.dp))
                }
                IconButton(onClick={seek(10000);showControls()},enabled=seekable&&duration>0){Icon(Icons.Default.Forward10,tr("10 seconden vooruit"),tint=if(seekable)Color.White else Color.Gray)}
                if(nextTitle!=null)IconButton(onClick={nextCancelled=true;player.stop();latestNext()}){Icon(Icons.Default.SkipNext,tr("Volgende aflevering"),tint=Color.White)}
                if(!landscape)IconButton(onClick={portraitFullscreen=!portraitFullscreen;showControls()}){Icon(if(full)Icons.Default.FullscreenExit else Icons.Default.Fullscreen,if(full)tr("Volledig scherm verlaten") else tr("Volledig scherm"),tint=Color.White)}
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(2.dp)){
                listOf(tr("Audio") to "audio",tr("Ondertitels") to "text",tr("Beeld / player") to "settings",tr("Stream") to "stream").forEach{(label,target)->
                    TextButton(onClick={dialog=target;showControls()},modifier=Modifier.weight(1f),contentPadding=PaddingValues(horizontal=2.dp,vertical=8.dp)){
                        Text(label,color=playerAccent,style=MaterialTheme.typography.labelMedium,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
        }
        if(error!=null)Card(Modifier.align(Alignment.Center).padding(20.dp)){
            Column(Modifier.padding(16.dp)){
                Text(tr("Afspelen onderbroken"),style=MaterialTheme.typography.titleMedium)
                error?.let{failure->
                    val status=httpStatus(failure)
                    Text(playbackFailureCode(failure.errorCode,status),style=MaterialTheme.typography.bodySmall)
                    playbackFailureHint(status,causes(failure).any{it is StreamPolicyException})?.let{Text(it,style=MaterialTheme.typography.bodySmall)}
                }
                if(error?.let(::recoverable)==true && retryDelayMillis(retryCount)!=null && foreground && !recoveryCancelled && handoff==null)Text(tr("Automatisch herstel {0}/3",retryCount+1))
                offer?.let{candidate->
                    Text(tr("Bevestigde versie · ")+candidate.sourceName)
                    Text(if(candidate.automatic && !recoveryCancelled)tr("Schakelt over rond {0}…",playbackClock(candidate.position)) else tr("Controleer de tijdlijn vóór hervatten."),style=MaterialTheme.typography.bodySmall)
                    TextButton(onClick={if(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))switchAlternative(candidate)}){Text(tr("Alternatieve stream proberen"))}
                }
                if(accounts!=null)TextButton(onClick={recoveryCancelled=true;dialog="account"}){Text(tr("Kijken via een ander account"))}
                if(!recoveryCancelled && error?.let(::recoverable)==true && handoff==null)
                    TextButton(onClick={recoveryCancelled=true}){Text(tr("Automatisch herstel annuleren"))}
                Row{TextButton(onClick={recoveryCancelled=true;offer=null;error=null;player.prepare();if(!handoffPending)player.play()}){Text(tr("Opnieuw proberen"))};TextButton(onClick=close){Text(tr("Sluiten"))}}
            }
        }
        if(countdown>0)Card(Modifier.align(Alignment.Center).padding(16.dp)){
            Column(Modifier.padding(16.dp)){
                Text(tr("Volgende aflevering over {0} s",countdown))
                Text(nextTitle.orEmpty())
                Row{TextButton(onClick={nextCancelled=true;countdown=-1}){Text(tr("Annuleren"))};TextButton(onClick={nextCancelled=true;player.stop();latestNext()}){Text(tr("Nu afspelen"))}}
            }
        }
    }
    if(handoffChoice && handoffPending && handoff!=null)AlertDialog(
        onDismissRequest=close,title={Text(tr("Andere versie · speelduur controleren"))},
        text={Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text(tr("Vorige positie: ")+playbackClock(handoff.position))
            Text(tr("Vorige speelduur: ")+(if(handoff.duration>0)playbackClock(handoff.duration) else tr("Onbekend")))
            Text(tr("Nieuwe speelduur: ")+(if(duration>0)playbackClock(duration) else tr("Onbekend")))
            Text(tr("Een andere montage kan een andere tijdlijn hebben. Kies zelf hoe je verder kijkt."))
        }},confirmButton={TextButton(enabled=seekable && duration>handoff.position && handoff.position>=0,onClick={
            player.seekTo(handoff.position);handoffChoice=false;handoffPending=false;player.play();message=tr("Overgeschakeld naar ")+handoff.sourceName
        }){Text(tr("Hervatten op dit tijdstip"))}},
        dismissButton={Row{TextButton(onClick={player.seekTo(0);handoffChoice=false;handoffPending=false;player.play();message=tr("Overgeschakeld naar ")+handoff.sourceName}){Text(tr("Vanaf begin"))};TextButton(onClick=close){Text(tr("Sluiten"))}}})
    if(dialog=="audio"||dialog=="text"){
        val type=if(dialog=="audio")C.TRACK_TYPE_AUDIO else C.TRACK_TYPE_TEXT
        val options=tracksFor(tracks,type)
        AlertDialog(onDismissRequest={dialog="";showControls()},title={Text(if(type==C.TRACK_TYPE_AUDIO)tr("Audiotracks") else tr("Ondertitels"))},text={
            Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState())){
                val extras=type==C.TRACK_TYPE_TEXT && ExtraSubtitles.offered(m)
                extra?.takeIf{extras}?.let{e->
                    Row(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically){RadioButton(true,null);Text(e.title(),Modifier.weight(1f))}
                    SubtitleTiming(e.delay){by->
                        val moved=e.copy(delay=(e.delay+by).coerceIn(-SubtitleShelf.MAX_DELAY,SubtitleShelf.MAX_DELAY));extra=moved
                        background.launch{ExtraSubtitles.keep(context,profile,m,moved)}
                    }
                }
                if(extras)TextButton(onClick={dialog="extra"}){Icon(Icons.Default.Search,null);Spacer(Modifier.width(8.dp));Text(if(finding)tr("Extra ondertitels zoeken…") else tr("Extra ondertitels zoeken"))}
                TextButton(onClick={
                    // What was fetched by itself is the automatic choice; only a choice by hand is given back.
                    if(!extras || extra?.chosen!=false)applyPreference(type,if(type==C.TRACK_TYPE_AUDIO)preferredAudio else preferredText)
                    if(extras && extra?.chosen!=false){extra=null;declined=false;background.launch{ExtraSubtitles.forget(context,profile,m);extraRound++}}
                    dialog=""
                }){Text(tr("Automatisch / voorkeur"))}
                if(type==C.TRACK_TYPE_TEXT)TextButton(onClick={showExtra(null);applyPreference(type,preferredText,true);dialog=""}){Text(tr("Uitgeschakeld"))}
                if(options.isEmpty())Text(tr("Geen tracks door de stream gemeld."))
                options.forEach{t->
                    val f=t.group.getTrackFormat(t.index)
                    val enabled=t.group.isTrackSupported(t.index)
                    Row(Modifier.fillMaxWidth().clickable(enabled=enabled){if(type==C.TRACK_TYPE_TEXT)showExtra(null);selectTrack(type,t);dialog=""}.padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically){
                        RadioButton(selected=t.group.isTrackSelected(t.index),onClick=null,enabled=enabled)
                        Text((if(type==C.TRACK_TYPE_TEXT)languageFlag(f.language)?.let{"$it "}.orEmpty() else "")+trackTitle(f.language,t.number,f.label,f.selectionFlags and C.SELECTION_FLAG_FORCED!=0,f.roleFlags and (C.ROLE_FLAG_CAPTION or C.ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND)!=0,f.channelCount)+(if(type==C.TRACK_TYPE_AUDIO && sameTrackLanguage(f.language,original))tr(" (Origineel)") else "")+(if(enabled)"" else tr(" · Niet ondersteund")),Modifier.weight(1f))
                    }
                }
            }
        },confirmButton={TextButton(onClick={dialog="";showControls()}){Text(tr("Sluiten"))}})
    }
    if(dialog=="extra")SubtitleFinder(m,profile,extra,{found->showExtra(found);if(found==null)applyPreference(C.TRACK_TYPE_TEXT,preferredText);dialog="";showControls()}){dialog="";showControls()}
    if(dialog=="account" && accounts!=null)AccountDialog(accounts,{target->dialog="";switchAccount(target)}){dialog="";showControls()}
    if(dialog=="settings")AlertDialog(onDismissRequest={dialog="";showControls()},title={Text(tr("Playerinstellingen"))},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(tr("Beeldverhouding"),style=MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState())){
                listOf(tr("Fit") to AspectRatioFrameLayout.RESIZE_MODE_FIT,tr("Vullen") to AspectRatioFrameLayout.RESIZE_MODE_FILL,tr("Zoom") to AspectRatioFrameLayout.RESIZE_MODE_ZOOM).forEach{(label,value)->FilterChip(resize==value,{resize=value},{Text(label)},Modifier.padding(end=4.dp))}
            }
            Text(tr("Schermoriëntatie"),style=MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState())){
                listOf(tr("Auto") to ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,tr("Portrait") to ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,tr("Landscape") to ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE).forEach{(label,value)->FilterChip(orientation==value,{orientation=value},{Text(label)},Modifier.padding(end=4.dp))}
            }
            if(m.kind!=MediaKind.TV){
                Text(tr("Afspeelsnelheid: {0}×",speed))
                Row(Modifier.horizontalScroll(rememberScrollState())){
                    listOf(.5f,.75f,1f,1.25f,1.5f,2f).forEach{v->FilterChip(speed==v,{speed=v;player.setPlaybackSpeed(v)},{Text("$v×")},Modifier.padding(end=4.dp))}
                }
            }
            if(languageEnabled){
            Text(tr("Standaard audiotaal"),style=MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState())){
                (languageOptions()+listOf("original" to tr("Origineel"))).forEach{(code,label)->FilterChip(preferredAudio==code,{preferredAudio=code;prefs.edit().putString("audio",code).apply();applyPreference(C.TRACK_TYPE_AUDIO,code)},{Text(label)},Modifier.padding(end=4.dp))}
            }
            Text(tr("Standaard ondertiteltaal"),style=MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState())){
                languageOptions().forEach{(code,label)->FilterChip(!subtitlesOff&&preferredText==code,{preferredText=code;subtitlesOff=false;prefs.edit().putString("text",code).putBoolean("textOff",false).apply();if(extra==null)applyPreference(C.TRACK_TYPE_TEXT,code)},{Text(flagged(code,label))},Modifier.padding(end=4.dp))}
                FilterChip(subtitlesOff,{subtitlesOff=true;extra=null;prefs.edit().putBoolean("textOff",true).apply();applyPreference(C.TRACK_TYPE_TEXT,preferredText,true)},{Text(tr("Uit"))})
            }
            }
            Row(verticalAlignment=Alignment.CenterVertically){Text(tr("Volgende aflevering automatisch"),Modifier.weight(1f));Switch(autoNext,{autoNext=it;prefs.edit().putBoolean("autoNext",it).apply()})}
        }
    },confirmButton={TextButton(onClick={dialog="";showControls()}){Text(tr("Sluiten"))}})
    if(dialog=="stream")AlertDialog(onDismissRequest={dialog="";showControls()},title={Text(tr("Streaminformatie"))},properties=androidx.compose.ui.window.DialogProperties(securePolicy=protectedCapturePolicy()),text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            val video=player.videoFormat
            val af=player.audioFormat
            val resolution=if(videoSize.width>0 && videoSize.height>0) "${videoSize.width} × ${videoSize.height}" else tr("Onbekend")
            val origin=remember(m,originSource){streamOrigin(m,originSource)}
            Text(tr("Herkomst"),style=MaterialTheme.typography.labelLarge)
            Text(tr("Bron: ")+origin.source)
            Text(tr("Streamnaam: ")+m.title)
            Text(tr("Groep: ")+m.group.ifBlank{tr("Onbekend")})
            Text(tr("Type: ")+m.kind.name)
            origin.providerId?.let{Text(tr("Provider-ID: ")+it)}
            Text(tr("Lokale referentie: ")+origin.localRef)
            PrivateStreamUrl(m)
            HorizontalDivider()
            Text(tr("Beeld"),style=MaterialTheme.typography.labelLarge)
            Text(tr("Resolutie: {0}",resolution))
            Text(tr("Codec: {0}",video?.sampleMimeType ?: tr("Onbekend")))
            Text(tr("Bron-FPS: {0}",video?.frameRate?.takeIf{it>0 && it.isFinite()}?.let{formatFps(it.toDouble())} ?: tr("Niet gemeld")))
            Text(tr("Weergegeven FPS: {0}",renderedFps?.let{formatFps(it)} ?: if(playing) tr("Meten…") else tr("Niet actief")))
            Text(tr("Gemelde videobitrate: {0}",formatBitrate(video?.averageBitrate?.toDouble())))
            Text(tr("Gemelde piekbitrate: {0}",formatBitrate(video?.peakBitrate?.toDouble())))
            HorizontalDivider()
            Text(tr("Audio"),style=MaterialTheme.typography.labelLarge)
            Text(tr("Codec: {0}",af?.sampleMimeType ?: tr("Onbekend")))
            Text(tr("Kanalen: {0}",af?.channelCount?.takeIf{it>0} ?: tr("Onbekend")))
            Text(tr("Samplefrequentie: {0}",af?.sampleRate?.takeIf{it>0}?.let{"$it Hz"} ?: tr("Niet gemeld")))
            Text(tr("Gemelde audiobitrate: {0}",formatBitrate(af?.averageBitrate?.toDouble())))
            HorizontalDivider()
            Text(tr("Verbinding en weergave"),style=MaterialTheme.typography.labelLarge)
            val recent=transferBps?.takeIf{transferAt>0L && streamNow-transferAt in 0L..15000L}
            Text(tr("Laatste downloadsnelheid: {0}",recent?.let{formatBitrate(it)} ?: tr("Geen recente meting")))
            Text(tr("Buffer: {0} s",player.totalBufferedDuration.coerceAtLeast(0L)/1000L))
            Text(tr("Gemiste videobuffers (huidige decoder): {0}",droppedFrames ?: tr("Onbekend")))
            Text(tr("Herstelpogingen: {0}",totalRetries))
            Text(tr("Weergegeven FPS hangt af van de afspeelsnelheid. Downloadsnelheid is geen mediabitrate. Niet gemelde waarden blijven onbekend."),style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={TextButton(onClick={dialog="";showControls()}){Text(tr("Sluiten"))}})
}
