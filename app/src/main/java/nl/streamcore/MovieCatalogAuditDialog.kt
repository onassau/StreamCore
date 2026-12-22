package nl.streamcore

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable internal fun MovieCatalogAuditDialog(sources:List<Source>,close:()->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var sourceId by remember{mutableStateOf(sources.firstOrNull{it.enabled}?.id ?: sources.firstOrNull()?.id)}
    var search by remember{mutableStateOf("")}
    var menu by remember{mutableStateOf(false)}
    var running by remember{mutableStateOf(false)}
    var task by remember{mutableStateOf<Job?>(null)}
    var result by remember{mutableStateOf<MovieAuditReport?>(null)}
    var error by remember{mutableStateOf(false)}
    val source=sources.firstOrNull{it.id==sourceId}
    val scroll=rememberScrollState()
    fun stop(){task?.cancel();task=null}
    AlertDialog(onDismissRequest={stop();close()},title={Text("Filmcatalogus controleren")},properties=DialogProperties(securePolicy=protectedCapturePolicy()),text={
        Column(Modifier.verticalScroll(scroll),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Controleert de actieve filmcatalogus lokaal, inclusief verborgen films. Geen providerverkeer en geen wijzigingen.",style=MaterialTheme.typography.bodySmall)
            Box{
                OutlinedButton(onClick={menu=true},enabled=!running && sources.isNotEmpty()){
                    Text(source?.name ?: "Geen bron")
                }
                DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
                    sources.forEach{item->
                        DropdownMenuItem(text={Text(item.name)},onClick={
                            sourceId=item.id;menu=false;result=null;error=false
                        })
                    }
                }
            }
            OutlinedTextField(value=search,onValueChange={search=it.take(160);result=null;error=false},label={Text("Filmtitel zoeken (optioneel)")},trailingIcon={SearchClearAction(search,{search="";result=null;error=false},!running)},enabled=!running,singleLine=true,modifier=Modifier.fillMaxWidth())
            Button(onClick={
                val selected=source?.id ?: return@Button
                val term=search
                running=true;result=null;error=false
                task=scope.launch{
                    try{result=auditMovieCatalog(context,selected,term)}
                    catch(e:CancellationException){throw e}
                    catch(e:Exception){error=true}
                    finally{running=false;task=null}
                }
            },enabled=!running && source!=null){Text("Catalogus controleren")}
            if(running){
                LinearProgressIndicator(Modifier.fillMaxWidth())
                TextButton(onClick={stop()}){Text("Stoppen")}
            }
            if(error)Text("Controle niet afgerond. Probeer opnieuw wanneer de catalogus stabiel is.",color=MaterialTheme.colorScheme.error)
            result?.let{report->
                Text("Gecontroleerd: ${report.scanned} films")
                Text("Exacte URL-aliases: ${report.exact}")
                Text("Zelfde naam/groep, andere URL: ${report.candidates}")
                Text("URL niet vergelijkbaar: ${report.unknown}")
                Text("Momentopname. Kandidaten zijn geen bevestigde duplicaten. Aantallen zijn extra waarnemingen, niet unieke titels.",style=MaterialTheme.typography.bodySmall)
                Text("Voorbeelden: ${report.examples.size} van ${report.matchingExact+report.matchingCandidates} overeenkomende waarnemingen (max. 100 per soort).",style=MaterialTheme.typography.bodySmall)
                report.examples.forEach{example->
                    HorizontalDivider()
                    Text(if(example.type==MovieAuditFinding.EXACT_ENDPOINT)"Exact dezelfde URL" else "Verschillende URL’s · zelf controleren",color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.titleSmall)
                    MovieAuditRowText(example.first)
                    MovieAuditRowText(example.second)
                }
            }
        }
    },confirmButton={TextButton(onClick={stop();close()}){Text("Terug")}})
}

@Composable private fun MovieAuditRowText(row:MovieAuditRow){
    Text(row.title,style=MaterialTheme.typography.bodyMedium)
    Text(row.group.ifBlank{"Groep onbekend"},style=MaterialTheme.typography.bodySmall)
    Text("Ref: "+row.reference+(row.providerId?.let{" · Provider-ID: "+it} ?: ""),style=MaterialTheme.typography.labelSmall)
    row.firstSeen?.let{
        val date=java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        Text("Eerst gezien: "+date,style=MaterialTheme.typography.labelSmall)
    }
}
