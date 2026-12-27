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
        val engine=try{MetadataEngine.open(context)}
        catch(e:CancellationException){throw e}catch(_:Exception){return@LaunchedEffect}
        val cache=engine.cache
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
                    if(!presentationMetadataQuery(m,language,learned).valid() || m.identity().conflict || m.presentationIdentity(learned).conflict)continue
                    val subject=try{engine.subject(m,language,choice,learned,sources)}catch(e:CancellationException){throw e}catch(_:Exception){continue}
                    if(subject.state?.stale==false || (subject.state!=null && subject.match==null))continue
                    if(subject.match==null && requiresTitleReview(m,learned) && !allowsAutomaticVisualMetadata(m,learned))continue
                    if(subject.match?.let{!it.trusted(choice) || it.sourceYear!=m.identity().year}==true)continue
                    if(engine.recent(subject) || DetailLookupGate.blocked(subject.gate))continue
                    while(PriorityExecution.enabled(priority)){
                    val completed=PriorityExecution.run(priority) execution@{
                        try{
                            MetadataEngine.session(context,choice,ProcessTrace.media(m,"P"+priority,language),priority){
                                IdentityBackground.visibleDemand=true
                                enter()
                                if(DetailLookupGate.blocked(subject.gate) || engine.recent(subject))return@session
                                ProcessQueueState.viewportActive(priority)
                                phase(tr("Lokale cache controleren"))
                                if(!engine.unchanged(subject))return@session
                                val row=engine.row(subject) ?: return@session
                                open()
                                val answer=lookup(subject){search,ranking->
                                    if(ResourcePreferences(context).posterMode()!=PosterMatching.AUTO || !allowsAutomaticVisualMetadata(m,learned))null
                                    else byPoster(subject,search,ranking,engine.references(subject).ifEmpty{
                                        withContext(Dispatchers.IO){
                                            val source=Store(context).sources().find{it.id==m.source && it.enabled}
                                            if(source!=null)withTimeoutOrNull(12_000L){PosterEvidence.ensure(context,m,source,1)}
                                        }
                                        engine.references(subject)
                                    })
                                }
                                currentCoroutineContext().ensureActive()
                                if(answer is MetadataAnswer.Found)engine.commit(subject,answer,row){prefs.visibleAutomatic() && prefs.language()==language}
                                if(answer==MetadataAnswer.Nothing)engine.checked(subject)
                                rememberAttempt(key,android.os.SystemClock.elapsedRealtime())
                                done(if(answer is MetadataAnswer.Found)tr("Metadata verwerkt") else tr("Geen zekere match"))
                            }
                        }catch(e:Exception){
                            if(e is CancellationException && e !is TimeoutCancellationException)throw e
                            val pause=lookupPause(e)
                            if(pause.again)return@execution false
                            val at=android.os.SystemClock.elapsedRealtime()
                            // After a busy extension the second pass takes this title again.
                            if(pause.title>0){DetailLookupGate.suppress(subject.gate,pause.title);rememberAttempt(key,at)}
                            if(pause.limited)DetailLookupGate.suppress(DetailLookupGate.rateKey(choice),pause.all)
                            if(pause.all>0)pausedUntil=at+pause.all
                        }finally{IdentityBackground.visibleDemand=false;ProcessQueueState.viewportActive(null)}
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
