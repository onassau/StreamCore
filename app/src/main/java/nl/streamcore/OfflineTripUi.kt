package nl.streamcore

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.streamcore.ipc.*
import java.time.*
import java.time.format.DateTimeFormatter

internal fun offlineLength(minutes:Int)=when{minutes<60->tr("{0} min",minutes);minutes%60==0->tr("{0} u",minutes/60);else->tr("{0} u {1} min",minutes/60,minutes%60)}
internal fun offlineMoment(at:Long,now:Long=System.currentTimeMillis()):String{
    val zone=ZoneId.systemDefault();val then=Instant.ofEpochMilli(at).atZone(zone);val today=Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val time=then.format(DateTimeFormatter.ofPattern("HH:mm"))
    return when(java.time.temporal.ChronoUnit.DAYS.between(today,then.toLocalDate())){
        0L->tr("vandaag {0}",time);1L->tr("morgen {0}",time)
        in 2L..6L->then.format(DateTimeFormatter.ofPattern("EEEE",AppLanguage.locale))+" "+time
        else->then.format(DateTimeFormatter.ofPattern("d MMMM",AppLanguage.locale))+" "+time
    }
}
/** Next morning at seven: a likely moment, and one tap away from any other. */
internal fun newTrip(items:List<OfflineItem>,now:Long=System.currentTimeMillis(),zone:ZoneId=ZoneId.systemDefault())=
    OfflineTrip("",Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1).atTime(7,0).atZone(zone).toInstant().toEpochMilli(),240,items.filter{it.state!=OfflineState.FAILED}.map{it.id}.toSet())
internal fun tripName(trip:OfflineTrip)=trip.name.ifBlank{tr("Mijn reis")}

/** At the top of the Offline library: plan a journey, or see how far it is. */
@Composable internal fun OfflineTripCard(view:OfflineView,travel:OfflineTravel,vm:MainModel,plan:()->Unit,check:()->Unit,kids:()->Unit){
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    var now by remember{mutableLongStateOf(System.currentTimeMillis())}
    LaunchedEffect(Unit){while(true){delay(30_000);now=System.currentTimeMillis()}}
    val trip=travel.trip
    var sure by remember{mutableStateOf(false)}
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)){
        if(trip!=null){
            val mine=view.items.filter{it.id in trip.titles};val done=mine.count{offlineVerdict(it,travel)==OfflineVerdict.GOOD};val ready=mine.count{it.ready}
            Surface(onClick={if(trip.over(now))sure=false else plan()},modifier=Modifier.fillMaxWidth().testTag("offline-trip"),shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surfaceContainerHigh){
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                        Icon(Icons.Default.Luggage,null,tint=MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f)){
                            Text(tripName(trip),style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                            Text(when{trip.over(now)->tr("Weer thuis?");trip.under(now)->tr("Onderweg · aankomst {0}",offlineMoment(trip.arrival,now));else->tr("Vertrek {0} · {1} onderweg",offlineMoment(trip.departure,now),offlineLength(trip.minutes))},style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if(!trip.over(now))Icon(Icons.Default.Edit,tr("Reis aanpassen"),Modifier.size(20.dp))
                    }
                    if(trip.over(now)){
                        Text(tr("Titels blijven staan tot jij ze weghaalt."),style=MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            Button(onClick={scope.launch{OfflineTrips.plan(context,null)}}){Text(tr("Alles bewaren"))}
                            if(vm.canManageSources && mine.isNotEmpty())OutlinedButton(onClick={sure=true}){Text(tr("Opruimen"))}
                        }
                    }else if(mine.isEmpty())Text(tr("Kies wat er meegaat."),style=MaterialTheme.typography.bodyMedium)
                    else{
                        LinearProgressIndicator(progress={mine.sumOf{it.fraction.toDouble()}.toFloat()/mine.size},modifier=Modifier.fillMaxWidth())
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Text(if(done==mine.size)tr("Alles gecontroleerd en klaar") else tr("{0} van {1} klaar",ready,mine.size),Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium)
                            FilledTonalButton(onClick=check,modifier=Modifier.testTag("offline-departure").helpTopic("library.departure")){Icon(if(done==mine.size)Icons.Default.CheckCircle else Icons.Default.FactCheck,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(tr("Vertrekcheck"))}
                        }
                    }
                }
            }
        }
        if(vm.canManageSources)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            if(trip==null)OutlinedButton(onClick=plan,modifier=Modifier.weight(1f).testTag("offline-plan").helpTopic("library.trip")){Icon(Icons.Default.Luggage,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(tr("Reis plannen"),maxLines=1)}
            if(view.ready.isNotEmpty())OutlinedButton(onClick=kids,modifier=Modifier.weight(1f).testTag("offline-kids").helpTopic("library.kids")){Icon(Icons.Default.ChildCare,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(tr("Kinderscherm"),maxLines=1)}
        }
    }
    if(sure && trip!=null){
        val gone=view.items.filter{it.id in trip.titles}
        AlertDialog(onDismissRequest={sure=false},title={Text(tr("Titels van deze reis verwijderen?"))},text={Text(tr("{0} titels, {1}. Je kijkpositie blijft bewaard.",gone.size,offlineSize(gone.sumOf{it.have})))},
            confirmButton={TextButton(onClick={sure=false;vm.removeStored(gone);scope.launch{OfflineTrips.plan(context,null)}}){Text(tr("Verwijderen"))}},dismissButton={TextButton(onClick={sure=false}){Text(tr("Annuleren"))}})
    }
}

@Composable private fun TravelPage(title:String,tag:String,close:()->Unit,content:androidx.compose.foundation.lazy.LazyListScope.()->Unit){
    BackHandler(onBack=close);BackScreenChrome()
    Column(Modifier.fillMaxSize().testTag(tag)){
        Row(Modifier.fillMaxWidth().heightIn(min=52.dp),verticalAlignment=Alignment.CenterVertically){
            IconButton(onClick=close){Icon(Icons.Default.ArrowBack,tr("Terug"))}
            Text(title,Modifier.semantics{heading()},style=MaterialTheme.typography.titleLarge,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
        LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(bottom=28.dp),verticalArrangement=Arrangement.spacedBy(12.dp),content=content)
    }
}
/** A bar with its own words: how much there is of how much is wanted. */
@Composable private fun Measure(label:String,value:String,share:Float,note:String?,wrong:Boolean){
    Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
        Row{Text(label,Modifier.weight(1f),style=MaterialTheme.typography.labelLarge);Text(value,style=MaterialTheme.typography.labelLarge)}
        LinearProgressIndicator(progress={share.coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth().height(6.dp).clip(MaterialTheme.shapes.small),color=if(wrong)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        if(note!=null)Text(note,style=MaterialTheme.typography.bodySmall,color=if(wrong)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class,ExperimentalLayoutApi::class)
@Composable internal fun OfflineTripPage(view:OfflineView,travel:OfflineTravel,vm:MainModel,browse:(MediaKind)->Unit,close:()->Unit){
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    var trip by remember{mutableStateOf(travel.trip ?: newTrip(view.items))}
    // Every change counts at once; there is nothing to forget to save.
    fun set(next:OfflineTrip){trip=next;scope.launch{OfflineTrips.plan(context,next)}}
    LaunchedEffect(Unit){if(travel.trip==null)OfflineTrips.plan(context,trip)}
    // Titles also come along while this page is open; the next change here must not lose them.
    LaunchedEffect(travel.trip?.titles){travel.trip?.let{trip=trip.copy(titles=it.titles)}}
    var day by remember{mutableStateOf(false)};var hour by remember{mutableStateOf(false)};var stop by remember{mutableStateOf(false)}
    val zone=ZoneId.systemDefault();val leave=Instant.ofEpochMilli(trip.departure).atZone(zone)
    val tiles=remember(view.items){offlineTiles(view.items)}
    val mine=view.items.filter{it.id in trip.titles}
    val span=offlineSpan(mine){i->offlineMinutes(i,travel,offlineMedia(i)?.let(vm::storedProgress))}
    val (come,complete)=offlineToCome(mine)
    val devices=rememberAwayDevices(vm);var elsewhere by remember{mutableStateOf(false)}
    if(elsewhere)AwaySheet(listOf("" to awayTitles(mine)),trip.name.ifBlank{tr("Mijn reis")},devices){elsewhere=false}
    var filling by remember{mutableStateOf(false)};var sound by remember{mutableStateOf(false)}
    if(filling)FillSheet(trip,(trip.minutes-span.minutes).coerceAtLeast(30),view.free,vm){filling=false}
    TravelPage(tr("Reis plannen"),"offline-trip-page",close){
        item(key="name"){OutlinedTextField(trip.name,{set(trip.copy(name=it.take(40)))},Modifier.fillMaxWidth(),singleLine=true,label={Text(tr("Waar gaat de reis heen?"))},placeholder={Text(tr("Mijn reis"))})}
        item(key="when"){Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(tr("Vertrek"),style=MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedButton(onClick={day=true},modifier=Modifier.weight(1f)){Icon(Icons.Default.CalendarToday,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(leave.format(DateTimeFormatter.ofPattern("EEE d MMM",AppLanguage.locale)),maxLines=1)}
                OutlinedButton(onClick={hour=true},modifier=Modifier.weight(1f)){Icon(Icons.Default.Schedule,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(leave.format(DateTimeFormatter.ofPattern("HH:mm")),maxLines=1)}
            }
            Text(tr("Hoe lang onderweg?"),style=MaterialTheme.typography.titleSmall)
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                FilledTonalIconButton(onClick={set(trip.copy(minutes=(trip.minutes-30).coerceAtLeast(30)))}){Icon(Icons.Default.Remove,tr("Korter"))}
                Text(offlineLength(trip.minutes),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                FilledTonalIconButton(onClick={set(trip.copy(minutes=(trip.minutes+30).coerceAtMost(OfflineTrip.LENGTHS.last)))}){Icon(Icons.Default.Add,tr("Langer"))}
            }
        }}
        item(key="measure"){Surface(Modifier.fillMaxWidth().animateContentSize().testTag("offline-measure"),shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surfaceContainerHigh){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
            Measure(tr("Kijktijd"),(if(span.exact)"" else "± ")+offlineLength(span.minutes),span.minutes.toFloat()/trip.minutes,
                if(span.minutes>=trip.minutes)tr("Genoeg voor de hele reis") else tr("Nog {0} over",offlineLength(trip.minutes-span.minutes)),false)
            val short=come>view.free
            Measure(tr("Ruimte"),if(come==0L && complete)tr("alles staat er al") else (if(complete)"" else tr("minstens")+" ")+offlineSize(come)+" "+tr("nodig"),if(view.free>0)(come.toDouble()/view.free).toFloat() else if(come>0)1f else 0f,
                if(short)tr("Te weinig opslagruimte") else tr("{0} vrij op dit toestel",offlineSize(view.free)),short)
        }}}
        item(key="along"){Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text(tr("Gaat mee"),style=MaterialTheme.typography.titleSmall)
            Text(tr("Wat je vanaf nu offline klaarzet, gaat vanzelf mee."),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            if(span.minutes<trip.minutes)Button(onClick={filling=true},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("trip-fill").helpTopic("library.fill"),shape=MaterialTheme.shapes.small){Icon(Icons.Default.AutoAwesome,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(tr("Vul de reis voor mij"))}
            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Box{
                    AssistChip(onClick={sound=true},label={Text(offlineLanguage(context,vm.profile,trip).let{if(it.isBlank())tr("Geluid: elke taal") else tr("Geluid: {0}",languageName(it))})},leadingIcon={Icon(Icons.Default.RecordVoiceOver,null,Modifier.size(18.dp))},modifier=Modifier.testTag("trip-sound"))
                    DropdownMenu(sound,{sound=false}){for((code,name) in languageOptions().filter{it.first!="original" && it.first!="off"})DropdownMenuItem(text={Text(if(code.isBlank())tr("Zoals in de speler") else name)},onClick={sound=false;set(trip.copy(language=code))})}
                }
                AssistChip(onClick={browse(MediaKind.MOVIE)},label={Text(tr("Films kiezen"))},leadingIcon={Icon(Icons.Default.Movie,null,Modifier.size(18.dp))})
                AssistChip(onClick={browse(MediaKind.SERIES)},label={Text(tr("Series kiezen"))},leadingIcon={Icon(Icons.Default.VideoLibrary,null,Modifier.size(18.dp))})
            }
        }}
        items(tiles,key={"trip:"+it.key}){tile->
            val ids=tile.items.map{it.id};val along=ids.count{it in trip.titles}
            Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).toggleable(along>0,role=Role.Checkbox){on->set(trip.copy(titles=if(on)trip.titles+ids else trip.titles-ids.toSet()))}.testTag("offline-trip-title").padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                TravelPoster(tile)
                Column(Modifier.weight(1f)){
                    Text(tile.title,style=MaterialTheme.typography.titleSmall,maxLines=2,overflow=TextOverflow.Ellipsis)
                    Text(if(tile.series)(if(along in 1 until ids.size)tr("{0} van {1} afleveringen",along,ids.size) else if(ids.size==1)tr("1 aflevering") else tr("{0} afleveringen",ids.size)) else offlineLabel(tile.items[0]),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
                Checkbox(along>0,null)
            }
        }
        if(devices.isNotEmpty() && mine.isNotEmpty())item(key="away"){OutlinedButton(onClick={elsewhere=true},modifier=Modifier.fillMaxWidth().testTag("trip-away")){Icon(Icons.Default.TabletAndroid,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(tr("Ook klaarzetten op een ander toestel"))}}
        item(key="stop"){TextButton(onClick={stop=true}){Text(tr("Reis verwijderen"))}}
    }
    if(day){
        val pick=rememberDatePickerState(leave.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(onDismissRequest={day=false},confirmButton={TextButton(onClick={day=false;pick.selectedDateMillis?.let{set(trip.copy(departure=Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().atTime(leave.toLocalTime()).atZone(zone).toInstant().toEpochMilli()))}}){Text("OK")}},dismissButton={TextButton(onClick={day=false}){Text(tr("Annuleren"))}}){DatePicker(pick)}
    }
    if(hour){
        val pick=rememberTimePickerState(leave.hour,leave.minute,true)
        AlertDialog(onDismissRequest={hour=false},title={Text(tr("Vertrek"))},text={TimeInput(pick)},confirmButton={TextButton(onClick={hour=false;set(trip.copy(departure=leave.toLocalDate().atTime(pick.hour,pick.minute).atZone(zone).toInstant().toEpochMilli()))}){Text("OK")}},dismissButton={TextButton(onClick={hour=false}){Text(tr("Annuleren"))}})
    }
    if(stop)AlertDialog(onDismissRequest={stop=false},title={Text(tr("Reis verwijderen?"))},text={Text(tr("Alleen het plan verdwijnt. Je titels blijven staan."))},
        confirmButton={TextButton(onClick={stop=false;scope.launch{OfflineTrips.plan(context,null);close()}}){Text(tr("Verwijderen"))}},dismissButton={TextButton(onClick={stop=false}){Text(tr("Annuleren"))}})
}
@Composable private fun TravelPoster(tile:OfflineTile){
    Surface(Modifier.width(46.dp).aspectRatio(2f/3f),shape=MaterialTheme.shapes.small,color=MaterialTheme.colorScheme.surfaceVariant){
        rememberOfflinePoster(tile.items[0])?.let{Image(it,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)}
    }
}

/** Share of the battery and whether it is filling; null when the device does not tell, such as a TV. */
internal fun batteryState(context:Context):Pair<Int,Boolean>?{
    val now=context.registerReceiver(null,IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
    val level=now.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);val scale=now.getIntExtra(BatteryManager.EXTRA_SCALE,-1)
    if(level<0 || scale<=0 || !now.getBooleanExtra(BatteryManager.EXTRA_PRESENT,true))return null
    return level*100/scale to (now.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0)
}

/** Certainty before the door closes: a piece of every title plays from the device itself, whether there is internet or not. */
@Composable internal fun OfflineDeparturePage(view:OfflineView,travel:OfflineTravel,vm:MainModel,close:()->Unit){
    val context=LocalContext.current;val trip=travel.trip
    LaunchedEffect(trip==null){if(trip==null)close()}
    if(trip==null)return
    val mine=view.items.filter{it.id in trip.titles};val wish=remember(trip){offlineLanguage(context,vm.profile,trip)}
    var trying by remember{mutableStateOf<String?>(null)};var silent by remember{mutableStateOf(setOf<String>())};var round by remember{mutableIntStateOf(0)}
    var battery by remember{mutableStateOf(batteryState(context))}
    LaunchedEffect(Unit){while(true){battery=batteryState(context);delay(5_000)}}
    val todo=mine.filter{offlineVerdict(it,travel)==OfflineVerdict.CHECK && it.id !in silent}.map{it.id}
    // A film that somebody watches comes first; the check goes on afterwards.
    LaunchedEffect(todo.firstOrNull(),round,vm.playing==null){
        val item=mine.firstOrNull{it.id==todo.firstOrNull()} ?: return@LaunchedEffect
        if(vm.playing!=null)return@LaunchedEffect
        trying=item.id
        try{
            val found=OfflineTrips.probe(context,item)
            if(found==null)silent=silent+item.id else OfflineTrips.checked(context,item.id,found)
        }finally{trying=null}
    }
    val good=mine.count{offlineVerdict(it,travel)==OfflineVerdict.GOOD};val all=mine.isNotEmpty() && good==mine.size
    val low=battery?.let{(share,filling)->share<80 && !filling}==true
    TravelPage(tr("Klaar voor vertrek?"),"offline-departure-page",close){
        item(key="head"){Surface(Modifier.fillMaxWidth(),shape=MaterialTheme.shapes.large,color=if(all)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh){
            Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
                if(trying!=null)CircularProgressIndicator(Modifier.size(36.dp),strokeWidth=3.dp) else Icon(if(all)Icons.Default.CheckCircle else Icons.Default.Luggage,null,Modifier.size(36.dp))
                Column(Modifier.weight(1f)){
                    Text(when{all->tr("Alles staat klaar");mine.isEmpty()->tr("Nog niets gekozen");else->tr("{0} van {1} gecontroleerd",good,mine.size)},style=MaterialTheme.typography.titleLarge)
                    Text(tripName(trip)+" · "+tr("vertrek {0}",offlineMoment(trip.departure)),style=MaterialTheme.typography.bodyMedium)
                }
            }
        }}
        item(key="how"){SettingsNote(tr("Van elke titel speelt een stukje vanaf dit toestel zelf, dus zonder internet."))}
        battery?.let{(share,filling)->item(key="battery"){DepartureRow({Icon(if(filling)Icons.Default.BatteryChargingFull else if(low)Icons.Default.BatteryAlert else Icons.Default.BatteryFull,null,tint=if(low)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)},
            tr("Accu {0}%",share),if(filling)tr("Wordt opgeladen") else if(low)tr("Leg dit toestel aan de lader") else tr("Genoeg geladen"))}}
        items(mine,key={"check:"+it.id}){item->
            val verdict=offlineVerdict(item,travel);val known=travel.check(item)
            DepartureRow({when{
                trying==item.id->CircularProgressIndicator(Modifier.size(24.dp),strokeWidth=2.5.dp)
                verdict==OfflineVerdict.GOOD->Icon(Icons.Default.CheckCircle,null,tint=MaterialTheme.colorScheme.primary)
                verdict==OfflineVerdict.BAD || item.id in silent->Icon(Icons.Default.ErrorOutline,null,tint=MaterialTheme.colorScheme.error)
                verdict==OfflineVerdict.BUSY->Icon(Icons.Default.Downloading,null)
                else->Icon(Icons.Default.Schedule,null)
            }},(if(item.card.series.isNotBlank())item.card.series+" · "+tr("S{0} A{1}",item.card.season,item.card.episode) else item.card.title),when{
                trying==item.id->tr("Speelt een stukje…")
                verdict==OfflineVerdict.GOOD->listOfNotNull(tr("Speelt goed"),wish.takeIf{it.isNotBlank() && offlineSpeaks(known!!.audio,it)==false}?.let{tr("niet in het {0}",languageName(it))},known!!.duration.takeIf{it>0}?.let{offlineLength(((it+30_000)/60_000).toInt().coerceAtLeast(1))},known.audio.takeIf{it.isNotEmpty()}?.let{l->tr("geluid: {0}",l.map(::languageName).distinct().take(3).joinToString())}).joinToString(" · ")
                verdict==OfflineVerdict.BAD && known!=null->tr("Speelt niet op dit toestel. Kies een andere versie.")
                item.id in silent->tr("De add-on antwoordt niet")
                verdict==OfflineVerdict.CHECK->tr("Wordt zo gecontroleerd")
                else->offlineLabel(item)
            })
        }
        if(mine.any{travel.check(it)?.plays==false} || silent.isNotEmpty())item(key="again"){OutlinedButton(onClick={silent=emptySet();vm.checkAgain(mine);round++}){Text(tr("Opnieuw controleren"))}}
    }
}
@Composable private fun DepartureRow(icon:@Composable ()->Unit,title:String,text:String){
    Row(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
        Box(Modifier.size(28.dp),contentAlignment=Alignment.Center){icon()}
        Column(Modifier.weight(1f)){Text(title,style=MaterialTheme.typography.titleSmall,maxLines=2,overflow=TextOverflow.Ellipsis);Text(text,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
    }
}
