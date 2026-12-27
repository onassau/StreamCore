package nl.streamcore

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag

/** Which source gives the score. Names and notices come from the add-on; a source that is off there is not mentioned. */
@Composable internal fun RatingOrderSettings(){
    val context=LocalContext.current
    val state by TitleRatings.state.collectAsState()
    val prefs=remember(context){RatingPreferences(context)}
    val sources=state.sources
    Text(tr("Beoordelingen"),style=MaterialTheme.typography.titleSmall)
    if(sources.size<2){
        SettingsNote(tr("Cijfers komen nu van één bron. Zet in de add-on een extra bron aan om hier de volgorde te kiezen."))
        return
    }
    SettingsNote(tr("De bovenste bron met een cijfer telt, met het aantal stemmen van diezelfde bron. Dit geldt ook voor filters en aanbevelingen. Lijsten uit de add-on houden hun eigen cijfers."))
    Column(Modifier.fillMaxWidth().testTag("rating-order")){
        sources.forEachIndexed{i,source->
            fun move(to:Int){
                val ids=sources.map{it.id}.toMutableList();val id=ids.removeAt(i);ids.add(to,id)
                prefs.reorder(ids+prefs.order().filter{it !in ids})
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    Text("${i+1}. ${source.label}")
                    if(source.notice.isNotBlank())Text(source.notice,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(enabled=i>0,onClick={move(i-1)}){Icon(Icons.Default.KeyboardArrowUp,tr("{0} omhoog",source.label))}
                IconButton(enabled=i<sources.lastIndex,onClick={move(i+1)}){Icon(Icons.Default.KeyboardArrowDown,tr("{0} omlaag",source.label))}
            }
        }
    }
}
