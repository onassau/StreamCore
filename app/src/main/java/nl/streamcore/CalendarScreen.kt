package nl.streamcore

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val nl get()=AppLanguage.locale
private fun CalendarState.icon()=when(this){
    CalendarState.AVAILABLE->Icons.Default.CheckCircle;CalendarState.PARTLY->Icons.Default.IncompleteCircle;CalendarState.POSSIBLE,CalendarState.UNKNOWN->Icons.Default.HelpOutline
    CalendarState.UPCOMING->Icons.Default.Schedule;CalendarState.MISSING->Icons.Default.RadioButtonUnchecked
}
@Composable private fun CalendarState.tint()=when(this){
    CalendarState.AVAILABLE->AvailableGreen;CalendarState.PARTLY,CalendarState.POSSIBLE->Availability.POSSIBLE.color()
    CalendarState.UPCOMING->MaterialTheme.colorScheme.tertiary;else->MaterialTheme.colorScheme.onSurfaceVariant
}
/** Release dates that are on the device: watchlist, own lists and followed series. Turning a page requests nothing. */
@Composable internal fun CalendarPage(c:DiscoveryContext){
    val context=LocalContext.current.applicationContext
    val engine=remember(context){Schedules.engine(context)}
    val coroutine=rememberCoroutineScope()
    val today=remember{LocalDate.now()}
    var monthText by rememberSaveable{mutableStateOf(YearMonth.from(today).toString())}
    val month=YearMonth.parse(monthText)
    var grid by rememberSaveable{mutableStateOf(false)}
    var kind by rememberSaveable{mutableStateOf("")}
    var day by rememberSaveable{mutableStateOf<String?>(null)}
    var entries by remember{mutableStateOf<Pair<YearMonth,List<CalendarEntry>>?>(null)}
    var followed by remember{mutableStateOf<List<String>?>(null)}
    var busy by remember{mutableStateOf<String?>(null)}
    var problem by remember{mutableStateOf<String?>(null)}
    var automatic by remember(c.vm.profile){mutableStateOf(Schedules.automatic(context,c.vm.profile))}
    val read=c.vm.episodeRevision
    LaunchedEffect(month,read,c.vm.profile){
        c.vm.engine.db.invalidationTracker.createFlow("external_schedule","external_episode","external_title","external_watch","personal_library_entries","media_collection").collect{
            withContext(Dispatchers.IO){
                val series=engine.followed(c.vm.profile.id);followed=series
                entries=month to engine.calendar(c.vm.profile.id,month.atDay(1),month.plusMonths(1).atDay(1),today,series,c.vm::observedEpisodes)
            }
            delay(1500)
        }
    }
    fun update(){coroutine.launch{
        problem=null
        try{
            // Everything that is due; a series that was read today is not asked for again.
            val refs=withContext(Dispatchers.IO){engine.due(followed.orEmpty())}
            for((i,ref) in refs.withIndex()){busy=tr("Serie {0} van {1}",i+1,refs.size);Schedules.refresh(context,ref,0)?.let{problem=it};if(problem!=null)break}
            if(refs.isEmpty())problem=tr("Alles is vandaag al bijgewerkt.")
        }finally{busy=null}
    }}
    val shown=entries?.takeIf{it.first==month}?.second?.filter{kind.isBlank() || it.kind==kind}
    val chosen=day?.let(LocalDate::parse)?.takeIf{YearMonth.from(it)==month}
    Column(Modifier.widthIn(max=900.dp).fillMaxSize()){
        SettingsBar(tr("Releasekalender"),c.nav::back,c.nav::close){
            IconButton(onClick={grid=!grid;day=null}){Icon(if(grid)Icons.Default.ViewAgenda else Icons.Default.CalendarMonth,if(grid)tr("Als lijst tonen") else tr("Als maand tonen"))}
        }
        Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically){
            IconButton(onClick={monthText=month.minusMonths(1).toString();day=null}){Icon(Icons.Default.ChevronLeft,tr("Vorige maand"))}
            Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy",nl)).replaceFirstChar{it.uppercase()},Modifier.weight(1f).semantics{heading()},style=MaterialTheme.typography.titleLarge)
            if(month!=YearMonth.from(today) || chosen!=null)TextButton(onClick={monthText=YearMonth.from(today).toString();day=if(grid)today.toString() else null}){Text(tr("Vandaag"))}
            IconButton(onClick={monthText=month.plusMonths(1).toString();day=null}){Icon(Icons.Default.ChevronRight,tr("Volgende maand"))}
        }
        LazyColumn(Modifier.weight(1f).testTag("calendar"),contentPadding=PaddingValues(start=16.dp,end=16.dp,bottom=28.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            item{Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("" to tr("Alles"),"MOVIE" to tr("Films"),"SERIES" to tr("Series")).forEach{(k,label)->FilterChip(kind==k,{kind=k},label={Text(label)})}}}
            if(shown==null){item{LinearProgressIndicator(Modifier.fillMaxWidth())};return@LazyColumn}
            if(grid)item{MonthGrid(month,today,chosen,shown.groupBy{it.date}){day=if(day==it.toString())null else it.toString()}}
            val visible=if(chosen==null)shown else shown.filter{it.date==chosen}
            if(visible.isEmpty())item{Text(if(chosen!=null)tr("Geen releases op deze dag.") else tr("Geen releases in deze maand. Zet films en series op je watchlist, of voeg een lijst met komende titels toe."),Modifier.padding(vertical=16.dp),color=MaterialTheme.colorScheme.onSurfaceVariant)}
            for((date,rows) in visible.groupBy{it.date}){
                item(key="d:$date"){Text(if(date==today)tr("Vandaag") else if(date==today.plusDays(1))tr("Morgen") else date.format(DateTimeFormatter.ofPattern("EEEE d MMMM",nl)).replaceFirstChar{it.uppercase()},Modifier.padding(top=8.dp).semantics{heading()},style=MaterialTheme.typography.titleMedium,color=if(date==today)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground)}
                items(rows,key={it.key}){e->
                    Row(Modifier.fillMaxWidth().clickable(onClickLabel=tr("Details")){c.openExternal(e.ref)},verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                        ExternalPoster(e.ref,"",Modifier.width(46.dp).aspectRatio(2f/3f))
                        Column(Modifier.weight(1f)){
                            Text(e.title,style=MaterialTheme.typography.titleSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                            Text(e.detail,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
                            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){Icon(e.state.icon(),null,Modifier.size(13.dp),tint=e.state.tint());Text(e.state.label,style=MaterialTheme.typography.labelSmall)}
                        }
                        Icon(Icons.Default.ChevronRight,null)
                    }
                }
            }
            item{
                Column(Modifier.padding(top=16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    HorizontalDivider()
                    val count=followed?.size
                    Text(if(count==null)tr("Series die je volgt") else if(count==1)tr("Je volgt 1 serie") else tr("Je volgt {0} series",count),style=MaterialTheme.typography.titleMedium)
                    SettingsNote(tr("Dit zijn de herkende series op je watchlist en in je favorieten. De add-on krijgt alleen hun nummer, niet wat je kijkt of welke bronnen je hebt."))
                    ToggleRow(tr("Automatisch bijhouden, zolang StreamCore open is"),automatic){automatic=it;Schedules.setAutomatic(context,c.vm.profile,it)}
                    OutlinedButton(enabled=busy==null && !followed.isNullOrEmpty(),onClick=::update){Text(busy ?: tr("Nu bijwerken"))}
                    problem?.let{Text(it,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                }
            }
        }
    }
}
@Composable private fun MonthGrid(month:YearMonth,today:LocalDate,chosen:LocalDate?,days:Map<LocalDate,List<CalendarEntry>>,select:(LocalDate)->Unit){
    val first=month.atDay(1);val offset=first.dayOfWeek.value-1
    Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
        Row{listOf(tr("ma"),tr("di"),tr("wo"),tr("do"),tr("vr"),tr("za"),tr("zo")).forEach{Text(it,Modifier.weight(1f),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant,textAlign=androidx.compose.ui.text.style.TextAlign.Center)}}
        for(week in 0 until (offset+month.lengthOfMonth()+6)/7)Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
            for(column in 0..6){
                val number=week*7+column-offset+1
                if(number !in 1..month.lengthOfMonth()){Spacer(Modifier.weight(1f));continue}
                val date=month.atDay(number);val rows=days[date].orEmpty()
                Column(Modifier.weight(1f).height(48.dp).clip(MaterialTheme.shapes.small).background(if(date==chosen)MaterialTheme.colorScheme.primaryContainer else if(rows.isNotEmpty())MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceContainer)
                    .clickable{select(date)}.semantics(mergeDescendants=true){contentDescription=date.format(DateTimeFormatter.ofPattern("d MMMM",nl))+", "+if(rows.isEmpty())tr("geen releases") else tr("{0} releases",rows.size)},horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                    Text("$number",style=MaterialTheme.typography.labelLarge,color=if(date==today)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    if(rows.isNotEmpty())Text("${rows.size}",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
