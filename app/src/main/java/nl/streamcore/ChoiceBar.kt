package nl.streamcore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** One button of several cells: ways to look at the same thing, and as its last cell the menu that belongs to all of them. */
@Composable internal fun ChoiceBar(modifier:Modifier=Modifier,content:@Composable RowScope.()->Unit){
    val shape=RoundedCornerShape(12.dp);val scheme=MaterialTheme.colorScheme
    Row(modifier.clip(shape).background(scheme.surface).border(1.dp,scheme.outline,shape),verticalAlignment=Alignment.CenterVertically,content=content)
}
@Composable internal fun ChoiceDivider()=Box(Modifier.width(1.dp).height(48.dp).background(MaterialTheme.colorScheme.outline))
/** As narrow as the dots allow, so that the rest of the row stays readable on a small phone. */
@Composable internal fun ChoiceMenu(label:String,modifier:Modifier=Modifier,items:@Composable ColumnScope.(()->Unit)->Unit){
    var open by remember{mutableStateOf(false)}
    ChoiceDivider()
    Box{
        Box(modifier.size(32.dp,48.dp).clickable(role=Role.Button){open=true}.semantics{contentDescription=label},contentAlignment=Alignment.Center){
            Icon(Icons.Default.MoreVert,null,Modifier.size(20.dp),tint=MaterialTheme.colorScheme.primary)
        }
        DropdownMenu(expanded=open,onDismissRequest={open=false}){items{open=false}}
    }
}
