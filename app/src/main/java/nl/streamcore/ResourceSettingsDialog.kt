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
@Composable internal fun IdentitySettingsPage(vm:MainModel,back:()->Unit,close:()->Unit){
    val app=LocalContext.current.applicationContext
    val prefs=vm.resources
    var budget by remember{mutableIntStateOf(prefs.budgetMiB())}
    var background by remember{mutableStateOf(prefs.background())}
    var charging by remember{mutableStateOf(prefs.charging())}
    var stats by remember{mutableStateOf<PmiiStats?>(null)}
    var refresh by remember{mutableIntStateOf(0)}
    var pictures by remember{mutableIntStateOf(prefs.pictureMiB())}
    var pictureBytes by remember{mutableStateOf<Long?>(null)}
    LaunchedEffect(pictures,refresh){pictureBytes=withContext(Dispatchers.IO){runCatching{PictureStore.get(app).run{trim();size()}}.getOrNull()}}
    var failure by remember{mutableStateOf(false)}
    var confirm by remember{mutableStateOf(false)}
    var resetting by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    var posterMode by remember{mutableIntStateOf(prefs.posterSetting())}
    var posterUpdating by remember{mutableStateOf(false)}
    var expanded by remember{mutableStateOf(false)}
    fun mib(bytes:Long)=String.format(java.util.Locale.getDefault(),"%.1f MiB",bytes.toDouble()/MIB)
    LaunchedEffect(refresh,expanded){
        if(!expanded)return@LaunchedEffect
        failure=false
        try{stats=withContext(Dispatchers.IO){pmiiStats(app,vm.engine.db)}}
        catch(e:CancellationException){throw e}catch(_:Exception){failure=true}
    }
    SettingsPage(tr("Titels en posters herkennen"),back,close,enabled=!resetting){
        SettingsToggle(tr("Lokale streammatching (PMII)"),vm.identityEnabled,vm::enableIdentityIndex)
        Text(tr("Herkent en onthoudt versies van dezelfde film of serie op dit apparaat, zonder extra streams te openen. Uit: automatische matching pauzeert; bestaande relaties blijven bewaard."),style=MaterialTheme.typography.bodySmall)
        HorizontalDivider()
        Text(tr("Automatic Poster Matching"),style=MaterialTheme.typography.titleSmall)
        Text(tr("Vergelijk originele posters lokaal. Observeren geeft alleen suggesties. Automatisch verwerkt ook titelgroepen buiten beeld, haalt begrensd ontbrekend posterbewijs op en herbeoordeelt automatische metadatakoppelingen. Handmatige keuzes blijven beschermd."),style=MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
            for((mode,label) in listOf(0 to tr("Uit"),1 to tr("Observeren"),2 to tr("Automatisch"))){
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
        HorizontalDivider()
        Text(tr("Bewaarde afbeeldingen"),style=MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
            for(value in PICTURE_SIZES)FilterChip(selected=pictures==value,onClick={pictures=value;prefs.setPictureMiB(value)},label={Text(if(value<1024)"$value MB" else "${value/1024} GB")})
        }
        Text(tr("Posters en achtergronden blijven versleuteld op dit apparaat, zodat ze niet steeds opnieuw worden gedownload. Is de ruimte vol, dan gaan de afbeeldingen weg die je het langst niet hebt gezien. Teksten en beoordelingen blijven staan.")+
            (pictureBytes?.let{" "+tr("Nu in gebruik: {0}.",mib(it))} ?: ""),style=MaterialTheme.typography.bodySmall)
        TextButton(onClick={expanded=!expanded},modifier=Modifier.fillMaxWidth()){Text(if(expanded)tr("Instellingen en statistieken verbergen ▲") else tr("Instellingen en statistieken openen ▼"))}
        if(expanded){
            Text(tr("PMII-opslagbudget (zachte grens)"),style=MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                for(value in listOf(25,50,100))FilterChip(selected=budget==value,enabled=vm.identityEnabled,onClick={
                    budget=value;prefs.setBudget(value);vm.resourcesChanged();refresh++
                },label={Text("$value MiB")})
            }
            Text(tr("Pauzeer groei bij de geschatte grens; bestaande relaties en beslissingen blijven bewaard."),style=MaterialTheme.typography.bodySmall)
            Row(verticalAlignment=Alignment.CenterVertically){
                Checkbox(checked=background,enabled=vm.identityEnabled,onCheckedChange={background=it;prefs.setBackground(it);vm.resourcesChanged()})
                Text(tr("Wachtrij buiten de app verwerken"))
            }
            Row(verticalAlignment=Alignment.CenterVertically){
                Checkbox(checked=charging,enabled=background && vm.identityEnabled,onCheckedChange={charging=it;prefs.setCharging(it);vm.resourcesChanged()})
                Text(tr("Alleen tijdens opladen"))
            }
            Text(tr("Android plant kleine lokale batches naar vermogen, niet continu. Geen externe lookup of extra streamverbindingen."),style=MaterialTheme.typography.bodySmall)
            HorizontalDivider()
            Text(tr("PMII-statistieken"),style=MaterialTheme.typography.titleSmall)
            stats?.let{s->
                Text(tr("Onderzochte items: {0} · titelgroepen: {1}",s.examined,s.buckets))
                Text(tr("Relaties: {0} · logische groepen: {1}",s.members,s.groups))
                Text(tr("Wachtrij: {0} · beslissingen: {1}",s.pending,s.reviews))
                Text(tr("Posterfingerprints: {0}",s.posters))
                Text(tr("Publicatierecords: {0} (ook oude sessies)",s.published))
                for(c in s.confidence)Text("${c.confidence}: ${c.count}")
                Text(tr("Geschatte index: ")+mib(s.estimate)+" / $budget MiB")
                s.measuredIndex?.let{Text(tr("Gemeten indexpagina's: ")+mib(it))}
                Text(tr("Hele catalogus: ")+mib(s.allocated)+" · WAL: "+mib(s.wal))
                if(s.estimate>=budget*MIB)Text(tr("Opslaggrens bereikt; uitbreiding gepauzeerd."),color=MaterialTheme.colorScheme.tertiary)
            } ?: Text(if(failure)tr("Statistieken niet beschikbaar.") else tr("Statistieken laden…"))
            TextButton(onClick={refresh++}){Text(tr("Statistieken vernieuwen"))}
            TextButton(onClick={confirm=true},enabled=!resetting){Text(tr("Afgeleide index herstellen"))}
        }
    }
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text(tr("Index herstellen?"))},text={Text(tr("Wis uitsluitend afgeleide relaties en de wachtrij. Bronnen, metadata, favorieten en bevestigde/afgewezen gebruikersbeslissingen blijven intact. SQLite kan vrijgekomen ruimte hergebruiken."))},confirmButton={
        TextButton(onClick={confirm=false;resetting=true;scope.launch{
            try{withContext(Dispatchers.IO){resetDerivedIndex(vm.engine.db);app.getSharedPreferences("logical_catalog",0).edit().remove("sweep_scope").apply()};vm.resourcesChanged();refresh++}
            catch(e:CancellationException){throw e}catch(_:Exception){failure=true}
            finally{resetting=false}
        }}){Text(tr("Herstellen"))}
    },dismissButton={TextButton(onClick={confirm=false}){Text(tr("Annuleren"))}})
}
