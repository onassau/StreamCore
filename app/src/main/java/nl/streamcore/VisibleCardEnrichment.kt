package nl.streamcore

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.LazyListState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.paging.compose.LazyPagingItems
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import nl.streamcore.ipc.MetadataWire as W

/** Every card that a screen full of rails can show, also on a tablet. */
private const val RAIL_WINDOW=40
/** A bounded opt-in, foreground-only visible-card worker. Never scans the catalog or prompts for ambiguous matches. */
@Composable internal fun VisibleCardEnrichment(active:Boolean,media:LazyPagingItems<Media>?,projection:List<PresentedCard>?,
    grid:LazyGridState,sources:List<String>,list:LazyListState?=null,paused:Boolean=false,railCandidates:(()->List<Media>)?=null){
    val context=LocalContext.current.applicationContext
    val revision by MetadataPreferences.changes.collectAsState()
    val prefs=remember(context){MetadataPreferences(context)}
    val enabled=remember(revision){prefs.visibleAutomatic()}
    val language=remember(revision){prefs.language()}
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val latestProjection by rememberUpdatedState(projection)
    val latestRails by rememberUpdatedState(railCandidates)
    DisposableEffect(media){onDispose{ProcessQueueState.viewport(0,0);ProcessQueueState.viewportActive(null)}}
    val pausedLevels by PriorityExecution.paused.collectAsState()
    val executionPaused by ProcessTrace.executionPaused.collectAsState()
    LaunchedEffect(active,enabled,language,revision,media,grid,list,sources,lifecycle,paused,pausedLevels,executionPaused,railCandidates!=null){
        if(!active || !enabled){ProcessQueueState.viewport(0,0);return@LaunchedEffect}
        if(paused || executionPaused)return@LaunchedEffect
        val choice=try{withContext(Dispatchers.IO){ExtensionPreference(context).read()}}
        catch(e:CancellationException){throw e}catch(_:Exception){return@LaunchedEffect} ?: return@LaunchedEffect
        val cache=try{withContext(Dispatchers.IO){MetadataCache(MetadataCacheDb.get(context),Store(context).catalogCrypto(),CatalogDb.open(context))}}
        catch(e:CancellationException){throw e}catch(_:Exception){return@LaunchedEffect}
        val attempts=linkedMapOf<String,Long>()
        fun rememberAttempt(key:String,now:Long){
            attempts[key]=now+300_000L
            while(attempts.size>256)attempts.remove(attempts.keys.first())
        }
        var pausedUntil=0L
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED){
            snapshotFlow{
                val rails=latestRails
                if(rails!=null)rails().filter{it.source in sources}.distinctBy{metadataCacheKey(it,language)}.take(RAIL_WINDOW).map{1 to it}
                else if(list?.isScrollInProgress ?: grid.isScrollInProgress)emptyList<Pair<Int,Media>>()
                else if(media==null)emptyList()
                else (list?.layoutInfo?.visibleItemsInfo?.map{it.index to it.key}
                    ?: grid.layoutInfo.visibleItemsInfo.map{it.index to it.key}).mapNotNull{(index,key)->
                    val candidate=peekPresented(media,latestProjection,index)
                    candidate?.takeIf{it.source in sources && it.catalogKey()==key}
                }.let{current->
                    val last=(list?.layoutInfo?.visibleItemsInfo?.maxOfOrNull{it.index}
                        ?: grid.layoutInfo.visibleItemsInfo.maxOfOrNull{it.index}) ?: -1
                    if(current.isEmpty())emptyList() else current.map{1 to it}+(last+1..last+50).mapNotNull{index->
                        peekPresented(media,latestProjection,index)?.takeIf{it.source in sources}?.let{2 to it}
                    }
                }.distinctBy{metadataCacheKey(it.second,language)}.take(62)
            }.distinctUntilChangedBy{items->items.map{it.first to metadataCacheKey(it.second,language)}}.collectLatest{viewport->
                val visible=viewport
                if(visible.isEmpty()){ProcessQueueState.viewport(0,0);ProcessTrace.plan("viewport",emptyList());return@collectLatest}
                delay(450)
                var passes=0
                while(isActive && passes++<2){
                try{
                val outstanding=withContext(Dispatchers.IO){
                    val learned=TitleRulePreferences(context).read();val checks=MetadataCacheDb.get(context)
                    visible.filter{(_,m)->
                        cache.readState(metadataCacheKey(m,language))?.stale!=false &&
                            !RecentMetadataChecks.recent(checks,RecentMetadataChecks.keys(context,m,choice,language,sources,learned))
                    }
                }
                val remaining=outstanding.groupingBy{it.first}.eachCount().toMutableMap()
                ProcessQueueState.viewport(remaining[1] ?: 0,remaining[2] ?: 0)
                val planned=outstanding.toMutableList()
                ProcessTrace.plan("viewport",planned.map{ProcessTrace.media(it.second,"P"+it.first,language)})
                for((priority,m) in outstanding){
                    try{
                    ensureActive()
                    if(!PriorityExecution.enabled(priority))continue
                    while(!PriorityExecution.allowed(priority)){delay(100)}
                    val now=android.os.SystemClock.elapsedRealtime()
                    if(now<pausedUntil)break
                    val key=metadataCacheKey(m,language)
                    if((attempts[key] ?: 0L)>now)continue
                    val learned=TitleRulePreferences(context).read()
                    val query=presentationMetadataQuery(m,language,learned)
                    if(!query.valid() || m.identity().conflict || m.presentationIdentity(learned).conflict)continue
                    val cached=try{withContext(Dispatchers.IO){cache.readState(key) to cache.match(key)}}
                    catch(e:CancellationException){throw e}catch(_:Exception){continue}
                    if(cached.first?.stale==false || (cached.first!=null && cached.second==null))continue
                    val remembered=cached.second
                    if(remembered==null && requiresTitleReview(m,learned) && !allowsAutomaticVisualMetadata(m,learned))continue
                    if(remembered!=null && (!remembered.trusted(choice) || remembered.sourceYear!=m.identity().year))continue
                    val checkKeys=withContext(Dispatchers.IO){RecentMetadataChecks.keys(context,m,choice,language,sources,learned)}
                    if(withContext(Dispatchers.IO){RecentMetadataChecks.recent(MetadataCacheDb.get(context),checkKeys)})continue
                    val gateKey=key+":"+choice.component.flattenToString()+":"+choice.fingerprint
                    if(DetailLookupGate.blocked(gateKey))continue
                    while(PriorityExecution.enabled(priority)){
                    val completed=PriorityExecution.run(priority) execution@{
                    val trace=ProcessTrace.begin(ProcessTrace.media(m,"P"+priority,language),tr("Wacht op metadata-mutex"))
                    var locked=false
                    var outcome=TraceResult.CANCELLED
                    var reason=tr("Geannuleerd of gewijzigd")
                    val connection=MetadataServiceClient(context,choice,trace)
                    try{
                        IdentityBackground.visibleDemand=true
                        DetailLookupGate.mutex.lock(priority);locked=true
                        if(DetailLookupGate.blocked(gateKey))return@execution true
                        if(withContext(Dispatchers.IO){RecentMetadataChecks.recent(MetadataCacheDb.get(context),checkKeys)})return@execution true
                        ProcessQueueState.viewportActive(priority)
                        ProcessTrace.phase(trace,tr("Lokale cache controleren"))
                        // Another lookup or a human may have completed while we waited.
                        if(withContext(Dispatchers.IO){cache.readState(key) to cache.match(key)}!=cached)return@execution true
                        val db=withContext(Dispatchers.IO){CatalogDb.open(context)}
                        val crypto=withContext(Dispatchers.IO){Store(context).catalogCrypto()}
                        val sourceRow=withContext(Dispatchers.IO){db.catalog().playableRow(m.source,m.kind.name,m.id)}
                            ?: return@execution true
                        if(withContext(Dispatchers.IO){posterLocator(crypto,crypto.media(sourceRow))!=posterLocator(crypto,m)})return@execution true
                        ProcessTrace.phase(trace,tr("Companion verbinden / status"))
                        connection.connect();connection.status()
                        ProcessTrace.phase(trace,tr("Zoeken of vernieuwen"))
                        var origin=remembered?.origin ?: "AUTO_TITLE"
                        var proof:List<PosterFingerprint>?=null
                        var noCandidates=false
                        val record=if(remembered!=null){
                            val refreshed=connection.refresh(remembered,language)
                            val retained=cached.first?.record?.takeIf{it.externalId==remembered.externalId && it.provider==remembered.provider && it.kind==remembered.kind && (remembered.year==null || it.year==remembered.year)}
                            refreshed.copy(posterBase64=refreshed.posterBase64 ?: retained?.posterBase64,
                                details=refreshed.details?.let{it.copy(backdropBase64=it.backdropBase64 ?: retained?.details?.backdropBase64)} ?: retained?.details)
                        }else{
                            val (result,ranked)=searchRankedMetadata(query,connection::search)
                            noCandidates=ranked.choices.isEmpty()
                            val match=automaticTextMetadataMatch(m,learned,query,ranked) ?: run{
                                if(ResourcePreferences(context).posterMode()!=PosterMatching.AUTO ||
                                    !allowsAutomaticVisualMetadata(m,learned) || ranked.choices.isEmpty())null
                                else {
                                    val references=withContext(Dispatchers.IO){
                                        var refs=confirmedPosterReferences(context,db,crypto,m,sources)
                                        if(refs.isEmpty()){
                                            val source=Store(context).sources().find{it.id==m.source && it.enabled}
                                            if(source!=null)withTimeoutOrNull(12_000L){PosterEvidence.ensure(context,m,source,1)}
                                            refs=confirmedPosterReferences(context,db,crypto,m,sources)
                                        }
                                        refs
                                    }
                                    if(references.isEmpty()){null} else {
                                        val posters=collectCandidatePosters(connection,result,ranked.choices)
                                        rankPosterMatches(query,ranked.choices,references,posters.images,posters.complete,
                                            requireFullPoster=requiresTitleReview(m,learned)).automatic?.also{
                                            origin="AUTO_VISUAL";proof=references
                                        }
                                    }
                                }
                            }
                            if(match==null)null else connection.details(result,match)
                        }
                        ensureActive()
                        if(record!=null)withContext(Dispatchers.IO){
                            val proofRevision=IdentityPublication.scopedChanges.value
                            if(proof!=null && confirmedPosterReferences(context,db,crypto,m,sources)!=proof)return@withContext
                            cache.save(key,record,identity=MetadataFilterIdentity.from(m),language=language,
                                match=RememberedMetadataMatch.from(choice,record,m.identity().year,origin),
                                refreshOf=cached.first,expectedMatch=cached.second,requireUnchanged=true,guard={
                                    val current=db.catalog().playableRow(m.source,m.kind.name,m.id)
                                    prefs.visibleAutomatic() && prefs.language()==language && choice==ExtensionPreference(context).read() &&
                                        current!=null && current.generation==sourceRow.generation &&
                                        posterLocator(crypto,crypto.media(current))==posterLocator(crypto,m) &&
                                        (proof==null || (ResourcePreferences(context).posterMode()==PosterMatching.AUTO &&
                                            IdentityPublication.scopedChanges.value==proofRevision))
                                })
                        }
                        if(noCandidates && record==null)withContext(Dispatchers.IO){RecentMetadataChecks.completed(MetadataCacheDb.get(context),checkKeys)}
                        rememberAttempt(key,android.os.SystemClock.elapsedRealtime())
                        outcome=TraceResult.SUCCESS;reason=if(record==null)tr("Geen zekere match") else tr("Metadata verwerkt")
                    }catch(e:TimeoutCancellationException){outcome=TraceResult.FAILED;reason=ProcessTrace.failure(e);DetailLookupGate.suppress(gateKey,300_000L);rememberAttempt(key,android.os.SystemClock.elapsedRealtime())}
                    catch(e:CancellationException){throw e}
                    catch(e:Exception){
                        outcome=TraceResult.FAILED;reason=ProcessTrace.failure(e)
                        if(e is MetadataServiceError && e.status==W.EXPIRED)return@execution false
                        // Not about this title: the second pass takes it again.
                        if(e is MetadataServiceError && e.status==W.BUSY){pausedUntil=android.os.SystemClock.elapsedRealtime()+1500L;return@execution true}
                        val wait=if(e is MetadataServiceError && e.status==W.RATE_LIMIT)e.retrySeconds.coerceIn(1L,3600L)*1000L else 30_000L
                        DetailLookupGate.suppress(gateKey,maxOf(wait,300_000L));rememberAttempt(key,android.os.SystemClock.elapsedRealtime())
                        if(e is MetadataServiceError && e.status==W.RATE_LIMIT)DetailLookupGate.suppress(DetailLookupGate.rateKey(choice),wait)
                        pausedUntil=android.os.SystemClock.elapsedRealtime()+wait
                    }finally{try{connection.close()}finally{if(locked)DetailLookupGate.mutex.unlock();IdentityBackground.visibleDemand=false;ProcessQueueState.viewportActive(null);ProcessTrace.finish(trace,outcome,reason)}}
                    true
                    }
                    if(completed==true)break
                    delay(100)
                    }
                    // No pause of our own: every request already keeps the interval of MetadataRateControl.
                    }finally{
                        planned.remove(priority to m)
                        ProcessTrace.plan("viewport",planned.map{ProcessTrace.media(it.second,"P"+it.first,language)})
                        if(currentCoroutineContext().isActive)remaining[priority]=(remaining[priority] ?: 1)-1
                        ProcessQueueState.viewport(remaining[1] ?: 0,remaining[2] ?: 0)
                    }
                }
                }finally{IdentityBackground.visibleDemand=false;ProcessQueueState.viewport(0,0);ProcessQueueState.viewportActive(null);ProcessTrace.plan("viewport",emptyList())}
                // One bounded pass per stable viewport. Transient global backoff may resume once,
                // but per-title failures cannot immediately re-enter the queue.
                if(android.os.SystemClock.elapsedRealtime() >= pausedUntil)break
                delay((pausedUntil-android.os.SystemClock.elapsedRealtime()).coerceAtLeast(1500L))
                }
            }
        }
    }
}
