package nl.streamcore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable internal fun SettingsHeader(title:String,back:()->Unit,close:()->Unit,enabled:Boolean=true){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        IconButton(onClick=back,enabled=enabled){Icon(Icons.Default.ArrowBack,"Terug")}
        Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
        IconButton(onClick=close,enabled=enabled){Icon(Icons.Default.Close,"Sluiten")}
    }
}

@Composable internal fun SettingsLink(title:String,open:()->Unit,enabled:Boolean=true){
    Column{
        Row(Modifier.fillMaxWidth().clickable(enabled=enabled,onClick=open).padding(vertical=10.dp),
            verticalAlignment=Alignment.CenterVertically){
            Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium,
                color=if(enabled)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(Icons.Default.KeyboardArrowRight,null)
        }
        HorizontalDivider()
    }
}
