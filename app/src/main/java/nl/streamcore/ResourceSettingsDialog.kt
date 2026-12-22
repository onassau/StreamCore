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

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun ResourceSettingsDialog(vm:MainModel,back:(()->Unit)?=null,close:()->Unit){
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
    var posterMode by remember{mutableIntStateOf(prefs.posterSetting())}
    var posterUpdating by remember{mutableStateOf(false)}
    var expanded by remember{mutableStateOf(false)}
    LaunchedEffect(refresh,expanded){
        if(!expanded)return@LaunchedEffect
        failure=false
        try{stats=withContext(Dispatchers.IO){pmiiStats(app,vm.engine.db)}}
        catch(e:CancellationException){throw e}catch(_:Exception){failure=true}
    }
    fun mib(bytes:Long)=String.format(java.util.Locale.getDefault(),"%.1f MiB",bytes.toDouble()/MIB)
    AlertDialog(onDismissRequest={if(!resetting)(back ?: close)()},title={SettingsHeader("Catalogus & resources",back ?: close,close,enabled=!resetting)} ,text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            if(vm.ownsDevice){
                SettingsToggle("Lokale streammatching (PMII)",vm.identityEnabled,vm::enableIdentityIndex)
                Text("Herkent en onthoudt versies van dezelfde film of serie op dit apparaat, zonder extra streams te openen. Uit: automatische matching pauzeert; bestaande relaties blijven bewaard.",style=MaterialTheme.typography.bodySmall)
                HorizontalDivider()
                Text("Automatic Poster Matching",style=MaterialTheme.typography.titleSmall)
                Text("Vergelijk originele posters lokaal. Observeren geeft alleen suggesties. Automatisch verwerkt ook titelgroepen buiten beeld, haalt begrensd ontbrekend posterbewijs op en herbeoordeelt automatische metadatakoppelingen. Handmatige keuzes blijven beschermd.",style=MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    for((mode,label) in listOf(0 to "Uit",1 to "Observeren",2 to "Automatisch")){
                        FilterChip(selected=posterMode==mode,enabled=vm.identityEnabled && !posterUpdating,label={Text(label)},onClick={
                            posterUpdating=true
                            scope.launch{
                                try{
                                    withContext(Dispatchers.IO){IdentityPublication.mutate{prefs.setPosterMode(mode)}}
                                    posterMode=mode;vm.resourcesChanged();refresh++
                                }finally{posterUpdating=false}
                            }
                        })
                    }
                }
                TextButton(onClick={expanded=!expanded},modifier=Modifier.fillMaxWidth()){Text(if(expanded)"Instellingen en statistieken verbergen ▲" else "Instellingen en statistieken openen ▼")}
                if(expanded){
                    Text("PMII-opslagbudget (zachte grens)",style=MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        for(value in listOf(25,50,100))FilterChip(selected=budget==value,enabled=vm.identityEnabled,onClick={
                            budget=value;prefs.setBudget(value);vm.resourcesChanged();refresh++
                        },label={Text("$value MiB")})
                    }
                    Text("Pauzeer groei bij de geschatte grens; bestaande relaties en beslissingen blijven bewaard.",style=MaterialTheme.typography.bodySmall)
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Checkbox(checked=background,enabled=vm.identityEnabled,onCheckedChange={background=it;prefs.setBackground(it);vm.resourcesChanged()})
                        Text("Wachtrij buiten de app verwerken")
                    }
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Checkbox(checked=charging,enabled=background && vm.identityEnabled,onCheckedChange={charging=it;prefs.setCharging(it);vm.resourcesChanged()})
                        Text("Alleen tijdens opladen")
                    }
                    Text("Android plant kleine lokale batches naar vermogen, niet continu. Geen externe lookup of extra streamverbindingen.",style=MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                    Text("PMII-statistieken",style=MaterialTheme.typography.titleSmall)
                    stats?.let{s->
                        Text("Onderzochte items: ${s.examined} · titelgroepen: ${s.buckets}")
                        Text("Relaties: ${s.members} · logische groepen: ${s.groups}")
                        Text("Wachtrij: ${s.pending} · beslissingen: ${s.reviews}")
                        Text("Posterfingerprints: ${s.posters}")
                        Text("Publicatierecords: ${s.published} (ook oude sessies)")
                        for(c in s.confidence)Text("${c.confidence}: ${c.count}")
                        Text("Geschatte index: "+mib(s.estimate)+" / $budget MiB")
                        s.measuredIndex?.let{Text("Gemeten indexpagina's: "+mib(it))}
                        Text("Hele catalogus: "+mib(s.allocated)+" · WAL: "+mib(s.wal))
                        if(s.estimate>=budget*MIB)Text("Opslaggrens bereikt; uitbreiding gepauzeerd.",color=MaterialTheme.colorScheme.tertiary)
                    } ?: Text(if(failure)"Statistieken niet beschikbaar." else "Statistieken laden…")
                    TextButton(onClick={refresh++}){Text("Statistieken vernieuwen")}
                    TextButton(onClick={confirm=true},enabled=!resetting){Text("Afgeleide index herstellen")}
                }
                HorizontalDivider()
            }
            SettingsToggle("Slim films en series bundelen",vm.bundleEnabled,vm::setBundleEnabled)
            Text("Toont bekende versies als één titel met meerdere streams. Uit: iedere stream verschijnt afzonderlijk; lokale matching en opgeslagen relaties blijven onafhankelijk.",style=MaterialTheme.typography.bodySmall)
            SmartPlaybackSettings(vm.profile,vm.ownsDevice)
            HorizontalDivider()
            Text("Metadata: na 7 dagen verouderd, maar behouden totdat de begrensde cache ruimte nodig heeft. Vernieuwing bij volledige details.",style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={})
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Index herstellen?")},text={Text("Wis uitsluitend afgeleide relaties en de wachtrij. Bronnen, metadata, favorieten en bevestigde/afgewezen gebruikersbeslissingen blijven intact. SQLite kan vrijgekomen ruimte hergebruiken.")},confirmButton={
        TextButton(onClick={confirm=false;resetting=true;scope.launch{
            try{withContext(Dispatchers.IO){resetDerivedIndex(vm.engine.db);app.getSharedPreferences("logical_catalog",0).edit().remove("sweep_scope").apply()};vm.resourcesChanged();refresh++}
            catch(e:CancellationException){throw e}catch(_:Exception){failure=true}
            finally{resetting=false}
        }}){Text("Herstellen")}
    },dismissButton={TextButton(onClick={confirm=false}){Text("Annuleren")}})
}
