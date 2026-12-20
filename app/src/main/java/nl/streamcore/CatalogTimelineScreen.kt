package nl.streamcore

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.paging.*
import androidx.paging.compose.*
import androidx.room.withTransaction
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal fun timelineDay(at:Long,zone:ZoneId=ZoneId.systemDefault()):LocalDate=Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
internal fun timelineBounds(day:LocalDate,zone:ZoneId=ZoneId.systemDefault()):Pair<Long,Long> =
    day.atStartOfDay(zone).toInstant().toEpochMilli() to day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
private fun timelineTime(at:Long)=Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd-MM HH:mm"))
private fun kindLabel(kind:String)=when(kind){"MOVIE"->"Films";"SERIES"->"Series";"EPISODE"->"Afleveringen";"TV"->"TV";"EPG"->"EPG";else->"Alles"}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun CatalogTimelineScreen(vm:MainModel,active:Boolean,settings:()->Unit){
    val dao=vm.engine.db.timeline()
    var source by rememberSaveable{mutableStateOf("")}
    var kind by rememberSaveable{mutableStateOf("")}
    var selectedDay by rememberSaveable{mutableStateOf("")}
    var session by rememberSaveable{mutableStateOf("")}
    var action by rememberSaveable{mutableStateOf("ADDED")}
    var filters by rememberSaveable{mutableStateOf(false)}
    var diagnostics by rememberSaveable{mutableStateOf(false)}
    var choice by remember{mutableStateOf(vm.browsePreferences.readDisplay("timeline"))}
    val ids=vm.sources.filter{it.enabled && (source.isEmpty() || it.id==source)}.map{it.id}.sorted()
    val commits by remember(dao,ids,kind){dao.observeCommits(ids,kind)}.collectAsState(initial=emptyList())
    val cursors by remember(dao,ids){dao.observeCursors(ids)}.collectAsState(initial=emptyList())
    val zone=ZoneId.systemDefault()
    val days=commits.map{timelineDay(it.observedAt,zone)}.distinct().sortedDescending()
    val day=days.firstOrNull{it.toString()==selectedDay} ?: days.firstOrNull()
    val offset=days.indexOf(day).coerceAtLeast(0)
    val dayCommits=commits.filter{day!=null && timelineDay(it.observedAt,zone)==day}
    val sessions=dayCommits.distinctBy{it.generation}
    val selectedSession=session.takeIf{s->sessions.any{it.generation==s}}.orEmpty()
    val scoped=dayCommits.filter{selectedSession.isEmpty() || it.generation==selectedSession}
    val bounds=day?.let{timelineBounds(it,zone)} ?: (0L to 0L)
    val technical=diagnostics && vm.ownsDevice
    val visibleAction=action.takeIf{it in listOf("ADDED","REAPPEARED","REMOVED") || technical && it in listOf("CHANGED","DATE_ONLY")} ?: "ADDED"
    val counts by remember(dao,ids,kind,bounds,selectedSession){dao.observeDayCounts(ids,kind,bounds.first,bounds.second,selectedSession)}.collectAsState(initial=emptyList())
    val rows=remember(dao,ids,kind,bounds,selectedSession,visibleAction){
        Pager(PagingConfig(pageSize=40,prefetchDistance=10,enablePlaceholders=false,maxSize=160)){
            dao.page(ids,kind,bounds.first,bounds.second,selectedSession,visibleAction)
        }.flow
    }.collectAsLazyPagingItems()
    var epoch by remember{mutableLongStateOf(0)}
    LaunchedEffect(vm.engine.db){vm.engine.db.invalidationTracker.createFlow("catalog","active_catalog","visibility_rules","country_overrides","group_regions").collect{epoch++}}
    var opened by remember{mutableStateOf<Pair<Media,Boolean>?>(null)}
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val current by rememberUpdatedState(active)
    var alive by remember{mutableStateOf(true)}
    DisposableEffect(Unit){onDispose{alive=false}}
    fun stillHere()=alive && current && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
    val scope=rememberCoroutineScope()
    val context=vm.getApplication<android.app.Application>()
    val preferences=profilePrefs(context,"player-preferences",vm.profile)
    val audio=if(languagePreferencesEnabled(context,vm.profile))listOf("audio","audio2").map{preferences.getString(it,"").orEmpty()} else emptyList()
    val subtitles=if(languagePreferencesEnabled(context,vm.profile) && !preferences.getBoolean("textOff",false))listOf("text","text2").map{preferences.getString(it,"").orEmpty()} else emptyList()
    fun details(media:Media,compact:Boolean){
        if(media.kind!=MediaKind.EPISODE){opened=media to compact;return}
        scope.launch{
            val parent=withContext(Dispatchers.IO){vm.dao.playableRow(media.source,"SERIES",media.seriesId)?.let{runCatching{vm.engine.crypto.media(it)}.getOrNull()}}
            if(parent!=null && stillHere())vm.openSeries(parent)
        }
    }
    BackHandler(active && opened!=null){opened=null}
    Column(Modifier.fillMaxSize().padding(horizontal=12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            IconButton(onClick={selectedDay=days.getOrNull(offset+1)?.toString().orEmpty();session=""},enabled=offset<days.lastIndex){Icon(Icons.Default.KeyboardArrowLeft,"Vorige dag")}
            Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
                Text(day?.format(DateTimeFormatter.ofPattern("dd-MM-yyyy"))?:"Geen geschiedenis",style=MaterialTheme.typography.titleMedium)
                Text(if(selectedSession.isEmpty())"Hele dag" else "Eén activatie",style=MaterialTheme.typography.labelSmall)
            }
            IconButton(onClick={selectedDay=days.getOrNull((offset-1).coerceAtLeast(0))?.toString().orEmpty();session=""},enabled=offset>0){Icon(Icons.Default.KeyboardArrowRight,"Volgende dag")}
            TextButton(onClick={filters=!filters}){Text(if(filters)"Sluiten" else "Filters")}
        }
        if(filters){
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                FilterChip(source.isEmpty(),{source="";selectedDay="";session=""},label={Text("Alle bronnen")})
                for(s in vm.sources.filter{it.enabled})FilterChip(source==s.id,{source=s.id;selectedDay="";session=""},label={Text(s.name)})
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                for(k in listOf("","MOVIE","SERIES","TV"))FilterChip(kind==k,{kind=k;selectedDay="";session=""},label={Text(kindLabel(k))})
            }
            if(day!=null)Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                FilterChip(selectedSession.isEmpty(),{session=""},label={Text("Hele dag")})
                for(item in sessions)FilterChip(selectedSession==item.generation,{session=item.generation},label={
                    Text((vm.sources.find{it.id==item.source}?.name?:"")+" · "+timelineTime(item.observedAt).substringAfter(' ')+if(item.portion)" · portie" else "")
                })
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                TextButton(onClick={selectedDay="";session=""},enabled=offset!=0 || session.isNotEmpty()){Text("Laatste dag")}
                if(vm.ownsDevice){
                    TextButton(onClick={diagnostics=!diagnostics;if(!diagnostics && action in listOf("CHANGED","DATE_ONLY"))action="ADDED"}){Text(if(technical)"Diagnostiek uit" else "Diagnostiek")}
                    TextButton(onClick=settings){Text("Instellingen")}
                }
            }
        }
        val countMap=counts.associate{it.action to it.count}
        val categories=listOf("ADDED" to "Nieuw","REAPPEARED" to "Terug","REMOVED" to "Verdwenen")+
            if(technical)listOf("CHANGED" to "Brongegevens","DATE_ONLY" to "Providerdatum") else emptyList()
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            for((value,label) in categories)FilterChip(visibleAction==value,{action=value},label={Text(label+" · "+(countMap[value]?:0))})
        }
        if(technical){
            val last=cursors.filter{kind.isEmpty() || it.kind==kind || kind=="SERIES" && it.kind=="EPISODE"}.maxOfOrNull{it.fullAt}
            Text("Laatste volledige sync: "+(last?.let(::timelineTime)?:"Onbekend"),style=MaterialTheme.typography.labelSmall)
            Text("Ruwe wijzigingen: "+scoped.sumOf{it.changed}+" · Zichtbare unieke bronrecords: "+((countMap["CHANGED"]?:0)+(countMap["DATE_ONLY"]?:0))+" (per categorie)",style=MaterialTheme.typography.labelSmall)
            Text("Oudere wijzigingen zijn niet achteraf te classificeren. Alleen nieuwe vergelijkingen onderscheiden uitsluitend gewijzigde providerdatums.",style=MaterialTheme.typography.labelSmall)
        }
        CatalogDisplayControls(choice,0,false,null,countLabel="Weergave"){choice=it;vm.browsePreferences.writeDisplay("timeline",it)}
        key(day,selectedSession,source,kind,visibleAction){
            LazyVerticalGrid(columns=if(choice.layout==CatalogLayout.LIST)GridCells.Fixed(1) else GridCells.Fixed(if(choice.density==CardDensity.COMPACT)3 else 2),modifier=Modifier.weight(1f).fillMaxWidth(),state=rememberLazyGridState(),
                verticalArrangement=Arrangement.spacedBy(6.dp),horizontalArrangement=Arrangement.spacedBy(6.dp),contentPadding=PaddingValues(bottom=12.dp)){
                if(rows.loadState.refresh is LoadState.Loading)item(span={GridItemSpan(maxLineSpan)}){LinearProgressIndicator(Modifier.fillMaxWidth())}
                if(rows.loadState.refresh is LoadState.Error)item(span={GridItemSpan(maxLineSpan)}){TextButton(onClick=rows::retry){Text("Opnieuw proberen")}}
                if(rows.itemCount==0 && rows.loadState.refresh is LoadState.NotLoading)item(span={GridItemSpan(maxLineSpan)}){Empty("Geen zichtbare veranderingen","Synchroniseer een bron opnieuw of kies een andere dag of groep.")}
                items(rows.itemCount,key=rows.itemKey{stableId(it.source,it.kind,it.generation,it.id)}){index->
                    rows[index]?.let{event->
                        TimelineCard(event,vm,choice,epoch,technical,audio,subtitles,::details,::stillHere)
                    }
                }
                if(rows.loadState.append is LoadState.Loading)item(span={GridItemSpan(maxLineSpan)}){LinearProgressIndicator(Modifier.fillMaxWidth())}
                if(rows.loadState.append is LoadState.Error)item(span={GridItemSpan(maxLineSpan)}){TextButton(onClick=rows::retry){Text("Meer items ophalen")}}
            }
        }
    }
    opened?.let{(media,compact)->MediaDetailsDialog(media,vm,chooserOnly=compact,visibleDialog=active){opened=null}}
}

@Composable private fun TimelineCard(event:TimelineEvent,vm:MainModel,choice:BrowseChoice,epoch:Long,technical:Boolean,audio:List<String>,subtitles:List<String>,details:(Media,Boolean)->Unit,stillHere:()->Boolean){
    var media by remember(event,epoch){mutableStateOf<Media?>(null)}
    LaunchedEffect(event,epoch,vm.sources){
        media=if(event.action=="REMOVED" || vm.sources.none{it.enabled && it.id==event.source})null else withContext(Dispatchers.IO){
            vm.dao.playableRow(event.source,event.kind,event.id)?.takeIf{it.identityTitle==event.identityTitle}
                ?.let{runCatching{vm.engine.crypto.media(it)}.getOrNull()}
        }
    }
    val current=media
    Column(verticalArrangement=Arrangement.spacedBy(2.dp)){
        if(current==null){
            Card(Modifier.fillMaxWidth()){
                Column(Modifier.padding(10.dp)){
                    Text(event.title,maxLines=4,overflow=TextOverflow.Ellipsis)
                    Text(kindLabel(event.kind),style=MaterialTheme.typography.labelSmall)
                    Text("Niet beschikbaar in deze momentopname",style=MaterialTheme.typography.bodySmall)
                }
            }
        }else{
            val play:()->Unit={if(current.kind==MediaKind.EPISODE)vm.openLegacyProgress(current,false,stillHere) else vm.play(current)}
            val claims=if(event.action in listOf("ADDED","REAPPEARED") && event.kind in listOf("MOVIE","SERIES"))
                providerVariantLabels(event.title,event.category).filter{it!="Onbekend"} else emptyList()
            val preferred=timelinePreferredClaims(event.title,event.category,audio,subtitles).isNotEmpty()
            TimelineMediaCard(current,vm,choice,claims,preferred,play){details(current,false)}
        }
        if(technical){
            if(event.titleHint)Text("Nieuwe titelhint · geen bevestigde werkidentiteit",style=MaterialTheme.typography.labelSmall)
            event.providerAdded?.let{Text("Providerdatum: "+timelineTime(it),style=MaterialTheme.typography.labelSmall)}
        }
    }
}

/** Time Machine uses genuinely distinct densities; no row below a card for routine actions. */
@OptIn(ExperimentalFoundationApi::class)
@Composable private fun TimelineMediaCard(m:Media,vm:MainModel,choice:BrowseChoice,claims:List<String>,preferred:Boolean,
    play:()->Unit,details:()->Unit){
    val visual=rememberMetadataVisual(m)
    val cardText=rememberMetadataCardText(m,visual?.record)
    val large=choice.density==CardDensity.LARGE
    val smallGrid=choice.density==CardDensity.COMPACT
    val seen=vm.seen(m)
    var menu by remember(m.source,m.id){mutableStateOf(false)}
    val badge: @Composable (Modifier)->Unit={modifier->
        if(claims.isNotEmpty()){
            val label=claims.joinToString(" · ")
            Surface(modifier=modifier.semantics{contentDescription="Providerclaim: "+label+(if(preferred)", voorkeur" else "")},
                shape=MaterialTheme.shapes.extraSmall,
                color=if(preferred)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                contentColor=if(preferred)MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer){
                Text(label,Modifier.padding(horizontal=5.dp,vertical=2.dp),style=MaterialTheme.typography.labelSmall,
                    maxLines=1,overflow=TextOverflow.Ellipsis)
            }
        }
    }
    val options: @Composable (Modifier)->Unit={modifier->
        Box(modifier){
            IconButton(onClick={menu=true},modifier=Modifier.size(48.dp)){
                Surface(shape=androidx.compose.foundation.shape.CircleShape,color=MaterialTheme.colorScheme.surface.copy(alpha=.88f)){
                    Icon(Icons.Default.MoreVert,"Media-opties",Modifier.padding(5.dp).size(20.dp))
                }
            }
            DropdownMenu(menu,{menu=false}){
                DropdownMenuItem(text={Text("Details")},onClick={menu=false;vm.entryActions.cancel();details()})
                DropdownMenuItem(text={Text("Afspelen")},onClick={menu=false;play()})
                DropdownMenuItem(text={Text(if(vm.isWatchlisted(m))"Van watchlist verwijderen" else "Op watchlist zetten")},onClick={menu=false;vm.watchlist(m)})
                DropdownMenuItem(text={Text(if(vm.isFavorite(m))"Favoriet verwijderen" else "Favoriet toevoegen")},onClick={menu=false;vm.favorite(m)})
                if(vm.historyEnabled && m.kind in setOf(MediaKind.MOVIE,MediaKind.EPISODE))
                    DropdownMenuItem(text={Text(if(seen)"Markeer niet bekeken" else "Markeer bekeken")},onClick={menu=false;vm.editWatch(m,if(seen)WatchEdit.UNSEEN else WatchEdit.SEEN)})
            }
        }
    }
    Card(Modifier.fillMaxWidth().then(Modifier.catalogEntryAction(m,vm,null,{details()},play))){
        if(choice.layout==CatalogLayout.LIST){
            Row(Modifier.fillMaxWidth().padding(6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                PosterWithProgress(Modifier.width(if(large)100.dp else 52.dp).height(if(large)150.dp else 78.dp),vm.progressFraction(m)){
                    MetadataCardArtwork(m,vm.sources.find{it.id==m.source},visual,it)
                }
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
                    Text(cardText.title,style=if(large)MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                        maxLines=2,overflow=TextOverflow.Ellipsis)
                    MetadataCardDetails(cardText)
                    badge(Modifier)
                    if(large)(visual?.record?.overview ?: m.description).takeIf{it.isNotBlank()}?.let{
                        Text(it,style=MaterialTheme.typography.bodySmall,maxLines=3,overflow=TextOverflow.Ellipsis)
                    }
                }
                Column(horizontalAlignment=Alignment.CenterHorizontally){
                    options(Modifier)
                    if(seen)Icon(Icons.Default.CheckCircle,"Bekeken",Modifier.size(18.dp),tint=MaterialTheme.colorScheme.primary)
                }
            }
        }else Column(Modifier.padding(if(smallGrid)4.dp else 6.dp)){
            Box{
                PosterWithProgress(Modifier.fillMaxWidth().aspectRatio(if(m.kind==MediaKind.TV)16f/9f else 2f/3f),vm.progressFraction(m)){
                    MetadataCardArtwork(m,vm.sources.find{it.id==m.source},visual,it)
                }
                badge(Modifier.align(Alignment.TopStart).fillMaxWidth(.56f).padding(3.dp))
                options(Modifier.align(Alignment.TopEnd))
                if(seen)Icon(Icons.Default.CheckCircle,"Bekeken",Modifier.align(Alignment.BottomEnd).padding(4.dp).size(20.dp),tint=MaterialTheme.colorScheme.primary)
            }
            Text(cardText.title,Modifier.padding(top=4.dp),style=if(smallGrid)MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                maxLines=2,minLines=2,overflow=TextOverflow.Ellipsis)
            MetadataCardDetails(cardText)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun TimelineSettingsDialog(vm:MainModel,close:()->Unit){
    val prefs=vm.timelinePrefs
    val scope=rememberCoroutineScope()
    var recording by remember{mutableStateOf(prefs.recording())}
    var days by remember{mutableIntStateOf(prefs.days())}
    var interval by remember{mutableIntStateOf(prefs.interval())}
    var unmetered by remember{mutableStateOf(prefs.unmetered())}
    var charging by remember{mutableStateOf(prefs.charging())}
    var masks by remember(vm.sources){mutableStateOf(vm.sources.associate{it.id to prefs.startupMask(it.id)})}
    var confirm by remember{mutableStateOf(false)}
    var working by remember{mutableStateOf(false)}
    var status by remember{mutableStateOf("")}
    fun prune(){
        working=true
        scope.launch{
            try{withContext(Dispatchers.IO){CatalogEngine.gate.withLock{vm.engine.db.withTransaction{pruneTimeline(vm.engine.db.timeline(),System.currentTimeMillis(),days)}}}}
            catch(e:CancellationException){throw e}catch(_:Exception){status="Opschonen niet gelukt; probeer opnieuw."}
            finally{working=false}
        }
    }
    AlertDialog(onDismissRequest={if(!working)close()},title={Text("Catalog Time Machine")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            SettingsToggle("Wijzigingen bijhouden",recording){recording=it;prefs.setRecording(it)}
            Text("Uit: geen nieuwe wijzigingen. Bestaande geschiedenis blijft tot de bewaartermijn of handmatig wissen; volledige-sync-cursors blijven actief.",style=MaterialTheme.typography.bodySmall)
            HorizontalDivider()
            Text("Synchroniseren bij opstarten",style=MaterialTheme.typography.titleMedium)
            Text("Standaard uit. Kies per bron en mediatype; Android plant op een geschikte verbinding. Handmatige synchronisatie blijft onafhankelijk.")
            for(s in vm.sources){
                Text(s.name,style=MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    for((bit,label) in listOf(SyncSelection.TV to "TV",SyncSelection.MOVIES to "Films",SyncSelection.SERIES to "Series",SyncSelection.EPG to "EPG")){
                        val mask=masks[s.id]?:0
                        FilterChip(mask and bit!=0,{val next=mask xor bit;prefs.setStartupMask(s.id,next);masks=masks+(s.id to next)},enabled=s.enabled,label={Text(label)})
                    }
                }
            }
            Text("Minimaal interval tussen volledige syncs",style=MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                for(h in listOf(3,6,12,24))FilterChip(interval==h,{interval=h;prefs.setInterval(h)},label={Text("$h uur")})
            }
            SettingsToggle("Alleen ongemeten netwerk (bijv. wifi)",unmetered){unmetered=it;prefs.setUnmetered(it)}
            SettingsToggle("Alleen tijdens opladen",charging){charging=it;prefs.setCharging(it)}
            HorizontalDivider()
            Text("Bewaartermijn",style=MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                for(d in listOf(7,30,90))FilterChip(days==d,{days=d;prefs.setDays(d);prune()},enabled=!working,label={Text("$d dagen")})
            }
            Text("Maximaal 50.000 wijzigingsregels en 1.000 activaties. Oudere details kunnen vervallen; de catalogus, kijkstatus en laatst geslaagde volledige sync blijven intact.",style=MaterialTheme.typography.bodySmall)
            TextButton(onClick={confirm=true},enabled=!working){Text("Wijzigingsgeschiedenis wissen")}
            if(working)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(status.isNotBlank())Text(status)
        }
    },confirmButton={TextButton(onClick=close,enabled=!working){Text("Gereed")}})
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Geschiedenis wissen?")},text={Text("Alleen Time Machine-wijzigingen en activatieoverzichten worden gewist. Je bronnen, volledige sync-cursors, kijkstatus en bibliotheek blijven behouden.")},confirmButton={
        TextButton(onClick={confirm=false;working=true;scope.launch{
            try{withContext(Dispatchers.IO){CatalogEngine.gate.withLock{vm.engine.db.withTransaction{vm.engine.db.timeline().clearEvents();vm.engine.db.timeline().clearCommits()}}};status="Wijzigingsgeschiedenis gewist."}
            catch(e:CancellationException){throw e}catch(_:Exception){status="Wissen niet gelukt."}
            finally{working=false}
        }}){Text("Wissen")}
    },dismissButton={TextButton(onClick={confirm=false}){Text("Annuleren")}})
}
