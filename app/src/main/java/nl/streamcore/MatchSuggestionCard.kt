package nl.streamcore
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable internal fun MatchSuggestionCard(recommended:Boolean,enabled:Boolean=true,onClick:()->Unit,content:@Composable ()->Unit){
    val color=if(recommended)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).drawBehind{
        drawRoundRect(color,cornerRadius=CornerRadius(12.dp.toPx()),style=Stroke(
            width=if(recommended)2.dp.toPx() else 1.dp.toPx(),
            pathEffect=PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(),4.dp.toPx()))))
    }.clickable(enabled=enabled,onClick=onClick).padding(10.dp)){content()}
}

@Composable internal fun MatchReviewAction(label:String,icon:androidx.compose.ui.graphics.vector.ImageVector,description:String,
    enabled:Boolean,confirm:Boolean=false,onClick:()->Unit){
    Column(horizontalAlignment=androidx.compose.ui.Alignment.CenterHorizontally){
        if(confirm)FilledIconButton(onClick=onClick,enabled=enabled){Icon(icon,description)}
        else OutlinedIconButton(onClick=onClick,enabled=enabled){Icon(icon,description)}
        Text(label,style=MaterialTheme.typography.labelSmall)
    }
}
