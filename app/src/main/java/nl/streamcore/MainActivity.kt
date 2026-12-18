package nl.streamcore

import android.app.Application
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.withLock
import androidx.room.withTransaction
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.LoadState
import androidx.paging.map
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); enableEdgeToEdge(); setContent { StreamTheme { StreamCore() } } }
}
class MainModel(app:Application):AndroidViewModel(app) {
    private val store=Store(app)
    private val provider=Provider()
    val browsePreferences=BrowsePreferences(app)
    val engine=CatalogEngine(app)
    val dao=engine.dao
    internal val identityRunner by lazy{ProgressiveIdentityRunner(app,engine)}
    internal var identityEpoch by mutableLongStateOf(0L); private set
    internal var identityEnabled by mutableStateOf(app.getSharedPreferences("logical_catalog",0).getBoolean("progressive_matching",true)); private set
    internal fun enableIdentityIndex(value:Boolean){identityRunner.setEnabled(value);identityEnabled=value;identityEpoch++;IdentityBackground.schedule(getApplication())}
    internal fun invalidateIdentityIndex(catalogChanged:Boolean=false){identityRunner.invalidate(catalogChanged);identityEpoch++}
    private val logicalPreferences=app.getSharedPreferences("logical_catalog",0)
    internal val resources=ResourcePreferences(app)
    internal var groupingMode by mutableStateOf(resources.mode());private set
    internal fun setGroupingMode(value:GroupingPresentation){resources.setMode(value);groupingMode=value}
    internal fun resourcesChanged(){identityRunner.invalidate();identityEpoch++;IdentityBackground.schedule(getApplication())}
    internal var groupedCatalog by mutableStateOf(logicalPreferences.getBoolean("grouped_catalog",true)); private set
    internal var outsideBrowse by mutableStateOf(logicalPreferences.getBoolean("outside_browse",false)); private set
    internal fun setGroupedCatalog(value:Boolean){logicalPreferences.edit().putBoolean("grouped_catalog",value).apply();groupedCatalog=value}
    internal fun setOutsideBrowse(value:Boolean){logicalPreferences.edit().putBoolean("outside_browse",value).apply();outsideBrowse=value}
    internal fun playVisible(m:Media,onAccepted:()->Unit){
        viewModelScope.launch{
            try{
                val current=withContext(Dispatchers.IO){
                    dao.playableRow(m.source,m.kind.name,m.id)?.let{engine.crypto.media(it)}
                }
                if(current==null || current.identity().key!=m.identity().key ||
                    current.identity().year!=m.identity().year || !playableDetailSource(current,sources.find{it.id==m.source})){
                    problem="Deze stream is gewijzigd of niet meer beschikbaar.";return@launch
                }
                if(current.kind==MediaKind.SERIES && busy){problem="Wacht tot de actieve bewerking is afgerond.";return@launch}
                onAccepted();play(current)
            }catch(e:CancellationException){throw e}
            catch(_:Exception){problem="Deze stream kon niet worden gecontroleerd."}
        }
    }
    private val work=WorkManager.getInstance(app)
    var sources by mutableStateOf<List<Source>>(emptyList()); private set
    var snapshots by mutableStateOf<Map<String,Snapshot>>(emptyMap()); private set
    var positions by mutableStateOf<Map<String,Long>>(emptyMap()); private set
    var favorites by mutableStateOf<Set<String>>(emptySet()); private set
    var busy by mutableStateOf(true); private set
    var syncStage by mutableStateOf<String?>(null); private set
    var problem by mutableStateOf<String?>(null); private set
    var episodes by mutableStateOf<List<Media>>(emptyList()); private set
    var selectedSeries by mutableStateOf<Media?>(null); private set
    var playing by mutableStateOf<Media?>(null); private set
    var initialized by mutableStateOf(false); private set
    var counts by mutableStateOf<List<CatalogCount>>(emptyList()); private set
    var guideCounts by mutableStateOf<List<GuideCount>>(emptyList()); private set
    var progress by mutableStateOf<List<ImportProgress>>(emptyList()); private set
    var workInfos by mutableStateOf<List<WorkInfo>>(emptyList()); private set
    fun syncing(id:String):Boolean = workInfos.any{CatalogWorker.name(id) in it.tags && !it.state.isFinished}
    fun running(id:String):Boolean = workInfos.any{CatalogWorker.name(id) in it.tags && it.state==WorkInfo.State.RUNNING}
    val importing:Boolean get()=workInfos.any{!it.state.isFinished}

    init {
        viewModelScope.launch {
            try{dao.identityGenerations().distinctUntilChanged().collect{invalidateIdentityIndex(true)}}
            catch(e:CancellationException){throw e}catch(_:Exception){/* Optional index */}
        }
        viewModelScope.launch {
            try{IdentityPublication.session.collect{invalidateIdentityIndex()}}
            catch(e:CancellationException){throw e}catch(_:Exception){/* Optional index */}
        }
        viewModelScope.launch { IdentityPublication.scopedChanges.collect{identityRunner.wake()} }
        viewModelScope.launch { dao.counts().collect{counts=it} }
        viewModelScope.launch { dao.guideCounts().collect{guideCounts=it} }
        viewModelScope.launch { dao.observeProgress().collect{progress=it} }
        viewModelScope.launch {
            dao.observeProgress().map { rows -> rows.map { Triple(it.source,it.kind,it.phase) }.toSet() }
                .distinctUntilChanged().collect { if(initialized) reloadMetadata() }
        }
        viewModelScope.launch {
            var previous=emptySet<java.util.UUID>()
            work.getWorkInfosByTagFlow(CatalogWorker.TAG).collect { infos ->
                workInfos=infos
                val completed=infos.filter{it.state.isFinished}.map{it.id}.toSet()
                if(initialized && completed!=previous) reloadMetadata()
                previous=completed
            }
        }
        viewModelScope.launch {
            try {
                val data=withContext(Dispatchers.IO) {
                    CatalogEngine.gate.withLock {
                        val src=store.sources()
                        for(s in src) engine.migrate(s)
                        val fav=store.favorites()
                        engine.db.withTransaction {
                            for(id in dao.observeFavorites().first().filter{it !in fav}) dao.unfavorite(id)
                            for(id in fav) dao.favorite(FavoriteRow(id))
                        }
                        Triple(src,store.positions(),fav)
                    }
                }
                sources=data.first; positions=data.second; favorites=data.third
                reloadMetadata(); initialized=true
            } catch(e:CancellationException) { throw e }
            catch(e:Exception) { problem=syncError("Lokale migratie",e)+"; oude gegevens zijn behouden." }
            finally { busy=false }
            if(initialized && !importing && sources.any{it.enabled}) refreshAccounts()
        }
    }
    private suspend fun reloadMetadata() {
        val src=sources
        val data=withContext(Dispatchers.IO) { src.associate{it.id to store.metadata(it.id)} }
        snapshots=data
    }
    fun dismissProblem(){problem=null}
    private fun task(block:suspend ()->Unit) {
        if(busy || !initialized) return
        busy=true
        viewModelScope.launch {
            try { block() }
            catch(e:CancellationException) { throw e }
            catch(e:Exception) { problem=syncError("Bewerking mislukt",e) }
            finally { busy=false; syncStage=null }
        }
    }
    private suspend fun saveList(list:List<Source>) {
        withContext(Dispatchers.IO){store.saveSources(list)}
        sources=list
    }
    fun saveSource(s:Source)=task {
        if(syncing(s.id)) { problem="Annuleer eerst de actieve synchronisatie."; return@task }
        val existing=sources.find{it.id==s.id}
        withContext(Dispatchers.IO) {
            CatalogEngine.gate.withLock {
                if(existing!=null && existing.copy(name=s.name,enabled=s.enabled)!=s) engine.clear(s.id)
                store.saveSources(sources.filterNot{it.id==s.id}+s)
            }
        }
        sources=sources.filterNot{it.id==s.id}+s
        reloadMetadata()
        if(s.enabled) CatalogWorker.enqueue(getApplication(),s,false)
    }
    fun delete(s:Source)=task {
        if(syncing(s.id)) { problem="Annuleer eerst de actieve synchronisatie."; return@task }
        withContext(Dispatchers.IO) { CatalogEngine.gate.withLock { store.saveSources(sources.filterNot{it.id==s.id}); engine.clear(s.id) } }
        sources=sources.filterNot{it.id==s.id}; snapshots=snapshots-s.id
    }
    fun toggle(s:Source)=task {
        if(syncing(s.id)) { problem="Annuleer eerst de actieve synchronisatie."; return@task }
        val next=s.copy(enabled=!s.enabled)
        saveList(sources.map{if(it.id==s.id) next else it})
        if(next.enabled && counts.none{it.source==s.id}) CatalogWorker.enqueue(getApplication(),next,false)
    }
    fun sync(s:Source?=null) {
        if(!initialized || busy) return
        for(source in (if(s==null) sources else listOf(s)).filter{it.enabled}) CatalogWorker.enqueue(getApplication(),source,false)
    }
    fun syncEpg(s:Source?=null) {
        if(!initialized || busy) return
        for(source in (if(s==null) sources else listOf(s)).filter{it.enabled}) CatalogWorker.enqueue(getApplication(),source,true)
    }
    fun syncSelected(s:Source,selection:SyncSelection) {
        if(!initialized || busy || !s.enabled || syncing(s.id))return
        CatalogWorker.enqueue(getApplication(),s,selection)
    }
    fun cancel(s:Source){CatalogWorker.cancel(getApplication(),s.id)}
    fun refreshAccounts()=task {
        if(importing) return@task
        val enabled=sources.filter{it.enabled}
        withContext(Dispatchers.IO){CatalogEngine.gate.withLock { for(s in enabled) engine.refreshAccount(s) }}
        reloadMetadata()
    }
    fun openSeries(m:Media) {
        if(busy) return
        selectedSeries=m; episodes=emptyList()
        task {
            val s=sources.first{it.id==m.source}
            val data=withContext(Dispatchers.IO) {
                val local=dao.episodes(s.id,m.id).map{engine.crypto.media(it)}
                if(local.isNotEmpty()) local else provider.episodes(s,m,Snapshot())
            }
            if(selectedSeries?.id==m.id && selectedSeries?.source==m.source) episodes=data
        }
    }
    fun closeSeries(){selectedSeries=null;episodes=emptyList()}
    fun page(ids:List<String>,kind:MediaKind,group:String,search:String,onlyFavorites:Boolean,sort:BrowseSort=BrowseSort.ADDED_NEW,excludedRegions:List<String> = emptyList(),groupRegion:String="",yearFrom:Int?=null,yearTo:Int?=null,addedAfter:Long?=null,addedBefore:Long=Long.MAX_VALUE,metadataKeys:String?=null,groupSession:String?=null,sourceScope:String="",navCountry:String?=null,navCategory:String?=null,cutoff:Long=Long.MAX_VALUE):Flow<PagingData<Media>> =
        if(groupSession!=null && kind in setOf(MediaKind.MOVIE,MediaKind.SERIES)){
            Pager(PagingConfig(pageSize=40,prefetchDistance=10,enablePlaceholders=false,maxSize=160)){
                dao.groupedPage(ids,kind.name,group,search,onlyFavorites,sort.name,excludedRegions,groupRegion,yearFrom,yearTo,addedAfter,addedBefore,metadataKeys=metadataKeys,session=groupSession,sourceScope=sourceScope,cutoff=cutoff)
            }.flow.map{page->page.map{row->withContext(Dispatchers.IO){engine.crypto.media(row.row).copy(presentationKey=row.presentationKey,variantCount=row.variantCount)}}}
        }else Pager(PagingConfig(pageSize=40,prefetchDistance=10,enablePlaceholders=false,maxSize=160)) {
            dao.page(ids,kind.name,group,search,onlyFavorites,sort.name,excludedRegions,groupRegion,yearFrom,yearTo,addedAfter,addedBefore,metadataKeys=metadataKeys,navCountry=navCountry,navCategory=navCategory)
        }.flow.map{page->page.map{row->withContext(Dispatchers.IO){engine.crypto.media(row)}}}
    fun managedPage(source:String,kind:MediaKind,country:String,category:String?,search:String,hiddenOnly:Boolean):Flow<PagingData<ManagedCatalog>> =
        Pager(PagingConfig(pageSize=40,prefetchDistance=10,enablePlaceholders=false,maxSize=160)) {
            dao.managedPage(source,kind.name,country,category,search,hiddenOnly)
        }.flow
    private fun visibilityTask(block:suspend ()->Unit) {
        viewModelScope.launch {
            try { withContext(Dispatchers.IO){ block() } }
            catch(e:CancellationException){throw e}
            catch(e:Exception){problem=syncError("Catalogusbeheer",e)}
        }
    }
    fun setVisibility(source:String,kind:MediaKind,scope:String,target:String,hidden:Boolean?)=visibilityTask {
        if(hidden==null)dao.clearVisibility(source,kind.name,scope,target)
        else dao.setVisibility(VisibilityRule(source,kind.name,scope,target,hidden))
    }
    fun setCountry(source:String,kind:MediaKind,category:String,country:String?)=visibilityTask {
        if(country==null)dao.clearCountryOverride(source,kind.name,category)
        else dao.setCountryOverride(CountryOverride(source,kind.name,category,country))
    }
    fun moveManual(source:String,kind:MediaKind,group:String?,target:String,move:ManualMove,countryLevel:Boolean=false)=visibilityTask {
        ManualOrdering(engine.db).move(source,kind.name,group,target,move,countryLevel)
    }
    fun resetManual(source:String,kind:MediaKind)=visibilityTask { dao.resetManualOrder(source,kind.name) }
    fun resetVisibility(source:String,kind:MediaKind)=visibilityTask {
        engine.db.withTransaction { dao.resetVisibility(source,kind.name);dao.resetCountryOverrides(source,kind.name) }
    }
    fun guidePage(ids:List<String>,search:String,start:Long,end:Long,choice:BrowseChoice=BrowseChoice()):Flow<PagingData<Media>> =
        Pager(PagingConfig(pageSize=25,prefetchDistance=5,enablePlaceholders=false,maxSize=100)) {
            dao.guidePage(ids,search,start,end,choice.excludedRegions.sorted(),choice.group,choice.groupRegion)
        }.flow.map{page->page.map{row->withContext(Dispatchers.IO){engine.crypto.media(row)}}}
    fun play(m:Media) {
        if(m.kind==MediaKind.SERIES){openSeries(m);return}
        val s=sources.find{it.id==m.source && it.enabled} ?: return
        if(runCatching{validateUrl(m.url,s.allowHttp)}.isFailure){problem="Onveilige of ongeldige stream-URL";return}
        val a=snapshots[s.id]?.account
        if(a?.maximum!=null && a.maximum>0 && a.active!=null && a.active>=a.maximum && System.currentTimeMillis()-a.checked<60000){problem="Alle providerconnecties zijn momenteel bezet. Probeer opnieuw na verversen.";return}
        playing=m
    }
    fun stop(){playing=null}
    fun nextEpisode(current:Media):Media? {
        if(current.kind!=MediaKind.EPISODE) return null
        return followingEpisode(current,episodes)
    }
    fun playNext(current:Media) {
        val next=nextEpisode(current) ?: return
        if(playing?.id!=current.id) return
        stop()
        viewModelScope.launch {
            kotlinx.coroutines.delay(500)
            if(playing==null && selectedSeries?.id==current.seriesId) play(next)
        }
    }
    fun position(m:Media,pos:Long){if(m.kind==MediaKind.TV || pos<0)return;positions=positions+(m.id to pos);val copy=positions;viewModelScope.launch(Dispatchers.IO){runCatching{store.savePositions(copy)}}}
    fun favorite(m:Media) {
        favorites=if(m.id in favorites) favorites-m.id else favorites+m.id
        val copy=favorites
        viewModelScope.launch {
            try { withContext(Dispatchers.IO) { store.saveFavorites(copy); if(m.id in copy) dao.favorite(FavoriteRow(m.id)) else dao.unfavorite(m.id) } }
            catch(e:Exception) { problem=syncError("Favoriet",e) }
        }
    }
}
@Composable fun StreamTheme(content: @Composable ()->Unit) {
    val dark=isSystemInDarkTheme()
    val colors=if(dark) darkColorScheme(primary=Color(0xFFA6D8B5),onPrimary=Color(0xFF173B25),secondaryContainer=Color(0xFF304E39),background=Color(0xFF101714),surface=Color(0xFF101714),surfaceVariant=Color(0xFF26362C),surfaceContainer=Color(0xFF1D2621)) else lightColorScheme(primary=Color(0xFF306743),secondaryContainer=Color(0xFFD4EADB),background=Color(0xFFF6FAF6),surface=Color(0xFFF6FAF6))
    MaterialTheme(colorScheme=colors,content=content)
}
private val tabs=listOf("Connecties","Movies","Series","TV","EPG")
private val icons=listOf(Icons.Default.Storage,Icons.Default.Movie,Icons.Default.VideoLibrary,Icons.Default.LiveTv,Icons.Default.CalendarToday)
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun StreamCore(vm: MainModel=viewModel()) {
    var tab by rememberSaveable { mutableIntStateOf(0) }; var editing by remember { mutableStateOf<Source?>(null) }; var add by remember { mutableStateOf(false) }; var settings by remember { mutableStateOf(false) }
    var browseReset by remember{mutableIntStateOf(0)}
    var confirmBrowseReset by remember{mutableStateOf(false)}
    var metadataSettings by remember{mutableStateOf(false)}
    var importDiagnostics by remember{mutableStateOf(false)}
    var resourceSettings by remember{mutableStateOf(false)}
    val playing=vm.playing; val series=vm.selectedSeries
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val identitySources=vm.sources.filter{it.enabled}.map{it.id}.sorted()
    DisposableEffect(lifecycle){
        val observer=LifecycleEventObserver{_,_->IdentityBackground.foreground=lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)}
        lifecycle.addObserver(observer);IdentityBackground.foreground=lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        onDispose{lifecycle.removeObserver(observer);IdentityBackground.foreground=false}
    }
    SideEffect{IdentityBackground.playing=playing!=null;IdentityBackground.busy=vm.busy||vm.importing}
    LaunchedEffect(Unit){IdentityBackground.schedule(vm.getApplication<Application>())}
    LaunchedEffect(identitySources){vm.invalidateIdentityIndex(true)}
    LaunchedEffect(lifecycle,vm.identityEnabled,vm.initialized,vm.busy,vm.importing,playing!=null,identitySources){
        if(vm.identityEnabled && vm.initialized && !vm.busy && !vm.importing && playing==null){
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED){
                try{vm.identityRunner.run(identitySources)}
                catch(e:CancellationException){throw e}catch(_:Exception){/* Optional index must not block playback. */}
            }
        }
    }
    if(playing!=null) {
        key(playing.source,playing.id) {
            Playback(playing,vm.sources.find { it.id==playing.source }?.allowHttp ?: false,vm.positions[playing.id] ?: 0L,{ vm.position(playing,it) },{ vm.stop() },vm.nextEpisode(playing)?.displayTitle(), { vm.playNext(playing) })
        }
        return
    }
    BackHandler(series!=null) { vm.closeSeries() }
    Scaffold(topBar={ TopAppBar(title={ Column { Text(if(series!=null) series.displayTitle() else "StreamCore",maxLines=1,overflow=TextOverflow.Ellipsis); if(series==null) Text(tabs[tab],style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant) } },navigationIcon={ if(series!=null) IconButton(onClick=vm::closeSeries) { Icon(Icons.Default.ArrowBack,"Terug") } },actions={ IconButton(onClick={ if(tab==4) vm.syncEpg() else vm.sync() },enabled=!vm.busy) { Icon(Icons.Default.Refresh,"Synchroniseren") }; IconButton(onClick={settings=true}) { Icon(Icons.Default.Settings,"Instellingen") } }) },floatingActionButton={ if(tab==0 && series==null && !vm.busy && vm.initialized) ExtendedFloatingActionButton(onClick={add=true},icon={Icon(Icons.Default.Add,null)},text={Text("Bron toevoegen")},expanded=true,containerColor=MaterialTheme.colorScheme.primary,contentColor=MaterialTheme.colorScheme.onPrimary) },bottomBar={ NavigationBar { tabs.forEachIndexed { index,title -> NavigationBarItem(selected=tab==index,onClick={tab=index;vm.closeSeries()},icon={Icon(icons[index],null)},label={Text(title,style=MaterialTheme.typography.labelSmall,maxLines=1)}) } } }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if(vm.busy) { LinearProgressIndicator(Modifier.fillMaxWidth()); vm.syncStage?.let { Text(it,Modifier.padding(horizontal=16.dp,vertical=4.dp),style=MaterialTheme.typography.labelMedium) } }
            if(series!=null) {
                SeasonEpisodeList(series.source+":"+series.id,vm.episodes,vm.busy){ MediaRow(it,vm) }
            } else key(browseReset,tab) { when(tab) { 0 -> Connections(vm,{editing=it}); 1 -> Catalog(vm,MediaKind.MOVIE); 2 -> Catalog(vm,MediaKind.SERIES); 3 -> Catalog(vm,MediaKind.TV); 4 -> Guide(vm) } }
        }
    }
    if(add || editing!=null) SourceDialog(editing,{add=false;editing=null},{vm.saveSource(it);add=false;editing=null})
    vm.problem?.let { msg -> AlertDialog(onDismissRequest=vm::dismissProblem,title={Text("StreamCore")},text={Text(msg)},confirmButton={TextButton(onClick=vm::dismissProblem){Text("OK")}}) }
    if(settings) AlertDialog(onDismissRequest={settings=false},title={Row(verticalAlignment=Alignment.CenterVertically){Image(painterResource(R.drawable.streamcore_brand),contentDescription=null,modifier=Modifier.size(48.dp));Spacer(Modifier.width(10.dp));Text("StreamCore · 0.5.12")}},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){Text("Local-first • geen advertenties • geen tracking\n\nAccountstatus wordt bij starten opgehaald. Catalogus en EPG worden afzonderlijk op de achtergrond gesynchroniseerd. Open EPG en tik op vernieuwen voor de programmagids. HTTP is alleen per bron met toestemming mogelijk.\n\nGebruik alleen bronnen waarvoor je toegang hebt.");TextButton(onClick={settings=false;metadataSettings=true}){Text("Metadata-instellingen")};TextButton(onClick={settings=false;importDiagnostics=true}){Text("Importdiagnostiek")};TextButton(onClick={settings=false;resourceSettings=true}){Text("Catalogus & resources")};Row(verticalAlignment=Alignment.CenterVertically){Checkbox(checked=vm.identityEnabled,onCheckedChange=vm::enableIdentityIndex);Text("Lokale streammatching tijdens browsen")};if(tab in 1..4 && series==null)TextButton(onClick={settings=false;confirmBrowseReset=true}){Text("Zoekfilters herstellen")}}},confirmButton={TextButton(onClick={settings=false}){Text("Sluiten")}})
    if(metadataSettings)MetadataSettingsDialog{metadataSettings=false}
    if(importDiagnostics)ImportDiagnosticsDialog{importDiagnostics=false}
    if(resourceSettings)ResourceSettingsDialog(vm){resourceSettings=false}
    if(confirmBrowseReset)AlertDialog(onDismissRequest={confirmBrowseReset=false},title={Text("Zoekfilters herstellen?")},text={Text("Herstel de zoekfilters en sortering van de huidige bron en tab. Providerzichtbaarheid en weergave blijven behouden.")},confirmButton={TextButton(onClick={
        if(tab==4){val source=vm.browsePreferences.guideSource().takeIf{id->vm.sources.any{it.enabled&&it.id==id}}.orEmpty();vm.browsePreferences.writeGuide(source,vm.browsePreferences.readGuide(source).resetFilters())}
        else if(tab in 1..3){val kind=listOf(MediaKind.MOVIE,MediaKind.SERIES,MediaKind.TV)[tab-1];val source=vm.browsePreferences.source(kind).takeIf{id->vm.sources.any{it.enabled&&it.id==id}}.orEmpty();vm.browsePreferences.write(kind,source,vm.browsePreferences.read(kind,source).resetFilters())}
        browseReset++;confirmBrowseReset=false
    }){Text("Herstellen")}},dismissButton={TextButton(onClick={confirmBrowseReset=false}){Text("Annuleren")}})
}
@Composable fun Connections(vm: MainModel,edit:(Source)->Unit) {
    val active=vm.sources.filter { it.enabled }; val unique=active.distinctBy { runCatching { xtream(it)?.accountKey() }.getOrNull() ?: it.id }; val accounts=unique.mapNotNull { vm.snapshots[it.id]?.account }
    val full=accounts.size==unique.size && accounts.isNotEmpty() && accounts.all { it.active!=null && it.maximum!=null && it.maximum>0 }
    LazyColumn(contentPadding=PaddingValues(start=16.dp,end=16.dp,top=12.dp,bottom=100.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) { Metric("Bronnen",vm.sources.size.toString(),Modifier.weight(1f)); Metric("Ingeschakeld",active.size.toString(),Modifier.weight(1f)); Metric("Connecties",if(full) "${accounts.sumOf { it.active ?: 0 }} / ${accounts.sumOf { it.maximum ?: 0 }}" else "—",Modifier.weight(1f)) } }
        item { Row(verticalAlignment=Alignment.CenterVertically) { Text("Mijn bronnen",style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f)); TextButton(onClick=vm::refreshAccounts,enabled=!vm.busy && !vm.importing){Text("Status vernieuwen")} } }
        if(vm.sources.isEmpty()) item { Empty("Geen bronnen ingesteld","Voeg een M3U-, Xtream- of directe stream-URL toe.") }
        items(vm.sources,key={it.id}) { s -> SourceCard(s,vm.snapshots[s.id],vm,edit) }
    }
}
@Composable fun Metric(label:String,value:String,modifier:Modifier=Modifier) { Card(modifier) { Column(Modifier.padding(12.dp)) { Text(value,style=MaterialTheme.typography.headlineSmall); Text(label,style=MaterialTheme.typography.labelSmall,maxLines=1) } } }
@Composable fun SourceCard(s:Source,snap:Snapshot?,vm:MainModel,edit:(Source)->Unit) {
    var menu by remember { mutableStateOf(false) }; var confirm by remember { mutableStateOf(false) }; var manage by rememberSaveable { mutableStateOf(false) }; var selectSync by rememberSaveable { mutableStateOf(false) }; val a=snap?.account
    Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer)) { Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) { Icon(Icons.Default.Storage,null,tint=MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(s.name,style=MaterialTheme.typography.titleMedium); Text(runCatching { java.net.URI(s.url).host }.getOrNull().orEmpty(),style=MaterialTheme.typography.bodySmall) }; Box { IconButton(onClick={menu=true},enabled=!vm.busy) { Icon(Icons.Default.MoreVert,null) }; DropdownMenu(expanded=menu,onDismissRequest={menu=false}) { DropdownMenuItem(text={Text("Bewerken")},enabled=!vm.syncing(s.id),onClick={menu=false;edit(s)}); DropdownMenuItem(text={Text("Catalogus beheren")},onClick={menu=false;manage=true}); DropdownMenuItem(text={Text("Catalogus synchroniseren")},onClick={menu=false;vm.sync(s)}); DropdownMenuItem(text={Text("EPG synchroniseren")},onClick={menu=false;vm.syncEpg(s)}); DropdownMenuItem(text={Text("Selectief synchroniseren…")},enabled=s.enabled&&!vm.syncing(s.id),onClick={menu=false;selectSync=true}); DropdownMenuItem(text={Text(if(s.enabled) "Uitschakelen" else "Inschakelen")},enabled=!vm.syncing(s.id),onClick={menu=false;vm.toggle(s)}); DropdownMenuItem(text={Text("Verwijderen")},enabled=!vm.syncing(s.id),onClick={menu=false;confirm=true}) } } }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text(if(!s.enabled) "Uitgeschakeld" else a?.status ?: if((snap?.synced ?: 0L) > 0) "Geconfigureerd" else "Niet gesynchroniseerd",color=MaterialTheme.colorScheme.primary); Text(if(runCatching{xtream(s)}.getOrNull()!=null) "Xtream" else s.kind.name) }
        HorizontalDivider(); Info("Actief / maximaal",if(a?.active!=null && a.maximum!=null) "${a.active} / ${a.maximum}" else "Onbekend")
        if(a?.active!=null && a.maximum!=null && a.maximum>0) LinearProgressIndicator(progress={ (a.active.toFloat()/a.maximum).coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth())
        Info("Verloopdatum",displayExpiry(a?.expiry)); a?.expiry?.let { val days=(it-System.currentTimeMillis())/86400000L; Text(if(it<System.currentTimeMillis()) "Verlopen" else "$days dagen resterend",style=MaterialTheme.typography.labelMedium,color=if(days<14) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) }
        if(!a?.formats.isNullOrEmpty()) Info("Streamformaten",a!!.formats.joinToString(", ")); Info("Accountstatus opgehaald",a?.checked?.let(::dateTime) ?: "Onbekend")
        for(kind in listOf("TV","MOVIE","SERIES","EPG")) {
            val committed=if(kind=="EPG") vm.guideCounts.firstOrNull{it.source==s.id}?.count ?: 0 else vm.counts.firstOrNull{it.source==s.id && it.kind==kind}?.count ?: 0
            val state=vm.progress.firstOrNull{it.source==s.id && it.kind==kind}
            val label=when(kind){"MOVIE"->"Movies";"SERIES"->"Series";else->kind}
            val importing=vm.running(s.id) && state?.phase=="running"
            Info(label,if(importing) "${state?.count ?: 0} inlezen · $committed beschikbaar" else "$committed")
            if(importing) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(state?.phase in listOf("failed","cancelled","interrupted")) Text(state?.message.orEmpty(),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.error)
        }
        val importError=vm.progress.firstOrNull{it.source==s.id && it.kind=="IMPORT" && it.phase=="failed"}
        if(importError!=null) Text(importError.message,color=MaterialTheme.colorScheme.error)
        if(vm.syncing(s.id)) {
            Row(verticalAlignment=Alignment.CenterVertically){Text(if(vm.running(s.id)) "Synchroniseert op de achtergrond" else "In wachtrij",Modifier.weight(1f),style=MaterialTheme.typography.labelMedium);TextButton(onClick={vm.cancel(s)}){Text("Annuleren")}}
        }
        Info("Laatste poging",snap?.synced?.takeIf{it>0}?.let(::dateTime) ?: "Nog niet")
        snap?.warning?.let { Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall) }
    } }
    if(manage) ProviderCatalogManager(s,vm){manage=false}
    if(selectSync) SelectiveSyncDialog(s,{selectSync=false},{selection->selectSync=false;vm.syncSelected(s,selection)})
    if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Bron verwijderen?")},text={Text(s.name)},confirmButton={TextButton(onClick={confirm=false;vm.delete(s)}){Text("Verwijderen")}},dismissButton={TextButton(onClick={confirm=false}){Text("Annuleren")}})
}
@Composable fun Info(label:String,value:String) { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text(label,style=MaterialTheme.typography.bodySmall,modifier=Modifier.weight(1f)); Text(value,style=MaterialTheme.typography.bodyMedium) } }
@Composable fun Empty(title:String,body:String) { Column(Modifier.fillMaxWidth().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) { Icon(Icons.Default.Inbox,null,Modifier.size(44.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant); Text(title,style=MaterialTheme.typography.titleMedium); Text(body,style=MaterialTheme.typography.bodyMedium) } }
@Composable fun SourceDialog(existing:Source?,close:()->Unit,save:(Source)->Unit) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }; var url by remember { mutableStateOf(existing?.url.orEmpty()) }; var kind by remember { mutableStateOf(existing?.kind ?: SourceKind.AUTO) }; var user by remember { mutableStateOf(existing?.user.orEmpty()) }; var pass by remember { mutableStateOf(existing?.password.orEmpty()) }; var epg by remember { mutableStateOf(existing?.epg.orEmpty()) }; var http by remember { mutableStateOf(existing?.allowHttp ?: false) }; var visible by remember { mutableStateOf(false) }; var error by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest=close,title={Text(if(existing==null) "Bron toevoegen" else "Bron bewerken")},text={ Column(Modifier.heightIn(max=550.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(name,{name=it},label={Text("Naam")},singleLine=true,modifier=Modifier.fillMaxWidth()); Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) { SourceKind.entries.forEach { k -> FilterChip(selected=kind==k,onClick={kind=k},label={Text(k.name)}) } }
        OutlinedTextField(url,{url=it},label={Text("Server of URL")},singleLine=true,modifier=Modifier.fillMaxWidth(),visualTransformation=if(visible) VisualTransformation.None else PasswordVisualTransformation(),trailingIcon={IconButton(onClick={visible=!visible}){Icon(if(visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,"URL tonen")}})
        val parsedLink=remember(url) { parseXtreamLink(url) }
        if(parsedLink!=null) {
            Text("Xtream-gegevens herkend",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
            TextButton(onClick={
                url=parsedLink.base
                user=parsedLink.user
                pass=parsedLink.password
                kind=SourceKind.XTREAM
                if(name.isBlank()) name=runCatching { java.net.URI(parsedLink.base).host }.getOrNull().orEmpty()
            }) { Text("Gebruik als Xtream-login") }
        }
        if(kind==SourceKind.AUTO || kind==SourceKind.XTREAM) { OutlinedTextField(user,{user=it},label={Text("Gebruikersnaam")},singleLine=true,modifier=Modifier.fillMaxWidth()); OutlinedTextField(pass,{pass=it},label={Text("Wachtwoord")},singleLine=true,modifier=Modifier.fillMaxWidth(),visualTransformation=PasswordVisualTransformation()) }
        OutlinedTextField(epg,{epg=it},label={Text("EPG URL (optioneel)")},singleLine=true,modifier=Modifier.fillMaxWidth(),visualTransformation=if(visible) VisualTransformation.None else PasswordVisualTransformation())
        Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(http,{http=it}); Text("Sta onversleutelde HTTP toe") }; if(http) Text("Inloggegevens kunnen onderweg leesbaar zijn.",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall); if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
    } },confirmButton={TextButton(onClick={ val candidate=Source(existing?.id ?: java.util.UUID.randomUUID().toString(),name.trim(),url.trim(),kind,user,pass,epg.trim(),http,existing?.enabled ?: true); val valid=runCatching { require(name.isNotBlank()); validateUrl(candidate.url,http); if(epg.isNotBlank()) validateUrl(epg,http); if(kind==SourceKind.XTREAM) require(xtream(candidate)!=null) }.isSuccess; if(valid) save(candidate) else error="Vul een naam, geldige URL en indien nodig inloggegevens in." }) {Text("Opslaan en testen")}},dismissButton={TextButton(onClick=close){Text("Annuleren")}})
}
@Composable fun Catalog(vm:MainModel,kind:MediaKind) {
    var search by rememberSaveable(kind){mutableStateOf("")}
    var source by remember(kind){mutableStateOf(vm.browsePreferences.source(kind))}
    val sources=vm.sources.filter{it.enabled}
    val effectiveSource=source.takeIf{candidate->sources.any{it.id==candidate}}.orEmpty()
    val ids=sources.filter{effectiveSource.isBlank() || it.id==effectiveSource}.map{it.id}
    var choice by remember(kind,effectiveSource){mutableStateOf(vm.browsePreferences.read(kind,effectiveSource))}
    fun update(next:BrowseChoice) {
        choice=next
        vm.browsePreferences.write(kind,effectiveSource,next)
    }
    fun selectSource(id:String) {
        vm.browsePreferences.setSource(kind,id)
        source=id
    }
    var chooseGroup by rememberSaveable(kind){mutableStateOf(false)}
    val loadedGroups:List<BrowseGroup>? = key(ids,kind,choice.sort){remember(ids,kind,choice.sort){vm.dao.browseGroups(ids,kind.name,choice.sort==BrowseSort.MANUAL)}.collectAsState(initial=null).value}
    val groups=loadedGroups.orEmpty()
    val eligibleMenu=remember(groups,choice){allowedTvGroups(groups,choice)}
    var nav by remember(kind,effectiveSource){mutableStateOf(vm.browsePreferences.readTvNavigation(effectiveSource))}
    var menuOpen by remember(kind,effectiveSource){mutableStateOf(false)}
    fun updateNav(value:TvNavigation){
        nav=value;vm.browsePreferences.writeTvNavigation(effectiveSource,value)
    }
    val tv=kind==MediaKind.TV
    BackHandler(tv && menuOpen){menuOpen=false}
    val currentNav=if(tv && loadedGroups!=null)nav.reconcile(eligibleMenu) else nav
    LaunchedEffect(tv,loadedGroups,eligibleMenu,currentNav){
        if(tv && loadedGroups!=null && currentNav!=nav)updateNav(currentNav)
    }
    val navCountry=currentNav.country.takeIf{tv}
    val navCategory=currentNav.category.takeIf{tv}
    val listState=rememberLazyListState()
    val gridState=rememberLazyGridState()
    val closeOnScroll=remember(kind,effectiveSource){
        object:NestedScrollConnection{
            override fun onPreScroll(available:Offset,source:NestedScrollSource):Offset{
                if(source==NestedScrollSource.UserInput && available.y!=0f)menuOpen=false
                return Offset.Zero
            }
        }
    }
    val excluded=remember(choice.excludedRegions){choice.excludedRegions.sorted()}
    val effectiveYearFrom=choice.yearFrom.takeIf{kind!=MediaKind.TV}
    val effectiveYearTo=choice.yearTo.takeIf{kind!=MediaKind.TV}
    var now by remember(choice.addedPeriod){mutableLongStateOf(System.currentTimeMillis())}
    LaunchedEffect(choice.addedPeriod){
        if(choice.addedPeriod!=AddedPeriod.ALL){
            while(true){
                now=System.currentTimeMillis()
                kotlinx.coroutines.delay(60_000)
            }
        }
    }
    val after=choice.addedPeriod.cutoff(now)
    val before=if(after==null)Long.MAX_VALUE else now
    val filters=if(kind==MediaKind.MOVIE || kind==MediaKind.SERIES)choice.metadata else MetadataFilterChoice()
    var filterRetry by remember{mutableIntStateOf(0)}
    val filterState=rememberMetadataFilterState(vm,ids,kind,filters,filterRetry)
    val keys=filterState.keys
    val session by IdentityPublication.session.collectAsState()
    val grouped=vm.groupedCatalog && kind in setOf(MediaKind.MOVIE,MediaKind.SERIES)
    val seamlessMode=kind in setOf(MediaKind.MOVIE,MediaKind.SERIES) && vm.groupingMode==GroupingPresentation.SEAMLESS
    val seamless=grouped && seamlessMode
    val liveUi=grouped && vm.groupingMode==GroupingPresentation.LIVE_UI
    val deferred=grouped && vm.groupingMode==GroupingPresentation.DEFERRED
    var applyRevision by remember(kind){mutableIntStateOf(0)}
    val cutoff=if(deferred)remember(ids,kind,choice.group,choice.groupRegion,choice.excludedRegions,choice.favorites,choice.sort,choice.yearFrom,choice.yearTo,choice.addedPeriod,filters,search,keys,applyRevision){android.os.SystemClock.elapsedRealtimeNanos()} else Long.MAX_VALUE
    val groupSession=session.takeIf{grouped&&!liveUi&&!seamless}
    val sourceScope=remember(sources){identitySourceScope(sources.map{it.id})}
    // Display density/layout must not recreate the physical pager or reset membership/count state.
    val queryChoice=choice.copy(layout=CatalogLayout.LIST,density=CardDensity.NORMAL)
    val browseScope=remember(ids,kind,queryChoice,search,after,before,keys){CatalogBrowseScope(ids,kind,queryChoice,search,after,before,keys)}
    var opened by remember(kind){mutableStateOf<Pair<Media,Boolean>?>(null)}
    var returnAnchor by remember(browseScope){mutableStateOf<CatalogReturnAnchor?>(null)}
    var restorePending by remember(browseScope){mutableStateOf(false)}
    val count by remember(browseScope,groupSession,sourceScope,navCountry,navCategory,cutoff){
        if(groupSession!=null)vm.dao.groupedCount(ids,kind.name,choice.group,search,choice.favorites,excluded,choice.groupRegion,effectiveYearFrom,effectiveYearTo,after,before,metadataKeys=keys,session=groupSession,sourceScope=sourceScope,cutoff=cutoff)
        else vm.dao.resultCount(ids,kind.name,choice.group,search,choice.favorites,excluded,choice.groupRegion,effectiveYearFrom,effectiveYearTo,after,before,metadataKeys=keys,navCountry=navCountry,navCategory=navCategory)
    }.collectAsState(initial=0)
    val rawCount=if(groupSession!=null){val raw by remember(browseScope){vm.dao.resultCount(ids,kind.name,choice.group,search,choice.favorites,excluded,choice.groupRegion,effectiveYearFrom,effectiveYearTo,after,before,metadataKeys=keys)}.collectAsState(initial=0);raw}else count
    val media=remember(browseScope,groupSession,sourceScope,navCountry,navCategory,cutoff){vm.page(ids,kind,choice.group,search,choice.favorites,choice.sort,excluded,choice.groupRegion,effectiveYearFrom,effectiveYearTo,after,before,metadataKeys=keys,groupSession=groupSession,sourceScope=sourceScope,navCountry=navCountry,navCategory=navCategory,cutoff=cutoff)}.collectAsLazyPagingItems()
    val projection=if(seamless)rememberSeamlessProjection(media,vm.dao,browseScope,session,sourceScope,listState,gridState,choice.layout) else rememberLiveProjection(media,vm.engine.db.identityIndex(),kind,ids,session,sourceScope,liveUi)
    val seamlessCount=rememberSeamlessCount(vm.dao,browseScope,session,sourceScope,seamless && !filterState.loading && !filterState.failed,{listState.isScrollInProgress || gridState.isScrollInProgress})
    fun openDetails(item:Media,compact:Boolean){
        if(seamlessMode){
            val grid=choice.layout==CatalogLayout.GRID
            val index=if(grid)gridState.firstVisibleItemIndex else listState.firstVisibleItemIndex
            val offset=if(grid)gridState.firstVisibleItemScrollOffset else listState.firstVisibleItemScrollOffset
            val key=if(grid)gridState.layoutInfo.visibleItemsInfo.firstOrNull{it.index==index}?.key as? String
                else listState.layoutInfo.visibleItemsInfo.firstOrNull{it.index==index}?.key as? String
            returnAnchor=CatalogReturnAnchor(key,index,offset,choice.layout,projection.orEmpty())
        }
        restorePending=false;opened=item to compact
    }
    VisibleCardEnrichment(active=opened==null && !vm.busy && !vm.importing && !filterState.loading && !filterState.failed &&
        kind in setOf(MediaKind.MOVIE,MediaKind.SERIES) && choice.layout==CatalogLayout.GRID && choice.density==CardDensity.LARGE,
        media=media,projection=projection,grid=gridState,sources=ids)
    if(seamless && opened==null && !restorePending)SeamlessAnchors(projection.orEmpty(),listState,gridState,choice.layout)
    LaunchedEffect(restorePending,opened,media.itemCount,projection,choice.layout){
        val anchor=returnAnchor
        if(!restorePending || opened!=null || anchor==null)return@LaunchedEffect
        val size=projection?.size ?: media.itemCount
        if(size==0)return@LaunchedEffect
        if(anchor.layout==choice.layout){
            val target=resolveReturnAnchor(anchor,projection,media.itemSnapshotList.items,size)
            if(choice.layout==CatalogLayout.GRID)gridState.scrollToItem(target,anchor.offset)
            else listState.scrollToItem(target,anchor.offset)
        }
        restorePending=false;returnAnchor=null
    }
    val pendingGroups=if(deferred){val n by remember(kind,session,sourceScope,cutoff){vm.engine.db.identityIndex().newerPublications(kind.name,session,sourceScope,cutoff)}.collectAsState(initial=0);n}else 0
    Column(Modifier.fillMaxSize().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        CatalogSearchPanel(search,{search=it},"Zoeken",sources,effectiveSource,::selectSource,
            favorites=choice.favorites,onFavorites={update(choice.copy(favorites=it))},
            additionalSummary=catalogFilterSummary(choice)){
            CatalogGroupSortControls(choice,onGroup={chooseGroup=true},onSort={update(choice.copy(sort=it))})
            AdvancedCatalogFilters(kind,choice,::update)
            if(kind==MediaKind.MOVIE || kind==MediaKind.SERIES) MetadataFilterControls(choice.metadata){update(choice.copy(metadata=it))}
        }
        val countLabel=if(seamlessMode){
            if(filterState.loading || filterState.failed)"Aantal onbekend"
            else if(seamless && seamlessCount!=null)"$seamlessCount "+if(kind==MediaKind.MOVIE)"films" else "series"
            else "$rawCount streams"
        }else null
        CatalogDisplayControls(choice,if(filterState.loading || filterState.failed)0 else count,menuOpen=menuOpen,onMenu=if(tv)({menuOpen=!menuOpen}) else null,countLabel=countLabel,update=::update)
        if(seamless && seamlessCount!=null && !filterState.loading && !filterState.failed)Text("Voorlopig aantal · $rawCount streams",style=MaterialTheme.typography.labelSmall)
        if(tv && navCountry!=null)Text(countryLabel(navCountry)+(navCategory?.let{" · "+tvGroupLabel(it)} ?: ""),style=MaterialTheme.typography.labelSmall)
        if(!seamlessMode && kind in setOf(MediaKind.MOVIE,MediaKind.SERIES))Row(verticalAlignment=Alignment.CenterVertically){
            FilterChip(selected=grouped,onClick={vm.setGroupedCatalog(!grouped)},label={Text(if(grouped)"Gebundeld" else "Losse streams")})
            Spacer(Modifier.width(8.dp));if(grouped)Text(if(liveUi)"${projection?.size ?: 0} geladen kaarten · $rawCount streams" else "$rawCount fysieke streams",style=MaterialTheme.typography.labelSmall)
        }
        if(deferred)TextButton(onClick={applyRevision++}){Text(if(pendingGroups>0)"Nieuwe matches toepassen ($pendingGroups)" else "Groepering vernieuwen")}
        Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(if(tv&&menuOpen)8.dp else 0.dp)){
            if(tv && menuOpen && loadedGroups==null)Box(Modifier.weight(0.43f).fillMaxHeight()){LinearProgressIndicator(Modifier.fillMaxWidth())}
            if(tv && menuOpen && loadedGroups!=null)TvNavigationMenu(eligibleMenu,currentNav,::updateNav,{key,index,offset->
                updateNav(nav.copy(anchorKey=key,anchorIndex=index,anchorOffset=offset))
            },Modifier.weight(0.43f).fillMaxHeight())
            Box(Modifier.weight(if(tv&&menuOpen)0.57f else 1f).fillMaxHeight().then(if(tv)Modifier.nestedScroll(closeOnScroll) else Modifier)){
        when {
            filterState.loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
            filterState.failed -> TextButton(onClick={filterRetry++}){Text("Metadatafilters laden mislukt · opnieuw proberen")}
            else -> CatalogRefreshFrame(media.itemCount,media.loadState.refresh,seamlessMode,{media.retry()},empty={Empty("Geen resultaten",if(filters.active())"Alleen bekende, goedgekeurde metadata in de gekozen taal telt mee. Wijzig of wis de metadatafilters." else "Synchroniseer je bronnen of wijzig de filters.")}){
                if(choice.layout==CatalogLayout.GRID)CatalogGrid(media,if(tv&&menuOpen)CardDensity.LARGE else choice.density,vm,browseScope,::openDetails,gridState,projection)
                else {
                LaunchedEffect(media,listState,vm.identityEnabled,projection){
                    if(vm.identityEnabled)snapshotFlow{
                        vm.identityEpoch to listState.layoutInfo.visibleItemsInfo.mapNotNull{i->
                            peekPresented(media,projection,i.index)
                        }
                    }.collect{(_,visible)->vm.identityRunner.offer(visible)}
                }
                LazyColumn(state=listState,verticalArrangement=Arrangement.spacedBy(6.dp),contentPadding=PaddingValues(bottom=16.dp)){
                    items(projection?.size ?: media.itemCount,key=if(projection==null)media.itemKey{it.catalogKey()} else {i:Int->projection[i].media.catalogKey()}){i->presentedItem(media,projection,i)?.let{MediaRow(it,vm,showArtwork=true,scope=browseScope,openDetails=::openDetails,compact=tv&&menuOpen)}}
                    if(media.loadState.append is LoadState.Loading) item{LinearProgressIndicator(Modifier.fillMaxWidth())}
                    if(media.loadState.append is LoadState.Error) item{TextButton(onClick={media.retry()}){Text("Opnieuw proberen")}}
                }
                }
            }
        }
    }
    }
    }
    if(chooseGroup) RegionGroupPicker(groups,choice,::update,{chooseGroup=false})
    opened?.let{(item,compact)->MediaDetailsDialog(item,vm,browseScope,compact){opened=null;restorePending=returnAnchor!=null}}
}
@OptIn(ExperimentalFoundationApi::class)
@Composable fun MediaRow(m:Media,vm:MainModel,showArtwork:Boolean=false,scope:CatalogBrowseScope?=null,openDetails:((Media,Boolean)->Unit)?=null,compact:Boolean=false) { val favorite=m.id in vm.favorites; val provider=vm.sources.find{it.id==m.source}?.name.orEmpty(); val current by remember(m.source,m.epgId,m.kind){if(m.kind==MediaKind.TV && m.epgId.isNotBlank()) vm.dao.current(m.source,m.epgId,System.currentTimeMillis()) else flowOf(null)}.collectAsState(initial=null)
    var metadata by remember(m.id,m.source){mutableStateOf(false)}
    var chooserOnly by remember(m.id,m.source){mutableStateOf(false)}
    val visual=if(showArtwork)rememberMetadataVisual(m) else null
    val cardText=metadataCardText(m,visual?.record)
    fun details(compact:Boolean){if(openDetails!=null)openDetails(m,compact) else {chooserOnly=compact;metadata=true}}
    val action=if(m.kind==MediaKind.MOVIE || m.kind==MediaKind.SERIES) Modifier.combinedClickable(onClick={if(m.variantCount>1)details(true)else vm.playVisible(m){}},onLongClick={details(false)},onLongClickLabel="Details") else Modifier.clickable{vm.play(m)}
    if(metadata) MediaDetailsDialog(m,vm,scope,chooserOnly){metadata=false}
    if(compact && m.kind==MediaKind.TV){
        Card(Modifier.fillMaxWidth().then(action)){
            Row(Modifier.padding(6.dp),verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    Text(cardText.title,maxLines=3,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodyMedium)
                    Text(m.group,style=MaterialTheme.typography.labelSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
                IconButton(onClick={vm.favorite(m)}){Icon(if(favorite)Icons.Default.Star else Icons.Default.StarBorder,"Favoriet")}
            }
        }
        return
    }
    Card(Modifier.fillMaxWidth().then(action)) { Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically) { if(showArtwork) MetadataCardArtwork(m,vm.sources.find{it.id==m.source},visual,Modifier.width(48.dp).height(if(m.kind==MediaKind.TV)36.dp else 72.dp)) else Icon(when(m.kind){MediaKind.TV->Icons.Default.LiveTv;MediaKind.SERIES->Icons.Default.VideoLibrary;else->Icons.Default.Movie},null,Modifier.size(32.dp),tint=MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(cardText.title,maxLines=2,overflow=TextOverflow.Ellipsis); if(m.kind==MediaKind.MOVIE || m.kind==MediaKind.SERIES)MetadataCardDetails(cardText); if(m.variantCount>1)Text("${m.variantCount} versies",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary) else Text(listOf(provider,m.group,if(m.kind==MediaKind.EPISODE) "S${m.season} E${m.episode}" else "").filter{it.isNotBlank()}.joinToString(" · "),style=MaterialTheme.typography.bodySmall,maxLines=1,overflow=TextOverflow.Ellipsis); current?.let { Text(stripMediaTitleTags(it.title),style=MaterialTheme.typography.labelMedium) }; vm.positions[m.id]?.takeIf{it>0}?.let { Text("Verder kijken · ${it/60000} min",style=MaterialTheme.typography.labelSmall) } }; IconButton(onClick={vm.favorite(m)}){Icon(if(favorite) Icons.Default.Star else Icons.Default.StarBorder,"Favoriet")}; Icon(if(m.kind==MediaKind.SERIES) Icons.Default.ChevronRight else Icons.Default.PlayArrow,null) } }
}
private fun dateTime(t:Long)=Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd-MM HH:mm"))
private fun time(t:Long)=Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
@Composable fun Guide(vm:MainModel) {
    var day by rememberSaveable{mutableIntStateOf(0)}
    var search by rememberSaveable{mutableStateOf("")}
    var filter by rememberSaveable{mutableStateOf(vm.browsePreferences.guideSource())}
    val sources=vm.sources.filter{it.enabled}
    val effectiveSource=filter.takeIf{candidate->sources.any{it.id==candidate}}.orEmpty()
    val ids=sources.filter{effectiveSource.isBlank() || it.id==effectiveSource}.map{it.id}
    var choice by remember(effectiveSource){mutableStateOf(vm.browsePreferences.readGuide(effectiveSource))}
    var chooseGroup by rememberSaveable{mutableStateOf(false)}
    fun update(next:BrowseChoice){choice=next;vm.browsePreferences.writeGuide(effectiveSource,next)}
    val zone=ZoneId.systemDefault()
    val date=java.time.LocalDate.now(zone).plusDays(day.toLong())
    val start=date.atStartOfDay(zone).toInstant().toEpochMilli()
    val end=date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val groups by remember(ids,start,end){vm.dao.guideGroups(ids,start,end)}.collectAsState(initial=emptyList())
    val rows=remember(ids,search,start,end,choice){vm.guidePage(ids,search,start,end,choice)}.collectAsLazyPagingItems()
    Column(Modifier.fillMaxSize().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        CatalogSearchPanel(search,{search=it},"Zender of programma zoeken",sources,effectiveSource,
            {filter=it;vm.browsePreferences.setGuideSource(it)},additionalSummary=catalogFilterSummary(choice)){
            CatalogGroupControl(choice){chooseGroup=true}
        }
        Row(verticalAlignment=Alignment.CenterVertically){
            IconButton(onClick={day--},enabled=day>0){Icon(Icons.Default.ChevronLeft,"Vorige dag")}
            Text(if(day==0)"Vandaag" else date.toString(),modifier=Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
            IconButton(onClick={day++},enabled=day<6){Icon(Icons.Default.ChevronRight,"Volgende dag")}
        }
        when{
            rows.loadState.refresh is LoadState.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
            rows.loadState.refresh is LoadState.Error -> TextButton(onClick={rows.retry()}){Text("Opnieuw proberen")}
            rows.itemCount==0 -> if(vm.guideCounts.any{it.source in ids && it.count>0})
                Empty("Geen overeenkomende programma's of zenders","Pas de zoekopdracht, landenfilter of dag aan.")
            else Empty("Geen EPG beschikbaar","Synchroniseer TV en daarna EPG via vernieuwen.")
            else -> LazyColumn(contentPadding=PaddingValues(bottom=16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                items(rows.itemCount,key=rows.itemKey{it.source+":"+it.id}){i->
                    rows[i]?.let{GuideRow(vm,it,start,end,search)}
                }
            }
        }
    }
    if(chooseGroup)RegionGroupPicker(groups,choice,::update,{chooseGroup=false})
}
@Composable fun GuideRow(vm:MainModel,m:Media,start:Long,end:Long,search:String=""){
    val programmes by remember(m.source,m.epgId,start,end){vm.dao.programmes(m.source,m.epgId,start,end)}.collectAsState(initial=emptyList())
    val normalized=remember(search){SearchNormalizer.normalize(search)}
    val displayed=remember(programmes,normalized,m.title){
        if(normalized.isEmpty()||SearchNormalizer.normalize(m.title).contains(normalized))programmes
        else programmes.filter{it.normalizedTitle.contains(normalized)}
    }
    Card{
        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            Text(m.displayTitle(),style=MaterialTheme.typography.titleMedium,modifier=Modifier.clickable{vm.play(m)})
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                displayed.forEach{p->
                    val now=System.currentTimeMillis() in p.start until p.end
                    Surface(color=if(now) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,shape=MaterialTheme.shapes.small,modifier=Modifier.width(((p.end-p.start)/60000f*1.7f).coerceIn(100f,320f).dp)){
                        Column(Modifier.padding(8.dp)){
                            Text("${time(p.start)} – ${time(p.end)}",style=MaterialTheme.typography.labelSmall)
                            Text(stripMediaTitleTags(p.title),maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
