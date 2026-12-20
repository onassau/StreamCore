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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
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
    val encoded=record?.details?.backdropBase64.takeUnless{compact}
    var backdrop by remember(media.source,media.id,encoded){mutableStateOf<ImageBitmap?>(null)}
    LaunchedEffect(media.source,media.id,encoded){
        backdrop=withContext(Dispatchers.IO){decodeMetadataPoster(encoded,landscape=true)?.asImageBitmap()}
    }
    val surface=MaterialTheme.colorScheme.surface
    Column(Modifier.fillMaxWidth()){
        if(!compact && backdrop!=null){
            Box(Modifier.fillMaxWidth().aspectRatio(16f/9f).clip(MaterialTheme.shapes.medium)){
                Image(backdrop!!,contentDescription="Achtergrondillustratie",modifier=Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Transparent,surface))))
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically){
            MetadataCardArtwork(media,source,visual,Modifier.width(90.dp).height(135.dp))
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                val text=metadataCardText(media,record,full=true)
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
            Icon(if(open)Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowRight,
                if(open)"Inklappen" else "Uitklappen")
        }
        if(open)content()
    }
}
@Composable internal fun StreamVersionCard(version:LocalStreamVersion,sourceName:String,
    tracks:StreamTrackSnapshot?,position:Long=0L,play:()->Unit,review:(()->Unit)?=null,rank:StreamRank?=null,progress:WatchProgress?=null,reference:Media?=null){
    val m=version.media
    Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=
        if(rank?.recommended==true)MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)){
        Row(Modifier.fillMaxWidth().padding(10.dp),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                if(rank!=null){
                    Text(sourceName,style=MaterialTheme.typography.titleMedium)
                    if(rank.recommended)Text("Aanbevolen",style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
                    rank.blocked?.let{Text(it,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)}
                    if(rank.reasons.isNotEmpty())Text(rank.reasons.joinToString(" · "),style=MaterialTheme.typography.bodySmall)
                }
                Text(m.group.ifBlank{"Zonder groep"},style=MaterialTheme.typography.titleSmall)
                Text(m.title,style=MaterialTheme.typography.labelSmall,maxLines=2,overflow=TextOverflow.Ellipsis)
                val origin=remember(m){streamOrigin(m,null)}
                Text(origin.providerId?.let{"Provider-ID: "+it} ?: "Ref: "+origin.localRef,style=MaterialTheme.typography.labelSmall)
                if(reference!=null && version.confidence!=LocalVersionConfidence.CURRENT && m.kind==MediaKind.MOVIE)Text(streamUrlComparisonLabel(reference.url,m.url),style=MaterialTheme.typography.labelSmall)
                val state=when(version.confidence){
                    LocalVersionConfidence.CURRENT->"Huidige versie"
                    LocalVersionConfidence.CONFIRMED->"Automatisch bevestigd"
                    LocalVersionConfidence.USER_CONFIRMED->"Door jou bevestigd"
                    LocalVersionConfidence.POSTER_CONFIRMED->"Automatisch bevestigd · beeldmatch"
                    LocalVersionConfidence.POSSIBLE->"Mogelijke match · controleer zelf"
                    LocalVersionConfidence.REVIEW_REQUIRED->"Herbeoordeling nodig"
                    LocalVersionConfidence.REJECTED->"Afgewezen"
                }
                Text(listOfNotNull(m.identity().year?.toString(),state).joinToString(" · "),style=MaterialTheme.typography.labelSmall)
                if(version.confidence==LocalVersionConfidence.POSSIBLE)version.posterHint?.let{Text(it,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)}
                if(version.outsideFilters)Text("Buiten actieve browsefilters",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.tertiary)
                if(m.kind!=MediaKind.SERIES){
                    Text("Audio: "+trackSummary(tracks?.audio),style=MaterialTheme.typography.bodySmall)
                    Text("Ondertiteling: "+trackSummary(tracks?.subtitles),style=MaterialTheme.typography.bodySmall)
                    Text(if(tracks==null)"Nog geen recente trackinformatie" else "Waargenomen bij eerdere weergave",style=MaterialTheme.typography.labelSmall)
                }else Text("Audio en ondertiteling verschillen per aflevering.",style=MaterialTheme.typography.labelSmall)
                if(m.kind==MediaKind.MOVIE)DetailWatchProgress(progress?.position ?: position,progress?.fraction(),progress?.duration)
                if(rank==null)Text(sourceName,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
                rank?.score?.let{points->
                    Text("$points",style=MaterialTheme.typography.headlineSmall,color=MaterialTheme.colorScheme.primary,
                        modifier=Modifier.align(Alignment.CenterHorizontally))
                }
                FilledIconButton(onClick=play,modifier=Modifier.size(48.dp),shape=MaterialTheme.shapes.small){
                    Icon(Icons.Default.PlayArrow,if(m.kind==MediaKind.SERIES)"Seizoenen en afleveringen openen" else if(position>0L)"Verder kijken" else "Afspelen")
                }
                if(review!=null)OutlinedIconButton(onClick=review,modifier=Modifier.size(48.dp),shape=MaterialTheme.shapes.small){
                    Icon(Icons.Default.Edit,if(version.confidence in setOf(LocalVersionConfidence.USER_CONFIRMED,LocalVersionConfidence.CONFIRMED,LocalVersionConfidence.POSTER_CONFIRMED))"Match wijzigen" else "Match beoordelen")
                }
            }
        }
    }
}

@Composable private fun MatchReviewDialog(reference:Media,candidate:LocalStreamVersion,sourceFor:(Media)->Source?,visual:MetadataVisual?,busy:Boolean,
    dismiss:()->Unit,decide:(String)->Unit){
    val candidateVisual=rememberMetadataVisual(candidate.media)
    Dialog(onDismissRequest={if(!busy)dismiss()},properties=DialogProperties(usePlatformDefaultWidth=false,securePolicy=androidx.compose.ui.window.SecureFlagPolicy.SecureOn)){
        Surface(Modifier.fillMaxWidth().padding(12.dp),shape=MaterialTheme.shapes.large){
            Column(Modifier.padding(14.dp).heightIn(max=640.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
                Text("Dezelfde film of serie?",style=MaterialTheme.typography.titleLarge)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.Top){
                    for((i,m) in listOf(candidate.media,reference).withIndex()){
                        val ownVisual=if(i==0)candidateVisual else visual
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                            Text(if(i==0)"Te beoordelen" else "Huidige stream",style=MaterialTheme.typography.labelMedium)
                            Text("Providerposter",style=MaterialTheme.typography.labelSmall)
                            ProviderArtwork(m,sourceFor(m),Modifier.fillMaxWidth().aspectRatio(2f/3f))
                            Text(m.title,style=MaterialTheme.typography.bodySmall)
                            Text(m.identity().year?.toString() ?: "Jaar onbekend",style=MaterialTheme.typography.labelSmall)
                            Text(sourceFor(m)?.name.orEmpty()+" · "+m.group,style=MaterialTheme.typography.labelSmall)
                            Text("Eigen opgeslagen metadata",style=MaterialTheme.typography.labelMedium)
                            ownVisual?.poster?.let{Image(it,"Metadata-poster",Modifier.fillMaxWidth().aspectRatio(2f/3f),contentScale=ContentScale.Fit)}
                            val record=ownVisual?.record
                            if(record==null)Text("Niet beschikbaar",style=MaterialTheme.typography.bodySmall)
                            else{
                                Text(record.title,style=MaterialTheme.typography.bodySmall)
                                record.year?.let{Text(it.toString(),style=MaterialTheme.typography.labelSmall)}
                                if(ownVisual?.poster==null)Text("Geen metadata-poster",style=MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                if(reference.kind==MediaKind.MOVIE){
                    Text(streamUrlComparisonLabel(reference.url,candidate.media.url),style=MaterialTheme.typography.titleSmall)
                    Text("Te beoordelen");PrivateStreamUrl(candidate.media)
                    Text("Huidige stream");PrivateStreamUrl(reference)
                    Text("URL-overeenkomst is lokaal bewijs, geen automatische bevestiging van identiteit.",style=MaterialTheme.typography.bodySmall)
                }
                Text("Afwijkende posters kunnen alternatieve illustraties of verschillende producties betekenen. Achtergrondillustraties tellen niet mee als poster.",style=MaterialTheme.typography.bodySmall)
                candidate.posterHint?.let{Text(it,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)}
                if(!candidate.reviewAllowed)Text("Tegenstrijdige gegevens. Corrigeer eerst de onderliggende metadata.",color=MaterialTheme.colorScheme.error)
                else Text("Bevestig alleen als beide originele streams dezelfde titel zijn. Metadata dient ter vergelijking en wordt niet overgedragen.",style=MaterialTheme.typography.bodySmall)
                if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    OutlinedButton(onClick={decide("REJECT")},enabled=!busy,modifier=Modifier.weight(1f)){Text("Geen match")}
                    Button(onClick={decide("CONFIRM")},enabled=!busy&&candidate.reviewAllowed,modifier=Modifier.weight(1f)){Text("Dezelfde titel")}
                }
                if(candidate.confidence in setOf(LocalVersionConfidence.USER_CONFIRMED,LocalVersionConfidence.REJECTED,LocalVersionConfidence.REVIEW_REQUIRED))
                    TextButton(onClick={decide("RESET")},enabled=!busy){Text("Beslissing herstellen")}
                TextButton(onClick=dismiss,enabled=!busy){Text("Weet ik niet")}
            }
        }
    }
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
    val visibleKeys by remember(media.kind,media.identity().key,ids){vm.dao.observeDetailVisibleKeys(media.kind.name,media.identity().key,ids)}.collectAsState(initial=emptyList())
    LaunchedEffect(media,record,vm.identityEpoch,vm.identityEnabled,visibleDialog){if(visibleDialog && vm.identityEnabled)vm.identityRunner.offer(listOf(media),2)}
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
                }.map{v->v.copy(outsideFilters=eligible!=null && PhysicalCatalogKey(v.media.source,v.media.id) !in eligible)}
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
        PhysicalCatalogKey(v.media.source,v.media.id) in visible && playableDetailSource(v.media,enabled.find{it.id==v.media.source})}
    val allowed=allVersions.filter{!it.outsideFilters || vm.outsideBrowse}
    val versions=allowed.filter{it.confidence!=LocalVersionConfidence.REJECTED && it.confidence!=LocalVersionConfidence.REVIEW_REQUIRED}
    val rejected=allowed.filter{it !in versions}
    val posterCandidates=(listOf(media)+versions.filter{!it.outsideFilters}.map{it.media}.sortedWith(compareBy<Media>{it.source}.thenBy{it.id})).distinctBy{it.source to it.id}.take(8)
    val posterMode=ResourcePreferences(context).posterMode()
    var posterProgress by remember(media.source,media.id){mutableStateOf(false)}
    var posterRetry by remember(media.source,media.id){mutableIntStateOf(0)}
    LaunchedEffect(media.source,media.id,posterCandidates,posterMode,visibleDialog,local?.currentVisible,posterRetry){
        if(!visibleDialog || posterMode==0 || local?.currentVisible!=true)return@LaunchedEffect
        posterProgress=true
        try{
            kotlinx.coroutines.withTimeoutOrNull(24_000L){for(m in posterCandidates){
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                try{PosterEvidence.ensure(context,m,enabled.find{it.id==m.source})}
                catch(e:CancellationException){throw e}catch(_:Exception){/* optional artwork */}
            }}
            refresh++
        }finally{posterProgress=false}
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
    val detailScroll=rememberScrollState()
    val detailState=rememberSaveableStateHolder()
    if(!visibleDialog)return
    detailState.SaveableStateProvider("detail"){
    Dialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)){
        Surface(modifier=Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.surface){
            Column(Modifier.fillMaxSize().safeDrawingPadding().navigationBarsPadding().padding(horizontal=16.dp)){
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
                    if(media.kind==MediaKind.MOVIE){
                        val selected=best?.media ?: versions.firstOrNull{it.confidence==LocalVersionConfidence.CURRENT}?.media ?: media
                        val entry=vm.progressEntry(selected)
                        if(selected.id!=media.id || selected.source!=media.source)
                            if(entry!=null || vm.resumePosition(selected)>0L)Text("Aanbevolen versie · "+sourceName(selected)+" · "+selected.group,style=MaterialTheme.typography.labelSmall)
                        DetailWatchProgress(entry?.position ?: vm.resumePosition(selected),entry?.fraction(),entry?.duration)
                        if(vm.historyEnabled)Column{
                            TextButton(onClick={vm.editWatch(selected,if(vm.seen(selected))WatchEdit.UNSEEN else WatchEdit.SEEN)}){Text(if(vm.seen(selected))"Markeer onbekeken" else "Markeer bekeken")}
                            if(entry!=null && !entry.deleted)TextButton(onClick={vm.editWatch(selected,WatchEdit.REMOVE)}){Text("Wis voortgang")}
                        }
                    }
                    if(best!=null){
                        Button(onClick={play(media,true)},modifier=Modifier.fillMaxWidth()){
                            Icon(Icons.Default.PlayArrow,null)
                            Spacer(Modifier.width(6.dp))
                            val resume=vm.resumePosition(best.media)>0L
                            Text(when{
                                compare && resume->"Slim verder kijken"
                                compare->"Slim afspelen"
                                resume->"Verder kijken"
                                else->"Afspelen"
                            })
                        }
                        if(compare){
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                                Text(sourceName(best.media),modifier=Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                                Box{
                                    TextButton(onClick={showProfiles=true}){Text(preferences.profile.label+" ▾")}
                                    DropdownMenu(expanded=showProfiles,onDismissRequest={showProfiles=false}){
                                        for(profile in PlaybackProfile.entries)DropdownMenuItem(text={Text(profile.label)},onClick={
                                            preferences=preferences.copy(profile=profile)
                                            profilePrefs(context,"player-preferences",vm.profile).edit().putString("smart-profile",profile.name).apply()
                                            showProfiles=false
                                        })
                                    }
                                }
                            }
                            Text("Score tot 100 voor jouw voorkeuren. Alleen bevestigde versies binnen je filters tellen mee.",style=MaterialTheme.typography.bodySmall)
                        }else if(versions.any{it.confidence==LocalVersionConfidence.POSSIBLE && !it.outsideFilters}){
                            Text("Dezelfde film? Bevestig een versie met het potlood om die mee te laten tellen bij slim afspelen.",style=MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text("Beschikbare streams · "+versions.size,style=MaterialTheme.typography.titleMedium)
                    if(posterProgress)Text("Originele posters vergelijken…",style=MaterialTheme.typography.bodySmall)
                    else if(posterMode!=0 && versions.any{it.posterHint=="Posterbewijs nog niet beschikbaar"})TextButton(onClick={posterRetry++}){Text("Posters opnieuw vergelijken")}
                    if(scope!=null)Row(verticalAlignment=Alignment.CenterVertically){
                        Checkbox(checked=vm.outsideBrowse,onCheckedChange=vm::setOutsideBrowse)
                        Text("Ook versies buiten actieve filters",style=MaterialTheme.typography.bodySmall)
                    }
                    if(scope!=null && allVersions.any{it.outsideFilters})Text("${allVersions.count{!it.outsideFilters && it.confidence !in setOf(LocalVersionConfidence.REJECTED,LocalVersionConfidence.REVIEW_REQUIRED)}} binnen filters · ${allVersions.count{it.outsideFilters && it.confidence !in setOf(LocalVersionConfidence.REJECTED,LocalVersionConfidence.REVIEW_REQUIRED)}} extra",style=MaterialTheme.typography.labelSmall)
                    if(versions.isEmpty())Text("Geen actieve lokale stream beschikbaar.")
                    ordered.forEach{v->
                        val m=v.media
                        StreamVersionCard(v,sourceName(m),local?.evidence?.tracks?.get(streamTrackKey(m)),vm.resumePosition(m),
                            play={play(m,false)},progress=vm.progressEntry(m),reference=media,rank=byMedia[m]?.takeIf{compare || it.blocked!=null},review=if(v.confidence==LocalVersionConfidence.CURRENT)null else ({reviewError=null;review=v}))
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
                    if(!edit && !manualOpened && source!=null)AutomaticMetadataPanel(media,language){manualOpened=true;edit=true}
                    val overview=record?.overview?.takeIf{it.isNotBlank()} ?: media.description.takeIf{it.isNotBlank()}
                    DetailSection("Samenvatting",initiallyOpen=true){
                        Text(overview ?: "Geen samenvatting beschikbaar.")
                    }
                    if(record?.details!=null)DetailSection("Film- en serie-informatie"){MetadataFacts(record.details)}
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
                        Text("Taal uit metadata is niet hetzelfde als beschikbare audiotracks. Trackinformatie komt uitsluitend uit eerdere weergave van de betreffende stream.",style=MaterialTheme.typography.bodySmall)
                    }
                    }
                    Spacer(Modifier.height(48.dp))
                }
            }
        }
    }
    }
    if(edit)MetadataDialog(media){edit=false}
    review?.let{candidate->MatchReviewDialog(media,allVersions.firstOrNull{detailVersionKey(it.media)==detailVersionKey(candidate.media)} ?: candidate,{m->enabled.find{it.id==m.source}},visual,reviewBusy,{review=null}){decision->
        reviewBusy=true
        coroutine.launch{
            try{
                withContext(Dispatchers.IO){CatalogEngine.gate.withLock{
                    ProgressiveIdentityIndex(vm.engine.db,MetadataCacheDb.get(context),vm.engine.crypto){ResourcePreferences(context).posterMode()}.review(media,candidate.media,ids,decision)
                }}
                review=null;refresh++;vm.invalidateIdentityIndex();vm.identityRunner.offer(listOf(media,candidate.media),2)
            }catch(e:CancellationException){throw e}
            catch(_:Exception){reviewError="Match niet gewijzigd. Controleer de huidige bron en gegevens.";review=null;refresh++}
            finally{reviewBusy=false}
        }
    }}
}
