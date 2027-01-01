package nl.streamcore

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.platform.testTag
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
/** A bundle gets its time just before it is stored; a read that began in between did not see it. */
private const val BUNDLE_COMMIT_NANOS=5_000_000_000L
internal data class RailLoad(val index:CatalogRailIndex?=null,val failed:Boolean=false)

@Composable internal fun rememberCatalogRails(vm:MainModel,scope:CatalogBrowseScope,session:String,sourceScope:String,
    bundled:Boolean,rules:List<GenreRailRule>,channelRules:List<ChannelRailRule>,enabled:Boolean,initial:CatalogRailIndex?=null):RailLoad{
    val c=scope.choice
    // The rails belong to the request. Everything else that changes is read behind them, see CatalogContinuity.
    val request=remember(scope){scope.request()}
    var rows by remember(request,bundled){mutableStateOf<List<CatalogRailRow>?>(null)}
    var error by remember(request,bundled){mutableStateOf(false)}
    val context=LocalContext.current.applicationContext
    val revision by MetadataPreferences.changes.collectAsState()
    val language=remember(context,revision){MetadataPreferences(context).language()}
    var metadata by remember(scope.sources,scope.kind,language){mutableStateOf<Map<MetadataFilterIdentity,List<String>>>(emptyMap())}
    var index by remember(request,bundled){mutableStateOf(initial)}
    // One for as long as this request is on screen, also when another screen takes the list over.
    var ranking by remember(request,bundled){mutableStateOf(initial?.ranking)}
    var eligibilityRevision by remember(request){mutableLongStateOf(0L)}
    var changes by remember(request){mutableLongStateOf(0L)}
    // When the read of [rows] began; an index of another screen may be older than any bundle of this session.
    var readAt by remember(request,bundled){mutableLongStateOf(if(initial!=null)1L else 0L)}
    var genresRead by remember(scope.sources,scope.kind,language){mutableStateOf(false)}
    val inputs by rememberUpdatedState(RailInputs(scope,session,sourceScope,changes))
    val firstInputs=remember(request,bundled){inputs}
    var observed by remember{mutableStateOf(false)}
    LaunchedEffect(enabled){if(enabled)observed=true}
    // Do not display a retained index after somebody hid something or moved it to another country, including while flat.
    LaunchedEffect(request,vm.engine.db,observed){
        if(!observed)return@LaunchedEffect
        vm.engine.db.invalidationTracker.createFlow("visibility_rules","country_overrides",emitInitialState=false).collect{
            rows=null;index=null;eligibilityRevision++
        }
    }
    // A finished import, a favorite or another order changes the rails that are there.
    LaunchedEffect(request,vm.engine.db,observed){
        if(!observed)return@LaunchedEffect
        val tables=buildList{
            addAll(listOf("active_catalog","group_regions"))
            if(c.favorites)add("personal_library_entries")
            if(c.sort==BrowseSort.MANUAL)add("manual_order")
        }
        vm.engine.db.invalidationTracker.createFlow(*tables.toTypedArray(),emitInitialState=false).collect{changes++}
    }
    LaunchedEffect(request,bundled,enabled,eligibilityRevision){
        if(!enabled)return@LaunchedEffect
        val requestedRevision=eligibilityRevision
        // An index handed over by another screen is current until the catalog or the identities change.
        if(initial!=null && index===initial && requestedRevision==0L){
            val seen=vm.engine.db.changes.mark()
            merge(snapshotFlow{inputs}.filter{it!=firstInputs}.map{},vm.engine.db.changes.after(seen).map{}).first()
        }
        if(scope.sources.isEmpty()){rows=emptyList();return@LaunchedEffect}
        val hold=BundleHold()
        while(isActive){
            // This is a foreground browse, not optional work. No shared gate/mutex.
            val started=android.os.SystemClock.elapsedRealtime()
            val startedNanos=android.os.SystemClock.elapsedRealtimeNanos()
            val wanted=inputs
            var waiting=false
            var mark:Long?=null
            try{
                val shown=rows
                val before=vm.engine.db.changes.mark()
                val next=withTimeoutOrNull(RAIL_READ_MS){
                    val projection=vm.engine.db.readRailProjection(wanted.scope,wanted.session,wanted.sourceScope,bundled)
                    withContext(Dispatchers.Default){
                        val found=collapseRailProjection(projection)
                        hold.rows(shown,found,android.os.SystemClock.elapsedRealtime()).also{waiting=it!==found}
                    }
                }
                if(requestedRevision==eligibilityRevision){
                    if(next!=null){rows=next;readAt=startedNanos;error=false;mark=before}
                    else if(rows==null)error=true
                }
            }catch(e:CancellationException){throw e}
            // A failed refresh leaves the rails as they are; only a first read has nothing to show.
            catch(_:Exception){if(requestedRevision==eligibilityRevision && rows==null)error=true}
            val elapsed=android.os.SystemClock.elapsedRealtime()-started
            val settle=railSettleDelay(elapsed)
            delay(settle)
            withTimeoutOrNull(if(waiting)BUNDLE_RECHECK_MS else (railRefreshDelay(elapsed)-settle).coerceAtLeast(1L)){snapshotFlow{inputs}.first{it!=wanted}}
            // As long as nothing was bundled, hidden or replaced, another read would give the same rails.
            if(!waiting)mark?.let{seen->merge(snapshotFlow{inputs}.filter{it!=wanted}.map{},vm.engine.db.changes.after(seen).map{}).first()}
        }
    }
    // Between two reads of the whole list, bundles that were just made join in place.
    LaunchedEffect(request,bundled,enabled,eligibilityRevision){
        if(!enabled || !bundled)return@LaunchedEffect
        while(isActive){
            snapshotFlow{readAt}.first{it>0L}
            val seen=vm.engine.db.changes.mark();val from=readAt;val wanted=inputs
            val shown=rows ?: initial?.rows?.takeIf{index===initial}
            if(shown!=null)try{
                val next=withContext(Dispatchers.IO){
                    withNewBundles(shown,vm.engine.db.identityIndex().membersSince(scope.kind.name,wanted.scope.sources,wanted.session,wanted.sourceScope,(from-BUNDLE_COMMIT_NANOS).coerceAtLeast(0L)))
                }
                // A complete read that finished meanwhile is newer than what this one started from.
                if(next!==shown && readAt==from)rows=next
            }catch(e:CancellationException){throw e}catch(_:Exception){/* The next read of the whole list has them too. */}
            merge(snapshotFlow{readAt}.filter{it!=from}.map{},vm.engine.db.changes.after(seen).map{}).first()
            delay(BUNDLE_PATCH_MS)
        }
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
            var seen:Pair<Long,RatingState>?=null
            while(isActive){
                val scores=TitleRatings.state.value;val known=withContext(Dispatchers.IO){cache.known()}
                if(seen!=known.revision to scores)metadata=withContext(Dispatchers.IO){
                    val votes=mutableListOf<VoteCount>()
                    buildMap<MetadataFilterIdentity,List<String>>{
                        for(t in known.rows.values){
                            val id=t.identity ?: continue
                            if(id.kind==scope.kind.name && t.language==language){
                                scores.score(t.key,t.rating,t.votes).let{s->s.votes?.takeIf{it>0}?.let{votes+=VoteCount(PhysicalCatalogKey(id.source,id.id),s.source ?: t.provider,it)}}
                                if(id.source in scope.sources && t.genres.isNotEmpty())put(id,t.genres)
                            }
                        }
                    }.also{CatalogPopularity.publish(scope.kind,popularity(votes))}
                }
                seen=known.revision to scores
                genresRead=true
                delay(30000L)
            }
        }catch(e:CancellationException){throw e}catch(_:Exception){metadata=emptyMap();genresRead=true}
    }
    LaunchedEffect(rows,rules,channelRules,metadata,genresRead,scope.kind,scope.search.isNotBlank(),enabled,eligibilityRevision){
        if(!enabled)return@LaunchedEffect
        // The index of another screen already has its genres; without them those rows would leave and come back.
        if(initial!=null && index===initial && !genresRead)return@LaunchedEffect
        val snapshot=rows ?: return@LaunchedEffect
        val requestedRevision=eligibilityRevision
        if(c.sort==BrowseSort.ADDED_NEW && ranking==null)ranking=CatalogRanking(System.currentTimeMillis(),CatalogPopularity.of(scope.kind))
        val order=ranking.takeIf{c.sort==BrowseSort.ADDED_NEW}
        val result=withContext(Dispatchers.Default){buildCatalogRails(snapshot,rules,metadata,scope.kind.name,channelRules,mainGenreOnly=scope.search.isNotBlank(),ranking=order)}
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
    openDetails:(Media,Boolean)->Unit,retry:()->Unit,holder:SaveableStateHolder,active:Boolean=true,paused:Boolean=false,
    collections:List<CatalogRail> = emptyList(),layout:RailLayout=RailLayout(),openRail:((CatalogRail)->Unit)?=null,swipeRail:((CatalogRail)->Unit)?=null,openExternal:(String)->Unit={},openSeries:(String)->Unit={},emptyText:String=tr("Synchroniseer je bronnen of wijzig de filters."),top:Int=0){
    holder.SaveableStateProvider(mode.name){
        val local=when(mode){CatalogRailMode.CHANNEL->load.index?.channels;CatalogRailMode.GENRE->load.index?.genres;else->null}
        val rails=remember(local,collections,layout){local?.let{arrangeRails(it+collections,layout,usual=load.index?.usual.orEmpty())}}
        // While searching, results come first and the billboard makes way.
        val billboard=scope.search.isBlank() && !load.failed
        val heroes=rememberHeroes(vm,scope,mode,remember(rails){rails?.filter{it.cards.isNotEmpty()}},active,billboard,load.index?.ranking)
        val list=rememberListFrom(top)
        // Back at the row that was in view, also when a row above it arrives later. Whoever scrolls first has the say.
        val left=rememberLeftAt(top){list.leftAt()}
        var looking by remember(left){mutableStateOf(left!=null)}
        if(looking){
            LaunchedEffect(list){snapshotFlow{list.isScrollInProgress}.first{it};looking=false}
            SideEffect{
                val at=rails?.indexOfFirst{"rail:"+it.key==left?.key} ?: -1
                if(at>=0 && looking){list.requestScrollToItem(at+(if(billboard)1 else 0),left!!.offset);looking=false}
            }
        }
        val pager=rememberPagerFrom(top){heroes.size}
        val request=remember(scope){scope.request()}
        val known=remember(request){RailCards()}
        val light=remember{BillboardLight()}
        LocalPosterShelf.current?.let{shelf->if(active && !paused)RailsAhead(shelf,list,rails){row->known.get(row) ?: vm.railMedia(row,scope.kind)?.also{known.put(row,it)}}}
        BillboardStage(heroes,pager,list,active && billboard,light)
        // The title of an earlier visit does not wait for the rails. A list that was scrolled down keeps its place instead.
        val ahead=rails==null && billboard && heroes.isNotEmpty() && list.firstVisibleItemIndex==0
        when{
            load.failed->TextButton(onClick=retry,modifier=Modifier.padding(horizontal=16.dp)){Text(tr("Categorieën laden mislukt · opnieuw proberen"))}
            rails==null && !ahead->RailSkeleton(scope.kind,billboard)
            rails?.isEmpty()==true->Empty(tr("Geen resultaten"),emptyText)
            else->LazyColumn(Modifier.fillMaxSize().testTag(if(rails!=null)"catalog-rails-list" else "catalog-rails-loading"),list,verticalArrangement=Arrangement.spacedBy(22.dp),contentPadding=PaddingValues(bottom=24.dp),userScrollEnabled=rails!=null){
                // The height is reserved from the first frame, so rails never jump when artwork arrives.
                if(billboard)item(key="billboard",contentType="billboard"){
                    if(heroes.isEmpty())BillboardPlaceholder(scope.kind)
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
                        },details={m->vm.entryActions.cancel();openDetails(m,false)},modifier=Modifier.helpTopic("billboard").graphicsLayer{alpha=enter.value},light=light)
                    }
                }
                if(rails==null){item(key="loading",contentType="loading"){RailRowsSkeleton()};return@LazyColumn}
                items(rails,key={"rail:"+it.key},contentType={"rail"}){rail->
                    Column(quietly().helpTopic(if(rail.series.isNotEmpty())"rail.series" else if(rail.collection!=null)"rail.collection" else "rail"),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        RailHeader(rail,scope.kind==MediaKind.SERIES,openRail?.let{{it(rail)}},swipeRail?.takeIf{rail.entries.size>1}?.let{{it(rail)}})
                        if(rail.series.isNotEmpty()){
                            val seen=seenFilms(vm)
                            val row=rememberListFrom(top)
                            val banners=rail.series.take(SERIES_RAIL_LIMIT)
                            val queue=rememberCollectionQueue(vm,banners,active && !paused)
                            SideEffect{val keys=banners.map{it.key};if(queue.shown!=keys)queue.shown=keys}
                            LaunchedEffect(row,list,queue){snapshotFlow{
                                if(list.layoutInfo.visibleItemsInfo.none{it.key=="rail:"+rail.key})emptyList()
                                else if(row.isScrollInProgress || list.isScrollInProgress)emptyList()
                                else row.layoutInfo.visibleItemsInfo.mapNotNull{it.key as? String}
                            }.distinctUntilChanged().collectLatest{keys->delay(300);queue.look(keys.filter{it in queue.shown})}}
                            DisposableEffect(queue){onDispose{queue.look(emptyList())}}
                            LazyRow(state=row,horizontalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(horizontal=16.dp)){
                                items(banners,key={it.key},contentType={"series"}){s->FilmSeriesCard(s,seen,quietly(Modifier.width(264.dp)),busy=queue.current==s.key){openSeries(s.key)}}
                            }
                            return@Column
                        }
                        val entries=remember(rail){railEntries(rail)}
                        LazyRow(state=rememberListFrom(top),horizontalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(horizontal=16.dp)){
                            items(entries,key={it.place},contentType={if(it.row!=null)"poster" else "external"}){entry->
                                Box(quietly(Modifier.width(124.dp))){
                                    val row=entry.row
                                    if(row!=null)CatalogRowCard(row,scope.kind,vm,scope,known,openDetails,compare=true)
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

/** The page in its final shape; while searching there is no featured title to expect. */
@Composable internal fun RailSkeleton(kind:MediaKind,billboard:Boolean){
    Column(Modifier.fillMaxSize().clipToBounds()
        .wrapContentHeight(Alignment.Top,unbounded=true),verticalArrangement=Arrangement.spacedBy(22.dp)){
        if(billboard)BillboardPlaceholder(kind)
        RailRowsSkeleton()
    }
}
@Composable private fun RailRowsSkeleton(){
    val fill=placeholderFill()
    Column(Modifier.semantics{contentDescription=tr("Catalogus laden")},verticalArrangement=Arrangement.spacedBy(22.dp)){
        repeat(2){Column(Modifier.padding(start=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Box(Modifier.size(150.dp,20.dp).background(fill,MaterialTheme.shapes.small))
            Row(Modifier.wrapContentWidth(Alignment.Start,unbounded=true),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                repeat(6){Column(Modifier.width(124.dp)){Box(Modifier.fillMaxWidth().aspectRatio(2f/3f).background(fill,MaterialTheme.shapes.small));CardLines()}}
            }
        }}
    }
}
