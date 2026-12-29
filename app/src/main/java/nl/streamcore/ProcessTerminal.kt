package nl.streamcore

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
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

@Composable internal fun ProcessTerminal(priorities:Set<String>,opacity:Float,onOpacity:(Float)->Unit,onClose:()->Unit){
    val live by ProcessTrace.state.collectAsState()
    val executionPaused by ProcessTrace.executionPaused.collectAsState()
    var viewPaused by remember{mutableStateOf(false)}
    var shown by remember{mutableStateOf(live)}
    var now by remember{mutableLongStateOf(System.currentTimeMillis())}
    LaunchedEffect(live,viewPaused){if(!viewPaused)shown=live}
    LaunchedEffect(viewPaused){while(!viewPaused){now=System.currentTimeMillis();delay(1000)}}
    val previous=shown.previous(priorities)
    val active=shown.active.filter{it.priority in priorities}
    val next=shown.upcoming(priorities)
    Column(Modifier.fillMaxWidth().heightIn(max=420.dp)){
        Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface.copy(alpha=terminalAlpha(opacity,0,false))).padding(horizontal=8.dp),
            verticalAlignment=Alignment.CenterVertically){
            Icon(Icons.Default.Info,null,Modifier.size(18.dp))
            Text((if(priorities.size>2)"${priorities.size} filters" else priorities.sortedBy(processOrder::indexOf).joinToString("+",transform=::processName))+tr(" · Diagnostiek"),Modifier.weight(1f).padding(start=4.dp),style=MaterialTheme.typography.labelLarge,maxLines=2,overflow=TextOverflow.Ellipsis)
            TerminalControl(tr("Weergave"),viewPaused){viewPaused=it}
            TerminalControl(tr("Uitvoering"),executionPaused){ProcessTrace.pause(it)}
            IconButton(onClick=onClose,modifier=Modifier.size(36.dp)){Icon(Icons.Default.Close,tr("Terminal sluiten"))}
        }
        Row(Modifier.weight(1f,fill=false),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())){
            repeat((3-previous.size).coerceAtLeast(0)){i->
                Box(Modifier.fillMaxWidth().height(40.dp).background(MaterialTheme.colorScheme.surface.copy(alpha=terminalAlpha(opacity,3-i,false))))
            }
            previous.forEachIndexed{i,t->TraceRow(t,previous.size-i,now,opacity,priorities.size>1)}
            active.forEach{TraceRow(it,0,now,opacity,priorities.size>1)}
            if(active.isEmpty())Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface.copy(alpha=terminalAlpha(opacity,0,false))).padding(8.dp)){
                Text(if(executionPaused)tr("Uitvoering gepauzeerd") else tr("Geen actieve taak"),style=MaterialTheme.typography.labelMedium)
            }
            next.forEachIndexed{i,t->TraceRow(t,i+1,now,opacity,priorities.size>1)}
        }
        TerminalOpacity(opacity,onOpacity)
        }
    }
}

internal fun terminalAlpha(value:Float,distance:Int,text:Boolean):Float{
    val fade=distance.coerceIn(0,3)/3f
    val stops=if(text)listOf(.80f,1f-.2f*fade,.96f,1f) else listOf(.18f,.97f-.60f*fade,.88f,1f)
    val pos=value.coerceIn(0f,1f)*3f
    val index=pos.toInt().coerceAtMost(2)
    return stops[index]+(stops[index+1]-stops[index])*(pos-index)
}
@Composable private fun TerminalOpacity(value:Float,change:(Float)->Unit){
    val onChange by rememberUpdatedState(change)
    BoxWithConstraints(Modifier.width(24.dp).height(112.dp).semantics{
        contentDescription=tr("Terminaldekking");progressBarRangeInfo=ProgressBarRangeInfo(value,0f..1f);setProgress{change(it.coerceIn(0f,1f));true}
    }.pointerInput(Unit){detectTapGestures{onChange((1f-it.y/size.height).coerceIn(0f,1f))}}
      .pointerInput(Unit){detectVerticalDragGestures(onDragStart={onChange((1f-it.y/size.height).coerceIn(0f,1f))}){event,_->onChange((1f-event.position.y/size.height).coerceIn(0f,1f))}},contentAlignment=Alignment.TopCenter){
        Box(Modifier.width(2.dp).fillMaxHeight().background(MaterialTheme.colorScheme.onSurface.copy(alpha=.35f),CircleShape))
        Box(Modifier.offset(y=(maxHeight-10.dp)*(1f-value)).size(10.dp).background(MaterialTheme.colorScheme.primary,CircleShape))
    }
}

@Composable private fun TerminalControl(label:String,paused:Boolean,change:(Boolean)->Unit){
    Column(horizontalAlignment=Alignment.CenterHorizontally){
        Text(label,style=MaterialTheme.typography.labelSmall)
        Row{
            IconButton(onClick={change(false)},enabled=paused,modifier=Modifier.size(32.dp)){Icon(Icons.Default.PlayArrow,label+tr(" hervatten"),Modifier.size(18.dp))}
            IconButton(onClick={change(true)},enabled=!paused,modifier=Modifier.size(32.dp)){Icon(Icons.Default.Pause,label+tr(" pauzeren"),Modifier.size(18.dp))}
        }
    }
}
@Composable private fun TraceRow(task:TraceTask,distance:Int,now:Long,opacity:Float,multiple:Boolean){
    val scheme=MaterialTheme.colorScheme
    val tint=when(task.result){TraceResult.FAILED->scheme.error;TraceResult.SUCCESS,TraceResult.ACTIVE->scheme.primary;else->scheme.onSurfaceVariant}
    val status=when(task.result){TraceResult.SUCCESS->"✓";TraceResult.FAILED->"×";TraceResult.CANCELLED->"–";TraceResult.ACTIVE->"●";TraceResult.PLANNED->"○"}
    val duration=if(task.started==0L)"" else " · "+((if(task.ended>0L)task.ended else now)-(if(task.ended>0L)task.started else task.phaseStarted)).coerceAtLeast(0L)/1000+" s"
    Row(Modifier.fillMaxWidth().background(scheme.surface.copy(alpha=terminalAlpha(opacity,distance,false))).padding(horizontal=10.dp,vertical=4.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Text(status,color=tint.copy(alpha=terminalAlpha(opacity,distance,true)),style=MaterialTheme.typography.labelMedium)
        Icon(when(task.type){TraceType.METADATA->Icons.Default.Storage;TraceType.MATCHING->Icons.Default.CompareArrows;TraceType.POSTER->Icons.Default.Image;TraceType.SYNC->Icons.Default.Sync;TraceType.OFFLINE->Icons.Default.Download},null,Modifier.size(16.dp),tint=scheme.onSurface.copy(alpha=terminalAlpha(opacity,distance,true)))
        Column(Modifier.weight(1f)){
            Text(task.title,style=MaterialTheme.typography.labelMedium,maxLines=1,overflow=TextOverflow.Ellipsis,color=scheme.onSurface.copy(alpha=terminalAlpha(opacity,distance,true)))
            Text((if(multiple)processName(task.priority)+" · " else "")+task.type.name+(if(task.phase.isBlank())"" else " · "+task.phase)+duration,style=MaterialTheme.typography.labelSmall,maxLines=2,overflow=TextOverflow.Ellipsis,color=tint.copy(alpha=terminalAlpha(opacity,distance,true)))
        }
    }
}
