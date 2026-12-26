package nl.streamcore

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable internal fun MetadataPosterComparison(media:Media,encoded:String?){
    val app=LocalContext.current.applicationContext
    var source by remember(media.source){mutableStateOf<Source?>(null)}
    LaunchedEffect(app,media.source){
        source=try{withContext(Dispatchers.IO){Store(app).sources().find{it.id==media.source && it.enabled}}}
        catch(e:CancellationException){throw e}catch(_:Exception){null}
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
            Text(tr("Huidige stream"),style=MaterialTheme.typography.labelSmall)
            ProviderArtwork(media,source,Modifier.width(90.dp).height(135.dp))
        }
        Icon(Icons.Default.CompareArrows,tr("Vergelijk"))
        Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
            Text(tr("Metadata"),style=MaterialTheme.typography.labelSmall)
            Box(Modifier.width(90.dp).height(135.dp),contentAlignment=Alignment.Center){MetadataPosterPreview(encoded)}
        }
    }
}
