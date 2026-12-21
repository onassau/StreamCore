package nl.streamcore

import android.content.Context
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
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
private fun bucketPriority(kind:String,priority:Int,current:String)=when{
    priority>=2->0
    priority==1->1
    kind==current->3
    else->4
}
/** Counts are the actual bounded pending windows, never an estimate of all unvisited titles. */
internal fun queueActions(data:QueueSnapshot,level:Int,current:String,importCount:Int?):List<QueueAction>{
    if(level==0)return emptyList()
    val counts=data.buckets.groupBy{bucketPriority(it.kind,it.priority,current)}.mapValues{(_,rows)->rows.sumOf{it.count}}
    val running=data.identityActive?.let{bucketPriority(it.kind,it.priority,current)}
    return buildList{
        if(data.detail || running==0)add(QueueAction("P0","Details",null,true))
        val one=data.visible+(counts[1] ?: 0)
        if(level>=2 && (data.viewportActive==1 || running==1 || one>0))
            add(QueueAction("P1","In beeld",one,data.viewportActive==1 || running==1))
        if(level>=3 && (data.ahead>0 || data.viewportActive==2))
            add(QueueAction("P2","Vooruit",data.ahead,data.viewportActive==2))
        if(level>=4){
            if(level>=5 && importCount!=null)add(QueueAction("sync","Sync",importCount,true))
            for(p in 3..minOf(4,level-1)){
                val count=counts[p] ?: 0
                if(count>0 || running==p)add(QueueAction("P$p",if(p==3)"Categorie" else "Overig",count,running==p))
            }
        }
    }
}

private object ProcessQueuePreference{
    val revision=MutableStateFlow(0)
    private fun prefs(context:Context)=context.getSharedPreferences("process_queue",Context.MODE_PRIVATE)
    fun read(context:Context)=prefs(context).let{p->p.getInt("priority_level",when(p.getInt("level",2)){0->0;1->2;2->3;else->5}).coerceIn(0,5)}
    fun write(context:Context,value:Int){prefs(context).edit().putInt("priority_level",value.coerceIn(0,5)).apply();revision.update{it+1}}
}
@Composable internal fun ProcessQueueSettings(){
    val context=LocalContext.current
    val revision by ProcessQueuePreference.revision.collectAsState()
    val level=remember(revision){ProcessQueuePreference.read(context)}
    val labels=listOf("Uit","P0 · Details","P1 · In beeld","P2 · Vooruit","P3 · Categorie","P4 · Alles")
    Text(labels[level],style=MaterialTheme.typography.titleSmall)
    Slider(value=level.toFloat(),onValueChange={v->val next=v.roundToInt();if(next!=level)ProcessQueuePreference.write(context,next)},
        valueRange=0f..5f,steps=4)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){(0..5).forEach{Text(if(it==0)"Uit" else "P"+(it-1),style=MaterialTheme.typography.labelSmall)}}
    Text(when(level){
        0->"Geen procesindicatoren."
        1->"Alleen actieve detailopdrachten."
        2->"Ook de wachtrij van zichtbare kaarten."
        3->"Ook de volgende geladen kaarten."
        4->"Ook de rest van de huidige categorie."
        else->"Ook synchronisatie en resterende titelgroepen in de overige catalogus."
    },style=MaterialTheme.typography.bodySmall)
    Text("Verandert alleen de weergave, niet de verwerking. Aantallen zijn concrete wachtrijen of ingelezen items; een onbekend importtotaal blijft onbepaald.",style=MaterialTheme.typography.bodySmall)
}
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable internal fun ProcessQueueBar(progress:List<ImportProgress>,importing:Boolean,modifier:Modifier=Modifier,onSettings:()->Unit={}){
    val context=LocalContext.current
    val revision by ProcessQueuePreference.revision.collectAsState()
    val level=remember(revision){ProcessQueuePreference.read(context)}
    if(level==0)return
    var sampled by remember{mutableStateOf(QueueSnapshot())}
    LaunchedEffect(Unit){
        while(true){sampled=ProcessQueueState.state.value;delay(600)}
    }
    val importCount=if(importing)progress.filter{it.phase=="running" && it.kind in setOf("MOVIE","SERIES","TV","EPG")}.sumOf{it.count} else null
    val actions=queueActions(sampled,level,IdentityBackground.activeKind,importCount)
    // Keep the last content through the collapse animation, not an empty flashing strip.
    var retained by remember{mutableStateOf(emptyList<QueueAction>())}
    SideEffect{if(actions.isNotEmpty())retained=actions}
    AnimatedVisibility(visible=actions.isNotEmpty(),modifier=modifier.fillMaxWidth(),
        enter=expandVertically(tween(220),expandFrom=Alignment.Bottom)+fadeIn(tween(180)),
        exit=shrinkVertically(tween(250),shrinkTowards=Alignment.Bottom)+fadeOut(tween(200))){
        Surface(color=MaterialTheme.colorScheme.surfaceContainerHigh,tonalElevation=4.dp){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            LazyRow(modifier=Modifier.weight(1f),contentPadding=PaddingValues(horizontal=10.dp,vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                items(actions.ifEmpty{retained},key={it.id}){action->
                    Surface(modifier=Modifier.animateItem(fadeInSpec=tween(220),placementSpec=tween(250),fadeOutSpec=tween(180)),
                        color=if(action.active)MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        shape=MaterialTheme.shapes.medium){
                        Column(Modifier.widthIn(min=76.dp).padding(horizontal=8.dp,vertical=5.dp),horizontalAlignment=Alignment.CenterHorizontally){
                            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
                                Icon(when(action.id){"P0"->Icons.Default.Info;"P1"->Icons.Default.Visibility;"P2"->Icons.Default.List;"sync"->Icons.Default.Sync;else->Icons.Default.Storage},
                                    contentDescription=null,modifier=Modifier.size(16.dp))
                                Text(if(action.id=="sync")"Sync" else action.id,style=MaterialTheme.typography.labelMedium)
                            }
                            Text(action.label+(action.count?.let{" · $it"} ?: ""),style=MaterialTheme.typography.labelSmall,maxLines=1)
                            if(action.active)LinearProgressIndicator(Modifier.width(50.dp).height(2.dp))
                            else Spacer(Modifier.height(2.dp))
                        }
                    }
                }
            }
            IconButton(onClick=onSettings){Icon(Icons.Default.MoreVert,"Processen & resources queue instellen")}
            }
        }
    }
}
