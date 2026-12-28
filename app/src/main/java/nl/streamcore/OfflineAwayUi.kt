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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import nl.streamcore.ipc.OfflineItem
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** One title to make ready elsewhere; [media] is a film, or a series with the chosen [episodes]. */
internal data class AwayTitle(val media:Media,val title:String,val episodes:Set<EpisodeKey> = emptySet())
/** The titles of the shelf as they are asked elsewhere: episodes together, under their series. */
internal fun awayTitles(items:List<OfflineItem>):List<AwayTitle> = offlineTiles(items).mapNotNull{tile->
    val media=tile.items.mapNotNull(::offlineMedia);val first=media.firstOrNull() ?: return@mapNotNull null
    if(first.kind==MediaKind.MOVIE)AwayTitle(first,tile.title)
    else AwayTitle(first.copy(id=first.seriesId,kind=MediaKind.SERIES,title=tile.title,url=""),tile.title,awayKeys(media)).takeIf{it.episodes.isNotEmpty()}
}
internal fun awayKeys(episodes:List<Media>)=episodes.mapNotNull{m->episodeNumber(m).let{n->if(n.season!=null && n.episode!=null)EpisodeKey(n.season,n.episode) else null}}.toSet()

/** The paired devices, while titles may be made ready there from here. Empty hides everything. */
@Composable internal fun rememberAwayDevices(vm:MainModel):List<SyncDevice>{
    val context=LocalContext.current.applicationContext;val view by OfflineShelf.state.collectAsState()
    val on=vm.canManageSources && (view.linked || remember{OfflineAway.wanted(context)})
    var devices by remember{mutableStateOf(emptyList<SyncDevice>())}
    LaunchedEffect(on){devices=if(on)OfflineAway.devices(context) else emptyList()}
    return devices
}
@Composable private fun rememberAwayStates(wishes:List<AwayWish>):Map<String,PeerSyncState>{
    val context=LocalContext.current.applicationContext;val refs=wishes.map{it.id}
    return remember(refs){if(refs.isEmpty())flowOf(emptyMap()) else MetadataCacheDb.get(context).knowledge().watchPeersOf(refs).map{rows->rows.associate{it.ref to (runCatching{PeerSyncState.valueOf(it.state)}.getOrNull() ?: PeerSyncState.FAILED)}}}.collectAsState(emptyMap()).value
}

/** The answer of the other device when there is one, and otherwise how far the question is. */
internal fun awayText(wish:AwayWish,state:PeerSyncState?):String{
    val report=wish.current
    if(report!=null && (state==null || state.done || state.pending && report.items.isNotEmpty()))return when{
        wish.kind==MediaKind.MOVIE.name->awayPart(report.items.values.first())
        report.ready==wish.size->tr("Alle {0} staan klaar",wish.size)
        report.items.values.all{it.settled}->tr("{0} van {1} staan klaar",report.ready,wish.size)+" · "+tr("de rest is daar niet beschikbaar")
        report.items.values.any{it==AwayState.FAILED}->tr("{0} van {1} staan klaar",report.ready,wish.size)+" · "+tr("daar ging iets mis")
        report.ready==0->tr("Onderweg")
        else->tr("{0} van {1} staan klaar",report.ready,wish.size)
    }
    return when(state){
        null,PeerSyncState.IDLE,PeerSyncState.PLANNED,PeerSyncState.WAITING->tr("Wacht tot dit toestel bereikbaar is")
        PeerSyncState.ACTIVE,PeerSyncState.SENT->tr("Wordt gevraagd…")
        PeerSyncState.APPLIED,PeerSyncState.SAME->tr("Gevraagd, het toestel gaat aan de slag")
        PeerSyncState.NO_MATCH,PeerSyncState.CONFLICT->tr("Niet gevonden: de bron ontbreekt daar, of StreamCore is er te oud")
        PeerSyncState.NO_KNOWLEDGE->tr("Offline kijken staat daar nog niet aan")
        PeerSyncState.FAILED->tr("Werk daar eerst de add-on voor synchroniseren bij")
    }
}
private fun awayPart(state:AwayState)=when(state){
    AwayState.READY->tr("Staat klaar");AwayState.LOADING,AwayState.QUEUED,AwayState.WAITING->tr("Onderweg");AwayState.SEARCHING->tr("Wordt daar opgezocht")
    AwayState.PAUSED->tr("Gepauzeerd");AwayState.FAILED->tr("Daar ging iets mis");AwayState.MISSING->tr("Daar niet beschikbaar");AwayState.REMOVED->tr("Daar verwijderd")
}
/** Where the other device is: the last thing that was watched there. */
internal fun awayPlaceText(wish:AwayWish):String{
    val (code,place)=wish.news.maxByOrNull{it.value.at}?.toPair() ?: return ""
    val name=wish.title+(AwayWire.episode(code)?.let{" · "+tr("S{0} A{1}",it.season,it.number)} ?: "")
    return if(place.seen)tr("Daar gekeken: {0}",name) else tr("Daar gebleven bij {0}, {1} min",name,(place.position/60_000).toInt())
}
private fun awayDone(wish:AwayWish)=wish.current?.let{it.ready==wish.size}==true
@Composable private fun AwayIcon(wish:AwayWish?,state:PeerSyncState?,size:Int=24){
    val wrong=wish!=null && wish.current==null && state in setOf(PeerSyncState.NO_MATCH,PeerSyncState.NO_KNOWLEDGE,PeerSyncState.FAILED)
    Icon(when{wish==null->Icons.Default.TabletAndroid;awayDone(wish)->Icons.Default.OfflinePin;wrong->Icons.Default.Info;else->Icons.Default.Schedule},null,Modifier.size(size.dp),
        tint=if(wish!=null && awayDone(wish))MaterialTheme.colorScheme.primary else LocalContentColor.current)
}

/** One quiet line under a film that was asked of another device. */
@Composable internal fun OfflineAwayStatus(media:Media,vm:MainModel){
    val book by OfflineAway.state.collectAsState()
    val mine=book.shown.filter{it.source==media.source && it.media==media.id && it.kind==media.kind.name};val states=rememberAwayStates(mine)
    val last=mine.maxByOrNull{it.at} ?: return
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable{vm.offlineAway=media}.heightIn(min=40.dp).padding(horizontal=4.dp).testTag("offline-away").helpTopic("details.away"),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        AwayIcon(last,states[last.id],18)
        Text(last.label+" · "+awayText(last,states[last.id]),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}
/** The next episodes, or the whole season, on the tablet. */
@Composable internal fun AwaySeasonSheet(series:Media,keys:Set<EpisodeKey>,devices:List<SyncDevice>,vm:MainModel,close:()->Unit){
    val order=keys.sortedWith(compareBy({it.season},{it.number}))
    val next=vm.recommendedEpisode()?.let{awayKeys(listOf(it)).firstOrNull()}?.takeIf{it in keys} ?: order.first()
    val some=order.dropWhile{it!=next}.take(3).toSet();val title=series.displayTitle()
    val choices=listOfNotNull(if(some.size<order.size)((if(some.size==1)tr("Volgende aflevering") else tr("Volgende {0}",some.size)) to listOf(AwayTitle(series,title,some))) else null,
        tr("Heel seizoen · {0}",order.size) to listOf(AwayTitle(series,title,keys)))
    AwaySheet(choices,title,devices,close)
}

/** Which device, and for a series how much. The other device fetches everything itself. */
@OptIn(ExperimentalMaterial3Api::class,ExperimentalLayoutApi::class)
@Composable internal fun AwaySheet(choices:List<Pair<String,List<AwayTitle>>>,about:String,devices:List<SyncDevice>,close:()->Unit){
    val context=LocalContext.current.applicationContext;val scope=rememberCoroutineScope()
    val book by OfflineAway.state.collectAsState();val travel by OfflineTrips.state.collectAsState()
    var pick by remember{mutableIntStateOf(0)};var busy by remember{mutableStateOf<String?>(null)};var note by remember{mutableStateOf<String?>(null)}
    val titles=choices[pick].second;val trip=travel.trip?.takeIf{!it.over(System.currentTimeMillis())}
    fun wishes(d:SyncDevice)=titles.map{t->book.shown.firstOrNull{it.peer==d.id && it.kind==t.media.kind.name && it.source==t.media.source && it.media==t.media.id && it.ask.episodes.containsAll(t.episodes)}}
    val states=rememberAwayStates(devices.flatMap(::wishes).filterNotNull())
    fun send(d:SyncDevice){
        if(busy!=null)return
        busy=d.id;note=null
        scope.launch{
            try{
                for(t in titles)when(OfflineAway.ask(context,d,t.media,t.title,t.episodes,trip)){
                    SyncStart.PLANNED,SyncStart.DEFERRED->Unit
                    SyncStart.UNAVAILABLE->note=tr("Deze bron heeft geen naam die het andere toestel kan herkennen.")
                    else->note=tr("Kon niet worden gevraagd. Controleer de koppeling met je andere toestel.")
                }
            }catch(e:CancellationException){throw e}catch(_:Exception){note=tr("Kon niet worden gevraagd. Controleer de koppeling met je andere toestel.")}
            finally{busy=null}
        }
    }
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)){
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=20.dp).padding(bottom=28.dp).testTag("away-sheet"),verticalArrangement=Arrangement.spacedBy(14.dp)){
            Column{
                Text(tr("Klaarzetten op een ander toestel"),style=MaterialTheme.typography.titleLarge)
                Text(about,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            if(choices.size>1)FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){choices.forEachIndexed{i,(name,_)->FilterChip(i==pick,{pick=i},{Text(name)},modifier=Modifier.testTag("away-choice-$i"))}}
            devices.forEach{d->
                val mine=wishes(d);val asked=mine.filterNotNull();val all=asked.size==titles.size
                Surface(Modifier.fillMaxWidth().testTag("away-device"),shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surfaceContainerHighest){
                    Row(Modifier.padding(horizontal=16.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                        if(titles.size==1)AwayIcon(asked.firstOrNull(),asked.firstOrNull()?.let{states[it.id]}) else Icon(if(all && asked.all(::awayDone))Icons.Default.OfflinePin else Icons.Default.TabletAndroid,null)
                        Column(Modifier.weight(1f)){
                            Text(d.label,style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                            if(asked.isNotEmpty())Text(if(titles.size==1)awayText(asked[0],states[asked[0].id]) else tr("{0} van {1} staan klaar",asked.count(::awayDone),titles.size),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val again=asked.any{it.current==null && states[it.id].let{s->s!=null && !s.pending && !s.done}}
                        if(busy==d.id)CircularProgressIndicator(Modifier.size(24.dp),strokeWidth=2.5.dp)
                        else if(!all || again)Button(onClick={send(d)},enabled=busy==null,modifier=Modifier.testTag("away-send")){Text(if(again)tr("Opnieuw vragen") else tr("Klaarzetten"))}
                    }
                }
            }
            note?.let{Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodyMedium)}
            if(trip!=null)Text(tr("Je reis gaat mee: vertrek {0}.",Instant.ofEpochMilli(trip.departure).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("EEEE HH:mm",AppLanguage.locale))),style=MaterialTheme.typography.bodySmall)
            Text(tr("Het toestel haalt de titel zelf op, via de bron die daar is ingesteld. Staat het uit, dan gebeurt dat zodra het weer aan is."),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** In the Offline library: what was asked of other devices, one line for each device. */
@Composable internal fun OfflineAwayCard(vm:MainModel){
    val book by OfflineAway.state.collectAsState();if(book.shown.isEmpty())return
    var open by remember{mutableStateOf<String?>(null)};val states=rememberAwayStates(book.shown)
    Surface(Modifier.fillMaxWidth().testTag("offline-away-card"),shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surfaceContainerHigh){
        Column(Modifier.padding(vertical=8.dp)){
            Text(tr("Op andere toestellen"),Modifier.padding(horizontal=16.dp,vertical=6.dp),style=MaterialTheme.typography.titleSmall)
            book.shown.groupBy{it.peer}.forEach{(peer,list)->
                val done=list.count(::awayDone);val news=list.filter{it.news.isNotEmpty()}
                Row(Modifier.fillMaxWidth().clickable{open=peer}.testTag("offline-away-device").padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    Icon(if(done==list.size)Icons.Default.OfflinePin else Icons.Default.TabletAndroid,null,tint=if(done==list.size)MaterialTheme.colorScheme.primary else LocalContentColor.current)
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)){
                        Text(list.last().label,style=MaterialTheme.typography.titleSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                        Text(if(list.size==1)list[0].title+" · "+awayText(list[0],states[list[0].id]) else tr("{0} van {1} titels klaar",done,list.size),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=2,overflow=TextOverflow.Ellipsis)
                        LinearProgressIndicator(progress={list.sumOf{it.current?.ready ?: 0}.toFloat()/list.sumOf{it.size}.coerceAtLeast(1)},modifier=Modifier.fillMaxWidth().height(3.dp).clip(MaterialTheme.shapes.small))
                    }
                    Icon(Icons.Default.KeyboardArrowRight,null)
                }
                if(news.isNotEmpty())Row(Modifier.fillMaxWidth().padding(start=52.dp,end=8.dp).testTag("away-places"),verticalAlignment=Alignment.CenterVertically){
                    Text(if(news.size==1)awayPlaceText(news[0]) else tr("Daar gekeken: {0} titels",news.size),Modifier.weight(1f),style=MaterialTheme.typography.bodySmall,maxLines=2,overflow=TextOverflow.Ellipsis)
                    TextButton(onClick={vm.takePlaces(list)},enabled=vm.playing==null && (vm.historyEnabled || vm.continuityEnabled),modifier=Modifier.testTag("away-take").helpTopic("library.places")){Text(tr("Hier verder kijken"))}
                }
            }
        }
    }
    open?.let{peer->book.shown.filter{it.peer==peer}.takeIf{it.isNotEmpty()}?.let{AwayListSheet(it,states){open=null}} ?: LaunchedEffect(peer){open=null}}
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun AwayListSheet(wishes:List<AwayWish>,states:Map<String,PeerSyncState>,close:()->Unit){
    val context=LocalContext.current.applicationContext;val scope=rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest=close){
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=20.dp).padding(bottom=28.dp).testTag("away-list"),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text(wishes[0].label,style=MaterialTheme.typography.titleLarge)
            wishes.sortedByDescending{it.at}.forEach{w->
                Row(Modifier.fillMaxWidth().heightIn(min=56.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    AwayIcon(w,states[w.id])
                    Column(Modifier.weight(1f)){Text(w.title,style=MaterialTheme.typography.titleSmall,maxLines=2,overflow=TextOverflow.Ellipsis);Text(awayText(w,states[w.id]),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                    IconButton(onClick={scope.launch{runCatching{OfflineAway.stop(context,w.id)}}},modifier=Modifier.testTag("away-stop")){Icon(Icons.Default.Close,tr("Niet meer klaarzetten: {0}",w.title))}
                }
            }
            Text(tr("Haal je een titel uit deze lijst, dan stopt het ophalen daar. Wat al klaarstaat, blijft op dat toestel."),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
