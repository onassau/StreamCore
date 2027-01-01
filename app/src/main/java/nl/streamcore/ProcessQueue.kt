package nl.streamcore

import android.content.Context
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

internal data class QueueSnapshot(val detail:Boolean=false,val visible:Int=0,val ahead:Int=0,
    val viewportActive:Int?=null,val buckets:List<IdentityQueueCount> = emptyList(),
    val identityActive:PendingIdentity?=null,val asks:Int=0,val askDevice:String="",val shared:Int=0,val keeping:Int=0,val kept:Int?=null,val collections:Int=0,val collectionsVisible:Int=0)

/** Questions to another device, such as "Watch here?". Somebody waits for them. */
internal const val PROCESS_ASK="ask"
/** Metadata, places and wishes that travel between devices in the background. */
internal const val PROCESS_MESH="mesh"
internal const val PROCESS_SYNC="sync"
/** Titles that are being stored on this device. */
internal const val PROCESS_OFFLINE="offline"
/** Every block of the bar, in the order in which it stands there. */
internal val processOrder=listOf("P0",PROCESS_ASK,"P1","P2",PROCESS_MESH,PROCESS_SYNC,PROCESS_OFFLINE,"P3","P4")
/** Plain words everywhere; the numbers are only for who reads the terminal. */
internal fun processLabel(id:String)=when(id){
    "P0"->tr("Details");PROCESS_ASK->tr("Kijkverzoek");"P1"->tr("In beeld")
    "P2"->tr("Vooruit");PROCESS_MESH->tr("Toestellen");PROCESS_SYNC->tr("Bronnen");PROCESS_OFFLINE->tr("Klaarzetten")
    "P3"->tr("Categorie");"P4"->tr("Catalogus");else->id
}
internal fun processName(id:String)=if(id.startsWith("P"))id else processLabel(id)
internal object ProcessQueueState{
    val state=MutableStateFlow(QueueSnapshot())
    fun detail(active:Boolean)=state.update{it.copy(detail=active)}
    fun viewport(visible:Int,ahead:Int)=state.update{it.copy(visible=visible,ahead=ahead)}
    fun viewportActive(priority:Int?)=state.update{it.copy(viewportActive=priority)}
    fun identityCounts(counts:List<IdentityQueueCount>)=state.update{it.copy(buckets=counts)}
    fun mesh(asks:Int,device:String,shared:Int)=state.update{it.copy(asks=asks,askDevice=device,shared=shared)}
    fun keeping(count:Int,percent:Int?)=state.update{it.copy(keeping=count,kept=percent)}
    /** Films of the collections in the overview that still have to be looked up. */
    private val collectionWindows=mutableMapOf<Any,Pair<Int,Int>>()
    @Synchronized fun collections(owner:Any,visible:Int,ahead:Int){
        if(visible==0 && ahead==0)collectionWindows.remove(owner) else collectionWindows[owner]=visible to ahead
        state.update{it.copy(collectionsVisible=collectionWindows.values.sumOf{v->v.first},collections=collectionWindows.values.sumOf{v->v.second})}
    }
    fun identityActive(task:PendingIdentity?)=state.update{it.copy(identityActive=task)}
}
internal data class QueueAction(val id:String,val count:Int,val active:Boolean,val detail:String=count.toString()){val group get()=processGroup(id)}
internal fun bucketPriority(kind:String,priority:Int,current:String)=when{
    priority>=2->0
    priority==1->1
    // Was on screen a moment ago.
    priority<0->2
    current.isNotBlank() && kind!=current->4
    kind==current->3
    else->4
}
/** Counts are the actual bounded pending windows, never an estimate of all unvisited titles. */
internal fun queueActions(data:QueueSnapshot,level:Int,current:String,importCount:Int?,preview:Boolean=false,history:Set<String> = emptySet(),running:Map<String,Int> = emptyMap()):List<QueueAction>{
    val groups=shownGroups(level)
    val counts=data.buckets.groupBy{bucketPriority(it.kind,it.priority,current)}.mapValues{(_,rows)->rows.sumOf{it.count}}
    val identity=data.identityActive?.let{bucketPriority(it.kind,it.priority,current)}
    // A message that arrives here is not in the list of what this device sends.
    fun work(id:String,waiting:Int)=maxOf(waiting,running[id] ?: 0)
    fun action(id:String):QueueAction?{
        val used=preview || id in history
        fun titles(level:Int,count:Int,active:Boolean)=QueueAction(id,count,active || identity==level || id in running).takeIf{used || it.active || count>0}
        return when(id){
            "P0"->titles(0,(counts[0] ?: 0)+(if(data.detail && identity!=0)1 else 0),data.detail)
            "P1"->titles(1,data.visible+data.collectionsVisible+(counts[1] ?: 0),data.viewportActive==1)
            "P2"->titles(2,data.ahead+data.collections+(counts[2] ?: 0),data.viewportActive==2)
            "P3"->titles(3,counts[3] ?: 0,false)
            "P4"->titles(4,counts[4] ?: 0,false)
            PROCESS_ASK->work(id,data.asks).let{n->QueueAction(id,n,id in running,if(n==1 && data.askDevice.isNotBlank())data.askDevice else "$n")}.takeIf{it.count>0 || id in history}
            // What waits for a device that is away is no work: it is counted, but does not bring the block up.
            PROCESS_MESH->QueueAction(id,work(id,data.shared),id in running).takeIf{it.active || id in history}
            PROCESS_SYNC->QueueAction(id,importCount ?: 0,importCount!=null || id in running).takeIf{it.active || id in history}
            PROCESS_OFFLINE->work(id,data.keeping).let{n->QueueAction(id,n,true,listOfNotNull("$n".takeIf{n>1 || data.kept==null},data.kept?.let{"$it%"}).joinToString(" · "))}.takeIf{id in running}
            else->null
        }
    }
    return processOrder.filter{processGroup(it) in groups}.mapNotNull(::action)
}

internal object ProcessQueuePreference{
    val revision=MutableStateFlow(0)
    private fun prefs(context:Context)=context.getSharedPreferences("process_queue",Context.MODE_PRIVATE)
    fun read(context:Context)=prefs(context).let{p->p.getInt("priority_level",when(p.getInt("level",2)){0->0;1->2;2->3;else->5}).coerceIn(0,5)}
    fun priorities(context:Context)=prefs(context).getStringSet("terminal_priorities",emptySet()).orEmpty().toSet()
    fun priorities(context:Context,value:Set<String>){prefs(context).edit().putStringSet("terminal_priorities",value).apply();revision.update{it+1}}
    fun transparency(context:Context)=prefs(context).getFloat("terminal_opacity",1f/3f).coerceIn(0f,1f)
    fun transparency(context:Context,value:Float){prefs(context).edit().putFloat("terminal_opacity",value.coerceIn(0f,1f)).apply();revision.update{it+1}}
    fun scale(context:Context)=prefs(context).getFloat("bar_text_scale",.5f).coerceIn(.5f,1f)
    fun scale(context:Context,value:Float){prefs(context).edit().putFloat("bar_text_scale",value.coerceIn(.5f,1f)).apply();revision.update{it+1}}
    fun write(context:Context,value:Int){
        val p=prefs(context);val current=read(context);val next=value.coerceIn(0,5)
        p.edit().apply{if(next==0 && current>0)putInt("last_visible_level",current);putInt("priority_level",next)}.apply()
        revision.update{it+1}
    }
    fun restore(context:Context){if(read(context)==0)write(context,prefs(context).getInt("last_visible_level",3).coerceIn(1,5))}
}
/** Presentation only: which work the process bar shows and how strongly it covers the screen. */
@Composable internal fun ProcessDisplaySettings(progress:List<ImportProgress> = emptyList(),importing:Boolean=false){
    val context=LocalContext.current
    val revision by ProcessQueuePreference.revision.collectAsState()
    val level=remember(revision){ProcessQueuePreference.read(context)}
    val chosen=shownGroups(level).size
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()){
        listOf(tr("Uit"),tr("Nu nodig"),tr("+ Straks"),tr("Alles")).forEachIndexed{i,label->
            SegmentedButton(selected=chosen==i,onClick={ProcessQueuePreference.write(context,groupLevel(i))},shape=SegmentedButtonDefaults.itemShape(i,4),icon={}){Text(label,style=MaterialTheme.typography.labelMedium,maxLines=1)}
        }
    }
    Text(when(chosen){
        0->tr("Geen procesbalk.")
        1->tr("Waar je nu naar kijkt of op wacht: details, wat in beeld is en verzoeken aan een ander toestel.")
        2->tr("Ook wat daarna komt: de volgende posters, je andere toestellen, je bronnen en wat je klaarzet.")
        else->tr("Ook de rest van de categorie en je catalogus, op de achtergrond.")
    },style=MaterialTheme.typography.bodySmall)
    Text(tr("Dit verandert alleen wat je ziet, niet wat StreamCore doet."),style=MaterialTheme.typography.bodySmall)
    val selected=remember(revision){ProcessQueuePreference.priorities(context)}
    val scale=remember(revision){ProcessQueuePreference.scale(context)}
    Text(tr("Lettergrootte procesbalk")+" · "+(scale*100).toInt()+"%",style=MaterialTheme.typography.titleSmall)
    Slider(value=scale,onValueChange={ProcessQueuePreference.scale(context,it)},valueRange=.5f..1f,steps=4)
    Text(tr("Terminalfilters"),style=MaterialTheme.typography.titleSmall)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
        (0..4).forEach{val id="P$it"; FilterChip(selected=id in selected,onClick={ProcessQueuePreference.priorities(context,if(id in selected)selected-id else selected+id)},label={Text(id)})}
    }
    // Only what can occur here: without the add-on nothing tells about it.
    val offline by OfflineShelf.state.collectAsState()
    val linked by produceState(false){value=withContext(Dispatchers.IO){runCatching{KnowledgeSelection(context).read()}.getOrNull()!=null}}
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)){
        processOrder.filter{id->!id.startsWith("P") && (id==PROCESS_SYNC || id in selected || if(id==PROCESS_OFFLINE)offline.linked else linked)}.forEach{id->
            FilterChip(selected=id in selected,onClick={ProcessQueuePreference.priorities(context,if(id in selected)selected-id else selected+id)},label={Text(processName(id))})
        }
    }
    Text(tr("Terminaldekking"),style=MaterialTheme.typography.titleSmall)
    Slider(value=ProcessQueuePreference.transparency(context),onValueChange={ProcessQueuePreference.transparency(context,it)})
    ProcessQueueBar(progress,importing,preview=true)
}
/** Execution controls: one switch per group, the global pause and the request pace. */
@Composable internal fun ProcessExecutionSettings(){
    val paused by ProcessTrace.executionPaused.collectAsState()
    ProcessGroupSettings()
    SettingsToggle(tr("Alles pauzeren"),paused,ProcessTrace::pause)
    MetadataRateSettings()
    val traffic by MetadataApiTraffic.state.collectAsState()
    Text(traffic?.let{tr("API-pogingen sinds Companion-start: ")+it.attempts+tr(" · Restbudget: ")+(it.remaining?.toString() ?: tr("Onbekend"))+ (it.lastStatus?.let{code->tr(" · HTTP {0}",code)} ?: "")+(if(it.cooldownSeconds>0)tr(" · Afkoeling bij laatste antwoord: ")+it.cooldownSeconds+" s" else "")} ?: tr("API-verbruik: nog geen gegevens van Companion"),style=MaterialTheme.typography.bodySmall)
}
/** One presentation feeds the reserved strip and the separate (optional) terminal. */
internal data class ProcessPresentation(val level:Int,val actions:List<QueueAction>,val selected:Set<String>,val opacity:Float,val scale:Float){
    val terminalPriorities get()=selected.filterTo(mutableSetOf()){id->
        id in processOrder && processGroup(id) in shownGroups(level) &&
            (id.startsWith("P") || id==PROCESS_SYNC || actions.any{it.id==id})
    }
}
@Composable internal fun rememberProcessPresentation(progress:List<ImportProgress>,importing:Boolean,preview:Boolean=false):ProcessPresentation{
    val context=LocalContext.current
    val revision by ProcessQueuePreference.revision.collectAsState()
    val level=remember(revision){ProcessQueuePreference.read(context)}
    val selected=remember(revision){ProcessQueuePreference.priorities(context)}
    val opacity=remember(revision){ProcessQueuePreference.transparency(context)}
    val scale=remember(revision){ProcessQueuePreference.scale(context)}
    if(level==0)return ProcessPresentation(level,emptyList(),selected,opacity,scale)
    val trace by ProcessTrace.state.collectAsState()
    var sampled by remember{mutableStateOf(ProcessQueueState.state.value)}
    LaunchedEffect(Unit){while(true){sampled=ProcessQueueState.state.value;delay(600)}}
    val importCount=if(importing)progress.filter{it.phase=="running" && it.kind in setOf("MOVIE","SERIES","TV","EPG")}.sumOf{it.count} else null
    val running=trace.active.groupingBy{it.priority}.eachCount()
    val history=(trace.history.map{it.priority}+trace.active.map{it.priority}+trace.plans.values.flatten().map{it.priority}).toSet()
    return ProcessPresentation(level,queueActions(sampled,level,IdentityBackground.activeKind,importCount,preview,history,running),selected,opacity,scale)
}

@Composable internal fun ProcessQueueBar(progress:List<ImportProgress>,importing:Boolean,modifier:Modifier=Modifier,preview:Boolean=false,onSettings:(()->Unit)?=null){
    ProcessQueueStrip(rememberProcessPresentation(progress,importing,preview),modifier,onSettings)
}

/** The strip is a measured layout child. Its height never depends on task counts or the terminal. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable internal fun ProcessQueueStrip(presentation:ProcessPresentation,modifier:Modifier=Modifier,onSettings:(()->Unit)?=null){
    if(presentation.level==0)return
    val context=LocalContext.current
    val actions=presentation.actions
    val selected=presentation.selected
    val label=MaterialTheme.typography.labelSmall.scaled(presentation.scale)
    val detail=MaterialTheme.typography.labelSmall.smaller().scaled(presentation.scale)
    val height=with(LocalDensity.current){maxOf(48.dp,label.lineHeight.toDp()+detail.lineHeight.toDp()+14.dp)}
    val pausedLevels by PriorityExecution.paused.collectAsState()
    var menu by remember{mutableStateOf(false)}
    Surface(modifier.fillMaxWidth().height(height).testTag("process-strip"),color=MaterialTheme.colorScheme.surfaceContainerHigh,tonalElevation=4.dp){
        Row(Modifier.fillMaxSize(),verticalAlignment=Alignment.CenterVertically){
            if(actions.isEmpty()){
                Text(tr("Geen actieve taak"),Modifier.weight(1f).padding(horizontal=10.dp),style=label,maxLines=1,overflow=TextOverflow.Ellipsis)
            }else{
                LazyRow(modifier=Modifier.weight(1f).fillMaxHeight().testTag("process-bar"),contentPadding=PaddingValues(horizontal=6.dp),horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically){
                    items(actions,key={it.id}){action->
                        val off=action.group.levels.any{action.id=="P$it" && it in pausedLevels}
                        Row(Modifier.animateItem(fadeInSpec=tween(220),placementSpec=tween(250),fadeOutSpec=tween(180)),verticalAlignment=Alignment.CenterVertically){
                            val before=actions.getOrNull(actions.indexOf(action)-1)
                            if(before!=null && before.group!=action.group)Box(Modifier.padding(end=4.dp).width(1.dp).height(20.dp).background(MaterialTheme.colorScheme.outlineVariant))
                            Surface(modifier=Modifier.height(height).clickable{ProcessQueuePreference.priorities(context,if(action.id in selected)selected-action.id else selected+action.id)},
                                color=if(action.id in selected)MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha=.55f),
                                shape=MaterialTheme.shapes.medium){
                                Column(Modifier.widthIn(min=52.dp,max=112.dp).padding(horizontal=5.dp,vertical=2.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(3.dp)){
                                        Icon(when(action.id){"P0"->Icons.Default.Info;"P1"->Icons.Default.Visibility;"P2"->Icons.Default.List;PROCESS_ASK->Icons.Default.Cast;PROCESS_MESH->Icons.Default.Devices;PROCESS_SYNC->Icons.Default.Sync;PROCESS_OFFLINE->Icons.Default.Download;else->Icons.Default.Storage},
                                            contentDescription=null,modifier=Modifier.size(12.dp))
                                        Text(processLabel(action.id),style=label,maxLines=1,softWrap=false,overflow=TextOverflow.Ellipsis)
                                    }
                                    Text(if(off)tr("Uit") else action.detail,style=detail,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,softWrap=false,overflow=TextOverflow.Ellipsis)
                                    if(action.active)WorkingLine(Modifier.width(38.dp).height(2.dp),action.group.color())
                                    else Spacer(Modifier.height(2.dp))
                                }
                            }
                        }
                    }
                }
            }
            if(onSettings!=null)Box{
                IconButton(onClick={menu=true}){Icon(Icons.Default.MoreVert,tr("Processen & resources queue instellen"))}
                DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
                    DropdownMenuItem(text={Text(tr("Procesbalk verbergen"))},onClick={menu=false;ProcessQueuePreference.write(context,0)})
                    DropdownMenuItem(text={Text(tr("Procesbalk"))},onClick={menu=false;onSettings()})
                }
            }
        }
    }
}
/** One step below the smallest style of the theme. */
private fun TextStyle.smaller()=copy(fontSize=(fontSize.value-1f).sp,lineHeight=(lineHeight.value-2f).sp)
private fun TextStyle.scaled(scale:Float)=copy(fontSize=(fontSize.value*scale).sp,lineHeight=(lineHeight.value*scale).sp)

/** This is the only layer allowed to cover the page, never the navigation or the strip. */
@Composable internal fun ProcessTerminalOverlay(presentation:ProcessPresentation,modifier:Modifier=Modifier){
    if(presentation.level==0 || presentation.terminalPriorities.isEmpty())return
    val context=LocalContext.current
    Box(modifier.fillMaxWidth()){
        ProcessTerminal(presentation.terminalPriorities,presentation.opacity,{ProcessQueuePreference.transparency(context,it)}){ProcessQueuePreference.priorities(context,emptySet())}
    }
}

/** Full-window pages share one measured layout with an independent terminal overlay. */
@Composable internal fun ProcessDock(presentation:ProcessPresentation,modifier:Modifier=Modifier,shown:Boolean=true,onSettings:(()->Unit)?=null,content:@Composable BoxScope.()->Unit){
    Column(modifier.fillMaxSize()){
        Box(Modifier.weight(1f).fillMaxWidth()){
            content()
            if(shown)ProcessTerminalOverlay(presentation,Modifier.align(Alignment.BottomCenter))
        }
        if(shown)ProcessQueueStrip(presentation,Modifier.helpTopic("process"),onSettings)
    }
}
@Composable internal fun WithProcessBar(vm:MainModel,modifier:Modifier=Modifier,shown:Boolean=true,content:@Composable BoxScope.()->Unit){
    var settings by remember{mutableStateOf(false)}
    val presentation=rememberProcessPresentation(vm.progress,vm.importing)
    ProcessDock(presentation,modifier,shown,{settings=true},content)
    if(settings)ProcessSettingsDialog(vm){settings=false}
}
@Composable internal fun ProcessSettingsDialog(vm:MainModel,close:()->Unit)=AlertDialog(onDismissRequest=close,title={Text(tr("Processen & resources queue"))},
    text={Column(Modifier.verticalScroll(rememberScrollState())){ProcessDisplaySettings(vm.progress,vm.importing);ProcessExecutionSettings()}},
    confirmButton={TextButton(onClick=close){Text(tr("Sluiten"))}})
