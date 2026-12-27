package nl.streamcore

import android.content.Context
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import nl.streamcore.ipc.ExternalListItem
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import nl.streamcore.ipc.MetadataWire as W

/** Announced and not found: there is nothing to play yet, so its page is about the trailer and what is known. */
internal fun stillToCome(state:Availability,released:Long?,now:Long=System.currentTimeMillis())=state!=Availability.AVAILABLE && released!=null && released>now
internal fun currentState(state:Availability,released:Long?,now:Long=System.currentTimeMillis())=when{
    state==Availability.MISSING && stillToCome(state,released,now)->Availability.SOON
    state==Availability.SOON && released!=null && released<=now->Availability.MISSING
    else->state
}
internal fun longDate(date:LocalDate):String=date.format(DateTimeFormatter.ofPattern("d MMMM yyyy",AppLanguage.locale))
/** "7 mei 2027 · nog 131 dagen" */
internal fun releaseCountdown(date:LocalDate,today:LocalDate=LocalDate.now()):String=longDate(date)+when(val days=ChronoUnit.DAYS.between(today,date)){
    in Long.MIN_VALUE..0L->""
    1L->tr(" · morgen")
    else->tr(" · nog {0} dagen",days)
}
internal fun languageName(code:String):String=Locale.forLanguageTag(code).getDisplayLanguage(AppLanguage.locale).ifBlank{code}.replaceFirstChar{it.titlecase(AppLanguage.locale)}

/** What a list knows about a title, completed with the full answer of the extension once that is there. */
internal fun ExternalListItem.record(backdrop:String?,full:MetadataRecord?=null):MetadataRecord?{
    val base=full ?: MetadataRecord(namespace,externalId,title,kind,year,overview,rating,votes)
    val details=base.details ?: MetadataDetails()
    // No votes yet is no score of zero.
    return base.copy(votes=base.votes?.takeIf{it>0},overview=base.overview.ifBlank{overview},details=details.copy(genres=details.genres.ifEmpty{genres},backdropBase64=backdrop ?: details.backdropBase64)).takeIf{it.valid()}
}

internal data class UpcomingDetails(val record:MetadataRecord?=null,val loading:Boolean=true,val problem:String?=null,val canRetry:Boolean=true)
/** In memory only: an announcement changes often, and the list keeps the basics for when the extension is away. */
private object UpcomingRecords{
    private const val TTL=60*60_000L
    private val known=LruCache<String,Pair<Long,MetadataRecord>>(16)
    fun get(key:String)=known.get(key)?.takeIf{System.currentTimeMillis()-it.first in 0L..TTL}?.second
    fun put(key:String,record:MetadataRecord){known.put(key,System.currentTimeMillis() to record)}
}
/** The identity is known from the list, so this is one request without a search. Nothing is linked to the catalog. */
private suspend fun requestUpcoming(context:Context,ref:String,item:ExternalListItem,language:String):MetadataRecord?{
    val choice=withContext(Dispatchers.IO){ExtensionPreference(context).read()} ?: throw MetadataServiceError(W.UNPAIRED)
    // Without a year: a release that moves to another year is still the same title.
    val match=RememberedMetadataMatch(choice.component.flattenToString(),choice.fingerprint,item.namespace,item.externalId,item.title,item.kind,null,null)
    return PriorityExecution.run(0){ProcessTrace.run(TraceTask("upcoming:$ref","P0",TraceType.METADATA,item.title),tr("Wacht op metadata-mutex"),{_:MetadataRecord->TraceResult.SUCCESS to tr("Metadata verwerkt")}){
        DetailLookupGate.mutex.withLock(0){
            val client=MetadataServiceClient(context,choice)
            try{client.connect();client.status();client.refresh(match,language)}finally{withContext(NonCancellable+Dispatchers.Main.immediate){client.close()}}
        }
    }}
}
@Composable internal fun rememberUpcomingDetails(ref:String,item:ExternalListItem?,wanted:Boolean,retry:Int):UpcomingDetails{
    val context=LocalContext.current.applicationContext
    val revision by MetadataPreferences.changes.collectAsState()
    val language=remember(revision){MetadataPreferences(context).language()}
    val pausedLevels by PriorityExecution.paused.collectAsState()
    val executionPaused by ProcessTrace.executionPaused.collectAsState()
    val paused=0 in pausedLevels || executionPaused
    var state by remember(ref,language){mutableStateOf(UpcomingDetails())}
    if(wanted)DisposableEffect(Unit){IdentityBackground.detailOpen=true;onDispose{IdentityBackground.detailOpen=false}}
    LaunchedEffect(ref,language,item,wanted,retry,revision,paused){
        if(!wanted || item==null)return@LaunchedEffect
        val key="$language:$ref"
        UpcomingRecords.get(key)?.let{state=UpcomingDetails(it,false);return@LaunchedEffect}
        if(!MetadataPreferences(context).automatic()){state=UpcomingDetails(null,false,tr("Automatische metadata uit"),false);return@LaunchedEffect}
        if(paused){state=UpcomingDetails(null,false,tr("Metadata ophalen staat op pauze."),false);return@LaunchedEffect}
        state=UpcomingDetails()
        state=try{
            val found=requestUpcoming(context,ref,item,language)?.copy(posterBase64=null)
            if(found!=null)UpcomingRecords.put(key,found)
            UpcomingDetails(found,false,if(found==null)tr("Metadata ophalen staat op pauze.") else null)
        }catch(e:TimeoutCancellationException){UpcomingDetails(null,false,extensionError(e))}
        catch(e:CancellationException){throw e}
        catch(e:Exception){UpcomingDetails(null,false,extensionError(e))}
    }
    return state
}
/** The same lines for every title, in the same order; what is unknown says so. */
@Composable internal fun UpcomingFacts(item:ExternalListItem,details:UpcomingDetails,retry:()->Unit){
    val full=details.record;val facts=full?.details;val loading=details.loading
    // Not asked or not answered is something else than not announced.
    val missing=if(details.problem!=null)tr("Niet beschikbaar") else tr("Nog niet bekend")
    Column(Modifier.fillMaxWidth().testTag("upcoming-facts")){
        FactRow(tr("Releasedatum"),item.released?.let{runCatching{longDate(LocalDate.parse(it))}.getOrNull()},false)
        FactRow(tr("Genres"),(facts?.genres?.ifEmpty{null} ?: item.genres).joinToString(" · "),loading,missing)
        FactRow(tr("Speelduur"),facts?.runtime?.let(::hours),loading,missing)
        FactRow(tr("Taal"),facts?.originalLanguage?.let(::languageName),loading,missing)
        FactRow(tr("Classificatie"),facts?.certification,loading,missing)
        if(item.kind=="MOVIE")FactRow(tr("Regie"),full?.extended?.crew?.filter{it.role=="Director"}?.joinToString(", "){it.name},loading,missing)
        FactRow(tr("Met"),full?.extended?.cast?.take(4)?.joinToString(", "){it.name},loading,missing)
        details.problem?.let{
            Row(verticalAlignment=Alignment.CenterVertically){
                Text(it,Modifier.weight(1f),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                if(details.canRetry)TextButton(onClick=retry){Text(tr("Opnieuw proberen"))}
            }
        }
    }
}
/** The place of the trailer. It has the same size while searching, with a trailer and without one. */
@Composable internal fun TrailerStage(image:ImageBitmap?,title:String,note:String?,busy:Boolean,play:(()->Unit)?){
    val glow=stageGlow()
    val content:@Composable ()->Unit={
        Box(Modifier.fillMaxSize().drawBehind{drawRect(glow(size))}){
            if(image!=null)Image(image,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop,alpha=if(play!=null)1f else .35f)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha=.15f),.45f to Color.Black.copy(alpha=.25f),1f to Color.Black.copy(alpha=.85f))))
            Box(Modifier.align(Alignment.Center).size(64.dp).background(Color.Black.copy(alpha=.6f),CircleShape),contentAlignment=Alignment.Center){
                if(busy)CircularProgressIndicator(Modifier.size(28.dp),color=Color.White,strokeWidth=3.dp)
                else Icon(if(play!=null)Icons.Default.PlayArrow else Icons.Default.VideocamOff,null,Modifier.size(if(play!=null)40.dp else 28.dp),tint=Color.White)
            }
            Column(Modifier.align(Alignment.BottomStart).padding(12.dp)){
                Text(title,color=Color.White,style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                note?.let{Text(it,color=Color.White.copy(alpha=.82f),style=MaterialTheme.typography.bodySmall,maxLines=2,overflow=TextOverflow.Ellipsis)}
            }
        }
    }
    val modifier=Modifier.fillMaxWidth().aspectRatio(16f/9f).testTag("trailer-stage")
    if(play!=null)Surface(onClick=play,modifier=modifier,shape=MaterialTheme.shapes.medium,content=content)
    else Surface(modifier.semantics(mergeDescendants=true){},shape=MaterialTheme.shapes.medium,content=content)
}
