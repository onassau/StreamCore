package nl.streamcore

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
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
private fun kindLabel(kind:String)=when(kind){"MOVIE"->tr("Films");"SERIES"->tr("Series");"EPISODE"->tr("Afleveringen");"TV"->"TV";"EPG"->"EPG";else->tr("Alles")}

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
            IconButton(onClick={selectedDay=days.getOrNull(offset+1)?.toString().orEmpty();session=""},enabled=offset<days.lastIndex){Icon(Icons.Default.KeyboardArrowLeft,tr("Vorige dag"))}
            Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
                Text(day?.format(DateTimeFormatter.ofPattern("dd-MM-yyyy"))?:tr("Geen geschiedenis"),style=MaterialTheme.typography.titleMedium)
                Text(if(selectedSession.isEmpty())tr("Hele dag") else tr("Eén activatie"),style=MaterialTheme.typography.labelSmall)
            }
            IconButton(onClick={selectedDay=days.getOrNull((offset-1).coerceAtLeast(0))?.toString().orEmpty();session=""},enabled=offset>0){Icon(Icons.Default.KeyboardArrowRight,tr("Volgende dag"))}
            FilledTonalIconButton(onClick={filters=!filters},colors=IconButtonDefaults.filledTonalIconButtonColors(containerColor=if(filters || source.isNotEmpty() || kind.isNotEmpty() || selectedSession.isNotEmpty() || visibleAction!="ADDED")MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)){Icon(Icons.Default.Tune,if(filters)tr("Filters sluiten") else tr("Filters openen"))}
        }
        if(filters){
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                FilterChip(source.isEmpty(),{source="";selectedDay="";session=""},label={Text(tr("Alle bronnen"))})
                for(s in vm.sources.filter{it.enabled})FilterChip(source==s.id,{source=s.id;selectedDay="";session=""},label={Text(s.name)})
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                for(k in listOf("","MOVIE","SERIES","TV"))FilterChip(kind==k,{kind=k;selectedDay="";session=""},label={Text(kindLabel(k))})
            }
            if(day!=null)Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                FilterChip(selectedSession.isEmpty(),{session=""},label={Text(tr("Hele dag"))})
                for(item in sessions)FilterChip(selectedSession==item.generation,{session=item.generation},label={
                    Text((vm.sources.find{it.id==item.source}?.name?:"")+" · "+timelineTime(item.observedAt).substringAfter(' ')+if(item.portion)tr(" · portie") else "")
                })
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                TextButton(onClick={selectedDay="";session=""},enabled=offset!=0 || session.isNotEmpty()){Text(tr("Laatste dag"))}
                if(vm.ownsDevice){
                    TextButton(onClick={diagnostics=!diagnostics;if(!diagnostics && action in listOf("CHANGED","DATE_ONLY"))action="ADDED"}){Text(if(technical)tr("Diagnostiek uit") else tr("Diagnostiek"))}
                    TextButton(onClick=settings){Text(tr("Instellingen"))}
                }
            }
        }
        val countMap=counts.associate{it.action to it.count}
        val categories=listOf("ADDED" to tr("Nieuw"),"REAPPEARED" to tr("Terug"),"REMOVED" to tr("Verdwenen"))+
            if(technical)listOf("CHANGED" to tr("Brongegevens"),"DATE_ONLY" to tr("Providerdatum")) else emptyList()
        if(filters)Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            for((value,label) in categories)FilterChip(visibleAction==value,{action=value},label={Text(label+" · "+(countMap[value]?:0))})
        }
        if(technical){
            val last=cursors.filter{kind.isEmpty() || it.kind==kind || kind=="SERIES" && it.kind=="EPISODE"}.maxOfOrNull{it.fullAt}
            Text(tr("Laatste volledige sync: ")+(last?.let(::timelineTime)?:tr("Onbekend")),style=MaterialTheme.typography.labelSmall)
            Text(tr("Ruwe wijzigingen: ")+scoped.sumOf{it.changed}+tr(" · Zichtbare unieke bronrecords: ")+((countMap["CHANGED"]?:0)+(countMap["DATE_ONLY"]?:0))+tr(" (per categorie)"),style=MaterialTheme.typography.labelSmall)
            Text(tr("Oudere wijzigingen zijn niet achteraf te classificeren. Alleen nieuwe vergelijkingen onderscheiden uitsluitend gewijzigde providerdatums."),style=MaterialTheme.typography.labelSmall)
        }
        CatalogDisplayControls(choice,0,false,null,countLabel=(categories.firstOrNull{it.first==visibleAction}?.second ?: tr("Weergave"))+" · "+(countMap[visibleAction] ?: 0)){choice=it;vm.browsePreferences.writeDisplay("timeline",it)}
        OnScreenPosters(vm,active && opened==null){key(day,selectedSession,source,kind,visibleAction){
            LazyVerticalGrid(columns=if(choice.layout==CatalogLayout.LIST)GridCells.Fixed(1) else GridCells.Fixed(if(choice.density==CardDensity.COMPACT)3 else 2),modifier=Modifier.weight(1f).fillMaxWidth(),state=rememberLazyGridState(),
                verticalArrangement=Arrangement.spacedBy(6.dp),horizontalArrangement=Arrangement.spacedBy(6.dp),contentPadding=PaddingValues(bottom=12.dp)){
                if(rows.loadState.refresh is LoadState.Loading)item(span={GridItemSpan(maxLineSpan)}){LinearProgressIndicator(Modifier.fillMaxWidth())}
                if(rows.loadState.refresh is LoadState.Error)item(span={GridItemSpan(maxLineSpan)}){TextButton(onClick=rows::retry){Text(tr("Opnieuw proberen"))}}
                if(rows.itemCount==0 && rows.loadState.refresh is LoadState.NotLoading)item(span={GridItemSpan(maxLineSpan)}){Empty(tr("Geen zichtbare veranderingen"),tr("Synchroniseer een bron opnieuw of kies een andere dag of groep."))}
                items(rows.itemCount,key=rows.itemKey{stableId(it.source,it.kind,it.generation,it.id)}){index->
                    rows[index]?.let{event->
                        TimelineCard(event,vm,choice,epoch,technical,audio,subtitles,::details,::stillHere)
                    }
                }
                if(rows.loadState.append is LoadState.Loading)item(span={GridItemSpan(maxLineSpan)}){LinearProgressIndicator(Modifier.fillMaxWidth())}
                if(rows.loadState.append is LoadState.Error)item(span={GridItemSpan(maxLineSpan)}){TextButton(onClick=rows::retry){Text(tr("Meer items ophalen"))}}
            }
        }}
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
            Card(Modifier.fillMaxWidth().animateContentSize()){
                Column(Modifier.padding(10.dp)){
                    Text(event.title,maxLines=4,overflow=TextOverflow.Ellipsis)
                    Text(kindLabel(event.kind),style=MaterialTheme.typography.labelSmall)
                    Text(tr("Niet beschikbaar in deze momentopname"),style=MaterialTheme.typography.bodySmall)
                }
            }
        }else{
            val play:()->Unit={if(current.kind==MediaKind.EPISODE)vm.openLegacyProgress(current,false,stillHere) else vm.play(current)}
            val claims=if(event.action in listOf("ADDED","REAPPEARED") && event.kind in listOf("MOVIE","SERIES"))
                providerVariantLabels(event.title,event.category).filter{it!=tr("Onbekend")} else emptyList()
            val preferred=timelinePreferredClaims(event.title,event.category,audio,subtitles).isNotEmpty()
            TimelineMediaCard(current,vm,choice,claims,preferred,play){details(current,false)}
        }
        if(technical){
            if(event.titleHint)Text(tr("Nieuwe titelhint · geen bevestigde werkidentiteit"),style=MaterialTheme.typography.labelSmall)
            event.providerAdded?.let{Text(tr("Providerdatum: ")+timelineTime(it),style=MaterialTheme.typography.labelSmall)}
        }
    }
}

/** Time Machine uses genuinely distinct densities; no row below a card for routine actions. */
@OptIn(ExperimentalFoundationApi::class)
@Composable private fun TimelineMediaCard(m:Media,vm:MainModel,choice:BrowseChoice,claims:List<String>,preferred:Boolean,
    play:()->Unit,details:()->Unit){
    val large=choice.density==CardDensity.LARGE
    val badge: @Composable (Modifier)->Unit={modifier->
        if(claims.isNotEmpty()){
            val label=claims.joinToString(" · ")
            Surface(modifier=modifier.semantics{contentDescription=tr("Providerclaim: ")+label+(if(preferred)tr(", voorkeur") else "")},
                shape=MaterialTheme.shapes.extraSmall,
                color=if(preferred)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                contentColor=if(preferred)MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer){
                Text(label,Modifier.padding(horizontal=5.dp,vertical=2.dp),style=MaterialTheme.typography.labelSmall,
                    maxLines=1,overflow=TextOverflow.Ellipsis)
            }
        }
    }
    if(choice.layout==CatalogLayout.LIST && !large)MediaRow(m,vm,showArtwork=true,openDetails={_,_->details()},
        playOverride=play,compactActions=true,badge={badge(Modifier)})
    else MediaGridCard(m,vm.sources.find{it.id==m.source},vm.isFavorite(m),vm.resumePosition(m),
        play,{vm.favorite(m)},vm,openDetails={_,_->details()},expanded=choice.layout==CatalogLayout.LIST,badge=badge)

}

@Composable internal fun TimelineSettingsPage(vm:MainModel,back:()->Unit,close:()->Unit){
    val prefs=vm.timelinePrefs
    val scope=rememberCoroutineScope()
    var recording by remember{mutableStateOf(prefs.recording())}
    var days by remember{mutableIntStateOf(prefs.days())}
    var confirm by remember{mutableStateOf(false)}
    var working by remember{mutableStateOf(false)}
    var status by remember{mutableStateOf("")}
    fun prune(){
        working=true
        scope.launch{
            try{withContext(Dispatchers.IO){CatalogEngine.gate.withLock{vm.engine.db.withTransaction{pruneTimeline(vm.engine.db.timeline(),System.currentTimeMillis(),days)}}}}
            catch(e:CancellationException){throw e}catch(_:Exception){status=tr("Opschonen niet gelukt; probeer opnieuw.")}
            finally{working=false}
        }
    }
    SettingsPage(tr("Catalog Time Machine"),back,close,enabled=!working){
        SettingsToggle(tr("Wijzigingen bijhouden"),recording){recording=it;prefs.setRecording(it)}
        Text(tr("Uit: geen nieuwe wijzigingen. Bestaande geschiedenis blijft tot de bewaartermijn of handmatig wissen; volledige-sync-cursors blijven actief."),style=MaterialTheme.typography.bodySmall)
        HorizontalDivider()
        Text(tr("Bewaartermijn"),style=MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
            for(d in listOf(7,30,90))FilterChip(days==d,{days=d;prefs.setDays(d);prune()},enabled=!working,label={Text(tr("{0} dagen",d))})
        }
        Text(tr("Maximaal 50.000 wijzigingsregels en 1.000 activaties. Oudere details kunnen vervallen; de catalogus, kijkstatus en laatst geslaagde volledige sync blijven intact."),style=MaterialTheme.typography.bodySmall)
        TextButton(onClick={confirm=true},enabled=!working){Text(tr("Wijzigingsgeschiedenis wissen"))}
        if(working)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(status.isNotBlank())Text(status)
    }
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text(tr("Geschiedenis wissen?"))},text={Text(tr("Alleen Time Machine-wijzigingen en activatieoverzichten worden gewist. Je bronnen, volledige sync-cursors, kijkstatus en bibliotheek blijven behouden."))},confirmButton={
        TextButton(onClick={confirm=false;working=true;scope.launch{
            try{withContext(Dispatchers.IO){CatalogEngine.gate.withLock{vm.engine.db.withTransaction{vm.engine.db.timeline().clearEvents();vm.engine.db.timeline().clearCommits()}}};status=tr("Wijzigingsgeschiedenis gewist.")}
            catch(e:CancellationException){throw e}catch(_:Exception){status=tr("Wissen niet gelukt.")}
            finally{working=false}
        }}){Text(tr("Wissen"))}
    },dismissButton={TextButton(onClick={confirm=false}){Text(tr("Annuleren"))}})
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun StartupSyncSettings(vm:MainModel){
    val prefs=vm.timelinePrefs
    var interval by remember{mutableIntStateOf(prefs.interval())}
    var unmetered by remember{mutableStateOf(prefs.unmetered())}
    var charging by remember{mutableStateOf(prefs.charging())}
    var masks by remember(vm.sources){mutableStateOf(vm.sources.associate{it.id to prefs.startupMask(it.id)})}
    Text(tr("Kies per bron en mediatype; Android plant op een geschikte verbinding. Handmatige synchronisatie blijft onafhankelijk."))
    var fresh by remember{mutableIntStateOf(prefs.newSourceMask())}
    SettingsToggle(tr("Nieuwe bronnen vanzelf meenemen"),fresh!=0){fresh=if(it)15 else 0;prefs.setNewSourceMask(fresh)}
    for(s in vm.sources){
        Text(s.name,style=MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
            for((bit,label) in listOf(SyncSelection.TV to "TV",SyncSelection.MOVIES to tr("Films"),SyncSelection.SERIES to tr("Series"),SyncSelection.EPG to "EPG")){
                val mask=masks[s.id]?:0
                FilterChip(mask and bit!=0,{val next=mask xor bit;prefs.setStartupMask(s.id,next);masks=masks+(s.id to next)},enabled=s.enabled,label={Text(label)})
            }
        }
        var follow by remember(s.id){mutableStateOf(prefs.guideAfterTv(s.id))}
        SettingsToggle(tr("Tv-gids ophalen na elke TV-synchronisatie"),follow){follow=it;prefs.setGuideAfterTv(s.id,it)}
    }
    Text(tr("Minimaal interval tussen volledige syncs"),style=MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
        for(h in listOf(3,6,12,24))FilterChip(interval==h,{interval=h;prefs.setInterval(h)},label={Text(tr("{0} uur",h))})
    }
    SettingsToggle(tr("Alleen ongemeten netwerk (bijv. wifi)"),unmetered){unmetered=it;prefs.setUnmetered(it)}
    SettingsToggle(tr("Alleen tijdens opladen"),charging){charging=it;prefs.setCharging(it)}
}
