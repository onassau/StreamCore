package nl.streamcore

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun peerStateText(state:PeerSyncState):Int=when(state){
    PeerSyncState.IDLE->R.string.knowledge_state_idle
    PeerSyncState.PLANNED->R.string.knowledge_state_planned
    PeerSyncState.WAITING->R.string.knowledge_state_waiting
    PeerSyncState.ACTIVE->R.string.knowledge_state_active
    PeerSyncState.SENT->R.string.knowledge_state_sent
    PeerSyncState.APPLIED->R.string.knowledge_state_applied
    PeerSyncState.SAME->R.string.knowledge_state_same
    PeerSyncState.NO_MATCH->R.string.knowledge_state_no_match
    PeerSyncState.NO_KNOWLEDGE->R.string.knowledge_state_none
    PeerSyncState.CONFLICT->R.string.knowledge_state_attention
    PeerSyncState.FAILED->R.string.knowledge_state_failed
}
/** The bundle summary is only "synchronized" when every device durably applied the knowledge. */
internal fun bundleSyncText(states:List<PeerSyncState>):Int?=when{
    states.isEmpty()->null
    states.any{it==PeerSyncState.CONFLICT || it==PeerSyncState.FAILED}->R.string.knowledge_state_attention
    states.any{it==PeerSyncState.ACTIVE || it==PeerSyncState.SENT}->R.string.knowledge_state_active
    states.any{it==PeerSyncState.PLANNED}->R.string.knowledge_state_planned
    states.any{it==PeerSyncState.WAITING}->R.string.knowledge_waiting_device
    states.all{it==PeerSyncState.SAME}->R.string.knowledge_state_same
    states.all{it.done}->R.string.knowledge_synchronized
    states.any{it.done}->R.string.knowledge_partly
    else->R.string.knowledge_state_none
}
@Composable internal fun rememberKnowledgeCapability():Boolean{
    val context=LocalContext.current.applicationContext
    val present by produceState(false){value=withContext(Dispatchers.IO){runCatching{discoverKnowledgeCapabilities(context).isNotEmpty()}.getOrDefault(false)}}
    return present
}
private fun startText(result:SyncStart):Int?=when(result){
    SyncStart.PLANNED->null
    SyncStart.NO_METADATA->R.string.knowledge_no_metadata
    SyncStart.UNAVAILABLE->R.string.knowledge_unavailable
    SyncStart.NO_DEVICE->R.string.knowledge_no_device
    SyncStart.SETUP->R.string.knowledge_setup_message
    SyncStart.INCOMPATIBLE->R.string.knowledge_incompatible
    SyncStart.DEFERRED->R.string.knowledge_deferred
}

/** Row in the bundle details. Hidden without an installed capability: Core is complete on its own. */
@Composable internal fun KnowledgeSyncRow(media:Media,members:List<Media>,request:Int=0){
    val context=LocalContext.current.applicationContext
    var devices by remember{mutableStateOf<KnowledgeDevices?>(null)}
    var open by rememberSaveable(media.source,media.id){mutableStateOf(false)}
    var starts by rememberSaveable(media.source,media.id){mutableIntStateOf(0)}
    LaunchedEffect(open){devices=KnowledgeSync.devices(context)}
    LaunchedEffect(request){if(request>0){open=true;starts++}}
    val known=devices
    val dao=remember(context){MetadataCacheDb.get(context).knowledge()}
    val all=remember(media,members){(listOf(media)+members).distinctBy{it.source to it.id}.take(200)}
    val requests by remember(all){dao.watchRequests(media.kind.name,all.map{it.source}.distinct(),all.map{it.id})}.collectAsState(emptyList())
    val latest=requests.firstOrNull{r->all.any{it.source==r.source && it.id==r.id}}
    val peers by remember(latest?.ref){latest?.let{dao.watchPeers(it.ref)} ?: flowOf(emptyList())}.collectAsState(emptyList())
    val knowledge by produceState<BundleKnowledge?>(null){value=withContext(Dispatchers.IO){runCatching{BundleKnowledge.open(context)}.getOrNull()}}
    val keys=remember(all,knowledge){knowledge?.let{k->all.map{k.itemKey(MetadataFilterIdentity.from(it))}}.orEmpty()}
    val conflicts by remember(keys){if(keys.isEmpty())flowOf(emptyList()) else dao.watchConflicts(keys)}.collectAsState(emptyList())
    if(!open && conflicts.isEmpty() && (known==null || known.access==KnowledgeAccess.ABSENT))return
    val states=peers.mapNotNull{runCatching{PeerSyncState.valueOf(it.state)}.getOrNull()}
    val subtitle=when{
        conflicts.isNotEmpty()->stringResource(R.string.knowledge_state_attention)
        bundleSyncText(states)!=null->stringResource(bundleSyncText(states)!!)
        latest?.state=="PLANNED"->stringResource(R.string.knowledge_state_planned)
        known?.access==KnowledgeAccess.READY && known.devices.isEmpty()->stringResource(R.string.knowledge_no_device)
        known?.access==KnowledgeAccess.READY->pluralStringResource(R.plurals.knowledge_devices,known.devices.size,known.devices.size)
        else->stringResource(R.string.knowledge_setup_needed)
    }
    HorizontalDivider()
    Row(Modifier.fillMaxWidth().heightIn(min=56.dp).clickable{open=true;if(known?.access==KnowledgeAccess.READY && conflicts.isEmpty())starts++}
        .testTag("knowledge-sync").padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Icon(Icons.Default.Hub,null,tint=MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)){
            Text(stringResource(R.string.knowledge_action),style=MaterialTheme.typography.titleMedium)
            Text(subtitle,style=MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.Default.KeyboardArrowRight,null)
    }
    if(open)KnowledgeSyncDialog(media,starts,known,peers,conflicts,knowledge){open=false}
}

@Composable private fun KnowledgeSyncDialog(media:Media,starts:Int,known:KnowledgeDevices?,peers:List<KnowledgePeerRow>,
    conflicts:List<KnowledgeDecisionRow>,knowledge:BundleKnowledge?,onClose:()->Unit){
    val context=LocalContext.current.applicationContext
    val scope=rememberCoroutineScope()
    var handled by rememberSaveable(media.source,media.id){mutableIntStateOf(0)}
    var message by remember{mutableStateOf<Int?>(null)}
    var setup by remember{mutableStateOf(false)}
    var choosing by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    val picked=remember{mutableStateListOf<String>()}
    fun launchSync(targets:Set<String>){
        if(busy)return
        busy=true;message=null
        scope.launch{
            try{message=startText(KnowledgeSync.start(context,media.kind.name,media.source,media.id,targets))}
            catch(e:CancellationException){throw e}
            catch(_:Exception){message=R.string.knowledge_deferred}
            finally{busy=false}
        }
    }
    LaunchedEffect(starts){if(starts>handled){handled=starts;launchSync(emptySet())}}
    AlertDialog(onDismissRequest=onClose,title={Column{
        Text(stringResource(R.string.knowledge_title))
        Text(media.displayTitle()+(media.identity().year?.let{" ($it)"} ?: ""),style=MaterialTheme.typography.bodyMedium)
    }},text={
        Column(Modifier.verticalScroll(rememberScrollState()).testTag("knowledge-sync-panel"),verticalArrangement=Arrangement.spacedBy(10.dp)){
            conflicts.mapNotNull{knowledge?.conflict(it)}.forEach{c->
                Text(stringResource(R.string.knowledge_conflict),style=MaterialTheme.typography.titleSmall)
                Text(c.identity.title+" ("+c.year+")",style=MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    OutlinedButton(onClick={scope.launch(Dispatchers.IO){runCatching{knowledge?.keepLocal(c)}}}){Text(stringResource(R.string.knowledge_keep))}
                    TextButton(onClick={scope.launch(Dispatchers.IO){runCatching{knowledge?.useReceived(c)}}}){Text(stringResource(R.string.knowledge_use))}
                }
                HorizontalDivider()
            }
            peers.forEach{p->
                val state=runCatching{PeerSyncState.valueOf(p.state)}.getOrDefault(PeerSyncState.FAILED)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    Icon(when{state.done->Icons.Default.CheckCircle;state.pending->Icons.Default.Schedule;else->Icons.Default.Info},null,
                        tint=if(state.done)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    Column{Text(p.label,style=MaterialTheme.typography.titleSmall);Text(stringResource(peerStateText(state)),style=MaterialTheme.typography.bodySmall)}
                }
            }
            if(peers.any{it.state==PeerSyncState.WAITING.name})Text(stringResource(R.string.knowledge_waiting_help),style=MaterialTheme.typography.bodySmall)
            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
            message?.let{Text(stringResource(it))}
            if(choosing)known?.devices.orEmpty().forEach{d->
                Row(Modifier.fillMaxWidth().clickable{if(!picked.remove(d.id))picked.add(d.id)},verticalAlignment=Alignment.CenterVertically){
                    Checkbox(checked=d.id in picked,onCheckedChange=null,modifier=Modifier.padding(8.dp));Text(d.label)
                }
            }
            if(known!=null && known.access!=KnowledgeAccess.READY && known.access!=KnowledgeAccess.ABSENT)TextButton(onClick={setup=true}){Text(stringResource(R.string.knowledge_setup))}
            if(known?.access==KnowledgeAccess.READY && known.devices.isNotEmpty())Row{
                TextButton(enabled=!busy && (!choosing || picked.isNotEmpty()),onClick={launchSync(if(choosing)picked.toSet() else emptySet());choosing=false}){Text(stringResource(R.string.knowledge_again))}
                if(known.devices.size>1)TextButton(onClick={picked.clear();choosing=!choosing}){Text(stringResource(R.string.knowledge_choose))}
            }
            Text(stringResource(R.string.knowledge_scope),style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={TextButton(onClick=onClose){Text(stringResource(R.string.knowledge_close))}})
    if(setup)AlertDialog(onDismissRequest={setup=false},title={Text(stringResource(R.string.knowledge_title))},text={
        Column(Modifier.verticalScroll(rememberScrollState())){
            if(LocalProfiles(context).read().active==ProfileContext.LOCAL)KnowledgeCapabilityPanel() else Text(stringResource(R.string.knowledge_owner))
        }
    },confirmButton={TextButton(onClick={setup=false;onClose()}){Text(stringResource(R.string.knowledge_close))}})
}
