package nl.streamcore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable internal fun ProcessTerminal(priority:String,onClose:()->Unit){
    val live by ProcessTrace.state.collectAsState()
    val executionPaused by ProcessTrace.executionPaused.collectAsState()
    var viewPaused by remember(priority){mutableStateOf(false)}
    var shown by remember(priority){mutableStateOf(live)}
    var now by remember{mutableLongStateOf(System.currentTimeMillis())}
    LaunchedEffect(live,viewPaused){if(!viewPaused)shown=live}
    LaunchedEffect(viewPaused){while(!viewPaused){now=System.currentTimeMillis();delay(1000)}}
    val previous=shown.previous(priority)
    val active=shown.active.filter{it.priority==priority}
    val next=shown.upcoming(priority)
    Column(Modifier.fillMaxWidth().heightIn(max=420.dp)){
        Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface.copy(alpha=.97f)).padding(horizontal=8.dp),
            verticalAlignment=Alignment.CenterVertically){
            Icon(Icons.Default.Info,null,Modifier.size(18.dp))
            Text(priority+" · Diagnostiek",Modifier.weight(1f).padding(start=4.dp),style=MaterialTheme.typography.labelLarge)
            TerminalControl("Weergave",viewPaused){viewPaused=it}
            TerminalControl("Uitvoering",executionPaused){ProcessTrace.pause(it)}
            IconButton(onClick=onClose,modifier=Modifier.size(36.dp)){Icon(Icons.Default.Close,"Terminal sluiten")}
        }
        Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())){
            previous.forEachIndexed{i,t->TraceRow(t,previous.size-i,now)}
            active.forEach{TraceRow(it,0,now)}
            if(active.isEmpty())Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface.copy(alpha=.97f)).padding(8.dp)){
                Text(if(executionPaused)"Uitvoering gepauzeerd" else "Geen actieve taak",style=MaterialTheme.typography.labelMedium)
            }
            next.forEachIndexed{i,t->TraceRow(t,i+1,now)}
        }
    }
}

@Composable private fun TerminalControl(label:String,paused:Boolean,change:(Boolean)->Unit){
    Column(horizontalAlignment=Alignment.CenterHorizontally){
        Text(label,style=MaterialTheme.typography.labelSmall)
        Row{
            IconButton(onClick={change(false)},enabled=paused,modifier=Modifier.size(32.dp)){Icon(Icons.Default.PlayArrow,label+" hervatten",Modifier.size(18.dp))}
            IconButton(onClick={change(true)},enabled=!paused,modifier=Modifier.size(32.dp)){Icon(Icons.Default.Pause,label+" pauzeren",Modifier.size(18.dp))}
        }
    }
}
@Composable private fun TraceRow(task:TraceTask,distance:Int,now:Long){
    val fade=distance.coerceIn(0,3)/3f
    val scheme=MaterialTheme.colorScheme
    val tint=when(task.result){TraceResult.FAILED->scheme.error;TraceResult.SUCCESS,TraceResult.ACTIVE->scheme.primary;else->scheme.onSurfaceVariant}
    val status=when(task.result){TraceResult.SUCCESS->"✓";TraceResult.FAILED->"×";TraceResult.CANCELLED->"–";TraceResult.ACTIVE->"●";TraceResult.PLANNED->"○"}
    val duration=if(task.started==0L)"" else " · "+((if(task.ended>0L)task.ended else now)-task.started).coerceAtLeast(0L)/1000+" s"
    Row(Modifier.fillMaxWidth().background(scheme.surface.copy(alpha=.97f-.60f*fade)).padding(horizontal=10.dp,vertical=4.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Text(status,color=tint.copy(alpha=1f-.2f*fade),style=MaterialTheme.typography.labelMedium)
        Icon(when(task.type){TraceType.METADATA->Icons.Default.Storage;TraceType.MATCHING->Icons.Default.CompareArrows;TraceType.POSTER->Icons.Default.Image;TraceType.SYNC->Icons.Default.Sync},null,Modifier.size(16.dp),tint=scheme.onSurface.copy(alpha=1f-.2f*fade))
        Column(Modifier.weight(1f)){
            Text(task.title,style=MaterialTheme.typography.labelMedium,maxLines=1,overflow=TextOverflow.Ellipsis,color=scheme.onSurface.copy(alpha=1f-.2f*fade))
            Text(task.type.name+(if(task.phase.isBlank())"" else " · "+task.phase)+duration,style=MaterialTheme.typography.labelSmall,maxLines=2,overflow=TextOverflow.Ellipsis,color=tint.copy(alpha=1f-.2f*fade))
        }
    }
}
