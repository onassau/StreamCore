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
    AlertDialog(onDismissRequest={stop();close()},title={Text(tr("Filmcatalogus controleren"))},properties=DialogProperties(securePolicy=protectedCapturePolicy()),text={
        Column(Modifier.verticalScroll(scroll),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(tr("Controleert de actieve filmcatalogus lokaal, inclusief verborgen films. Geen providerverkeer en geen wijzigingen."),style=MaterialTheme.typography.bodySmall)
            Box{
                OutlinedButton(onClick={menu=true},enabled=!running && sources.isNotEmpty()){
                    Text(source?.name ?: tr("Geen bron"))
                }
                DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
                    sources.forEach{item->
                        DropdownMenuItem(text={Text(item.name)},onClick={
                            sourceId=item.id;menu=false;result=null;error=false
                        })
                    }
                }
            }
            OutlinedTextField(value=search,onValueChange={search=it.take(160);result=null;error=false},label={Text(tr("Filmtitel zoeken (optioneel)"))},trailingIcon={SearchClearAction(search,{search="";result=null;error=false},!running)},enabled=!running,singleLine=true,modifier=Modifier.fillMaxWidth())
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
            },enabled=!running && source!=null){Text(tr("Catalogus controleren"))}
            if(running){
                LinearProgressIndicator(Modifier.fillMaxWidth())
                TextButton(onClick={stop()}){Text(tr("Stoppen"))}
            }
            if(error)Text(tr("Controle niet afgerond. Probeer opnieuw wanneer de catalogus stabiel is."),color=MaterialTheme.colorScheme.error)
            result?.let{report->
                Text(tr("Gecontroleerd: {0} films",report.scanned))
                Text(tr("Exacte URL-aliases: {0}",report.exact))
                Text(tr("Zelfde naam/groep, andere URL: {0}",report.candidates))
                Text(tr("URL niet vergelijkbaar: {0}",report.unknown))
                Text(tr("Momentopname. Kandidaten zijn geen bevestigde duplicaten. Aantallen zijn extra waarnemingen, niet unieke titels."),style=MaterialTheme.typography.bodySmall)
                Text(tr("Voorbeelden: {0} van {1} overeenkomende waarnemingen (max. 100 per soort).",report.examples.size,report.matchingExact+report.matchingCandidates),style=MaterialTheme.typography.bodySmall)
                report.examples.forEach{example->
                    HorizontalDivider()
                    Text(if(example.type==MovieAuditFinding.EXACT_ENDPOINT)tr("Exact dezelfde URL") else tr("Verschillende URL’s · zelf controleren"),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.titleSmall)
                    MovieAuditRowText(example.first)
                    MovieAuditRowText(example.second)
                }
            }
        }
    },confirmButton={TextButton(onClick={stop();close()}){Text(tr("Terug"))}})
}

@Composable private fun MovieAuditRowText(row:MovieAuditRow){
    Text(row.title,style=MaterialTheme.typography.bodyMedium)
    Text(row.group.ifBlank{tr("Groep onbekend")},style=MaterialTheme.typography.bodySmall)
    Text("Ref: "+row.reference+(row.providerId?.let{tr(" · Provider-ID: ")+it} ?: ""),style=MaterialTheme.typography.labelSmall)
    row.firstSeen?.let{
        val date=java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        Text(tr("Eerst gezien: ")+date,style=MaterialTheme.typography.labelSmall)
    }
}
