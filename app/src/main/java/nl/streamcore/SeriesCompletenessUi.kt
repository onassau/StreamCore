package nl.streamcore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.flowOn
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dutch=Locale("nl")
internal fun shortDay(day:LocalDate)=day.format(DateTimeFormatter.ofPattern(if(day.year==LocalDate.now().year)"d MMM" else "d MMM yyyy",dutch))
private class SeriesView(val plan:SeriesPlan,val stock:EpisodeInventory,val status:SeriesStatus)
@Composable private fun rememberSeriesView(ref:String?,vm:MainModel):SeriesView?{
    val context=LocalContext.current.applicationContext
    if(ref==null)return null
    val engine=remember(context){Schedules.engine(context)}
    val plan by remember(engine,ref){engine.observe(ref).flowOn(Dispatchers.IO)}.collectAsState(initial=null)
    var view by remember(ref){mutableStateOf<SeriesView?>(null)}
    val read=vm.episodeRevision
    LaunchedEffect(plan,read){
        val p=plan ?: return@LaunchedEffect
        view=withContext(Dispatchers.IO){val stock=engine.inventory(ref,vm::observedEpisodes);SeriesView(p,stock,seriesStatus(p.episodes,stock.found.keys,LocalDate.now()))}
    }
    return view
}
/** One line on the series page: how much of what was released is here. Nothing is requested until the user asks. */
@Composable internal fun SeriesCompleteness(series:Media,vm:MainModel){
    val context=LocalContext.current.applicationContext
    var ref by remember(series.source,series.id){mutableStateOf<String?>(null)}
    var open by remember(series.source,series.id){mutableStateOf(false)}
    LaunchedEffect(series.source,series.id){ref=withContext(Dispatchers.IO){runCatching{Schedules.engine(context).identify(MetadataFilterIdentity.from(series))}.getOrNull()}}
    val id=ref ?: return
    val view=rememberSeriesView(id,vm)
    val ready=view?.takeIf{it.plan.row.fetchedAt>0}
    Row(Modifier.fillMaxWidth().clickable(onClickLabel="Volledigheid bekijken"){open=true}.padding(vertical=6.dp).testTag("series-completeness"),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Icon(if(ready?.status?.complete==true)Icons.Default.CheckCircle else Icons.Default.PlaylistAddCheck,null,Modifier.size(20.dp),tint=if(ready?.status?.complete==true)AvailableGreen else MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)){
            Text(if(ready==null)"Is deze serie compleet?" else completeLabel(ready),style=MaterialTheme.typography.bodyMedium)
            ready?.status?.next?.let{Text("Volgende: S${it.key.season} A${it.key.number} op ${shortDay(it.date!!)}",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        }
        Icon(Icons.Default.ChevronRight,null)
    }
    if(open)AlertDialog(onDismissRequest={open=false},title={Text("Seizoenen en afleveringen")},
        text={Column(Modifier.heightIn(max=460.dp).verticalScroll(rememberScrollState())){EpisodeOverview(id,vm,series){m->open=false;vm.openSeries(m)}}},
        confirmButton={TextButton(onClick={open=false}){Text("Sluiten")}})
}
private fun completeLabel(v:SeriesView)=when{
    v.status.released==0->"Nog geen afleveringen uitgebracht"
    v.status.complete->"Compleet · ${v.status.released} afleveringen"
    else->"${v.status.available} van ${v.status.released} afleveringen beschikbaar"
}
/** Seasons of one series, also when it is not in the catalog. [current] is the version that is open now. */
@Composable internal fun EpisodeOverview(ref:String,vm:MainModel,current:Media?,openSeries:(Media)->Unit){
    val context=LocalContext.current.applicationContext
    val coroutine=rememberCoroutineScope()
    val view=rememberSeriesView(ref,vm)
    var busy by remember(ref){mutableStateOf(false)}
    var problem by remember(ref){mutableStateOf<String?>(null)}
    var links by remember(ref){mutableStateOf<List<Media>>(emptyList())}
    LaunchedEffect(ref){links=withContext(Dispatchers.IO){Collections.engine(context).links(ref).filter{it.confirmed}.map{vm.engine.crypto.media(it.row)}}}
    fun update(){coroutine.launch{busy=true;problem=null;try{problem=Schedules.refresh(context,ref,0)}finally{busy=false}}}
    fun check(){coroutine.launch{
        busy=true;problem=null
        try{
            val keys=view?.stock?.unchecked.orEmpty()
            val failed=links.filter{PhysicalCatalogKey(it.source,it.id) in keys}.take(10).filterNot{vm.checkEpisodes(it)}
            if(failed.isNotEmpty())problem="Geen antwoord van "+failed.map{m->vm.sources.find{it.id==m.source}?.name ?: "een bron"}.distinct().joinToString()+"."
        }finally{busy=false}
    }}
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        val ready=view?.takeIf{it.plan.row.fetchedAt>0}
        if(ready==null){
            Text("Vraag de seizoenen en uitzenddata op via de gekoppelde add-on. Die krijgt alleen het nummer van deze serie; vergelijken gebeurt op dit apparaat.",style=MaterialTheme.typography.bodyMedium)
            Button(enabled=!busy,onClick=::update){Text("Afleveringen opvragen")}
        }else{
            val stock=ready.stock;val status=ready.status
            Text(if(stock.known)completeLabel(ready) else if(stock.unchecked.isNotEmpty())"${status.released} afleveringen uitgebracht. Je bronnen zijn nog niet gecontroleerd." else "${status.released} afleveringen uitgebracht. Deze serie staat niet in je catalogus.",style=MaterialTheme.typography.titleMedium)
            if(stock.unchecked.isNotEmpty())OutlinedButton(enabled=!busy,onClick=::check){Text(if(stock.known)"Ook ${stock.unchecked.size} andere ${if(stock.unchecked.size==1)"versie" else "versies"} controleren" else "Bronnen controleren")}
            val own=current?.let{PhysicalCatalogKey(it.source,it.id)}
            for(s in status.seasons){
                Column(verticalArrangement=Arrangement.spacedBy(2.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Text("Seizoen ${s.season}",Modifier.weight(1f),style=MaterialTheme.typography.titleSmall)
                        if(s.complete && stock.known)Icon(Icons.Default.CheckCircle,"Compleet",Modifier.size(16.dp),tint=AvailableGreen)
                        Text(if(s.released==0)" nog niet uit" else if(stock.known)" ${s.available} van ${s.released}" else " ${s.released}",style=MaterialTheme.typography.labelLarge)
                    }
                    if(stock.known && s.missing.isNotEmpty())Text("Ontbreekt: "+episodeRanges(s.missing),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)
                    s.upcoming.firstOrNull()?.let{Text((if(it.date==null)"A${it.key.number}: datum onbekend" else "A${it.key.number} op ${shortDay(it.date)}")+if(s.upcoming.size>1)" · nog ${s.upcoming.size-1} daarna" else "",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                    // Another source may fill the gaps of the version that is open.
                    if(own!=null)stock.found.filter{(k,where)->k.season==s.season && own !in where}.flatMap{(k,where)->where.map{it to k.number}}.groupBy({it.first},{it.second}).forEach{(key,numbers)->
                        links.firstOrNull{it.source==key.source && it.id==key.id}?.let{m->
                            Text("Wel bij ${vm.sources.find{it.id==m.source}?.name ?: "een andere bron"}: ${episodeRanges(numbers)}",Modifier.fillMaxWidth().clickable(onClickLabel="Deze versie openen"){openSeries(m)}.padding(vertical=4.dp),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            if(!ready.plan.row.complete)SettingsNote("De bron gaf niet voor elk seizoen antwoord.")
            SettingsNote("Vergeleken op seizoen- en afleveringsnummer; specials tellen niet mee. Een bron die anders nummert, kan afwijken.")
            TextButton(enabled=!busy,onClick=::update){Icon(Icons.Default.Refresh,null,Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text("Bijgewerkt ${shortDay(java.time.Instant.ofEpochMilli(ready.plan.row.fetchedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate())} · vernieuwen")}
        }
        problem?.let{Text(it,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)}
    }
}
