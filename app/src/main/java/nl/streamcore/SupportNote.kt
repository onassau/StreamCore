package nl.streamcore

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp

/** The project's own page; ways to donate stand there, so the app names no payment service. Same address in every app. */
internal const val SUPPORT_PAGE="https://github.com/onassau/StreamCore/blob/develop/SUPPORT.md"

/** A personal note at the end of the settings. It never appears elsewhere, counts nothing and unlocks nothing. */
@Composable internal fun SupportNote(){
    val context=LocalContext.current
    Card(Modifier.fillMaxWidth().testTag("support-note"),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.secondaryContainer)){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Image(painterResource(R.drawable.coffee_cup),null,Modifier.size(40.dp))
            Text(tr("Met veel plezier gemaakt"),style=MaterialTheme.typography.titleMedium)
        }
        Text(tr("Ik heb StreamCore met veel plezier ontwikkeld en hoop dat jij er net zoveel plezier van hebt. Geen reclame, geen abonnement, geen gedoe. Heeft het je avond een beetje leuker gemaakt? Dan mag je me trakteren op een koffie."),style=MaterialTheme.typography.bodyMedium)
        Text("— oNassau",style=MaterialTheme.typography.bodyMedium,fontStyle=FontStyle.Italic)
        Button(onClick={
            runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(SUPPORT_PAGE)))}
                .onFailure{Toast.makeText(context,tr("Geen browser beschikbaar."),Toast.LENGTH_LONG).show()}
        },modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("support-open")){Icon(Icons.Default.Favorite,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(tr("Trakteer op een koffie"))}
        Text(tr("Opent de steunpagina in je browser. Helemaal vrijwillig: de app blijft compleet, ook zonder."),style=MaterialTheme.typography.bodySmall)
    }}
}
