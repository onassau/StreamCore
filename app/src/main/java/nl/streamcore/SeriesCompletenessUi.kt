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

private val dutch get()=AppLanguage.locale
internal fun shortDay(day:LocalDate)=day.format(DateTimeFormatter.ofPattern(if(day.year==LocalDate.now().year)"d MMM" else "d MMM yyyy",dutch))
internal class SeriesView(val plan:SeriesPlan,val stock:EpisodeInventory,val status:SeriesStatus,val links:List<Media>)
/** The title that the matching accepted for this series. [matched] changes when a match arrives while the page is open. */
@Composable internal fun rememberSeriesRef(series:Media,matched:String?):String?{
    val context=LocalContext.current.applicationContext
    var ref by remember(series.source,series.id){mutableStateOf<String?>(null)}
    LaunchedEffect(series.source,series.id,matched){ref=withContext(Dispatchers.IO){runCatching{Schedules.engine(context).identify(MetadataFilterIdentity.from(series))}.getOrNull()}}
    return ref
}
/** [automatic]: whoever lets the add-on describe titles gets the episodes of an opened series as well, at most once a day. */
@Composable internal fun rememberSeriesView(ref:String?,vm:MainModel,automatic:Boolean=false):SeriesView?{
    val context=LocalContext.current.applicationContext
    if(ref==null)return null
    val engine=remember(context){Schedules.engine(context)}
    val plan by remember(engine,ref){engine.observe(ref).flowOn(Dispatchers.IO)}.collectAsState(initial=null)
    var view by remember(ref){mutableStateOf<SeriesView?>(null)}
    val read=vm.episodeRevision
    LaunchedEffect(plan,read){
        val p=plan ?: return@LaunchedEffect
        view=withContext(Dispatchers.IO){
            val stock=engine.inventory(ref,vm::observedEpisodes)
            val links=Collections.engine(context).links(ref).filter{it.confirmed}.map{vm.engine.crypto.media(it.row)}
            SeriesView(p,stock,seriesStatus(p.episodes,stock.found.keys,LocalDate.now()),links)
        }
    }
    LaunchedEffect(ref,automatic){
        if(!automatic || !MetadataPreferences(context).automatic())return@LaunchedEffect
        try{
            if(withContext(Dispatchers.IO){Collections.extension(context)!=null && engine.due(listOf(ref)).isNotEmpty()})Schedules.refresh(context,ref,0)
        }catch(e:CancellationException){throw e}catch(_:Exception){/* Optional knowledge; the seasons of the source stay. */}
    }
    return view
}
/** One line on the series page: how much of what was released is here. */
@Composable internal fun SeriesCompleteness(series:Media,vm:MainModel,matched:String?=null){
    val ref=rememberSeriesRef(series,matched)
    var open by remember(series.source,series.id){mutableStateOf(false)}
    val id=ref ?: return
    val view=rememberSeriesView(id,vm)
    val ready=view?.takeIf{it.plan.row.fetchedAt>0}
    Row(Modifier.fillMaxWidth().clickable(onClickLabel=tr("Volledigheid bekijken")){open=true}.padding(vertical=6.dp).testTag("series-completeness"),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Icon(if(ready?.status?.complete==true)Icons.Default.CheckCircle else Icons.Default.PlaylistAddCheck,null,Modifier.size(20.dp),tint=if(ready?.status?.complete==true)AvailableGreen else MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)){
            Text(if(ready==null)tr("Is deze serie compleet?") else completeLabel(ready),style=MaterialTheme.typography.bodyMedium)
            ready?.status?.next?.let{Text(tr("Volgende: S{0} A{1} op {2}",it.key.season,it.key.number,shortDay(it.date!!)),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        }
        Icon(Icons.Default.ChevronRight,null)
    }
    if(open)AlertDialog(onDismissRequest={open=false},title={Text(tr("Seizoenen en afleveringen"))},
        text={Column(Modifier.heightIn(max=460.dp).verticalScroll(rememberScrollState())){EpisodeOverview(id,vm,series){m->open=false;vm.openSeries(m)}}},
        confirmButton={TextButton(onClick={open=false}){Text(tr("Sluiten"))}})
}
private fun completeLabel(v:SeriesView)=when{
    v.status.released==0->tr("Nog geen afleveringen uitgebracht")
    v.status.complete->tr("Compleet · {0} afleveringen",v.status.released)
    else->tr("{0} van {1} afleveringen beschikbaar",v.status.available,v.status.released)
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
            if(failed.isNotEmpty())problem=tr("Geen antwoord van ")+failed.map{m->vm.sources.find{it.id==m.source}?.name ?: tr("een bron")}.distinct().joinToString()+"."
        }finally{busy=false}
    }}
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        val ready=view?.takeIf{it.plan.row.fetchedAt>0}
        if(ready==null){
            Text(tr("Vraag de seizoenen en uitzenddata op via de gekoppelde add-on. Die krijgt alleen het nummer van deze serie; vergelijken gebeurt op dit apparaat."),style=MaterialTheme.typography.bodyMedium)
            Button(enabled=!busy,onClick=::update){Text(tr("Afleveringen opvragen"))}
        }else{
            val stock=ready.stock;val status=ready.status
            Text(if(stock.known)completeLabel(ready) else if(stock.unchecked.isNotEmpty())tr("{0} afleveringen uitgebracht. Je bronnen zijn nog niet gecontroleerd.",status.released) else tr("{0} afleveringen uitgebracht. Deze serie staat niet in je catalogus.",status.released),style=MaterialTheme.typography.titleMedium)
            if(stock.unchecked.isNotEmpty())OutlinedButton(enabled=!busy,onClick=::check){Text(if(stock.known)tr("Ook {0} andere {1} controleren",stock.unchecked.size,if(stock.unchecked.size==1)tr("versie") else tr("versies")) else tr("Bronnen controleren"))}
            val own=current?.let{PhysicalCatalogKey(it.source,it.id)}
            for(s in status.seasons){
                Column(verticalArrangement=Arrangement.spacedBy(2.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Text(tr("Seizoen {0}",s.season),Modifier.weight(1f),style=MaterialTheme.typography.titleSmall)
                        if(s.complete && stock.known)Icon(Icons.Default.CheckCircle,tr("Compleet"),Modifier.size(16.dp),tint=AvailableGreen)
                        Text(if(s.released==0)tr(" nog niet uit") else if(stock.known)tr(" {0} van {1}",s.available,s.released) else " ${s.released}",style=MaterialTheme.typography.labelLarge)
                    }
                    if(stock.known && s.missing.isNotEmpty())Text(tr("Ontbreekt: ")+episodeRanges(s.missing),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)
                    s.upcoming.firstOrNull()?.let{Text((if(it.date==null)tr("A{0}: datum onbekend",it.key.number) else tr("A{0} op {1}",it.key.number,shortDay(it.date)))+if(s.upcoming.size>1)tr(" · nog {0} daarna",s.upcoming.size-1) else "",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                    // Another source may fill the gaps of the version that is open.
                    if(own!=null)stock.found.filter{(k,where)->k.season==s.season && own !in where}.flatMap{(k,where)->where.map{it to k.number}}.groupBy({it.first},{it.second}).forEach{(key,numbers)->
                        links.firstOrNull{it.source==key.source && it.id==key.id}?.let{m->
                            Text(tr("Wel bij {0}: {1}",vm.sources.find{it.id==m.source}?.name ?: tr("een andere bron"),episodeRanges(numbers)),Modifier.fillMaxWidth().clickable(onClickLabel=tr("Deze versie openen")){openSeries(m)}.padding(vertical=4.dp),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            if(!ready.plan.row.complete)SettingsNote(tr("De bron gaf niet voor elk seizoen antwoord."))
            SettingsNote(tr("Vergeleken op seizoen- en afleveringsnummer; specials tellen niet mee. Een bron die anders nummert, kan afwijken."))
            TextButton(enabled=!busy,onClick=::update){Icon(Icons.Default.Refresh,null,Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text(tr("Bijgewerkt {0} · vernieuwen",shortDay(java.time.Instant.ofEpochMilli(ready.plan.row.fetchedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate())))}
        }
        problem?.let{Text(it,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)}
    }
}
