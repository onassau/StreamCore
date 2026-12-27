package nl.streamcore

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.streamcore.ipc.ExtrasProviderDescriptor
import nl.streamcore.ipc.ExtrasResult
import nl.streamcore.ipc.ExtrasVideo
import nl.streamcore.ipc.MetadataWire

/** A temporary stream of the extension; [segmented] is a local index over the same content. */
internal data class TrailerStream(val uri:Uri,val segmented:Boolean=false)

/** Language first, then a real trailer, then the user's source order. Stable for equal candidates. */
internal fun rankedTrailers(videos:List<ExtrasVideo>,order:List<String>,language:String):List<ExtrasVideo>{
    val own=language.take(2)
    return videos.sortedWith(compareBy(
        {when(it.language){own->0;null,"en"->1;else->2}},
        {when(it.type){"trailer"->0;"teaser"->1;else->2}},
        {order.indexOf(it.source).let{i->if(i<0)Int.MAX_VALUE else i}}))
}
internal fun trailerSummary(v:ExtrasVideo,source:String)=listOfNotNull(
    when(v.type){"teaser"->tr("Teaser");"clip"->tr("Clip");"featurette"->tr("Featurette");"spot"->"TV-spot";else->tr("Trailer")},
    v.season?.let{tr("Seizoen {0}",it)},v.seconds?.let{"%d:%02d".format(it/60,it%60)},v.language?.uppercase(),source,if(v.external)tr("opent buiten StreamCore") else null).joinToString(" · ")
/** What plays inside StreamCore goes first; a video in another app is the fallback for the main button. */
internal fun bestTrailer(videos:List<ExtrasVideo>)=videos.filter{it.type in setOf("trailer","teaser")}.let{all->all.firstOrNull{!it.external} ?: all.firstOrNull()}
/** Only directly after a tap. Since Android 14 the visible app has to allow the start explicitly. */
internal fun openOutside(context:Context,link:PendingIntent){
    val options=if(Build.VERSION.SDK_INT>=34)ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle() else null
    link.send(context,0,null,null,null,null,options)
}
internal fun trailerTitles(media:Media,record:MetadataRecord?):List<String> =
    listOfNotNull(record?.title,media.identity().title).map{it.trim().take(MetadataProtocol.MAX_TITLE)}.filter{it.isNotBlank()}.distinctBy{SearchNormalizer.normalize(it)}

/** Main thread only. The connection stays open while the details are visible: streams depend on it. */
@Stable internal class RemoteTrailers(private val scope:CoroutineScope,private val outside:(PendingIntent)->Unit={}){
    var active by mutableStateOf(false)
    var searching by mutableStateOf(false)
    /** Trailers are switched off or have no extension; [answered] means that every source was reached. */
    var off by mutableStateOf(false)
    var answered by mutableStateOf(false)
    var videos by mutableStateOf(emptyList<ExtrasVideo>())
    var labels by mutableStateOf(emptyMap<String,String>())
    var message by mutableStateOf<String?>(null)
    var opening by mutableStateOf<String?>(null)
    var playing by mutableStateOf<TrailerStream?>(null)
    var client:MetadataServiceClient?=null
    val best get()=bestTrailer(videos)
    fun stop(){playing=null}
    fun play(video:ExtrasVideo){
        val c=client ?: return
        if(opening!=null)return
        opening=video.ref;message=null
        scope.launch{
            try{if(video.external)outside(c.extrasLink(video.ref)) else playing=c.extrasOpen(video.ref)}
            catch(e:TimeoutCancellationException){message=tr("De trailerbron reageert niet.")}
            catch(e:CancellationException){throw e}
            catch(_:Exception){message=tr("Deze trailer is nu niet beschikbaar.")}
            finally{opening=null}
        }
    }
    fun accept(result:ExtrasResult,providers:List<ExtrasProviderDescriptor>,order:List<String>,language:String){
        labels=providers.associate{it.id to it.label}
        videos=rankedTrailers(result.videos,orderedTrailerProviders(order,providers).map{it.id},language)
        val failed=result.outcomes.filterValues{it=="failed"}.keys.map{labels[it] ?: it}
        answered=result.outcomes.isNotEmpty() && failed.isEmpty()
        message=when{
            result.outcomes.isEmpty()->tr("Er is geen trailerbron ingeschakeld in de uitbreiding.")
            failed.isNotEmpty()->tr("Niet bereikbaar: ")+failed.joinToString()
            videos.isEmpty()->tr("Geen trailer gevonden bij de ingestelde bronnen.")
            else->null
        }
    }
}
@Composable internal fun rememberRemoteTrailers(media:Media,record:MetadataRecord?,profile:ProfileContext):RemoteTrailers{
    val context=LocalContext.current.applicationContext
    val scope=rememberCoroutineScope()
    val titles=trailerTitles(media,record)
    val year=record?.year ?: media.identity().year
    val state=remember(profile,media.source,media.id,titles,year,record?.externalId){RemoteTrailers(scope){openOutside(context,it)}}
    DisposableEffect(state){onDispose{state.playing=null;state.client?.close();state.client=null}}
    LaunchedEffect(state){
        val prefs=TrailerPreferences(context,profile)
        if(!prefs.enabled() || titles.isEmpty()){state.off=true;return@LaunchedEffect}
        val (choice,metadata)=withContext(Dispatchers.IO){prefs.choice() to ExtensionPreference(context).read()}
        if(choice==null){state.off=true;return@LaunchedEffect}
        val language=metadataLanguage(MetadataPreferences(context).language())
        state.active=true;state.searching=true
        val client=MetadataServiceClient(context,choice)
        state.client=client
        try{
            client.connect()
            val providers=client.extrasProviders()
            // An opaque ID goes back only to the extension that supplied it.
            val external=record?.externalId?.takeIf{metadata==choice}
            state.accept(client.extrasSearch(titles,media.kind.name,year,language,external,links=true),providers,prefs.order(),language)
        }catch(e:TimeoutCancellationException){state.message=tr("De trailerbron reageert niet.")}
        catch(e:CancellationException){throw e}
        catch(e:Exception){
            state.message=when((e as? MetadataServiceError)?.status){
                MetadataWire.UNPAIRED->tr("Trailers zijn nog niet gekoppeld. Open Instellingen › Add-ons › Trailers.")
                MetadataWire.INCOMPATIBLE,MetadataWire.INVALID->tr("Werk de uitbreiding bij om trailers te gebruiken.")
                else->tr("Trailers zijn nu niet beschikbaar.")
            }
        }finally{state.searching=false}
    }
    return state
}
@Composable internal fun RemoteTrailerList(state:RemoteTrailers){
    if(!state.active)return
    if(state.searching)Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(4.dp)){
        LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(tr("Trailers zoeken… De eerste keer kan dit langer duren."),style=MaterialTheme.typography.bodySmall)
    }
    state.videos.forEach{RemoteTrailerRow(state,it)}
    state.message?.let{Text(it,style=MaterialTheme.typography.bodySmall)}
}
@Composable internal fun RemoteTrailerRow(state:RemoteTrailers,v:ExtrasVideo){
    Column(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable(enabled=state.opening==null){state.play(v)}.padding(vertical=6.dp)){
        Text(v.title,style=MaterialTheme.typography.bodyMedium)
        Text(if(state.opening==v.ref)tr("Laden…") else trailerSummary(v,state.labels[v.source] ?: v.source),style=MaterialTheme.typography.bodySmall)
    }
}
/** The best trailer in front, large, with what is going on when there is none. Other videos follow below. */
@Composable internal fun FeaturedTrailers(state:RemoteTrailers,image:ImageBitmap?,own:(()->Unit)?){
    val best=state.best
    when{
        best!=null->TrailerStage(image,if(state.opening==best.ref)tr("Trailer laden…") else best.title,state.message ?: trailerSummary(best,state.labels[best.source] ?: best.source),state.opening==best.ref){state.play(best)}
        own!=null->TrailerStage(image,tr("Trailer afspelen"),tr("Eigen trailerbestand"),false,own)
        state.off->TrailerStage(image,tr("Trailers staan uit"),tr("Zet externe trailerbronnen aan bij Instellingen › Add-ons › Trailers."),false,null)
        state.searching || !state.answered && state.message==null->TrailerStage(image,tr("Trailer zoeken…"),tr("De eerste keer kan dit langer duren."),true,null)
        state.answered->TrailerStage(image,tr("Nog geen trailer beschikbaar"),state.message,false,null)
        else->TrailerStage(image,tr("Trailer nu niet beschikbaar"),state.message,false,null)
    }
    state.videos.filter{it!=best}.forEach{RemoteTrailerRow(state,it)}
}
