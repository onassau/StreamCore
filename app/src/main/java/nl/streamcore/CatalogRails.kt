package nl.streamcore

import android.util.LruCache
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull

@Composable internal fun CatalogRailToggle(mode:CatalogRailMode,select:(CatalogRailMode)->Unit,edit:()->Unit,editChannels:()->Unit,manage:(()->Unit)?=null){
    var menu by remember{mutableStateOf(false)}
    Box{
        FilledTonalIconButton(onClick={menu=true},modifier=Modifier.size(48.dp).helpTopic("catalog.view"),
            colors=IconButtonDefaults.filledTonalIconButtonColors(
                containerColor=if(mode==CatalogRailMode.FLAT)MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer,
                contentColor=if(mode==CatalogRailMode.FLAT)MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimaryContainer)){
            Icon(when(mode){CatalogRailMode.FLAT->Icons.Default.ViewList;CatalogRailMode.CHANNEL->Icons.Default.ViewCarousel;CatalogRailMode.GENRE->Icons.Default.Category},tr("Weergavemodus: ")+mode.label)
        }
        DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
            CatalogRailMode.entries.forEach{option->
                DropdownMenuItem(text={Text(option.label)},onClick={select(option);menu=false},
                    trailingIcon={if(mode==option)Icon(Icons.Default.Check,tr("Geselecteerd"))})
            }
            HorizontalDivider()
            if(manage!=null)DropdownMenuItem(text={Text(tr("Categorieën beheren"))},onClick={menu=false;manage()},leadingIcon={Icon(Icons.Default.Tune,null)})
            DropdownMenuItem(text={Text(tr("Kanalen beheren"))},onClick={menu=false;editChannels()},leadingIcon={Icon(Icons.Default.Edit,null)})
            DropdownMenuItem(text={Text(tr("Genres beheren"))},onClick={menu=false;edit()},leadingIcon={Icon(Icons.Default.Edit,null)})
        }
    }
}

@Composable internal fun GenreRailEditor(rules:List<GenreRailRule>,save:(List<GenreRailRule>)->Unit,close:()->Unit){
    var value by remember{mutableStateOf(formatGenreRules(rules))}
    val parsed=remember(value){parseGenreRules(value)}
    AlertDialog(onDismissRequest=close,title={Text(tr("Genres beheren"))},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(tr("Eén genre per regel: naam | alternatieve namen, gescheiden door komma’s. De volgorde bepaalt de volgorde van de rijen. Verwijder een regel om die categorie weg te halen."),style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(value,{if(it.length<=8192)value=it},Modifier.fillMaxWidth(),label={Text(tr("Genres en aliassen"))},minLines=8,maxLines=14,isError=parsed==null)
            if(parsed==null)Text(tr("Gebruik 1–40 unieke genrenamen en maximaal 20 aliassen per genre."),color=MaterialTheme.colorScheme.error)
            TextButton(onClick={value=defaultGenreRulesText}){Text(tr("Standaard herstellen"))}
        }
    },confirmButton={TextButton(enabled=parsed!=null,onClick={parsed?.let(save);close()}){Text(tr("Opslaan"))}},
        dismissButton={TextButton(onClick=close){Text(tr("Annuleren"))}})
}

@Composable internal fun ChannelRailEditor(vm:MainModel,kind:MediaKind,sources:List<String>,rules:List<ChannelRailRule>,
    save:(List<ChannelRailRule>)->Unit,close:()->Unit){
    var draft by remember{mutableStateOf(rules)}
    var picking by remember{mutableStateOf<Int?>(null)}
    val groups by remember(vm.dao,sources,kind){vm.dao.groups(sources,kind.name)}.collectAsState(initial=emptyList())
    val parsed=remember(draft){parseChannelRules(formatChannelRules(draft))?.takeIf{it.size==draft.size}}
    fun edit(i:Int,value:ChannelRailRule){draft=draft.mapIndexed{index,rule->if(index==i)value else rule}}
    AlertDialog(onDismissRequest=close,title={Text(tr("Kanalen beheren"))},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text(tr("Koppel providercategorieën aan één kanaal. Niet gekoppelde categorieën worden automatisch getoond. Taalvarianten worden herkend."),style=MaterialTheme.typography.bodySmall)
            draft.forEachIndexed{i,rule->
                key(i){
                    OutlinedTextField(rule.label,{edit(i,rule.copy(label=it.take(60)))},Modifier.fillMaxWidth(),label={Text(tr("Kanaalnaam"))},singleLine=true)
                    OutlinedTextField(rule.aliases.joinToString(","),{edit(i,rule.copy(aliases=it.split(',').take(20)))},
                        Modifier.fillMaxWidth(),label={Text(tr("Gekoppelde categorieën (komma)"))},maxLines=3)
                    Row(verticalAlignment=Alignment.CenterVertically){
                        TextButton(onClick={picking=i}){Text(tr("Categorie koppelen"))}
                        Spacer(Modifier.weight(1f))
                        IconButton(enabled=i>0,onClick={draft=draft.toMutableList().apply{add(i-1,removeAt(i))}}){Icon(Icons.Default.KeyboardArrowUp,tr("Omhoog"))}
                        IconButton(enabled=i<draft.lastIndex,onClick={draft=draft.toMutableList().apply{add(i+1,removeAt(i))}}){Icon(Icons.Default.KeyboardArrowDown,tr("Omlaag"))}
                        IconButton(onClick={draft=draft.filterIndexed{index,_->index!=i}}){Icon(Icons.Default.Delete,tr("Koppeling verwijderen"))}
                    }
                    HorizontalDivider()
                }
            }
            if(parsed==null)Text(tr("Gebruik unieke kanaalnamen en categorieën. Maximaal 40 kanalen en 20 aliassen per kanaal."),color=MaterialTheme.colorScheme.error)
            TextButton(enabled=draft.size<40,onClick={draft=draft+ChannelRailRule("",emptyList())}){Text(tr("+ Kanaal toevoegen"))}
            TextButton(onClick={draft=defaultChannelRules}){Text(tr("Standaard herstellen"))}
        }
    },confirmButton={TextButton(enabled=parsed!=null,onClick={parsed?.let(save);close()}){Text(tr("Opslaan"))}},
        dismissButton={TextButton(onClick=close){Text(tr("Annuleren"))}})
    picking?.let{i->
        val rule=draft.getOrNull(i)
        if(rule!=null){
            var query by remember(i){mutableStateOf("")}
            AlertDialog(onDismissRequest={picking=null},title={Text(tr("Providercategorie koppelen"))},text={
                Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                    OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),label={Text(tr("Zoeken"))},singleLine=true)
                    LazyColumn(Modifier.heightIn(max=300.dp)){
                        items(groups.filter{it.contains(query,true)},key={it}){group->
                            val selected=rule.aliases.any{railWords(it)==railWords(group)}
                            TextButton(enabled=selected || rule.aliases.count{it.isNotBlank()}<20,onClick={
                                val next=if(selected)rule.aliases.filterNot{railWords(it)==railWords(group)}
                                    else rule.aliases.filter{it.isNotBlank()}+(if(group.any{it==',' || it=='\n' || it=='\r'} || group.length>120)railWords(group).take(120) else group)
                                edit(i,rule.copy(aliases=next))
                            }){Text((if(selected)"✓ " else "+ ")+group)}
                        }
                    }
                    if(groups.isEmpty())Text(tr("Nog geen categorieën gevonden. Je kunt categorieën ook zelf invoeren."),style=MaterialTheme.typography.bodySmall)
                }
            },confirmButton={TextButton(onClick={picking=null}){Text(tr("Gereed"))}})
        }
    }
}

/** Generous for a very large catalog on a slow phone, but never an endless spinner. */
private const val RAIL_READ_MS=45_000L
private const val RAIL_WATCHDOG_MS=60_000L
/** A refresh may use only a small share of the time; the read itself can take seconds. */
internal fun railRefreshDelay(readMillis:Long):Long=(readMillis*20).coerceIn(15_000L,300_000L)
internal data class RailLoad(val index:CatalogRailIndex?=null,val failed:Boolean=false)

@Composable internal fun rememberCatalogRails(vm:MainModel,scope:CatalogBrowseScope,session:String,sourceScope:String,
    bundled:Boolean,rules:List<GenreRailRule>,channelRules:List<ChannelRailRule>,enabled:Boolean,initial:CatalogRailIndex?=null):RailLoad{
    val c=scope.choice
    var rows by remember(scope,session,sourceScope,bundled){mutableStateOf<List<CatalogRailRow>?>(null)}
    var error by remember(scope,session,sourceScope,bundled){mutableStateOf(false)}
    val context=LocalContext.current.applicationContext
    val revision by MetadataPreferences.changes.collectAsState()
    val language=remember(context,revision){MetadataPreferences(context).language()}
    var metadata by remember(scope.sources,scope.kind,language){mutableStateOf<Map<MetadataFilterIdentity,List<String>>>(emptyMap())}
    var index by remember(scope,session,sourceScope,bundled){mutableStateOf(initial)}
    var eligibilityRevision by remember(scope){mutableLongStateOf(0L)}
    val firstSession=remember{session}
    // Do not display a retained index after a hard physical eligibility change, including while flat.
    var observed by remember{mutableStateOf(false)}
    LaunchedEffect(enabled){if(enabled)observed=true}
    LaunchedEffect(scope,vm.engine.db,observed){
        if(!observed)return@LaunchedEffect
        val tables=buildList{
            addAll(listOf("active_catalog","visibility_rules","group_regions","country_overrides"))
            if(c.favorites)add("personal_library_entries")
            if(c.sort==BrowseSort.MANUAL)add("manual_order")
        }
        vm.engine.db.invalidationTracker.createFlow(*tables.toTypedArray(),emitInitialState=false).collect{
            rows=null;index=null;eligibilityRevision++
        }
    }
    LaunchedEffect(scope,session,sourceScope,bundled,enabled,eligibilityRevision){
        if(!enabled)return@LaunchedEffect
        val requestedRevision=eligibilityRevision
        // An index handed over by another screen is current until the catalog or the identities change.
        if(initial!=null && index===initial && requestedRevision==0L && session==firstSession)return@LaunchedEffect
        if(scope.sources.isEmpty()){rows=emptyList();return@LaunchedEffect}
        try{
            while(isActive){
                // This is a foreground browse, not optional work. No shared gate/mutex.
                val started=android.os.SystemClock.elapsedRealtime()
                val next=withTimeoutOrNull(RAIL_READ_MS){
                    val projection=vm.engine.db.readRailProjection(scope,session,sourceScope,bundled)
                    withContext(Dispatchers.Default){collapseRailProjection(projection)}
                }
                if(requestedRevision==eligibilityRevision){
                    if(next!=null){rows=next;error=false}
                    else if(rows==null)error=true
                }
                delay(railRefreshDelay(android.os.SystemClock.elapsedRealtime()-started))
            }
        }catch(e:CancellationException){throw e}catch(_:Exception){if(requestedRevision==eligibilityRevision){rows=null;index=null;error=true}}
    }
    // A native reader waiting for a saturated IO lane must not leave the UI spinning forever.
    LaunchedEffect(enabled,eligibilityRevision,index==null){
        if(enabled && index==null){
            delay(RAIL_WATCHDOG_MS)
            if(index==null)error=true
        }
    }
    LaunchedEffect(scope.sources,scope.kind,language,enabled){
        if(!enabled)return@LaunchedEffect
        try{
            val cache=withContext(Dispatchers.IO){MetadataCache(MetadataCacheDb.get(context),vm.engine.crypto)}
            while(isActive){
                val stamps=cache.stamps().first()
                metadata=withContext(Dispatchers.IO){
                    buildMap<MetadataFilterIdentity,List<String>>{
                        for(stamp in stamps){
                            val entry=cache.filterEntry(stamp.key,System.currentTimeMillis()) ?: continue
                            val id=entry.identity ?: continue
                            if(id.kind==scope.kind.name && id.source in scope.sources && entry.language==language){
                                val genres=entry.record.details?.genres.orEmpty()
                                if(genres.isNotEmpty())put(id,genres)
                            }
                        }
                    }
                }
                delay(30000L)
            }
        }catch(e:CancellationException){throw e}catch(_:Exception){metadata=emptyMap()}
    }
    LaunchedEffect(rows,rules,channelRules,metadata,scope.kind,scope.search.isNotBlank(),enabled,eligibilityRevision){
        if(!enabled)return@LaunchedEffect
        val snapshot=rows ?: return@LaunchedEffect
        val requestedRevision=eligibilityRevision
        val result=withContext(Dispatchers.Default){buildCatalogRails(snapshot,rules,metadata,scope.kind.name,channelRules,mainGenreOnly=scope.search.isNotBlank())}
        if(requestedRevision==eligibilityRevision){index=result;error=false}
    }
    return RailLoad(index,error)
}

/** Every read revalidates the exact physical row; the caller may only retain it for the current index. */
internal suspend fun MainModel.railMedia(row:CatalogRailRow,kind:MediaKind):Media?=try{
    withTimeoutOrNull(8000L){withContext(Dispatchers.IO){
        engine.db.readRailCard(row,kind)?.takeIf{
            it.generation==row.generation && it.title==row.title && it.category==row.category && it.releaseDate==row.releaseDate
        }?.let{physical->engine.crypto.media(physical).copy(presentationKey=row.presentationKey,variantCount=row.variantCount)}
    }}
}catch(e:CancellationException){throw e}catch(_:Exception){null}

@Composable internal fun CatalogRailContent(load:RailLoad,mode:CatalogRailMode,vm:MainModel,scope:CatalogBrowseScope,
    openDetails:(Media,Boolean)->Unit,retry:()->Unit,holder:SaveableStateHolder,viewport:MutableMap<String,Media>,active:Boolean=true,paused:Boolean=false,
    collections:List<CatalogRail> = emptyList(),layout:RailLayout=RailLayout(),openRail:((CatalogRail)->Unit)?=null,swipeRail:((CatalogRail)->Unit)?=null,openExternal:(String)->Unit={},openSeries:(String)->Unit={},emptyText:String=tr("Synchroniseer je bronnen of wijzig de filters.")){
    holder.SaveableStateProvider(mode.name){
        val local=when(mode){CatalogRailMode.CHANNEL->load.index?.channels;CatalogRailMode.GENRE->load.index?.genres;else->null}
        val rails=remember(local,collections,layout){local?.let{arrangeRails(it+collections,layout)}}
        // While searching, results come first and the billboard makes way.
        val billboard=scope.search.isBlank() && !load.failed
        val heroes=rememberHeroes(vm,scope,mode,remember(rails){rails?.filter{it.cards.isNotEmpty()}}.takeIf{billboard},active)
        val list=rememberLazyListState()
        val pager=rememberPagerState{heroes.size}
        val resolved=remember(load.index){LruCache<CatalogRailRow,Media>(400)}
        BillboardStage(heroes,pager,list,active && billboard)
        when{
            load.failed->TextButton(onClick=retry,modifier=Modifier.padding(horizontal=16.dp)){Text(tr("Categorieën laden mislukt · opnieuw proberen"))}
            rails==null->RailSkeleton()
            rails.isEmpty()->Empty(tr("Geen resultaten"),emptyText)
            else->LazyColumn(Modifier.fillMaxSize(),list,verticalArrangement=Arrangement.spacedBy(22.dp),contentPadding=PaddingValues(bottom=24.dp)){
                // The height is reserved from the first frame, so rails never jump when artwork arrives.
                if(billboard)item(key="billboard",contentType="billboard"){
                    if(heroes.isEmpty())Spacer(Modifier.fillMaxWidth().height(billboardHeight()))
                    else{
                        val coroutine=rememberCoroutineScope()
                        val lifecycle=LocalLifecycleOwner.current.lifecycle
                        val enter=remember{Animatable(0f)}
                        LaunchedEffect(Unit){enter.animateTo(1f,tween(320))}
                        Billboard(heroes,pager,running=active && !paused,play={m->
                            vm.entryActions.start(coroutine){
                                vm.playChecked(m,scope,smart=m.kind==MediaKind.MOVIE && m.variantCount>1,
                                    stillHere={lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)})
                            }
                        },details={m->vm.entryActions.cancel();openDetails(m,false)},modifier=Modifier.helpTopic("billboard").graphicsLayer{alpha=enter.value})
                    }
                }
                items(rails,key={"rail:"+it.key},contentType={"rail"}){rail->
                    Column(Modifier.helpTopic(if(rail.series.isNotEmpty())"rail.series" else if(rail.collection!=null)"rail.collection" else "rail"),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        RailHeader(rail,scope.kind==MediaKind.SERIES,openRail?.let{{it(rail)}},swipeRail?.takeIf{rail.entries.size>1}?.let{{it(rail)}})
                        if(rail.series.isNotEmpty()){
                            val seen=seenFilms(vm)
                            LazyRow(horizontalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(horizontal=16.dp)){
                                items(rail.series.take(SERIES_RAIL_LIMIT),key={it.key},contentType={"series"}){s->FilmSeriesCard(s,seen,Modifier.width(264.dp)){openSeries(s.key)}}
                            }
                            return@Column
                        }
                        val entries=remember(rail){railEntries(rail)}
                        LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(horizontal=16.dp)){
                            items(entries,key={it.key},contentType={if(it.row!=null)"poster" else "external"}){entry->
                                Box(Modifier.width(124.dp)){
                                    val row=entry.row
                                    if(row!=null)RailMediaCard(row,vm,scope,openDetails,viewport,rail.key+":"+row.presentationKey,resolved)
                                    else ExternalTitleCard(entry.title!!,false){openExternal(entry.title.ref)}
                                }
                            }
                            val rest=rail.entries.size-entries.size
                            if(rest>0 && openRail!=null)item(key="more",contentType="more"){Box(Modifier.width(124.dp)){MoreCard(rest){openRail(rail)}}}
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun RailSkeleton(){
    val transition=rememberInfiniteTransition(label="rails loading")
    val pulse=transition.animateFloat(.25f,.6f,infiniteRepeatable(tween(900),RepeatMode.Reverse),label="pulse")
    val fill=MaterialTheme.colorScheme.surfaceVariant
    Column(Modifier.fillMaxSize().clipToBounds().graphicsLayer{alpha=pulse.value}.semantics{contentDescription=tr("Catalogus laden")}
        .wrapContentHeight(Alignment.Top,unbounded=true),verticalArrangement=Arrangement.spacedBy(22.dp)){
        Spacer(Modifier.height(billboardHeight()))
        repeat(2){Column(Modifier.padding(start=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Box(Modifier.size(150.dp,20.dp).background(fill,MaterialTheme.shapes.small))
            Row(Modifier.wrapContentWidth(Alignment.Start,unbounded=true),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                repeat(6){Box(Modifier.width(124.dp).aspectRatio(2f/3f).background(fill,MaterialTheme.shapes.small))}
            }
        }}
    }
}

@Composable private fun RailMediaCard(row:CatalogRailRow,vm:MainModel,scope:CatalogBrowseScope,openDetails:(Media,Boolean)->Unit,viewport:MutableMap<String,Media>,viewportKey:String,known:LruCache<CatalogRailRow,Media>){
    var media by remember(row,scope,known){mutableStateOf(known.get(row))}
    var resolved by remember(row,scope,known){mutableStateOf(false)}
    LaunchedEffect(row,scope,known){
        if(media==null)media=vm.railMedia(row,scope.kind)?.also{known.put(row,it)}
        resolved=true
    }
    val m=media
    if(m==null)Surface(Modifier.fillMaxWidth().aspectRatio(2f/3f),shape=MaterialTheme.shapes.small,color=MaterialTheme.colorScheme.surfaceVariant){if(resolved)Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){Text(tr("Niet beschikbaar"),style=MaterialTheme.typography.labelSmall)}}
    else{
        DisposableEffect(m,viewport,viewportKey){viewport[viewportKey]=m;onDispose{viewport.remove(viewportKey)}}
        LaunchedEffect(m,vm.identityEnabled){if(vm.identityEnabled)vm.identityRunner.offer(listOf(m))}
        MediaGridCard(m,vm.sources.find{it.id==m.source},vm.isFavorite(m),vm.resumePosition(m),
            play={vm.play(m)},favorite={vm.favorite(m)},vm=vm,scope=scope,openDetails=openDetails,poster=true)
    }
}
