package nl.streamcore

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** Offered under the sources until the demo is one of them. */
@Composable internal fun DemoProviderCard(enabled:Boolean,start:()->Unit){
    Card(Modifier.fillMaxWidth().helpTopic("connections.demo").testTag("demo-provider"),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.secondaryContainer)){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Icon(Icons.Default.Theaters,null)
                Text(tr("Eerst rondkijken?"),style=MaterialTheme.typography.titleMedium)
            }
            Text(tr("De demo provider zit in de app: films, series, zenders en een tv-gids. Werkt zonder account en zonder internet. Elke stream speelt Big Buck Bunny; die video haal je apart op."),style=MaterialTheme.typography.bodyMedium)
            Button(onClick=start,enabled=enabled,modifier=Modifier.fillMaxWidth()){Text(tr("Demo provider inschakelen"))}
        }
    }
}
