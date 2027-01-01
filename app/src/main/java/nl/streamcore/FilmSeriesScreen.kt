package nl.streamcore

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import java.util.Locale

/** A search that was opened for one title that is not, or not certainly, in the catalog. A [ref] still leads to its details; with [details] those come first. */
internal data class TitleSearch(val title:String,val ref:String?,val kind:MediaKind=MediaKind.MOVIE,val details:Boolean=false)
/** How many of those searches lie under the current screen. Dialogs of a lower layer wait, with their state, until it is closed. */
internal val LocalSearchLayer=staticCompositionLocalOf{0}
internal const val MAX_TITLE_SEARCHES=5

/** Sections fill in one by one when a window returns, so its old position only exists again after a moment. A touch ends the wait. */
@Composable internal fun KeepScroll(state:ScrollState,away:Boolean){
    var kept by remember(state){mutableIntStateOf(0)}
    LaunchedEffect(state,away){
        if(away){kept=state.value;return@LaunchedEffect}
        if(kept==0)return@LaunchedEffect
        val restore=launch{snapshotFlow{state.maxValue to state.value}.collect{(max,now)->if(now<kept && max>now)state.scrollTo(kept)}}
        withTimeoutOrNull(2500){state.interactionSource.interactions.first{it is DragInteraction.Start}}
        restore.cancel();kept=0
    }
}
/** Null while the first read runs. */
@Composable internal fun rememberFilmSeries(vm:MainModel,enabled:Boolean=true):List<FilmSeries>?{
    val context=LocalContext.current.applicationContext
    if(!enabled)return emptyList()
    val library=remember(context){SeriesSync.library(context)}
    val profile=SeriesOwnOrders.revision.intValue.let{SeriesShare.scope(context,vm.profile).id}
    return key(profile){remember(library){library.observe(profile).catch{e->if(e is CancellationException)throw e;emit(emptyList())}.flowOn(Dispatchers.IO)}.collectAsState(initial=null).value}
}
@Composable internal fun seenFilms(vm:MainModel):Set<PhysicalCatalogKey>{
    val now=seenItems(MediaKind.MOVIE,vm.watchProgress,vm.historyEnabled)
    // Playback stores its position every few seconds; only a changed set matters here.
    return remember(now){now}
}
/** A film of a series: the regular card when it can be played, dimmed when it is not in the catalog. */
@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun SeriesFilmCard(film:SeriesFilm,place:Int,vm:MainModel,current:Boolean,seen:Boolean,openMedia:(Media)->Unit){
    val context=LocalContext.current.applicationContext
    val sources=vm.sources.filter{it.enabled}.map{it.id}
    var media by remember(film.ref){mutableStateOf<Media?>(null)}
    var resolved by remember(film.ref){mutableStateOf(false)}
    LaunchedEffect(film.links,sources){
        val library=SeriesSync.library(context)
        val started=vm.watchProgress.values.filter{!it.deleted && it.kind==MediaKind.MOVIE}.mapTo(HashSet()){PhysicalCatalogKey(it.source,it.id)}
        media=try{withContext(Dispatchers.IO){library.media(film,sources,started)}}catch(e:CancellationException){throw e}catch(_:Exception){null}
        resolved=true
    }
    val m=media
    Column(Modifier.fillMaxWidth().then(if(current)Modifier.semantics{stateDescription=tr("Deze film")} else Modifier)){
        Box(if(current)Modifier.border(2.dp,MaterialTheme.colorScheme.primary,MaterialTheme.shapes.small).padding(4.dp) else Modifier){
            if(m!=null)MediaGridCard(m,vm.sources.find{it.id==m.source},vm.isFavorite(m),vm.resumePosition(m),play={vm.play(m)},favorite={vm.favorite(m)},vm=vm,openDetails={x,_->if(!current)openMedia(x)},poster=true)
            else if(film.available && !resolved)Column{Surface(Modifier.fillMaxWidth().aspectRatio(2f/3f),shape=MaterialTheme.shapes.small,color=MaterialTheme.colorScheme.surfaceVariant){};CardLines()}
            else MissingFilm(film){vm.searchTitle(film.entry.title,film.ref,details=film.upcoming())}
            Row(Modifier.align(Alignment.TopStart).padding(4.dp).background(Color.Black.copy(alpha=.74f),MaterialTheme.shapes.small).padding(horizontal=7.dp,vertical=2.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(3.dp)){
                Text("$place",Modifier.semantics{contentDescription=tr("Deel {0}",place)},color=Color.White,style=MaterialTheme.typography.labelMedium,fontWeight=FontWeight.Bold)
                if(seen)Icon(Icons.Default.Check,tr("Gezien"),Modifier.size(13.dp),tint=AvailableGreen)
            }
        }
        if(film.label.isNotBlank())Text(storyLabel(film.label),Modifier.padding(top=2.dp),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}
/** Announced: its details, because a search cannot find anything yet. Otherwise: search for it. */
@Composable private fun MissingFilm(film:SeriesFilm,open:()->Unit){
    val soon=film.upcoming()
    val checking=SeriesMetadata.checking.collectAsState().value==film.ref
    Column(Modifier.fillMaxWidth().clickable(onClickLabel=if(soon)tr("Details van {0}",film.entry.title) else tr("Zoeken naar {0}",film.entry.title),onClick=open).semantics(mergeDescendants=true){}.testTag("missing:"+film.ref)){
        Box{
            ExternalPoster(film.ref,film.entry.title,Modifier.fillMaxWidth().aspectRatio(2f/3f).alpha(.38f))
            Icon(if(soon)Icons.Default.Info else Icons.Default.Search,null,Modifier.align(Alignment.Center).background(Color.Black.copy(alpha=.6f),androidx.compose.foundation.shape.CircleShape).padding(10.dp).size(22.dp),tint=Color.White)
            AvailabilityBadge(if(soon)Availability.SOON else if(film.available)Availability.REMOVED else film.entry.state,Modifier.align(Alignment.BottomStart).padding(3.dp),label=when{checking->tr("Controleren…");soon->Availability.SOON.label;film.available->Availability.REMOVED.label;else->film.entry.state.label})
        }
        Text(film.entry.title,Modifier.padding(top=6.dp).alpha(.7f),style=MaterialTheme.typography.labelLarge,maxLines=1,overflow=TextOverflow.Ellipsis)
        Text(film.entry.year?.toString() ?: tr("Jaar onbekend"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// --- details of one film ---------------------------------------------------------------------------------------
/** The collections of the opened film, the best known first and the others closed. Absent when there is none, and silent when no extension can tell. */
@Composable internal fun FilmSeriesSection(media:Media,record:MetadataRecord?,vm:MainModel,covered:Boolean,openMedia:(Media)->Unit,openSeries:(String)->Unit){
    val context=LocalContext.current.applicationContext
    var found by remember(media.source,media.id){mutableStateOf<String?>(null)}
    var editing by rememberSaveable(media.source,media.id){mutableStateOf<String?>(null)}
    LaunchedEffect(media.source,media.id,record?.externalId){
        try{
            val ref=found ?: SeriesSync.film(context,media,record)?.also{found=it}
            if(ref!=null && record!=null)SeriesSync.discover(context,ref,record)
        }catch(e:TimeoutCancellationException){}catch(e:CancellationException){throw e}catch(_:Exception){/* Optional knowledge; the film works without it. */}
    }
    val ref=found ?: return
    val all=rememberFilmSeries(vm) ?: return
    // Outside the collection itself: leaving out this very film must not close the screen it is done on.
    editing?.let{k->all.firstOrNull{it.key==k}?.let{SeriesEditorDialog(it,all,vm){editing=null}}}
    val here=all.filter{s->s.films.any{it.ref==ref}}.associateBy{it.key}
    // Decided when a collection comes or goes, so a new number of votes never swaps them under a finger.
    val order=remember(ref,here.keys){collectionsOf(ref,here.values.toList()).map{it.key}}
    val series=order.mapNotNull(here::get)
    if(series.isEmpty())return
    Column(Modifier.fillMaxWidth().helpTopic("details.series").testTag("film-series"),verticalArrangement=Arrangement.spacedBy(8.dp)){
        HorizontalDivider()
        key(series[0].key){CollectionOfFilm(series[0],ref,media,vm,covered,openMedia,openSeries){editing=it}}
        val more=series.drop(1)
        AnimatedVisibility(more.isNotEmpty(),enter=fadeIn()+expandVertically(),exit=fadeOut()+shrinkVertically()){
            DetailSection(tr("Meer collecties ({0})",more.size),id="more-collections"){
                more.forEachIndexed{i,s->key(s.key){
                    if(i>0)HorizontalDivider()
                    CollectionOfFilm(s,ref,media,vm,covered,openMedia,openSeries){editing=it}
                }}
            }
        }
    }
}
@Composable private fun CollectionOfFilm(series:FilmSeries,ref:String,media:Media,vm:MainModel,covered:Boolean,openMedia:(Media)->Unit,openSeries:(String)->Unit,edit:(String)->Unit){
    val context=LocalContext.current.applicationContext
    val key=series.key
    val arrangement=rememberSeriesArrangement(vm,series)
    val order=arrangement.order;val films=arrangement.films
    val at=films.indexOfFirst{it.ref==ref}
    val seen=seenFilms(vm)
    val row=rememberLazyListState()
    var placed by rememberSaveable(media.source,media.id){mutableStateOf("")}
    // Only when the place changes: whoever returns finds the row as it was.
    LaunchedEffect(at,order){val place="$order:$at";if(at>=0 && placed!=place){row.scrollToItem((at-1).coerceAtLeast(0));placed=place}}
    val sources=vm.sources.filter{it.enabled}.map{it.id}
    // These posters go before background work; the details they belong to go before them.
    LaunchedEffect(key,sources,covered){if(!covered)try{val onScreen={row.layoutInfo.visibleItemsInfo.mapNotNull{it.key as? String}.toSet()}
        SeriesMetadata.recognise(context,films,sources,1,onScreen);SeriesMetadata.complete(context,films.filter{it.available},sources,1,onScreen)}catch(e:CancellationException){throw e}catch(_:Exception){}}
    Column(Modifier.fillMaxWidth().testTag("collection:$key"),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Row(Modifier.fillMaxWidth().clickable(onClickLabel=tr("Collectie openen")){openSeries(key)}.padding(top=6.dp),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){
                Text(if(at>=0)tr("Deel {0} van {1}",at+1,films.size) else tr("Filmreeks"),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
                Text(series.title,Modifier.semantics{heading()},style=MaterialTheme.typography.titleLarge,maxLines=2,overflow=TextOverflow.Ellipsis)
                Text(seriesProgress(series,seen).label(),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.ChevronRight,null)
        }
        OrderSwitch(arrangement){edit(key)}
        LazyRow(state=row,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            itemsIndexed(films,key={_,f->f.ref}){i,f->Box(quietly(Modifier.width(124.dp))){SeriesFilmCard(f,i+1,vm,f.ref==ref,f.links.any{it in seen},openMedia)}}
        }
    }
}

// --- one series ------------------------------------------------------------------------------------------------
@Composable internal fun FilmSeriesPage(key:String,vm:MainModel,back:()->Unit,close:()->Unit,covered:Boolean=false,
    /** The collections, when the screen around it reads them already. */
    read:@Composable ()->List<FilmSeries>?={rememberFilmSeries(vm)},openMedia:(Media)->Unit){
    val all=read()
    val series=all?.firstOrNull{it.key==key}
    if(series==null){
        Column(Modifier.fillMaxSize()){
            SettingsBar(tr("Collectie"),back,close)
            if(all==null)LinearProgressIndicator(Modifier.fillMaxWidth()) else Empty(tr("Niet gevonden"),tr("Deze collectie is niet meer bekend."))
        }
        return
    }
    FilmSeriesContent(series,all,vm,back,covered,openMedia)
}
@Composable private fun FilmSeriesContent(series:FilmSeries,all:List<FilmSeries>,vm:MainModel,back:()->Unit,covered:Boolean,openMedia:(Media)->Unit){
    val context=LocalContext.current.applicationContext
    var editing by rememberSaveable(series.key){mutableStateOf(false)}
    if(editing)SeriesEditorDialog(series,all,vm){editing=false}
    val arrangement=rememberSeriesArrangement(vm,series)
    val order=arrangement.order;val films=arrangement.films
    val seen=seenFilms(vm)
    val progress=remember(films,seen){seriesProgress(series,seen,order,films=films)}
    val sources=vm.sources.filter{it.enabled}.map{it.id}
    // Opening a collection puts its films in front of everything that waits.
    val behind=covered || vm.titleSearches.size>LocalSearchLayer.current
    val grid=rememberLazyGridState()
    val latest by rememberUpdatedState(films)
    // Every film that is recognised changes this page; that must not cancel the lookup of the next one.
    LaunchedEffect(series.key,sources,behind){if(!behind)snapshotFlow{latest}.distinctUntilChangedBy{all->all.map{Triple(it.ref,it.available,it.possible)}.toSet()}.conflate().collect{
        val onScreen={grid.layoutInfo.visibleItemsInfo.mapNotNull{i->i.key as? String}.toSet()}
        try{SeriesMetadata.recognise(context,it,sources,1,onScreen);SeriesMetadata.complete(context,latest,sources,1,onScreen)}catch(e:CancellationException){throw e}catch(_:Exception){}
    }}
    var runtimes by remember(series.key){mutableStateOf(emptyMap<String,Int>())}
    LaunchedEffect(series,sources){
        runtimes=try{withContext(Dispatchers.IO){
            val library=SeriesSync.library(context);val language=MetadataPreferences(context).language()
            films.filter{it.available}.mapNotNull{f->library.media(f,sources)?.let{acceptedMetadata(context,it,language)}?.details?.runtime?.let{f.ref to it}}.toMap()
        }}catch(e:CancellationException){throw e}catch(_:Exception){emptyMap()}
    }
    val image=rememberExternalArt(series.cover?.ref,landscape=true,large=true)
    val background=MaterialTheme.colorScheme.background
    val glow=stageGlow()
    val height=LocalConfiguration.current.let{if(it.screenWidthDp>it.screenHeightDp)minOf(it.screenHeightDp*.62f,380f) else minOf(it.screenWidthDp*.95f,it.screenHeightDp*.52f)}.dp
    val enter=remember{Animatable(if(motionEnabled())0f else 1f)}
    LaunchedEffect(Unit){enter.animateTo(1f,tween(420,easing=FastOutSlowInEasing))}
    Box(Modifier.fillMaxSize()){
        fun offset()=if(grid.firstVisibleItemIndex==0)grid.firstVisibleItemScrollOffset.toFloat() else Float.MAX_VALUE/4
        Box(Modifier.fillMaxWidth().height(height).clipToBounds().graphicsLayer{translationY=-offset().coerceAtMost(size.height)*.45f;alpha=stageVisibility(offset(),size.height);val s=1.06f-.06f*enter.value;scaleX=s;scaleY=s}){
            Crossfade(image,Modifier.fillMaxSize(),tween(420),label="series backdrop"){
                if(it!=null)Image(it,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop) else Box(Modifier.fillMaxSize().drawBehind{drawRect(glow(size))})
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to background.copy(alpha=.55f),.25f to Color.Transparent,.55f to background.copy(alpha=.2f),.85f to background.copy(alpha=.86f),1f to background)))
        }
        LazyVerticalGrid(GridCells.Adaptive(108.dp),Modifier.fillMaxSize().testTag("series-films"),state=grid,contentPadding=PaddingValues(start=16.dp,end=16.dp,bottom=28.dp),
            horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
            item(key="head",span={GridItemSpan(maxLineSpan)}){
                Column(Modifier.graphicsLayer{alpha=enter.value;translationY=(1f-enter.value)*24.dp.toPx()},verticalArrangement=Arrangement.spacedBy(12.dp)){
                    Spacer(Modifier.height(height-132.dp))
                    Text(series.title,Modifier.semantics{heading()},style=if(series.title.length>24)MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displaySmall,fontWeight=FontWeight.Bold,maxLines=3,overflow=TextOverflow.Ellipsis)
                    Text((listOf(tr("{0} films",series.films.size),series.years)+series.genres.take(3)).filter{it.isNotBlank()}.joinToString("  ·  "),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    SeriesStatistics(series,progress,films,seen,runtimes)
                    progress.next?.let{next->NextFilm(next,vm,progress.seen>0,sources,openMedia)}
                    if(series.description.isNotBlank()){
                        var open by rememberSaveable{mutableStateOf(false)}
                        Text(series.description,Modifier.fillMaxWidth().clickable(onClickLabel=if(open)tr("Inklappen") else tr("Alles lezen")){open=!open},style=MaterialTheme.typography.bodyMedium,maxLines=if(open)Int.MAX_VALUE else 2,overflow=TextOverflow.Ellipsis)
                    }
                    OrderSwitch(arrangement){editing=true}
                    SharedSeriesCard(arrangement)
                    SuggestionCard(arrangement){editing=true}
                }
            }
            itemsIndexed(films,key={_,f->f.ref}){i,f->Box(quietly()){SeriesFilmCard(f,i+1,vm,false,f.links.any{it in seen},openMedia)}}
            item(key="note",span={GridItemSpan(maxLineSpan)}){
                Column{
                    if(films.any{!it.available})SettingsNote(tr("Een gedimde film staat niet in je catalogus. Tik erop om ernaar te zoeken."))
                    if(series.attribution.isNotBlank())SettingsNote(series.attribution)
                }
            }
        }
        val solid by remember{derivedStateOf{grid.firstVisibleItemIndex>0 || grid.firstVisibleItemScrollOffset>300}}
        val bar by animateFloatAsState(if(solid)1f else 0f,tween(200),label="bar")
        Row(Modifier.fillMaxWidth().drawBehind{drawRect(background,alpha=bar)}.padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically){
            IconButton(onClick=back,colors=IconButtonDefaults.iconButtonColors(containerColor=Color.Black.copy(alpha=.4f*(1f-bar)),contentColor=if(solid)MaterialTheme.colorScheme.onBackground else Color.White)){Icon(Icons.Default.ArrowBack,tr("Terug"))}
            Text(series.title,Modifier.weight(1f).padding(start=8.dp).alpha(bar).then(if(solid)Modifier else Modifier.clearAndSetSemantics{}),style=MaterialTheme.typography.titleLarge,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
    }
}
/** A bare year would look like a second year of release. */
internal fun storyLabel(value:String)=if(value.firstOrNull()?.isDigit()==true)tr("Speelt in {0}",value) else value
internal fun hours(minutes:Int)=if(minutes<60)"$minutes min" else "${minutes/60} u"+(if(minutes%60>0)" ${minutes%60} min" else "")
@Composable private fun SeriesStatistics(series:FilmSeries,p:SeriesProgress,films:List<SeriesFilm>,seen:Set<PhysicalCatalogKey>,runtimes:Map<String,Int>){
    val part by animateFloatAsState(p.fraction,tween(700,easing=FastOutSlowInEasing),label="progress")
    Column(Modifier.fillMaxWidth().testTag("series-statistics"),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Row(verticalAlignment=Alignment.Bottom){
            Text(if(p.finished)tr("Helemaal gezien") else tr("{0} van {1} gezien",p.seen,p.released),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
            Text("${(p.fraction*100).toInt()}%",style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.primary)
        }
        LinearProgressIndicator(progress={part},Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Statistic(tr("{0} van {1}",p.available,p.total),tr("in je catalogus"))
            series.average?.let{Statistic("★ "+String.format(AppLanguage.locale,"%.1f",it),tr("gemiddeld cijfer"))}
            if(runtimes.isNotEmpty()){
                val total=runtimes.values.sum();val watched=films.filter{f->f.links.any{it in seen}}.sumOf{runtimes[it.ref] ?: 0}
                // Never presented as the whole series while a running time is unknown.
                Statistic(hours(total),if(runtimes.size==p.available)tr("speelduur in catalogus") else tr("speelduur van {0} films",runtimes.size))
                if(watched in 1 until total)Statistic(hours(total-watched),tr("nog te gaan"))
            }
            val soon=p.total-p.released
            if(soon>0)Statistic("$soon",tr("binnenkort"))
        }
    }
}
@Composable private fun Statistic(value:String,label:String){
    Column(Modifier.background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha=.82f),MaterialTheme.shapes.medium).padding(horizontal=12.dp,vertical=8.dp).semantics(mergeDescendants=true){}){
        Text(value,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
        Text(label,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable private fun NextFilm(film:SeriesFilm,vm:MainModel,started:Boolean,sources:List<String>,openMedia:(Media)->Unit){
    val context=LocalContext.current.applicationContext
    val coroutine=rememberCoroutineScope()
    Button(onClick={coroutine.launch{
        val m=try{withContext(Dispatchers.IO){SeriesSync.library(context).media(film,sources)}}catch(e:CancellationException){throw e}catch(_:Exception){null}
        if(m!=null)openMedia(m) else vm.searchTitle(film.entry.title,film.ref)
    }},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("series-next"),shape=RoundedCornerShape(6.dp),colors=ButtonDefaults.buttonColors(containerColor=Color.White,contentColor=Color.Black)){
                Text((if(started)tr("Volgende: ") else tr("Begin met "))+film.entry.title,maxLines=2,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Bold)
        Spacer(Modifier.width(6.dp));Icon(Icons.Default.ArrowForward,null,Modifier.size(20.dp))
    }
}
/** The same page on top of the details of a film, so back leads to exactly that film. */
@Composable internal fun FilmSeriesDialog(key:String,vm:MainModel,depth:Int,close:()->Unit){
    var opened by remember{mutableStateOf<Media?>(null)}
    val holder=rememberSaveableStateHolder()
    if(vm.titleSearches.size<=LocalSearchLayer.current){
        BackScreenChrome()
        FullScreenDialog(close){
            Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background,contentColor=MaterialTheme.colorScheme.onBackground){
                WithProcessBar(vm,Modifier.safeDrawingPadding()){holder.SaveableStateProvider(key){FilmSeriesPage(key,vm,close,close,covered=opened!=null){opened=it}}}
            }
        }
    }
    opened?.let{MediaDetailsDialog(it,vm,depth=depth+1){opened=null}}
}

// --- all series ------------------------------------------------------------------------------------------------
@Composable internal fun FilmSeriesCard(series:FilmSeries,seen:Set<PhysicalCatalogKey>,modifier:Modifier=Modifier,busy:Boolean=false,open:()->Unit){
    val image=rememberExternalArt(series.cover?.ref,landscape=true)
    val p=remember(series,seen){seriesProgress(series,seen)}
    val glow=stageGlow()
    Surface(onClick=open,modifier=modifier.aspectRatio(16f/9f).testTag("series:"+series.key).semantics(mergeDescendants=true){},shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceContainer){
        Box{
            Crossfade(image,Modifier.fillMaxSize(),tween(260),label="series card"){
                if(it!=null)Image(it,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop) else Box(Modifier.fillMaxSize().drawBehind{drawRect(glow(size))})
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha=.1f),.4f to Color.Black.copy(alpha=.2f),1f to Color.Black.copy(alpha=.88f))))
            if(p.finished)Icon(Icons.Default.CheckCircle,tr("Uitgekeken"),Modifier.align(Alignment.TopEnd).padding(8.dp).size(22.dp),tint=AvailableGreen)
            else series.average?.let{Text("★ "+String.format(AppLanguage.locale,"%.1f",it),Modifier.align(Alignment.TopEnd).padding(8.dp).background(Color.Black.copy(alpha=.6f),MaterialTheme.shapes.small).padding(horizontal=6.dp,vertical=2.dp),color=Color.White,style=MaterialTheme.typography.labelMedium)}
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()){
                Column(Modifier.padding(horizontal=12.dp).padding(bottom=8.dp)){
                    Text(series.title,color=Color.White,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
                    Text(if(busy)tr("Controleren…") else p.label(),color=Color.White.copy(alpha=.82f),style=MaterialTheme.typography.bodySmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
                if(p.seen>0)Box(Modifier.fillMaxWidth().height(4.dp).background(Color.White.copy(alpha=.25f))){Box(Modifier.fillMaxWidth(p.fraction).fillMaxHeight().background(MaterialTheme.colorScheme.primary))}
            }
        }
    }
}
@Composable internal fun FilmSeriesOverview(vm:MainModel,all:List<FilmSeries>?,queue:CollectionQueue,back:()->Unit,close:()->Unit,open:(String)->Unit){
    val seen=seenFilms(vm)
    var query by rememberSaveable{mutableStateOf("")}
    var top by rememberSaveable{mutableIntStateOf(0)}
    SearchBack(query){query="";top++}
    var films by rememberSaveable{mutableIntStateOf(0)}
    var rating by rememberSaveable{mutableFloatStateOf(0f)}
    var popular by rememberSaveable{mutableStateOf(false)}
    var complete by rememberSaveable{mutableStateOf(false)}
    var catalog by rememberSaveable{mutableStateOf(true)}
    var story by rememberSaveable{mutableStateOf(false)}
    var watch by rememberSaveable{mutableStateOf(SeriesWatch.ALL)}
    var genre by rememberSaveable{mutableStateOf("")}
    var sort by rememberSaveable{mutableStateOf(SeriesSort.POPULAR)}
    val filter=SeriesFilter(query,films,rating.toDouble(),popular,complete,catalog,story,watch,genre,sort)
    val shown=remember(all,seen,filter){all?.let{filterSeries(it,seen,filter)}}
    // The place of an earlier visit only exists once the collections are there; until then another list stands in for it.
    val kept=rememberGridFrom(top)
    val left=rememberLeftAt(top){kept.leftAt()}
    var looking by remember(left){mutableStateOf(left!=null)}
    if(looking && shown!=null)SideEffect{
        // The number can have changed while the films were looked up; the collection itself is what the user was looking at.
        val at=shown.indexOfFirst{it.key==left?.key}
        if(looking && at>=0)kept.requestScrollToItem(at+1,left!!.offset)
        looking=false
    }
    val waiting=rememberLazyGridState()
    SideEffect{val keys=shown.orEmpty().map{it.key};if(queue.shown!=keys)queue.shown=keys}
    LaunchedEffect(kept,queue){snapshotFlow{if(kept.isScrollInProgress)null else kept.layoutInfo.visibleItemsInfo.mapNotNull{it.key as? String}}.distinctUntilChanged().collectLatest{keys->
        if(keys!=null){delay(SCREEN_REST);queue.look(keys.filter{it in queue.shown})}
    }}
    DisposableEffect(queue){onDispose{queue.visible=emptySet()}}
    Column(Modifier.widthIn(max=1200.dp).fillMaxSize()){
        SettingsBar(tr("Collecties"),back,close)
        if(all==null)LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyVerticalGrid(GridCells.Adaptive(300.dp),Modifier.weight(1f).testTag("series-overview"),state=if(shown==null)waiting else kept,contentPadding=PaddingValues(start=16.dp,end=16.dp,bottom=28.dp),
            horizontalArrangement=Arrangement.spacedBy(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            item(key="filters",span={GridItemSpan(maxLineSpan)}){
                Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
                    OutlinedTextField(query,{query=it.take(100)},Modifier.fillMaxWidth(),singleLine=true,label={Text(tr("Zoek een reeks of film"))},leadingIcon={Icon(Icons.Default.Search,null)},trailingIcon={SearchClearAction(query,{query=""})})
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically){
                        MenuChip(sort.label,true,SeriesSort.entries,sort,{it.label},Icons.Default.Sort){sort=it}
                        MenuChip(if(films==0)tr("Aantal films") else tr("Minstens {0} films",films),films>0,listOf(0,3,4,5,8,10),films,{if(it==0)tr("Elk aantal") else tr("Minstens {0} films",it)}){films=it}
                        MenuChip(if(rating==0f)tr("Cijfer") else tr("Cijfer boven ")+rating.toString().replace('.',','),rating>0f,listOf(0f,6f,6.5f,7f,7.5f,8f),rating,{if(it==0f)tr("Elk cijfer") else tr("Boven ")+it.toString().replace('.',',')}){rating=it}
                        val genres=remember(all){all.orEmpty().flatMap{it.genres}.distinct().sorted()}
                        if(genres.isNotEmpty())MenuChip(genre.ifBlank{tr("Genre")},genre.isNotBlank(),listOf("")+genres,genre,{it.ifBlank{tr("Elk genre")}}){genre=it}
                        MenuChip(if(watch==SeriesWatch.ALL)tr("Voortgang") else watch.label,watch!=SeriesWatch.ALL,SeriesWatch.entries,watch,{it.label}){watch=it}
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        FilterChip(popular,{popular=!popular},label={Text(tr("Populair"))},modifier=Modifier.testTag("series-popular"))
                        FilterChip(catalog,{catalog=!catalog},label={Text(tr("In mijn catalogus"))})
                        FilterChip(complete,{complete=!complete},label={Text(tr("Reeks compleet"))})
                        FilterChip(story,{story=!story},label={Text(tr("Met tijdlijn"))})
                    }
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Text(shown?.let{if(it.size==1)tr("1 collectie") else tr("{0} collecties",it.size)}.orEmpty(),Modifier.weight(1f).padding(vertical=8.dp),style=MaterialTheme.typography.titleMedium)
                        if(filter.copy(inCatalog=false).active || !catalog)TextButton(onClick={films=0;rating=0f;popular=false;complete=false;catalog=true;story=false;watch=SeriesWatch.ALL;genre=""}){Text(tr("Filters wissen"))}
                    }
                    if(all==null || all.isNotEmpty())QueueLine(queue,all)
                }
            }
            if(shown==null)items(4,key={"waiting:$it"}){Surface(Modifier.fillMaxWidth().aspectRatio(16f/9f),shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceContainer){}}
            if(shown?.isEmpty()==true)item(key="empty",span={GridItemSpan(maxLineSpan)}){
                if(all.orEmpty().isEmpty())Empty(tr("Nog geen collecties"),tr("De Metadata-add-on levert de filmreeksen aan. Koppel hem of werk hem bij via Instellingen › Add-ons › Metadata; daarna vult deze pagina zich vanzelf."))
                else Empty(tr("Geen collecties"),tr("Geen reeks voldoet aan deze keuze. Wis een filter."))
            }
            items(shown.orEmpty(),key={it.key}){s->FilmSeriesCard(s,seen,quietly(Modifier.fillMaxWidth()),busy=queue.current==s.key){open(s.key)}}
        }
    }
}
/** How far the queue is. Always there, so nothing moves when it is done. */
@Composable private fun QueueLine(queue:CollectionQueue,all:List<FilmSeries>?){
    val waiting=remember(queue,all){derivedStateOf{queue.waiting(all.orEmpty())}}.value
    Text(when{
        all==null->tr("Collecties worden geladen…")
        queue.off->tr("Automatische metadata staat uit")
        waiting==0->tr("Alle collecties zijn bijgewerkt")
        queue.limit!=null && all!=null && queue.next(all)==null->if(waiting==1)tr("Nog 1 collectie bij te werken · verder op wifi") else tr("Nog {0} collecties bij te werken · verder op wifi",waiting)
        else->if(waiting==1)tr("Nog 1 collectie bij te werken") else tr("Nog {0} collecties bij te werken",waiting)
    },Modifier.padding(bottom=6.dp).testTag("collection-queue"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
}
@Composable private fun <T> MenuChip(label:String,on:Boolean,values:List<T>,selected:T,name:(T)->String,icon:androidx.compose.ui.graphics.vector.ImageVector?=null,choose:(T)->Unit){
    var menu by remember{mutableStateOf(false)}
    Box{
        FilterChip(on,{menu=true},label={Text(label)},leadingIcon=icon?.let{{Icon(it,null,Modifier.size(18.dp))}},trailingIcon={Icon(Icons.Default.ArrowDropDown,null,Modifier.size(18.dp))})
        DropdownMenu(menu,{menu=false},Modifier.heightIn(max=420.dp)){values.forEach{v->DropdownMenuItem(text={Text(name(v))},onClick={menu=false;choose(v)},trailingIcon={if(v==selected)Icon(Icons.Default.Check,tr("Gekozen"))})}}
    }
}

// --- search for a film that is missing -------------------------------------------------------------------------
/** The regular catalog search, filled in, on top of where the user was. Back returns to exactly that place. */
@Composable internal fun TitleSearchLayer(search:TitleSearch,vm:MainModel,active:Boolean,close:()->Unit){
    var details by rememberSaveable{mutableStateOf(false)}
    var opened by remember{mutableStateOf<Media?>(null)}
    if(search.details && search.ref!=null){
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){}
        ExternalTitleDialog(search.ref,vm,active && opened==null,openMedia={opened=it},close=close)
        opened?.let{MediaDetailsDialog(it,vm){opened=null}}
        return
    }
    Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background,contentColor=MaterialTheme.colorScheme.onBackground){
        WithProcessBar(vm,Modifier.safeDrawingPadding()){Column(Modifier.fillMaxSize().testTag("title-search")){
            SettingsBar(tr("Zoeken"),close,close){if(search.ref!=null)IconButton(onClick={details=true}){Icon(Icons.Default.Info,tr("Details van {0}",search.title))}}
            Box(Modifier.weight(1f)){Catalog(vm,search.kind,active,initialSearch=search.title)}
        }}
    }
    if(details && search.ref!=null)ExternalTitleDialog(search.ref,vm,active,openMedia={details=false;opened=it}){details=false}
    opened?.let{MediaDetailsDialog(it,vm){opened=null}}
}
