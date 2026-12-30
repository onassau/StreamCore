package nl.streamcore

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.*
import nl.streamcore.ipc.MetadataWire as W

internal fun Media.hasDetails()=kind==MediaKind.MOVIE || kind==MediaKind.SERIES

/** STATUS checks pairing and setup locally. Never send a title just to route a tap. */
internal suspend fun checkedServiceStatus(status:suspend ()->Boolean):Boolean=withTimeoutOrNull(1200L){
    try{status()}
    catch(e:CancellationException){throw e}
    catch(e:MetadataServiceError){e.status==W.BUSY}
    catch(_:Exception){false}
} ?: false

internal suspend fun detailServiceAvailable(context:Context):Boolean=checkedServiceStatus{
    val choice=withContext(Dispatchers.IO){ExtensionPreference(context).read()} ?: return@checkedServiceStatus false
    val client=MetadataServiceClient(context,choice)
    try{
        client.connect()
        client.status()
        true
    }finally{client.close()}
}

/** Shared across all cards. A late service response must not override a newer gesture. */
internal class CatalogActions{
    private var active:Job?=null
    fun cancel(){active?.cancel();active=null}
    fun start(scope:CoroutineScope,block:suspend ()->Unit){
        cancel()
        val job=scope.launch(start=CoroutineStart.LAZY){block()}
        active=job
        job.invokeOnCompletion{if(active===job)active=null}
        job.start()
    }
}

@Composable internal fun DetailsButton(modifier:Modifier=Modifier,open:()->Unit){
    IconButton(onClick=open,modifier=modifier.size(48.dp)){
        Surface(shape=CircleShape,color=MaterialTheme.colorScheme.surface.copy(alpha=0.88f)){
            Box(Modifier.size(30.dp),contentAlignment=Alignment.Center){
                Icon(Icons.Default.Info,tr("Details en versies"),Modifier.size(20.dp))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun Modifier.catalogEntryAction(
    m:Media,vm:MainModel?,scope:CatalogBrowseScope?,details:()->Unit,play:()->Unit,
    interaction:MutableInteractionSource?=null,availability:(suspend ()->Boolean)?=null
):Modifier{
    if(!m.hasDetails())return clickable(interactionSource=interaction,indication=LocalIndication.current,onClick=play)
    val context=LocalContext.current.applicationContext
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val requests=vm?.entryActions ?: remember{CatalogActions()}
    val owner=key(m.source,m.id,m.url,scope){rememberCoroutineScope()}
    val open by rememberUpdatedState(details)
    val direct by rememberUpdatedState(play)
    fun act(hold:Boolean){
        requests.start(owner){
            val available=!hold && (availability?.invoke() ?: (vm!=null && detailServiceAvailable(context)))
            currentCoroutineContext().ensureActive()
            if(!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))return@start
            if(available || (vm!=null && !vm.smartEnabled && m.kind==MediaKind.MOVIE && m.variantCount>1))open()
            else if(vm==null)direct()
            else vm.playChecked(m,scope,smart=m.kind==MediaKind.MOVIE && m.variantCount>1,
                stillHere={lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)})
        }
    }
    return combinedClickable(interactionSource=interaction,indication=LocalIndication.current,onClick={act(false)},onLongClick={act(true)},
        onLongClickLabel=if(m.kind==MediaKind.SERIES)tr("Afleveringen openen") else tr("Direct afspelen"))
}

internal suspend fun MainModel.checkedRow(m:Media):Media?{
    val row=dao.playableRow(m.source,m.kind.name,m.id)?.let{engine.crypto.media(it)} ?: return null
    if(row.identity().key!=m.identity().key || row.identity().year!=m.identity().year || row.url!=m.url)return null
    return row.takeIf{corePlaybackBlock(it,sources.find{s->s.id==it.source},null,System.currentTimeMillis())==null}
}

/** Re-evaluate the exact physical filter predicates and PMII evidence at the moment of play. */
internal suspend fun MainModel.resolveMovie(m:Media,scope:CatalogBrowseScope?,smart:Boolean):Media?{
    val reference=checkedRow(m) ?: return null
    val eligible=scope?.eligible(dao,reference.identity().key)
    fun inScope(row:Media)=eligible==null || PhysicalCatalogKey(row.source,row.id) in eligible
    if(!inScope(reference))return null
    if(!smart || !smartEnabled || m.kind!=MediaKind.MOVIE)return reference
    val app=getApplication<android.app.Application>()
    val enabled=sources.filter{it.enabled}
    val other=try{
        val index=ProgressiveIdentityIndex(engine.db,MetadataCacheDb.get(app),engine.crypto){ResourcePreferences(app).posterMode()}
        index.candidatesFor(reference,enabled.map{it.id}).filter{inScope(it.media) || (it.canonicalPeer && scope?.canonicalEligible(dao,it.media)==true)}
    }catch(e:CancellationException){throw e}
    catch(_:Exception){emptyList()}
    if(other.isEmpty())return reference
    val versions=listOf(LocalStreamVersion(reference,LocalVersionConfidence.CURRENT))+other
    val evidence=runCatching{Store(app).playbackEvidence(versions.map{it.media})}.getOrDefault(PlaybackEvidence())
    val choice=rankStreams(versions,enabled,poolStatus(),positionsFor(versions.map{it.media}),playbackPreferences(app,profile).copy(original=originalLanguage(app,reference)),evidence,
        System.currentTimeMillis()).firstOrNull{it.recommended}?.media ?: return reference
    return checkedRow(choice)
}

/** Shared card action menu. It is a sibling of the card's tap/hold target, not a nested gesture. */
@Composable internal fun MediaOverflow(m:Media,vm:MainModel,modifier:Modifier=Modifier,play:()->Unit,details:()->Unit){
    var menu by remember(m.source,m.kind,m.id){mutableStateOf(false)}
    val shareable=m.kind==MediaKind.MOVIE || m.kind==MediaKind.SERIES
    Box(modifier){
        IconButton(onClick={vm.entryActions.cancel();menu=true},modifier=Modifier.size(48.dp)){
            Surface(shape=CircleShape,color=androidx.compose.ui.graphics.Color.Black.copy(alpha=.5f),contentColor=androidx.compose.ui.graphics.Color.White){
                Icon(Icons.Default.MoreVert,tr("Media-opties"),Modifier.padding(4.dp).size(18.dp))
            }
        }
        DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
            if(m.hasDetails())DropdownMenuItem(text={Text(tr("Details"))},onClick={menu=false;details()})
            DropdownMenuItem(text={Text(tr("Afspelen"))},onClick={menu=false;play()})
            DropdownMenuItem(text={Text(if(vm.isWatchlisted(m))tr("Van watchlist verwijderen") else tr("Op watchlist zetten"))},onClick={menu=false;vm.watchlist(m)})
            DropdownMenuItem(text={Text(if(vm.isFavorite(m))tr("Favoriet verwijderen") else tr("Favoriet toevoegen"))},onClick={menu=false;vm.favorite(m)})
            WatchMenuItems(vm,m){menu=false}
            if(shareable && menu && rememberKnowledgeCapability())DropdownMenuItem(text={Text(trResource(R.string.knowledge_action))},onClick={menu=false;vm.requestKnowledgeSync(m);details()})
        }
    }
}
