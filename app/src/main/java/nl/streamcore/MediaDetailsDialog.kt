package nl.streamcore

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock

@Composable internal fun MetadataFacts(details:MetadataDetails?){
    if(details==null)return
    if(details.genres.isNotEmpty())Text("Genres: "+details.genres.joinToString(" · "))
    details.runtime?.let{Text("Speelduur: $it min")}
    details.originalLanguage?.let{Text("Originele taal: $it")}
    details.certification?.let{Text("Classificatie: "+it+(details.certificationRegion?.let{region->" ($region)"} ?: ""))}
    details.seasons?.let{Text("Seizoenen volgens metadata: $it")}
}
@Composable internal fun ImmersiveDetailsHeader(media:Media,source:Source?,visual:MetadataVisual?,compact:Boolean){
    val record=visual?.record
    val encoded=record?.details?.backdropBase64
    var viewer by remember(media.source,media.id){mutableStateOf<Int?>(null)}
    var backdrop by remember(media.source,media.id,encoded){mutableStateOf<ImageBitmap?>(null)}
    LaunchedEffect(media.source,media.id,encoded){
        backdrop=withContext(Dispatchers.IO){decodeMetadataPoster(encoded,landscape=true)?.asImageBitmap()}
    }
    val surface=MaterialTheme.colorScheme.surface
    Column(Modifier.fillMaxWidth()){
        if(!compact && backdrop!=null){
            Box(Modifier.fillMaxWidth().aspectRatio(16f/9f).clip(MaterialTheme.shapes.medium).clickable{viewer=1}){
                Image(backdrop!!,contentDescription="Achtergrondillustratie",modifier=Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Transparent,surface))))
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically){
            MetadataCardArtwork(media,source,visual,Modifier.width(90.dp).height(135.dp).clickable{viewer=0})
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                val text=rememberMetadataCardText(media,record,full=true)
                Text(text.title,style=MaterialTheme.typography.headlineSmall)
                Text(text.detail,style=MaterialTheme.typography.bodySmall)
                if(visual?.stale==true)Text("Laatst bekende metadata · verouderd",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.tertiary)
                record?.details?.runtime?.let{Text("$it min",style=MaterialTheme.typography.bodySmall)}
                record?.details?.genres?.takeIf{it.isNotEmpty()}?.let{
                    Text(it.take(4).joinToString(" · "),style=MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    viewer?.let{ArtworkViewer(media,source,visual,backdrop,it){viewer=null}}
}

private data class LocalDetailResult(val versions:List<LocalStreamVersion>,val episodes:List<Media>,
    val evidence:PlaybackEvidence,val truncated:Boolean,val currentVisible:Boolean,val currentOutside:Boolean)

@Composable internal fun DetailSection(title:String,initiallyOpen:Boolean=false,content:@Composable ()->Unit){
    var open by rememberSaveable(title){mutableStateOf(initiallyOpen)}
    Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().clickable{open=!open}.padding(vertical=10.dp),
            verticalAlignment=Alignment.CenterVertically){
            Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
            Icon(if(open)Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                if(open)"Inklappen" else "Uitklappen")
        }
        if(open)content()
    }
}
@Composable internal fun StreamVersionCard(version:LocalStreamVersion,sourceName:String,
    tracks:StreamTrackSnapshot?,position:Long=0L,play:()->Unit,review:(()->Unit)?=null,rank:StreamRank?=null,progress:WatchProgress?=null,reference:Media?=null,watchActions:(@Composable (()->Unit)->Unit)?=null,expandedDetails:Boolean=false,source:Source?=null,preferences:PlaybackPreferences?=null,original:String?=null){
    val m=version.media
    Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=
        if(rank?.recommended==true)MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)){
        val provider=remember(m.title,m.group){providerTitle(m.title,m.group)}
        val observed=tracks?.takeIf{it.fresh(System.currentTimeMillis())}
        val technical=buildList{
            observed?.height?.takeIf{it>0}?.let{add("${it}p")}
            observed?.videoCodec?.takeIf{it.isNotBlank()}?.let{add(it)}
            if(observed?.hdr==true)add("HDR")
            observed?.codec?.takeIf{it.isNotBlank()}?.let{codec->
                add(listOf(codec,when(observed?.channels){2->"stereo";6->"5.1";8->"7.1";else->""}).filter{it.isNotBlank()}.joinToString(" "))
            }
            if(observed==null)addAll(provider.technical)
        }.distinct()
        val state=when(version.confidence){
            LocalVersionConfidence.CURRENT->"Huidige versie"
            LocalVersionConfidence.CONFIRMED->"Automatisch bevestigd"
            LocalVersionConfidence.USER_CONFIRMED->"Door jou bevestigd"
            LocalVersionConfidence.POSTER_CONFIRMED->"Automatisch bevestigd · beeldmatch"
            LocalVersionConfidence.POSSIBLE->"Mogelijke match · controleer zelf"
            LocalVersionConfidence.REVIEW_REQUIRED->"Herbeoordeling nodig"
            LocalVersionConfidence.REJECTED->"Afgewezen"
        }
        val showMatchWarning=version.confidence in setOf(LocalVersionConfidence.POSSIBLE,LocalVersionConfidence.REVIEW_REQUIRED,LocalVersionConfidence.REJECTED)
        Column(Modifier.fillMaxWidth().padding(10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
            PosterWithProgress(Modifier.width(64.dp).aspectRatio(2f/3f),progress?.fraction()){art->
                ProviderArtwork(m,source,art)
            }
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                if(rank?.recommended==true)Text("Aanbevolen",style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
                rank?.blocked?.let{Text(it,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)}
                Text(m.group.ifBlank{"Zonder groep"},style=MaterialTheme.typography.titleSmall)
                if(technical.isNotEmpty())Text(technical.joinToString(" · "),style=MaterialTheme.typography.bodySmall)
                if(showMatchWarning)Text(state,style=MaterialTheme.typography.labelSmall)
                if(version.outsideFilters)Text("Buiten actieve browsefilters",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.tertiary)
                if(m.kind!=MediaKind.SERIES){
                    val audio=observed?.audio ?: provider.claims.filter{it.kind==ProviderLanguageKind.AUDIO}.map{it.language}
                    val subs=observed?.subtitles ?: provider.claims.filter{it.kind in setOf(ProviderLanguageKind.SUBTITLE,ProviderLanguageKind.BURNED_IN)}.map{it.language}
                    TrackLanguageBadges("Audio",audio,preferences?.let{preferredLanguageOrder(it.audio,it.audio2,original)}.orEmpty(),original,observed==null)
                    TrackLanguageBadges("Ondertiteling",subs,preferences?.let{preferredLanguageOrder(it.subtitles,it.subtitles2,null)}.orEmpty(),null,observed==null)
                }else Text("Talen verschillen per aflevering.",style=MaterialTheme.typography.labelSmall)
                if(m.kind==MediaKind.MOVIE)DetailWatchProgress(progress?.position ?: position,progress?.fraction(),progress?.duration,showBar=false)
            }
            Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
                rank?.score?.let{points->
                    Text("$points",style=MaterialTheme.typography.headlineSmall,color=MaterialTheme.colorScheme.primary,
                        modifier=Modifier.align(Alignment.CenterHorizontally))
                }
                FilledIconButton(onClick=play,modifier=Modifier.size(48.dp),shape=MaterialTheme.shapes.small){
                    Icon(Icons.Default.PlayArrow,if(m.kind==MediaKind.SERIES)"Seizoenen en afleveringen openen" else if(position>0L)"Verder kijken" else "Afspelen")
                }
                if(review!=null || watchActions!=null){
                    var open by remember{mutableStateOf(false)}
                    Box{
                        IconButton(onClick={open=true}){Icon(Icons.Default.MoreVert,"Streamopties")}
                        DropdownMenu(open,{open=false}){
                            watchActions?.invoke{open=false}
                            if(review!=null)DropdownMenuItem(text={Text("Match beoordelen / wijzigen")},onClick={open=false;review()})
                        }
                    }
                }
            }
        }
        if(expandedDetails){
            HorizontalDivider()
            Text(sourceName,style=MaterialTheme.typography.labelSmall)
            Text(m.title,style=MaterialTheme.typography.labelSmall)
            val origin=remember(m){streamOrigin(m,null)}
            Text(origin.providerId?.let{"Provider-ID: "+it} ?: "Ref: "+origin.localRef,style=MaterialTheme.typography.labelSmall)
            if(reference!=null && version.confidence!=LocalVersionConfidence.CURRENT && m.kind==MediaKind.MOVIE)Text(streamUrlComparisonLabel(reference.url,m.url),style=MaterialTheme.typography.labelSmall)
            listOfNotNull(m.identity().year?.toString(),state.takeUnless{showMatchWarning}).joinToString(" · ").takeIf{it.isNotBlank()}?.let{Text(it,style=MaterialTheme.typography.labelSmall)}
            version.posterHint?.let{Text(it,style=MaterialTheme.typography.labelSmall)}
            if(provider.claims.isNotEmpty())Text("Bronlabels: "+provider.claims.joinToString(" · "){it.label()},style=MaterialTheme.typography.labelSmall)
            if(provider.technical.isNotEmpty())Text("Techniek (provider): "+provider.technical.joinToString(" · "),style=MaterialTheme.typography.labelSmall)
            Text(if(observed==null)"Nog geen recente trackinformatie" else "Waargenomen bij eerdere weergave",style=MaterialTheme.typography.labelSmall)
            rank?.reasons?.takeIf{it.isNotEmpty()}?.let{Text(it.joinToString(" · "),style=MaterialTheme.typography.bodySmall)}
        }

        }
    }
}

@Composable private fun MatchReviewDialog(reference:Media,candidate:LocalStreamVersion,sourceFor:(Media)->Source?,visual:MetadataVisual?,busy:Boolean,
    dismiss:()->Unit,decide:(String)->Unit){
    val candidateVisual=rememberMetadataVisual(candidate.media)
    var info by remember{mutableStateOf(false)}
    Dialog(onDismissRequest={if(!busy)dismiss()},properties=DialogProperties(usePlatformDefaultWidth=false,securePolicy=protectedCapturePolicy())){
        Surface(Modifier.fillMaxWidth().padding(12.dp),shape=MaterialTheme.shapes.large){
            Column(Modifier.padding(12.dp).heightIn(max=640.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text("Dezelfde film of serie?",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    IconButton(onClick={info=true}){Icon(Icons.Default.Info,"Toelichting en bewijs")}
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Text("Te beoordelen",style=MaterialTheme.typography.labelMedium)
                        ProviderArtwork(candidate.media,sourceFor(candidate.media),Modifier.fillMaxWidth().aspectRatio(2f/3f))
                        Text(candidate.media.title,maxLines=3,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelSmall)
                    }
                    Icon(Icons.Default.CompareArrows,null,Modifier.size(20.dp))
                    Column(Modifier.weight(1f)){
                        Text("Huidige stream",style=MaterialTheme.typography.labelMedium)
                        ProviderArtwork(reference,sourceFor(reference),Modifier.fillMaxWidth().aspectRatio(2f/3f))
                        Text(reference.title,maxLines=3,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelSmall)
                    }
                    Column(Modifier.weight(1f)){
                        Text("Metadata",style=MaterialTheme.typography.labelMedium)
                        val poster=visual?.poster ?: candidateVisual?.poster
                        if(poster!=null)Image(poster,"Metadata-poster",Modifier.fillMaxWidth().aspectRatio(2f/3f),contentScale=ContentScale.Fit)
                        else Box(Modifier.fillMaxWidth().aspectRatio(2f/3f),contentAlignment=Alignment.Center){Text("Niet beschikbaar",style=MaterialTheme.typography.labelSmall)}
                        Text((visual?.record ?: candidateVisual?.record)?.title.orEmpty(),maxLines=3,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelSmall)
                    }
                }
                candidate.posterHint?.let{Text(it,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)}
                if(!candidate.reviewAllowed)Text("Tegenstrijdige gegevens · bekijk toelichting",color=MaterialTheme.colorScheme.error)
                if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
                    MatchReviewAction("Terug",Icons.Default.ArrowBack,"Weet ik niet / annuleren",!busy,onClick=dismiss)
                    MatchReviewAction("Afwijzen",Icons.Default.Close,"Geen match",!busy,onClick={decide("REJECT")})
                    MatchReviewAction("Bevestigen",Icons.Default.Check,"Dezelfde titel",!busy&&candidate.reviewAllowed,true){decide("CONFIRM")}
                    MatchReviewAction("Herstellen",Icons.Default.Refresh,"Beslissing herstellen",!busy&&candidate.confidence in setOf(LocalVersionConfidence.USER_CONFIRMED,LocalVersionConfidence.REJECTED,LocalVersionConfidence.REVIEW_REQUIRED)){decide("RESET")}
                }
            }
        }
    }
    if(info)AlertDialog(onDismissRequest={info=false},properties=DialogProperties(securePolicy=protectedCapturePolicy()),title={Row(verticalAlignment=Alignment.CenterVertically){Text("Toelichting",Modifier.weight(1f));IconButton(onClick={info=false}){Icon(Icons.Default.Close,"Sluiten")}}},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
            for((m,v) in listOf(candidate.media to candidateVisual,reference to visual)){
                Text(m.title,style=MaterialTheme.typography.titleSmall)
                Text(sourceFor(m)?.name.orEmpty()+" · "+m.group)
                Text(m.identity().year?.toString() ?: "Jaar onbekend")
                if(reference.kind==MediaKind.MOVIE)PrivateStreamUrl(m)
                v?.poster?.let{Image(it,"Eigen metadata-poster",Modifier.width(90.dp).aspectRatio(2f/3f),contentScale=ContentScale.Fit)}
                v?.record?.let{Text(it.title+" · "+(it.year?.toString() ?: "Jaar onbekend"))}
            }
            if(reference.kind==MediaKind.MOVIE)Text(streamUrlComparisonLabel(reference.url,candidate.media.url))
            Text("Vergelijk de originele streams. Afwijkende posters kunnen een andere productie of alternatieve illustratie betekenen. Metadata wordt niet overgedragen. Bij tegenstrijdige gegevens eerst metadata corrigeren.")
        }
    },confirmButton={TextButton(onClick={info=false}){Text("Sluiten")}})
}

/** Playback and local candidate discovery never require an external match. */
@Composable internal fun MediaDetailsDialog(media:Media,vm:MainModel,scope:CatalogBrowseScope?=null,chooserOnly:Boolean=false,visibleDialog:Boolean=true,onClose:()->Unit){
    val context=LocalContext.current.applicationContext
    val visual=rememberMetadataVisual(media)
    val record=visual?.record
    val revision by MetadataPreferences.changes.collectAsState()
    val language=remember(context,revision){MetadataPreferences(context).language()}
    val enabled=vm.sources.filter{it.enabled}
    val ids=enabled.map{it.id}
    val source=enabled.find{it.id==media.source}
    var edit by rememberSaveable(media.source,media.id){mutableStateOf(false)}
    var manualOpened by remember(media.source,media.id){mutableStateOf(false)}
    var menu by remember{mutableStateOf(false)}
    var matchingInfo by remember(media.source,media.id){mutableStateOf(false)}
    var matchingReasons by remember(media.source,media.id){mutableStateOf<List<String>>(emptyList())}
    var metadataReason by remember(media.source,media.id){mutableStateOf("")}
    var local by remember(media.source,media.id){mutableStateOf<LocalDetailResult?>(null)}
    var failed by remember(media.source,media.id){mutableStateOf(false)}
    var compact by rememberSaveable(media.source,media.id,chooserOnly){mutableStateOf(chooserOnly)}
    var review by remember(media.source,media.id){mutableStateOf<LocalStreamVersion?>(null)}
    var reviewBusy by remember{mutableStateOf(false)}
    var reviewError by remember{mutableStateOf<String?>(null)}
    var refresh by remember{mutableIntStateOf(0)}
    val coroutine=rememberCoroutineScope()
    val publication by IdentityPublication.session.collectAsState()
    val posterRevision by PosterEvidence.changes.collectAsState()
    val visibleKeys by remember(media.kind,media.identity().key,ids,publication){vm.dao.observeCanonicalDetailKeys(media.kind.name,media.identity().key,ids,media.source,media.id,publication,identitySourceScope(ids))}.collectAsState(initial=emptyList())
    LaunchedEffect(media,record?.externalId,record?.year,vm.identityEpoch,vm.identityEnabled,visibleDialog){if(visibleDialog && vm.identityEnabled)vm.identityRunner.offer(listOf(media),2)}
    LaunchedEffect(media,record,language,ids,vm.counts,scope,publication,visibleKeys,refresh,visibleDialog,posterRevision){
        if(!visibleDialog)return@LaunchedEffect
        failed=false
        try{
            local=withContext(Dispatchers.IO){
                val crypto=vm.engine.crypto
                val index=ProgressiveIdentityIndex(vm.engine.db,MetadataCacheDb.get(context),crypto){ResourcePreferences(context).posterMode()}
                val eligible=scope?.eligible(vm.dao,media.identity().key)
                val key=PhysicalCatalogKey(media.source,media.id)
                val currentVisible=vm.checkedRow(media)!=null
                val versions=index.candidatesFor(media,ids).filter{v->
                    playableDetailSource(v.media,enabled.find{it.id==v.media.source})
                }.map{v->v.copy(outsideFilters=eligible!=null && PhysicalCatalogKey(v.media.source,v.media.id) !in eligible && !(v.canonicalPeer && scope?.canonicalEligible(vm.dao,v.media)==true))}
                    .sortedWith(compareBy<LocalStreamVersion>{it.outsideFilters}.thenBy{it.confidence.ordinal}.thenBy{it.media.source}.thenBy{it.media.id})
                val rows=if(media.kind==MediaKind.SERIES && source!=null)vm.dao.detailEpisodes(media.source,media.id) else emptyList()
                val episodes=rows.mapNotNull{runCatching{crypto.media(it)}.getOrNull()}.filter{it.url.isNotBlank()}
                val evidence=Store(context).playbackEvidence(listOf(media)+versions.map{it.media})
                LocalDetailResult(versions,episodes,evidence,rows.size==200,currentVisible,eligible!=null && key !in eligible)
            }
        }catch(e:CancellationException){throw e}
        catch(_:Exception){local=null;failed=true}
    }
    val current=LocalStreamVersion(media,LocalVersionConfidence.CURRENT,outsideFilters=local?.currentOutside==true)
    val visible=visibleKeys.toSet()
    val allVersions=(listOf(current).filter{local?.currentVisible==true}+local?.versions.orEmpty()).filter{v->
        PhysicalCatalogKey(v.media.source,v.media.id) in visible && playableDetailSource(v.media,enabled.find{it.id==v.media.source})}.distinctBy{it.media.source to it.media.id}
    val allowed=allVersions.filter{!it.outsideFilters || vm.outsideBrowse}
    val versions=allowed.filter{it.confidence!=LocalVersionConfidence.REJECTED && it.confidence!=LocalVersionConfidence.REVIEW_REQUIRED}
    val rejected=allowed.filter{it !in versions}
    var inspectionStatus by remember(media.source,media.id){mutableStateOf("Niet onderzocht")}
    val inspectionEnabled=remember(context,revision){MetadataPreferences(context).inspection()}
    val inspectionPaused by PriorityExecution.paused.collectAsState()
    val inspectionGlobalPause by ProcessTrace.executionPaused.collectAsState()
    LaunchedEffect(media,source,visibleDialog,local?.currentVisible,inspectionEnabled,vm.playing,vm.busy,inspectionPaused,inspectionGlobalPause){
        if(!inspectionEnabled || !visibleDialog || chooserOnly || local?.currentVisible!=true || source==null || vm.playing!=null || vm.busy || 0 in inspectionPaused || inspectionGlobalPause)return@LaunchedEffect
        if(media.kind!=MediaKind.MOVIE || !runCatching{validateUrl(media.url,source.allowHttp).path.orEmpty().endsWith(".mkv",true)}.getOrDefault(false))return@LaunchedEffect
        if(accountBlock(vm.snapshots[source.id]?.account,System.currentTimeMillis())!=null){inspectionStatus="Providerconnectie niet beschikbaar";return@LaunchedEffect}
        val store=Store(context)
        if(withContext(Dispatchers.IO){store.readStreamTracks(listOf(media)).isNotEmpty()}){inspectionStatus="Trackgegevens lokaal beschikbaar";return@LaunchedEffect}
        inspectionStatus="MKV-header uitlezen…"
        val tracks=PriorityExecution.run(0){ProcessTrace.run(ProcessTrace.media(media,"P0",language),"MKV-header inspecteren",
            {result->if(result!=null)TraceResult.SUCCESS to "Trackmetadata opgeslagen" else TraceResult.CANCELLED to "Header onvolledig / niet beschikbaar"}){MkvInspection.inspect(media,source)}}
        if(tracks!=null){
            withContext(Dispatchers.IO){if(store.readStreamTracks(listOf(media)).isEmpty())store.saveStreamTracks(media,tracks)}
            inspectionStatus="MKV-header gelezen";refresh++
        }else inspectionStatus="Trackinformatie onbekend"
    }
    val posterCandidates=(listOf(media)+versions.filter{!it.outsideFilters}.map{it.media}.sortedWith(compareBy<Media>{it.source}.thenBy{it.id})).distinctBy{it.source to it.id}.take(8)
    val posterMode=ResourcePreferences(context).posterMode()
    var posterProgress by remember(media.source,media.id){mutableStateOf(false)}
    var posterRetry by remember(media.source,media.id){mutableIntStateOf(0)}
    val posterPausedLevels by PriorityExecution.paused.collectAsState()
    val posterExecutionPaused by ProcessTrace.executionPaused.collectAsState()
    LaunchedEffect(media.source,media.id,posterCandidates,posterMode,visibleDialog,local?.currentVisible,posterRetry,0 in posterPausedLevels,posterExecutionPaused){
        if(!visibleDialog || posterMode==0 || local?.currentVisible!=true || 0 in posterPausedLevels || posterExecutionPaused)return@LaunchedEffect
        posterProgress=true
        try{
            kotlinx.coroutines.withTimeoutOrNull(24_000L){for(m in posterCandidates){
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                if(PosterEvidence.has(context,m))continue
                ProcessTrace.awaitExecution()
                try{PriorityExecution.run(0){ProcessTrace.run(ProcessTrace.media(m,"P0",language).copy(type=TraceType.POSTER),"Originele poster controleren",{ok->TraceResult.SUCCESS to if(ok)"Poster beschikbaar" else "Geen bruikbare poster"}){PosterEvidence.ensure(context,m,enabled.find{it.id==m.source})}}}
                catch(e:CancellationException){throw e}catch(_:Exception){/* optional artwork */}
            }}
            refresh++
        }finally{posterProgress=false}
    }

    LaunchedEffect(matchingInfo,media,ids,posterRevision,refresh,record){
        if(!matchingInfo)return@LaunchedEffect
        matchingReasons=try{withContext(Dispatchers.IO){
            ProgressiveIdentityIndex(vm.engine.db,MetadataCacheDb.get(context),vm.engine.crypto){ResourcePreferences(context).posterMode()}.explainMatching(media,ids)
        }}catch(e:CancellationException){throw e}catch(_:Exception){listOf("Matchingdiagnostiek niet beschikbaar")}
    }
    fun sourceName(m:Media)=enabled.find{it.id==m.source}?.name.orEmpty()
    val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    fun play(m:Media,smart:Boolean){
        vm.entryActions.start(coroutine){
            vm.playChecked(m,if(smart)scope else null,smart,
                {lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)},failoverScope=scope)
        }
    }
    var preferences by remember(context){mutableStateOf(playbackPreferences(context,vm.profile))}
    var showProfiles by remember{mutableStateOf(false)}
    val smartEnabled=vm.smartEnabled
    val ranks=remember(versions,enabled,vm.snapshots,vm.positions,local,preferences,smartEnabled,record){
        if(!smartEnabled) emptyList() else rankStreams(versions,enabled,vm.snapshots,vm.positionsFor(versions.map{it.media}),preferences.copy(original=record?.details?.originalLanguage),
            local?.evidence ?: PlaybackEvidence(),System.currentTimeMillis())
    }
    val byMedia=remember(ranks){ranks.associateBy{it.media}}
    val ordered=remember(versions,ranks){
        val order=ranks.mapIndexed{i,r->r.media to i}.toMap()
        versions.sortedBy{order[it.media] ?: Int.MAX_VALUE}
    }
    val best=ranks.firstOrNull{it.recommended}
    val compare=ranks.count{it.score!=null}>1
    var processSettings by remember{mutableStateOf(false)}
    val detailScroll=rememberScrollState()
    val detailState=rememberSaveableStateHolder()
    if(!visibleDialog)return
    BackScreenChrome()
    detailState.SaveableStateProvider("detail"){
    Dialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=true)){
        Surface(modifier=Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.surface){
            Box(Modifier.fillMaxSize().safeDrawingPadding().navigationBarsPadding()){
            Column(Modifier.fillMaxSize().padding(horizontal=16.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    IconButton(onClick=onClose){Icon(Icons.Default.ArrowBack,"Terug")}
                    Text(if(compact)"Stream kiezen" else "Details",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    LibraryBookmark(media,vm)
                    IconButton(onClick={vm.favorite(media)}){
                        Icon(if(vm.isFavorite(media))Icons.Default.Star else Icons.Default.StarBorder,
                            if(vm.isFavorite(media))"Favoriet verwijderen" else "Favoriet toevoegen")
                    }
                    Box{
                        IconButton(onClick={menu=true}){Icon(Icons.Default.MoreVert,"Metadata-opties")}
                        DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
                            DropdownMenuItem(text={Text("Matchingblokkade uitleggen")},onClick={menu=false;matchingInfo=true})
                            DropdownMenuItem(text={Text("Metadata zoeken, wijzigen of verwijderen")},onClick={
                                menu=false;manualOpened=true;edit=true
                            })
                        }
                    }
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(detailScroll),
                    verticalArrangement=Arrangement.spacedBy(10.dp)){
                    ImmersiveDetailsHeader(media,source,visual,compact)
                    if(compact)TextButton(onClick={compact=false}){Text("Volledige details")}
                    if(media.kind==MediaKind.SERIES)vm.seriesSummary(media)?.let{SeriesProgressLabel(it,lastObserved=true)}
                    val selected=best?.media ?: versions.firstOrNull{it.confidence==LocalVersionConfidence.CURRENT}?.media ?: media
                    if(media.kind==MediaKind.MOVIE){
                        val entry=vm.progressEntry(selected)
                        DetailWatchProgress(entry?.position ?: vm.resumePosition(selected),entry?.fraction(),entry?.duration)
                    }
                    val canRetry=posterMode!=0 && versions.any{it.posterHint=="Posterbewijs nog niet beschikbaar"}
                    val direct=versions.firstOrNull{it.confidence==LocalVersionConfidence.CURRENT && !it.outsideFilters}?.media
                    val playable=best?.media ?: direct
                    val showScore=compare && best!=null
                    var scoreInfo by remember{mutableStateOf(false)}
                    val profilePicker:(@Composable ()->Unit)?=if(showScore){
                        {
                            Box{
                                TextButton(onClick={showProfiles=true},contentPadding=PaddingValues(horizontal=4.dp)){Text(preferences.profile.label+" ▾",maxLines=1,style=MaterialTheme.typography.labelSmall)}
                                DropdownMenu(expanded=showProfiles,onDismissRequest={showProfiles=false}){
                                    for(profile in PlaybackProfile.entries)DropdownMenuItem(text={Text(profile.label)},onClick={
                                        preferences=preferences.copy(profile=profile)
                                        profilePrefs(context,"player-preferences",vm.profile).edit().putString("smart-profile",profile.name).apply()
                                        showProfiles=false
                                    })
                                }
                            }
                        }
                    }else null
                    val resume=playable?.let{vm.resumePosition(it)>0L}==true
                    PlaybackActionBar(when{
                        showScore && resume->"Slim verder kijken"
                        showScore->"Slim afspelen"
                        resume->"Verder kijken"
                        else->"Afspelen"
                    },play={if(best!=null)play(media,true) else direct?.let{play(it,false)}},profile=profilePicker,enabled=playable!=null){close->
                        WatchMenuItems(vm,selected,close)
                        if(canRetry)DropdownMenuItem(text={Text("Posters opnieuw vergelijken")},onClick={close();posterRetry++})
                        if(scope!=null)DropdownMenuItem(text={Text(if(vm.outsideBrowse)"Alleen binnen actieve filters" else "Ook versies buiten actieve filters")},onClick={close();vm.setOutsideBrowse(!vm.outsideBrowse)})
                        if(showScore)DropdownMenuItem(text={Text("Uitleg streamscore")},onClick={close();scoreInfo=true})
                    }
                    if(scoreInfo)AlertDialog(onDismissRequest={scoreInfo=false},title={Text("Streamscore")},text={Text("Score tot 100 voor jouw voorkeuren. Alleen bevestigde versies binnen je filters tellen mee.")},confirmButton={TextButton(onClick={scoreInfo=false}){Text("Sluiten")}})
                    var streamDetails by rememberSaveable{mutableStateOf(false)}
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        Text("Beschikbare streams · "+versions.size,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                        TextButton(onClick={streamDetails=!streamDetails},contentPadding=PaddingValues(horizontal=4.dp)){
                            Text("Details");Icon(if(streamDetails)Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,if(streamDetails)"Inklappen" else "Uitklappen")
                        }
                    }
                    if(posterProgress)Text("Originele posters vergelijken…",style=MaterialTheme.typography.bodySmall)
                    if(scope!=null && allVersions.any{it.outsideFilters})Text("${allVersions.count{!it.outsideFilters && it.confidence !in setOf(LocalVersionConfidence.REJECTED,LocalVersionConfidence.REVIEW_REQUIRED)}} binnen filters · ${allVersions.count{it.outsideFilters && it.confidence !in setOf(LocalVersionConfidence.REJECTED,LocalVersionConfidence.REVIEW_REQUIRED)}} extra",style=MaterialTheme.typography.labelSmall)
                    if(versions.isEmpty())Text("Geen actieve lokale stream beschikbaar.")
                    ordered.forEach{v->
                        val m=v.media
                        StreamVersionCard(v,sourceName(m),local?.evidence?.tracks?.get(streamTrackKey(m)),vm.resumePosition(m),
                            play={play(m,false)},progress=vm.progressEntry(m),reference=media,rank=byMedia[m]?.takeIf{compare || it.blocked!=null},review=if(v.confidence==LocalVersionConfidence.CURRENT || v.media.identity().key!=media.identity().key)null else ({reviewError=null;review=v}),watchActions={close->WatchMenuItems(vm,m,close)},expandedDetails=streamDetails,source=enabled.find{it.id==m.source},preferences=preferences,original=record?.details?.originalLanguage)
                    }
                    if(rejected.isNotEmpty())DetailSection("Afgewezen / te beoordelen relaties · "+rejected.size){
                        rejected.forEach{v->
                            OutlinedButton(onClick={reviewError=null;review=v},modifier=Modifier.fillMaxWidth()){
                                Text(v.media.group+" · Match wijzigen")
                            }
                        }
                    }
                    reviewError?.let{Text(it,color=MaterialTheme.colorScheme.error)}
                    if(local==null && !failed)LinearProgressIndicator(Modifier.fillMaxWidth())
                    if(failed)Text("Extra lokale versies konden niet worden geladen.",style=MaterialTheme.typography.bodySmall)
                    if(local?.truncated==true)Text("Lokale resultaten zijn begrensd; de lijst kan onvolledig zijn.",style=MaterialTheme.typography.bodySmall)
                    if(!compact){
                    if(!edit && !manualOpened && source!=null)AutomaticMetadataPanel(media,language,ids,onDiagnostic={metadataReason=it}){manualOpened=true;edit=true}
                    val overview=record?.overview?.takeIf{it.isNotBlank()} ?: media.description.takeIf{it.isNotBlank()}
                    DetailSection("Samenvatting",initiallyOpen=true){
                        Text(overview ?: "Geen samenvatting beschikbaar.")
                    }
                    if(record?.details!=null)DetailSection("Film- en serie-informatie"){MetadataFacts(record.details)}
                    LocalTrailerSection(media,record,vm,ids,local?.currentVisible==true && (local?.currentOutside!=true || vm.outsideBrowse))
                    record?.extended?.let{ExtendedMetadataSection(media,record,language,vm,onClose)}
                    local?.episodes?.takeIf{it.isNotEmpty()}?.let{episodes->
                        DetailSection("Lokaal geïmporteerde afleveringen"){
                            episodes.groupBy{it.season}.toSortedMap().forEach{(season,items)->
                                Text("Seizoen $season · "+items.size,style=MaterialTheme.typography.titleSmall)
                                items.forEach{episode->Text("E"+episode.episode+" · "+episode.displayTitle(),style=MaterialTheme.typography.bodySmall)}
                            }
                            Text("Kies de serieversie en open de normale seizoensnavigatie.",style=MaterialTheme.typography.bodySmall)
                        }
                    }
                    record?.details?.episodes?.takeIf{it.isNotEmpty()}?.let{episodes->
                        DetailSection("Afleveringsinformatie uit metadata"){
                            Text("Geen bevestiging van lokale afspeelbaarheid.",style=MaterialTheme.typography.bodySmall)
                            episodes.sortedWith(compareBy<MetadataEpisode>{it.season}.thenBy{it.number}).forEach{e->
                                Text("S"+e.season+" E"+e.number+" · "+e.title,style=MaterialTheme.typography.titleSmall)
                                e.runtime?.let{Text("$it min",style=MaterialTheme.typography.bodySmall)}
                                if(e.overview.isNotBlank())Text(e.overview)
                            }
                        }
                    }
                    DetailSection("Technische informatie"){
                        Text("Originele providertitel: "+media.title,style=MaterialTheme.typography.bodySmall)
                        Text("Taal uit externe metadata is niet hetzelfde als beschikbare tracks. Trackinformatie komt uit playback of een complete MKV-trackheader.",style=MaterialTheme.typography.bodySmall)
                        if(inspectionEnabled)Text(inspectionStatus,style=MaterialTheme.typography.bodySmall)
                    }
                    }
                    Spacer(Modifier.height(48.dp))
                }
            }
            ProcessQueueBar(vm.progress,vm.importing,Modifier.align(Alignment.BottomCenter)){processSettings=true}
            }
        }
    }
    }
    if(processSettings)AlertDialog(onDismissRequest={processSettings=false},title={Text("Processen & resources queue")},text={Column(Modifier.verticalScroll(rememberScrollState())){ProcessQueueSettings(vm.progress,vm.importing)}},confirmButton={TextButton(onClick={processSettings=false}){Text("Sluiten")}})
    if(matchingInfo)AlertDialog(onDismissRequest={matchingInfo=false},title={Text("Matchingblokkade uitleggen")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Streamgroepering",style=MaterialTheme.typography.titleSmall)
            if(matchingReasons.isEmpty())Text("Beslissingen ophalen…")
            matchingReasons.forEach{Text(it,style=MaterialTheme.typography.bodySmall)}
            HorizontalDivider()
            Text("Metadatamatch",style=MaterialTheme.typography.titleSmall)
            Text(if(record!=null)"Metadata gekoppeld" else metadataReason.ifBlank{"Nog geen metadatabeslissing"},style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={TextButton(onClick={matchingInfo=false}){Text("Sluiten")}})
    if(edit)MetadataDialog(media){edit=false}
    review?.let{candidate->MatchReviewDialog(media,allVersions.firstOrNull{detailVersionKey(it.media)==detailVersionKey(candidate.media)} ?: candidate,{m->enabled.find{it.id==m.source}},visual,reviewBusy,{review=null}){decision->
        reviewBusy=true
        coroutine.launch{
            try{
                withContext(Dispatchers.IO){CatalogEngine.gate.withLock{
                    ProgressiveIdentityIndex(vm.engine.db,MetadataCacheDb.get(context),vm.engine.crypto,{if(MetadataPreferences(context).automatic())ExtensionPreference(context).read() else null}){ResourcePreferences(context).posterMode()}.review(media,candidate.media,ids,decision)
                }}
                review=null;refresh++;vm.invalidateIdentityIndex();vm.identityRunner.offer(listOf(media,candidate.media),2)
            }catch(e:CancellationException){throw e}
            catch(_:Exception){reviewError="Match niet gewijzigd. Controleer de huidige bron en gegevens.";review=null;refresh++}
            finally{reviewBusy=false}
        }
    }}
}
