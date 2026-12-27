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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** What is still loading or not known keeps its place on the page and says which of the two it is. */
@Composable internal fun placeholderFill():Color{
    val transition=rememberInfiniteTransition(label="placeholder")
    val alpha by transition.animateFloat(.35f,.7f,infiniteRepeatable(tween(1000,easing=FastOutSlowInEasing),RepeatMode.Reverse),label="placeholder pulse")
    return MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=alpha*.3f)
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
