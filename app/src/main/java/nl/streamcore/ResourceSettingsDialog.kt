package nl.streamcore

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

@Composable internal fun ResourceSettingsDialog(vm:MainModel,close:()->Unit){
    val app=LocalContext.current.applicationContext
    val prefs=vm.resources
    var budget by remember{mutableIntStateOf(prefs.budgetMiB())}
    var background by remember{mutableStateOf(prefs.background())}
    var charging by remember{mutableStateOf(prefs.charging())}
    var stats by remember{mutableStateOf<PmiiStats?>(null)}
    var refresh by remember{mutableIntStateOf(0)}
    var failure by remember{mutableStateOf(false)}
    var confirm by remember{mutableStateOf(false)}
    var resetting by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    LaunchedEffect(refresh){
        failure=false
        try{stats=withContext(Dispatchers.IO){pmiiStats(app,vm.engine.db)}}
        catch(e:CancellationException){throw e}catch(_:Exception){failure=true}
    }
    fun mib(bytes:Long)=String.format(java.util.Locale.getDefault(),"%.1f MiB",bytes.toDouble()/MIB)
    AlertDialog(onDismissRequest={if(!resetting)close()},title={Text("Catalogus & resources")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Experimenteel · groeperingsstrategie",style=MaterialTheme.typography.titleSmall)
            for(mode in GroupingPresentation.entries)Row(verticalAlignment=Alignment.CenterVertically){
                RadioButton(selected=vm.groupingMode==mode,onClick={vm.setGroupingMode(mode)})
                Column{
                    Text(mode.label)
                    Text(when(mode){
                        GroupingPresentation.LIVE_SQL->"Directe SQL-groepering over de catalogus"
                        GroupingPresentation.LIVE_UI->"Alleen geladen kaarten direct bundelen"
                        GroupingPresentation.DEFERRED->"Nieuwe relaties toepassen bij verversen"
                        GroupingPresentation.SEAMLESS->"Blijven bladeren tijdens lokale matching; rustige kaarten en aparte telling"
                    },style=MaterialTheme.typography.bodySmall)
                }
            }
            if(vm.groupingMode==GroupingPresentation.SEAMLESS)Row(verticalAlignment=Alignment.CenterVertically){
                Checkbox(checked=!vm.groupedCatalog,onCheckedChange={vm.setGroupedCatalog(!it)})
                Text("Alle versies los tonen")
            }
            HorizontalDivider()
            Text("PMII-opslagbudget (zachte grens)",style=MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                for(value in listOf(25,50,100))FilterChip(selected=budget==value,onClick={
                    budget=value;prefs.setBudget(value);vm.resourcesChanged();refresh++
                },label={Text("$value MiB")})
            }
            Text("Pauzeer groei bij de geschatte grens; bestaande relaties en beslissingen blijven bewaard.",style=MaterialTheme.typography.bodySmall)
            Row(verticalAlignment=Alignment.CenterVertically){
                Checkbox(checked=vm.identityEnabled,onCheckedChange=vm::enableIdentityIndex);Text("Lokale streammatching")
            }
            Row(verticalAlignment=Alignment.CenterVertically){
                Checkbox(checked=background,onCheckedChange={background=it;prefs.setBackground(it);vm.resourcesChanged()})
                Text("Wachtrij buiten de app verwerken")
            }
            Row(verticalAlignment=Alignment.CenterVertically){
                Checkbox(checked=charging,enabled=background,onCheckedChange={charging=it;prefs.setCharging(it);vm.resourcesChanged()})
                Text("Alleen tijdens opladen")
            }
            Text("Android plant kleine lokale batches naar vermogen, niet continu. Geen externe lookup of extra streamverbindingen.",style=MaterialTheme.typography.bodySmall)
            HorizontalDivider()
            Text("PMII-statistieken",style=MaterialTheme.typography.titleSmall)
            stats?.let{s->
                Text("Onderzochte items: ${s.examined} · titelgroepen: ${s.buckets}")
                Text("Relaties: ${s.members} · logische groepen: ${s.groups}")
                Text("Wachtrij: ${s.pending} · beslissingen: ${s.reviews}")
                Text("Publicatierecords: ${s.published} (ook oude sessies)")
                for(c in s.confidence)Text("${c.confidence}: ${c.count}")
                Text("Geschatte index: "+mib(s.estimate)+" / $budget MiB")
                s.measuredIndex?.let{Text("Gemeten indexpagina's: "+mib(it))}
                Text("Hele catalogus: "+mib(s.allocated)+" · WAL: "+mib(s.wal))
                if(s.estimate>=budget*MIB)Text("Opslaggrens bereikt; uitbreiding gepauzeerd.",color=MaterialTheme.colorScheme.tertiary)
            } ?: Text(if(failure)"Statistieken niet beschikbaar." else "Statistieken laden…")
            TextButton(onClick={refresh++}){Text("Statistieken vernieuwen")}
            TextButton(onClick={confirm=true},enabled=!resetting){Text("Afgeleide index herstellen")}
            Text("Metadata: na 7 dagen verouderd, maar behouden totdat de begrensde cache ruimte nodig heeft. Vernieuwing bij volledige details.",style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={TextButton(onClick=close,enabled=!resetting){Text("Gereed")}})
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Index herstellen?")},text={Text("Wis uitsluitend afgeleide relaties en de wachtrij. Bronnen, metadata, favorieten en bevestigde/afgewezen gebruikersbeslissingen blijven intact. SQLite kan vrijgekomen ruimte hergebruiken.")},confirmButton={
        TextButton(onClick={confirm=false;resetting=true;scope.launch{
            try{withContext(Dispatchers.IO){resetDerivedIndex(vm.engine.db)};vm.resourcesChanged();refresh++}
            catch(e:CancellationException){throw e}catch(_:Exception){failure=true}
            finally{resetting=false}
        }}){Text("Herstellen")}
    },dismissButton={TextButton(onClick={confirm=false}){Text("Annuleren")}})
}
