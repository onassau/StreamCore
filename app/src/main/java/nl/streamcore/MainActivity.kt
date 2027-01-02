package nl.streamcore

import android.app.Application
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.asAndroidBitmap
import nl.streamcore.ipc.OfflineItem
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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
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
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import androidx.room.withTransaction
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.LoadState
import androidx.paging.map
import androidx.paging.cachedIn
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private object WatchWriter {
    val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    val lock=Mutex()
}
class MainActivity : ComponentActivity() {
    private val knowledgePresence by lazy{KnowledgePresence(this)}
    private var collections:kotlinx.coroutines.Job?=null
    override fun onStart(){super.onStart();knowledgePresence.start(lifecycleScope);collections=lifecycleScope.launch{Collections.run(applicationContext)}}
    override fun onNewIntent(intent:android.content.Intent){super.onNewIntent(intent);WatchlistNews.opened(intent);WatchOnNews.opened(intent)}
    override fun onStop(){collections?.cancel();knowledgePresence.stop();super.onStop()}
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars=androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars,bars)
        if(savedInstanceState==null){WatchlistNews.opened(intent);WatchOnNews.opened(intent)}
        KidsMode.load(this)
        val directoryReadable=runCatching{LocalProfiles(application).read()}.isSuccess
        setContent {
            StreamTheme {
                fun reopen()=startActivity(android.content.Intent(this,MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK))
                val stage=FirstRun.stage
                if(directoryReadable && (stage==FirstRunStage.WELCOME || stage==FirstRunStage.SETUP))Onboarding(stage){FirstRun.move(this,FirstRunStage.DONE);reopen()}
                else if(directoryReadable)StreamCore(onProfileChanged={reopen()})
                else Box(Modifier.fillMaxSize().safeDrawingPadding(),contentAlignment=Alignment.Center){
                    Text(tr("Lokale profielen konden niet worden gelezen. Gegevens zijn behouden."),Modifier.padding(24.dp))
                }
            }
        }
    }
}
class MainModel(app:Application):AndroidViewModel(app) {
    private val store=Store(app)
    private val provider=Provider()
    private val profileRegistry=LocalProfiles(app)
    private var directory by mutableStateOf(profileRegistry.read())
    val profile=directory.active
    internal val profileName:String get()=directory.profiles.first{it.context==profile}.name
    internal val profileDirectory:ProfileDirectory get()=directory
    internal val ownsDevice:Boolean get()=profile==ProfileContext.LOCAL
    internal val canManageSources:Boolean get()=directory.profiles.first{it.context==profile}.manageSources
    internal val canSwitchProfile:Boolean get()=initialized && !busy && !importing && playing==null && pendingFailover==null && selectedSeries==null && tv==null
    private val libraryWrites=mutableListOf<kotlinx.coroutines.Job>()
    private var switchingProfile=false
    internal fun saveProfile(target:ProfileContext?,name:String,manageSources:Boolean){
        if(!ownsDevice || !canSwitchProfile)return
        task{directory=withContext(Dispatchers.IO){profileRegistry.save(profile,target,name,manageSources)}}
    }
    internal fun switchProfile(target:ProfileContext,complete:()->Unit){
        if(target==profile || !canSwitchProfile)return
        playbackRequest++
        entryActions.cancel()
        switchingProfile=true
        task{
            try{
                libraryWrites.toList().forEach{it.join()}
                WatchWriter.lock.withLock{withContext(Dispatchers.IO){profileRegistry.select(profile,target)}}
                complete()
            }finally{switchingProfile=false}
        }
    }
    val browsePreferences=BrowsePreferences(app,profile)
    val engine=CatalogEngine(app)
    val dao=engine.dao
    private val library=PersonalLibraryRepository(engine.db,profile)
    internal val search by lazy{SearchEngine(engine.db,engine.cards){VisibleMetadataCache.get(app)}}
    internal val identityRunner by lazy{ProgressiveIdentityRunner(app,engine)}
    internal var identityEpoch by mutableLongStateOf(0L); private set
    internal var identityEnabled by mutableStateOf(app.getSharedPreferences("logical_catalog",0).getBoolean("progressive_matching",true)); private set
    internal fun enableIdentityIndex(value:Boolean){if(!ownsDevice)return;identityRunner.setEnabled(value);identityEnabled=value;identityEpoch++;if(resources.posterSetting()!=0)viewModelScope.launch{IdentityPublication.mutate{}};IdentityBackground.schedule(getApplication())}
    internal fun invalidateIdentityIndex(catalogChanged:Boolean=false){identityRunner.invalidate(catalogChanged);identityEpoch++}
    private val logicalPreferences=profilePrefs(app,"logical_catalog",profile)
    internal val resources=ResourcePreferences(app)
    internal val timelinePrefs=TimelinePreferences(app)
    internal var bundleEnabled by mutableStateOf(logicalPreferences.getBoolean("bundle_enabled",true)); private set
    internal fun setBundleEnabled(value:Boolean){logicalPreferences.edit().putBoolean("bundle_enabled",value).apply();bundleEnabled=value}
    internal val smartEnabled:Boolean get()=smartPlaybackEnabled(getApplication<Application>(),profile)
    internal fun resourcesChanged(){identityRunner.invalidate();identityEpoch++;IdentityBackground.schedule(getApplication())}
    internal var outsideBrowse by mutableStateOf(logicalPreferences.getBoolean("outside_browse",false)); private set
    internal fun setOutsideBrowse(value:Boolean){logicalPreferences.edit().putBoolean("outside_browse",value).apply();outsideBrowse=value}
    internal val entryActions=CatalogActions()
    /** Searches for films that are missing from the catalog, the last one on top. */
    internal var titleSearches by mutableStateOf<List<TitleSearch>>(emptyList()); private set
    internal fun searchTitle(title:String,ref:String?=null,kind:MediaKind=MediaKind.MOVIE,details:Boolean=false){entryActions.cancel();titleSearches=titleSearches.take(MAX_TITLE_SEARCHES-1)+TitleSearch(title,ref,kind,details && ref!=null)}
    internal fun detailClosed(){viewModelScope.launch{try{identityRunner.closed()}catch(e:CancellationException){throw e}catch(_:Exception){/* Only the order of waiting work. */}}}
    internal fun closeTitleSearch(){titleSearches=titleSearches.dropLast(1)}
    internal val shelves=mutableStateMapOf<MediaKind,CatalogShelf>()
    private var playbackRequest=0L
    internal suspend fun playChecked(m:Media,scope:CatalogBrowseScope?=null,smart:Boolean=false,
        stillHere:()->Boolean={true},onAccepted:()->Unit={},failoverScope:CatalogBrowseScope?=scope,restart:Boolean=false){
        if(switchingProfile)return
        if(m.kind==MediaKind.MOVIE)storedItem(m)?.let{onAccepted();playStored(it,restart,m);return}
        val request=++playbackRequest
        try{
            val current=withContext(Dispatchers.IO){resolveMovie(m,scope,smart)}
            if(request!=playbackRequest || !stillHere())return
            if(current==null){
                problem=tr("Deze stream is gewijzigd of niet meer beschikbaar.");return
            }
            // Seasons and episodes are a list, not a stream: a provider whose connections are all taken still gives them.
            if(current.kind==MediaKind.SERIES){onAccepted();openSeries(current);return}
            // With a second account at this provider, being full or expired is no reason to stop yet: see startPlayback.
            corePlaybackBlock(current,sources.find{it.id==current.source},accountStatus(current.source).takeIf{otherAccounts(current).isEmpty()},System.currentTimeMillis())?.let{problem=it;return}
            onAccepted()
            startPlayback(current,restart,failoverScope)
        }catch(e:CancellationException){throw e}
        catch(_:Exception){problem=tr("Deze stream kon niet worden gecontroleerd.")}
    }
    private val work=WorkManager.getInstance(app)
    var sources by mutableStateOf<List<Source>>(emptyList()); private set
    var snapshots by mutableStateOf<Map<String,Snapshot>>(emptyMap()); private set
    private var legacyPositions by mutableStateOf<Map<String,Long>>(emptyMap())
    internal var watchProgress by mutableStateOf<Map<String,WatchProgress>>(emptyMap()); private set
    private val watchPreferences=profilePrefs(app,"personal_library",profile)
    internal var continuityEnabled by mutableStateOf(watchPreferences.getBoolean("continuity",true)); private set
    internal fun setContinuityEnabled(value:Boolean){
        watchPreferences.edit().putBoolean("continuity",value).apply();continuityEnabled=value
    }
    internal var failoverEnabled by mutableStateOf(watchPreferences.getBoolean("failover",false)); private set
    internal fun setFailoverEnabled(value:Boolean){
        watchPreferences.edit().putBoolean("failover",value).apply();failoverEnabled=value
    }
    internal var historyEnabled by mutableStateOf(watchPreferences.getBoolean("history",true)); private set
    internal fun setHistoryEnabled(value:Boolean){
        watchPreferences.edit().putBoolean("history",value).apply();historyEnabled=value
    }
    internal var movieWatchFilter by mutableIntStateOf(watchPreferences.getInt("movie_watch_filter",0).coerceIn(0,2)); private set
    internal fun setMovieWatchFilter(value:Int){
        watchPreferences.edit().putInt("movie_watch_filter",value.coerceIn(0,2)).apply();movieWatchFilter=value.coerceIn(0,2)
    }
    internal fun seen(m:Media):Boolean=historyEnabled && (watched(m)?.let{!it.deleted && it.seen}==true || movieWatchCard(m)?.seen==true)
    /** The row that the catalog shows for a stream, which another account of the same provider can hold. */
    private suspend fun shownRow(source:String,kind:String,id:String):VisibleCatalog?{
        if(sources.any{it.enabled && it.id==source})dao.ownPlayableRow(source,kind,id)?.let{return it}
        return dao.shownTwins(source,kind,id).firstOrNull{t->sources.any{it.enabled && it.id==t.source}}
    }
    /** What somebody watched, as the catalog shows it now: null when it is gone, or is no longer the same title. */
    private suspend fun shownWatch(entry:WatchProgress):VisibleCatalog?{
        if(entry.kind==MediaKind.EPISODE){
            val series=shownRow(entry.source,MediaKind.SERIES.name,entry.seriesId)
            // Episodes that came along in a playlist have rows of their own.
            if(series!=null && dao.episodes(entry.source,entry.seriesId).isEmpty())return series
            return shownRow(entry.source,entry.kind.name,entry.id)?.takeIf{unchanged(entry,it)}?.let{series ?: it}
        }
        return shownRow(entry.source,entry.kind.name,entry.id)?.takeIf{unchanged(entry,it)}
    }
    private suspend fun unchanged(entry:WatchProgress,shown:VisibleCatalog)=if(shown.source==entry.source)entry.matches(engine.crypto.media(shown)) else true
    /** One line per stream: the newest place, whichever account it was watched through. */
    internal suspend fun visibleHistory(entries:List<WatchProgress>,includePartial:Boolean=false):List<WatchProgress> = withContext(Dispatchers.IO){
        entries.filter{entry->!entry.deleted && (entry.recorded || entry.seen || (includePartial && entry.resume()>0))}.mapNotNull{entry->
            shownWatch(entry)?.let{row->entry to
                if(entry.kind!=MediaKind.EPISODE)watchKey(row.source,row.id)
                else if(watchPool[entry.source]==null)watchKey(entry.source,entry.id)
                else listOf(row.source,row.id,entry.season,entry.episode,if(entry.season>0 && entry.episode>0)"" else entry.title).joinToString("|")}
        }.let{found->
            val newest=found.groupBy{it.second}.mapValues{(_,same)->same.maxBy{it.first.revision}.first}
            found.filter{(entry,key)->newest[key]===entry}.map{it.first}
        }
    }
    internal suspend fun historyArtwork(entries:List<WatchProgress>):Map<String,Media> = withContext(Dispatchers.IO){
        entries.mapNotNull{entry->
            (if(entry.kind==MediaKind.EPISODE)shownRow(entry.source,MediaKind.SERIES.name,entry.seriesId) else shownWatch(entry))
                ?.let{watchKey(entry.source,entry.id) to engine.crypto.media(it)}
        }.toMap()
    }
    /** Validate encrypted physical watch locators before any bundle-level display projection. */
    private suspend fun movieWatchSeeds(entries:List<WatchProgress>):Map<String,WatchProgress> = withContext(Dispatchers.IO){
        entries.filter{it.kind==MediaKind.MOVIE}.mapNotNull{entry->shownWatch(entry)?.let{watchFilterToken(it) to entry}}
            .groupBy({it.first},{it.second}).mapValues{(_,same)->same.maxWithOrNull(compareBy<WatchProgress>{it.revision}.thenBy{it.source}.thenBy{it.id})!!}
            .filterValues{!it.deleted}
    }
    private var movieWatchSnapshot by mutableStateOf<MovieWatchSnapshot?>(null)
    private fun movieWatchCard(m:Media):MovieWatchCard?=if(m.kind!=MediaKind.MOVIE || m.physicalLibraryActions)null else
        movieWatchSnapshot?.takeIf{it.scope==savedBundleScope()}?.cards?.get(PhysicalCatalogKey(m.source,m.id))?.takeIf{it.peer.identityTitle==m.identity().key}
    internal suspend fun seenTokens(entries:List<WatchProgress>):String=withContext(Dispatchers.IO){
        val seeds=movieWatchSeeds(entries)
        val scope=savedBundleScope()
        val physical=seeds.filterValues{it.seen}.keys
        val grouped=engine.cards.movieWatchDisplay(seeds.filterValues{it.seen},scope).filter{it.seen}.map{watchFilterToken(it.peer.source,it.peer.id,it.peer.generation)}
        (physical+grouped).joinToString(",",postfix=",")
    }
    private fun persistWatch(next:WatchProgress){
        val key=watchKey(next.source,next.id)
        watchProgress=watchProgress+(key to next)
        WatchWriter.scope.launch{
            try{WatchWriter.lock.withLock{withContext(Dispatchers.IO){engine.db.watchProgress().put(next.toRow(engine.crypto,profile.id))}}}
            catch(e:Exception){problem=tr("Kijkstatus kon niet worden opgeslagen.")}
        }
    }
    internal fun editWatch(m:Media,action:WatchEdit){
        if(!historyEnabled || playing!=null || m.kind !in setOf(MediaKind.MOVIE,MediaKind.EPISODE))return
        val now=System.currentTimeMillis()
        val old=watched(m) ?: watchCheckpoint(m,0,0,now)?.copy(recorded=false) ?: return
        // A place that another account at the provider left would otherwise come back.
        for(entry in (listOf(old)+watchedElsewhere(m)).distinctBy{watchKey(it.source,it.id)})persistWatch(watchEdit(entry,action,now))
    }
    internal fun editHistory(entry:WatchProgress,action:WatchEdit){
        if(!historyEnabled || playing!=null || watchProgress[watchKey(entry.source,entry.id)]!=entry)return
        persistWatch(watchEdit(entry,action,System.currentTimeMillis()))
    }
    internal fun completed(m:Media){
        if(!historyEnabled)return
        val old=watchProgress[watchKey(m)]?.takeIf{it.matches(m) && !it.deleted} ?: return
        if(!old.seen)old.copy(seen=true,revision=maxOf(System.currentTimeMillis(),old.revision+1)).let{persistWatch(it);WatchOn.moved(m,it,profile)}
    }
    internal var seriesIntelligenceEnabled by mutableStateOf(watchPreferences.getBoolean("series_intelligence",true)); private set
    internal fun setSeriesIntelligenceEnabled(value:Boolean){
        watchPreferences.edit().putBoolean("series_intelligence",value).apply();seriesIntelligenceEnabled=value
    }
    private var seriesObservations by mutableStateOf<Map<String,SeriesObservation>>(emptyMap())
    private var seriesObservationWritable=true
    internal fun seriesObservation(m:Media):SeriesObservation?=if(seriesIntelligenceEnabled && m.kind==MediaKind.SERIES)
        seriesObservations[watchKey(m)]?.takeIf{it.locator==watchLocator(m)} else null
    internal fun seriesSummary(m:Media):SeriesSummary?=if(historyEnabled)seriesObservation(m)?.let{
        summarizeSeries(it.current,watchProgress,it.fresh,continuityEnabled)
    }else null
    internal fun liveSeriesSummary(items:List<Media>):SeriesSummary?=if(seriesIntelligenceEnabled && historyEnabled){
        val fresh=selectedSeries?.let(::seriesObservation)?.fresh.orEmpty()
        summarizeSeries(items.map(::episodeObservation),watchProgress,fresh,continuityEnabled)
    }else null
    internal fun isFreshEpisode(m:Media):Boolean=m.kind==MediaKind.EPISODE && seriesIntelligenceEnabled && selectedSeries?.let(::seriesObservation)?.fresh?.contains(watchLocator(m))==true && !seen(m)
    internal fun recommendedEpisode():Media?=selectedSeries?.takeIf{seriesIntelligenceEnabled && historyEnabled}?.let{nextUnseenEpisode(it,episodes,watchProgress)}
    /** Where Play starts: the next one that was not seen, and otherwise the first. */
    internal fun startEpisode(parent:Media,items:List<Media>):Media?=(if(seriesIntelligenceEnabled && historyEnabled)nextUnseenEpisode(parent,items,watchProgress) else null) ?: firstEpisode(items)
    internal fun seasonProgress(parent:Media,items:List<Media>):SeriesSummary?=if(!seriesIntelligenceEnabled || !historyEnabled || items.isEmpty())null else
        summarizeSeries(items.map(::episodeObservation),watchProgress,seriesObservation(parent)?.fresh.orEmpty(),continuityEnabled)
    private val observationLock=kotlinx.coroutines.sync.Mutex()
    private suspend fun saveObservedSeries(parent:Media,list:List<Media>):Unit=observationLock.withLock{
        if(!seriesIntelligenceEnabled || !seriesObservationWritable)return
        val next=observeSeries(parent,list,seriesObservations[watchKey(parent)],System.currentTimeMillis()) ?: return
        val revised=retainSeriesObservations(seriesObservations,next)
        try{withContext(Dispatchers.IO){store.saveSeriesObservations(revised,profile)};seriesObservations=revised}
        catch(e:CancellationException){throw e}
        catch(_:Exception){problem=tr("Afleveringslijst kon niet lokaal worden onthouden.")}
    }
    internal fun acknowledgeNewEpisodes(){
        val parent=selectedSeries ?: return
        val current=seriesObservation(parent) ?: return
        if(!seriesObservationWritable || current.fresh.isEmpty())return
        task{
            observationLock.withLock{
                val revised=seriesObservations+(current.parent to (seriesObservations[current.parent] ?: current).copy(fresh=emptySet()))
                withContext(Dispatchers.IO){store.saveSeriesObservations(revised,profile)}
                seriesObservations=revised
            }
        }
    }
    private suspend fun loadPlayableEpisodes(source:Source,parent:Media):List<Media>{
        return sourceEpisodes(dao,engine.crypto,provider,source,parent).also{readEpisodes[watchKey(parent)]=watchLocator(parent) to numberedEpisodes(it);episodeLists.put(source,parent,it)}
    }
    private val episodeLists=EpisodeLists()
    /** The episodes of one version, for the page that somebody opened. Null when the version is gone or its source gave no answer. */
    internal suspend fun episodesOf(m:Media):List<Media>?{
        val source=sources.firstOrNull{it.id==m.source && it.enabled} ?: return null
        val parent=withContext(Dispatchers.IO){checkedRow(m)} ?: return null
        episodeLists.get(source,parent)?.let{return it}
        ProcessTrace.awaitExecution()
        val list=PriorityExecution.run(0){ProcessTrace.run(TraceTask("series-list:"+watchKey(parent),"P0",TraceType.METADATA,parent.displayTitle()),tr("Seizoenen ophalen"),
            {ok:List<Media>->TraceResult.SUCCESS to episodeCount(ok.size)}){withContext(Dispatchers.IO){loadPlayableEpisodes(source,parent)}}} ?: return null
        saveObservedSeries(parent,list)
        return list
    }
    /** Episode numbers per series as last read from its source: in this session, or remembered with the series. */
    private val readEpisodes=androidx.compose.runtime.mutableStateMapOf<String,Pair<String,Set<EpisodeKey>>>()
    private fun numberedEpisodes(items:List<Media>)=items.mapNotNull{val n=episodeNumber(it);if((n.season ?: 0)>0 && (n.episode ?: 0)>0)EpisodeKey(n.season!!,n.episode!!) else null}.toSet()
    internal val episodeRevision get()=readEpisodes.toMap()
    internal fun observedEpisodes(m:Media):Set<EpisodeKey>?=readEpisodes[watchKey(m)]?.takeIf{it.first==watchLocator(m)}?.second
        ?: seriesObservation(m)?.current?.mapNotNull{e->if((e.season ?: 0)>0 && (e.number ?: 0)>0)EpisodeKey(e.season!!,e.number!!) else null}?.toSet()
    /** Reads the episode list of one other source, only when the user asks for it. */
    internal suspend fun checkEpisodes(m:Media):Boolean{
        val source=sources.firstOrNull{it.id==m.source && it.enabled} ?: return false
        val list=try{withContext(Dispatchers.IO){checkedRow(m)?.let{loadPlayableEpisodes(source,it)}}}catch(e:CancellationException){throw e}catch(_:Exception){null} ?: return false
        saveObservedSeries(m,list)
        return true
    }
    private var playingScope:CatalogBrowseScope?=null
    private var failoverUsed=false
    internal var pendingFailover by mutableStateOf<PendingFailover?>(null); private set
    internal var activeHandoff by mutableStateOf<FailoverOffer?>(null); private set

    internal suspend fun findFailover(current:Media,position:Long,duration:Long):FailoverOffer?{
        val scope=playingScope ?: return null
        if(!failoverEnabled || failoverUsed || current.kind!=MediaKind.MOVIE || playing!=current)return null
        return try{
            withContext(Dispatchers.IO){
                val reference=checkedRow(current) ?: return@withContext null
                val eligible=scope.eligible(dao,reference.identity().key)
                if(PhysicalCatalogKey(reference.source,reference.id) !in eligible)return@withContext null
                val enabled=sources.filter{it.enabled}
                val app=getApplication<Application>()
                val index=ProgressiveIdentityIndex(engine.db,MetadataCacheDb.get(app),engine.crypto){ResourcePreferences(app).posterMode()}
                index.candidatesFor(reference,enabled.map{it.id}).asSequence()
                    .filter{failoverEligible(reference,it) && PhysicalCatalogKey(it.media.source,it.media.id) in eligible}
                    .mapNotNull{version->
                        val m=version.media
                        val source=enabled.find{it.id==m.source} ?: return@mapNotNull null
                        if(!playableDetailSource(m,source) || accountBlock(snapshots[source.id]?.account?.copy(active=null),System.currentTimeMillis())!=null)return@mapNotNull null
                        FailoverOffer(m,position,duration,candidateAutomatic(reference,version,position,duration,progressEntry(m)),source.name)
                    }.sortedWith(compareBy<FailoverOffer>{sameStream(it.media,current)}.thenByDescending{it.automatic}.thenBy{it.media.source}.thenBy{it.media.id})
                    .firstOrNull()
            }
        }catch(e:CancellationException){throw e}catch(_:Exception){null}
    }
    internal fun beginFailover(current:Media,offer:FailoverOffer){
        if(!failoverEnabled || failoverUsed || playing!=current)return
        failoverUsed=true
        pendingFailover=PendingFailover(current,offer)
        playing=null
    }
    internal fun playbackReleased(current:Media){
        OwnConnections.used(current.source)
        accountSwitch?.takeIf{it.from==current}?.let{finishAccountSwitch(it);return}
        val pending=pendingFailover ?: return
        if(pending.original==current)pendingFailover=pending.copy(released=true)
    }
    internal fun cancelFailover(){pendingFailover=null;activeHandoff=null}
    internal suspend fun completeFailover(pending:PendingFailover,stillHere:()->Boolean){
        if(pendingFailover!=pending || !pending.released)return
        val scope=playingScope ?: run{cancelFailover();return}
        val target=pending.offer.media
        val validated=try{withContext(Dispatchers.IO){
            val current=checkedRow(pending.original) ?: return@withContext null
            val row=checkedRow(target) ?: return@withContext null
            val source=sources.find{it.id==row.source && it.enabled} ?: return@withContext null
            if(DemoVideo.missing(source))return@withContext null
            val keys=scope.eligible(dao,current.identity().key)
            if(PhysicalCatalogKey(current.source,current.id) !in keys || PhysicalCatalogKey(row.source,row.id) !in keys)return@withContext null
            val app=getApplication<Application>()
            val index=ProgressiveIdentityIndex(engine.db,MetadataCacheDb.get(app),engine.crypto){ResourcePreferences(app).posterMode()}
            val version=index.candidatesFor(current,sources.filter{it.enabled}.map{it.id})
                .firstOrNull{watchLocator(it.media)==watchLocator(row) && failoverEligible(current,it)} ?: return@withContext null
            // Account query is not a playback probe, and runs only after the old player is released.
            val account=if(xtream(source)!=null && source.kind!=SourceKind.M3U)checkedFailoverAccount(source) ?: return@withContext null else snapshots[source.id]?.account
            if(sources.none{it==source} || checkedRow(row)?.let{watchLocator(it)}!=watchLocator(row) ||
                PhysicalCatalogKey(row.source,row.id) !in scope.eligible(dao,current.identity().key))return@withContext null
            if(corePlaybackBlock(row,source,account,System.currentTimeMillis())!=null)return@withContext null
            pending.offer.copy(media=row,automatic=pending.offer.automatic &&
                candidateAutomatic(current,version,pending.offer.position,pending.offer.duration,progressEntry(row)))
        }}catch(e:CancellationException){throw e}catch(_:Exception){null}
        if(pendingFailover!=pending || !stillHere() || !failoverEnabled){if(pendingFailover==pending)cancelFailover();return}
        if(validated==null){cancelFailover();problem=tr("Geen veilig alternatief beschikbaar. Je vorige kijkpositie blijft bewaard.");return}
        val latestSource=sources.find{it.id==validated.media.source && it.enabled}
        if(!playableDetailSource(validated.media,latestSource)){cancelFailover();return}
        activeHandoff=validated
        startAtZero=true
        pendingFailover=null
        playing=validated.media
    }
    /** Other accounts at the same provider, per source. Empty for everybody with one account, and then nothing below runs. */
    private val accounts by derivedStateOf{accountPool(sources)}
    private val accountSeen=java.util.concurrent.ConcurrentHashMap<String,Account>()
    private val watchPool by derivedStateOf{accountPool(sources.map{it.copy(enabled=true)})}
    internal var accountSwitch by mutableStateOf<AccountSwitch?>(null); private set
    internal var accountNotice by mutableStateOf(""); private set
    internal fun otherAccounts(m:Media):List<Source> =if(streamFile(m.url)==null)emptyList() else accounts[m.source].orEmpty()
    private fun watched(m:Media):WatchProgress?=newestWatch(watchProgress[watchKey(m)]?.takeIf{it.matches(m)},watchedElsewhere(m))
    /** What was watched of this stream through the other accounts at its provider, also one that is switched off now. */
    private fun watchedElsewhere(m:Media):List<WatchProgress>{
        val others=watchPool[m.source] ?: return emptyList()
        val from=sources.find{it.id==m.source} ?: return emptyList()
        return others.flatMap{o->accountIds(m,from,o).mapNotNull{watchProgress[watchKey(o.id,it)]}}.filter{it.kind==m.kind}
    }
    /** What is known of an account now, without the connection that this device itself just closed: a provider goes on counting it. */
    internal fun accountStatus(source:String):Account?{
        val a=listOfNotNull(accountSeen[source],snapshots[source]?.account).maxByOrNull{it.checked} ?: return null
        return if(OwnConnections.recent(source) && (a.active ?: 0)>0)a.copy(active=a.active!!-1) else a
    }
    /** Per source what counts for a stream there: with more accounts at the provider, the one that has room. */
    internal fun poolStatus():Map<String,Snapshot>{
        val now=System.currentTimeMillis()
        return snapshots.mapValues{(id,snap)->
            val own=accountStatus(id)
            snap.copy(account=if(accountBlock(own,now)==null)own else accounts[id].orEmpty().map{accountStatus(it.id)}.firstOrNull{accountBlock(it,now)==null}
                ?: own.takeIf{accounts[id].orEmpty().all{accountStatus(it.id)!=null}})
        }
    }
    /** The accounts that give access to a stream; the one that shows it first. */
    internal suspend fun accountsWith(m:Media):List<Source>{
        val own=sources.filter{it.id==m.source}
        val others=accounts[m.source] ?: return own
        return own+withContext(Dispatchers.IO){others.filter{dao.twinAt(m.source,m.kind.name,m.id,it.id)!=null}}
    }
    /** Reading what is in a stream takes a connection too, so it goes through an account that has room, or waits. */
    internal suspend fun roomToRead(m:Media):Pair<Media,Source>?{
        val own=sources.find{it.id==m.source && it.enabled} ?: return null
        if(accounts[m.source]==null)return if(accountBlock(accountStatus(m.source),System.currentTimeMillis())==null)m to own else null
        for(s in listOf(own)+accounts[m.source].orEmpty()){
            if(accountNow(s)?.let{accountUsable(it,System.currentTimeMillis())}==false)continue
            if(s==own)return m to s
            safeCopy(m,s)?.let{return it.media to s}
        }
        return null
    }
    /** The provider is asked at most once in 20 seconds per account, so switching channels stays quick. */
    private suspend fun accountNow(source:Source):Account?{
        val now=System.currentTimeMillis()
        accountSeen[source.id]?.takeIf{now-it.checked in 0L until 20_000L}?.let{return it}
        return try{kotlinx.coroutines.withTimeoutOrNull(4_000L){checkedFailoverAccount(source)}}catch(e:CancellationException){throw e}catch(_:Exception){null}
            ?.also{accountSeen[source.id]=it}
    }
    private data class AccountCopy(val media:Media,val parent:Media?=null,val episodes:List<Media> = emptyList())
    /** The same stream in the catalog of another account; it has to be visible and playable there, like any other choice. */
    private suspend fun accountCopy(m:Media,other:Source):AccountCopy?{
        val from=sources.find{it.id==m.source} ?: return null
        if(m.kind==MediaKind.EPISODE){
            val parent=selectedSeries?.takeIf{it.source==m.source && it.id==m.seriesId} ?: return null
            val there=(dao.twinAt(parent.source,"SERIES",parent.id,other.id) ?: parent.seriesId.takeIf{it.isNotBlank()}?.let{dao.playableRow(other.id,"SERIES",stableId(other.id,"SERIES",it))}
                ?: dao.detailCandidates(listOf(other.id),"SERIES",parent.identity().key).singleOrNull{it.title==parent.title})?.let{engine.crypto.media(it)} ?: return null
            val list=loadPlayableEpisodes(other,there)
            return list.firstOrNull{sameStream(m,it)}?.let{AccountCopy(it,there,list)}
        }
        val rows=listOfNotNull(dao.twinAt(m.source,m.kind.name,m.id,other.id)).ifEmpty{accountIds(m,from,other).mapNotNull{dao.playableRow(other.id,m.kind.name,it)}}.ifEmpty{dao.detailCandidates(listOf(other.id),m.kind.name,m.identity().key)}
        return rows.asSequence().map{engine.crypto.media(it)}.firstOrNull{sameStream(m,it) && corePlaybackBlock(it,other,null,System.currentTimeMillis())==null}?.let{AccountCopy(it)}
    }
    private suspend fun safeCopy(m:Media,other:Source)=try{withContext(Dispatchers.IO){accountCopy(m,other)}}catch(e:CancellationException){throw e}catch(_:Exception){null}
    /** Another account for a stream whose own account is taken; null to keep the choice as it is. */
    private suspend fun roomyCopy(m:Media):Media?{
        val from=sources.find{it.id==m.source} ?: return null
        val own=accountNow(from) ?: return null
        val now=System.currentTimeMillis()
        if(accountUsable(own,now))return null
        val others=otherAccounts(m).map{it to accountNow(it)}
        // First an account that certainly has room. Only then one that may still count what this device just closed, this one first.
        val certain=others.filter{(_,a)->a!=null && accountUsable(a,now)}
        val likely=if(accountUsable(own,now,OwnConnections.recent(m.source)))emptyList()
            else others.filter{(s,a)->a!=null && !accountUsable(a,now) && accountUsable(a,now,OwnConnections.recent(s.id))}
        for((other,_) in certain+likely){
            val copy=safeCopy(m,other) ?: continue
            if(copy.parent!=null){selectedSeries=copy.parent;episodes=copy.episodes}
            return copy.media
        }
        return null
    }
    private val accountChoices=mutableMapOf<Media,AccountCopy>()
    /** Runs here and not in the screen that asks, like the choice at the start; it ends when that screen closes. */
    internal suspend fun accountOptions(m:Media):List<AccountOption>{
        val work=viewModelScope.async{readAccountOptions(m)}
        try{return work.await()}finally{work.cancel()}
    }
    private suspend fun readAccountOptions(m:Media):List<AccountOption> = kotlinx.coroutines.coroutineScope{
        accountChoices.clear()
        val own=sources.filter{it.id==m.source}.map{AccountOption(it,m,accountStatus(it.id),true)}
        own+otherAccounts(m).map{o->async{
            val copy=safeCopy(m,o)?.also{accountChoices[it.media]=it}
            AccountOption(o,copy?.media,if(copy==null)null else accountNow(o)?.let{accountStatus(o.id) ?: it},false)
        }}.map{it.await()}
    }
    /** The player closes first and lets go of its connection; only then the same place opens through the other account. */
    internal fun switchAccount(current:Media,target:Media){
        val copy=accountChoices[target] ?: return
        if(playing!=current || accountSwitch!=null || !sameStream(current,target))return
        playbackRequest++;cancelFailover()
        accountSwitch=AccountSwitch(current,target,copy.parent,copy.episodes,0L)
        playing=null
    }
    private fun finishAccountSwitch(s:AccountSwitch){
        val position=lastPosition?.takeIf{it.first==s.from}?.second ?: playerResume(s.from)
        val request=++playbackRequest
        viewModelScope.launch{
            val source=sources.find{it.id==s.target.source && it.enabled}
            if(source!=null && OfflineShelf.state.value.active)OfflineShelf.watching(getApplication(),listOf(source))
            if(accountSwitch!=s)return@launch
            accountSwitch=null
            if(request!=playbackRequest)return@launch
            if(source==null || !withinCatalog(s)){problem=tr("Deze stream is gewijzigd of niet meer beschikbaar.");return@launch}
            if(s.parent!=null){selectedSeries=s.parent;episodes=s.episodes}
            failoverUsed=false;startAtZero=false
            startAt=if(s.target.kind==MediaKind.TV)null else watchKey(s.target) to position
            accountNotice=tr("Je kijkt nu via {0}",source.name)
            playing=s.target
        }
    }
    private suspend fun withinCatalog(s:AccountSwitch)=s.parent!=null || try{withContext(Dispatchers.IO){checkedRow(s.target)}!=null}catch(e:CancellationException){throw e}catch(_:Exception){false}
    private var startAtZero by mutableStateOf(false)
    internal fun resumePosition(m:Media):Long {
        if(!continuityEnabled)return 0L
        val row=watched(m)
        return if(row!=null)row.resume() else if(watchProgress[watchKey(m)]!=null)0L else legacyPositions[m.id]?.coerceAtLeast(0) ?: 0L
    }
    internal fun progressEntry(m:Media):WatchProgress?=if(continuityEnabled)watched(m) else null
    internal fun progressFraction(m:Media):Float?=if(!continuityEnabled)null else movieWatchCard(m)?.fraction ?: progressEntry(m)?.fraction()
    internal fun positionsFor(media:List<Media>):Map<String,Long> = media.associate{it.id to resumePosition(it)}
    // Kept for existing observers of position changes; selection uses validated physical locators.
    val positions:Map<String,Long> get() = if(!continuityEnabled)emptyMap() else legacyPositions+watchProgress.values.associate{it.id to it.resume()}
    /** Where a title of another device starts. The own position stays as it was until it really plays. */
    private var startAt by mutableStateOf<Pair<String,Long>?>(null)
    internal fun playerResume(m:Media)=if(startAtZero)0L else startAt?.takeIf{it.first==watchKey(m)}?.second ?: resumePosition(m)
    internal suspend fun legacyContinueRows():List<Media> = withContext(Dispatchers.IO){
        val ids=legacyPositions.filterValues{it>0}.keys.take(300)
        if(ids.isEmpty())emptyList() else dao.legacyWatchRows(ids).map{engine.crypto.media(it)}
            .filter{m->sources.any{it.enabled && it.id==m.source} && watchProgress[watchKey(m)]==null}
    }
    internal fun openWatchProgress(entry:WatchProgress,restart:Boolean,stillHere:()->Boolean) {
        OfflineShelf.state.value.ready.firstOrNull{offlineMedia(it)?.let{m->m.source==entry.source && m.id==entry.id && m.kind==entry.kind}==true}?.let{item->if(tv==null)playStored(item,restart) else withStored(item){openStored(item,restart,it)};return}
        task {
            val current=withContext(Dispatchers.IO){
                if(entry.kind==MediaKind.EPISODE){
                    val parent=shownRow(entry.source,MediaKind.SERIES.name,entry.seriesId)?.let{engine.crypto.media(it)} ?: return@withContext null
                    val source=sources.find{it.id==parent.source && it.enabled} ?: return@withContext null
                    val list=loadPlayableEpisodes(source,parent)
                    // The place can have been left through another account at the provider.
                    val from=sources.find{it.id==entry.source}
                    val match=list.firstOrNull{if(parent.source==entry.source)entry.matches(it) else from!=null && entry.id in accountIds(it,source,from)} ?: return@withContext null
                    Triple(match,parent,list)
                }else Triple(shownWatch(entry)?.let{engine.crypto.media(it)} ?: return@withContext null,null,emptyList())
            }
            if(!stillHere())return@task
            if(current==null){problem=tr("Deze versie is niet meer beschikbaar. Je voortgang blijft bewaard.");return@task}
            val (m,parent,list)=current
            if(sources.none{it.enabled && it.id==m.source})return@task
            if(parent!=null){selectedSeries=parent;episodes=list;saveObservedSeries(parent,list)}
            if(!stillHere())return@task
            playbackRequest++
            startPlayback(m,restart,null)
        }
    }
    internal fun openLegacyProgress(m:Media,restart:Boolean,stillHere:()->Boolean){
        if(m.kind==MediaKind.EPISODE){
            val entry=watchCheckpoint(m,resumePosition(m),0L,System.currentTimeMillis()) ?: return
            openWatchProgress(entry,restart,stillHere)
            return
        }
        task {
            val current=withContext(Dispatchers.IO){
                dao.playableRow(m.source,m.kind.name,m.id)?.let{engine.crypto.media(it)}?.takeIf{watchLocator(it)==watchLocator(m)}
            }
            if(!stillHere())return@task
            if(current==null){problem=tr("Deze versie is niet meer beschikbaar.");return@task}
            play(current,restart)
        }
    }
    private var favorites by mutableStateOf<Set<LibraryMediaRef>>(emptySet())
    private var watchlist by mutableStateOf<Set<LibraryMediaRef>>(emptySet())
    private val savedBundleSources by derivedStateOf{if(bundleEnabled)sources.filter{it.enabled}.map{it.id}.sorted() else emptyList()}
    private val savedBundleSourceScope by derivedStateOf{bundleScope(sources)}
    private var savedBundleMarks by mutableStateOf<LibraryBundleMarks?>(null)
    private fun savedBundleScope()=LibraryBundleScope(savedBundleSources,IdentityPublication.session.value,savedBundleSourceScope)
    fun isFavorite(media:Media):Boolean{
        val ref=LibraryMediaRef.from(media)
        return ref in favorites || !media.physicalLibraryActions && savedBundleMarks?.takeIf{it.scope==savedBundleScope()}?.favorites?.contains(ref)==true
    }
    fun isWatchlisted(media:Media):Boolean{
        val ref=LibraryMediaRef.from(media)
        return ref in watchlist || !media.physicalLibraryActions && savedBundleMarks?.takeIf{it.scope==savedBundleScope()}?.watchlist?.contains(ref)==true
    }
    internal fun libraryPage(collection:LibraryCollection,ids:List<String>,kind:String,search:String,recover:Boolean,inputs:StateFlow<LibraryPageInputs>,bundled:Boolean,sourceScope:String):Flow<PagingData<Media>> =
        engine.cards.libraryPages(profile,collection,ids,kind,search,recover,inputs,bundled,sourceScope)
    var busy by mutableStateOf(true); private set
    var syncStage by mutableStateOf<String?>(null); private set
    var problem by mutableStateOf<String?>(null); private set
    var episodes by mutableStateOf<List<Media>>(emptyList()); private set
    var selectedSeries by mutableStateOf<Media?>(null); private set
    var playing by mutableStateOf<Media?>(null); private set
    internal var tv by mutableStateOf(StreamTo.session.value); private set
    internal var tvPick by mutableStateOf<TvRequest?>(null)
    internal var tvChoice by mutableStateOf<TvRequest?>(null)
    internal var tvRemoteOpen by mutableStateOf(false)
    private var tvSeries:Pair<Media,List<Media>>?=null
    private var lastPosition:Pair<Media,Long>?=null
    var initialized by mutableStateOf(false); private set
    var counts by mutableStateOf<List<CatalogCount>>(emptyList()); private set
    internal var copyCounts by mutableStateOf<List<CatalogCount>>(emptyList()); private set
    var guideCounts by mutableStateOf<List<GuideCount>>(emptyList()); private set
    var progress by mutableStateOf<List<ImportProgress>>(emptyList()); private set
    var workInfos by mutableStateOf<List<WorkInfo>>(emptyList()); private set
    fun syncing(id:String):Boolean = workInfos.any{CatalogWorker.name(id) in it.tags && !it.state.isFinished}
    fun running(id:String):Boolean = workInfos.any{CatalogWorker.name(id) in it.tags && it.state==WorkInfo.State.RUNNING}
    /** Only while a synchronization really runs: metadata, bundling and switching profiles pause for it. */
    val importing:Boolean get()=workInfos.synchronizing()
    internal fun waiting(id:String):WorkInfo?=workInfos.firstOrNull{CatalogWorker.name(id) in it.tags && !it.state.isFinished && it.state!=WorkInfo.State.RUNNING}
    private fun waitsForMoment(id:String)=waiting(id)?.waitsForMoment()==true
    /** Nothing in the way of a synchronization by hand: one that waits for Wi-Fi or the charger makes way. */
    fun maySync(id:String)=!syncing(id) || waitsForMoment(id)

    init {
        viewModelScope.launch {
            try{dao.identityGenerations().distinctUntilChanged().collect{invalidateIdentityIndex(true)}}
            catch(e:CancellationException){throw e}catch(_:Exception){/* Optional index */}
        }
        viewModelScope.launch {
            try{IdentityPublication.session.collect{invalidateIdentityIndex()}}
            catch(e:CancellationException){throw e}catch(_:Exception){/* Optional index */}
        }
        viewModelScope.launch { followTv() }
        viewModelScope.launch {
            DemoProvider.replaced.drop(1).collect{
                val left=withContext(Dispatchers.IO){store.sources()}
                if(selectedSeries?.let{s->left.none{it.id==s.source}}==true)closeSeries()
                sources=left;reloadMetadata()
            }
        }
        viewModelScope.launch { IdentityPublication.scopedChanges.collect{identityRunner.wake()} }
        viewModelScope.launch { library.observe(LibraryCollection.FAVORITE).collect{rows->favorites=rows.map{it.ref()}.toSet()} }
        viewModelScope.launch { library.observe(LibraryCollection.WATCHLIST).collect{rows->watchlist=rows.map{it.ref()}.toSet()} }
        viewModelScope.launch {
            snapshotFlow{savedBundleSources to savedBundleSourceScope}.combine(IdentityPublication.session){(ids,scope),session->LibraryBundleScope(ids,session,scope)}.collectLatest{scope->
                savedBundleMarks=null
                if(scope.sources.isNotEmpty()){
                    combine(library.observeBundleMarks(LibraryCollection.FAVORITE,scope),library.observeBundleMarks(LibraryCollection.WATCHLIST,scope)){f,w->
                        LibraryBundleMarks(scope,f.toSet(),w.toSet())
                    }.collect{savedBundleMarks=it}
                }
            }
        }
        viewModelScope.launch {
            combine(snapshotFlow{savedBundleSources to savedBundleSourceScope},IdentityPublication.session,
                snapshotFlow{if(playing!=null)emptyList() else watchProgress.values.filter{it.kind==MediaKind.MOVIE}},
                engine.db.invalidationTracker.createFlow("catalog","active_catalog","visibility_rules","country_overrides","group_regions","logical_member","logical_publication",emitInitialState=true)
            ){(ids,scope),session,entries,_->LibraryBundleScope(ids,session,scope) to entries}.collectLatest{(scope,entries)->
                if(scope.sources.isEmpty() || entries.isEmpty()){movieWatchSnapshot=null;return@collectLatest}
                try{
                    val cards=engine.cards.movieWatchDisplay(movieWatchSeeds(entries),scope)
                    movieWatchSnapshot=MovieWatchSnapshot(scope,cards.associateBy{PhysicalCatalogKey(it.peer.source,it.peer.id)})
                }catch(e:CancellationException){throw e}catch(_:Exception){movieWatchSnapshot=null}
            }
        }
        viewModelScope.launch { dao.identityGenerations().distinctUntilChanged().collectLatest{val shown=dao.counts().first();copyCounts=dao.copyCounts();counts=shown} }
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
                        if(profile==ProfileContext.LOCAL)library.migrateLegacy { store.favorites() }
                        src to if(profile==ProfileContext.LOCAL)store.positions() else emptyMap()
                    }
                }
                sources=data.first; legacyPositions=data.second
                try{
                    watchProgress=WatchWriter.lock.withLock { withContext(Dispatchers.IO){
                        engine.db.watchProgress().read(profile.id).mapNotNull{row->
                            runCatching{row.decode(engine.crypto)}.getOrNull()?.let{row.physicalKey to it}
                        }.toMap()
                    }}
                }catch(e:CancellationException){throw e}
                catch(_:Exception){problem=tr("Afspeelvoortgang kon niet worden geladen.")}
                try{seriesObservations=withContext(Dispatchers.IO){store.seriesObservations(profile)}}
                catch(e:CancellationException){throw e}
                catch(_:Exception){seriesObservationWritable=false;problem=tr("Opgeslagen seriegegevens konden niet worden gelezen.")}
                reloadMetadata(); initialized=true
            } catch(e:CancellationException) { throw e }
            catch(e:Exception) { problem=syncError(tr("Lokale migratie"),e)+tr("; oude gegevens zijn behouden.") }
            finally { busy=false }
            if(initialized && !importing && sources.any{it.enabled}) refreshAccounts()
            if(initialized)try{alignAccounts()}catch(e:CancellationException){throw e}catch(_:Exception){/* The catalog works on as it was; the next start tries again. */}
            if(initialized)try{
                CatalogWorker.enqueueDue(getApplication())
            }catch(e:CancellationException){throw e}
            catch(_:Exception){/* Optional startup scheduling must not block local playback. */}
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
            catch(e:Exception) { problem=syncError(tr("Bewerking mislukt"),e) }
            finally { busy=false; syncStage=null }
        }
    }
    private suspend fun saveList(list:List<Source>) {
        withContext(Dispatchers.IO){store.saveSources(list)}
        sources=list
    }
    /** The first account of a provider shows its streams, so a changed source keeps its place. */
    private fun List<Source>.with(s:Source)=if(any{it.id==s.id})map{if(it.id==s.id)s else it} else this+s
    private suspend fun alignAccounts(){withContext(Dispatchers.IO){CatalogEngine.gate.withLock{engine.alignAccounts()}}}
    fun saveSource(s:Source,portion:Boolean=false)=task {
        if(!canManageSources)return@task
        if(syncing(s.id)) { problem=tr("Annuleer eerst de actieve synchronisatie."); return@task }
        val existing=sources.find{it.id==s.id}
        withContext(Dispatchers.IO) {
            CatalogEngine.gate.withLock {
                if(existing!=null && existing.copy(name=s.name,enabled=s.enabled)!=s) engine.clear(s.id)
                store.saveSources(sources.with(s))
            }
        }
        sources=sources.with(s)
        alignAccounts()
        reloadMetadata()
        val daily=timelinePrefs.newSourceMask()
        if(existing==null && daily!=0 && !DemoProvider.matches(s))timelinePrefs.setStartupMask(s.id,daily)
        // The guide of the demo is in the app as well, so there is nothing to ask for.
        val guide=if(DemoProvider.matches(s) || existing==null && daily and SyncSelection.EPG!=0)SyncSelection.EPG else 0
        if(s.enabled) CatalogWorker.enqueue(getApplication(),s,SyncSelection(SyncSelection.CATALOG or guide,portion))
    }
    /** One tap: the filled demo provider. Existing sources stay as they are. */
    internal fun startDemo(){DemoProvider.restart();saveSource(DemoProvider.source())}
    fun delete(s:Source)=task {
        if(!canManageSources)return@task
        if(syncing(s.id)) { problem=tr("Annuleer eerst de actieve synchronisatie."); return@task }
        withContext(Dispatchers.IO) { CatalogEngine.gate.withLock {
            val rest=sources.filterNot{it.id==s.id}
            store.saveSources(rest)
            // What only this account showed goes to the other one first, with the favorites on it.
            engine.alignAccounts(rest+s.copy(enabled=false));engine.clear(s.id);engine.alignAccounts(rest)
        } }
        if(DemoProvider.matches(s))DemoVideo.clear()
        timelinePrefs.setStartupMask(s.id,0)
        sources=sources.filterNot{it.id==s.id}; snapshots=snapshots-s.id
    }
    fun toggle(s:Source)=task {
        if(!canManageSources)return@task
        if(syncing(s.id)) { problem=tr("Annuleer eerst de actieve synchronisatie."); return@task }
        val next=s.copy(enabled=!s.enabled)
        saveList(sources.map{if(it.id==s.id) next else it})
        alignAccounts()
        if(next.enabled && counts.none{it.source==s.id}) CatalogWorker.enqueue(getApplication(),next,false)
    }
    fun sync(s:Source?=null) {
        if(!canManageSources || !initialized || busy) return
        for(source in (if(s==null) sources else listOf(s)).filter{it.enabled}) CatalogWorker.enqueue(getApplication(),source,SyncSelection.legacy(false),replace=waitsForMoment(source.id))
    }
    fun syncEpg(s:Source?=null) {
        if(!canManageSources || !initialized || busy) return
        for(source in (if(s==null) sources else listOf(s)).filter{it.enabled}) CatalogWorker.enqueue(getApplication(),source,SyncSelection.legacy(true),replace=waitsForMoment(source.id))
    }
    fun syncSelected(s:Source,selection:SyncSelection) {
        if(!canManageSources || !initialized || busy || !s.enabled || !maySync(s.id))return
        CatalogWorker.enqueue(getApplication(),s,selection,replace=waitsForMoment(s.id))
    }
    fun cancel(s:Source){if(!canManageSources)return;CatalogWorker.cancel(getApplication(),s.id)}
    fun refreshAccounts()=task {
        if(importing) return@task
        val enabled=sources.filter{it.enabled}
        withContext(Dispatchers.IO){
            // Recognizing titles holds the catalog for a moment, again and again: wait for that, or a tap would do nothing without a word.
            var waited=0
            while(!CatalogEngine.gate.tryLock()){if(waited++==100)return@withContext;delay(50)}
            try{for(s in enabled) engine.refreshAccount(s)}finally{CatalogEngine.gate.unlock()}
        }
        reloadMetadata()
    }
    internal var seriesOpened by mutableIntStateOf(0);private set
    /** The season that was chosen on the page of the series. */
    internal var seriesSeason by mutableStateOf<String?>(null);private set
    internal var readingEpisodes by mutableStateOf(false);private set
    private var seriesJob:kotlinx.coroutines.Job?=null
    /** Independent of other work: what the page of the series just read is there at once. [start] plays as soon as it is found. */
    internal fun openSeries(m:Media,season:String?=null,start:Media?=null) {
        if(!initialized || switchingProfile)return
        val source=sources.firstOrNull{it.id==m.source && it.enabled} ?: return
        val known=episodeLists.get(source,m)
        seriesJob?.cancel()
        seriesOpened++
        seriesSeason=season;selectedSeries=m;episodes=known.orEmpty();readingEpisodes=known==null
        fun open()=selectedSeries?.let{watchLocator(it)==watchLocator(m)}==true
        seriesJob=viewModelScope.launch {
            val me=coroutineContext[kotlinx.coroutines.Job]
            try{
                val data=withContext(Dispatchers.IO){checkedRow(m)?.let{parent->known ?: loadPlayableEpisodes(source,parent)}}
                if(!open())return@launch
                if(data==null){problem=tr("Deze serie is gewijzigd of niet beschikbaar.");closeSeries();return@launch}
                episodes=data
                start?.let{s->data.firstOrNull{watchLocator(it)==watchLocator(s)}}?.let(::play)
                if(known==null)saveObservedSeries(m,data)
            }catch(e:CancellationException){throw e}
            catch(e:Exception){if(open())problem=accountBlock(accountStatus(m.source)?.copy(active=null),System.currentTimeMillis()) ?: syncError(tr("Afleveringen ophalen"),e)}
            finally{if(seriesJob===me)readingEpisodes=false}
        }
    }
    fun closeSeries(){selectedSeries=null;episodes=emptyList()}
    private val catalogPagers=CatalogPagerCache(viewModelScope)
    /** The screen-level detail dialog consumes this once; a list card may be regrouped at any time. */
    private var knowledgeSyncTarget:PhysicalCatalogKey?=null
    internal fun requestKnowledgeSync(m:Media){knowledgeSyncTarget=PhysicalCatalogKey(m.source,m.id)}
    internal fun takeKnowledgeSync(m:Media):Boolean{
        val requested=knowledgeSyncTarget==PhysicalCatalogKey(m.source,m.id);knowledgeSyncTarget=null
        return requested
    }
    private val catalogAhead=CatalogAhead()
    /** Titles after [last], the last one that the list has loaded; see [CatalogAhead]. */
    internal suspend fun catalogAfter(last:Media,count:Int):List<Media> =withContext(Dispatchers.IO){catalogAhead.after(last.source+"\n"+last.id,count).map(engine.crypto::media)}
    internal fun catalogPage(scope:CatalogBrowseScope,navCountry:String?,navCategory:String?):Flow<PagingData<Media>> =
        catalogPagers.get(scope,navCountry,navCategory){ requested ->
            Pager(PagingConfig(pageSize=40,initialLoadSize=40,prefetchDistance=10,enablePlaceholders=false,maxSize=160)){
                val pages=PhysicalPages(engine.db,requested,navCountry,navCategory)
                CatalogWindowPagingSource(engine.db,requested.choice.favorites,requested.choice.sort==BrowseSort.MANUAL) { offset,limit ->
                    // One more than the page is asked for, to know whether there is another one.
                    pages.read(offset,limit).also{rows->rows.getOrNull(limit-2)?.let{catalogAhead.loaded(pages,it.source+"\n"+it.id,offset+limit-1)}}.map(engine.crypto::media)
                }
            }.flow
        }
    fun managedPage(source:String,kind:MediaKind,country:String,category:String?,search:String,hiddenOnly:Boolean):Flow<PagingData<ManagedCatalog>> =
        Pager(PagingConfig(pageSize=40,prefetchDistance=10,enablePlaceholders=false,maxSize=160)) {
            dao.managedPage(source,kind.name,country,category,search,hiddenOnly).inPlace()
        }.flow
    private fun visibilityTask(block:suspend ()->Unit) {
        if(!canManageSources)return
        viewModelScope.launch {
            try { withContext(Dispatchers.IO){ block() } }
            catch(e:CancellationException){throw e}
            catch(e:Exception){problem=syncError(tr("Catalogusbeheer"),e)}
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
    /** Channels or guide: read by the TV tab, by the refresh button and by the help. */
    internal var tvView by mutableStateOf(browsePreferences.tvView());private set
    internal fun showTvView(view:TvView){tvView=view;browsePreferences.setTvView(view)}
    internal fun guidePage(scope:CatalogBrowseScope,navCountry:String?,navCategory:String?,start:Long,end:Long):Flow<PagingData<Media>> =
        Pager(PagingConfig(pageSize=25,prefetchDistance=5,enablePlaceholders=false,maxSize=100)) {
            val c=scope.choice
            (if(c.sort==BrowseSort.MANUAL)dao.guidePageManual(scope.sources,scope.search,start,end,c.excludedRegions.sorted(),c.group,c.groupRegion,c.favorites,c.sort.query,navCountry,navCategory,scope.after,scope.before,scope.profile.id)
            else dao.guidePage(scope.sources,scope.search,start,end,c.excludedRegions.sorted(),c.group,c.groupRegion,c.favorites,c.sort.query,navCountry,navCategory,scope.after,scope.before,scope.profile.id)).inPlace()
        }.flow.map{page->page.map{row->withContext(Dispatchers.IO){engine.crypto.media(row)}}}
    internal fun guideHitTimes(scope:CatalogBrowseScope,navCountry:String?,navCategory:String?,start:Long,end:Long):Flow<List<GuideSpan>> =scope.choice.let{c->
        dao.guideHitTimes(scope.sources,scope.search,start,end,c.excludedRegions.sorted(),c.group,c.groupRegion,c.favorites,navCountry,navCategory,scope.after,scope.before,scope.profile.id).distinctUntilChanged()
    }
    fun play(m:Media,restart:Boolean=false,scope:CatalogBrowseScope?=null)=play(m,restart,scope,null)
    /** [ready] takes the checked title somewhere else than the player on this device. */
    private fun play(m:Media,restart:Boolean,scope:CatalogBrowseScope?,ready:((Media)->Unit)?) {
        if(switchingProfile)return
        val request=++playbackRequest
        if(m.kind==MediaKind.SERIES){openSeries(m);return}
        // What stands here needs no provider, so nothing has to be checked there first.
        storedItem(m)?.let{if(ready!=null)ready(m) else openStored(it,restart,m);return}
        val parent=selectedSeries
        if(m.kind==MediaKind.EPISODE && (parent?.let{it.source==m.source && it.id==m.seriesId}!=true || episodes.none{watchLocator(it)==watchLocator(m)}))return
        viewModelScope.launch {
            val current=try{withContext(Dispatchers.IO){
                if(m.kind!=MediaKind.EPISODE)resolveMovie(m,scope,false)
                else if(parent==null || checkedRow(parent)==null)null
                else if(dao.episodes(m.source,m.seriesId).isNotEmpty())
                    dao.playableEpisodes(m.source,m.seriesId).map{engine.crypto.media(it)}.firstOrNull{watchLocator(it)==watchLocator(m)}
                else m // Provider-only episodes were obtained through the checked parent.
            }}catch(e:CancellationException){throw e}
            catch(_:Exception){null}
            if(request!=playbackRequest)return@launch
            if(current==null){problem=tr("Deze stream is gewijzigd of niet meer beschikbaar.");return@launch}
            if(current.kind==MediaKind.EPISODE && (selectedSeries!=parent || episodes.none{watchLocator(it)==watchLocator(current)}))return@launch
            if(ready!=null)ready(current) else startPlayback(current,restart,scope)
        }
    }
    private fun startPlayback(m:Media,restart:Boolean,scope:CatalogBrowseScope?){
        if(m.kind==MediaKind.SERIES){openSeries(m);return}
        storedItem(m)?.let{openStored(it,restart,m);return}
        if(tv==null && accounts[m.source]!=null){
            // Asks the provider which account has room. Until then nothing plays, and another choice goes first.
            val request=++playbackRequest
            viewModelScope.launch{
                val other=roomyCopy(m)
                if(request==playbackRequest)startThrough(other ?: m,restart,scope,other!=null)
            }
            return
        }
        startThrough(m,restart,scope,false)
    }
    /** With more accounts the provider was just asked and the best one chosen: that one is tried, whatever it still counts. */
    private fun startStatus(source:String,moved:Boolean)=accountStatus(source).let{if(moved || accounts[source]!=null)it?.copy(active=null) else it}
    private fun startThrough(m:Media,restart:Boolean,scope:CatalogBrowseScope?,moved:Boolean){
        corePlaybackBlock(m,sources.find{it.id==m.source},startStatus(m.source,moved),System.currentTimeMillis())?.let{problem=it;return}
        accountNotice=if(moved)tr("Je kijkt via {0}",sources.find{it.id==m.source}?.name.orEmpty()) else ""
        if(demoVideoFirst(m){startPlayback(m,restart,scope)})return
        tv?.let{s->
            tvChoice=TvRequest(m,restart,scope,device=s.device.name,sameSource=s.item.kept==null && s.item.media.source==m.source)
            return
        }
        playLocal(m,restart,scope)
    }
    /** What the user wanted to watch when the video of the demo was not on the device yet. */
    internal var demoVideoWanted by mutableStateOf<(()->Unit)?>(null); private set
    private fun demoVideoFirst(m:Media,then:()->Unit)=DemoVideo.missing(sources.find{it.id==m.source}).also{if(it)demoVideoWanted=then}
    internal fun demoVideoDone(play:Boolean){val next=demoVideoWanted;demoVideoWanted=null;if(play)next?.invoke()}
    private fun playLocal(m:Media,restart:Boolean,scope:CatalogBrowseScope?){
        cancelFailover();failoverUsed=false;playingScope=scope
        startAtZero=restart
        val source=sources.find{it.id==m.source}
        if(!OfflineShelf.state.value.active || source==null){stored=null;playing=m;return}
        // One connection per account: a transfer that runs lets go before the player starts.
        val request=++playbackRequest
        viewModelScope.launch{OfflineShelf.watching(getApplication(),listOf(source));if(request==playbackRequest){stored=null;playing=m}}
    }
    /** The film as it stands on this device; null while the player reads from a provider. */
    internal var stored by mutableStateOf<OfflineFile?>(null); private set
    private fun storedItem(m:Media)=OfflineShelf.state.value.item(m)?.takeIf{it.ready}
    /** While a TV plays, the question is where; the account is never the reason to stop it for a stored title. */
    private fun openStored(item:OfflineItem,restart:Boolean,m:Media){
        val s=tv
        if(s==null)playStored(item,restart,m) else tvChoice=TvRequest(m,restart,null,device=s.device.name)
    }
    /** A stored title with its present address, or none when the add-on describes something unknown. */
    private fun withStored(item:OfflineItem,then:(Media)->Unit){viewModelScope.launch{OfflineShelf.media(getApplication(),item,sources)?.let(then)}}
    internal fun pickTvStored(item:OfflineItem)=withStored(item){tvPick=TvRequest(it,false,null)}
    internal fun keptHere(m:Media)=storedItem(m)!=null
    /** Needs no provider, no account and no connection. [known] keeps the title as the catalogue has it. */
    internal fun playStored(item:OfflineItem,restart:Boolean=false,known:Media?=null){
        if(switchingProfile)return
        val request=++playbackRequest
        viewModelScope.launch{
            val m=known ?: OfflineShelf.media(getApplication(),item,sources)
            val file=if(m==null)null else OfflineShelf.open(getApplication(),item)
            if(request!=playbackRequest){file?.close();return@launch}
            if(m==null || file==null){problem=tr("Deze titel kon niet worden geopend. Probeer het opnieuw of zet hem opnieuw klaar.");return@launch}
            cancelFailover();failoverUsed=false;playingScope=null
            startAtZero=restart;stored=file;playing=m
        }
    }
    /** By title and not by address: the progress of a stored title also shows when its source is gone. */
    internal fun storedProgress(m:Media):WatchProgress?=if(continuityEnabled || historyEnabled)watchProgress[watchKey(m)]?.takeIf{it.kind==m.kind && !it.deleted} else null
    internal fun makeOffline(list:List<Media>,series:Media?,picture:androidx.compose.ui.graphics.ImageBitmap?){
        val first=list.firstOrNull() ?: return
        if(!canManageSources || demoVideoFirst(first){makeOffline(list,series,picture)})return
        offlineSound?.job?.cancel();offlineSound=null
        val wish=offlineLanguage(getApplication(),profile,OfflineTrips.state.value.trip)
        val ask=OfflineSound(list,series,picture,wish)
        ask.job=viewModelScope.launch{
            if(wish.isNotBlank()){
                // Known at once for most titles; only a search that takes time shows itself.
                val shown=launch{kotlinx.coroutines.delay(500);offlineSound=ask}
                val better=kotlinx.coroutines.withTimeoutOrNull(30_000){soundOf(first,wish)}
                shown.cancel()
                if(better!=null){offlineSound=ask.copy(answered=true,better=better.media).also{it.job=null};return@launch}
                offlineSound=null
            }
            putOffline(list,series,picture)
        }
    }
    /** Null when the title speaks the language, or when nobody knows; otherwise the version that does, if there is one. */
    private suspend fun soundOf(m:Media,wish:String):Better?{
        val app=getApplication<Application>()
        fun free(s:Source)=accountBlock(snapshots[s.id]?.account,System.currentTimeMillis())==null
        val open=sources.filter{it.enabled && !DemoVideo.missing(it)};val source=open.find{it.id==m.source}?.takeIf(::free) ?: return null
        if(offlineSpeaks(offlineAudio(app,m,source),wish)!=false)return null
        return Better(if(m.kind==MediaKind.MOVIE)offlineSpeaking(app,engine,m,open.filter(::free),wish) else null)
    }
    private class Better(val media:Media?)
    /** A title without the wished sound, while another version is looked for and after that. */
    internal var offlineSound by mutableStateOf<OfflineSound?>(null)
    internal fun offlineSoundDone(choice:Media?){
        val ask=offlineSound ?: return
        ask.job?.cancel();offlineSound=null
        if(choice!=null)viewModelScope.launch{putOffline(if(choice==ask.list.first())ask.list else listOf(choice),ask.series,ask.picture)}
    }
    private suspend fun putOffline(list:List<Media>,series:Media?,picture:androidx.compose.ui.graphics.ImageBitmap?=null):Boolean{
        val app=getApplication<Application>();val first=list.first()
        val poster=withContext(Dispatchers.IO){runCatching{offlinePoster(picture?.asAndroidBitmap() ?: offlineArtwork(app,series ?: first,sources.find{it.id==first.source}))}.getOrNull()}
        for(m in list){
            val source=sources.firstOrNull{it.id==m.source && it.enabled} ?: continue
            if(OfflineShelf.add(app,m,series,source,poster))OfflineTrips.join(app,listOf(offlineId(m))) else{problem=tr("De add-on antwoordt niet. Open hem een keer en probeer het opnieuw.");return false}
        }
        return true
    }
    /** The series whose three dots asked to keep it ahead. */
    internal var offlineAhead by mutableStateOf<Media?>(null)
    internal fun keepAhead(series:Media,clear:Boolean){
        if(!canManageSources || demoVideoFirst(series){keepAhead(series,clear)})return
        viewModelScope.launch{OfflineAhead.keep(getApplication(),profile,series,clear)}
    }
    internal fun fillOffline(list:List<FillTitle>){
        val first=list.firstOrNull()?.media ?: return
        if(!canManageSources || demoVideoFirst(first){fillOffline(list)})return
        viewModelScope.launch{
            OfflineTrips.join(getApplication(),list.filter{it.why==FillWhy.HERE}.map{it.id})
            for(t in list.filter{it.why!=FillWhy.HERE})if(!putOffline(listOf(t.media),t.series))return@launch
        }
    }
    /** What a journey can be filled with: already here, the next of what is being watched, the watchlist and the favourites. */
    internal suspend fun fillLists(trip:OfflineTrip):List<List<FillTitle>> = withContext(Dispatchers.IO){
        val app=getApplication<Application>();val view=OfflineShelf.state.value;val watch=watchProgress
        fun usable(m:Media)=!m.hls && sources.any{it.id==m.source && it.enabled}
        suspend fun title(m:Media,series:Media?,why:FillWhy):FillTitle{
            val row=watch[watchKey(m)]?.takeIf{!it.deleted}
            val exact=row?.duration?.let{((it-row.resume()+30_000)/60_000).toInt().coerceAtLeast(1)} ?: knownMinutes(app,m)
            return FillTitle(m,series,why,exact ?: if(m.kind==MediaKind.MOVIE)USUAL_FILM else USUAL_EPISODE,exact!=null)
        }
        suspend fun row(source:String,kind:MediaKind,id:String)=dao.playableRow(source,kind.name,id)?.let(engine.crypto::media)?.takeIf(::usable)
        suspend fun next(source:String,id:String,why:FillWhy):List<FillTitle>{
            val parent=row(source,MediaKind.SERIES,id) ?: return emptyList()
            val list=try{loadPlayableEpisodes(sources.first{it.id==source},parent)}catch(e:CancellationException){throw e}catch(_:Exception){return emptyList()}
            return aheadWindow(parent,list,watch).map{it.first()}.filter{view.item(it)==null}.map{title(it,parent,why)}
        }
        val here=view.items.filter{it.id !in trip.titles && it.state!=nl.streamcore.ipc.OfflineState.FAILED}.mapNotNull{i->offlineMedia(i)?.takeIf{!aheadSeen(watch[watchKey(it)])}?.let{m->title(m,m.seriesId.takeIf{it.isNotBlank()}?.let{Media(it,m.source,i.card.series,MediaKind.SERIES,"")},FillWhy.HERE)}}
        val recent=watch.values.filter{!it.deleted && it.recorded && sources.any{s->s.id==it.source && s.enabled}}.sortedByDescending{it.lastPlayed}
        val series=recent.filter{it.kind==MediaKind.EPISODE && it.seriesId.isNotBlank()}.distinctBy{it.source to it.seriesId}.take(5).flatMap{next(it.source,it.seriesId,FillWhy.NEXT)}
        val films=recent.filter{it.kind==MediaKind.MOVIE && it.resume()>0 && !aheadSeen(it)}.take(5).mapNotNull{row(it.source,MediaKind.MOVIE,it.id)}.filter{view.item(it)==null}.map{title(it,null,FillWhy.NEXT)}
        suspend fun saved(refs:Set<LibraryMediaRef>,why:FillWhy):List<FillTitle>{
            var read=0
            return refs.sortedWith(compareBy({it.kind},{it.id})).take(60).flatMap{r->when(r.kind){
                MediaKind.MOVIE.name->listOfNotNull(row(r.source,MediaKind.MOVIE,r.id)?.takeIf{view.item(it)==null && !aheadSeen(watch[watchKey(it)])}?.let{title(it,null,why)})
                MediaKind.SERIES.name->if(read++<4)next(r.source,r.id,why) else emptyList()
                else->emptyList()
            }}
        }
        listOf(here,films+series,saved(watchlist,FillWhy.WATCHLIST),saved(favorites,FillWhy.FAVORITE))
    }
    /** The proposal with the wished sound where another version has it. */
    internal suspend fun fillSound(t:FillTitle,wish:String):Pair<FillTitle,Boolean?>{
        if(wish.isBlank() || t.why==FillWhy.HERE)return t to null
        val better=soundOf(t.media,wish) ?: return t to offlineAudioKnown(t.media,wish)
        return better.media?.let{t.copy(media=it) to true} ?: (t to false)
    }
    private suspend fun offlineAudioKnown(m:Media,wish:String)=offlineSpeaks(withContext(Dispatchers.IO){Store(getApplication()).readStreamTracks(listOf(m)).values.firstOrNull()?.audio},wish)
    /** Where somebody was on another device counts here as well, unless this device knows something newer. */
    internal fun takePlaces(wishes:List<AwayWish>){
        if(!historyEnabled && !continuityEnabled || playing!=null)return
        viewModelScope.launch{
            var silent=false
            for(w in wishes.filter{it.news.isNotEmpty()})try{
                val found=withContext(Dispatchers.IO){
                    val source=sources.firstOrNull{it.id==w.source && it.enabled} ?: return@withContext null
                    val title=dao.playableRow(w.source,w.kind,w.media)?.let(engine.crypto::media) ?: return@withContext null
                    if(title.kind==MediaKind.MOVIE)mapOf("" to title) else loadPlayableEpisodes(source,title).mapNotNull{m->episodeNumber(m).let{n->if(n.season!=null && n.episode!=null)AwayWire.code(EpisodeKey(n.season,n.episode)) to m else null}}.asReversed().toMap()
                }
                if(found==null){silent=true;continue}
                for((code,p) in w.news)found[code]?.let{m->awayWatch(m,p,watchProgress[watchKey(m)]?.takeIf{it.matches(m)})?.let(::persistWatch)}
            }catch(e:CancellationException){throw e}catch(_:Exception){silent=true}
            if(silent)problem=tr("Niet alle kijkposities konden worden overgenomen. Probeer het later opnieuw.") else wishes.map{it.peer}.distinct().forEach{OfflineAway.taken(getApplication(),it)}
        }
    }
    internal fun checkAgain(items:List<OfflineItem>)=viewModelScope.launch{OfflineTrips.forget(getApplication(),items.map{it.id})}
    /** Chosen in a menu: titles to remove after one question, and a film to make ready on another device. */
    internal var offlineRemove by mutableStateOf<List<OfflineItem>?>(null)
    internal var offlineAway by mutableStateOf<Media?>(null)
    internal fun offlineOrder(block:suspend ()->Unit){viewModelScope.launch{block()}}
    internal fun removeStored(items:List<OfflineItem>){if(canManageSources)viewModelScope.launch{OfflineShelf.remove(getApplication(),items)}}
    /** Extra subtitles are chosen for this title before it plays. */
    internal var subtitlesFor by mutableStateOf<Media?>(null)
    /** Opens the list of TVs for a title that may be played now. */
    internal fun pickTv(m:Media)=play(m,false,null){tvPick=TvRequest(it,false,null)}
    internal fun pickTvFromPlayer(m:Media){tvPick=TvRequest(m,false,null,fromPlayer=true)}
    // Watching on with another device of the household.
    internal var watchOn by mutableStateOf<WatchOnRequest?>(null); private set
    internal var watchOnBusy by mutableStateOf<String?>(null); private set
    internal var watchOnNote by mutableStateOf<String?>(null); private set
    internal fun closeWatchOn(){watchOn=null;watchOnNote=null}
    private fun watchOnRequest(m:Media,fromPlayer:Boolean):WatchOnRequest{
        val name=selectedSeries?.takeIf{m.kind==MediaKind.EPISODE && it.source==m.source && it.id==m.seriesId}?.let{it.displayTitle()+" · "+episodeCode(m)} ?: m.displayTitle()
        val at=lastPosition?.takeIf{fromPlayer && watchKey(it.first)==watchKey(m)}?.second ?: resumePosition(m)
        return WatchOnRequest(m,name,at,progressEntry(m)?.duration ?: 0L,fromPlayer)
    }
    internal fun pickWatchOn(m:Media){watchOnNote=null;watchOn=watchOnRequest(m,false)}
    /** From the list of screens. One connection per account: the player here lets go first. */
    internal fun watchOnFromPicker(device:SyncDevice){
        val request=tvPick ?: return
        tvPick=null
        viewModelScope.launch{
            val here=request.fromPlayer && playing!=null
            if(here){stop();kotlinx.coroutines.delay(700)}
            watchOnNote=null;watchOn=watchOnRequest(request.media,here);sendWatchOn(device)
        }
    }
    internal fun sendWatchOn(device:SyncDevice){
        val request=watchOn ?: return
        if(watchOnBusy!=null)return
        watchOnBusy=device.id;watchOnNote=null
        viewModelScope.launch{
            try{watchOnNote=when(WatchOn.send(getApplication(),device,request.media,request.title,request.position,request.duration,profile)){
                SyncStart.PLANNED,SyncStart.DEFERRED->null
                SyncStart.UNAVAILABLE->tr("Deze bron heeft geen naam die het andere toestel kan herkennen.")
                else->tr("Kon niet worden gestuurd. Controleer de koppeling met je andere toestel.")
            }}catch(e:CancellationException){throw e}catch(_:Exception){watchOnNote=tr("Kon niet worden gestuurd. Controleer de koppeling met je andere toestel.")}
            finally{watchOnBusy=null}
        }
    }
    /** The question or place that is being opened. */
    internal var answering by mutableStateOf<String?>(null); private set
    internal fun refuseWatch(call:WatchCall){WatchOnNews.tapped.value=null;answering=call.id;sendAnswer(call.id,WatchReply.LATER)}
    private fun sendAnswer(id:String,reply:WatchReply)=WatchOn.answer(getApplication(),id,reply){failed->viewModelScope.launch{failed?.let{problem=syncError(tr("Verder kijken"),it)};answering=null}}
    internal fun answerWatch(call:WatchCall,restart:Boolean=false){
        if(answering!=null)return
        WatchOnNews.tapped.value=null
        // Taken back, answered or too old in the meantime: then nothing starts.
        if(WatchOn.state.value.calls.none{it.id==call.id && it.ask.revision==call.ask.revision && it.open(System.currentTimeMillis())})return
        answering=call.id
        viewModelScope.launch{try{
            // Without an answer the question stays, for instance while the account is still in use.
            when(openAt(call.kind,call.source,call.media,call.ask.spot.let{if(restart)it.copy(position=0) else it})){
                true->watchStarting=startAt?.first?.let{call.id to it}
                false->WatchOn.reply(getApplication(),call.id,WatchReply.UNABLE)
                null->Unit
            }
        }catch(e:CancellationException){throw e}catch(e:Exception){problem=syncError(tr("Verder kijken"),e)}finally{answering=null}}
    }
    /** Opened for another device, but not playing yet. That device only hears "watching" once there is a picture. */
    internal var watchStarting by mutableStateOf<Pair<String,String>?>(null); private set
    internal fun watchNotStarted(){watchStarting=null}
    private fun watchStarted(reply:WatchReply){val id=watchStarting?.first ?: return;watchStarting=null;answering=id;sendAnswer(id,reply)}
    internal fun watchPlace(k:WatchKnown){
        if(answering!=null || playing!=null)return
        answering="place";viewModelScope.launch{try{openAt(k.kind,k.source,k.media,k.place.spot)}catch(e:CancellationException){throw e}catch(e:Exception){problem=syncError(tr("Verder kijken"),e)}finally{answering=null}}
    }
    /** True: it opens. False: this title is not here. Null: not now, and the user knows why. */
    private suspend fun openAt(kind:String,source:String,media:String,spot:WatchSpot):Boolean?{
        kotlinx.coroutines.withTimeoutOrNull(60_000){androidx.compose.runtime.snapshotFlow{initialized && !busy}.first{it}} ?: return null
        if(playing!=null){stop();kotlinx.coroutines.delay(700)}
        val from=sources.find{it.id==source && it.enabled};var silent=false
        val found=if(from==null)null else try{withContext(Dispatchers.IO){
            val title=dao.playableRow(source,kind,media)?.let(engine.crypto::media) ?: return@withContext null
            if(spot.episode==null)Triple(title,null,emptyList<Media>())
            else loadPlayableEpisodes(from,title).let{list->list.firstOrNull{e->episodeNumber(e).let{it.season==spot.episode.season && it.episode==spot.episode.number}}?.let{Triple(it,title,list)}}
        }}catch(e:CancellationException){throw e}catch(_:Exception){silent=true;null}
        if(found==null){problem=if(silent)tr("Je bron antwoordt niet. Probeer het zo opnieuw.") else tr("Deze titel staat niet meer in de catalogus van dit toestel.");return if(silent)null else false}
        val (m,parent,list)=found
        if(parent!=null){selectedSeries=parent;episodes=list;saveObservedSeries(parent,list)} else closeSeries()
        playbackRequest++;problem=null
        startAt=watchKey(m) to spot.position
        startPlayback(m,false,null)
        return if(problem==null)true else null
    }
    internal fun streamTo(device:StreamToDevice){
        val request=tvPick ?: return
        tvPick=null
        viewModelScope.launch{
            // One connection per account: the player here lets go before the TV starts.
            if(request.fromPlayer && playing!=null){stop();kotlinx.coroutines.delay(700)}
            sendToTv(device,request.media,request.restart)
        }
    }
    private var tvRequest=0L
    /** Like the player here: with more accounts at the provider, the TV gets one that has room. */
    private fun sendToTv(device:StreamToDevice,m:Media,restart:Boolean){
        val request=++tvRequest
        val at=if(restart || m.kind==MediaKind.TV)0L else lastPosition?.takeIf{it.first==m}?.second ?: playerResume(m)
        if(storedItem(m)!=null || accounts[m.source]==null){openOnTv(device,m,at,false){sendToTv(device,m,restart)};return}
        // What this TV plays now ends when the next one starts, so it does not count as somebody else.
        val before=tv
        if(before!=null && before.device.id==device.id && before.item.kept==null)OwnConnections.used(before.item.media.source)
        viewModelScope.launch{
            val other=roomyCopy(m)
            // Chosen again meanwhile, or the TV was stopped.
            if(request!=tvRequest || before!=null && tv==null)return@launch
            openOnTv(device,other ?: m,at,other!=null){sendToTv(device,m,restart)}
        }
    }
    private fun openOnTv(device:StreamToDevice,m:Media,at:Long,moved:Boolean,again:()->Unit){
        val stored=storedItem(m);val app=getApplication<Application>()
        if(stored==null){
            corePlaybackBlock(m,sources.find{it.id==m.source},startStatus(m.source,moved),System.currentTimeMillis())?.let{problem=it;return}
            if(demoVideoFirst(m,again))return
        }
        val parent=selectedSeries
        if(m.kind!=MediaKind.EPISODE)tvSeries=null
        else if(parent!=null && parent.source==m.source && parent.id==m.seriesId)tvSeries=parent to episodes
        val item=StreamToItem(m,m.displayTitle(),receiverUrls(m,snapshots[m.source]?.account?.formats.orEmpty()),at,profile,sources.find{it.id==m.source}?.allowHttp==true,
            stored?.let{KeptTitle(it.card.extension){OfflineShelf.open(app,it)}})
        val now=tv
        if(now!=null && now.device.id==device.id && now.stage==StreamToStage.ACTIVE && now.online)StreamTo.play(app,item)
        else StreamTo.start(getApplication(),device,item)
        tvRemoteOpen=true
    }
    internal fun playOnTv(choice:TvRequest){tvChoice=null;val s=tv;if(s==null)playLocal(choice.media,choice.restart,choice.scope) else sendToTv(s.device,choice.media,choice.restart)}
    internal fun playHere(choice:TvRequest){
        tvChoice=null
        viewModelScope.launch{
            if(choice.sameSource && tv!=null){StreamTo.stop();kotlinx.coroutines.delay(1_200)}
            storedItem(choice.media)?.let{playStored(it,choice.restart,choice.media)} ?: playLocal(choice.media,choice.restart,choice.scope)
        }
    }
    internal fun reopenOnTv(s:StreamToSession){
        StreamTo.start(getApplication(),s.device,s.item.from(if(s.item.live)0L else s.position),s.route)
    }
    internal fun continueHere(s:StreamToSession){
        if(!s.item.live && s.duration>0)position(s.item.media,s.position,s.duration)
        playHere(TvRequest(s.item.media,false,null,sameSource=true))
    }
    internal fun nextOnTv(current:Media):Media?{
        if(tv?.item?.kept!=null)nextStored(current,OfflineShelf.state.value.items)?.let(::offlineMedia)?.let{return it}
        val (parent,items)=tvSeries?.takeIf{current.kind==MediaKind.EPISODE && it.first.id==current.seriesId && it.first.source==current.source} ?: return null
        return if(seriesIntelligenceEnabled && historyEnabled)nextUnseenEpisode(parent,items,watchProgress,current) else followingEpisode(current,items)
    }
    internal fun playNextOnTv(current:Media){val s=tv ?: return;if(s.item.media==current)nextOnTv(current)?.let{next->storedItem(next)?.let{item->withStored(item){sendToTv(s.device,it,false)}} ?: sendToTv(s.device,next,false)}}
    /** Watching on a TV counts as watching here: same checkpoints, same next episode. */
    private suspend fun followTv(){
        var saved=0L;var phase:ReceiverPhase?=null;var ended:StreamToItem?=null
        StreamTo.session.collect{s->
            tv=s
            if(s==null){if(phase!=null)WatchOn.flushSoon(getApplication());tvRemoteOpen=false;phase=null;return@collect}
            val r=s.receiver ?: return@collect
            if(s.item.live || s.item.profile!=profile || r.duration<=0 || r.phase in setOf(ReceiverPhase.LOADING,ReceiverPhase.IDLE,ReceiverPhase.ERROR))return@collect
            val now=android.os.SystemClock.elapsedRealtime()
            if(r.phase!=phase || now-saved>=5_000L){saved=now;phase=r.phase;position(s.item.media,r.position,r.duration)}
            if(r.phase==ReceiverPhase.ENDED && ended!==s.item){
                ended=s.item;completed(s.item.media)
                if(profilePrefs(getApplication(),"player-preferences",profile).getBoolean("autoNext",true))playNextOnTv(s.item.media)
            }
        }
    }
    fun stop(){if(playing!=null)watchStarted(WatchReply.UNABLE);playbackRequest++;playing=null;stored=null;startAt=null;accountSwitch=null;accountNotice="";cancelFailover();WatchOn.flushSoon(getApplication())}
    fun nextEpisode(current:Media):Media? {
        if(current.kind!=MediaKind.EPISODE) return null
        if(stored!=null)nextStored(current,OfflineShelf.state.value.items)?.let(::offlineMedia)?.let{return it}
        val parent=selectedSeries ?: return null
        return if(seriesIntelligenceEnabled && historyEnabled)nextUnseenEpisode(parent,episodes,watchProgress,current) else followingEpisode(current,episodes)
    }
    fun playNext(current:Media) {
        val next=nextEpisode(current) ?: return
        if(playing?.id!=current.id) return
        storedItem(next)?.let{playStored(it);return}
        if(selectedSeries?.let{it.source==current.source && it.id==current.seriesId}==true)play(next)
    }
    fun position(m:Media,pos:Long,duration:Long){
        lastPosition=m to pos
        if(watchStarting?.second==watchKey(m))watchStarted(WatchReply.WATCHING)
        if(!continuityEnabled && !historyEnabled)return
        val key=watchKey(m)
        val old=watchProgress[key]
        val effectiveDuration=duration.takeIf{it>0} ?: old?.takeIf{it.matches(m)}?.duration ?: duration
        val checkpoint=watchCheckpoint(m,if(continuityEnabled)pos else old?.takeIf{it.matches(m) && !it.deleted}?.position ?: 0L,effectiveDuration,System.currentTimeMillis()) ?: return
        val next=observedWatch(old,checkpoint,historyEnabled)
        if(old!=null && old.copy(lastPlayed=next.lastPlayed,revision=next.revision)==next)return
        if(playing?.let{watchKey(it)}==key){startAtZero=false;startAt=null}
        persistWatch(next);WatchOn.moved(m,next,profile)
    }
    fun favorite(m:Media)=toggleCollection(m,LibraryCollection.FAVORITE)
    fun watchlist(m:Media)=toggleCollection(m,LibraryCollection.WATCHLIST)
    private fun toggleCollection(m:Media,collection:LibraryCollection) {
        if(!initialized || switchingProfile)return
        libraryWrites.removeAll{it.isCompleted}
        libraryWrites+=viewModelScope.launch {
            try {
                val scope=savedBundleScope().takeIf{!m.physicalLibraryActions && it.sources.isNotEmpty()}
                withContext(Dispatchers.IO) { library.toggle(collection,LibraryMediaRef.from(m),scope) }
            }
            catch(e:CancellationException){throw e}
            catch(e:Exception) { problem=syncError(tr("Bibliotheek"),e) }
        }
    }
}
/** The words a server uses for an account; anything else is shown as it was received. */
internal fun accountStatus(value:String)=when(value.trim().lowercase()){"active"->tr("Actief");"expired"->tr("Verlopen");"banned"->tr("Geblokkeerd");"disabled"->tr("Uitgeschakeld");else->value}
private val tabs get()=listOf(tr("Bronnen"),tr("Films"),tr("Series"),"TV",tr("Bibliotheek"))
private val HELP_SCREENS=listOf("connections","movies","series","tv","library")
private val icons=listOf(Icons.Default.Storage,Icons.Default.Movie,Icons.Default.VideoLibrary,Icons.Default.LiveTv,Icons.Default.VideoLibrary)
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun StreamCore(vm: MainModel=viewModel(),onProfileChanged:()->Unit={}) {
    var tab by rememberSaveable { mutableIntStateOf(0) }; var editing by remember { mutableStateOf<Source?>(null) }; var add by remember { mutableStateOf(false) }
    val settings=remember{SettingsNavigator()}
    var libraryReturnTab by rememberSaveable{mutableIntStateOf(-1)}
    var lastExitBack by remember{mutableStateOf(0L)}
    // A task that was restored from a version with six tabs may point past the last one.
    if(tab>tabs.lastIndex)tab=tabs.lastIndex
    val stateHolder=rememberSaveableStateHolder()
    val activity=generateSequence(LocalContext.current){(it as? android.content.ContextWrapper)?.baseContext?.takeIf{base->base!==it}}.filterIsInstance<android.app.Activity>().firstOrNull()
    fun returnFromLibrary(){tab=libraryReturnTab;libraryReturnTab=-1}
    // A new number gives a tab a fresh start; the films, series and channels in view start over in place instead.
    var fresh by rememberSaveable{mutableStateOf(IntArray(HELP_SCREENS.size))}
    var home by rememberSaveable{mutableIntStateOf(0)}
    fun refreshTab(index:Int){stateHolder.removeState("${fresh[index]}:$index");fresh=fresh.copyOf().also{it[index]++}}
    var confirmBrowseReset by remember{mutableStateOf(false)}
    var timeline by rememberSaveable{mutableStateOf(false)}
    val discovery=rememberSaveable(saver=DiscoveryNavigator.Saver){DiscoveryNavigator()}
    var librarySection by rememberSaveable{mutableStateOf(LibrarySection.CONTINUE.name)}
    val playing=vm.playing; val series=vm.selectedSeries
    // Tabs that were in view since the app was opened. They come back as they were left.
    var visited by rememberSaveable{mutableStateOf(BooleanArray(HELP_SCREENS.size))}
    LaunchedEffect(tab){if(!visited[tab])visited=visited.copyOf().also{it[tab]=true}}
    /** Starts a tab over when it is already in view, or on the first visit since the app was opened. */
    fun press(index:Int){
        timeline=false;libraryReturnTab=-1;vm.closeSeries()
        if(index!=tab && visited[index]){tab=index;return}
        when(index){
            1->{vm.browsePreferences.startOver(MediaKind.MOVIE);vm.setMovieWatchFilter(0)}
            2->vm.browsePreferences.startOver(MediaKind.SERIES)
            3->vm.browsePreferences.startOver(MediaKind.TV)
            4->librarySection=(if(OfflineShelf.state.value.ready.isNotEmpty() && !hasInternet(vm.getApplication<Application>()))LibrarySection.OFFLINE else LibrarySection.CONTINUE).name
        }
        if(index==tab && index in 1..3)home++ else refreshTab(index)
        tab=index
    }
    val pending=vm.pendingFailover
    val playbackActive=playing!=null || pending!=null || vm.accountSwitch!=null
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(pending,lifecycle){
        if(pending?.released==true){
            kotlinx.coroutines.delay(750L)
            if(!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)){vm.cancelFailover();return@LaunchedEffect}
            vm.completeFailover(pending){lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)}
        }
    }
    val identitySources=bundleSources(vm.sources)
    DisposableEffect(lifecycle){
        val observer=LifecycleEventObserver{_,event->
            IdentityBackground.foreground=lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            if(event==Lifecycle.Event.ON_STOP){
                if(vm.pendingFailover!=null)vm.cancelFailover()
                WatchOn.flushSoon(vm.getApplication<Application>())
                IdentityBackground.minimized(vm.getApplication<Application>())
            }
        }
        lifecycle.addObserver(observer);IdentityBackground.foreground=lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        onDispose{lifecycle.removeObserver(observer);IdentityBackground.foreground=false}
    }
    val offline by OfflineShelf.state.collectAsState()
    LaunchedEffect(lifecycle){lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){OfflineShelf.follow(vm.getApplication<Application>())}}
    LaunchedEffect(lifecycle){lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){DeviceTasks.follow(vm.getApplication<Application>())}}
    LaunchedEffect(lifecycle){lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){OfflineAway.follow(vm.getApplication<Application>())}}
    // An episode that ends makes room for the next one; nobody has to come back to this list for it.
    val ahead by OfflineAhead.state.collectAsState()
    val aheadPlace=ahead.orEmpty().map{r->vm.watchProgress.values.filter{it.source==r.source && it.seriesId==r.id}.let{l->Triple(r.id,l.count(::aheadSeen),l.maxByOrNull{it.lastPlayed}?.id)}}
    LaunchedEffect(lifecycle,aheadPlace,playing==null,offline.answered){lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){
        val app=vm.getApplication<Application>();OfflineAhead.load(app)
        // The place is on the disk a moment later than on the screen.
        if(offline.answered && !ahead.isNullOrEmpty()){kotlinx.coroutines.delay(2_000);OfflineAhead.work(app);if(!hasInternet(app))OfflineAhead.schedule(app)}
    }}
    // Watching comes first. A player that waits behind a dark screen is not watching; a TV that plays is.
    val onTv=vm.tv?.takeIf{it.item.kept==null}?.let{s->vm.sources.find{it.id==s.item.media.source}}
    val watched=playing?.takeIf{vm.stored==null}?.let{p->vm.sources.find{it.id==p.source}}
    LaunchedEffect(lifecycle,onTv,watched,offline.active){
        val app=vm.getApplication<Application>()
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){
            OfflineShelf.watching(app,listOfNotNull(onTv,watched))
            // A change of title starts this again at once, so only a screen that went away lets go here.
            try{kotlinx.coroutines.awaitCancellation()}finally{if(!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))withContext(kotlinx.coroutines.NonCancellable){OfflineShelf.watching(app,listOfNotNull(onTv))}}
        }
    }
    // Opened without internet: straight to what plays.
    var arrived by rememberSaveable{mutableStateOf(false)}
    LaunchedEffect(offline.answered){if(offline.answered && !arrived){arrived=true;if(offline.ready.isNotEmpty() && playing==null && series==null && !hasInternet(vm.getApplication<Application>())){librarySection=LibrarySection.OFFLINE.name;tab=4}}}
    SideEffect{IdentityBackground.playing=playbackActive;IdentityBackground.busy=vm.busy||vm.importing}
    LaunchedEffect(Unit){IdentityBackground.opened(vm.getApplication<Application>());IdentityBackground.schedule(vm.getApplication<Application>())}
    SideEffect{IdentityBackground.activeKind=when(tab){1->"MOVIE";2->"SERIES";else->""}}
    LaunchedEffect(identitySources){vm.invalidateIdentityIndex(true)}
    LaunchedEffect(lifecycle,vm.identityEnabled,vm.initialized,vm.busy,vm.importing,playbackActive,identitySources){
        if(vm.identityEnabled && vm.initialized && !vm.busy && !vm.importing && !playbackActive){
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED){
                try{vm.identityRunner.run(identitySources)}
                catch(e:CancellationException){throw e}catch(_:Exception){/* Optional index must not block playback. */}
            }
        }
    }
    val backScreens=remember{mutableStateListOf<Any>()}
    val registerBackScreen=remember{ {token:Any,show:Boolean->if(show){backScreens.add(token)}else{backScreens.remove(token)};Unit} }
    val showRootBars=!playbackActive && series==null && !timeline && !(tab==4 && libraryReturnTab in 1..2) && backScreens.isEmpty()
    val processes=rememberProcessPresentation(vm.progress,vm.importing)
    val stage=remember{CinematicStage()}
    val help=remember{HelpController()}
    var replay by rememberSaveable{mutableStateOf(false)}
    var arriving by remember{mutableStateOf(false)}
    val context=LocalContext.current
    fun go(screen:String){
        settings.close();timeline=false;libraryReturnTab=-1;vm.closeSeries()
        if(screen=="discover"){if(tab !in 1..2)tab=1;discovery.open(MediaKind.MOVIE,DiscoveryRoute.Home)}
        else{discovery.close();if(screen=="tv")vm.showTvView(TvView.CHANNELS);HELP_SCREENS.indexOf(screen).takeIf{it>=0}?.let{tab=it}}
    }
    // The tour shows the real app: the demo is imported like any other source, and everything keeps working afterwards.
    LaunchedEffect(FirstRun.stage,replay,vm.initialized){
        val first=FirstRun.stage==FirstRunStage.TOUR
        if(!first && !replay || !vm.initialized)return@LaunchedEffect
        val empty=vm.sources.none{it.enabled}
        if(empty){
            arriving=true
            val began=android.os.SystemClock.elapsedRealtime()
            snapshotFlow{vm.busy}.first{!it}
            vm.startDemo()
            while(true){
                kotlinx.coroutines.delay(100)
                val passed=android.os.SystemClock.elapsedRealtime()-began
                if(passed>=2_000 && (vm.counts.isNotEmpty() && !vm.importing || passed>=25_000))break
            }
        }
        val book=withContext(Dispatchers.IO){HelpBook.load(context)}
        go("movies");arriving=false
        help.startTour(book){
            replay=false;go("movies")
            if(FirstRun.stage==FirstRunStage.TOUR)FirstRun.move(context,FirstRunStage.SETUP)
        }
    }
    CompositionLocalProvider(LocalBackScreenRegistry provides registerBackScreen,LocalCinematicStage provides stage){
    HelpHost(help,Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),::go){
    if(!playbackActive && (series!=null || !timeline))CinematicBackdrop(stage)
    LaunchedEffect(tab,timeline,series,playbackActive,settings.open,add,editing){lastExitBack=0L}
    BackHandler(!playbackActive && series==null && !timeline && !settings.open && !discovery.isOpen && vm.titleSearches.isEmpty()){
        if(tab==4 && libraryReturnTab in 1..2)returnFromLibrary()
        else{
            val now=android.os.SystemClock.elapsedRealtime()
            if(lastExitBack>0L && now-lastExitBack<2000L){IdentityBackground.explicitExit(vm.getApplication<Application>());activity?.finish()}
            else{lastExitBack=now;activity?.let{android.widget.Toast.makeText(it,tr("Druk nog een keer op terug om af te sluiten"),android.widget.Toast.LENGTH_SHORT).show()}}
        }
    }
    BackHandler(series!=null && !playbackActive) { vm.closeSeries() }
    val covered=playbackActive || KidsMode.on || settings.open || (discovery.isOpen || vm.titleSearches.isNotEmpty()) && series==null
    // The page carries its own large title; the bar takes over once that has scrolled away.
    var seriesScrolled by remember(series?.source,series?.id){mutableStateOf(false)}
    CompositionLocalProvider(LocalHelpCovered provides covered){Scaffold(modifier=if(covered)Modifier.alpha(0f).clearAndSetSemantics{} else Modifier,containerColor=Color.Transparent,contentColor=MaterialTheme.colorScheme.onBackground,topBar={ TopAppBar(colors=TopAppBarDefaults.topAppBarColors(containerColor=Color.Transparent,scrolledContainerColor=Color.Transparent),title={ Column { Text(if(series!=null)(if(seriesScrolled)series.displayTitle() else "") else "StreamCore",style=MaterialTheme.typography.titleLarge,maxLines=1,overflow=TextOverflow.Ellipsis); if(series==null) Row(verticalAlignment=Alignment.CenterVertically){
        Text(if(timeline)tr("Catalog Time Machine") else tabs[tab],style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
        if(vm.profileDirectory.profiles.size>1){Icon(Icons.Default.Person,null,Modifier.padding(start=5.dp).size(12.dp));Text(vm.profileName,style=MaterialTheme.typography.labelMedium,maxLines=1,overflow=TextOverflow.Ellipsis)}
    } } },navigationIcon={ if(series!=null) IconButton(onClick=vm::closeSeries) { Icon(Icons.Default.ArrowBack,tr("Terug")) } else if(timeline) IconButton(onClick={timeline=false}){Icon(Icons.Default.ArrowBack,tr("Terug"))} else if(tab==4 && libraryReturnTab in 1..2)IconButton(onClick={returnFromLibrary()}){Icon(Icons.Default.ArrowBack,tr("Terug"))} },actions={ if(series==null && !timeline && tab in listOf(0,4))IconButton(onClick={settings.start(SettingsPageId.PROFILES)},enabled=vm.canSwitchProfile,modifier=Modifier.helpTopic("bar.profiles")){Icon(Icons.Default.Person,tr("Profielen"))}; if(series==null && tab in listOf(0,4) && !timeline)IconButton(onClick={timeline=true},enabled=vm.initialized,modifier=Modifier.helpTopic("bar.timeline")){Icon(Icons.Default.History,tr("Catalog Time Machine"))}; if(series==null && !timeline && tab in listOf(1,2,4))IconButton(onClick={discovery.open(if(tab==2)MediaKind.SERIES else MediaKind.MOVIE,DiscoveryRoute.Home)},enabled=vm.initialized,modifier=Modifier.helpTopic("bar.discover")){Icon(Icons.Default.Explore,tr("Ontdekken"))}; if(series==null && tab in 1..2 && vm.historyEnabled)IconButton(onClick={libraryReturnTab=tab;librarySection=LibrarySection.RECENT.name;tab=4},enabled=vm.initialized){Icon(Icons.Default.CheckCircle,tr("Kijkgeschiedenis"))}; if(series==null && tab in 1..2 && vm.continuityEnabled)IconButton(onClick={libraryReturnTab=tab;librarySection=LibrarySection.CONTINUE.name;tab=4},enabled=vm.initialized,modifier=Modifier.helpTopic("bar.continue")){Icon(Icons.Default.History,tr("Verder kijken"))}; IconButton(onClick={ if(tab==3 && vm.tvView==TvView.GUIDE) vm.syncEpg() else vm.sync() },enabled=!vm.busy && vm.canManageSources,modifier=Modifier.helpTopic("bar.sync")) { Icon(Icons.Default.Refresh,tr("Synchroniseren")) }; IconButton(onClick={settings.start()},modifier=Modifier.helpTopic("bar.settings")) { Icon(Icons.Default.Settings,tr("Instellingen")) } }) },floatingActionButton={ if(vm.canManageSources && tab==0 && series==null && !timeline && !vm.busy && vm.initialized) ExtendedFloatingActionButton(modifier=Modifier.helpTopic("connections.add"),onClick={add=true},icon={Icon(Icons.Default.Add,tr("Bron toevoegen"))},text={Text(tr("Bron toevoegen"))},expanded=true,containerColor=MaterialTheme.colorScheme.primary,contentColor=MaterialTheme.colorScheme.onPrimary) },bottomBar={ if(showRootBars)Column{ProcessQueueStrip(processes,Modifier.helpTopic("process")){settings.start(SettingsPageId.PROCESS_DISPLAY)};NavigationBar(modifier=Modifier.helpTopic("tabs"),containerColor=MaterialTheme.colorScheme.background.copy(alpha=.94f),tonalElevation=0.dp) { tabs.forEachIndexed { index,title -> NavigationBarItem(modifier=Modifier.helpTopic("tab."+HELP_SCREENS[index],{go(HELP_SCREENS[index])},"screen."+HELP_SCREENS[index]),selected=tab==index,onClick={press(index)},icon={Icon(icons[index],null)},label={Text(title,style=MaterialTheme.typography.labelSmall,letterSpacing=(-.2).sp,maxLines=1,softWrap=false)}) } } } }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            if(vm.busy) { LinearProgressIndicator(Modifier.fillMaxWidth()); vm.syncStage?.let { Text(it,Modifier.padding(horizontal=16.dp,vertical=4.dp),style=MaterialTheme.typography.labelMedium) } }
            if(tab in 1..2 && series==null && !timeline)OfflineHint(vm){libraryReturnTab=-1;librarySection=LibrarySection.OFFLINE.name;tab=4}
            Box(Modifier.weight(1f).fillMaxWidth()){
                val screen=if(tab==3 && vm.tvView==TvView.GUIDE)"guide" else HELP_SCREENS[tab]
                val enter=remember(tab){androidx.compose.animation.core.Animatable(0f)}
                LaunchedEffect(enter){enter.animateTo(1f,androidx.compose.animation.core.tween(200))}
                CompositionLocalProvider(LocalHelpCovered provides (covered || series!=null || timeline)){Box((if(series!=null)Modifier.fillMaxSize().alpha(0f).clearAndSetSemantics{} else Modifier.fillMaxSize().graphicsLayer{alpha=enter.value;translationY=(1f-enter.value)*10.dp.toPx()}).helpTopic("screen."+screen)){
                stateHolder.SaveableStateProvider("${fresh[tab]}:$tab") { when(tab) { 0 -> Connections(vm,{editing=it}); 1 -> Catalog(vm,MediaKind.MOVIE,!playbackActive && series==null && !timeline && !discovery.isOpen && vm.titleSearches.isEmpty(),discovery,home=home); 2 -> Catalog(vm,MediaKind.SERIES,!playbackActive && series==null && !timeline && !discovery.isOpen && vm.titleSearches.isEmpty(),discovery,home=home); 3 -> Catalog(vm,MediaKind.TV,!playbackActive && series==null,home=home); 4 -> MyLibraryScreen(vm,librarySection,{librarySection=it},!playbackActive && series==null,covered=timeline || discovery.isOpen){kind->libraryReturnTab=-1;tab=if(kind==MediaKind.SERIES)2 else 1} } }
                }}
                if(timeline){
                    BackHandler(!playbackActive && series==null){timeline=false}
                    Surface(Modifier.fillMaxSize()){
                        CatalogTimelineScreen(vm,!playbackActive && series==null,{if(vm.ownsDevice)settings.start(SettingsPageId.TIMELINE)})
                    }
                }
                if(series!=null) key(series.source,series.id){Surface(Modifier.fillMaxSize().helpTopic("screen.series-page"),color=if(timeline)MaterialTheme.colorScheme.background else Color.Transparent,contentColor=MaterialTheme.colorScheme.onBackground){
                    var choice by remember{mutableStateOf(vm.browsePreferences.readDisplay("episodes"))}
                    var detail by remember{mutableStateOf<Media?>(null)}
                    val visual=rememberMetadataVisual(series)
                    val list=androidx.compose.foundation.lazy.rememberLazyListState()
                    TitleStage(visual){if(list.firstVisibleItemIndex==0)list.firstVisibleItemScrollOffset.toFloat() else Float.MAX_VALUE/4}
                    var info by remember{mutableStateOf(false)}
                    val next=vm.recommendedEpisode()
                    val known=visual?.record?.details?.episodes.orEmpty()
                    SeasonEpisodeList(series.source+":"+series.id,vm.episodes,vm.readingEpisodes,start=vm.seriesSeason,seasonSummary=vm::liveSeriesSummary,next=next,choice=choice,list=list,onScrolled={seriesScrolled=it},
                        controls={EpisodeDisplayMenu(choice,(vm.liveSeriesSummary(vm.episodes)?.fresh ?: 0)>0,vm::acknowledgeNewEpisodes){choice=it;vm.browsePreferences.writeDisplay("episodes",it)}},
                        header={Column{Box(Modifier.helpTopic("series.hero")){SeriesHero(series,vm,visual?.record,next){info=true}};Box(Modifier.padding(horizontal=16.dp)){WatchOnStatus(series,vm)}}},seasonAction={OfflineSeasonButton(it,vm)}){
                        EpisodeCard(it,vm,choice,episodeMetadata(known,it),it.source==next?.source && it.id==next?.id){detail=it}
                    }
                    LaunchedEffect(vm.seriesOpened){info=false}
                    if(info)MediaDetailsDialog(series,vm,visibleDialog=!playbackActive){info=false}
                    detail?.let{m->EpisodeDetailDialog(m,series,vm,!playbackActive){detail=null}}
                }}
                if(showRootBars && !covered)ProcessTerminalOverlay(processes,Modifier.align(Alignment.BottomCenter))
            }
            vm.tv?.let{StreamToBar(vm,it)}
        }
    }}
    if(add || editing!=null) SourceDialog(editing,nextProviderName(vm.sources.map{it.name}),{add=false;editing=null},{source,portion->vm.saveSource(source,portion);add=false;editing=null})
    vm.problem?.let { msg -> AlertDialog(onDismissRequest=vm::dismissProblem,title={Text("StreamCore")},text={Text(msg)},confirmButton={TextButton(onClick=vm::dismissProblem){Text("OK")}}) }
    if(vm.demoVideoWanted!=null)DemoVideoDialog({vm.demoVideoDone(false)}){vm.demoVideoDone(true)}
    if(discovery.isOpen && !playbackActive && series==null && !settings.open)stateHolder.SaveableStateProvider("discovery"){
        DiscoveryScreen(vm,discovery){settings.start(it)}
    }
    if(vm.titleSearches.isNotEmpty() && !playbackActive && series==null && !settings.open)vm.titleSearches.forEachIndexed{i,search->
        val top=i==vm.titleSearches.lastIndex
        key(i,search){CompositionLocalProvider(LocalSearchLayer provides i+1){
            BackHandler(top){vm.closeTitleSearch()}
            TitleSearchLayer(search,vm,top,vm::closeTitleSearch)
        }}
    }
    LaunchedEffect(vm.profile){LiveSwipe.use(vm.getApplication(),vm.profile)}
    if(!playbackActive && vm.initialized && !KidsMode.on)LiveInvitationDialog{series->
        settings.close();timeline=false;vm.closeSeries();discovery.open(if(series)MediaKind.SERIES else MediaKind.MOVIE,DiscoveryRoute.Live)
    }
    if(!playbackActive && vm.initialized && !KidsMode.on)WatchlistArrival(vm){settings.close();timeline=false;vm.closeSeries();discovery.close()}
    if(settings.open && !playbackActive)SettingsScreen(vm,settings,canResetFilters=tab in 1..3 && series==null,resetFilters={confirmBrowseReset=true},help={settings.close();help.start(HelpBook.load(context))},tour={settings.close();replay=true}){settings.close();onProfileChanged()}
    if(confirmBrowseReset)AlertDialog(onDismissRequest={confirmBrowseReset=false},title={Text(tr("Zoekfilters herstellen?"))},text={Text(tr("Herstel de zoekfilters en sortering van de huidige bron en tab. Providerzichtbaarheid en weergave blijven behouden."))},confirmButton={TextButton(onClick={
        if(tab in 1..3){val kind=listOf(MediaKind.MOVIE,MediaKind.SERIES,MediaKind.TV)[tab-1];val source=vm.browsePreferences.source(kind).takeIf{id->vm.sources.any{it.enabled&&it.id==id}}.orEmpty();vm.browsePreferences.write(kind,source,vm.browsePreferences.read(kind,source).resetFilters())}
        refreshTab(tab);confirmBrowseReset=false
    }){Text(tr("Herstellen"))}},dismissButton={TextButton(onClick={confirmBrowseReset=false}){Text(tr("Annuleren"))}})
    if(vm.accountSwitch!=null){
        BackHandler{vm.stop()}
        Surface(Modifier.fillMaxSize(),color=androidx.compose.ui.graphics.Color.Black){Box(contentAlignment=Alignment.Center){CircularProgressIndicator()}}
    }
    if(pending!=null){
        BackHandler{vm.cancelFailover()}
        Surface(Modifier.fillMaxSize()){Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
            CircularProgressIndicator();Text(tr("Alternatieve stream controleren…"));TextButton(onClick=vm::cancelFailover){Text(tr("Annuleren"))}
        }}
    }
    if(playing!=null) {
        key(playing.source,playing.id,vm.stored) {
            Playback(playing,vm.sources.find { it.id==playing.source }?.allowHttp ?: false,vm.playerResume(playing),{ pos,dur -> vm.position(playing,pos,dur) },{ vm.stop() },vm.nextEpisode(playing)?.displayTitle(), { vm.playNext(playing) },series ?: playing,
                failoverEnabled=vm.failoverEnabled && vm.stored==null,stored=vm.stored,handoff=vm.activeHandoff,
                findAlternative={pos,dur->vm.findFailover(playing,pos,dur)},
                switchAlternative={offer->vm.beginFailover(playing,offer)},onReleased={vm.playbackReleased(playing)},onCompleted={vm.completed(playing)},originSource=vm.sources.find{it.id==playing.source},profile=vm.profile,streamTo={vm.pickTvFromPlayer(playing)}.takeUnless{KidsMode.on},
                accounts=if(vm.stored!=null || KidsMode.on)null else vm.otherAccounts(playing).takeIf{it.isNotEmpty()}?.let{{vm.accountOptions(playing)}},switchAccount={vm.switchAccount(playing,it)},notice=vm.accountNotice)
        }
    }
    if(KidsMode.on && !playbackActive)KidsScreen(vm)
    StreamToLayer(vm)
    WatchOnLayer(vm)
    vm.subtitlesFor?.let{m->SubtitlePicker(m,vm.profile){vm.subtitlesFor=null}}
    OfflineLayer(vm)
    if(arriving)TourImport(vm.counts.filter{it.kind=="MOVIE"}.sumOf{it.count},vm.counts.filter{it.kind=="SERIES"}.sumOf{it.count},vm.counts.filter{it.kind=="TV"}.sumOf{it.count})
    }
    }
}
@Composable fun Connections(vm: MainModel,edit:(Source)->Unit) {
    val active=vm.sources.filter { it.enabled }; val unique=active.distinctBy { runCatching { xtream(it)?.accountKey() }.getOrNull() ?: it.id }; val accounts=unique.mapNotNull { vm.snapshots[it.id]?.account }
    val full=accounts.size==unique.size && accounts.isNotEmpty() && accounts.all { it.active!=null && it.maximum!=null && it.maximum>0 }
    val groups=providerGroups(vm.sources)
    LazyColumn(contentPadding=PaddingValues(start=16.dp,end=16.dp,top=12.dp,bottom=100.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) { Metric(tr("Bronnen"),groups.size.toString(),Modifier.weight(1f)); Metric(if(groups.size<vm.sources.size)tr("Accounts") else tr("Ingeschakeld"),active.size.toString(),Modifier.weight(1f)); Metric(tr("Connecties"),if(full) "${accounts.sumOf { it.active ?: 0 }} / ${accounts.sumOf { it.maximum ?: 0 }}" else "—",Modifier.weight(1f)) } }
        item { Row(verticalAlignment=Alignment.CenterVertically) { Text(tr("Mijn bronnen"),style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f)); TextButton(onClick=vm::refreshAccounts,enabled=!vm.busy && !vm.importing){Text(tr("Status vernieuwen"))} } }
        if(vm.sources.isEmpty()) item { Empty(tr("Geen bronnen ingesteld"),tr("Voeg een M3U-, Xtream- of directe stream-URL toe.")) }
        if(vm.ownsDevice)item(key="addon-arrival"){AddonArrivalCard(vm.sources.isNotEmpty() && vm.sources.all(DemoProvider::matches))}
        if(vm.canManageSources && vm.sources.any{it.enabled && DemoProvider.matches(it)})item(key="demo-video"){DemoVideoCard()}
        items(groups,key={it.first().id}) { g -> if(g.size>1)ProviderCard(g,vm,edit) else SourceCard(g.first(),vm.snapshots[g.first().id],vm,edit) }
        if(vm.canManageSources && vm.sources.none(DemoProvider::matches))item(key="demo-provider"){DemoProviderCard(!vm.busy,vm::startDemo)}
    }
}
@Composable fun Metric(label:String,value:String,modifier:Modifier=Modifier) { Card(modifier) { Column(Modifier.padding(12.dp)) { Text(value,style=MaterialTheme.typography.headlineSmall); Text(label,style=MaterialTheme.typography.labelSmall,maxLines=1) } } }
/** One provider with the accounts in it. What it offers is counted once; each account below keeps its own status and menu. */
@Composable internal fun ProviderCard(accounts:List<Source>,vm:MainModel,edit:(Source)->Unit) {
    val on=accounts.filter{it.enabled}
    val status=on.map{vm.accountStatus(it.id)}
    Card(Modifier.fillMaxWidth().testTag("provider-"+accounts.first().id),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer)) { Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Icon(Icons.Default.Storage,null,tint=MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(providerHost(accounts.first()).orEmpty(),style=MaterialTheme.typography.titleMedium)
                Text(tr("Eén provider, {0} accounts",accounts.size),style=MaterialTheme.typography.bodySmall)
            }
        }
        if(on.isNotEmpty() && status.all{it?.active!=null && (it.maximum ?: 0)>0}){
            val used=status.sumOf{it?.active ?: 0};val room=status.sumOf{it?.maximum ?: 0}
            Info(tr("Tegelijk kijken"),"$used / $room")
            LinearProgressIndicator(progress={(used.toFloat()/room).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth())
        }
        for(kind in listOf("TV","MOVIE","SERIES")){
            val count=vm.counts.filter{c->c.kind==kind && on.any{it.id==c.source}}.sumOf{it.count}
            Info(when(kind){"MOVIE"->tr("Films");"SERIES"->tr("Series");else->kind},"$count")
        }
        Text(tr("Elke stream staat één keer in je catalogus. Bij het afspelen kiest StreamCore een account met plek."),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        for(s in accounts)SourceCard(s,vm.snapshots[s.id],vm,edit,inside=true)
    } }
}
@Composable fun SourceCard(s:Source,snap:Snapshot?,vm:MainModel,edit:(Source)->Unit,inside:Boolean=false) {
    var open by rememberSaveable(s.id){mutableStateOf(!inside)}
    var menu by remember { mutableStateOf(false) }; var confirm by remember { mutableStateOf(false) }; var manage by rememberSaveable { mutableStateOf(false) }; var selectSync by rememberSaveable { mutableStateOf(false) }; val a=snap?.account
    Card(Modifier.fillMaxWidth().testTag("source-"+s.id).helpTopic("connections.source"),colors=CardDefaults.cardColors(containerColor=if(inside)MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainer)) { Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) { Icon(if(inside)Icons.Default.AccountCircle else Icons.Default.Storage,null,tint=MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(s.name,style=MaterialTheme.typography.titleMedium); if(!inside)Text(runCatching { java.net.URI(s.url).host }.getOrNull().orEmpty(),style=MaterialTheme.typography.bodySmall) }; Box { IconButton(onClick={menu=true},enabled=!vm.busy && vm.canManageSources) { Icon(Icons.Default.MoreVert,null) }; DropdownMenu(expanded=menu,onDismissRequest={menu=false}) { DropdownMenuItem(text={Text(tr("Bewerken"))},enabled=!vm.syncing(s.id),onClick={menu=false;edit(s)}); DropdownMenuItem(text={Text(tr("Catalogus beheren"))},onClick={menu=false;manage=true}); DropdownMenuItem(text={Text(tr("Catalogus synchroniseren"))},onClick={menu=false;vm.sync(s)}); DropdownMenuItem(text={Text(tr("EPG synchroniseren"))},onClick={menu=false;vm.syncEpg(s)}); DropdownMenuItem(text={Text(tr("Selectief synchroniseren…"))},enabled=s.enabled&&vm.maySync(s.id),onClick={menu=false;selectSync=true}); DropdownMenuItem(text={Text(if(s.enabled) tr("Uitschakelen") else tr("Inschakelen"))},enabled=!vm.syncing(s.id),onClick={menu=false;vm.toggle(s)}); DropdownMenuItem(text={Text(tr("Verwijderen"))},enabled=!vm.syncing(s.id),onClick={menu=false;confirm=true}) } } }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text(if(!s.enabled) tr("Uitgeschakeld") else a?.status?.let(::accountStatus) ?: if((snap?.synced ?: 0L) > 0) tr("Geconfigureerd") else tr("Niet gesynchroniseerd"),color=MaterialTheme.colorScheme.primary); Text(if(runCatching{xtream(s)}.getOrNull()!=null) tr("Xtream") else s.kind.name) }
        HorizontalDivider(); Info(tr("Actief / maximaal"),if(a?.active!=null && a.maximum!=null) "${a.active} / ${a.maximum}" else tr("Onbekend"))
        if(a?.active!=null && a.maximum!=null && a.maximum>0) LinearProgressIndicator(progress={ (a.active.toFloat()/a.maximum).coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth())
        Info(tr("Verloopdatum"),displayExpiry(a?.expiry)); a?.expiry?.let { val days=(it-System.currentTimeMillis())/86400000L; Text(if(it<System.currentTimeMillis()) tr("Verlopen") else tr("{0} dagen resterend",days),style=MaterialTheme.typography.labelMedium,color=if(days<14) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) }
        if(inside)TextButton(onClick={open=!open},contentPadding=PaddingValues(0.dp)){Text(if(open)tr("Minder tonen") else tr("Meer over dit account"))}
        if(open){
        if(!a?.formats.isNullOrEmpty()) Info(tr("Streamformaten"),a!!.formats.joinToString(", ")); Info(tr("Accountstatus opgehaald"),a?.checked?.let(::dateTime) ?: tr("Onbekend"))
        for(kind in listOf("TV","MOVIE","SERIES","EPG")) {
            val committed=if(kind=="EPG") vm.guideCounts.firstOrNull{it.source==s.id}?.count ?: 0 else (vm.counts+vm.copyCounts).filter{it.source==s.id && it.kind==kind}.sumOf{it.count}
            val state=vm.progress.firstOrNull{it.source==s.id && it.kind==kind}
            val label=when(kind){"MOVIE"->tr("Films");"SERIES"->tr("Series");else->kind}
            val importing=vm.running(s.id) && state?.phase=="running"
            Info(label,if(importing) tr("{0} inlezen · {1} beschikbaar",state?.count ?: 0,committed) else "$committed")
            if(importing) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(state?.phase in listOf("failed","cancelled","interrupted")) Text(state?.message.orEmpty(),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.error)
        }
        }
        val importError=vm.progress.firstOrNull{it.source==s.id && it.kind=="IMPORT" && it.phase=="failed"}
        if(importError!=null) Text(importError.message,color=MaterialTheme.colorScheme.error)
        val failures=vm.progress.filter{it.source==s.id && it.phase=="failed" && it.kind!="EPG"}.map{it.message}
        if(vm.canManageSources && !vm.syncing(s.id) && mayTryHttp(s,failures,vm.counts.any{it.source==s.id && it.count>0}))
            TryHttpOffer(!vm.busy){s.overHttp()?.let{vm.saveSource(it)}}
        if(vm.syncing(s.id)) {
            Row(verticalAlignment=Alignment.CenterVertically){Text(if(vm.running(s.id)) tr("Synchroniseert op de achtergrond") else vm.waiting(s.id)?.waitingFor() ?: tr("In wachtrij"),Modifier.weight(1f),style=MaterialTheme.typography.labelMedium);TextButton(onClick={vm.cancel(s)},enabled=vm.canManageSources){Text(tr("Annuleren"))}}
            if(vm.waiting(s.id)?.waitsForMoment()==true)Text(tr("Je catalogus werkt gewoon door. Nu al synchroniseren kan met de knop bovenaan."),style=MaterialTheme.typography.bodySmall)
        }
        if(open)Info(tr("Laatste poging"),snap?.synced?.takeIf{it>0}?.let(::dateTime) ?: tr("Nog niet"))
        snap?.warning?.let { Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall) }
    } }
    if(manage) ProviderCatalogManager(s,vm){manage=false}
    if(selectSync) SelectiveSyncDialog(s,{selectSync=false},{selection->selectSync=false;vm.syncSelected(s,selection)})
    if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text(tr("Bron verwijderen?"))},text={Text(s.name)},confirmButton={TextButton(onClick={confirm=false;vm.delete(s)}){Text(tr("Verwijderen"))}},dismissButton={TextButton(onClick={confirm=false}){Text(tr("Annuleren"))}})
}
@Composable fun Info(label:String,value:String) { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text(label,style=MaterialTheme.typography.bodySmall,modifier=Modifier.weight(1f)); Text(value,style=MaterialTheme.typography.bodyMedium) } }
@Composable fun Empty(title:String,body:String) { Column(Modifier.fillMaxWidth().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) { Icon(Icons.Default.Inbox,null,Modifier.size(44.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant); Text(title,style=MaterialTheme.typography.titleMedium); Text(body,style=MaterialTheme.typography.bodyMedium) } }
@Composable fun SourceDialog(existing:Source?,defaultName:String,close:()->Unit,save:(Source,Boolean)->Unit) {
    var name by remember { mutableStateOf(existing?.name ?: defaultName) }; var address by remember { mutableStateOf(SourceAddress.of(existing?.url.orEmpty())) }; val url=address.full; var kind by remember { mutableStateOf(existing?.kind ?: SourceKind.AUTO) }; var user by remember { mutableStateOf(existing?.user.orEmpty()) }; var pass by remember { mutableStateOf(existing?.password.orEmpty()) }; var guide by remember { mutableStateOf(SourceAddress.of(existing?.epg.orEmpty())) }; val epg=guide.full; var allow by remember { mutableStateOf(existing?.allowHttp ?: false) }; var visible by remember { mutableStateOf(false) }; var error by remember { mutableStateOf("") }
    var portion by rememberSaveable{mutableStateOf(false)}
    // An http address is itself the permission, so the address and the checkbox can never contradict each other.
    val needsHttp=url.isNotEmpty() && !address.secure || epg.isNotEmpty() && !guide.secure; val http=allow || needsHttp
    AlertDialog(onDismissRequest=close,title={Text(if(existing==null) tr("Bron toevoegen") else tr("Bron bewerken"))},text={ Column(Modifier.heightIn(max=550.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(name,{name=it},label={Text(tr("Naam"))},singleLine=true,modifier=Modifier.fillMaxWidth()); Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) { SourceKind.entries.forEach { k -> FilterChip(selected=kind==k,onClick={kind=k},label={Text(k.name)}) } }
        SourceAddressField(tr("Server of URL"),address,{address=it},http,"source-address",if(visible) VisualTransformation.None else PasswordVisualTransformation()){IconButton(onClick={visible=!visible}){Icon(if(visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,tr("URL tonen"))}}
        val parsedLink=remember(url) { parseXtreamLink(url) }
        if(parsedLink!=null) {
            Text(tr("Xtream-gegevens herkend"),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
            TextButton(onClick={
                address=SourceAddress.of(parsedLink.base)
                user=parsedLink.user
                pass=parsedLink.password
                kind=SourceKind.XTREAM
                if(name.isBlank()) name=defaultName
            }) { Text(tr("Gebruik als Xtream-login")) }
        }
        if(kind==SourceKind.AUTO || kind==SourceKind.XTREAM) { OutlinedTextField(user,{user=it},label={Text(tr("Gebruikersnaam"))},singleLine=true,modifier=Modifier.fillMaxWidth()); OutlinedTextField(pass,{pass=it},label={Text(tr("Wachtwoord"))},singleLine=true,modifier=Modifier.fillMaxWidth(),visualTransformation=PasswordVisualTransformation()) }
        SourceAddressField(tr("EPG URL (optioneel)"),guide,{guide=it},http,"source-guide",if(visible) VisualTransformation.None else PasswordVisualTransformation())
        if(existing==null)Row(verticalAlignment=Alignment.CenterVertically){Checkbox(portion,{portion=it});Text(tr("Portioneel importeren")) }
        Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(http,{allow=it},enabled=!needsHttp,modifier=Modifier.testTag("source-allow-http")); Text(tr("Sta onversleutelde HTTP toe")) }; if(http) Text(tr("Inloggegevens kunnen onderweg leesbaar zijn."),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall); if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
    } },confirmButton={TextButton(onClick={ val candidate=Source(existing?.id ?: java.util.UUID.randomUUID().toString(),name.trim(),url.trim(),kind,user,pass,epg.trim(),http,existing?.enabled ?: true); val valid=runCatching { require(name.isNotBlank()); validateUrl(candidate.url,http); if(epg.isNotBlank()) validateUrl(epg,http); if(kind==SourceKind.XTREAM) require(xtream(candidate)!=null) }.isSuccess; if(valid) save(candidate,portion) else error=tr("Vul een naam, geldige URL en indien nodig inloggegevens in.") }) {Text(tr("Opslaan en testen"))}},dismissButton={TextButton(onClick=close){Text(tr("Annuleren"))}})
}
@Composable internal fun Catalog(vm:MainModel,kind:MediaKind,active:Boolean=true,discovery:DiscoveryNavigator?=null,initialSearch:String="",home:Int=0) {
    var searchInput by rememberSaveable(kind){mutableStateOf(initialSearch)}
    var search by remember(kind){mutableStateOf(searchInput)}
    // Typing suggests films, series and people over the page; the page itself only changes for the whole list of this tab.
    var step by rememberSaveable(kind){mutableStateOf(if(initialSearch.isBlank())SearchStep.SUGGEST else SearchStep.LIST)}
    // Where the whole list was opened from the results, back returns to them.
    var fromResults by rememberSaveable(kind){mutableStateOf(false)}
    val asked=if(step==SearchStep.LIST)searchInput else ""
    LaunchedEffect(asked){
        if(asked.isNotBlank())kotlinx.coroutines.delay(180L)
        search=asked
    }
    // Every number has its own scroll positions, so a new one starts at the top whatever the list holds by then.
    var top by rememberSaveable(kind){mutableIntStateOf(0)}
    // A view chosen while searching lasts as long as the words: without them the tab has its own view again.
    var searchMode by rememberSaveable(kind){mutableStateOf<CatalogRailMode?>(null)}
    var tvBefore by rememberSaveable(kind){mutableStateOf<TvView?>(null)}
    val results=rememberSaveable(kind,searchInput,saver=androidx.compose.foundation.lazy.LazyListState.Saver){androidx.compose.foundation.lazy.LazyListState()}
    var typing by remember(kind){mutableStateOf(false)}
    fun clearSearch(){searchInput="";search="";if(initialSearch.isBlank())step=SearchStep.SUGGEST;fromResults=false;searchMode=null;tvBefore?.let(vm::showTvView);tvBefore=null;top++}
    // A search that was opened for one title closes as a whole.
    SearchBack(searchInput,active && initialSearch.isBlank()){if(step==SearchStep.LIST && fromResults){step=SearchStep.RESULTS;fromResults=false} else clearSearch()}
    fun wholeList(){if(initialSearch.isBlank()){fromResults=step==SearchStep.RESULTS;step=SearchStep.LIST}}
    var source by remember(kind){mutableStateOf(vm.browsePreferences.source(kind))}
    // Accounts at one provider are one choice, under the name of the first one.
    val enabledSources=vm.sources.filter{it.enabled}
    val providers=providerGroups(enabledSources)
    val sources=providers.map{g->g.first().copy(name=g.accountNames())}
    val effectiveSource=source.takeIf{it.isNotBlank()}?.let{candidate->providers.firstOrNull{g->g.any{it.id==candidate}}?.first()?.id}.orEmpty()
    val ids=sourceChoice(enabledSources,effectiveSource).map{it.id}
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
    var manageGroups by remember(kind){mutableStateOf<Source?>(null)}
    var menuOpen by remember(kind,effectiveSource){mutableStateOf(false)}
    var groupsReady by remember(ids,kind){mutableStateOf(false)}
    val loadedGroups:List<BrowseGroup>? = if(!chooseGroup && !menuOpen && !(kind==MediaKind.TV && groupsReady))null else key(ids,kind,choice.sort){remember(ids,kind,choice.sort){vm.dao.browseGroups(ids,kind.name,choice.sort==BrowseSort.MANUAL)}.collectAsState(initial=null).value}
    val groups=loadedGroups.orEmpty()
    val eligibleMenu=remember(groups,choice){allowedTvGroups(groups,choice)}
    var nav by remember(kind,effectiveSource){mutableStateOf(vm.browsePreferences.readTvNavigation(effectiveSource))}
    fun updateNav(value:TvNavigation){
        nav=value;vm.browsePreferences.writeTvNavigation(effectiveSource,value)
    }
    val tv=kind==MediaKind.TV
    val guide=tv && vm.tvView==TvView.GUIDE
    val canShowRails=kind==MediaKind.MOVIE || kind==MediaKind.SERIES
    var ownMode by remember(kind){mutableStateOf(vm.browsePreferences.railMode(kind))}
    val railMode=searchMode ?: ownMode
    fun chooseMode(mode:CatalogRailMode){
        val searching=searchInput.isNotBlank()
        if(searching && step!=SearchStep.LIST)wholeList()
        // Going back to the tab's own view leaves the size of its covers alone.
        if(mode==CatalogRailMode.FLAT && railMode!=mode && !(searching && ownMode==mode))update(vm.browsePreferences.flatChoice(choice))
        if(searching)searchMode=mode.takeIf{it!=ownMode}
        else{searchMode=null;ownMode=mode;vm.browsePreferences.setRailMode(kind,mode)}
    }
    fun chooseTvView(view:TvView){
        if(searchInput.isNotBlank()){if(step!=SearchStep.LIST)wholeList();if(tvBefore==null)tvBefore=vm.tvView}
        vm.showTvView(view)
    }
    var genreRules by remember(kind){mutableStateOf(vm.browsePreferences.genreRules())}
    var editGenres by remember(kind){mutableStateOf(false)}
    var channelRules by remember(kind){mutableStateOf(vm.browsePreferences.channelRules())}
    var editChannels by remember(kind){mutableStateOf(false)}
    var railRetry by remember(kind){mutableIntStateOf(0)}
    var manageRails by remember(kind){mutableStateOf(false)}
    var railLayout by remember(kind,railMode){mutableStateOf(vm.browsePreferences.railLayout(kind,railMode))}
    var external by rememberSaveable(kind){mutableStateOf<String?>(null)}
    val railHolder=androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    LaunchedEffect(active){if(active){genreRules=vm.browsePreferences.genreRules();channelRules=vm.browsePreferences.channelRules()}}
    val showRails=canShowRails && railMode!=CatalogRailMode.FLAT
    BackHandler(active && tv && menuOpen){menuOpen=false}
    val currentNav=if(tv && loadedGroups!=null)nav.reconcile(eligibleMenu) else nav
    LaunchedEffect(tv,loadedGroups,eligibleMenu,currentNav){
        if(tv && loadedGroups!=null && currentNav!=nav)updateNav(currentNav)
    }
    val navCountry=currentNav.country.takeIf{tv}
    val navCategory=currentNav.category.takeIf{tv}
    val listState=rememberListFrom(top)
    val gridState=rememberGridFrom(top)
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
    val aliases=rememberSearchAliasKeys(vm,ids,kind.name,search)
    val watchMode=if(kind==MediaKind.MOVIE && vm.historyEnabled)vm.movieWatchFilter else 0
    val generations by remember(vm.dao,watchMode){if(watchMode==0)flowOf(emptyList()) else vm.dao.identityGenerations()}.collectAsState(initial=emptyList())
    val session by IdentityPublication.session.collectAsState()
    val watchPublication by IdentityPublication.scopedChanges.collectAsState()
    var watchTokens by remember(watchMode,ids,vm.profile,vm.bundleEnabled){mutableStateOf<String?>(if(watchMode==0)"" else null)}
    LaunchedEffect(watchMode,vm.watchProgress,vm.sources,generations,vm.profile,vm.bundleEnabled,session,watchPublication){
        if(watchMode!=0)try{watchTokens=vm.seenTokens(vm.watchProgress.values.toList())}catch(e:CancellationException){throw e}catch(_:Exception){/* keep last valid filter tokens; never broaden eligibility */}
    }
    val watchLoading=watchMode!=0 && watchTokens==null
    val resolvedTokens=watchTokens.orEmpty()
    val seamless=vm.bundleEnabled && (kind==MediaKind.MOVIE || kind==MediaKind.SERIES)
    val sourceScope=remember(vm.sources){bundleScope(vm.sources)}
    // Display density/layout must not recreate the physical pager or reset membership/count state.
    val queryChoice=choice.copy(layout=CatalogLayout.LIST,density=CardDensity.NORMAL)
    val browseScope=remember(ids,kind,queryChoice,search,after,before,keys,watchMode,resolvedTokens,vm.profile,aliases){CatalogBrowseScope(ids,kind,queryChoice,search,after,before,keys,watchMode,resolvedTokens,vm.profile,aliases)}
    val railLoad=if(canShowRails)key(railRetry){rememberCatalogRails(vm,browseScope,session,sourceScope,seamless,genreRules,channelRules,
        active && showRails && !watchLoading && !filterState.loading && !filterState.failed)} else RailLoad()
    // One snapshot for the rails and for managing them: the order is never saved without the collections in it.
    val managedCollections=if(canShowRails && showRails)rememberCollectionRails(vm,railLoad.index,kind,search,includeEmpty=true).filter{it.collection?.visible==true} else emptyList()
    val allSeries=rememberFilmSeries(vm,canShowRails && showRails && kind==MediaKind.MOVIE && discovery!=null)
    val seriesRail=remember(allSeries,search){allSeries?.let{seriesRail(it,search)}}
    val collectionRails=remember(managedCollections,seriesRail){managedCollections.filter{it.entries.isNotEmpty()}+listOfNotNull(seriesRail)}
    LaunchedEffect(railLoad.index,browseScope){if(active)railLoad.index?.let{vm.shelves.keys.retainAll(setOf(kind));vm.shelves[kind]=CatalogShelf(browseScope,it)}}
    var opened by remember(kind){mutableStateOf<Pair<Media,Boolean>?>(null)}
    val request=remember(browseScope){browseScope.request()}
    var returnAnchor by remember(request){mutableStateOf<CatalogReturnAnchor?>(null)}
    var restorePending by remember(request){mutableStateOf(false)}
    var physicalReady by remember(request,navCountry,navCategory){mutableStateOf(false)}
    val count by remember(browseScope,navCountry,navCategory,seamless,active,physicalReady,showRails){
        if(seamless || showRails || !active || !physicalReady)flowOf(0) else vm.dao.resultCount(ids,kind.name,choice.group,search,choice.favorites,excluded,choice.groupRegion,effectiveYearFrom,effectiveYearTo,after,before,metadataKeys=keys,navCountry=navCountry,navCategory=navCategory,watchMode=watchMode,watchTokens=resolvedTokens,profile=vm.profile.id,searchAliasKeys=aliases).sampledCatalogSnapshot(15000L)
    }.collectAsState(initial=0)
    // One retained, bounded baseline and search pager per category, scoped to exact filters/profile.
    // Rails read their own rows; a page that nobody sees would only keep them waiting.
    val page=remember(browseScope,navCountry,navCategory,showRails){if(showRails)emptyFlow() else vm.catalogPage(browseScope,navCountry,navCategory)}
    val media=page.collectAsLazyPagingItems()
    // Paging initially exposes NotLoading before its first request starts.
    LaunchedEffect(media,active,ids){
        physicalReady=false
        if(!active || ids.isEmpty() || showRails){physicalReady=true;return@LaunchedEffect}
        snapshotFlow{media.itemCount to media.loadState.refresh}.collectLatest{(count,refresh)->
            if(count>0 || refresh is LoadState.Error){physicalReady=true}
            else if(refresh is LoadState.Loading){physicalReady=false}
            else{kotlinx.coroutines.delay(800);physicalReady=true}
        }
    }
    LaunchedEffect(physicalReady){if(physicalReady)groupsReady=true}
    val firstPageLoading=active && !showRails && ids.isNotEmpty() && media.itemCount==0 && (!physicalReady || media.loadState.refresh is LoadState.Loading)
    val browseGate=remember(media){Any()}
    DisposableEffect(browseGate,firstPageLoading){
        IdentityBackground.setBrowseGate(browseGate,firstPageLoading)
        onDispose{IdentityBackground.clearBrowseGate(browseGate)}
    }
    val projection=if(seamless && !showRails)rememberSeamlessProjection(media,vm.dao,browseScope,session,sourceScope,listState,gridState,choice.layout,choice.density==CardDensity.LARGE,enabled=true,changes=vm.engine.db.changes,identity=vm.engine.db.identityIndex()).takeIf{it.isNotEmpty()} else null
    val seamlessCount=rememberSeamlessCount(vm.dao,browseScope,session,sourceScope,active && !showRails && seamless && physicalReady && media.itemCount>0 && !firstPageLoading && !watchLoading && !filterState.loading && !filterState.failed,{listState.isScrollInProgress || gridState.isScrollInProgress},vm.engine.db.changes)
    val suggesting=step!=SearchStep.LIST && searchable(searchInput)
    fun openDetails(item:Media,compact:Boolean){
        if(seamless && !showRails){
            val grid=choice.layout==CatalogLayout.GRID
            val index=if(grid)gridState.firstVisibleItemIndex else listState.firstVisibleItemIndex
            val offset=if(grid)gridState.firstVisibleItemScrollOffset else listState.firstVisibleItemScrollOffset
            val key=if(grid)gridState.layoutInfo.visibleItemsInfo.firstOrNull{it.index==index}?.key as? String
                else listState.layoutInfo.visibleItemsInfo.firstOrNull{it.index==index}?.key as? String
            returnAnchor=CatalogReturnAnchor(key,index,offset,choice.layout,projection.orEmpty())
        }
        restorePending=false;opened=item to compact
    }
    val railPosters=remember(request,railMode){PosterShelf()}
    VisibleCardEnrichment(active=active && !suggesting && (if(showRails)railLoad.index!=null else physicalReady) && !vm.busy && !vm.importing && !filterState.loading && !filterState.failed &&
        kind in setOf(MediaKind.MOVIE,MediaKind.SERIES),
        media=media,projection=projection,grid=gridState,sources=ids,list=if(choice.layout==CatalogLayout.LIST)listState else null,paused=opened!=null,railCandidates=if(showRails)railPosters::visible else null,railAhead=railPosters::ahead,further=vm::catalogAfter)
    if(seamless && !showRails && active && opened==null && !restorePending)SeamlessAnchors(projection.orEmpty(),listState,gridState,choice.layout)
    // The same way back as from the details: the title that was in view, whatever number it has while bundles are read again.
    val left=rememberLeftAt(top){if(showRails)null else if(choice.layout==CatalogLayout.GRID)gridState.leftAt() else listState.leftAt()}
    LaunchedEffect(left){if(left!=null && !showRails){returnAnchor=CatalogReturnAnchor(left.key,left.index,left.offset,choice.layout,emptyList());restorePending=true}}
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
    if(canShowRails && !showRails)AmbientStage(active,first={
        val index=if(choice.layout==CatalogLayout.GRID)gridState.firstVisibleItemIndex else listState.firstVisibleItemIndex
        peekPresented(media,projection,index)
    },scrolling={listState.isScrollInProgress || gridState.isScrollInProgress})
    val focus=LocalFocusManager.current
    val arrivedAt=remember{home}
    LaunchedEffect(home){
        if(home==arrivedAt)return@LaunchedEffect
        focus.clearFocus();clearSearch()
        source=vm.browsePreferences.source(kind);choice=vm.browsePreferences.read(kind,source);nav=vm.browsePreferences.readTvNavigation(source)
        ownMode=vm.browsePreferences.railMode(kind);menuOpen=false;chooseGroup=false
    }
    val guideTime=if(guide)rememberGuideTime(home) else null
    // Rails run edge to edge; everything else keeps the regular margin.
    val margin=Modifier.padding(horizontal=16.dp)
    val emptyText=if(initialSearch.isNotBlank() && search==initialSearch)tr("'{0}' staat niet in je catalogus. Controleer de filters of pas de zoektekst aan.",search) else tr("Synchroniseer je bronnen of wijzig de filters.")
    Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Column(margin,verticalArrangement=Arrangement.spacedBy(8.dp)){
        CatalogSearchPanel(searchInput,{if(it.isEmpty())clearSearch() else{if(it!=searchInput && initialSearch.isBlank()){step=SearchStep.SUGGEST;fromResults=false};searchInput=it}},tr("Zoeken"),sources,effectiveSource,::selectSource,
            fresh=home,favorites=choice.favorites,onFavorites={update(choice.copy(favorites=it))},
            additionalSummary=catalogFilterSummary(choice),endAction=if(canShowRails)({CatalogRailToggle(railMode,::chooseMode,{editGenres=true},{editChannels=true},if(showRails)({manageRails=true}) else null)}) else if(tv)({TvViewToggle(vm.tvView,::chooseTvView,sources.filter{effectiveSource.isBlank() || it.id==effectiveSource}.takeIf{vm.canManageSources}.orEmpty()){manageGroups=it}}) else null,
            onSubmit={if(step==SearchStep.SUGGEST)step=SearchStep.RESULTS},onNarrow={if(step!=SearchStep.LIST)wholeList()},onTyping={typing=it}){
            CatalogGroupSortControls(choice,onGroup={chooseGroup=true},onSort={update(choice.copy(sort=it))},ranked=canShowRails)
            AdvancedCatalogFilters(kind,choice,::update)
            if(kind==MediaKind.MOVIE || kind==MediaKind.SERIES) MetadataFilterControls(choice.metadata){update(choice.copy(metadata=it))}
            if(kind==MediaKind.MOVIE && vm.historyEnabled)Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){listOf(tr("Alle"),tr("Bekeken"),tr("Onbekeken")).forEachIndexed{i,label->FilterChip(selected=watchMode==i,onClick={vm.setMovieWatchFilter(i)},label={Text(label)})}}
        }
        }
        Box(Modifier.weight(1f)){
        Column(Modifier.fillMaxSize().then(if(suggesting)Modifier.clearAndSetSemantics{} else Modifier),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Column(margin,verticalArrangement=Arrangement.spacedBy(8.dp)){
        val countLabel=if(seamless){
            if(watchLoading || filterState.loading || filterState.failed)tr("Aantal onbekend")
            else if(physicalReady && media.itemCount==0 && media.loadState.refresh is LoadState.NotLoading)"0 "+if(kind==MediaKind.MOVIE)"films" else "series"
            else if(seamlessCount!=null)"$seamlessCount "+if(kind==MediaKind.MOVIE)"films" else "series"
            else tr("Aantal wordt bepaald…")
        }else null
        if(!showRails && !guide)CatalogDisplayControls(choice,if(watchLoading || filterState.loading || filterState.failed)0 else count,menuOpen=menuOpen,onMenu=if(tv)({menuOpen=!menuOpen}) else null,countLabel=countLabel,update=::update)
        if(guideTime!=null)GuideDays(guideTime){FilterChip(menuOpen,{menuOpen=!menuOpen},{Text(tr("Menu"))})}
        if(tv && navCountry!=null)Text(countryLabel(navCountry)+(navCategory?.let{" · "+tvGroupLabel(it)} ?: ""),style=MaterialTheme.typography.labelSmall)
        }
        Row(Modifier.weight(1f).fillMaxWidth().then(if(showRails)Modifier else margin),horizontalArrangement=Arrangement.spacedBy(if(tv&&menuOpen)8.dp else 0.dp)){
            if(tv && menuOpen && loadedGroups==null)Box(Modifier.weight(0.43f).fillMaxHeight()){LinearProgressIndicator(Modifier.fillMaxWidth())}
            if(tv && menuOpen && loadedGroups!=null)TvNavigationMenu(eligibleMenu,currentNav,::updateNav,{key,index,offset->
                updateNav(nav.copy(anchorKey=key,anchorIndex=index,anchorOffset=offset))
            },Modifier.weight(0.43f).fillMaxHeight())
            Box(Modifier.weight(if(tv&&menuOpen)0.57f else 1f).fillMaxHeight().then(if(tv)Modifier.nestedScroll(closeOnScroll) else Modifier)){
        when {
            guideTime!=null -> GuideRows(vm,guideTime,browseScope,navCountry,navCategory,active)
            watchLoading || filterState.loading -> CatalogLoadingSkeleton(choice.layout,if(tv&&menuOpen)CardDensity.LARGE else choice.density,kind)
            filterState.failed -> TextButton(onClick={filterRetry++}){Text(tr("Metadatafilters laden mislukt · opnieuw proberen"))}
            showRails -> CompositionLocalProvider(LocalPosterShelf provides railPosters){CatalogRailContent(railLoad,railMode,vm,browseScope,::openDetails,{railRetry++},railHolder,active && !suggesting,paused=opened!=null || external!=null || manageRails,
                collections=collectionRails,layout=railLayout,openRail=discovery?.let{d->{rail->vm.entryActions.cancel();d.open(kind,if(rail.key==SERIES_RAIL)DiscoveryRoute.SeriesOverview else DiscoveryRoute.Rail(rail.key))}},
                swipeRail=discovery?.let{d->{rail->vm.entryActions.cancel();d.open(kind,DiscoveryRoute.SwipeSetup(listOf(rail.key),true))}},openExternal={external=it},openSeries={vm.entryActions.cancel();discovery?.open(kind,DiscoveryRoute.Series(it))},emptyText=emptyText,top=top)}
            else -> CatalogRefreshFrame(media.itemCount,if(firstPageLoading && media.itemCount==0 && media.loadState.refresh !is LoadState.Error)LoadState.Loading else media.loadState.refresh,true,{media.retry()},empty={Empty(tr("Geen resultaten"),if(filters.active())tr("Alleen bekende, goedgekeurde metadata in de gekozen taal telt mee. Wijzig of wis de metadatafilters.") else emptyText)},loading={CatalogLoadingSkeleton(choice.layout,if(tv&&menuOpen)CardDensity.LARGE else choice.density,kind)}){
                if(choice.layout==CatalogLayout.GRID)CatalogGrid(media,if(tv&&menuOpen)CardDensity.LARGE else choice.density,vm,browseScope,::openDetails,gridState,projection)
                else {
                LaunchedEffect(media,listState,vm.identityEnabled,projection){
                    if(vm.identityEnabled)snapshotFlow{
                        vm.identityEpoch to listState.layoutInfo.visibleItemsInfo.mapNotNull{i->
                            peekPresented(media,projection,i.index)
                        }
                    }.collectLatest{(_,visible)->kotlinx.coroutines.delay(SCREEN_REST);vm.identityRunner.show(listState,visible)}
                }
                DisposableEffect(listState){onDispose{vm.identityRunner.hide(listState)}}
                LazyColumn(state=listState,verticalArrangement=Arrangement.spacedBy(6.dp),contentPadding=PaddingValues(bottom=16.dp)){
                    items(projection?.size ?: media.itemCount,key=if(projection==null)media.itemKey{it.catalogKey()} else {i:Int->projection[i].media.catalogKey()}){i->presentedItem(media,projection,i)?.let{item->
                        Column((if(projection==null)Modifier else quietly()).joined(item.catalogKey(),item.variantCount)){
                        if(choice.density==CardDensity.LARGE && item.hasDetails()){
                            MediaGridCard(item,vm.sources.find{it.id==item.source},vm.isFavorite(item),vm.resumePosition(item),
                                play={vm.play(item)},favorite={vm.favorite(item)},vm=vm,scope=browseScope,openDetails=::openDetails,expanded=true)
                        }else MediaRow(item,vm,showArtwork=true,scope=browseScope,openDetails=::openDetails,compact=tv&&menuOpen,large=choice.density==CardDensity.LARGE)
                        projection?.getOrNull(i)?.suggestions?.let{AttachedMatchSuggestions(it,vm){openDetails(item,false)}}
                        }
                    }}
                    if(media.loadState.append is LoadState.Loading) item{LinearProgressIndicator(Modifier.fillMaxWidth())}
                    if(media.loadState.append is LoadState.Error) item{TextButton(onClick={media.retry()}){Text(tr("Opnieuw proberen"))}}
                }
                }
            }
        }
    }
    }
    }
    if(suggesting)SearchOver(vm,searchInput,kind,step,active,results,
        submit={focus.clearFocus();step=SearchStep.RESULTS},whole={focus.clearFocus();wholeList();if(it==SearchKind.PROGRAMME)chooseTvView(TvView.GUIDE) else if(it==SearchKind.CHANNEL)chooseTvView(TvView.CHANNELS)})
    }
    }
    if(active && editChannels)ChannelRailEditor(vm,kind,ids,channelRules,{channelRules=it;vm.browsePreferences.writeChannelRules(it)},{editChannels=false})
    if(active && editGenres)GenreRailEditor(genreRules,{genreRules=it;vm.browsePreferences.writeGenreRules(it)},{editGenres=false})
    if(active && chooseGroup) RegionGroupPicker(groups,choice,::update,{chooseGroup=false})
    if(active)manageGroups?.let{ProviderCatalogManager(it,vm){manageGroups=null}}
    external?.let{ref->ExternalTitleDialog(ref,vm,active,openMedia={external=null;opened=it to false}){external=null}}
    if(active && manageRails && discovery!=null)RailManager(vm,kind,railMode,(if(railMode==CatalogRailMode.GENRE)railLoad.index?.genres else railLoad.index?.channels).orEmpty()+managedCollections+listOfNotNull(seriesRail),
        railLoad.index?.usual.orEmpty(),railLayout,{railLayout=it;vm.browsePreferences.writeRailLayout(kind,railMode,it)},addList={manageRails=false;discovery.open(kind,DiscoveryRoute.Lists)},
        addOwn={manageRails=false;discovery.open(kind,DiscoveryRoute.Edit(null))},edit={manageRails=false;discovery.open(kind,DiscoveryRoute.Edit(it.id))},
        editLocal={manageRails=false;if(railMode==CatalogRailMode.GENRE)editGenres=true else editChannels=true}){manageRails=false}
    opened?.let{(item,compact)->MediaDetailsDialog(item,vm,browseScope,compact,visibleDialog=active || vm.titleSearches.size>LocalSearchLayer.current){opened=null;restorePending=returnAnchor!=null}}
}
@OptIn(ExperimentalFoundationApi::class)
@Composable fun MediaRow(m:Media,vm:MainModel,showArtwork:Boolean=false,scope:CatalogBrowseScope?=null,openDetails:((Media,Boolean)->Unit)?=null,compact:Boolean=false,large:Boolean=false,playOverride:(()->Unit)?=null,compactActions:Boolean=false,badge:@Composable ()->Unit={}) { val favorite=vm.isFavorite(m); val current by remember(m.source,m.epgId,m.kind){if(m.kind==MediaKind.TV && m.epgId.isNotBlank()) vm.dao.current(m.source,m.epgId,System.currentTimeMillis()) else flowOf(null)}.collectAsState(initial=null)
    var metadata by remember(m.id,m.source){mutableStateOf(false)}
    var chooserOnly by remember(m.id,m.source){mutableStateOf(false)}
    val visual=if(showArtwork)rememberMetadataVisual(m) else null
    val cardText=rememberMetadataCardText(m,visual?.record)
    fun details(compact:Boolean){vm.entryActions.cancel();if(openDetails!=null)openDetails(m,compact) else {chooserOnly=compact;metadata=true}}
    val action=Modifier.catalogEntryAction(m,vm,scope,{details(false)},play={if(playOverride!=null)playOverride() else vm.play(m)})
    if(metadata) MediaDetailsDialog(m,vm,scope,chooserOnly){metadata=false}
    if(compact && m.kind==MediaKind.TV){
        Card(Modifier.helpTopic(if(m.kind==MediaKind.TV)"card.channel" else "card").fillMaxWidth().then(action)){
            Row(Modifier.padding(6.dp),verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    Text(cardText.title,maxLines=3,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodyMedium)
                    Text(m.group,style=MaterialTheme.typography.labelSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
                LibraryBookmark(m,vm)
                IconButton(onClick={vm.favorite(m)}){Icon(if(favorite)Icons.Default.Star else Icons.Default.StarBorder,tr("Favoriet"))}
            }
        }
        return
    }
    Card(Modifier.helpTopic(if(m.kind==MediaKind.TV)"card.channel" else "card").fillMaxWidth().animateContentSize(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer.copy(alpha=.78f))){
        Row(Modifier.padding(6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
            Row(Modifier.weight(1f).then(action),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            if(showArtwork)PosterWithProgress(Modifier.width(if(large)100.dp else 52.dp).height(if(m.kind==MediaKind.TV)if(large)60.dp else 42.dp else if(large)150.dp else 78.dp),vm.progressFraction(m)){art->
                MetadataCardArtwork(m,vm.sources.find{it.id==m.source},visual,art)
            }else Icon(when(m.kind){MediaKind.TV->Icons.Default.LiveTv;MediaKind.SERIES->Icons.Default.VideoLibrary;else->Icons.Default.Movie},null,Modifier.size(32.dp),tint=MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                Text(cardText.title,maxLines=if(large)3 else 2,overflow=TextOverflow.Ellipsis)
                if(m.kind==MediaKind.MOVIE || m.kind==MediaKind.SERIES)MetadataCardDetails(cardText)
                badge()
                if(m.variantCount>1)Text(variantSummary(m,large),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                if(m.kind==MediaKind.EPISODE)Text("S${m.season} · A${m.episode}",style=MaterialTheme.typography.labelSmall)
                if(large)m.description.takeIf{it.isNotBlank()}?.let{Text(it,maxLines=3,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall)}
                current?.let{Text(stripMediaTitleTags(it.title),style=MaterialTheme.typography.labelMedium)}
                if(!showArtwork)vm.progressFraction(m)?.let{WatchProgressBar(it)}
                if(vm.seen(m))Text(tr("Bekeken"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                if(vm.isFreshEpisode(m))Text(tr("Nieuw beschikbaar"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                vm.seriesSummary(m)?.let{SeriesProgressLabel(it,lastObserved=true)}
            }
            }
            if(!large || compactActions)MediaOverflow(m,vm,play={if(playOverride!=null)playOverride() else vm.play(m)},details={details(false)})
            else Column(Modifier.width(48.dp),horizontalAlignment=Alignment.CenterHorizontally){
                LibraryBookmark(m,vm)
                IconButton(onClick={vm.favorite(m)}){Icon(if(favorite)Icons.Default.Star else Icons.Default.StarBorder,tr("Favoriet"),Modifier.size(20.dp))}
                if(m.hasDetails())DetailsButton{details(false)} else IconButton(onClick={if(playOverride!=null)playOverride() else vm.play(m)}){Icon(Icons.Default.PlayArrow,tr("Afspelen"))}
                if(m.kind==MediaKind.EPISODE && vm.historyEnabled && vm.seriesIntelligenceEnabled)IconButton(onClick={vm.editWatch(m,if(vm.seen(m))WatchEdit.UNSEEN else WatchEdit.SEEN)}){Icon(if(vm.seen(m))Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,if(vm.seen(m))tr("Markeer niet bekeken") else tr("Markeer bekeken"))}
            }
        }
    }
}
internal fun dateTime(t:Long)=Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd-MM HH:mm"))
