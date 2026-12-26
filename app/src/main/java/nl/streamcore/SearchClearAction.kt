package nl.streamcore

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp

/** Same accessible trailing clear action in all search fields; does not alter other filters. */
@Composable internal fun SearchClearAction(value:String,clear:()->Unit,enabled:Boolean=true){
    if(value.isNotEmpty())IconButton(onClick=clear,enabled=enabled){
        Icon(Icons.Default.Close,tr("Zoekopdracht wissen"),Modifier.size(18.dp))
    }
}
