package nl.streamcore

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.flowOn
import nl.streamcore.ipc.*

/** Everything a discovery page needs from the current catalog. One index serves all collections and lists. */
internal class DiscoveryContext(val vm:MainModel,val nav:DiscoveryNavigator,val kind:MediaKind,val scope:CatalogBrowseScope,val index:CatalogRailIndex?,val failed:Boolean,
    val collections:List<CatalogRail>,val known:RailCards,val openMedia:(Media,Boolean)->Unit,val openExternal:(String)->Unit,
    /** Another window lies over the page; nothing here plays meanwhile. */
    val covered:Boolean=false,val openSettings:(SettingsPageId)->Unit={}){
    val series get()=kind==MediaKind.SERIES
    val rails:List<CatalogRail> get()=collections+index?.channels.orEmpty()+index?.genres.orEmpty()
    fun rail(key:String)=rails.firstOrNull{it.key==key}
}

@Composable internal fun DiscoveryScreen(vm:MainModel,nav:DiscoveryNavigator,openSettings:(SettingsPageId)->Unit){
    val route=nav.route ?: return
    val kind=nav.kind
    BackHandler{nav.back()}
    val shelf=vm.shelves[kind]
    val sources=vm.sources.filter{it.enabled}.map{it.id}
    val plain=remember(kind,sources,vm.profile){CatalogBrowseScope(sources,kind,BrowseChoice(excludedRegions=vm.browsePreferences.read(kind,"").excludedRegions),"",null,Long.MAX_VALUE,null,0,"",vm.profile)}
    val scope=if(nav.filtered && shelf!=null)shelf.scope else plain
    val session by IdentityPublication.session.collectAsState()
    val load=rememberCatalogRails(vm,scope,session,remember(vm.sources){bundleScope(vm.sources)},vm.bundleEnabled,remember{vm.browsePreferences.genreRules()},remember{vm.browsePreferences.channelRules()},
        enabled=route !is DiscoveryRoute.Swipe && route!=DiscoveryRoute.Live && route!=DiscoveryRoute.Lists && route!=DiscoveryRoute.Calendar && route!=DiscoveryRoute.SeriesOverview && route !is DiscoveryRoute.Series,initial=shelf?.takeIf{it.scope==scope}?.index)
    val collections=rememberCollectionRails(vm,load.index,kind,includeEmpty=true)
    val known=remember(scope.request()){RailCards()}
    var opened by remember{mutableStateOf<Pair<Media,Boolean>?>(null)}
    var external by rememberSaveable{mutableStateOf<String?>(null)}
    val context=DiscoveryContext(vm,nav,kind,scope,load.index,load.failed,collections,known,{m,compact->opened=m to compact},{external=it},opened!=null || external!=null,openSettings)
    LaunchedEffect(route==DiscoveryRoute.Live){if(route==DiscoveryRoute.Live){opened=null;external=null}}
    val pages=rememberSaveableStateHolder()
    // Read and worked on here instead of on the overview itself, so both go on while one of its collections is open.
    val overview=DiscoveryRoute.SeriesOverview in nav.stack
    val series=if(overview)rememberFilmSeries(vm) else null
    val queue=if(overview)rememberCollectionQueue(vm,series,route==DiscoveryRoute.SeriesOverview && !context.covered) else null
    Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background,contentColor=MaterialTheme.colorScheme.onBackground){
        // Choosing with cards fills the screen, like the player does.
        WithProcessBar(vm,Modifier.safeDrawingPadding(),shown=route !is DiscoveryRoute.Swipe && route!=DiscoveryRoute.Live){Box(Modifier.fillMaxSize(),contentAlignment=Alignment.TopCenter){
            // A film series and a swipe order their own lookups.
            val lists=route !is DiscoveryRoute.Series && route !is DiscoveryRoute.Swipe && route!=DiscoveryRoute.Live
            OnScreenPosters(vm,lists && !context.covered){pages.SaveableStateProvider(route.encode()+":"+kind.name){
                when(route){
                    DiscoveryRoute.Home->DiscoveryHome(context)
                    is DiscoveryRoute.Rail->RailPage(context,route.key)
                    DiscoveryRoute.Lists->ListBrowser(context){openSettings(SettingsPageId.ADDON_METADATA)}
                    is DiscoveryRoute.ListPreview->ListPreviewPage(context,route.key)
                    is DiscoveryRoute.Edit->CollectionEditor(context,route.id,route.list)
                    DiscoveryRoute.Watchlist->ExternalWatchlist(context)
                    DiscoveryRoute.Calendar->CalendarPage(context)
                    DiscoveryRoute.ForYou->ForYouPage(context)
                    is DiscoveryRoute.SwipeSetup->SwipeSetupPage(context,route.rails)
                    is DiscoveryRoute.Swipe->SwipePage(context,route.session)
                    DiscoveryRoute.Live->LiveLobbyPage(context)
                    DiscoveryRoute.SeriesOverview->FilmSeriesOverview(vm,series,queue!!,nav::back,nav::close){nav.push(DiscoveryRoute.Series(it))}
                    is DiscoveryRoute.Series->FilmSeriesPage(route.key,vm,nav::back,nav::close,covered=context.covered,read={if(overview)series else rememberFilmSeries(vm)}){opened=it to false}
                }
            }}
        }}
    }
    external?.let{ref->ExternalTitleDialog(ref,vm,openMedia={external=null;opened=it to false}){external=null}}
    // Outside the filters of the page a title still opens; the regular details decide what can be played.
    opened?.let{(m,compact)->MediaDetailsDialog(m,vm,scope,compact){opened=null}}
}

@Composable internal fun KindSwitch(kind:MediaKind,select:(MediaKind)->Unit){
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()){
        listOf(MediaKind.MOVIE to tr("Films"),MediaKind.SERIES to tr("Series")).forEachIndexed{i,(value,label)->
            SegmentedButton(selected=kind==value,onClick={select(value)},shape=SegmentedButtonDefaults.itemShape(i,2),icon={}){Text(label)}
        }
    }
}
@Composable private fun DiscoveryHome(c:DiscoveryContext){
    val context=LocalContext.current.applicationContext
    val store=remember(context){SwipeStore(CatalogDb.open(context),Collections.engine(context).let{c.vm.engine.crypto})}
    var sessions by remember{mutableStateOf<List<SwipeSession>>(emptyList())}
    var epoch by remember{mutableIntStateOf(0)}
    val coroutine=rememberCoroutineScope()
    LaunchedEffect(epoch){sessions=withContext(Dispatchers.IO){store.sessions(c.vm.profile.id)}}
    Column(Modifier.widthIn(max=900.dp).fillMaxSize().helpTopic("screen.discover")){
        SettingsBar(tr("Ontdekken"),c.nav::back,c.nav::close)
        LazyColumn(Modifier.weight(1f).testTag("discover-home"),contentPadding=PaddingValues(bottom=28.dp),verticalArrangement=Arrangement.spacedBy(18.dp)){
            item{Box(Modifier.padding(horizontal=16.dp)){KindSwitch(c.kind,c.nav::select)}}
            item{
                Surface(onClick={c.nav.push(DiscoveryRoute.SwipeSetup(emptyList()))},modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp).helpTopic("discover.swipe").testTag("discover-swipe"),shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surfaceContainer){
                    Row(Modifier.background(Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha=.28f),MaterialTheme.colorScheme.tertiary.copy(alpha=.16f)))).padding(20.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)){
                        Icon(Icons.Default.Style,null,Modifier.size(40.dp),tint=MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f)){
                            Text(tr("Swipe en kies"),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold)
                            Text(tr("Alleen, om de beurt of ieder op een eigen toestel. StreamCore laat zien wat iedereen wil kijken."),style=MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            if(sessions.isNotEmpty())item{
                Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
                    Text(tr("Laatste swipes"),Modifier.padding(horizontal=16.dp).semantics{heading()},style=MaterialTheme.typography.titleMedium)
                    LazyRow(contentPadding=PaddingValues(horizontal=16.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        items(sessions,key={it.id}){s->
                            Surface(onClick={c.nav.push(DiscoveryRoute.Swipe(s.id))},shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceContainer,modifier=Modifier.width(210.dp)){
                                Row(Modifier.padding(start=12.dp,top=8.dp,bottom=8.dp),verticalAlignment=Alignment.CenterVertically){
                                    Column(Modifier.weight(1f)){
                                        Text(s.name,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelLarge)
                                        Text(s.participants.joinToString{it.name},maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall)
                                        Text(if(s.finished)s.matches().size.let{if(it==1)"1 match" else "$it matches"} else tr("Nog bezig"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                                    }
                                    IconButton(onClick={coroutine.launch{withContext(Dispatchers.IO){store.delete(c.vm.profile.id,s.id)};epoch++}}){Icon(Icons.Default.Close,"Swipe "+s.name+tr(" verwijderen"),Modifier.size(18.dp))}
                                }
                            }
                        }
                    }
                }
            }
            item{
                Column(Modifier.padding(horizontal=16.dp)){
                    DiscoveryLink(Icons.Default.AutoAwesome,tr("Voor jou"),tr("Suggesties uit je eigen catalogus, met de reden erbij"),"discover.foryou"){c.nav.push(DiscoveryRoute.ForYou)}
                    if(!c.series)DiscoveryLink(Icons.Default.Layers,tr("Filmreeksen"),tr("Collecties met je voortgang, op jaartal of tijdlijn"),"discover.series"){c.nav.push(DiscoveryRoute.SeriesOverview)}
                    DiscoveryLink(Icons.Default.Explore,tr("Lijsten ontdekken"),tr("Openbare lijsten, filmreeksen en wisselende selecties"),"discover.lists"){c.nav.push(DiscoveryRoute.Lists)}
                    DiscoveryLink(Icons.Default.Bookmark,tr("Watchlist: nog te vinden"),tr("Titels die je wilt zien, met hun beschikbaarheid"),"discover.watchlist"){c.nav.push(DiscoveryRoute.Watchlist)}
                    DiscoveryLink(Icons.Default.CalendarMonth,tr("Releasekalender"),tr("Films en afleveringen van wat je volgt"),"discover.calendar"){c.nav.push(DiscoveryRoute.Calendar)}
                    DiscoveryLink(Icons.Default.Add,tr("Eigen collectie maken"),tr("Combineer kanalen, genres en lijsten"),"discover.collection"){c.nav.push(DiscoveryRoute.Edit(null))}
                }
            }
            item{Text(tr("Collecties"),Modifier.padding(horizontal=16.dp).semantics{heading()},style=MaterialTheme.typography.titleLarge)}
            when{
                c.failed && c.index==null->item{Text(tr("De catalogus kon niet worden geladen."),Modifier.padding(horizontal=16.dp))}
                c.index==null->item{LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal=16.dp))}
                c.collections.isEmpty()->item{Text(tr("Nog geen collecties. Zoek een lijst of stel er zelf een samen; daarna staat hij ook tussen je filmrijen."),Modifier.padding(horizontal=16.dp),color=MaterialTheme.colorScheme.onSurfaceVariant)}
            }
            items(c.collections,key={it.key}){rail->
                Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                    val open={c.nav.push(DiscoveryRoute.Rail(rail.key))}
                    RailHeader(rail,c.series,open,if(rail.entries.size>1)({c.nav.push(DiscoveryRoute.SwipeSetup(listOf(rail.key)))}) else null)
                    if(rail.entries.isEmpty())Text(if(c.series)tr("Geen series in deze collectie.") else tr("Geen films in deze collectie."),Modifier.padding(horizontal=16.dp),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    val entries=remember(rail){railEntries(rail)}
                    LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(horizontal=16.dp)){
                        items(entries,key={it.place}){entry->Box(quietly(Modifier.width(112.dp))){EntryCard(entry,c)}}
                        val rest=rail.entries.size-entries.size
                        if(rest>0)item(key="more"){Box(Modifier.width(112.dp)){MoreCard(rest,open)}}
                    }
                }
            }
        }
    }
}
@Composable private fun DiscoveryLink(icon:androidx.compose.ui.graphics.vector.ImageVector,title:String,text:String,topic:String,open:()->Unit){
    Row(Modifier.helpTopic(topic).fillMaxWidth().clickable(onClick=open).padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
        Icon(icon,null,tint=MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)){Text(title,style=MaterialTheme.typography.titleMedium);Text(text,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        Icon(Icons.Default.ChevronRight,null)
    }
}
@Composable internal fun EntryCard(entry:CollectionEntry,c:DiscoveryContext,watched:Boolean=false,reason:String?=null){
    val row=entry.row
    if(row!=null)Column{
        CatalogRowCard(row,c.kind,c.vm,c.scope,c.known,c.openMedia,compare=true)
        if(reason!=null)Text(reason,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary,maxLines=3,overflow=TextOverflow.Ellipsis)
    }
    else ExternalTitleCard(entry.title!!,watched){c.openExternal(entry.title.ref)}
}

/** Search, sort and filter inside one collection. Works on what is already on the device. */
@Composable internal fun EntryGrid(entries:List<CollectionEntry>,c:DiscoveryContext,external:Boolean,sort:CollectionSort,filter:AvailabilityFilter,loading:Boolean=false,reasons:Map<String,String> = emptyMap(),header:@Composable ColumnScope.()->Unit){
    val engine=Collections.engine(LocalContext.current)
    val watched by remember(engine,c.vm.profile){engine.dao.observeWatch(c.vm.profile.id)}.collectAsState(initial=emptyList())
    val saved=remember(watched){watched.toSet()}
    var query by rememberSaveable{mutableStateOf("")}
    var top by rememberSaveable{mutableIntStateOf(0)}
    SearchBack(query){query="";top++}
    var chosen by rememberSaveable(filter){mutableStateOf(filter)}
    var order by rememberSaveable(sort){mutableStateOf(sort)}
    val shown by produceState(entries,entries,query,chosen,order){
        value=withContext(Dispatchers.Default){
            val kept=entries.filter{e->(chosen==AvailabilityFilter.ALL || (e.row!=null)==(chosen==AvailabilityFilter.AVAILABLE)) && (query.isBlank() || SearchNormalizer.matches(query,e.name()))}
            if(order==sort)kept else sortEntries(kept,order)
        }
    }
    val grid=rememberGridFrom(top)
    // The header is the first place of the grid.
    LookAhead(grid,shown,1){entry->entry.row?.let{row->c.known.get(row) ?: c.vm.engine.cards.resolve(row,c.kind)?.also{c.known.put(row,it)}}}
    LazyVerticalGrid(GridCells.Adaptive(108.dp),Modifier.fillMaxSize().testTag("collection-grid"),state=grid,contentPadding=PaddingValues(start=16.dp,end=16.dp,bottom=28.dp),
        horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
        item(span={GridItemSpan(maxLineSpan)}){
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                header()
                OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),singleLine=true,label={Text(tr("Zoeken in deze collectie"))},leadingIcon={Icon(Icons.Default.Search,null)},trailingIcon={SearchClearAction(query,{query=""})})
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically){
                    var menu by remember{mutableStateOf(false)}
                    Box{
                        AssistChip(onClick={menu=true},label={Text(order.label)},leadingIcon={Icon(Icons.Default.Sort,null,Modifier.size(18.dp))})
                        DropdownMenu(menu,{menu=false}){CollectionSort.entries.forEach{o->DropdownMenuItem(text={Text(if(o==CollectionSort.SOURCE && !external)tr("Volgorde van de categorie") else o.label)},onClick={order=o;menu=false},trailingIcon={if(o==order)Icon(Icons.Default.Check,tr("Gekozen"))})}}
                    }
                    if(external)AvailabilityFilter.entries.forEach{f->FilterChip(chosen==f,{chosen=f},label={Text(f.label)})}
                }
            }
        }
        if(shown.isEmpty())item(span={GridItemSpan(maxLineSpan)}){Text(if(loading && entries.isEmpty())tr("Titels worden opgehaald…") else tr("Geen titels voor deze keuze."),Modifier.padding(vertical=24.dp),color=MaterialTheme.colorScheme.onSurfaceVariant)}
        items(shown,key={it.place},contentType={if(it.row!=null)"poster" else "external"}){entry->Box(quietly(Modifier)){EntryCard(entry,c,entry.title?.ref in saved,reasons[entry.key])}}
    }
}
@Composable private fun RailPage(c:DiscoveryContext,key:String){
    val rail=c.rail(key)
    val collection=rail?.collection
    val context=LocalContext.current.applicationContext
    val coroutine=rememberCoroutineScope()
    var problem by remember{mutableStateOf<String?>(null)}
    val active by Collections.active.collectAsState()
    val lists=collection?.sources.orEmpty().filter{it.type==CollectionSourceType.EXTERNAL}
    val busy=lists.any{it.value in active}
    val data=rememberCollectionData(c.vm)
    Column(Modifier.widthIn(max=1100.dp).fillMaxSize()){
        SettingsBar(rail?.label ?: tr("Collectie"),c.nav::back,c.nav::close){
            if(rail!=null && rail.entries.size>1)IconButton(onClick={c.nav.push(DiscoveryRoute.SwipeSetup(listOf(key),c.nav.filtered))}){Icon(Icons.Default.Style,tr("Swipen door deze collectie"))}
            if(lists.isNotEmpty())IconButton(enabled=!busy,onClick={problem=null;coroutine.launch{for(l in lists)Collections.refresh(context,l.value,0)?.let{problem=it}}}){Icon(Icons.Default.Refresh,tr("Lijst vernieuwen"))}
            if(collection!=null)IconButton(onClick={c.nav.push(DiscoveryRoute.Edit(collection.id))}){Icon(Icons.Default.Edit,tr("Collectie bewerken"))}
        }
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(rail==null){
            if(c.index==null && !c.failed || key.startsWith("x:") && data==null)LinearProgressIndicator(Modifier.fillMaxWidth())
            else Empty(tr("Niet gevonden"),tr("Deze categorie bestaat niet meer, of heeft geen titels binnen je filters."))
            return@Column
        }
        // The page offers its own filter, so it starts from everything the collection holds.
        val rows=rememberCollectionRows(c)
        var whole by remember(key){mutableStateOf(rail.entries)}
        LaunchedEffect(rail,data,rows){
            val d=data?.firstOrNull{it.definition.id==collection?.id};val r=rows
            whole=if(d==null || r==null)rail.entries else withContext(Dispatchers.Default){collectionEntries(d,r,AvailabilityFilter.ALL)}
        }
        val reasons=if(collection?.sources?.any{it.type==CollectionSourceType.RECOMMENDED}==true)rememberReasons(rows) else emptyMap()
        EntryGrid(whole,c,collection!=null,collection?.sort ?: CollectionSort.SOURCE,collection?.filter ?: AvailabilityFilter.ALL,loading=busy || rail.note!=null,reasons=reasons){
            if(collection!=null)KindSwitch(c.kind,c.nav::select)
            Text((rail.count ?: CollectionCount(whole.size,whole.size,0,false)).label(c.series)+(rail.count?.possible?.takeIf{it>0}?.let{tr(" · {0} mogelijk",it)} ?: ""),style=MaterialTheme.typography.titleMedium)
            (problem ?: data?.firstOrNull{it.definition.id==collection?.id}?.problem)?.let{Text(it+tr(" Je ziet de laatst bekende inhoud."),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)}
            lists.forEach{ListNote(it.value)}
        }
    }
}
@Composable private fun ListNote(key:String){
    val engine=Collections.engine(LocalContext.current)
    val row by remember(engine,key){engine.observeList(key).flowOn(Dispatchers.IO)}.collectAsState(initial=null)
    row?.let{l->SettingsNote(listOf(l.title,if(l.fetchedAt>0)tr("bijgewerkt ")+java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT).format(java.util.Date(l.fetchedAt)) else tr("nog niet volledig opgehaald"),l.attribution).filter{it.isNotBlank()}.joinToString(" · "))}
}
/** The lookup over the complete catalog is built once per page, away from the screen. */
@Composable private fun rememberCollectionRows(c:DiscoveryContext):CollectionRows?{
    val seen=seenItems(c.kind,c.vm.watchProgress,c.vm.historyEnabled)
    var rows by remember(c.kind){mutableStateOf<CollectionRows?>(null)}
    LaunchedEffect(c.index,c.kind,seen){val index=c.index;rows=if(index==null)null else withContext(Dispatchers.Default){CollectionRows(index.rows,index,c.kind.name,seen)}}
    return rows
}
@Composable private fun rememberReasons(rows:CollectionRows?):Map<String,String>{
    val why by Recommendations.why.collectAsState()
    return remember(rows,why){if(rows==null)emptyMap() else why.entries.mapNotNull{(key,text)->rows.byItem[key]?.let{it.presentationKey to text}}.reversed().toMap()}
}
@Composable private fun ForYouPage(c:DiscoveryContext){
    val context=LocalContext.current.applicationContext
    val engine=remember(context){Collections.engine(context)}
    val coroutine=rememberCoroutineScope()
    val definition=remember{MediaCollection("foryou",tr("Voor jou"),listOf(CollectionSource(CollectionSourceType.RECOMMENDED,"",tr("Voor jou"))),hideSeen=true)}
    val data by remember(engine,c.vm.profile){engine.observe(c.vm.profile.id,definition).flowOn(Dispatchers.IO)}.collectAsState(initial=null)
    val rows=rememberCollectionRows(c)
    var entries by remember{mutableStateOf<List<CollectionEntry>?>(null)}
    LaunchedEffect(data,rows){val d=data;val r=rows;entries=if(d==null || r==null)null else withContext(Dispatchers.Default){collectionEntries(d,r)}}
    var history by remember(c.vm.profile){mutableStateOf(Recommendations.usesHistory(context,c.vm.profile))}
    val saved=rememberCollectionData(c.vm)
    val rail=saved?.firstOrNull{d->d.definition.sources.any{it.type==CollectionSourceType.RECOMMENDED}}?.definition
    val reasons=rememberReasons(rows)
    Column(Modifier.widthIn(max=1100.dp).fillMaxSize()){
        SettingsBar(tr("Voor jou"),c.nav::back,c.nav::close)
        if(entries==null)LinearProgressIndicator(Modifier.fillMaxWidth())
        EntryGrid(entries.orEmpty(),c,false,CollectionSort.SOURCE,AvailabilityFilter.ALL,loading=entries==null,reasons=reasons){
            KindSwitch(c.kind,c.nav::select)
            SettingsNote(tr("Op basis van je watchlist, favorieten en bewaarde filmgegevens. Alles wordt op dit apparaat berekend en blijft hier. Swipes tellen niet mee."))
            if(c.vm.historyEnabled)ToggleRow(tr("Ook gebruiken wat ik heb bekeken"),history){history=it;Recommendations.setUsesHistory(context,c.vm.profile,it)}
            if(entries?.isEmpty()==true)Text(tr("Nog te weinig om op af te gaan. Zet titels op je watchlist of in je favorieten, en laat StreamCore er gegevens bij ophalen."),style=MaterialTheme.typography.bodyMedium)
            if(saved!=null && rail==null)OutlinedButton(onClick={coroutine.launch(Dispatchers.IO){engine.save(c.vm.profile.id,definition.copy(id=""))}}){Icon(Icons.Default.Add,null);Text(tr(" Als categorie tonen"))}
            else if(rail!=null)SettingsNote(tr("Staat als “{0}” tussen je categorieën.",rail.name))
        }
    }
}
@Composable private fun ExternalWatchlist(c:DiscoveryContext){
    val context=LocalContext.current.applicationContext
    val engine=remember(context){Collections.engine(context)}
    val definition=remember{MediaCollection("watchlist",tr("Watchlist"),listOf(CollectionSource(CollectionSourceType.WATCHLIST,"",tr("Watchlist"))))}
    val data by remember(engine,c.vm.profile){engine.observe(c.vm.profile.id,definition).flowOn(Dispatchers.IO)}.collectAsState(initial=null)
    val rows=rememberCollectionRows(c)
    var entries by remember{mutableStateOf<List<CollectionEntry>?>(null)}
    LaunchedEffect(data,rows){val d=data;val r=rows;entries=if(d==null || r==null)null else withContext(Dispatchers.Default){collectionEntries(d,r).sortedBy{if(it.title==null)2 else if(it.row!=null)0 else 1}}}
    Column(Modifier.widthIn(max=1100.dp).fillMaxSize()){
        SettingsBar(tr("Watchlist"),c.nav::back,c.nav::close)
        val shown=entries
        if(shown==null){LinearProgressIndicator(Modifier.fillMaxWidth());return@Column}
        EntryGrid(shown,c,true,CollectionSort.SOURCE,AvailabilityFilter.ALL){
            KindSwitch(c.kind,c.nav::select)
            WatchlistNotice(c.vm.profile)
        }
    }
}

/** Part of the watchlist in My Library: what cannot be played yet. */
@Composable internal fun UnavailableWatchlist(vm:MainModel,kind:String,search:String,openMedia:(Media)->Unit){
    val context=LocalContext.current.applicationContext
    val engine=remember(context){Collections.engine(context)}
    val definition=remember{MediaCollection("watchlist",tr("Watchlist"),listOf(CollectionSource(CollectionSourceType.WATCHLIST,"",tr("Watchlist"))))}
    val data by remember(engine,vm.profile){engine.observe(vm.profile.id,definition).flowOn(Dispatchers.IO)}.collectAsState(initial=null)
    val titles=remember(data,kind,search){data?.external?.get(WATCHLIST_KEY).orEmpty().filter{(kind.isBlank() || it.kind==kind) && (search.isBlank() || SearchNormalizer.matches(search,it.title))}}
    var open by rememberSaveable{mutableStateOf<String?>(null)}
    if(titles.isNotEmpty())Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text(tr("Via lijsten bewaard · {0} van {1} beschikbaar",titles.count{it.state==Availability.AVAILABLE},titles.size),style=MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){items(titles,key={it.ref}){t->Box(quietly(Modifier.width(108.dp))){ExternalTitleCard(t,true){open=t.ref}}}}
        HorizontalDivider()
    }
    open?.let{ref->ExternalTitleDialog(ref,vm,openMedia={open=null;openMedia(it)}){open=null}}
}

// --- external lists --------------------------------------------------------------------------------------------
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun ListBrowser(c:DiscoveryContext,openAddon:()->Unit){
    val context=LocalContext.current.applicationContext
    val engine=remember(context){Collections.engine(context)}
    val coroutine=rememberCoroutineScope()
    var retry by remember{mutableIntStateOf(0)}
    var sources by remember{mutableStateOf<List<ListSourceInfo>?>(null)}
    var problem by remember{mutableStateOf<String?>(null)}
    var selected by rememberSaveable{mutableStateOf("")}
    var query by rememberSaveable{mutableStateOf("")}
    var submitted by rememberSaveable{mutableStateOf("")}
    var options by rememberSaveable{mutableStateOf(emptyMap<String,String>())}
    var results by remember{mutableStateOf<List<ExternalListInfo>?>(null)}
    var busy by remember{mutableStateOf(false)}
    LaunchedEffect(retry){
        problem=null
        try{sources=Collections.request(context){it.listSources(Collections.language(context))};if(sources.orEmpty().none{it.id==selected})selected=sources?.firstOrNull()?.id.orEmpty()}
        catch(e:TimeoutCancellationException){problem=listProblem(e)}catch(e:CancellationException){throw e}catch(e:Exception){problem=listProblem(e)}
    }
    val source=sources?.firstOrNull{it.id==selected}
    LaunchedEffect(source,submitted,options,retry){
        val s=source ?: return@LaunchedEffect
        results=null;busy=true;problem=null
        try{results=Collections.request(context){it.browseLists(s.id,if(s.search || s.reference)submitted else "",options,Collections.language(context))}}
        catch(e:TimeoutCancellationException){problem=listProblem(e)}catch(e:CancellationException){throw e}catch(e:Exception){problem=listProblem(e)}finally{busy=false}
    }
    fun open(info:ExternalListInfo){
        val s=source ?: return
        coroutine.launch{
            val key=withContext(Dispatchers.IO){engine.remember(Collections.extension(context)?.component?.packageName ?: return@withContext null,info,s.attribution,Collections.language(context)).value} ?: return@launch
            c.nav.push(DiscoveryRoute.ListPreview(key))
        }
    }
    Column(Modifier.widthIn(max=720.dp).fillMaxSize()){
        SettingsBar(tr("Lijsten ontdekken"),c.nav::back,c.nav::close)
        if(sources==null && problem==null || busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        var top by rememberSaveable{mutableIntStateOf(0)}
        SearchBack(query){query="";submitted="";top++}
        LazyColumn(Modifier.weight(1f),state=rememberListFrom(top),contentPadding=PaddingValues(start=16.dp,end=16.dp,bottom=28.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            if(sources==null){
                item{
                    if(problem!=null)Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Text(problem!!,style=MaterialTheme.typography.bodyLarge)
                        Text(tr("Lijsten komen van een optionele add-on. Je eigen collecties en alles wat al is opgehaald werken ook zonder."),color=MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            Button(onClick={retry++}){Text(tr("Opnieuw proberen"))}
                            if(c.vm.ownsDevice)OutlinedButton(onClick=openAddon){Text(tr("Add-on instellen"))}
                        }
                    }
                }
                return@LazyColumn
            }
            item{
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    sources!!.forEach{s->FilterChip(s.id==selected,{if(selected!=s.id){selected=s.id;options=emptyMap();query="";submitted=""}},label={Text(s.label)})}
                }
                source?.let{s->
                    Text(s.hint,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    if(s.search || s.reference)OutlinedTextField(query,{query=it.take(ListsWire.MAX_QUERY)},Modifier.fillMaxWidth().padding(top=8.dp).testTag("list-query"),singleLine=true,
                        label={Text(if(s.reference)tr("Titel, adres of nummer") else tr("Zoeken"))},leadingIcon={Icon(Icons.Default.Search,null)},trailingIcon={SearchClearAction(query,{query="";submitted=""})},
                        keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(imeAction=androidx.compose.ui.text.input.ImeAction.Search),
                        keyboardActions=androidx.compose.foundation.text.KeyboardActions(onSearch={submitted=query.trim()}))
                    if(s.search || s.reference)Button(onClick={submitted=query.trim()},enabled=query.isNotBlank(),modifier=Modifier.fillMaxWidth().padding(top=6.dp)){Text(tr("Zoeken"))}
                    if(s.params.isNotEmpty())FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        s.params.forEach{p->
                            var menu by remember(p.id){mutableStateOf(false)}
                            val value=p.options.firstOrNull{it.id==options[p.id]}
                            Box{
                                FilterChip(value!=null,{menu=true},label={Text(value?.label ?: p.label)},trailingIcon={Icon(Icons.Default.ArrowDropDown,null)})
                                DropdownMenu(menu,{menu=false}){
                                    DropdownMenuItem(text={Text(tr("Alles"))},onClick={menu=false;options=options-p.id})
                                    p.options.forEach{o->DropdownMenuItem(text={Text(o.label)},onClick={menu=false;options=options+(p.id to o.id)},trailingIcon={if(o==value)Icon(Icons.Default.Check,tr("Gekozen"))})}
                                }
                            }
                        }
                    }
                }
            }
            problem?.let{p->item{Text(p,color=MaterialTheme.colorScheme.error);TextButton(onClick={retry++}){Text(tr("Opnieuw proberen"))}}}
            items(results.orEmpty(),key={it.source+":"+it.id}){info->
                Surface(onClick={open(info)},modifier=Modifier.fillMaxWidth(),shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceContainer){
                    Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                        Icon(when(info.kind){ListKind.LIST->Icons.Default.FormatListBulleted;ListKind.FRANCHISE->Icons.Default.Layers;ListKind.DYNAMIC->Icons.Default.AutoAwesome;ListKind.TITLES->Icons.Default.Search},null,tint=MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f)){
                            Text(info.title,style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                            if(info.description.isNotBlank())Text(info.description,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=2,overflow=TextOverflow.Ellipsis)
                            Text(listOfNotNull(info.kind.label(),info.items?.let{tr("{0} titels",it)},info.creator?.let{tr("door {0}",it)}).joinToString(" · "),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                        }
                        Icon(Icons.Default.ChevronRight,null)
                    }
                }
            }
            if(results?.isEmpty()==true && !busy)item{Text(if(source?.search==true && submitted.isBlank())tr("Typ iets om te zoeken.") else tr("Niets gevonden."),color=MaterialTheme.colorScheme.onSurfaceVariant)}
            source?.attribution?.takeIf{it.isNotBlank()}?.let{item{SettingsNote(it)}}
        }
    }
}
internal fun ListKind.label()=when(this){ListKind.LIST->tr("Vaste lijst");ListKind.FRANCHISE->tr("Reeks");ListKind.DYNAMIC->tr("Wisselt vanzelf");ListKind.TITLES->tr("Zoekresultaten")}

@Composable private fun ListPreviewPage(c:DiscoveryContext,key:String){
    val context=LocalContext.current.applicationContext
    val engine=remember(context){Collections.engine(context)}
    val coroutine=rememberCoroutineScope()
    val list by remember(engine,key){engine.observeList(key).flowOn(Dispatchers.IO)}.collectAsState(initial=null)
    val definition=remember(key,list?.title){MediaCollection("preview",(list?.title ?: tr("Lijst")).take(60),listOf(CollectionSource(CollectionSourceType.EXTERNAL,key,list?.title ?: tr("Lijst"))))}
    val data by remember(engine,definition,c.vm.profile){engine.observe(c.vm.profile.id,definition).flowOn(Dispatchers.IO)}.collectAsState(initial=null)
    val active by Collections.active.collectAsState()
    var problem by remember{mutableStateOf<String?>(null)}
    var menu by remember{mutableStateOf(false)}
    LaunchedEffect(key){
        val row=withContext(Dispatchers.IO){engine.dao.list(key)}
        if(row!=null && System.currentTimeMillis()-row.fetchedAt !in 0L..6*3_600_000L)problem=Collections.refresh(context,key,0)
    }
    val entries=remember(data,c.index){val d=data;val i=c.index;if(d==null || i==null)null else collectionEntries(d,collectionRows(i,c.kind,emptyMap(),false))}
    val others=data?.external?.get(key).orEmpty().count{it.kind!=c.kind.name}
    Column(Modifier.widthIn(max=1100.dp).fillMaxSize()){
        SettingsBar(list?.title ?: tr("Lijst"),c.nav::back,c.nav::close)
        if(key in active || entries==null)LinearProgressIndicator(Modifier.fillMaxWidth())
        EntryGrid(entries.orEmpty(),c,true,CollectionSort.SOURCE,AvailabilityFilter.ALL,loading=entries==null || key in active){
            KindSwitch(c.kind,c.nav::select)
            list?.description?.takeIf{it.isNotBlank()}?.let{Text(it,style=MaterialTheme.typography.bodyMedium)}
            if(entries!=null)Text(collectionCount(entries,true).label(c.series)+(if(others>0)" · $others "+(if(c.series)"films" else "series") else ""),style=MaterialTheme.typography.titleMedium)
            problem?.let{Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)}
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
                Button(onClick={c.nav.push(DiscoveryRoute.Edit(null,key))},modifier=Modifier.weight(1f).testTag("add-list")){Icon(Icons.Default.Add,null);Spacer(Modifier.width(6.dp));Text(tr("Als categorie toevoegen"))}
                if(c.collections.isNotEmpty())Box{
                    OutlinedButton(onClick={menu=true}){Text(tr("Bij…"))}
                    DropdownMenu(menu,{menu=false}){c.collections.mapNotNull{it.collection}.forEach{target->
                        val has=target.sources.any{it.value==key}
                        DropdownMenuItem(text={Text(target.name)},enabled=!has && target.sources.size<MediaCollection.MAX_SOURCES,trailingIcon={if(has)Icon(Icons.Default.Check,tr("Zit er al in"))},onClick={
                            menu=false
                            coroutine.launch{withContext(Dispatchers.IO){engine.save(c.vm.profile.id,target.copy(sources=target.sources+definition.sources))};c.nav.replace(DiscoveryRoute.Rail("x:"+target.id))}
                        })
                    }}
                }
            }
            ListNote(key)
        }
    }
}

// --- editor ----------------------------------------------------------------------------------------------------
@Composable private fun CollectionEditor(c:DiscoveryContext,id:String?,list:String?){
    val context=LocalContext.current.applicationContext
    val engine=remember(context){Collections.engine(context)}
    val coroutine=rememberCoroutineScope()
    var draft by remember(id,list){mutableStateOf<MediaCollection?>(null)}
    var known by remember{mutableStateOf<List<CollectionSource>>(emptyList())}
    var picking by remember{mutableStateOf<CollectionSourceType?>(null)}
    var adding by remember{mutableStateOf(false)}
    var remove by remember{mutableStateOf(false)}
    var problem by remember{mutableStateOf<String?>(null)}
    val profile=c.vm.profile.id
    LaunchedEffect(id,list){
        withContext(Dispatchers.IO){
            val all=engine.collections(profile)
            known=all.flatMap{it.sources}.filter{it.type==CollectionSourceType.EXTERNAL}.distinctBy{it.value}
            val first=list?.let{engine.dao.list(it)}?.let{CollectionSource(CollectionSourceType.EXTERNAL,it.key,it.title)}
            draft=all.firstOrNull{it.id==id} ?: MediaCollection("",first?.label?.take(60).orEmpty(),listOfNotNull(first))
        }
    }
    val value=draft
    Column(Modifier.widthIn(max=720.dp).fillMaxSize()){
        SettingsBar(if(id==null)tr("Nieuwe collectie") else tr("Collectie bewerken"),c.nav::back,c.nav::close)
        if(value==null){LinearProgressIndicator(Modifier.fillMaxWidth());return@Column}
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal=20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            OutlinedTextField(value.name,{draft=value.copy(name=it.take(60))},Modifier.fillMaxWidth().testTag("collection-name"),label={Text(tr("Naam"))},singleLine=true)
            Text(tr("Bronnen"),Modifier.semantics{heading()},style=MaterialTheme.typography.titleMedium)
            SettingsNote(tr("De inhoud wordt samengevoegd in deze volgorde. Een titel die vaker voorkomt zie je één keer."))
            value.sources.forEachIndexed{i,s->
                Row(verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){Text(s.label,maxLines=1,overflow=TextOverflow.Ellipsis);Text(s.type.label,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                    fun move(to:Int){draft=value.copy(sources=value.sources.toMutableList().apply{add(to,removeAt(i))})}
                    IconButton(enabled=i>0,onClick={move(i-1)}){Icon(Icons.Default.KeyboardArrowUp,s.label+tr(" omhoog"))}
                    IconButton(enabled=i<value.sources.lastIndex,onClick={move(i+1)}){Icon(Icons.Default.KeyboardArrowDown,s.label+tr(" omlaag"))}
                    IconButton(onClick={draft=value.copy(sources=value.sources-s)}){Icon(Icons.Default.Close,s.label+tr(" verwijderen"))}
                }
            }
            Box{
                OutlinedButton(onClick={adding=true},enabled=value.sources.size<MediaCollection.MAX_SOURCES){Icon(Icons.Default.Add,null);Text(tr(" Bron toevoegen"))}
                DropdownMenu(adding,{adding=false}){
                    for(type in CollectionSourceType.entries)when(type){
                        CollectionSourceType.WATCHLIST,CollectionSourceType.FAVORITES,CollectionSourceType.RECOMMENDED->if(value.sources.none{it.type==type})DropdownMenuItem(text={Text(type.label)},onClick={adding=false;draft=value.copy(sources=value.sources+CollectionSource(type,"",type.label))})
                        CollectionSourceType.EXTERNAL->if(known.isNotEmpty())DropdownMenuItem(text={Text(tr("Lijst die je al gebruikt"))},onClick={adding=false;picking=type})
                        else->DropdownMenuItem(text={Text(type.label)},onClick={adding=false;picking=type})
                    }
                }
            }
            SettingsNote(tr("Een nieuwe externe lijst voeg je toe via Lijsten ontdekken: open daar de lijst en voeg hem toe aan deze collectie."))
            HorizontalDivider()
            ChoiceRow(tr("Toon"),AvailabilityFilter.entries,value.filter,{it.label}){draft=value.copy(filter=it)}
            ChoiceRow(tr("Sortering"),CollectionSort.entries,value.sort,{it.label}){draft=value.copy(sort=it)}
            ToggleRow(tr("Bekeken films weglaten"),value.hideSeen){draft=value.copy(hideSeen=it)}
            ToggleRow(tr("Tonen tussen je categorieën"),value.visible){draft=value.copy(visible=it)}
            if(value.sources.any{it.type==CollectionSourceType.EXTERNAL})ChoiceRow(tr("Externe lijsten vernieuwen"),MediaCollection.REFRESH_HOURS,value.refreshHours,{when(it){0->tr("Alleen handmatig");24->tr("Elke dag");72->tr("Elke drie dagen");else->tr("Elke week")}}){draft=value.copy(refreshHours=it)}
            problem?.let{Text(it,color=MaterialTheme.colorScheme.error)}
            Button(enabled=value.valid(),modifier=Modifier.fillMaxWidth().testTag("save-collection"),onClick={coroutine.launch{
                try{val saved=withContext(Dispatchers.IO){engine.save(profile,value).also{engine.prune()}};c.nav.replace(DiscoveryRoute.Rail("x:"+saved.id))}
                catch(e:CancellationException){throw e}catch(e:Exception){problem=(e as? IllegalArgumentException)?.message?.takeIf{it.startsWith(tr("Maximaal"))} ?: tr("Opslaan is niet gelukt.")}
            }}){Text(tr("Opslaan"))}
            if(id!=null)TextButton(onClick={remove=true},modifier=Modifier.fillMaxWidth()){Text(tr("Collectie verwijderen"),color=MaterialTheme.colorScheme.error)}
            Spacer(Modifier.height(20.dp))
        }
    }
    if(value!=null)picking?.let{type->
        var choices by remember(type){mutableStateOf<List<CollectionSource>?>(null)}
        LaunchedEffect(type,c.index){
            choices=when(type){
                CollectionSourceType.CHANNEL->c.index?.channels?.map{CollectionSource(type,it.label,railName(it.label))}
                CollectionSourceType.GENRE->c.index?.genres?.map{CollectionSource(type,it.label,railName(it.label))}
                CollectionSourceType.GROUP->withContext(Dispatchers.Default){c.index?.rows?.mapTo(sortedSetOf()){it.category}?.filter{it.isNotBlank() && it.length<=160}?.map{CollectionSource(type,it,it)}}
                else->known
            }
        }
        SourcePicker(type,choices,value.sources,{picking=null}){s->draft=value.copy(sources=if(value.sources.any{it.type==s.type && it.value==s.value})value.sources.filterNot{it.type==s.type && it.value==s.value} else (value.sources+s).take(MediaCollection.MAX_SOURCES))}
    }
    if(remove && id!=null)AlertDialog(onDismissRequest={remove=false},title={Text(tr("Collectie verwijderen?"))},text={Text(tr("Alleen deze indeling verdwijnt. Je films, series, watchlist en andere collecties blijven."))},
        confirmButton={TextButton(onClick={remove=false;coroutine.launch{withContext(Dispatchers.IO){engine.delete(profile,id)};c.nav.back();if((c.nav.route as? DiscoveryRoute.Rail)?.key=="x:$id")c.nav.back()}}){Text(tr("Verwijderen"))}},dismissButton={TextButton(onClick={remove=false}){Text(tr("Annuleren"))}})
}
@Composable private fun SourcePicker(type:CollectionSourceType,choices:List<CollectionSource>?,chosen:List<CollectionSource>,close:()->Unit,toggle:(CollectionSource)->Unit){
    var query by remember{mutableStateOf("")}
    AlertDialog(onDismissRequest=close,title={Text(type.label+tr(" kiezen"))},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),label={Text(tr("Zoeken"))},singleLine=true)
            if(choices==null)LinearProgressIndicator(Modifier.fillMaxWidth())
            else LazyColumn(Modifier.heightIn(max=340.dp)){items(choices.filter{it.label.contains(query,true)},key={it.value}){s->
                Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable{toggle(s)},verticalAlignment=Alignment.CenterVertically){
                    Checkbox(chosen.any{it.type==s.type && it.value==s.value},{toggle(s)});Text(s.label,maxLines=2,overflow=TextOverflow.Ellipsis)
                }
            }}
        }
    },confirmButton={TextButton(onClick=close){Text(tr("Gereed"))}})
}
@Composable internal fun <T> ChoiceRow(title:String,values:List<T>,selected:T,label:(T)->String,choose:(T)->Unit){
    Column{
        Text(title,style=MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){values.forEach{FilterChip(it==selected,{choose(it)},label={Text(label(it))})}}
    }
}
@Composable internal fun ToggleRow(title:String,value:Boolean,change:(Boolean)->Unit){
    Row(Modifier.fillMaxWidth().clickable{change(!value)},verticalAlignment=Alignment.CenterVertically){Text(title,Modifier.weight(1f));Switch(value,change)}
}
