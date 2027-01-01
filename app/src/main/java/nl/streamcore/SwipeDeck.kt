package nl.streamcore

import android.content.Context
import android.view.TextureView
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.*
import kotlin.math.abs
import kotlin.math.sign

/** Direction of a released card: far enough, or fast enough in the same direction. Zero returns it. */
internal fun swipeDecision(offset:Float,velocity:Float,width:Float):Int{
    if(width<=0f)return 0
    val far=abs(offset)>width*.28f;val fast=abs(velocity)>width*1.6f && abs(offset)>width*.04f
    return if(fast)(if(sign(velocity)==sign(offset))sign(offset).toInt() else 0) else if(far)sign(offset).toInt() else 0
}
/** Read while drawing only, so following a finger never recomposes a card. */
@Stable internal class CardMotion{
    var x by mutableFloatStateOf(0f)
    /** How far a waiting card has come forward: 0 behind the top card, 1 on top. */
    var rise by mutableFloatStateOf(1f)
    var gone=false
    var settle:Job?=null
}

/**
 * The visible top of the pile. A card that was decided flies out on its own while the next one can
 * already be moved; the next card is complete before it is needed.
 */
@Composable internal fun SwipeDeck(c:DiscoveryContext,window:List<SwipeCandidate>,views:Map<String,CandidateView>,trailers:SwipeTrailers,modifier:Modifier,vote:(SwipeCandidate,Int)->Unit){
    val top=window.first()
    val motions=remember{mutableMapOf<String,CardMotion>()}
    val leaving=remember{mutableStateListOf<SwipeCandidate>()}
    val coroutine=rememberCoroutineScope()
    val latest by rememberUpdatedState(vote)
    fun motion(card:SwipeCandidate)=motions.getOrPut(card.subject){CardMotion()}
    // An undone card returns to the pile without a remaining animation.
    if(leaving.any{it.subject==top.subject})SideEffect{leaving.removeAll{it.subject==top.subject};motions[top.subject]=CardMotion()}
    BoxWithConstraints(modifier.fillMaxWidth()){
        val width=constraints.maxWidth.toFloat()
        fun decide(value:Int,velocity:Float=0f){
            val m=motion(top)
            if(m.gone)return
            m.gone=true;m.settle?.cancel()
            // The next card comes forward from where the finger had already brought it.
            if(motionEnabled())window.getOrNull(1)?.let{motion(it)}?.let{n->n.rise=(abs(m.x)/(width*.5f)).coerceIn(0f,1f);n.settle=coroutine.launch{animate(n.rise,1f,animationSpec=tween(200)){v,_->n.rise=v}}}
            if(motionEnabled() && value!=SwipeSession.SKIP){
                leaving.add(top)
                while(leaving.size>3)motions.remove(leaving.removeAt(0).subject)
                val card=top
                coroutine.launch{
                    try{animate(m.x,value*width*1.35f,velocity,tween(220,easing=FastOutLinearInEasing)){x,_->m.x=x}}
                    finally{leaving.remove(card);if(motions[card.subject]===m)motions.remove(card.subject)}
                }
            }else motions.remove(top.subject)
            latest(top,value)
        }
        Column(Modifier.fillMaxSize().padding(horizontal=16.dp),horizontalAlignment=Alignment.CenterHorizontally){
            Box(Modifier.weight(1f).fillMaxWidth()){
                // Same key in every role: a card keeps its picture when it moves from waiting to top to leaving.
                // Two cards are complete behind the top one, so even fast swiping never waits for layout or artwork.
                val waiting=window.drop(1).take(2).filter{n->leaving.none{it.subject==n.subject}}
                for(card in waiting.asReversed()+top+leaving.filter{it.subject!=top.subject})key(card.subject){
                    val current=card.subject==top.subject;val place=waiting.indexOfFirst{it.subject==card.subject}
                    val m=motion(card);val front=motion(top)
                    val drag=rememberDraggableState{m.x+=it}
                    SwipeCard(c,card,views[card.subject],if(current)trailers else null,Modifier.fillMaxSize().graphicsLayer{
                        val p=when(place){-1->m.rise;0->(abs(front.x)/(width*.5f)).coerceIn(0f,1f);else->0f}
                        scaleX=.95f+.05f*p;scaleY=scaleX
                        alpha=if(place>0)0f else if(place==0).55f+.45f*p else 1f
                        if(place<0){translationX=m.x;rotationZ=m.x/width*8f}
                    }.then(if(current)Modifier.draggable(drag,Orientation.Horizontal,onDragStarted={m.settle?.cancel()},onDragStopped={velocity->
                        val value=swipeDecision(m.x,velocity,width)
                        if(value!=0)decide(value,velocity) else m.settle=coroutine.launch{m.rise=1f;animate(m.x,0f,velocity,spring(dampingRatio=.8f,stiffness=Spring.StiffnessMediumLow)){x,_->m.x=x}}
                    }).clickable(onClickLabel=tr("Details")){views[card.subject]?.media?.let{c.openMedia(it,false)} ?: card.ref?.let(c.openExternal)}.testTag("swipe-card")
                        .semantics{customActions=listOf(CustomAccessibilityAction(tr("Leuk")){decide(1);true},CustomAccessibilityAction(tr("Niet leuk")){decide(-1);true},CustomAccessibilityAction(tr("Overslaan")){decide(0);true})}
                        else Modifier.clearAndSetSemantics{})){m.x/width}
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical=12.dp),horizontalArrangement=Arrangement.spacedBy(12.dp,Alignment.CenterHorizontally)){
                SwipeButton(Icons.Default.Close,tr("Niet leuk"),MaterialTheme.colorScheme.error){decide(SwipeSession.NOPE)}
                SwipeButton(Icons.Default.SkipNext,tr("Overslaan"),MaterialTheme.colorScheme.onSurfaceVariant){decide(SwipeSession.SKIP)}
                SwipeButton(Icons.Default.FavoriteBorder,tr("Leuk"),AvailableGreen){decide(SwipeSession.LIKE)}
            }
        }
    }
}
@Composable private fun SwipeButton(icon:ImageVector,label:String,tint:Color,click:()->Unit){
    FilledTonalButton(onClick=click,modifier=Modifier.width(96.dp).height(56.dp),colors=ButtonDefaults.filledTonalButtonColors(containerColor=MaterialTheme.colorScheme.surfaceContainerHigh)){Icon(icon,label,Modifier.size(28.dp),tint=tint)}
}
/** One line of facts; unknown values are left out instead of guessed. */
internal fun swipeFacts(kind:String,record:MetadataRecord?,year:Int?,genres:List<String>?):List<String>{
    val d=record?.details
    val runtime=d?.runtime?.let{if(it>=60)"${it/60}u ${it%60}m" else "${it}m"}
    return listOfNotNull((record?.year ?: year)?.toString(),if(kind=="SERIES")d?.seasons?.takeIf{it>0}?.let{if(it==1)tr("1 seizoen") else tr("{0} seizoenen",it)} else null,
        runtime?.let{if(kind=="SERIES")tr("{0} per aflevering",it) else it},d?.certification,(d?.genres?.takeIf{it.isNotEmpty()} ?: genres)?.take(3)?.joinToString(", ")?.takeIf{it.isNotBlank()})
}
@Composable private fun SwipeCard(c:DiscoveryContext,candidate:SwipeCandidate,view:CandidateView?,trailers:SwipeTrailers?,modifier:Modifier,drag:()->Float){
    val media=view?.media
    val visual=media?.let{rememberMetadataVisual(it)}
    val record=visual?.record;val item=view?.info?.item
    Box(modifier.clip(MaterialTheme.shapes.extraLarge).background(MaterialTheme.colorScheme.surfaceContainer)){
        // The picture of the bundle comes first; without one the list may still know it.
        val listed=media!=null && candidate.ref!=null && visual?.poster==null && media.logo.isBlank()
        if(media!=null && !listed)MetadataCardArtwork(media,c.vm.sources.find{it.id==media.source},visual,Modifier.fillMaxSize(),ContentScale.Crop)
        else if(view!=null)ExternalPoster(candidate.ref,candidate.title,Modifier.fillMaxSize(),large=true)
        if(trailers!=null && trailers.loaded==candidate.subject)TrailerSurface(trailers,candidate.subject,Modifier.align(Alignment.TopCenter).fillMaxWidth())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.34f to Color.Transparent,.62f to Color.Black.copy(alpha=.82f),1f to Color.Black.copy(alpha=.97f))))
        Icon(Icons.Default.Favorite,null,Modifier.align(Alignment.CenterStart).padding(28.dp).size(76.dp).graphicsLayer{alpha=(drag()*2.6f).coerceIn(0f,1f)},tint=AvailableGreen)
        Icon(Icons.Default.Close,null,Modifier.align(Alignment.CenterEnd).padding(28.dp).size(76.dp).graphicsLayer{alpha=(-drag()*2.6f).coerceIn(0f,1f)},tint=MaterialTheme.colorScheme.error)
        Column(Modifier.align(Alignment.BottomStart).padding(20.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
            if(view!=null){
                val date=releaseMillis(view.info?.item?.released)
                val state=if(media!=null)Availability.AVAILABLE else currentState(view.info?.state?.takeIf{it!=Availability.AVAILABLE} ?: Availability.MISSING,date)
                AvailabilityBadge(state,label=availabilityLabel(state,date))
            }
            Text(record?.title?.let{readableTitle(it,candidate.title)} ?: candidate.title,style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Black,color=Color.White,maxLines=2,overflow=TextOverflow.Ellipsis)
            val facts=swipeFacts(candidate.kind,record,item?.year ?: media?.identity()?.year,item?.genres)
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically){
                (if(record?.scorePending==true)"★ …" else (record?.rating ?: item?.rating)?.takeIf{it>0}?.let{"★ %.1f".format(it)})?.let{Text(it,style=MaterialTheme.typography.titleMedium,color=Color(0xFFFFD166))}
                if(facts.isNotEmpty())Text(facts.joinToString(" · "),style=MaterialTheme.typography.bodyMedium,color=Color.White.copy(alpha=.88f),maxLines=2,overflow=TextOverflow.Ellipsis)
            }
            (record?.overview ?: item?.overview)?.takeIf{it.isNotBlank()}?.let{Text(it,maxLines=5,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodyMedium,color=Color.White.copy(alpha=.84f))}
            record?.extended?.let{x->
                val people=listOfNotNull(x.crew.firstOrNull()?.name)+x.cast.take(3).map{it.name}
                if(people.isNotEmpty())Text(people.distinct().joinToString(" · "),maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall,color=Color.White.copy(alpha=.66f))
            }
            if(view!=null && record==null && item==null)Text(tr("Nog geen beschrijving bekend"),style=MaterialTheme.typography.bodySmall,color=Color.White.copy(alpha=.66f))
        }
    }
}
@Composable internal fun TrailerSurface(t:SwipeTrailers,subject:String,modifier:Modifier){
    val alpha by animateFloatAsState(if(t.visible==subject)1f else 0f,tween(420),label="trailer")
    AndroidView(factory={TextureView(it).apply{isOpaque=false}},update={t.attach(it)},onRelease={t.detach(it)},
        modifier=modifier.aspectRatio(t.ratio).graphicsLayer{this.alpha=alpha})
}
/** Slide between play and pause. Always in the same place, whatever the card is doing. */
@Composable internal fun TrailerSlider(on:Boolean,change:(Boolean)->Unit){
    Switch(checked=on,onCheckedChange=change,modifier=Modifier.testTag("trailer-slider").semantics{contentDescription=tr("Trailers automatisch afspelen");stateDescription=if(on)tr("Afspelen") else tr("Pauze")},
        thumbContent={Icon(if(on)Icons.Default.PlayArrow else Icons.Default.Pause,null,Modifier.size(SwitchDefaults.IconSize))})
}

/** One connection and one player for the whole pile. Only the top card uses them; nothing blocks a swipe. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Stable internal class SwipeTrailers(private val app:Context,private val profile:ProfileContext,private val sound:Boolean){
    var loaded by mutableStateOf<String?>(null);private set
    var visible by mutableStateOf<String?>(null);private set
    var ratio by mutableFloatStateOf(16f/9f);private set
    /** No source is set up, so the slider alone cannot do anything. */
    var unavailable by mutableStateOf(false);private set
    private var player:ExoPlayer?=null
    private var client:MetadataServiceClient?=null
    private var order=emptyList<String>()
    private var metadata=false
    private val found=object:LinkedHashMap<String,List<String>>(16,.75f,true){override fun removeEldestEntry(e:Map.Entry<String,List<String>>)=size>40}
    private val listener=object:Player.Listener{
        override fun onRenderedFirstFrame(){visible=loaded}
        override fun onVideoSizeChanged(size:VideoSize){if(size.width>0 && size.height>0)ratio=(size.width*size.pixelWidthHeightRatio/size.height).coerceIn(1f,2.6f)}
        override fun onPlayerError(error:PlaybackException){clear()}
        override fun onPlaybackStateChanged(state:Int){if(state==Player.STATE_ENDED)visible=null}
    }
    fun attach(view:TextureView){player?.setVideoTextureView(view)}
    fun detach(view:TextureView){player?.clearVideoTextureView(view)}
    fun playing(value:Boolean){
        val p=player ?: return
        if(value && p.playbackState==Player.STATE_ENDED && loaded!=null){p.seekTo(0);visible=loaded}
        p.playWhenReady=value
    }
    fun clear(){visible=null;loaded=null;player?.stop();player?.clearMediaItems()}
    fun close(){clear();player?.release();player=null;client?.close();client=null}
    private suspend fun connected():MetadataServiceClient?{
        client?.let{return it}
        val prefs=TrailerPreferences(app,profile)
        val choice=if(prefs.enabled())withContext(Dispatchers.IO){prefs.choice()} else null
        if(choice==null){unavailable=true;return null}
        metadata=withContext(Dispatchers.IO){ExtensionPreference(app).read()}==choice
        val c=MetadataServiceClient(app,choice)
        try{c.connect();order=orderedTrailerProviders(prefs.order(),c.extrasProviders()).map{it.id}}catch(e:Throwable){c.close();throw e}
        unavailable=false;client=c
        return c
    }
    /** Search only; opening waits until the card is on top. */
    suspend fun prepare(candidate:SwipeCandidate,view:CandidateView,record:MetadataRecord?):List<String>{
        found[candidate.subject]?.let{return it}
        val c=connected() ?: return emptyList()
        val language=metadataLanguage(MetadataPreferences(app).language())
        val titles=(view.media?.let{trailerTitles(it,record)} ?: listOf(candidate.title)).ifEmpty{listOf(candidate.title)}
        val result=c.extrasSearch(titles,candidate.kind,record?.year ?: view.info?.item?.year ?: view.media?.identity()?.year,language,record?.externalId?.takeIf{metadata})
        return rankedTrailers(result.videos,order,language).filter{it.type in setOf("trailer","teaser")}.take(2).map{it.ref}.also{found[candidate.subject]=it}
    }
    suspend fun play(vm:MainModel,candidate:SwipeCandidate,view:CandidateView,record:MetadataRecord?){
        var stream=own(vm,view.media,record)?.let{TrailerStream(it)}
        if(stream==null)for(ref in prepare(candidate,view,record)){
            stream=try{client?.extrasOpen(ref)}catch(e:TimeoutCancellationException){null}catch(e:CancellationException){throw e}catch(_:Exception){null}
            if(stream!=null)break
        }
        start(candidate.subject,stream ?: return)
    }
    fun start(subject:String,stream:TrailerStream){
        val p=player ?: ExoPlayer.Builder(app).build().also{
            it.addListener(listener);it.setAudioAttributes(AudioAttributes.DEFAULT,sound);it.volume=if(sound)1f else 0f;player=it
        }
        p.setMediaSource(trailerMediaSource(app,stream));loaded=subject;p.prepare();p.playWhenReady=true
    }
    /** A trailer that the user linked to this title goes before every external source. */
    private suspend fun own(vm:MainModel,media:Media?,record:MetadataRecord?):android.net.Uri?=if(media==null)null else withContext(Dispatchers.IO){
        val logical=trailerBundle(app,vm,media,record,IdentityPublication.session.value)
        TrailerLocalPreferences(app,profile).read(trailerLocalKey(media,logical,record))
    }
}
