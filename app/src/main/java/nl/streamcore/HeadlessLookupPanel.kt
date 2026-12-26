package nl.streamcore

import kotlinx.coroutines.sync.withLock

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.streamcore.ipc.MetadataWire as W

internal fun extensionError(e:Exception):String=when{
    e is TimeoutCancellationException->tr("Metadata-app reageert niet op tijd.")
    e is MetadataServiceError->when(e.status){
        W.UNPAIRED->tr("Koppel de metadata-app eenmalig.")
        W.SETUP_REQUIRED->tr("Configureer de metadata-app.")
        W.INCOMPATIBLE->tr("Niet-ondersteunde protocolversie.")
        W.BUSY->tr("Metadata-app is bezig. Probeer opnieuw.")
        W.EXPIRED->tr("Zoekresultaten verlopen. Zoek opnieuw.")
        W.REJECTED->tr("Metadata-app heeft het verzoek geweigerd. Controleer de instellingen.")
        W.RATE_LIMIT->tr("Tijdelijke aanvraaglimiet. Probeer over {0} seconden opnieuw.",e.retrySeconds)
        else->tr("Metadata ophalen mislukt.")
    }
    else->tr("Metadata ophalen mislukt.")
}

@Composable internal fun HeadlessLookupPanel(media:Media,query:MetadataQuery,guard:(suspend ()->Boolean)?=null,onSaved:(MetadataRecord)->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val prefs=remember(context){ExtensionPreference(context)}
    var chosen by remember{mutableStateOf(prefs.read())}
    var available by remember{mutableStateOf(discoverMetadataServices(context))}
    var client by remember(media.source,media.id,query.language){mutableStateOf<MetadataServiceClient?>(null)}
    var job by remember{mutableStateOf<Job?>(null)}
    var result by remember{mutableStateOf<HeadlessSearch?>(null)}
    var busy by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf<String?>(null)}
    var setupRequired by remember{mutableStateOf(false)}
    var automatic by remember{mutableStateOf(MetadataPreferences(context).automatic())}
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){
        setupRequired=false
        MetadataPreferences.connectionChanged()
        message=if(it.resultCode==android.app.Activity.RESULT_OK)tr("Koppeling opgeslagen. Je kunt nu zoeken zonder appwissel.") else tr("Koppeling niet voltooid.")
    }
    fun resetSession(){
        val previous=client;client=null
        job?.cancel();job=null
        previous?.close();result=null;busy=false
    }
    val levels by PriorityExecution.paused.collectAsState()
    val globalPause by ProcessTrace.executionPaused.collectAsState()
    val stopped=0 in levels || globalPause
    LaunchedEffect(stopped){if(stopped)resetSession()}
    DisposableEffect(media.source,media.id,query.language){
        onDispose{job?.cancel();client?.close()}
    }
    if(available.isEmpty()){
        Text(tr("Geen compatibele achtergrondservice gevonden."),style=MaterialTheme.typography.bodySmall)
        TextButton(onClick={available=discoverMetadataServices(context)}){Text(tr("Opnieuw detecteren"))}
        return
    }
    Text(tr("Metadata op de achtergrond"),style=MaterialTheme.typography.titleSmall)
    if(chosen==null){
        if(prefs.hasSelection())Text(tr("Eerdere app niet meer beschikbaar of signing gewijzigd. Kies opnieuw."),style=MaterialTheme.typography.bodySmall)
        Text(tr("Kies één app. Je keuze wordt lokaal onthouden; alleen titel, type, jaar en taal worden gedeeld."),style=MaterialTheme.typography.bodySmall)
        available.forEach{item->
            OutlinedButton(onClick={
                if(prefs.choose(item)){chosen=item;setupRequired=true;message=null}
                else message=tr("App-identiteit kon niet worden gecontroleerd.")
            },modifier=Modifier.fillMaxWidth()){
                Text(item.label)
            }
        }
    }else{
        val item=chosen!!
        Text(tr("Gekozen app: ")+item.label,style=MaterialTheme.typography.bodySmall)
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
            Checkbox(checked=automatic,onCheckedChange={automatic=it;MetadataPreferences(context).setAutomatic(it)})
            Text(tr("Automatisch ophalen bij openen details"))
        }
        Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
            TextButton(enabled=!busy,onClick={
                resetSession();val intent=extensionSetupIntent(context,item)
                if(intent==null)message=tr("Geen compatibel configuratiescherm.")
                else try{launcher.launch(intent)}catch(_:Exception){message=tr("Configuratie openen mislukt.")}
            }){Text(if(setupRequired)tr("Koppelen / instellen") else tr("Instellen"))}
            TextButton(enabled=!busy,onClick={
                resetSession();prefs.clear();chosen=null;setupRequired=false
                available=discoverMetadataServices(context);message=null
            }){Text(tr("Andere app"))}
        }
        Button(enabled=!busy && !stopped && query.valid(),onClick={
            resetSession();busy=true;message=null;setupRequired=false
            val connection=MetadataServiceClient(context,item)
            client=connection
            job=scope.launch{
                val trace=ProcessTrace.begin(ProcessTrace.media(media,"P0",query.language),tr("Handmatig zoeken"))
                connection.trace(trace)
                var outcome=TraceResult.CANCELLED;var traceReason=tr("Geannuleerd")
                try{
                    val found=DetailLookupGate.mutex.withLock{connection.connect();connection.status();connection.search(query)}
                    if(client!==connection)return@launch
                    result=found
                    outcome=TraceResult.SUCCESS;traceReason=tr("Zoekresultaten: ")+found.candidates.size
                    if(result?.candidates.isNullOrEmpty()){
                        message=tr("Geen matches. Pas titel of jaar aan.")
                        connection.close();client=null
                    }
                }catch(e:TimeoutCancellationException){outcome=TraceResult.FAILED;traceReason=ProcessTrace.failure(e);if(client===connection){message=extensionError(e);client=null};connection.close()}
                catch(e:CancellationException){connection.close();throw e}
                catch(e:Exception){
                    outcome=TraceResult.FAILED;traceReason=ProcessTrace.failure(e)
                    if(client===connection){message=extensionError(e);setupRequired=e is MetadataServiceError && e.status in setOf(W.UNPAIRED,W.SETUP_REQUIRED);client=null}
                    connection.close()
                }finally{ProcessTrace.finish(trace,outcome,traceReason);if(client===connection || client==null)busy=false}
            }
        },modifier=Modifier.fillMaxWidth()){Text(tr("Zoeken binnen StreamCore"))}
        result?.let{s->
            Text(tr("Match beoordelen"),style=MaterialTheme.typography.titleSmall)
            val candidates=if(query.year==null)s.candidates.sortedWith(
                compareByDescending<HeadlessCandidate>{SearchNormalizer.normalize(it.title)==SearchNormalizer.normalize(query.title) ||
                    it.originalTitle?.let{original->SearchNormalizer.normalize(original)==SearchNormalizer.normalize(query.title)}==true}
                    .thenByDescending{it.year ?: 0}) else s.candidates
            val posters=remember(s){mutableStateMapOf<String,String>()}
            var fetching by remember(s){mutableStateOf(true)}
            LaunchedEffect(s,stopped){
                if(stopped)return@LaunchedEffect
                try{val connection=client ?: return@LaunchedEffect
                    ProcessTrace.run(ProcessTrace.media(media,"P0",query.language).copy(type=TraceType.POSTER),tr("Handmatige kandidaatposters"),{v->if(v.complete)TraceResult.SUCCESS to tr("Posters gecontroleerd") else TraceResult.FAILED to tr("Onvolledig posterantwoord")}){DetailLookupGate.mutex.withLock{collectCandidatePosters(connection,s,candidates){handle,encoded->posters[handle]=encoded}}}
                }catch(e:CancellationException){throw e}catch(_:Exception){}finally{fetching=false}
            }
            var review by remember(s){mutableStateOf<HeadlessCandidate?>(null)}
            val rejected=remember(s){mutableStateListOf<String>()}
            fun confirm(c:HeadlessCandidate){
                    val connection=client ?: return
                    if(stopped)return
                    busy=true;message=null
                    job=scope.launch{
                        val trace=ProcessTrace.begin(ProcessTrace.media(media,"P0",query.language),tr("Handmatige keuze ophalen"))
                        connection.trace(trace)
                var outcome=TraceResult.CANCELLED;var traceReason=tr("Geannuleerd")
                        try{
                            val record=DetailLookupGate.mutex.withLock{connection.details(s,c)}
                            withContext(Dispatchers.IO){
                                val cache=MetadataCache(MetadataCacheDb.get(context),Store(context).catalogCrypto(),CatalogDb.open(context))
                                val key=metadataCacheKey(media,query.language)
                                val approved=RememberedMetadataMatch.from(item,record,media.identity().year)
                                val current=cache.readState(key)
                                val prior=cache.match(key)
                                val committed=cache.save(key,record,identity=MetadataFilterIdentity.from(media),language=query.language,
                                    match=approved,refreshOf=current,expectedMatch=prior,requireUnchanged=true,
                                    guard={ExtensionPreference(context).read()==item && item.trusted(context) &&
                                        (guard?.invoke() ?: true)})
                                check(committed && cache.match(key)==approved) { "Manual confirmation not persisted" }
                            }
                            outcome=TraceResult.SUCCESS;traceReason=tr("Handmatig bevestigd")
                            if(client===connection){onSaved(record);message=tr("Match opgeslagen.")}
                        }catch(e:TimeoutCancellationException){outcome=TraceResult.FAILED;traceReason=ProcessTrace.failure(e);if(client===connection)message=extensionError(e)}
                        catch(e:CancellationException){throw e}
                        catch(e:Exception){outcome=TraceResult.FAILED;traceReason=ProcessTrace.failure(e);if(client===connection)message=extensionError(e)}
                        finally{ProcessTrace.finish(trace,outcome,traceReason);connection.close();if(client===connection){client=null;result=null;busy=false}}
                    }
            }
            candidates.filter{it.handle !in rejected}.forEach{c->
                MatchSuggestionCard(enabled=!busy && !fetching,recommended=c==rankMetadataMatches(query,candidates).recommended,onClick={review=c}){
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    MetadataPosterPreview(posters[c.handle])
                    Column(Modifier.weight(1f)){
                        Text(c.title+" · "+(c.year?.toString() ?: tr("jaar onbekend")))
                        c.rating?.let{Text(String.format(java.util.Locale.getDefault(),"★ %.1f/10",it),style=MaterialTheme.typography.bodySmall)}
                        if(c.overview.isNotBlank())Text(c.overview,style=MaterialTheme.typography.bodySmall)
                    }
                    }
                }
            }
            if(rejected.isNotEmpty())TextButton(onClick={rejected.clear()}){Text(tr("Afwijzingen herstellen"))}
            review?.let{c->
                AlertDialog(onDismissRequest={review=null},title={Text(tr("Match beoordelen"))},text={
                    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                        MetadataPosterComparison(media,posters[c.handle])
                        Text(c.title+" · "+(c.year?.toString() ?: tr("jaar onbekend")))
                        Text(c.overview,style=MaterialTheme.typography.bodySmall)
                    }
                },confirmButton={
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
                        MatchReviewAction(tr("Terug"),androidx.compose.material.icons.Icons.Default.ArrowBack,tr("Terug"),true){review=null}
                        MatchReviewAction(tr("Afwijzen"),androidx.compose.material.icons.Icons.Default.Close,tr("Afwijzen"),true){rejected.add(c.handle);review=null}
                        MatchReviewAction(tr("Bevestigen"),androidx.compose.material.icons.Icons.Default.Check,tr("Bevestigen"),!busy,true){review=null;confirm(c)}
                        MatchReviewAction(tr("Herstellen"),androidx.compose.material.icons.Icons.Default.Refresh,tr("Herstellen"),rejected.isNotEmpty()){rejected.clear();review=null}
                    }
                })
            }
        }
    }
    if(busy){
        LinearProgressIndicator(Modifier.fillMaxWidth())
        TextButton(onClick={resetSession();message=tr("Geannuleerd.")}){Text(tr("Annuleren"))}
    }
    message?.let{Text(it,style=MaterialTheme.typography.bodySmall)}
}
