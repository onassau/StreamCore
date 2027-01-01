package nl.streamcore

import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import androidx.compose.material.icons.filled.HelpOutline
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
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalConfiguration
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
    details.runtime?.let{Text(tr("Speelduur: {0} min",it))}
    details.originalLanguage?.let{Text(tr("Originele taal: {0}",it))}
    details.certification?.let{Text(tr("Classificatie: ")+it+(details.certificationRegion?.let{region->" ($region)"} ?: ""))}
    details.seasons?.let{Text(tr("Seizoenen volgens metadata: {0}",it))}
}
/** Full mode: the picture runs behind the back button, the title and the poster, and drifts slower than the text. */
@Composable internal fun ImmersiveDetailsHeader(media:Media,source:Source?,visual:MetadataVisual?,compact:Boolean,topSpace:Dp=0.dp,kindLine:String?=null,poster:(@Composable (Modifier)->Unit)?=null,scroll:()->Int={0}){
    val record=visual?.record
    var viewer by remember(media.source,media.id){mutableStateOf<Int?>(null)}
    val backdrop=rememberBackdrop(record?.details?.backdropBase64)
    val surface=MaterialTheme.colorScheme.surface
    BoxWithConstraints(Modifier.fillMaxWidth()){
        val wide=maxWidth>600.dp
        val stageHeight=if(wide)minOf(380f,LocalConfiguration.current.screenHeightDp*.6f).dp else maxWidth*.98f
        if(!compact)Box(Modifier.fillMaxWidth().height(stageHeight).clipToBounds()
            .then(if(backdrop!=null)Modifier.clickable(onClickLabel=tr("Achtergrond vergroten")){viewer=1} else Modifier)){
            Crossfade(backdrop,Modifier.fillMaxSize().graphicsLayer{
                translationY=scroll()*.4f
                alpha=stageVisibility(scroll().toFloat(),size.height)
            },tween(320),label="detail backdrop"){image->
                if(image!=null)Image(image,contentDescription=tr("Achtergrondillustratie"),modifier=Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
                // No backdrop known: the title's own poster keeps the same composition, clearly dimmed.
                else{
                    val glow=stageGlow()
                    Box(Modifier.fillMaxSize().drawBehind{drawRect(glow(size))}){
                        if(visual?.poster!=null || artworkUrl(media,source)!=null)MetadataCardArtwork(media,source,visual,Modifier.fillMaxSize().alpha(.42f),ContentScale.Crop)
                    }
                }
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to surface.copy(alpha=.6f),.24f to Color.Transparent,
                .46f to surface.copy(alpha=.08f),.76f to surface.copy(alpha=.8f),1f to surface)))
        }
        Row(Modifier.fillMaxWidth().padding(start=16.dp,end=16.dp,top=if(compact)topSpace else stageHeight-124.dp),
            horizontalArrangement=Arrangement.spacedBy(14.dp),verticalAlignment=Alignment.Bottom){
            val place=Modifier.width(104.dp).height(156.dp)
            // A title without a source has its own picture or, without one, a placeholder with its name.
            if(poster!=null)poster(if(visual?.poster!=null)place.clickable{viewer=0} else place)
            else MetadataCardArtwork(media,source,visual,place.clickable{viewer=0},ContentScale.Crop)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                val text=rememberMetadataCardText(media,record,full=true)
                Text(text.title,maxLines=4,overflow=TextOverflow.Ellipsis,
                    style=if(text.title.length>28)MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium)
                kindLine?.let{Text(it,Modifier.testTag("series-size"),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)}
                Text(text.detail,style=MaterialTheme.typography.labelLarge)
                if(visual?.stale==true)Text(tr("Laatst bekende metadata · verouderd"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.tertiary)
                record?.details?.runtime?.let{Text("$it min",style=MaterialTheme.typography.bodySmall)}
                record?.details?.genres?.takeIf{it.isNotEmpty()}?.let{
                    Text(it.take(4).joinToString(" · "),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    viewer?.let{ArtworkViewer(media,source,visual,backdrop,it){viewer=null}}
}

private data class LocalDetailResult(val versions:List<LocalStreamVersion>,
    val evidence:PlaybackEvidence,val currentVisible:Boolean,val currentOutside:Boolean,val otherVersions:List<NamesakeVersion>,val identity:Pair<String,String>?)

/** Sections opened or closed by hand. A dialog window loses its own saved state when a search replaces it. */
private val LocalOpenSections=staticCompositionLocalOf<SnapshotStateMap<String,Boolean>?>{null}

@Composable internal fun DetailSection(title:String,initiallyOpen:Boolean=false,topic:String?=null,id:String=title,content:@Composable ()->Unit){
    val sections=LocalOpenSections.current
    var saved by rememberSaveable(id){mutableStateOf(initiallyOpen)}
    val open=sections?.get(id) ?: saved
    Column(if(topic!=null)Modifier.helpTopic(topic) else Modifier,verticalArrangement=Arrangement.spacedBy(6.dp)){
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().clickable{val next=!open;saved=next;sections?.put(id,next)}.padding(vertical=10.dp),
            verticalAlignment=Alignment.CenterVertically){
            Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
            Icon(if(open)Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                if(open)tr("Inklappen") else tr("Uitklappen"))
        }
        AnimatedVisibility(open,enter=fadeIn(tween(160))+expandVertically(tween(200)),exit=fadeOut(tween(90))+shrinkVertically(tween(160))){
            Column(verticalArrangement=Arrangement.spacedBy(6.dp)){content()}
        }
    }
}
@Composable internal fun StreamVersionCard(version:LocalStreamVersion,sourceName:String,
    tracks:StreamTrackSnapshot?,position:Long=0L,play:()->Unit,review:(()->Unit)?=null,rank:StreamRank?=null,progress:WatchProgress?=null,reference:Media?=null,watchActions:(@Composable (()->Unit)->Unit)?=null,expandedDetails:Boolean=false,accounts:List<Source> = emptyList(),source:Source?=null,preferences:PlaybackPreferences?=null,original:String?=null,choosePoster:(()->Unit)?=null,episodes:String?=null,inUse:Boolean=false){
    val m=version.media
    Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=
        if(rank?.recommended==true || inUse)MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)){
        val rules=rememberTitleRules()
        val provider=remember(m.title,m.group,rules){providerTitle(m.title,m.group,rules)}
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
            LocalVersionConfidence.CURRENT->tr("Huidige versie")
            LocalVersionConfidence.CONFIRMED->tr("Automatisch bevestigd")
            LocalVersionConfidence.USER_CONFIRMED->tr("Door jou bevestigd")
            LocalVersionConfidence.POSTER_CONFIRMED->tr("Automatisch bevestigd · beeldmatch")
            LocalVersionConfidence.POSSIBLE->tr("Mogelijke match · controleer zelf")
            LocalVersionConfidence.REVIEW_REQUIRED->tr("Herbeoordeling nodig")
            LocalVersionConfidence.REJECTED->tr("Afgewezen")
        }
        val showMatchWarning=version.confidence in setOf(LocalVersionConfidence.POSSIBLE,LocalVersionConfidence.REVIEW_REQUIRED,LocalVersionConfidence.REJECTED)
        Column(Modifier.fillMaxWidth().padding(10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
            PosterWithProgress(Modifier.width(64.dp).aspectRatio(2f/3f).then(if(choosePoster!=null)Modifier.clickable(onClick=choosePoster) else Modifier),progress?.fraction()){art->
                ProviderArtwork(m,source,art)
            }
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                if(rank?.recommended==true)Text(tr("Aanbevolen"),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
                if(inUse)Text(tr("In gebruik"),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
                rank?.blocked?.let{Text(it,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)}
                Text(m.group.ifBlank{tr("Zonder groep")},style=MaterialTheme.typography.titleSmall)
                if(technical.isNotEmpty())Text(technical.joinToString(" · "),style=MaterialTheme.typography.bodySmall)
                if(showMatchWarning)Text(state,style=MaterialTheme.typography.labelSmall)
                if(version.outsideFilters)Text(tr("Buiten actieve browsefilters"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.tertiary)
                if(m.kind!=MediaKind.SERIES){
                    val audio=observed?.audio ?: provider.claims.filter{it.kind==ProviderLanguageKind.AUDIO}.map{it.language}
                    val subs=observed?.subtitles ?: provider.claims.filter{it.kind in setOf(ProviderLanguageKind.SUBTITLE,ProviderLanguageKind.BURNED_IN)}.map{it.language}
                    TrackLanguageBadges(tr("Audio"),audio,preferences?.let{preferredLanguageOrder(it.audio,it.audio2,original)}.orEmpty(),original,observed==null,expandedDetails)
                    TrackLanguageBadges(tr("Ondertiteling"),subs,preferences?.let{preferredLanguageOrder(it.subtitles,it.subtitles2,null)}.orEmpty(),null,observed==null,expandedDetails)
                }else{
                    episodes?.let{Text(it,style=MaterialTheme.typography.bodySmall)}
                    Text(tr("Talen verschillen per aflevering."),style=MaterialTheme.typography.labelSmall)
                }
                if(accounts.size>1)Text(tr("Te bekijken via {0}",accounts.accountNames()),Modifier.testTag("stream-accounts"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                if(m.kind==MediaKind.MOVIE)DetailWatchProgress(progress?.position ?: position,progress?.fraction(),progress?.duration,showBar=false)
            }
            Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
                rank?.score?.let{points->
                    Text("$points",style=MaterialTheme.typography.headlineSmall,color=MaterialTheme.colorScheme.primary,
                        modifier=Modifier.align(Alignment.CenterHorizontally))
                }
                FilledIconButton(onClick=play,modifier=Modifier.size(48.dp),shape=MaterialTheme.shapes.small){
                    Icon(if(m.kind==MediaKind.SERIES)Icons.Default.KeyboardArrowRight else Icons.Default.PlayArrow,if(m.kind==MediaKind.SERIES)tr("Seizoenen en afleveringen openen") else if(position>0L)tr("Verder kijken") else tr("Afspelen"))
                }
                if(review!=null || watchActions!=null){
                    var open by remember{mutableStateOf(false)}
                    Box{
                        IconButton(onClick={open=true}){Icon(Icons.Default.MoreVert,tr("Streamopties"))}
                        DropdownMenu(open,{open=false}){
                            watchActions?.invoke{open=false}
                            if(review!=null)DropdownMenuItem(text={Text(tr("Match beoordelen / wijzigen"))},onClick={open=false;review()})
                        }
                    }
                }
            }
        }
        if(expandedDetails){
            HorizontalDivider()
            if(accounts.size<2)Text(sourceName,style=MaterialTheme.typography.labelSmall)
            Text(m.title,style=MaterialTheme.typography.labelSmall)
            val origin=remember(m){streamOrigin(m,null)}
            Text(origin.providerId?.let{tr("Provider-ID: ")+it} ?: "Ref: "+origin.localRef,style=MaterialTheme.typography.labelSmall)
            if(reference!=null && version.confidence!=LocalVersionConfidence.CURRENT && m.kind==MediaKind.MOVIE)Text(streamUrlComparisonLabel(reference.url,m.url),style=MaterialTheme.typography.labelSmall)
            listOfNotNull(m.identity().year?.toString(),state.takeUnless{showMatchWarning}).joinToString(" · ").takeIf{it.isNotBlank()}?.let{Text(it,style=MaterialTheme.typography.labelSmall)}
            version.posterHint?.let{Text(it,style=MaterialTheme.typography.labelSmall)}
            if(provider.claims.isNotEmpty())Text(tr("Bronlabels: ")+provider.claims.joinToString(" · "){it.label()},style=MaterialTheme.typography.labelSmall)
            if(provider.technical.isNotEmpty())Text(tr("Techniek (provider): ")+provider.technical.joinToString(" · "),style=MaterialTheme.typography.labelSmall)
            Text(if(observed==null)tr("Nog geen recente trackinformatie") else tr("Waargenomen bij eerdere weergave"),style=MaterialTheme.typography.labelSmall)
            rank?.reasons?.takeIf{it.isNotEmpty()}?.let{Text(it.joinToString(" · "),style=MaterialTheme.typography.bodySmall)}
        }

        }
    }
}

@Composable private fun MatchReviewDialog(reference:Media,candidate:LocalStreamVersion,sourceFor:(Media)->Source?,visual:MetadataVisual?,busy:Boolean,canLeave:Boolean,
    dismiss:()->Unit,decide:(String)->Unit){
    val candidateVisual=rememberMetadataVisual(candidate.media)
    var info by remember{mutableStateOf(false)}
    val own=candidate.confidence==LocalVersionConfidence.CURRENT
    // Another title language: the metadata made this link, so there is nothing to confirm here.
    val linked=own || candidate.media.identity().key!=reference.identity().key
    Dialog(onDismissRequest={if(!busy)dismiss()},properties=DialogProperties(usePlatformDefaultWidth=false,securePolicy=protectedCapturePolicy())){
        Surface(Modifier.fillMaxWidth().padding(12.dp),shape=MaterialTheme.shapes.large){
            Column(Modifier.padding(12.dp).heightIn(max=640.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text(tr("Dezelfde film of serie?"),Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    IconButton(onClick={info=true}){Icon(Icons.Default.Info,tr("Toelichting en bewijs"))}
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Text(tr("Te beoordelen"),style=MaterialTheme.typography.labelMedium)
                        ProviderArtwork(candidate.media,sourceFor(candidate.media),Modifier.fillMaxWidth().aspectRatio(2f/3f))
                        Text(candidate.media.title,maxLines=3,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelSmall)
                    }
                    if(!own)Icon(Icons.Default.CompareArrows,null,Modifier.size(20.dp))
                    if(!own)Column(Modifier.weight(1f)){
                        Text(tr("Huidige stream"),style=MaterialTheme.typography.labelMedium)
                        ProviderArtwork(reference,sourceFor(reference),Modifier.fillMaxWidth().aspectRatio(2f/3f))
                        Text(reference.title,maxLines=3,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelSmall)
                    }
                    Column(Modifier.weight(1f)){
                        Text(tr("Metadata"),style=MaterialTheme.typography.labelMedium)
                        val poster=visual?.poster ?: candidateVisual?.poster
                        if(poster!=null)Image(poster,tr("Metadata-poster"),Modifier.fillMaxWidth().aspectRatio(2f/3f),contentScale=ContentScale.Fit)
                        else Box(Modifier.fillMaxWidth().aspectRatio(2f/3f),contentAlignment=Alignment.Center){Text(tr("Niet beschikbaar"),style=MaterialTheme.typography.labelSmall)}
                        Text((visual?.record ?: candidateVisual?.record)?.title.orEmpty(),maxLines=3,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelSmall)
                    }
                }
                candidate.posterHint?.let{Text(it,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)}
                if(canLeave)Text(tr("Hoort deze versie er niet bij? Met Afwijzen haal je hem uit de bundel. Je vindt hem terug onder Andere versies."),style=MaterialTheme.typography.bodySmall)
                if(!candidate.reviewAllowed && !linked)Text(tr("Tegenstrijdige gegevens · bekijk toelichting"),color=MaterialTheme.colorScheme.error)
                if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
                    MatchReviewAction(tr("Terug"),Icons.Default.ArrowBack,tr("Weet ik niet / annuleren"),!busy,onClick=dismiss)
                    MatchReviewAction(tr("Afwijzen"),Icons.Default.Close,tr("Geen match"),!busy && (canLeave || !linked),onClick={decide("REJECT")})
                    MatchReviewAction(tr("Bevestigen"),Icons.Default.Check,tr("Dezelfde titel"),!busy&&candidate.reviewAllowed&&!linked,true){decide("CONFIRM")}
                    MatchReviewAction(tr("Herstellen"),Icons.Default.Refresh,tr("Beslissing herstellen"),!busy&&candidate.confidence in setOf(LocalVersionConfidence.USER_CONFIRMED,LocalVersionConfidence.REJECTED,LocalVersionConfidence.REVIEW_REQUIRED)){decide("RESET")}
                }
            }
        }
    }
    if(info)AlertDialog(onDismissRequest={info=false},properties=DialogProperties(securePolicy=protectedCapturePolicy()),title={Row(verticalAlignment=Alignment.CenterVertically){Text(tr("Toelichting"),Modifier.weight(1f));IconButton(onClick={info=false}){Icon(Icons.Default.Close,tr("Sluiten"))}}},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
            for((m,v) in listOf(candidate.media to candidateVisual,reference to visual)){
                Text(m.title,style=MaterialTheme.typography.titleSmall)
                Text(sourceFor(m)?.name.orEmpty()+" · "+m.group)
                Text(m.identity().year?.toString() ?: tr("Jaar onbekend"))
                if(reference.kind==MediaKind.MOVIE)PrivateStreamUrl(m)
                v?.poster?.let{Image(it,tr("Eigen metadata-poster"),Modifier.width(90.dp).aspectRatio(2f/3f),contentScale=ContentScale.Fit)}
                v?.record?.let{Text(it.title+" · "+(it.year?.toString() ?: tr("Jaar onbekend")))}
            }
            if(reference.kind==MediaKind.MOVIE)Text(streamUrlComparisonLabel(reference.url,candidate.media.url))
            Text(tr("Vergelijk de originele streams. Afwijkende posters kunnen een andere productie of alternatieve illustratie betekenen. Metadata wordt niet overgedragen. Bij tegenstrijdige gegevens eerst metadata corrigeren."))
        }
    },confirmButton={TextButton(onClick={info=false}){Text(tr("Sluiten"))}})
}

/** Playback and local candidate discovery never require an external match. */
/** [sameAs]: the title that this item may be, when it was opened from there. The page then starts with that question. [onOther]: another item for the same question. */
@Composable internal fun MediaDetailsDialog(media:Media,vm:MainModel,scope:CatalogBrowseScope?=null,chooserOnly:Boolean=false,visibleDialog:Boolean=true,depth:Int=0,sameAs:String?=null,onOther:(Media)->Unit={},onClose:()->Unit):Unit{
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
    var knowledgeRequest by remember(media.source,media.id){mutableIntStateOf(if(vm.takeKnowledgeSync(media))1 else 0)}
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
    var answered by remember(media.source,media.id){mutableIntStateOf(0)}
    var posterChoice by remember(media.source,media.id){mutableStateOf<Media?>(null)}
    var posterChoiceError by remember{mutableStateOf(false)}
    var otherDetail by remember(media.source,media.id){mutableStateOf<Media?>(null)}
    var openedSeries by rememberSaveable(media.source,media.id){mutableStateOf<String?>(null)}
    var openedPerson by remember(media.source,media.id){mutableStateOf<CreditedPerson?>(null)}
    var metadataBusy by remember(media.source,media.id){mutableStateOf(true)}
    val coroutine=rememberCoroutineScope()
    val knowledgeCapability=rememberKnowledgeCapability()
    val publication by IdentityPublication.session.collectAsState()
    val posterRevision by PosterEvidence.changes.collectAsState()
    val visibleKeys by remember(media.kind,media.identity().key,ids,publication){vm.dao.observeCanonicalDetailKeys(media.kind.name,media.identity().key,ids,media.source,media.id,publication,bundleScope(vm.sources))}.collectAsState(initial=emptyList())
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
                val evidence=Store(context).playbackEvidence(listOf(media)+versions.map{it.media})
                val cache=MetadataCache(MetadataCacheDb.get(context),crypto,vm.engine.db)
                val unique=mutableSetOf<String>()
                val others=WrongMatch.namesakes(vm.engine.db,cache,media,media.identity().year ?: record?.year,language,ids,versions.map{PhysicalCatalogKey(it.media.source,it.media.id)}.toSet())
                    .filter{other->val m=other.media;playableDetailSource(m,enabled.find{it.id==m.source})}
                    .filter{other->val m=other.media
                        val id=vm.engine.db.identityIndex().confirmedLogicalId(m.source,m.id,m.kind.name,publication,bundleScope(vm.sources))
                        unique.add(id?.let{"group:"+it} ?: "stream:"+stableId(m.source,m.id))
                    }.take(30)
                LocalDetailResult(versions,evidence,currentVisible,eligible!=null && key !in eligible,others,WrongMatch.identity(cache,media,language))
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
    val isSeries=media.kind==MediaKind.SERIES
    val certain=versions.filter{!it.outsideFilters && it.confidence in setOf(LocalVersionConfidence.CURRENT,LocalVersionConfidence.CONFIRMED,LocalVersionConfidence.USER_CONFIRMED,LocalVersionConfidence.POSTER_CONFIRMED)}.map{it.media}
    val seasons=if(isSeries)rememberSeriesEpisodes(media,certain,local!=null || failed,vm,visibleDialog && !chooserOnly) else null
    DisposableEffect(media.source,media.id){onDispose{vm.detailClosed()}}
    val inspectionEnabled=remember(context,revision){MetadataPreferences(context).inspection()}
    val inspectionStatus=rememberMkvDetailInspection(versions.map{it.media},vm,visibleDialog && !chooserOnly){refresh++}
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
                try{PriorityExecution.run(0){ProcessTrace.run(ProcessTrace.media(m,"P0",language).copy(type=TraceType.POSTER),tr("Originele poster controleren"),{ok->TraceResult.SUCCESS to if(ok)tr("Poster beschikbaar") else tr("Geen bruikbare poster")}){PosterEvidence.ensure(context,m,enabled.find{it.id==m.source})}}}
                catch(e:CancellationException){throw e}catch(_:Exception){/* optional artwork */}
            }}
            refresh++
        }finally{posterProgress=false}
    }

    LaunchedEffect(matchingInfo,media,ids,posterRevision,refresh,record){
        if(!matchingInfo)return@LaunchedEffect
        matchingReasons=try{withContext(Dispatchers.IO){
            ProgressiveIdentityIndex(vm.engine.db,MetadataCacheDb.get(context),vm.engine.crypto){ResourcePreferences(context).posterMode()}.explainMatching(media,ids)
        }}catch(e:CancellationException){throw e}catch(_:Exception){listOf(tr("Matchingdiagnostiek niet beschikbaar"))}
    }
    fun sourceName(m:Media)=enabled.find{it.id==m.source}?.name.orEmpty()
    /** What the lists show follows at once, also when the background work is switched off. Call with the gate. */
    suspend fun regroup(m:Media)=ProgressiveIdentityIndex(vm.engine.db,MetadataCacheDb.get(context),vm.engine.crypto,{if(MetadataPreferences(context).automatic())ExtensionPreference(context).read() else null}){ResourcePreferences(context).posterMode()}
        .process(PendingIdentity(m.kind.name,m.identity().key,2,System.currentTimeMillis()),ids)
    fun settled(vararg changed:Media){refresh++;answered++;vm.invalidateIdentityIndex();vm.identityRunner.offer(changed.toList(),2)}
    fun takeBack(other:Media){
        val known=record ?: return
        coroutine.launch{
            try{
                withContext(Dispatchers.IO){
                    val cache=MetadataCache(MetadataCacheDb.get(context),vm.engine.crypto,vm.engine.db)
                    val match=requireNotNull(cache.match(metadataCacheKey(media,language)))
                    CatalogEngine.gate.withLock{check(cache.accept(MetadataFilterIdentity.from(other),language,known,match,other.identity().year));regroup(other)}
                    Collections.engine(context).resolve(listOf(vm.engine.crypto.externalRef(match.provider,match.kind,match.externalId)))
                }
                reviewError=null;settled(media,other)
            }catch(e:CancellationException){throw e}catch(_:Exception){reviewError=tr("Match niet gewijzigd. Controleer de huidige bron en gegevens.");refresh++}
        }
    }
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
        if(!smartEnabled) emptyList() else rankStreams(versions,enabled,vm.poolStatus(),vm.positionsFor(versions.map{it.media}),preferences.copy(original=record?.details?.originalLanguage),
            local?.evidence ?: PlaybackEvidence(),System.currentTimeMillis())
    }
    var viaAccounts by remember{mutableStateOf(emptyMap<String,List<Source>>())}
    LaunchedEffect(versions,vm.sources){viaAccounts=versions.associate{detailVersionKey(it.media) to vm.accountsWith(it.media)}}
    val byMedia=remember(ranks){ranks.associateBy{it.media}}
    val ordered=remember(versions,ranks){
        val order=ranks.mapIndexed{i,r->r.media to i}.toMap()
        versions.sortedBy{order[it.media] ?: Int.MAX_VALUE}
    }
    val best=ranks.firstOrNull{it.recommended}
    val compare=ranks.count{it.score!=null}>1
    var processSettings by remember{mutableStateOf(false)}
    val detailScroll=rememberScrollState()
    KeepScroll(detailScroll,vm.titleSearches.size>LocalSearchLayer.current)
    val detailState=rememberSaveableStateHolder()
    val openSections=remember(media.source,media.id){mutableStateMapOf<String,Boolean>()}
    if(!visibleDialog)return
    // A search for a missing film lies on top: this window waits, and everything that was opened from it as well.
    if(vm.titleSearches.size<=LocalSearchLayer.current){
    BackScreenChrome()
    detailState.SaveableStateProvider("detail"){CompositionLocalProvider(LocalOpenSections provides openSections){
    FullScreenDialog(onClose){
        val help=remember{HelpController()}
        val enter=remember{Animatable(0f)}
        LaunchedEffect(Unit){enter.animateTo(1f,tween(240,easing=FastOutSlowInEasing))}
        Surface(modifier=Modifier.fillMaxSize().graphicsLayer{
            alpha=(enter.value*1.6f).coerceAtMost(1f)
            translationY=(1f-enter.value)*56.dp.toPx()
        },color=MaterialTheme.colorScheme.surface){
            HelpHost(help,Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)){
            Column(Modifier.fillMaxSize().helpTopic("screen.details").windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal+WindowInsetsSides.Bottom))){
            Box(Modifier.weight(1f).fillMaxWidth()){
                val barColor=MaterialTheme.colorScheme.surface
                Row(Modifier.zIndex(1f).fillMaxWidth().drawBehind{
                    // Transparent over the picture, solid as soon as text scrolls underneath.
                    drawRect(barColor,alpha=if(compact)1f else (detailScroll.value/(size.width*.55f)).coerceIn(0f,1f))
                }.windowInsetsPadding(WindowInsets.statusBars).padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically){
                    IconButton(onClick=onClose){Icon(Icons.Default.ArrowBack,tr("Terug"))}
                    Text(if(compact)tr("Stream kiezen") else if(isSeries)tr("Serie") else tr("Details"),Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    LibraryBookmark(media,vm,Modifier.helpTopic("details.watchlist"))
                    IconButton(onClick={vm.favorite(media)},modifier=Modifier.helpTopic("details.favorite")){
                        Icon(if(vm.isFavorite(media))Icons.Default.Star else Icons.Default.StarBorder,
                            if(vm.isFavorite(media))tr("Favoriet verwijderen") else tr("Favoriet toevoegen"))
                    }
                    Box{
                        IconButton(onClick={menu=true}){Icon(Icons.Default.MoreVert,tr("Metadata-opties"))}
                        DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
                            DropdownMenuItem(text={Text(tr("Uitleg op deze pagina"))},leadingIcon={Icon(Icons.Default.HelpOutline,null)},onClick={menu=false;help.start(HelpBook.load(context))})
                            if(knowledgeCapability)DropdownMenuItem(text={Text(trResource(R.string.knowledge_action))},onClick={menu=false;compact=false;knowledgeRequest++})
                            DropdownMenuItem(text={Text(tr("Matchingblokkade uitleggen"))},onClick={menu=false;matchingInfo=true})
                            DropdownMenuItem(text={Text(tr("Metadata zoeken, wijzigen of verwijderen"))},onClick={
                                menu=false;manualOpened=true;edit=true
                            })
                        }
                    }
                }
                Column(Modifier.fillMaxSize().verticalScroll(detailScroll)){
                    ImmersiveDetailsHeader(media,source,visual,compact,
                        topSpace=WindowInsets.statusBars.asPaddingValues().calculateTopPadding()+56.dp,
                        kindLine=seasons?.let{s->listOf(tr("Serie"),if(s.list.isEmpty())seriesSize(record?.details?.seasons ?: 0,0) else seriesSize(s.list)).filter{it.isNotBlank()}.joinToString(" · ")}){detailScroll.value}
                    Column(Modifier.fillMaxWidth().padding(start=16.dp,end=16.dp,top=14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                    if(compact)TextButton(onClick={compact=false}){Text(tr("Volledige details"))}
                    if(sameAs!=null && !compact)SameTitlePanel(sameAs,media,vm,language,ids,record?.externalId,{answered++},onOther)
                    if(seasons!=null)vm.seriesSummary(seasons.parent)?.let{SeriesProgressLabel(it,lastObserved=seasons.list.isEmpty())}
                    val selected=best?.media ?: versions.firstOrNull{it.confidence==LocalVersionConfidence.CURRENT}?.media ?: media
                    if(media.kind==MediaKind.MOVIE){
                        val entry=vm.progressEntry(selected)
                        DetailWatchProgress(entry?.position ?: vm.resumePosition(selected),entry?.fraction(),entry?.duration)
                    }
                    val canRetry=posterMode!=0 && versions.any{it.posterHint==tr("Posterbewijs nog niet beschikbaar")}
                    val direct=versions.firstOrNull{it.confidence==LocalVersionConfidence.CURRENT && !it.outsideFilters}?.media
                    val playable=best?.media ?: direct
                    val showScore=compare && best!=null
                    val shelf by OfflineShelf.state.collectAsState()
                    val keptReady=versions.firstOrNull{it.confidence==LocalVersionConfidence.CURRENT && shelf.item(it.media)?.ready==true}?.media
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
                    // One version is enough: the menu follows the one that is stored, and otherwise the one that would play.
                    val kept=versions.firstOrNull{it.confidence!=LocalVersionConfidence.REJECTED && shelf.item(it.media)!=null}?.media
                    val episode=seasons?.let{vm.startEpisode(it.parent,it.list)}
                    Box(Modifier.helpTopic("details.play")){PlaybackActionBar(when{
                        episode!=null->(if(vm.resumePosition(episode)>0L)tr("Verder") else tr("Afspelen"))+" · "+episodeCode(episode)
                        showScore && resume->tr("Slim verder kijken")
                        showScore->tr("Slim afspelen")
                        resume->tr("Verder kijken")
                        else->tr("Afspelen")
                    },play={if(seasons!=null && !compact){if(episode!=null)vm.openSeries(seasons.parent,start=episode)}else if(keptReady!=null)vm.play(keptReady) else if(best!=null)play(media,true) else direct?.let{play(it,false)}},profile=profilePicker,enabled=if(seasons!=null && !compact)episode!=null else playable!=null || keptReady!=null){close->
                        WatchMenuItems(vm,selected,kept ?: selected,close)
                        if(canRetry)DropdownMenuItem(text={Text(tr("Posters opnieuw vergelijken"))},onClick={close();posterRetry++})
                        if(scope!=null)DropdownMenuItem(text={Text(if(vm.outsideBrowse)tr("Alleen binnen actieve filters") else tr("Ook versies buiten actieve filters"))},onClick={close();vm.setOutsideBrowse(!vm.outsideBrowse)})
                        if(showScore)DropdownMenuItem(text={Text(tr("Uitleg streamscore"))},onClick={close();scoreInfo=true})
                    }}
                    (kept ?: selected).let{OfflineStatus(it,vm);OfflineAwayStatus(it,vm);WatchOnStatus(it,vm)}
                    if(scoreInfo)AlertDialog(onDismissRequest={scoreInfo=false},title={Text(tr("Streamscore"))},text={Text(tr("Score tot 100 voor jouw voorkeuren. Alleen bevestigde versies binnen je filters tellen mee."))},confirmButton={TextButton(onClick={scoreInfo=false}){Text(tr("Sluiten"))}})
                    if(seasons!=null && !compact)SeriesSeasonsSection(media,seasons,record,vm){m,season->vm.entryActions.cancel();vm.openSeries(m,season)}
                    // A series is about its seasons; where they come from stands further down, for whoever wants to choose.
                    val streams:@Composable ()->Unit={Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
                    if(isSeries && !compact)HorizontalDivider()
                    var streamDetails by rememberSaveable{mutableStateOf(false)}
                    var streamsOpen by rememberSaveable{mutableStateOf(chooserOnly)}
                    Row(Modifier.fillMaxWidth().helpTopic("details.streams"),verticalAlignment=Alignment.CenterVertically){
                        Row(Modifier.weight(1f).clickable{streamsOpen=!streamsOpen}.padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
                            Text((if(isSeries)tr("Beschikbare bronnen · ") else tr("Beschikbare streams · "))+versions.size,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                            Icon(if(streamsOpen)Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,if(isSeries)(if(streamsOpen)tr("Bronnen inklappen") else tr("Bronnen uitklappen")) else if(streamsOpen)tr("Streams inklappen") else tr("Streams uitklappen"))
                        }
                        TextButton(onClick={streamDetails=!streamDetails;if(streamDetails)streamsOpen=true},contentPadding=PaddingValues(horizontal=4.dp)){
                            Text(tr("Details"));Icon(if(streamDetails)Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,if(streamDetails)tr("Inklappen") else tr("Uitklappen"))
                        }
                    }
                    if(!chooserOnly && media.kind in setOf(MediaKind.MOVIE,MediaKind.SERIES))KnowledgeSyncRow(media,versions.map{it.media},knowledgeRequest)
                    if(streamsOpen){
                    if(seasons!=null){
                        if(!compact)Text(tr("Je hoeft niets te kiezen: StreamCore pakt zelf een bron met afleveringen. Hier kies je er een met de hand."),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        val unread=versions.map{it.media}.filter{vm.observedEpisodes(it)==null}.take(12)
                        LaunchedEffect(versions.map{detailVersionKey(it.media)}){for(m in unread)try{vm.episodesOf(m)}catch(e:CancellationException){throw e}catch(_:Exception){/* Says so on its card. */}}
                    }
                    if(posterProgress)Text(tr("Originele posters vergelijken…"),style=MaterialTheme.typography.bodySmall)
                    if(scope!=null && allVersions.any{it.outsideFilters})Text(tr("{0} binnen filters · {1} extra",allVersions.count{!it.outsideFilters && it.confidence !in setOf(LocalVersionConfidence.REJECTED,LocalVersionConfidence.REVIEW_REQUIRED)},allVersions.count{it.outsideFilters && it.confidence !in setOf(LocalVersionConfidence.REJECTED,LocalVersionConfidence.REVIEW_REQUIRED)}),style=MaterialTheme.typography.labelSmall)
                    if(versions.isEmpty())Text(tr("Geen actieve lokale stream beschikbaar."))
                    ordered.forEach{v->
                        val m=v.media
                        StreamVersionCard(v,sourceName(m),local?.evidence?.tracks?.get(streamTrackKey(m)),vm.resumePosition(m),
                            play={play(m,false)},progress=vm.progressEntry(m),reference=media,rank=byMedia[m]?.takeIf{compare || it.blocked!=null},review=if(local?.identity==null && (v.confidence==LocalVersionConfidence.CURRENT || v.media.identity().key!=media.identity().key))null else ({reviewError=null;review=v}),watchActions={close->WatchMenuItems(vm,m,close=close)},expandedDetails=streamDetails,episodes=if(isSeries)vm.observedEpisodes(m)?.let{list->seriesSize(list.map{it.season}.distinct().size,list.size)}?.ifBlank{null} ?: tr("Nog niet gecontroleerd") else null,
                            inUse=seasons?.parent?.let{it.source==m.source && it.id==m.id && seasons.list.isNotEmpty()}==true,accounts=viaAccounts[detailVersionKey(m)].orEmpty(),source=enabled.find{it.id==m.source},preferences=preferences,original=record?.details?.originalLanguage,choosePoster=if(v.confidence in setOf(LocalVersionConfidence.CURRENT,LocalVersionConfidence.CONFIRMED,LocalVersionConfidence.USER_CONFIRMED,LocalVersionConfidence.POSTER_CONFIRMED)) ({posterChoice=m;posterChoiceError=false}) else null)
                    }
                    if(rejected.isNotEmpty())DetailSection(tr("Afgewezen / te beoordelen relaties · ")+rejected.size){
                        rejected.forEach{v->
                            OutlinedButton(onClick={reviewError=null;review=v},modifier=Modifier.fillMaxWidth()){
                                Text(v.media.group+tr(" · Match wijzigen"))
                            }
                        }
                    }
                    }
                    }}
                    if(!isSeries || compact)streams()
                    if(!compact && depth<8)local?.otherVersions?.takeIf{it.isNotEmpty()}?.let{others->
                        DetailSection(tr("Andere versies · ")+others.size,initiallyOpen=others.any{it.refused},id="namesakes:"+others.count{it.refused}){
                            others.forEach{namesake->
                                val other=namesake.media
                                Row(Modifier.fillMaxWidth().clickable{otherDetail=other}.padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                    MetadataCardArtwork(other,enabled.find{it.id==other.source},rememberMetadataVisual(other),Modifier.width(38.dp).height(57.dp))
                                    Column(Modifier.weight(1f)){
                                        Text(other.displayTitle()+" · "+(namesake.year?.toString() ?: tr("Jaar onbekend")),style=MaterialTheme.typography.bodyMedium)
                                        if(namesake.refused)Text(tr("Door jou uit deze bundel gehaald"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    var actions by remember(other.source,other.id){mutableStateOf(false)}
                                    Box{IconButton(onClick={actions=true}){Icon(Icons.Default.MoreVert,tr("Versieopties"))};DropdownMenu(actions,{actions=false}){
                                        DropdownMenuItem(text={Text(if(vm.isFavorite(other))tr("Favoriet verwijderen") else tr("Favoriet toevoegen"))},onClick={vm.favorite(other);actions=false})
                                        if(namesake.refused && record!=null)DropdownMenuItem(text={Text(tr("Toch dezelfde titel"))},onClick={actions=false;takeBack(other)})
                                        WatchMenuItems(vm,other){actions=false}
                                    }}
                                }
                            }
                        }
                    }
                    reviewError?.let{Text(it,color=MaterialTheme.colorScheme.error)}
                    if(local==null && !failed)LinearProgressIndicator(Modifier.fillMaxWidth())
                    if(failed)Text(tr("Extra lokale versies konden niet worden geladen."),style=MaterialTheme.typography.bodySmall)
                    if(!compact){
                    // An answer about the title ends the search that was still open.
                    val behind=otherDetail!=null || openedSeries!=null || openedPerson!=null
                    if(!edit && !manualOpened && source!=null)key(answered){AutomaticMetadataPanel(media,language,ids,covered=behind,onDiagnostic={metadataReason=it},onBusy={metadataBusy=it}){manualOpened=true;edit=true}}
                    val overview=record?.overview?.takeIf{it.isNotBlank()} ?: media.description.takeIf{it.isNotBlank()}
                    DetailSection(tr("Samenvatting"),initiallyOpen=true,topic="details.summary"){
                        Text(overview ?: tr("Geen samenvatting beschikbaar."))
                    }
                    if(media.kind==MediaKind.MOVIE && depth<8)FilmSeriesSection(media,record,vm,behind,{otherDetail=it}){openedSeries=it}
                    val people:@Composable ()->Unit={if(depth<8 && (record?.extended!=null || record==null && remember{ExtensionPreference(context).hasSelection()}))PeopleSections(record,metadataBusy && source!=null && !edit && !manualOpened,language,vm,behind,crewOpen=isSeries){openedPerson=it}}
                    if(isSeries)people()
                    if(record?.details!=null)DetailSection(tr("Film- en serie-informatie")){MetadataFacts(record.details)}
                    LocalTrailerSection(media,record,vm,ids,local?.currentVisible==true && (local?.currentOutside!=true || vm.outsideBrowse))
                    if(!isSeries)people()
                    if(depth<8)record?.extended?.let{ExtendedMetadataSection(media,record,language,vm,behind){otherDetail=it}}
                    record?.details?.episodes?.takeIf{it.isNotEmpty()}?.let{episodes->
                        DetailSection(tr("Afleveringsinformatie uit metadata")){
                            Text(tr("Geen bevestiging van lokale afspeelbaarheid."),style=MaterialTheme.typography.bodySmall)
                            episodes.sortedWith(compareBy<MetadataEpisode>{it.season}.thenBy{it.number}).forEach{e->
                                Text("S"+e.season+" E"+e.number+" · "+e.title,style=MaterialTheme.typography.titleSmall)
                                e.runtime?.let{Text("$it min",style=MaterialTheme.typography.bodySmall)}
                                if(e.overview.isNotBlank())Text(e.overview)
                            }
                        }
                    }
                    if(isSeries)streams()
                    DetailSection(tr("Technische informatie")){
                        Text(tr("Originele providertitel: ")+media.title,style=MaterialTheme.typography.bodySmall)
                        Text(tr("Taal uit externe metadata is niet hetzelfde als beschikbare tracks. Trackinformatie komt uit playback of een complete MKV-trackheader."),style=MaterialTheme.typography.bodySmall)
                        if(inspectionEnabled)Text(inspectionStatus,style=MaterialTheme.typography.bodySmall)
                    }
                    }
                    Spacer(Modifier.height(8.dp))
                    }
                }
            }
            ProcessQueueBar(vm.progress,vm.importing){processSettings=true}
            }
            }
        }
    }
    }}
    }
    posterChoice?.let{chosen->
        val candidates=versions.filter{it.confidence in setOf(LocalVersionConfidence.CURRENT,LocalVersionConfidence.CONFIRMED,LocalVersionConfidence.USER_CONFIRMED,LocalVersionConfidence.POSTER_CONFIRMED)}.map{it.media}.plus(media).distinctBy{it.source to it.id}
        var saving by remember(chosen){mutableStateOf(false)}
        fun save(selected:Media?){
            saving=true
            coroutine.launch{
                try{
                    val saved=withContext(Dispatchers.IO){PosterChoiceStore.select(context,candidates,selected)}
                    if(saved)posterChoice=null else posterChoiceError=true
                }catch(e:CancellationException){throw e}catch(_:Exception){posterChoiceError=true}
                finally{saving=false}
            }
        }
        Dialog(onDismissRequest={if(!saving)posterChoice=null},properties=DialogProperties(usePlatformDefaultWidth=false,securePolicy=protectedCapturePolicy())){
            Surface(Modifier.fillMaxWidth().padding(12.dp),shape=MaterialTheme.shapes.large){
                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                    Text(tr("Hoofdposter kiezen"),style=MaterialTheme.typography.titleLarge)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f).clickable(enabled=!saving){save(chosen)}){
                            Text(tr("Geselecteerde stream"),style=MaterialTheme.typography.labelSmall)
                            ProviderArtwork(chosen,enabled.find{it.id==chosen.source},Modifier.fillMaxWidth().aspectRatio(2f/3f))
                        }
                        Icon(Icons.Default.CompareArrows,null,Modifier.size(16.dp))
                        Column(Modifier.weight(1f).clickable(enabled=!saving){posterChoice=null}){
                            Text(tr("Huidige poster"),style=MaterialTheme.typography.labelSmall)
                            MetadataCardArtwork(media,source,visual,Modifier.fillMaxWidth().aspectRatio(2f/3f))
                        }
                        Icon(Icons.Default.CompareArrows,null,Modifier.size(16.dp))
                        Column(Modifier.weight(1f).clickable(enabled=!saving && visual?.poster!=null){save(null)}){
                            Text(tr("Metadata"),style=MaterialTheme.typography.labelSmall)
                            val image=visual?.poster
                            if(image!=null)Image(image,tr("Metadata-poster"),Modifier.fillMaxWidth().aspectRatio(2f/3f),contentScale=ContentScale.Fit)
                            else Text(tr("Niet beschikbaar"))
                        }
                    }
                    if(saving)LinearProgressIndicator(Modifier.fillMaxWidth())
                    if(posterChoiceError)Text(tr("Posterkeuze niet opgeslagen."),color=MaterialTheme.colorScheme.error)
                    TextButton(onClick={posterChoice=null},enabled=!saving){Text(tr("Annuleren"))}
                }
            }
        }
    }
    openedPerson?.let{PersonDialog(it,vm,language,depth){openedPerson=null}}
    openedSeries?.let{FilmSeriesDialog(it,vm,depth){openedSeries=null}}
    otherDetail?.let{other->MediaDetailsDialog(other,vm,depth=depth+1){otherDetail=null}}
    if(processSettings)ProcessSettingsDialog(vm){processSettings=false}
    if(matchingInfo)AlertDialog(onDismissRequest={matchingInfo=false},title={Text(tr("Matchingblokkade uitleggen"))},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(tr("Streamgroepering"),style=MaterialTheme.typography.titleSmall)
            if(matchingReasons.isEmpty())Text(tr("Beslissingen ophalen…"))
            matchingReasons.forEach{Text(it,style=MaterialTheme.typography.bodySmall)}
            HorizontalDivider()
            Text(tr("Metadatamatch"),style=MaterialTheme.typography.titleSmall)
            Text(if(record!=null)tr("Metadata gekoppeld") else metadataReason.ifBlank{tr("Nog geen metadatabeslissing")},style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={TextButton(onClick={matchingInfo=false}){Text(tr("Sluiten"))}})
    if(edit)MetadataDialog(media){edit=false}
    review?.let{candidate->MatchReviewDialog(media,allVersions.firstOrNull{detailVersionKey(it.media)==detailVersionKey(candidate.media)} ?: candidate,{m->enabled.find{it.id==m.source}},visual,reviewBusy,local?.identity!=null,{review=null}){decision->
        reviewBusy=true
        val identity=local?.identity
        coroutine.launch{
            try{
                // With a known title the word of the user is about that title, whatever the provider calls the stream.
                if(decision=="REJECT" && identity!=null){
                    val other=candidate.media
                    withContext(Dispatchers.IO){
                        CatalogEngine.gate.withLock{
                            MetadataCache(MetadataCacheDb.get(context),vm.engine.crypto,vm.engine.db).refuse(MetadataFilterIdentity.from(other),identity.first,identity.second)
                            regroup(other)
                        }
                        Collections.engine(context).resolve(listOf(vm.engine.crypto.externalRef(identity.first,other.kind.name,identity.second)))
                    }
                    review=null;settled(media,other)
                    // The page of the stream itself looks by itself, and shows the choices.
                    if(candidate.confidence!=LocalVersionConfidence.CURRENT){WrongMatch.lookAgain(context,other,language,ids);refresh++}
                    return@launch
                }
                withContext(Dispatchers.IO){CatalogEngine.gate.withLock{
                    ProgressiveIdentityIndex(vm.engine.db,MetadataCacheDb.get(context),vm.engine.crypto,{if(MetadataPreferences(context).automatic())ExtensionPreference(context).read() else null}){ResourcePreferences(context).posterMode()}.review(media,candidate.media,ids,decision)
                }}
                review=null;refresh++;vm.invalidateIdentityIndex();vm.identityRunner.offer(listOf(media,candidate.media),2)
            }catch(e:CancellationException){throw e}
            catch(_:Exception){reviewError=tr("Match niet gewijzigd. Controleer de huidige bron en gegevens.");review=null;refresh++}
            finally{reviewBusy=false}
        }
    }}
}
