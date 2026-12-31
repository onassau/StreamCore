package nl.streamcore

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** What is still loading or not known keeps its place on the page and says which of the two it is. */
@Composable internal fun placeholderFill():Color{
    val step=rememberCalmSteps(16)
    val turn=if(step<8)step/8f else (16-step)/8f
    return MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=(.35f+.35f*FastOutSlowInEasing.transform(turn))*.3f)
}
/** Counts through [steps], eight a second. A sign that something is busy can be on screen for minutes; drawing it at the full speed of the screen costs far more than the work itself. */
@Composable internal fun rememberCalmSteps(steps:Int):Int{
    val step=remember(steps){mutableIntStateOf(0)}
    LaunchedEffect(step){while(true){kotlinx.coroutines.delay(125);withInfiniteAnimationFrameMillis{step.intValue=(step.intValue+1)%steps}}}
    return step.intValue
}
/** The line under a running task: a short piece that walks along, in calm steps. */
@Composable internal fun WorkingLine(modifier:Modifier,color:Color){
    val step=rememberCalmSteps(12)
    val rail=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.2f)
    androidx.compose.foundation.Canvas(modifier.clip(RoundedCornerShape(1.dp)).semantics{progressBarRangeInfo=ProgressBarRangeInfo.Indeterminate}){
        drawRect(rail)
        val piece=size.width*.36f
        drawRect(color,androidx.compose.ui.geometry.Offset(-piece+(size.width+piece)*step/12f,0f),androidx.compose.ui.geometry.Size(piece,size.height))
    }
}
@Composable internal fun PlaceholderBar(fraction:Float,height:Dp=12.dp){
    Box(Modifier.fillMaxWidth(fraction).height(height).clip(RoundedCornerShape(8.dp)).background(placeholderFill()))
}
/** Text that is on its way, in the space of [lines] lines. */
@Composable internal fun PlaceholderText(lines:Int=3){
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants=true){contentDescription=tr("Laden…")}.padding(vertical=4.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        repeat(lines){PlaceholderBar(if(it==lines-1 && lines>1).6f else 1f)}
    }
}
/** One line of information that never disappears: the value, "loading" or [missing]. */
@Composable internal fun FactRow(label:String,value:String?,loading:Boolean,missing:String=tr("Nog niet bekend")){
    Row(Modifier.fillMaxWidth().heightIn(min=28.dp).semantics(mergeDescendants=true){},verticalAlignment=Alignment.CenterVertically){
        Text(label,Modifier.width(128.dp),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        when{
            !value.isNullOrBlank()->Text(value,Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium)
            loading->Box(Modifier.weight(1f).semantics{contentDescription=tr("Laden…")}){PlaceholderBar(.55f)}
            else->Text(missing,Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.7f))
        }
    }
}
