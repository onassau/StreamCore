package nl.streamcore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable internal fun WatchProgressBar(fraction:Float,modifier:Modifier=Modifier){
    val progress=fraction.coerceIn(0f,1f)
    Box(modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
        .background(MaterialTheme.colorScheme.secondaryContainer)
        .semantics{progressBarRangeInfo=ProgressBarRangeInfo(progress,0f..1f)}){
        if(progress>0f)Box(Modifier.fillMaxHeight().fillMaxWidth(progress)
            .background(MaterialTheme.colorScheme.primary))
    }
}
internal fun watchTime(position:Long):String {
    val seconds=position.coerceAtLeast(0)/1000
    return if(seconds<3600)"%02d:%02d".format(seconds/60,seconds%60)
    else "%d:%02d:%02d".format(seconds/3600,seconds/60%60,seconds%60)
}
@Composable internal fun DetailWatchProgress(position:Long,fraction:Float?,duration:Long?,showBar:Boolean=true){
    if(position<=0L && fraction==null)return
    Text(buildString{
        append(tr("Bekeken · "));append(watchTime(position))
        if(duration!=null){append(" / ");append(watchTime(duration))}
        if(fraction!=null){append(" · ");append((fraction*100).toInt());append("%")}
    },style=MaterialTheme.typography.labelSmall)
    if(showBar)fraction?.let{WatchProgressBar(it)}
}

/** Overlay, not a second row: artwork keeps its original dimensions. */
@Composable internal fun PosterWithProgress(modifier:Modifier,fraction:Float?,artwork:@Composable (Modifier)->Unit){
    Box(modifier.clip(MaterialTheme.shapes.small)){
        artwork(Modifier.matchParentSize())
        fraction?.let{WatchProgressBar(it,Modifier.align(androidx.compose.ui.Alignment.BottomCenter))}
    }
}
