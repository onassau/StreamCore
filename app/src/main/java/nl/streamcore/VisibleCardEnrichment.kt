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
/** What is on screen first, then what comes after it. Nothing on screen means that there is no list to run ahead of. */
internal fun posterPlan(visible:List<Media>,ahead:List<Media>,key:(Media)->String):List<Pair<Int,Media>> =
    visible.distinctBy(key).take(RAIL_WINDOW).map{1 to it}.let{shown->if(shown.isEmpty())shown else (shown+ahead.map{2 to it}).distinctBy{key(it.second)}.take(RAIL_WINDOW+LOOK_AHEAD_MAX)}
/** A bounded opt-in, foreground-only visible-card worker. Never scans the catalog or prompts for ambiguous matches. */
@Composable internal fun VisibleCardEnrichment(active:Boolean,media:LazyPagingItems<Media>?,projection:List<PresentedCard>?,
    grid:LazyGridState,sources:List<String>,list:LazyListState?=null,paused:Boolean=false,railCandidates:(()->List<Media>)?=null,railAhead:()->List<Media> = {emptyList()},
    /** Titles after what the list itself has loaded, see [CatalogAhead]. */
    further:suspend (Media,Int)->List<Media> = {_,_->emptyList()}){
    val context=LocalContext.current.applicationContext
    val revision by MetadataPreferences.changes.collectAsState()
    val prefs=remember(context){MetadataPreferences(context)}
    val enabled=remember(revision){prefs.visibleAutomatic()}
    val language=remember(revision){prefs.language()}
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val latestProjection by rememberUpdatedState(projection)
    val latestRails by rememberUpdatedState(railCandidates)
    val latestAhead by rememberUpdatedState(railAhead)
    val latestFurther by rememberUpdatedState(further)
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
        // Titles that need nothing any more. Without this every stop would ask the database about all of them again.
        val settled=object:LinkedHashMap<String,Unit>(){override fun removeEldestEntry(e:MutableMap.MutableEntry<String,Unit>?)=size>2_000}
        fun rememberAttempt(key:String,now:Long){
            attempts[key]=now+300_000L
            while(attempts.size>512)attempts.remove(attempts.keys.first())
        }
        var pausedUntil=0L
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED){
            // A lookup takes seconds. It goes on while its title is still on screen, or slow scrolling would never finish one.
            val lookups:CoroutineScope=this
            var running:Pair<String,Job>?=null
            snapshotFlow{
                val rails=latestRails
                if(rails!=null)posterPlan(rails().filter{it.source in sources},latestAhead().filter{it.source in sources}){metadataCacheKey(it,language)}
                else if(list?.isScrollInProgress ?: grid.isScrollInProgress)emptyList<Pair<Int,Media>>()
                else if(media==null)emptyList()
                else (list?.layoutInfo?.visibleItemsInfo?.map{it.index to it.key}
                    ?: grid.layoutInfo.visibleItemsInfo.map{it.index to it.key}).mapNotNull{(index,key)->
                    val candidate=peekPresented(media,latestProjection,index)
                    candidate?.takeIf{it.source in sources && it.catalogKey()==key}
                }.let{current->
                    val last=(list?.layoutInfo?.visibleItemsInfo?.maxOfOrNull{it.index}
                        ?: grid.layoutInfo.visibleItemsInfo.maxOfOrNull{it.index}) ?: -1
                    if(current.isEmpty())emptyList() else current.map{1 to it}+(last+1..last+LOOK_AHEAD_MAX).mapNotNull{index->
                        peekPresented(media,latestProjection,index)?.takeIf{it.source in sources}?.let{2 to it}
                    }
                }.distinctBy{metadataCacheKey(it.second,language)}
            }.distinctUntilChangedBy{items->items.map{it.first to metadataCacheKey(it.second,language)}}.collectLatest{viewport->
                val visible=viewport
                running?.let{(key,job)->if(visible.isNotEmpty() && visible.none{it.first==1 && metadataCacheKey(it.second,language)==key}){job.cancelAndJoin();running=null}}
                if(visible.isEmpty()){ProcessQueueState.viewport(0,0);ProcessTrace.plan("viewport",emptyList());return@collectLatest}
                delay(450)
                running?.second?.join();running=null
                val far=lookAheadTitles(context);val shown=visible.filter{it.first==1}
                var next=visible.filter{it.first==2}.take(far);var extended=false
                /** Titles that the list has not loaded are read only when everything on screen is done. */
                suspend fun extend(){
                    if(extended || latestRails!=null || media==null || next.size>=far)return
                    extended=true
                    val last=media.itemSnapshotList.items.lastOrNull() ?: return
                    val more=try{latestFurther(last,far-next.size)}catch(e:CancellationException){throw e}catch(_:Exception){emptyList()}
                    val known=visible.mapTo(HashSet()){metadataCacheKey(it.second,language)}
                    next=next+more.filter{it.source in sources && known.add(metadataCacheKey(it,language))}.map{2 to it}
                }
                var passes=0
                while(isActive && passes++<2){
                try{
                for(ahead in listOf(false,true)){
                if(ahead)extend()
                for(part in (if(ahead)next.chunked(AHEAD_PART) else listOf(shown))){
                val open=part.filter{metadataCacheKey(it.second,language) !in settled}
                if(open.isEmpty())continue
                // While this looks, the rest of the catalog keeps waiting.
                if(ahead)ProcessQueueState.viewport(0,open.size)
                val outstanding=withContext(Dispatchers.IO){
                    val learned=TitleRulePreferences(context).read();val checks=MetadataCacheDb.get(context)
                    open.filter{(_,m)->
                        (!cache.complete(metadataCacheKey(m,language)) &&
                            !RecentMetadataChecks.recentAutomatic(checks,RecentMetadataChecks.keys(context,m,choice,language,learned))).also{if(!it)settled[metadataCacheKey(m,language)]=Unit}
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
                    if(!subject.wantsLookup())continue
                    if(engine.recentAutomatic(subject) || DetailLookupGate.blocked(subject.gate))continue
                    val job=lookups.launch{while(PriorityExecution.enabled(priority)){
                    val completed=PriorityExecution.run(priority) execution@{
                        try{
                            MetadataEngine.session(context,choice,ProcessTrace.media(m,"P"+priority,language),priority){
                                IdentityBackground.visibleDemand=true
                                enter()
                                if(DetailLookupGate.blocked(subject.gate) || engine.recentAutomatic(subject))return@session
                                ProcessQueueState.viewportActive(priority)
                                phase(tr("Lokale cache controleren"))
                                if(!engine.unchanged(subject))return@session
                                val row=engine.row(subject) ?: return@session
                                open()
                                val answer=lookupCard(context,engine,subject)
                                currentCoroutineContext().ensureActive()
                                if(answer is MetadataAnswer.Found)engine.commit(subject,answer,row){prefs.visibleAutomatic() && prefs.language()==language}
                                engine.unanswered(subject,answer)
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
                    }}
                    running=key to job
                    job.join();running=null
                    // No pause of our own: every request already keeps the interval of MetadataRateControl.
                    }finally{
                        planned.remove(priority to m)
                        ProcessTrace.plan("viewport",planned.map{ProcessTrace.media(it.second,"P"+it.first,language)})
                        if(currentCoroutineContext().isActive)remaining[priority]=(remaining[priority] ?: 1)-1
                        ProcessQueueState.viewport(remaining[1] ?: 0,remaining[2] ?: 0)
                    }
                }
                if(android.os.SystemClock.elapsedRealtime()<pausedUntil)break
                }
                if(android.os.SystemClock.elapsedRealtime()<pausedUntil)break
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
