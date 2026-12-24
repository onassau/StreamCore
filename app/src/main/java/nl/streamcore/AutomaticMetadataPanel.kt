package nl.streamcore

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import nl.streamcore.ipc.MetadataWire as W

/** One detail lookup at a time; no requests from grid composition. Negative results are short lived. */
internal object DetailLookupGate{
    val mutex=Mutex()
    private val negative=linkedMapOf<String,Long>()
    @Synchronized fun remaining(key:String):Long{
        val now=android.os.SystemClock.elapsedRealtime()
        negative.entries.removeAll{it.value<=now}
        return ((negative[key] ?: 0L)-now).coerceAtLeast(0L)
    }
    fun blocked(key:String)=remaining(key)>0L
    fun rateKey(choice:ExtensionChoice)="rate:"+choice.component.flattenToString()+":"+choice.fingerprint
    @Synchronized fun suppress(key:String,ms:Long){
        negative[key]=maxOf(negative[key] ?: 0L,android.os.SystemClock.elapsedRealtime()+ms)
        while(negative.size>256)negative.remove(negative.keys.first())
    }
    @Synchronized fun clear(key:String){negative.remove(key)}
}
@Composable internal fun AutomaticMetadataPanel(media:Media,language:String,sources:List<String>,onDiagnostic:(String)->Unit={},onConfigure:()->Unit){
    val context=LocalContext.current.applicationContext
    val revision by MetadataPreferences.changes.collectAsState()
    val learned=rememberTitleRules()
    val enabled=remember(revision){MetadataPreferences(context).automatic()}
    DisposableEffect(Unit){IdentityBackground.detailOpen=true;onDispose{IdentityBackground.detailOpen=false}}
    val key=remember(media,language){metadataCacheKey(media,language)}
    var retry by remember(key){mutableIntStateOf(0)}
    var status by remember(key){mutableStateOf<String?>(null)}
    var busy by remember(key){mutableStateOf(false)}
    var choices by remember(key){mutableStateOf<List<HeadlessCandidate>>(emptyList())}
    var recommended by remember(key){mutableStateOf<String?>(null)}
    var visualRecommended by remember(key){mutableStateOf<String?>(null)}
    val posterRevision by PosterEvidence.changes.collectAsState()

    val posters=remember(key){mutableStateMapOf<String,String>()}
    var selection by remember(key){mutableStateOf<CompletableDeferred<HeadlessCandidate>?>(null)}
    var cancelled by remember(key){mutableStateOf(false)}
    var selectedOrigin by remember(key){mutableStateOf("AUTO_TITLE")}
    var prefetchComplete by remember(key){mutableStateOf(false)}
    var visualReason by remember(key){mutableStateOf("")}
    var review by remember(key){mutableStateOf<HeadlessCandidate?>(null)}
    var interacted by remember(key){mutableStateOf(false)}
    val rejected=remember(key){mutableStateListOf<String>()}
    var visualProof by remember(key){mutableStateOf<List<PosterFingerprint>?>(null)}
    LaunchedEffect(enabled,status,busy,visualReason){onDiagnostic(if(!enabled)"Automatische metadata uit" else visualReason.ifBlank{status ?: if(busy)"Metadata ophalen" else "Geen actieve metadatakeuze"})}
    if(!enabled)return
    val offered=posters.toMap()
    LaunchedEffect(key,choices,offered,posterRevision,selection,learned,prefetchComplete,sources,review,rejected.toList()){
        val pick=selection ?: return@LaunchedEffect
        val prefs=ResourcePreferences(context)
        if(prefs.posterMode()==0 || !allowsAutomaticVisualMetadata(media,learned) || choices.isEmpty()){
            visualReason="Posterherkenning uit of titel-/jaarcontrole vereist";return@LaunchedEffect
        }
        val result=try{withContext(Dispatchers.IO){
            val db=CatalogDb.open(context);val crypto=Store(context).catalogCrypto()
            val row=db.catalog().playableRow(media.source,media.kind.name,media.id) ?: return@withContext null
            if(posterLocator(crypto,crypto.media(row))!=posterLocator(crypto,media))return@withContext null
            var references=confirmedPosterReferences(context,db,crypto,media,sources)
            if(references.isEmpty() && prefs.posterMode()==PosterMatching.AUTO){
                val source=Store(context).sources().find{it.id==media.source && it.enabled}
                if(source!=null)withTimeoutOrNull(12_000L){PosterEvidence.ensure(context,media,source)}
                references=confirmedPosterReferences(context,db,crypto,media,sources)
            }
            if(references.isEmpty())return@withContext null
            val images=offered.mapNotNull{(handle,encoded)->
                val bitmap=decodeMetadataPoster(encoded) ?: return@mapNotNull null
                try{bitmapFingerprint(bitmap)?.let{handle to it}}finally{bitmap.recycle()}
            }.toMap()
            rankPosterMatches(presentationMetadataQuery(media,language,learned),choices,references,images,prefetchComplete,requireFullPoster=requiresTitleReview(media,learned)) to references
        }}catch(e:CancellationException){throw e}catch(_:Exception){null}
        visualReason=if(prefs.posterMode()!=PosterMatching.AUTO)"Observeren: automatische metadatakeuze uit" else result?.first?.reason?.ifBlank{"Beeldmatch automatisch geaccepteerd"} ?: "Referentieposter nog niet beschikbaar"
        visualRecommended=result?.first?.recommended?.handle
        val automatic=result?.first?.automatic
        if(prefs.posterMode()==PosterMatching.AUTO && automatic!=null && !pick.isCompleted && !interacted && review==null && rejected.isEmpty()){
            visualProof=result?.second;selectedOrigin="AUTO_VISUAL";pick.complete(automatic)
        }
    }
    val pausedLevels by PriorityExecution.paused.collectAsState()
    val executionPaused by ProcessTrace.executionPaused.collectAsState()
    LaunchedEffect(key,retry,enabled,cancelled,revision,learned,0 in pausedLevels,executionPaused){
        status=null;busy=false;choices=emptyList();recommended=null;visualRecommended=null;visualReason="";prefetchComplete=false;visualProof=null;posters.clear();selection=null
        if(cancelled || 0 in pausedLevels || executionPaused)return@LaunchedEffect
        val choice=try{withContext(Dispatchers.IO){ExtensionPreference(context).read()}}
        catch(e:CancellationException){throw e}catch(_:Exception){status="Metadata-app kon niet worden gecontroleerd.";return@LaunchedEffect}
        val query=presentationMetadataQuery(media,language,learned)
        if(!query.valid())return@LaunchedEffect
        val cache=try{withContext(Dispatchers.IO){MetadataCache(MetadataCacheDb.get(context),Store(context).catalogCrypto(),CatalogDb.open(context))}}
        catch(e:CancellationException){throw e}catch(_:Exception){status="Lokale metadata niet beschikbaar.";return@LaunchedEffect}
        val cached=try{withContext(Dispatchers.IO){cache.readState(key) to cache.match(key)}}
        catch(e:CancellationException){throw e}catch(_:Exception){status="Lokale metadata niet beschikbaar.";return@LaunchedEffect}
        if(cached.second?.let{it.sourceYear!=media.identity().year}==true){
            status="Releasejaar gewijzigd. Controleer de opgeslagen match.";return@LaunchedEffect
        }
        if(cached.first?.stale==false){
            visualReason=when(cached.second?.origin){"MANUAL"->"Handmatig bevestigd";"PEER","PEER_RELATED"->"Kennis ontvangen van vertrouwd apparaat";"AUTO_TITLE"->"Automatisch gekoppeld op titelbewijs";"AUTO_VISUAL"->"Automatisch gekoppeld op posterbewijs";"DERIVED"->"Overgenomen van bevestigde identiteit";else->""};return@LaunchedEffect
        }
        if(cached.first!=null && cached.second==null){status="Opgeslagen metadata is verouderd. Vernieuw de match handmatig.";return@LaunchedEffect}
        if(choice==null){status="Koppel een metadata-app om automatisch te verrijken.";return@LaunchedEffect}
        val checkKeys=withContext(Dispatchers.IO){RecentMetadataChecks.keys(context,media,choice,language,sources,learned)}
        if(retry==0 && withContext(Dispatchers.IO){RecentMetadataChecks.recent(MetadataCacheDb.get(context),checkKeys)}){
            status="Recent gezocht · geen kandidaat gevonden";return@LaunchedEffect
        }
        val gateKey=key+":"+choice.component.flattenToString()+":"+choice.fingerprint
        val rateKey=DetailLookupGate.rateKey(choice)
        val paused=DetailLookupGate.remaining(gateKey)
        if(paused>0L){
            status="Tijdelijke pauze voor deze titel. Opnieuw proberen na de wachttijd."
            // A suppressed detail request is retried only by an explicit user action.
            return@LaunchedEffect
        }
        ProcessTrace.awaitExecution()
        val trace=ProcessTrace.begin(ProcessTrace.media(media,"P0",language),"Wacht op metadata-mutex")
        var locked=false
        var outcome=TraceResult.CANCELLED
        var reason="Geannuleerd of gewijzigd"
        val connection=MetadataServiceClient(context,choice,trace)
        try{
            ProcessQueueState.detail(true)
            DetailLookupGate.mutex.lock();locked=true
            if(retry==0 && withContext(Dispatchers.IO){RecentMetadataChecks.recent(MetadataCacheDb.get(context),checkKeys)}){status="Recent getoetst";return@LaunchedEffect}
            ProcessTrace.phase(trace,"Cache controleren")
            val current=withContext(Dispatchers.IO){cache.readState(key) to cache.match(key)}
            if(current!=cached){status="Metadata gewijzigd; opgeslagen keuze blijft behouden.";return@LaunchedEffect}
            busy=true
            ProcessTrace.phase(trace,"Companion verbinden / status")
            connection.connect();connection.status()
            ProcessTrace.phase(trace,"Zoeken of vernieuwen")
            val old=cached.second
            selectedOrigin=old?.origin ?: "AUTO_TITLE"
            val record=if(old!=null){
                if(!old.trusted(choice) || old.sourceYear!=media.identity().year){
                    status="Eerdere match vereist controle. Kies handmatig opnieuw.";return@LaunchedEffect
                }
                val refreshed=connection.refresh(old,language)
                val retained=cached.first?.record?.takeIf{it.externalId==old.externalId && it.provider==old.provider && it.kind==old.kind && (old.year==null || it.year==old.year)}
                refreshed.copy(posterBase64=refreshed.posterBase64 ?: retained?.posterBase64,
                    details=refreshed.details?.let{it.copy(backdropBase64=it.backdropBase64 ?: retained?.details?.backdropBase64)} ?: retained?.details)
            }else{
                val (result,ranked)=searchRankedMetadata(query,connection::search)
                if(ranked.choices.isEmpty()){
                    withContext(Dispatchers.IO){RecentMetadataChecks.completed(MetadataCacheDb.get(context),checkKeys)}
                    outcome=TraceResult.SUCCESS;reason="Geen matches gevonden"
                    DetailLookupGate.suppress(gateKey,300_000L);status="Geen matches gevonden.";return@LaunchedEffect
                }
                val selected=automaticTextMetadataMatch(media,learned,query,ranked) ?: run{
                    val pick=CompletableDeferred<HeadlessCandidate>()
                    selection=pick;choices=ranked.choices;recommended=ranked.recommended?.handle;busy=false
                    ProcessTrace.phase(trace,"Kandidaatposters ophalen")
                    val fetched=collectCandidatePosters(connection,result,ranked.choices){handle,encoded->posters[handle]=encoded}
                    prefetchComplete=fetched.complete
                    ProcessQueueState.detail(false)
                    // Waiting for a human is not exclusive network work. Retain the
                    // session but release the shared gate; the guarded save still rejects stale writes.
                    DetailLookupGate.mutex.unlock();locked=false
                    ProcessTrace.phase(trace,"Wacht op beoordeling")
                    val chosen=withTimeout(240_000L){pick.await()}
                    ProcessTrace.phase(trace,"Wacht op metadata-mutex")
                    DetailLookupGate.mutex.lock();locked=true
                    ProcessQueueState.detail(true)
                    selection=null;choices=emptyList();busy=true
                    chosen
                }
                ProcessTrace.phase(trace,"Details ophalen")
                val loaded=connection.details(result,selected)
                loaded.copy(posterBase64=loaded.posterBase64 ?: posters[selected.handle])
            }
            ensureActive()
            withContext(Dispatchers.IO){
                val proof=visualProof.takeIf{selectedOrigin=="AUTO_VISUAL" && cached.second==null}
                val proofRevision=IdentityPublication.scopedChanges.value
                if(proof!=null && confirmedPosterReferences(context,CatalogDb.open(context),Store(context).catalogCrypto(),media,sources)!=proof)
                    throw IllegalStateException("Visual evidence changed")
                val approved=RememberedMetadataMatch.from(choice,record,media.identity().year,selectedOrigin)
                val committed=cache.save(key,record,identity=MetadataFilterIdentity.from(media),language=language,
                    match=approved,refreshOf=cached.first,expectedMatch=cached.second,requireUnchanged=true,
                    guard={proof==null || (IdentityPublication.scopedChanges.value==proofRevision &&
                        ResourcePreferences(context).posterMode()==PosterMatching.AUTO && MetadataPreferences(context).automatic() &&
                        choice==ExtensionPreference(context).read())})
                check(committed && cache.match(key)==approved) { "Metadata confirmation not persisted" }
            }
            DetailLookupGate.clear(gateKey)
            outcome=TraceResult.SUCCESS;reason="Metadata verwerkt · "+selectedOrigin
            status=null
        }catch(e:TimeoutCancellationException){outcome=TraceResult.FAILED;reason=ProcessTrace.failure(e);DetailLookupGate.suppress(gateKey,300_000L);status="Metadata-opdracht verlopen. Probeer opnieuw."}
        catch(e:CancellationException){throw e}
        catch(e:Exception){
            outcome=TraceResult.FAILED;reason=ProcessTrace.failure(e)
            status=extensionError(e)
            if(e is MetadataServiceError && e.status==W.RATE_LIMIT){
                val wait=e.retrySeconds.coerceIn(1L,3600L)*1000L
                DetailLookupGate.suppress(rateKey,wait);DetailLookupGate.suppress(gateKey,wait)
            }
            else DetailLookupGate.suppress(gateKey,300_000L)
        }finally{
            try{connection.close()}finally{if(locked)DetailLookupGate.mutex.unlock();ProcessQueueState.detail(false);ProcessTrace.finish(trace,outcome,reason)};busy=false;choices=emptyList();selection=null;posters.clear()
        }
    }
    if(busy){LinearProgressIndicator(Modifier.fillMaxWidth());Text("Metadata ophalen…",style=MaterialTheme.typography.bodySmall)}
    if(choices.isNotEmpty()){
        Text("Match beoordelen",style=MaterialTheme.typography.titleMedium)
        choices.filter{it.handle !in rejected}.forEach{c->
            MatchSuggestionCard(recommended=c.handle==(visualRecommended ?: recommended),onClick={if(selection?.isCompleted==false){interacted=true;review=c}}){
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Box(Modifier.width(90.dp).height(135.dp)){
                        MetadataPosterPreview(posters[c.handle])
                    }
                    Column(Modifier.weight(1f)){
                        Text(c.title+" · "+(c.year?.toString() ?: "jaar onbekend"))
                        if(c.handle==(visualRecommended ?: recommended))Text(if(c.handle==visualRecommended)"Aanbevolen · beeldmatch" else "Aanbevolen",color=MaterialTheme.colorScheme.primary)
                        if(c.originalTitle?.let{SearchNormalizer.normalize(it)==SearchNormalizer.normalize(presentationMetadataQuery(media,language,learned).title)}==true && c.title!=c.originalTitle)Text("Overeenkomst op alternatieve titel",style=MaterialTheme.typography.labelSmall)
                        c.rating?.let{Text(String.format(java.util.Locale.getDefault(),"★ %.1f/10",it))}
                        if(c.overview.isNotBlank())Text(c.overview,style=MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
    if(choices.isNotEmpty() && rejected.isNotEmpty())TextButton(onClick={rejected.clear()}){Text("Afwijzingen herstellen")}
    review?.let{c->
        if(c in choices)AlertDialog(onDismissRequest={review=null},title={Text("Match beoordelen")},text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                MetadataPosterComparison(media,posters[c.handle])
                Text(c.title+" · "+(c.year?.toString() ?: "jaar onbekend"))
                if(c.overview.isNotBlank())Text(c.overview,style=MaterialTheme.typography.bodySmall)
            }
        },confirmButton={
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
                MatchReviewAction("Terug",androidx.compose.material.icons.Icons.Default.ArrowBack,"Terug",true){review=null}
                MatchReviewAction("Afwijzen",androidx.compose.material.icons.Icons.Default.Close,"Afwijzen",true){rejected.add(c.handle);review=null}
                MatchReviewAction("Bevestigen",androidx.compose.material.icons.Icons.Default.Check,"Bevestigen",selection?.isCompleted==false,true){selectedOrigin="MANUAL";selection?.complete(c);review=null}
                MatchReviewAction("Herstellen",androidx.compose.material.icons.Icons.Default.Refresh,"Herstellen",rejected.isNotEmpty()){rejected.clear();review=null}
            }
        })
    }
    if(busy || choices.isNotEmpty())TextButton(onClick={cancelled=true}){Text("Metadata annuleren")}
    if(cancelled || status!=null){
        status?.let{Text(it,style=MaterialTheme.typography.bodySmall)}
        Row{
            TextButton(onClick={cancelled=false;retry++}){Text("Opnieuw proberen")}
            TextButton(onClick=onConfigure){Text("Metadata instellen")}
        }
    }
}
