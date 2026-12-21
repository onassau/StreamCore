package nl.streamcore

import androidx.compose.foundation.layout.*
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
    @Synchronized fun blocked(key:String):Boolean{
        val now=android.os.SystemClock.elapsedRealtime()
        negative.entries.removeAll{it.value<=now}
        return (negative[key] ?: 0L)>now
    }
    @Synchronized fun suppress(key:String,ms:Long){
        negative[key]=android.os.SystemClock.elapsedRealtime()+ms
        while(negative.size>256)negative.remove(negative.keys.first())
    }
    @Synchronized fun clear(key:String){negative.remove(key)}
}
@Composable internal fun AutomaticMetadataPanel(media:Media,language:String,sources:List<String>,onDiagnostic:(String)->Unit={},onConfigure:()->Unit){
    val context=LocalContext.current.applicationContext
    val revision by MetadataPreferences.changes.collectAsState()
    val learned=rememberTitleRules()
    val enabled=remember(revision){MetadataPreferences(context).automatic()}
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
    var visualProof by remember(key){mutableStateOf<List<PosterFingerprint>?>(null)}
    LaunchedEffect(enabled,status,busy,visualReason){onDiagnostic(if(!enabled)"Automatische metadata uit" else visualReason.ifBlank{status ?: if(busy)"Metadata ophalen" else "Geen actieve metadatakeuze"})}
    if(!enabled)return
    val offered=posters.toMap()
    LaunchedEffect(key,choices,offered,posterRevision,selection,learned,prefetchComplete,sources){
        val pick=selection ?: return@LaunchedEffect
        val prefs=ResourcePreferences(context)
        if(prefs.posterMode()==0 || requiresTitleReview(media,learned) || media.identity().conflict || choices.isEmpty()){
            visualReason="Posterherkenning uit of titel-/jaarcontrole vereist";return@LaunchedEffect
        }
        val result=try{withContext(Dispatchers.IO){
            val db=CatalogDb.open(context);val crypto=Store(context).catalogCrypto()
            val row=db.catalog().playableRow(media.source,media.kind.name,media.id) ?: return@withContext null
            if(posterLocator(crypto,crypto.media(row))!=posterLocator(crypto,media))return@withContext null
            val references=confirmedPosterReferences(context,db,crypto,media,sources)
            if(references.isEmpty())return@withContext null
            val images=offered.mapNotNull{(handle,encoded)->
                val bitmap=decodeMetadataPoster(encoded) ?: return@mapNotNull null
                try{bitmapFingerprint(bitmap)?.let{handle to it}}finally{bitmap.recycle()}
            }.toMap()
            rankPosterMatches(presentationMetadataQuery(media,language,learned),choices,references,images,prefetchComplete) to references
        }}catch(e:CancellationException){throw e}catch(_:Exception){null}
        visualReason=if(prefs.posterMode()!=PosterMatching.AUTO)"Observeren: automatische metadatakeuze uit" else result?.first?.reason?.ifBlank{"Beeldmatch automatisch geaccepteerd"} ?: "Referentieposter nog niet beschikbaar"
        visualRecommended=result?.first?.recommended?.handle
        val automatic=result?.first?.automatic
        if(prefs.posterMode()==PosterMatching.AUTO && automatic!=null && !pick.isCompleted){
            visualProof=result?.second;selectedOrigin="AUTO_VISUAL";pick.complete(automatic)
        }
    }
    LaunchedEffect(key,retry,enabled,cancelled,revision,learned){
        status=null;busy=false;choices=emptyList();recommended=null;visualRecommended=null;visualReason="";prefetchComplete=false;visualProof=null;posters.clear();selection=null
        if(cancelled)return@LaunchedEffect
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
        if(cached.first?.stale==false)return@LaunchedEffect
        if(cached.first!=null && cached.second==null){status="Opgeslagen metadata is verouderd. Vernieuw de match handmatig.";return@LaunchedEffect}
        if(choice==null){status="Koppel een metadata-app om automatisch te verrijken.";return@LaunchedEffect}
        val gateKey=key+":"+choice.component.flattenToString()+":"+choice.fingerprint
        if(DetailLookupGate.blocked(gateKey)){status="Tijdelijke pauze voor deze titel. Handmatig zoeken blijft mogelijk.";return@LaunchedEffect}
        DetailLookupGate.mutex.lock()
        val connection=MetadataServiceClient(context,choice)
        try{
            busy=true
            connection.connect();connection.status()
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
                var result=connection.search(query)
                var ranked=rankMetadataMatches(query,result.candidates)
                if(query.year!=null && ranked.automatic==null &&
                    ranked.choices.none{it.year==query.year && listOfNotNull(it.title,it.originalTitle).any{t->SearchNormalizer.normalize(t)==SearchNormalizer.normalize(query.title)}}){
                    result=connection.search(query.copy(year=null))
                    ranked=rankMetadataMatches(query,result.candidates)
                }
                if(ranked.choices.isEmpty()){
                    DetailLookupGate.suppress(gateKey,300_000L);status="Geen matches gevonden.";return@LaunchedEffect
                }
                val selected=ranked.automatic?.takeUnless{requiresTitleReview(media,learned)} ?: run{
                    val pick=CompletableDeferred<HeadlessCandidate>()
                    selection=pick;choices=ranked.choices;recommended=ranked.recommended?.handle;busy=false
                    try{
                        // PREFETCH acknowledges scheduling, not completion. Await explicit artwork replies
                        // so missing-poster fallback never runs against merely in-flight candidates.
                        withTimeout(60_000L){
                            for(candidate in ranked.choices.take(W.MAX_PREFETCH)){
                                val bytes=try{connection.artwork(result,candidate)}
                                catch(e:TimeoutCancellationException){null}
                                catch(e:CancellationException){throw e}
                                catch(e:MetadataServiceError){if(e.status==W.RATE_LIMIT)throw e else null}
                                safePosterBase64(bytes)?.let{posters[candidate.handle]=it}
                            }
                        }
                    }catch(e:TimeoutCancellationException){/* artwork optional */}
                    catch(e:CancellationException){throw e}
                    catch(e:MetadataServiceError){if(e.status==W.RATE_LIMIT)throw e}
                    catch(_:Exception){/* artwork optional */}
                    prefetchComplete=true
                    val chosen=withTimeout(240_000L){pick.await()}
                    selection=null;choices=emptyList();busy=true
                    chosen
                }
                val loaded=connection.details(result,selected)
                loaded.copy(posterBase64=loaded.posterBase64 ?: posters[selected.handle])
            }
            ensureActive()
            withContext(Dispatchers.IO){
                val proof=visualProof.takeIf{selectedOrigin=="AUTO_VISUAL" && cached.second==null}
                val proofRevision=IdentityPublication.scopedChanges.value
                if(proof!=null && confirmedPosterReferences(context,CatalogDb.open(context),Store(context).catalogCrypto(),media,sources)!=proof)
                    throw IllegalStateException("Visual evidence changed")
                cache.save(key,record,identity=MetadataFilterIdentity.from(media),language=language,
                    match=RememberedMetadataMatch.from(choice,record,media.identity().year,selectedOrigin),refreshOf=cached.first,expectedMatch=cached.second,requireUnchanged=true,
                    guard={proof==null || (IdentityPublication.scopedChanges.value==proofRevision &&
                        ResourcePreferences(context).posterMode()==PosterMatching.AUTO && MetadataPreferences(context).automatic() &&
                        choice==ExtensionPreference(context).read())})
            }
            DetailLookupGate.clear(gateKey)
            status=null
        }catch(e:TimeoutCancellationException){status="Metadata-opdracht verlopen. Probeer opnieuw."}
        catch(e:CancellationException){throw e}
        catch(e:Exception){
            status=extensionError(e)
            if(e is MetadataServiceError && e.status==W.RATE_LIMIT)
                DetailLookupGate.suppress(gateKey,e.retrySeconds.coerceIn(1L,3600L)*1000L)
            else DetailLookupGate.suppress(gateKey,30_000L)
        }finally{
            connection.close();DetailLookupGate.mutex.unlock();busy=false;choices=emptyList();selection=null;posters.clear()
        }
    }
    if(busy){LinearProgressIndicator(Modifier.fillMaxWidth());Text("Metadata ophalen…",style=MaterialTheme.typography.bodySmall)}
    if(choices.isNotEmpty()){
        Text("Welke versie bedoel je?",style=MaterialTheme.typography.titleMedium)
        choices.forEach{c->
            OutlinedButton(onClick={if(selection?.isCompleted==false){selectedOrigin="MANUAL";selection?.complete(c)}},modifier=Modifier.fillMaxWidth()){
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Box(Modifier.width(90.dp).height(135.dp)){
                        MetadataPosterPreview(posters[c.handle])
                    }
                    Column(Modifier.weight(1f)){
                        Text(c.title+" · "+(c.year?.toString() ?: "jaar onbekend"))
                        if(c.handle==(visualRecommended ?: recommended))Text(if(c.handle==visualRecommended)"Aanbevolen · beeldmatch" else "Aanbevolen",color=MaterialTheme.colorScheme.primary)
                        c.rating?.let{Text(String.format(java.util.Locale.getDefault(),"★ %.1f/10",it))}
                        if(c.overview.isNotBlank())Text(c.overview,style=MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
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
