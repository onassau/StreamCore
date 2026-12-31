package nl.streamcore

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable internal fun PlaybackActionBar(label:String,play:()->Unit,
    profile:(@Composable () -> Unit)?=null,enabled:Boolean=true,actions:@Composable (() -> Unit)->Unit){
    var open by remember{mutableStateOf(false)}
    Surface(shape=MaterialTheme.shapes.small,color=MaterialTheme.colorScheme.surfaceVariant.copy(alpha=.7f)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Button(onClick=play,enabled=enabled,modifier=Modifier.weight(1f).heightIn(min=50.dp),shape=MaterialTheme.shapes.small,
                colors=ButtonDefaults.buttonColors(containerColor=androidx.compose.ui.graphics.Color.White,contentColor=androidx.compose.ui.graphics.Color.Black),
                contentPadding=PaddingValues(horizontal=8.dp,vertical=8.dp)){
                Icon(Icons.Default.PlayArrow,null)
                Text(label,maxLines=1,softWrap=false,style=MaterialTheme.typography.titleMedium,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            profile?.invoke()
            Box{
                IconButton(onClick={open=true}){Icon(Icons.Default.MoreVert,tr("Afspeelopties"))}
                DropdownMenu(open,{open=false}){actions{open=false}}
            }
        }
    }
}
@Composable internal fun WatchMenuItems(vm:MainModel,media:Media,offline:Media=media,close:()->Unit){
    if(media.kind!=MediaKind.SERIES)DropdownMenuItem(text={Text(tr("Streamen naar TV"))},leadingIcon={Icon(Icons.Default.Cast,null)},onClick={close();vm.pickTv(media)})
    WatchOnMenuItem(media,vm,close)
    if(ExtraSubtitles.offered(media))DropdownMenuItem(text={Text(tr("Extra ondertitels"))},leadingIcon={Icon(Icons.Default.Subtitles,null)},onClick={close();vm.subtitlesFor=media})
    OfflineMenuItems(offline,vm,close)
    if(vm.historyEnabled && media.kind in setOf(MediaKind.MOVIE,MediaKind.EPISODE)){
        DropdownMenuItem(text={Text(tr("Markeer bekeken"))},onClick={close();vm.editWatch(media,WatchEdit.SEEN)})
        DropdownMenuItem(text={Text(tr("Markeer niet bekeken"))},onClick={close();vm.editWatch(media,WatchEdit.UNSEEN)})
    }
}
