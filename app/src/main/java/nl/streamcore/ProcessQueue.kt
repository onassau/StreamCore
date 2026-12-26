package nl.streamcore

import android.content.Context
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt

internal data class QueueSnapshot(val detail:Boolean=false,val visible:Int=0,val ahead:Int=0,
    val viewportActive:Int?=null,val buckets:List<IdentityQueueCount> = emptyList(),
    val identityActive:PendingIdentity?=null)
internal object ProcessQueueState{
    val state=MutableStateFlow(QueueSnapshot())
    fun detail(active:Boolean)=state.update{it.copy(detail=active)}
    fun viewport(visible:Int,ahead:Int)=state.update{it.copy(visible=visible,ahead=ahead)}
    fun viewportActive(priority:Int?)=state.update{it.copy(viewportActive=priority)}
    fun identityCounts(counts:List<IdentityQueueCount>)=state.update{it.copy(buckets=counts)}
    fun identityActive(task:PendingIdentity?)=state.update{it.copy(identityActive=task)}
}
internal data class QueueAction(val id:String,val label:String,val count:Int?,val active:Boolean)
internal fun bucketPriority(kind:String,priority:Int,current:String)=when{
    priority>=2->0
    priority==1->1
    current.isNotBlank() && kind!=current->4
    kind==current->3
    else->4
}
/** Counts are the actual bounded pending windows, never an estimate of all unvisited titles. */
internal fun queueActions(data:QueueSnapshot,level:Int,current:String,importCount:Int?,preview:Boolean=false,history:Set<String> = emptySet()):List<QueueAction>{
    if(level==0)return emptyList()
    val counts=data.buckets.groupBy{bucketPriority(it.kind,it.priority,current)}.mapValues{(_,rows)->rows.sumOf{it.count}}
    val running=data.identityActive?.let{bucketPriority(it.kind,it.priority,current)}
    return buildList{
        val zero=(counts[0] ?: 0)+if(data.detail && running!=0)1 else 0
        if(preview || "P0" in history || zero>0 || data.detail || running==0)add(QueueAction("P0",tr("Details"),zero,data.detail || running==0))
        val one=data.visible+(counts[1] ?: 0)
        if(level>=2 && (preview || "P1" in history || data.viewportActive==1 || running==1 || one>0))
            add(QueueAction("P1",tr("In beeld"),one,data.viewportActive==1 || running==1))
        if(level>=3 && (preview || "P2" in history || data.ahead>0 || data.viewportActive==2))
            add(QueueAction("P2",tr("Vooruit"),data.ahead,data.viewportActive==2))
        if(level>=4){
            if(level>=5 && (importCount!=null || "sync" in history))add(QueueAction("sync",tr("Sync"),importCount ?: 0,importCount!=null))
            for(p in 3..minOf(4,level-1)){
                val count=counts[p] ?: 0
                if(preview || "P$p" in history || count>0 || running==p)add(QueueAction("P$p",if(p==3)tr("Categorie") else tr("Overig"),count,running==p))
            }
        }
    }
}

internal object ProcessQueuePreference{
    val revision=MutableStateFlow(0)
    private fun prefs(context:Context)=context.getSharedPreferences("process_queue",Context.MODE_PRIVATE)
    fun read(context:Context)=prefs(context).let{p->p.getInt("priority_level",when(p.getInt("level",2)){0->0;1->2;2->3;else->5}).coerceIn(0,5)}
    fun priorities(context:Context)=prefs(context).getStringSet("terminal_priorities",emptySet()).orEmpty().toSet()
    fun priorities(context:Context,value:Set<String>){prefs(context).edit().putStringSet("terminal_priorities",value).apply();revision.update{it+1}}
    fun transparency(context:Context)=prefs(context).getFloat("terminal_opacity",1f/3f).coerceIn(0f,1f)
    fun transparency(context:Context,value:Float){prefs(context).edit().putFloat("terminal_opacity",value.coerceIn(0f,1f)).apply();revision.update{it+1}}
    fun write(context:Context,value:Int){prefs(context).edit().putInt("priority_level",value.coerceIn(0,5)).apply();revision.update{it+1}}
}
private val processLabels get()=listOf(tr("Uit"),"P0 · Details",tr("P1 · In beeld"),tr("P2 · Vooruit"),tr("P3 · Categorie"),tr("P4 · Alles"))
/** Presentation only: which work the process bar shows and how strongly it covers the screen. */
@Composable internal fun ProcessDisplaySettings(progress:List<ImportProgress> = emptyList(),importing:Boolean=false){
    val context=LocalContext.current
    val revision by ProcessQueuePreference.revision.collectAsState()
    val level=remember(revision){ProcessQueuePreference.read(context)}
    Text(processLabels[level],style=MaterialTheme.typography.titleSmall)
    Slider(value=level.toFloat(),onValueChange={v->val next=v.roundToInt();if(next!=level)ProcessQueuePreference.write(context,next)},
        valueRange=0f..5f,steps=4)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){(0..5).forEach{Text(if(it==0)tr("Uit") else "P"+(it-1),style=MaterialTheme.typography.labelSmall)}}
    Text(when(level){
        0->tr("Geen procesindicatoren.")
        1->tr("Alleen actieve detailopdrachten.")
        2->tr("Ook de wachtrij van zichtbare kaarten.")
        3->tr("Ook de volgende geladen kaarten.")
        4->tr("Ook de rest van de huidige categorie.")
        else->tr("Ook synchronisatie en resterende titelgroepen in de overige catalogus.")
    },style=MaterialTheme.typography.bodySmall)
    Text(tr("De slider verandert alleen de weergave. Alle niveaus blijven hieronder inspecteerbaar."),style=MaterialTheme.typography.bodySmall)
    val snapshot by ProcessQueueState.state.collectAsState()
    val all=queueActions(snapshot,5,IdentityBackground.activeKind,null,preview=true)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){all.forEach{Text(it.id+" · "+(it.count ?: 1),style=MaterialTheme.typography.labelSmall)}}
    val selected=remember(revision){ProcessQueuePreference.priorities(context)}
    Text(tr("Terminalfilters"),style=MaterialTheme.typography.titleSmall)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
        (0..4).forEach{val id="P$it"; FilterChip(selected=id in selected,onClick={ProcessQueuePreference.priorities(context,if(id in selected)selected-id else selected+id)},label={Text(id)})}
    }
    FilterChip(selected="sync" in selected,onClick={ProcessQueuePreference.priorities(context,if("sync" in selected)selected-"sync" else selected+"sync")},label={Text(tr("Sync"))})
    Text(tr("Terminaldekking"),style=MaterialTheme.typography.titleSmall)
    Slider(value=ProcessQueuePreference.transparency(context),onValueChange={ProcessQueuePreference.transparency(context,it)})
    ProcessQueueBar(progress,importing,preview=true)
}
/** Execution controls: request pace, global pause and per-priority work. */
@Composable internal fun ProcessExecutionSettings(){
    val context=LocalContext.current
    MetadataRateSettings()
    val traffic by MetadataApiTraffic.state.collectAsState()
    Text(traffic?.let{tr("API-pogingen sinds Companion-start: ")+it.attempts+tr(" · Restbudget: ")+(it.remaining?.toString() ?: tr("Onbekend"))+ (it.lastStatus?.let{code->tr(" · HTTP {0}",code)} ?: "")+(if(it.cooldownSeconds>0)tr(" · Afkoeling bij laatste antwoord: ")+it.cooldownSeconds+" s" else "")} ?: tr("API-verbruik: nog geen gegevens van Companion"),style=MaterialTheme.typography.bodySmall)
    val paused by ProcessTrace.executionPaused.collectAsState()
    SettingsToggle(tr("Achtergrondverwerking pauzeren"),paused,ProcessTrace::pause)
    val pausedLevels by PriorityExecution.paused.collectAsState()
    Text(tr("Uitvoering per prioriteit"),style=MaterialTheme.typography.titleSmall)
    Text(tr("P3/P4 alleen geminimaliseerd na 10 minuten zonder P0–P2. Stoppen annuleert actief werk en pauzeert de wachtrij; opgeslagen resultaten blijven behouden."),style=MaterialTheme.typography.bodySmall)
    (0..4).forEach{priority->
        val stopped=priority in pausedLevels
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){
                Text(processLabels[priority+1],style=MaterialTheme.typography.bodyMedium)
                Text(if(stopped)tr("Gepauzeerd") else if(paused)tr("Globaal gepauzeerd") else tr("Ingeschakeld"),style=MaterialTheme.typography.labelSmall)
            }
            TextButton(onClick={PriorityExecution.set(context,priority,!stopped)}){Text(if(stopped)tr("Play") else tr("Pauze"))}
            TextButton(enabled=!stopped,onClick={PriorityExecution.set(context,priority,true)}){Text(tr("Stop"))}
        }
    }
}
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable internal fun ProcessQueueBar(progress:List<ImportProgress>,importing:Boolean,modifier:Modifier=Modifier,preview:Boolean=false,onSettings:(()->Unit)?=null){
    val context=LocalContext.current
    val revision by ProcessQueuePreference.revision.collectAsState()
    val level=remember(revision){ProcessQueuePreference.read(context)}
    val selected=remember(revision){ProcessQueuePreference.priorities(context)}
    val opacity=remember(revision){ProcessQueuePreference.transparency(context)}
    val trace by ProcessTrace.state.collectAsState()
    if(level==0)return
    var sampled by remember{mutableStateOf(QueueSnapshot())}
    LaunchedEffect(Unit){
        while(true){sampled=ProcessQueueState.state.value;delay(600)}
    }
    val importCount=if(importing)progress.filter{it.phase=="running" && it.kind in setOf("MOVIE","SERIES","TV","EPG")}.sumOf{it.count} else null
    val history=(trace.history.map{it.priority}+trace.active.map{it.priority}+trace.plans.values.flatten().map{it.priority}).toSet()
    val actions=queueActions(sampled,level,IdentityBackground.activeKind,importCount,preview,history).map{action->action.copy(active=action.active || trace.active.any{it.priority==action.id})}
    val shown=selected.intersect(actions.map{it.id}.toSet())
    // Keep the last content through the collapse animation, not an empty flashing strip.
    var retained by remember{mutableStateOf(emptyList<QueueAction>())}
    SideEffect{if(actions.isNotEmpty())retained=actions}
    AnimatedVisibility(visible=actions.isNotEmpty(),modifier=modifier.fillMaxWidth(),
        enter=expandVertically(tween(220),expandFrom=Alignment.Bottom)+fadeIn(tween(180)),
        exit=shrinkVertically(tween(250),shrinkTowards=Alignment.Bottom)+fadeOut(tween(200))){
        Column {
        if(shown.isNotEmpty())ProcessTerminal(shown,opacity,{ProcessQueuePreference.transparency(context,it)}){ProcessQueuePreference.priorities(context,emptySet())}
        Surface(color=MaterialTheme.colorScheme.surfaceContainerHigh,tonalElevation=4.dp){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            LazyRow(modifier=Modifier.weight(1f),contentPadding=PaddingValues(horizontal=10.dp,vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                items(actions.ifEmpty{retained},key={it.id}){action->
                    Surface(modifier=Modifier.animateItem(fadeInSpec=tween(220),placementSpec=tween(250),fadeOutSpec=tween(180)).clickable{ProcessQueuePreference.priorities(context,if(action.id in selected)selected-action.id else selected+action.id)},
                        color=if(action.id in selected)MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha=.55f),
                        shape=MaterialTheme.shapes.medium){
                        Column(Modifier.widthIn(min=76.dp).padding(horizontal=8.dp,vertical=5.dp),horizontalAlignment=Alignment.CenterHorizontally){
                            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
                                Icon(when(action.id){"P0"->Icons.Default.Info;"P1"->Icons.Default.Visibility;"P2"->Icons.Default.List;"sync"->Icons.Default.Sync;else->Icons.Default.Storage},
                                    contentDescription=null,modifier=Modifier.size(16.dp))
                                Text(if(action.id=="sync")tr("Sync") else action.id,style=MaterialTheme.typography.labelMedium)
                            }
                            Text(action.label+(action.count?.let{" · $it"} ?: ""),style=MaterialTheme.typography.labelSmall,maxLines=1)
                            if(action.active)LinearProgressIndicator(Modifier.width(50.dp).height(2.dp))
                            else Spacer(Modifier.height(2.dp))
                        }
                    }
                }
            }
            if(onSettings!=null)IconButton(onClick=onSettings){Icon(Icons.Default.MoreVert,tr("Processen & resources queue instellen"))}
            }
        }
    }
    }
}
