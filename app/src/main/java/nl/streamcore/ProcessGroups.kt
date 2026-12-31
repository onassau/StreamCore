package nl.streamcore

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The five levels of [PriorityExecution] in the words of who uses the app. */
internal enum class ProcessGroup(val levels:Set<Int>,val blocks:List<String>){
    NOW(setOf(0,1),listOf("P0",PROCESS_ASK,"P1")),
    SOON(setOf(2),listOf("P2",PROCESS_MESH,PROCESS_SYNC,PROCESS_OFFLINE)),
    LATER(setOf(3,4),listOf("P3","P4"));
    val title get()=when(this){NOW->tr("Nu nodig");SOON->tr("Straks");LATER->tr("Op de achtergrond")}
    val note get()=when(this){NOW->tr("Waar je nu naar kijkt of op wacht.");SOON->tr("Begint zodra \"Nu nodig\" klaar is.");LATER->tr("Begint als StreamCore 10 minuten op de achtergrond staat.")}
}
@Composable internal fun ProcessGroup.color()=when(this){ProcessGroup.NOW->MaterialTheme.colorScheme.primary;ProcessGroup.SOON->MaterialTheme.colorScheme.secondary;ProcessGroup.LATER->MaterialTheme.colorScheme.outline}
internal fun processGroup(id:String)=ProcessGroup.entries.first{id in it.blocks}
/** The stored level is from the time of the numbers: 1 and 2 were P0 and P1, 3 was P2, and 4 and 5 were the rest. */
internal fun shownGroups(level:Int)=ProcessGroup.entries.take(when{level<=0->0;level<=2->1;level==3->2;else->3})
internal fun groupLevel(count:Int)=listOf(0,2,3,5)[count.coerceIn(0,3)]

internal enum class GroupState{ OFF, PARTLY, PAUSED, BUSY, WAITING, REST }
internal fun groupState(group:ProcessGroup,paused:Set<Int>,all:Boolean,actions:List<QueueAction>):GroupState{
    val mine=actions.filter{it.group==group}
    return when{
        paused.containsAll(group.levels)->GroupState.OFF
        all->GroupState.PAUSED
        mine.any{it.active}->GroupState.BUSY
        group.levels.any{it in paused}->GroupState.PARTLY
        mine.any{it.count>0}->GroupState.WAITING
        else->GroupState.REST
    }
}

@Composable internal fun ProcessGroupSettings(){
    val context=LocalContext.current
    val off by PriorityExecution.paused.collectAsState();val all by ProcessTrace.executionPaused.collectAsState()
    val trace by ProcessTrace.state.collectAsState();val offline by OfflineShelf.state.collectAsState()
    var snapshot by remember{mutableStateOf(ProcessQueueState.state.value)}
    LaunchedEffect(Unit){while(true){snapshot=ProcessQueueState.state.value;delay(600)}}
    val linked by produceState(false){value=withContext(Dispatchers.IO){runCatching{KnowledgeSelection(context).read()}.getOrNull()!=null}}
    val actions=queueActions(snapshot,5,IdentityBackground.activeKind,null,preview=true,history=processOrder.toSet(),running=trace.active.groupingBy{it.priority}.eachCount())
    Text(tr("Wat StreamCore voor je doet"),style=MaterialTheme.typography.titleSmall)
    for(group in ProcessGroup.entries){
        val state=groupState(group,off,all,actions);val on=state!=GroupState.OFF
        var open by rememberSaveable(group.name){mutableStateOf(false)}
        Surface(Modifier.fillMaxWidth().testTag("process-group:"+group.name),shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surfaceContainer){
            Column(Modifier.padding(start=14.dp,end=12.dp,top=8.dp,bottom=8.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Row(Modifier.weight(1f).clickable{open=!open}.padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
                        Box(Modifier.size(9.dp).background(if(on)group.color() else MaterialTheme.colorScheme.outlineVariant,CircleShape))
                        Column(Modifier.weight(1f).padding(horizontal=12.dp)){
                            Text(group.title,style=MaterialTheme.typography.titleSmall)
                            Text(when(state){GroupState.OFF->tr("Uit");GroupState.PARTLY->tr("Deels uit");GroupState.PAUSED->tr("Gepauzeerd");GroupState.BUSY->tr("Bezig");GroupState.WAITING->tr("Wacht");GroupState.REST->tr("Niets te doen")},
                                style=MaterialTheme.typography.labelMedium,color=if(state==GroupState.BUSY)group.color() else MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(if(group==ProcessGroup.NOW && !on)tr("Details en posters blijven leeg zolang dit uit staat.") else group.note,style=MaterialTheme.typography.bodySmall,
                                color=if(group==ProcessGroup.NOW && !on)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(if(open)Icons.Default.ExpandLess else Icons.Default.ExpandMore,if(open)tr("Taken verbergen") else tr("Taken tonen"),tint=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(10.dp))
                    val title=group.title
                    // Switching off cancels what runs; what was found already stays.
                    Switch(on,{value->group.levels.forEach{PriorityExecution.set(context,it,!value)}},Modifier.semantics{contentDescription=title})
                }
                AnimatedVisibility(open){Column(Modifier.padding(start=21.dp,top=4.dp,bottom=4.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    for(id in group.blocks){
                        if((id==PROCESS_ASK || id==PROCESS_MESH) && !linked || id==PROCESS_OFFLINE && !offline.linked)continue
                        val action=actions.firstOrNull{it.id==id}
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            Column(Modifier.weight(1f)){
                                Text(when(id){
                                    "P0"->tr("Details van een titel die je opent");PROCESS_ASK->tr("Kijkverzoeken aan een ander toestel");"P1"->tr("Posters en informatie in beeld")
                                    "P2"->tr("Volgende posters alvast ophalen");PROCESS_MESH->tr("Uitwisselen met je andere toestellen");PROCESS_SYNC->tr("Bronnen en tv-gids verversen");PROCESS_OFFLINE->tr("Films en afleveringen klaarzetten")
                                    "P3"->tr("Rest van deze categorie");else->tr("Rest van je catalogus")
                                },style=MaterialTheme.typography.bodyMedium)
                                // The switch does not reach these: they have their own place, or somebody asked for them.
                                when(id){PROCESS_ASK->tr("Gaat altijd door");PROCESS_MESH->tr("Uit: alleen wat je zelf verstuurt");PROCESS_SYNC->tr("Regel je bij Bronnen");PROCESS_OFFLINE->tr("Regel je bij Bibliotheek, Offline");else->null}
                                    ?.let{Text(it,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                            }
                            Text(if(group.levels.any{id=="P$it" && it in off})tr("Uit") else if(action==null || action.count==0)(if(action?.active==true)tr("Bezig") else "–") else action.detail,
                                Modifier.padding(start=8.dp),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }}
            }
        }
    }
}
