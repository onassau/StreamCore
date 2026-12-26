package nl.streamcore

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun SelectiveSyncDialog(source:Source,close:()->Unit,sync:(SyncSelection)->Unit){
    var mask by rememberSaveable(source.id){mutableIntStateOf(SyncSelection.CATALOG)}
    var portion by rememberSaveable(source.id){mutableStateOf(false)}
    AlertDialog(onDismissRequest=close,title={Text(tr("Selectief synchroniseren"))},text={
        Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
            Text(source.name,style=MaterialTheme.typography.titleMedium)
            listOf(SyncSelection.TV to tr("Live TV"),SyncSelection.MOVIES to tr("Movies"),SyncSelection.SERIES to tr("Series"),SyncSelection.EPG to "EPG").forEach{(bit,label)->
                Row(verticalAlignment=Alignment.CenterVertically){
                    Checkbox(checked=mask and bit!=0,onCheckedChange={enabled->mask=if(enabled)mask or bit else mask and bit.inv()})
                    Text(label)
                }
            }
            Row(verticalAlignment=Alignment.CenterVertically){
                Checkbox(checked=portion,onCheckedChange={portion=it})
                Text(tr("Portioneel importeren"))
            }
            if(portion)Text(tr("Voeg maximaal 500 nieuwe items per geselecteerd type toe. Eerder geïmporteerde items blijven behouden."),style=MaterialTheme.typography.bodySmall)
            Text(tr("Niet geselecteerde onderdelen blijven ongewijzigd. EPG wordt na de geselecteerde catalogusonderdelen bijgewerkt."),style=MaterialTheme.typography.bodySmall)
            if(source.kind==SourceKind.M3U || runCatching{xtream(source)}.getOrNull()==null)
                Text(tr("Bij M3U wordt de playlist volledig gedownload, maar alleen de geselecteerde categorieën worden geïmporteerd."),style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={TextButton(enabled=mask!=0,onClick={sync(SyncSelection(mask,portion))}){Text(tr("Synchroniseren"))}},dismissButton={TextButton(onClick=close){Text(tr("Annuleren"))}})
}
