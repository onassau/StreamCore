package nl.streamcore

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

/** Provider quotas must outlive a burst of unrelated title failures. A provider quota is not a title attempt. */
internal class ContextualMetadataCooldowns(private val clock:()->Long){
    private val titles=linkedMapOf<String,Long>()
    private val providers=linkedMapOf<String,Long>()
    private fun entries(key:String)=if(key.startsWith("rate:"))providers else titles
    @Synchronized fun remaining(key:String):Long{
        val now=clock()
        val entries=entries(key)
        entries.entries.removeAll{it.value<=now}
        return ((entries[key] ?: 0L)-now).coerceAtLeast(0L)
    }
    @Synchronized fun suppress(key:String,ms:Long){
        val entries=entries(key)
        entries[key]=maxOf(entries[key] ?: 0L,clock()+ms)
        val limit=if(key.startsWith("rate:"))32 else 256
        while(entries.size>limit)entries.remove(entries.keys.first())
    }
    @Synchronized fun clear(key:String){entries(key).remove(key)}
}
internal object DetailLookupGate{
    private val cooldowns=ContextualMetadataCooldowns(android.os.SystemClock::elapsedRealtime)
    fun remaining(key:String)=cooldowns.remaining(key)
    fun blocked(key:String)=remaining(key)>0L
    /** A detail page has its own pause: a failed or uncertain lookup in the background never closes it. */
    fun detailKey(gateKey:String)="detail:"+gateKey
    fun rateKey(choice:ExtensionChoice)="rate:"+choice.component.flattenToString()+":"+choice.fingerprint
    fun suppress(key:String,ms:Long)=cooldowns.suppress(key,ms)
    fun clear(key:String)=cooldowns.clear(key)
}
@Composable internal fun AutomaticMetadataPanel(media:Media,language:String,sources:List<String>,covered:Boolean=false,onDiagnostic:(String)->Unit={},onBusy:(Boolean)->Unit={},onConfigure:()->Unit){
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
    // What the user confirmed, with its poster, until it is stored: a lookup that fails after that never asks for it again.
    var confirmed by remember(key){mutableStateOf<Pair<HeadlessCandidate,String?>?>(null)}
    var visualProof by remember(key){mutableStateOf<List<PosterFingerprint>?>(null)}
    LaunchedEffect(enabled,status,busy,visualReason){onDiagnostic(if(!enabled)tr("Automatische metadata uit") else visualReason.ifBlank{status ?: if(busy)tr("Metadata ophalen") else tr("Geen actieve metadatakeuze")})}
    // Longer than [busy]: from the first look at what is stored until there is an answer. What just arrived needs a moment to appear.
    var turn by remember(key){mutableStateOf<Any?>(null)}
    var quiet by remember(key){mutableStateOf(false)}
    val working=enabled && turn!=null && choices.isEmpty()
    LaunchedEffect(working){if(!working)delay(400);onBusy(working)}
    if(!enabled)return
    val offered=posters.toMap()
    LaunchedEffect(key,choices,offered,posterRevision,selection,learned,prefetchComplete,sources,review,rejected.toList()){
        val pick=selection ?: return@LaunchedEffect
        val prefs=ResourcePreferences(context)
        if(prefs.posterMode()==0 || !allowsAutomaticVisualMetadata(media,learned) || choices.isEmpty()){
            visualReason=tr("Posterherkenning uit of titel-/jaarcontrole vereist");return@LaunchedEffect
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
        visualReason=if(prefs.posterMode()!=PosterMatching.AUTO)tr("Observeren: automatische metadatakeuze uit") else result?.first?.reason?.ifBlank{tr("Beeldmatch automatisch geaccepteerd")} ?: tr("Referentieposter nog niet beschikbaar")
        visualRecommended=result?.first?.recommended?.handle
        val automatic=result?.first?.automatic
        if(prefs.posterMode()==PosterMatching.AUTO && automatic!=null && !pick.isCompleted && !interacted && review==null && rejected.isEmpty()){
            visualProof=result?.second;selectedOrigin="AUTO_VISUAL";pick.complete(automatic)
        }
    }
    val pausedLevels by PriorityExecution.paused.collectAsState()
    val executionPaused by ProcessTrace.executionPaused.collectAsState()
    // Another page lies over this one and goes first. Matches that wait for a choice stay as they are.
    val waits=covered && choices.isEmpty()
    LaunchedEffect(key,retry,enabled,cancelled,revision,learned,0 in pausedLevels,executionPaused,waits){
        status=null;busy=false;choices=emptyList();recommended=null;visualRecommended=null;visualReason="";prefetchComplete=false;visualProof=null;posters.clear();selection=null
        if(cancelled || waits || 0 in pausedLevels || executionPaused){turn=null;return@LaunchedEffect}
        val me=Any();turn=me;quiet=false
        currentCoroutineContext().job.invokeOnCompletion{if(turn===me)turn=null}
        val choice=try{withContext(Dispatchers.IO){ExtensionPreference(context).read()}}
        catch(e:CancellationException){throw e}catch(_:Exception){status=tr("Metadata-app kon niet worden gecontroleerd.");return@LaunchedEffect}
        if(!presentationMetadataQuery(media,language,learned).valid())return@LaunchedEffect
        // Without a chosen add-on what is stored can still say where it came from.
        val engine:MetadataEngine;val cached:Pair<CachedMetadata?,RememberedMetadataMatch?>
        try{engine=MetadataEngine.open(context);cached=withContext(Dispatchers.IO){engine.cache.readState(key) to engine.cache.match(key)}}
        catch(e:CancellationException){throw e}catch(_:Exception){status=tr("Lokale metadata niet beschikbaar.");return@LaunchedEffect}
        if(cached.second?.let{it.sourceYear!=media.identity().year}==true){
            status=tr("Releasejaar gewijzigd. Controleer de opgeslagen match.");return@LaunchedEffect
        }
        if(cached.first?.let{it.complete && it.backdrop}==true){
            visualReason=when(cached.second?.origin){"MANUAL"->tr("Handmatig bevestigd");"PEER","PEER_RELATED"->tr("Kennis ontvangen van vertrouwd apparaat");"AUTO_TITLE"->tr("Automatisch gekoppeld op titelbewijs");"AUTO_VISUAL"->tr("Automatisch gekoppeld op posterbewijs");"DERIVED"->tr("Overgenomen van bevestigde identiteit");else->""}
            // An add-on that was updated since can say who the people in this title are. A failure costs nothing that is shown.
            quiet=choice!=null && cached.second?.trusted(choice)==true && cached.first?.let{People.canComplete(context,choice,it)}==true
            if(!quiet)return@LaunchedEffect
        }
        if(cached.first!=null && cached.second==null){status=tr("Opgeslagen metadata is verouderd. Vernieuw de match handmatig.");return@LaunchedEffect}
        if(choice==null){status=tr("Koppel een metadata-app om automatisch te verrijken.");return@LaunchedEffect}
        val subject=try{engine.subject(media,language,choice,learned,sources)}
        catch(e:CancellationException){throw e}catch(_:Exception){status=tr("Lokale metadata niet beschikbaar.");return@LaunchedEffect}
        if(retry==0 && engine.recent(subject)){
            status=tr("Recent gezocht · geen kandidaat gevonden");return@LaunchedEffect
        }
        val gateKey=subject.gate
        val rateKey=DetailLookupGate.rateKey(choice)
        val detailKey=DetailLookupGate.detailKey(gateKey)
        if(retry==0 && DetailLookupGate.blocked(detailKey)){
            status=tr("Tijdelijke pauze voor deze titel. Opnieuw proberen na de wachttijd.")
            // A suppressed detail request is retried only by an explicit user action.
            return@LaunchedEffect
        }
        fun suppress(ms:Long){DetailLookupGate.suppress(gateKey,ms);DetailLookupGate.suppress(detailKey,ms)}
        ProcessTrace.awaitExecution()
        try{
            MetadataEngine.session(context,choice,ProcessTrace.media(media,"P0",language),0){
                ProcessQueueState.detail(true)
                if(retry==0 && engine.recent(subject)){status=tr("Recent getoetst");return@session}
                phase(tr("Cache controleren"))
                if(!engine.unchanged(subject)){status=tr("Metadata gewijzigd; opgeslagen keuze blijft behouden.");return@session}
                if(subject.match?.let{!it.trusted(choice) || it.sourceYear!=media.identity().year}==true){status=tr("Eerdere match vereist controle. Kies handmatig opnieuw.");return@session}
                busy=true
                open()
                val answer=lookup(subject){search,ranking->
                    confirmed?.let{(c,poster)->
                        search.again(c)?.let{return@lookup MetadataPick(it,"MANUAL",null,poster)}
                        confirmed=null
                    }
                    selectedOrigin="AUTO_TITLE"
                    val pick=CompletableDeferred<HeadlessCandidate>()
                    selection=pick;choices=ranking.choices;recommended=ranking.recommended?.handle;busy=false
                    phase(tr("Kandidaatposters ophalen"))
                    val fetched=collectCandidatePosters(client,search,ranking.choices){handle,encoded->posters[handle]=encoded}
                    prefetchComplete=fetched.complete
                    ProcessQueueState.detail(false)
                    // Waiting for a human is not exclusive network work. Retain the
                    // session but release the shared gate; the guarded save still rejects stale writes.
                    val chosen=awaitChoice{withTimeout(240_000L){pick.await()}}
                    ProcessQueueState.detail(true)
                    selection=null;choices=emptyList();busy=true
                    MetadataPick(chosen,selectedOrigin,visualProof.takeIf{selectedOrigin=="AUTO_VISUAL"},posters[chosen.handle])
                }
                if(answer !is MetadataAnswer.Found){
                    engine.checked(subject)
                    done(tr("Geen matches gevonden"))
                    suppress(LOOKUP_PAUSE);status=tr("Geen matches gevonden.");return@session
                }
                currentCoroutineContext().ensureActive()
                check(engine.commit(subject,answer){answer.proof==null || MetadataPreferences(context).automatic()}){"Metadata confirmation not persisted"}
                DetailLookupGate.clear(gateKey);DetailLookupGate.clear(detailKey)
                confirmed=null
                done(tr("Metadata verwerkt · ")+answer.origin)
                status=null
            }
        }catch(e:Exception){
            if(e is CancellationException && e !is TimeoutCancellationException)throw e
            status=if(e is TimeoutCancellationException)tr("Metadata-opdracht verlopen. Probeer opnieuw.") else extensionError(e)
            val pause=lookupPause(e,detail=true)
            if(pause.limited)DetailLookupGate.suppress(rateKey,pause.all)
            if(pause.title>0)suppress(pause.title)
        }finally{ProcessQueueState.detail(false);busy=false;choices=emptyList();selection=null;posters.clear()}
    }
    if(busy){LinearProgressIndicator(Modifier.fillMaxWidth());Text(tr("Metadata ophalen…"),style=MaterialTheme.typography.bodySmall)}
    if(choices.isNotEmpty()){
        Text(tr("Match beoordelen"),style=MaterialTheme.typography.titleMedium)
        choices.filter{it.handle !in rejected}.forEach{c->
            MatchSuggestionCard(recommended=c.handle==(visualRecommended ?: recommended),onClick={if(selection?.isCompleted==false){interacted=true;review=c}}){
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Box(Modifier.width(90.dp).height(135.dp)){
                        MetadataPosterPreview(posters[c.handle])
                    }
                    Column(Modifier.weight(1f)){
                        Text(c.title+" · "+(c.year?.toString() ?: tr("jaar onbekend")))
                        if(c.handle==(visualRecommended ?: recommended))Text(if(c.handle==visualRecommended)tr("Aanbevolen · beeldmatch") else tr("Aanbevolen"),color=MaterialTheme.colorScheme.primary)
                        if(c.originalTitle?.let{SearchNormalizer.normalize(it)==SearchNormalizer.normalize(presentationMetadataQuery(media,language,learned).title)}==true && c.title!=c.originalTitle)Text(tr("Overeenkomst op alternatieve titel"),style=MaterialTheme.typography.labelSmall)
                        c.rating?.let{Text(String.format(java.util.Locale.getDefault(),"★ %.1f/10",it))}
                        if(c.overview.isNotBlank())Text(c.overview,style=MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
    if(choices.isNotEmpty() && rejected.isNotEmpty())TextButton(onClick={rejected.clear()}){Text(tr("Afwijzingen herstellen"))}
    review?.let{c->
        if(c in choices)AlertDialog(onDismissRequest={review=null},title={Text(tr("Match beoordelen"))},text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                MetadataPosterComparison(media,posters[c.handle])
                Text(c.title+" · "+(c.year?.toString() ?: tr("jaar onbekend")))
                if(c.overview.isNotBlank())Text(c.overview,style=MaterialTheme.typography.bodySmall)
            }
        },confirmButton={
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
                MatchReviewAction(tr("Terug"),androidx.compose.material.icons.Icons.Default.ArrowBack,tr("Terug"),true){review=null}
                MatchReviewAction(tr("Afwijzen"),androidx.compose.material.icons.Icons.Default.Close,tr("Afwijzen"),true){rejected.add(c.handle);review=null}
                MatchReviewAction(tr("Bevestigen"),androidx.compose.material.icons.Icons.Default.Check,tr("Bevestigen"),selection?.isCompleted==false,true){selectedOrigin="MANUAL";confirmed=c to posters[c.handle];selection?.complete(c);review=null}
                MatchReviewAction(tr("Herstellen"),androidx.compose.material.icons.Icons.Default.Refresh,tr("Herstellen"),rejected.isNotEmpty()){rejected.clear();review=null}
            }
        })
    }
    if(busy || choices.isNotEmpty())TextButton(onClick={confirmed=null;cancelled=true}){Text(tr("Metadata annuleren"))}
    if(cancelled || status!=null && !quiet){
        status?.let{Text(it,style=MaterialTheme.typography.bodySmall)}
        confirmed?.let{(c,_)->Text(tr("Je keuze is onthouden: {0}. Je hoeft niet opnieuw te kiezen.",c.title+(c.year?.let{" ($it)"} ?: "")),style=MaterialTheme.typography.bodySmall)}
        Row{
            TextButton(onClick={cancelled=false;retry++}){Text(tr("Opnieuw proberen"))}
            TextButton(onClick=onConfigure){Text(tr("Metadata instellen"))}
        }
    }
}
