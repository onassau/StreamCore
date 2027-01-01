package nl.streamcore

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** The season to open with: where the user is, otherwise the first regular one. */
internal fun startSeason(sections:List<SeasonSection>,next:Media?):SeasonSection?=
    next?.let{n->sections.firstOrNull{s->s.episodes.any{it.source==n.source && it.id==n.id}}} ?: sections.firstOrNull{(it.number ?: 0)>0} ?: sections.firstOrNull()

/** One page: the series, its seasons as tabs, and the episodes of the chosen season. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SeasonEpisodeList(seriesKey:String,episodes:List<Media>,loading:Boolean,seasonSummary:(List<Media>)->SeriesSummary?={null},
    next:Media?=null,choice:BrowseChoice=BrowseChoice(),controls:@Composable ()->Unit={},list:LazyListState=rememberLazyListState(),onScrolled:(Boolean)->Unit={},header:@Composable ()->Unit={},start:String?=null,seasonAction:@Composable (List<Media>)->Unit={},episodeContent:@Composable (Media)->Unit){
    val sections=remember(episodes){seasonSections(episodes)}
    var chosen by rememberSaveable(seriesKey,start){mutableStateOf(start)}
    val section=sections.firstOrNull{it.key==chosen} ?: startSeason(sections,next)
    val tabs=rememberLazyListState()
    val coroutine=rememberCoroutineScope()
    val stuck by remember{derivedStateOf{list.firstVisibleItemIndex>=1}}
    LaunchedEffect(stuck){onScrolled(stuck)}
    LaunchedEffect(section?.key,sections.size){sections.indexOf(section).takeIf{it>0}?.let{tabs.scrollToItem((it-1).coerceAtLeast(0))}}
    BoxWithConstraints(Modifier.fillMaxSize()){
        val columns=if(choice.layout==CatalogLayout.LIST)1 else ((maxWidth-32.dp)/(if(choice.density==CardDensity.COMPACT)116.dp else 164.dp)).toInt().coerceAtLeast(1)
        val rows=remember(section,columns){section?.episodes.orEmpty().chunked(columns)}
        LazyColumn(state=list,modifier=Modifier.fillMaxSize().testTag("series-page"),contentPadding=PaddingValues(bottom=96.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            item(key="series"){header()}
            if(sections.isNotEmpty())stickyHeader(key="seasons"){
                Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background.copy(alpha=if(stuck)1f else 0f)).padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically){
                    LazyRow(Modifier.weight(1f).testTag("season-tabs"),state=tabs,contentPadding=PaddingValues(horizontal=16.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        items(sections,key={it.key}){s->
                            FilterChip(selected=s.key==section?.key,onClick={
                                chosen=s.key
                                // Another season starts at its first episode; the series itself stays where it is.
                                if(stuck)coroutine.launch{list.scrollToItem(1)}
                            },label={Text(s.label,fontWeight=if(s.key==section?.key)FontWeight.Bold else null)},
                                colors=FilterChipDefaults.filterChipColors(selectedContainerColor=Color.White,selectedLabelColor=Color.Black,containerColor=MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha=.72f)),border=null)
                        }
                    }
                    controls()
                }
            }
            if(section!=null)item(key="season:"+section.key){
                Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    val summary=seasonSummary(section.episodes)?.takeIf{it.seen+it.started+it.fresh>0}
                    if(summary!=null)SeriesProgressLabel(summary)
                    else Text(episodeCount(section.episodes.size),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
                };seasonAction(section.episodes)}
            }
            itemsIndexed(rows,key={_,r->r.first().source+":"+r.first().id}){_,row->
                Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    row.forEach{m->Box(Modifier.weight(1f)){key(m.source,m.id){episodeContent(m)}}}
                    repeat(columns-row.size){Spacer(Modifier.weight(1f))}
                }
            }
            if(sections.isEmpty())item(key="empty"){
                if(loading)LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) else Text(tr("Geen afleveringen beschikbaar"),Modifier.padding(16.dp))
            }
        }
    }
}

/** The series itself: title, facts, what to watch now. The artwork is the stage behind the page. */
@Composable internal fun SeriesHero(series:Media,vm:MainModel,record:MetadataRecord?,next:Media?,details:()->Unit){
    val episodes=vm.episodes
    val text=rememberMetadataCardText(series,record)
    val d=record?.details
    val target=next ?: remember(episodes){firstEpisode(episodes)}
    var full by rememberSaveable(series.source,series.id){mutableStateOf(false)}
    val config=LocalConfiguration.current;val wide=config.screenWidthDp>config.screenHeightDp
    Column(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        // Room for the picture; on a landscape phone the title and the buttons come first.
        Spacer(Modifier.height(if(wide)12.dp else (config.screenHeightDp*.2f).dp))
        Text(text.title,Modifier.semantics{heading()},style=if(text.title.length>22)MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displaySmall,color=Color.White,maxLines=3,overflow=TextOverflow.Ellipsis)
        val seasons=remember(episodes){seasonSections(episodes).count{(it.number ?: 0)>0}}
        val facts=listOfNotNull(if(record?.scorePending==true)"★ …" else record?.rating?.takeIf{it>0}?.let{"★ %.1f".format(it)},(record?.year ?: series.identity().year)?.toString(),
            seasons.takeIf{it>0}?.let(::seasonCount),d?.certification,d?.genres?.take(3)?.joinToString(", ")?.takeIf{it.isNotBlank()})
        if(facts.isNotEmpty())Text(facts.joinToString("  ·  "),style=MaterialTheme.typography.labelLarge,color=Color.White.copy(alpha=.86f))
        val button=Modifier.height(48.dp)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
            Button(onClick={target?.let(vm::play)},enabled=target!=null,modifier=button.weight(1.3f).testTag("series-play"),shape=RoundedCornerShape(6.dp),contentPadding=PaddingValues(horizontal=8.dp),
                colors=ButtonDefaults.buttonColors(containerColor=Color.White,contentColor=Color.Black)){
                Icon(Icons.Default.PlayArrow,null);Spacer(Modifier.width(6.dp))
                Text((if(target!=null && vm.resumePosition(target)>0)tr("Verder") else tr("Afspelen"))+(target?.let{" · "+episodeCode(it)} ?: ""),maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Bold)
            }
            Button(onClick=details,modifier=button.weight(1f),shape=RoundedCornerShape(6.dp),contentPadding=PaddingValues(horizontal=8.dp),
                colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF6B6B76).copy(alpha=.55f),contentColor=Color.White)){
                Icon(Icons.Default.Info,null);Spacer(Modifier.width(6.dp));Text(tr("Meer info"),maxLines=1,fontWeight=FontWeight.Bold)
            }
        }
        record?.overview?.takeIf{it.isNotBlank()}?.let{
            Text(it,Modifier.clickable(onClickLabel=if(full)tr("Minder tonen") else tr("Meer tonen")){full=!full},style=MaterialTheme.typography.bodyMedium,color=Color.White.copy(alpha=.8f),maxLines=if(full)Int.MAX_VALUE else 3,overflow=TextOverflow.Ellipsis)
        }
        vm.liveSeriesSummary(episodes)?.takeIf{seasons>1 && it.seen+it.started+it.fresh>0}?.let{SeriesProgressLabel(it)}
        SeriesCompleteness(series,vm,record?.externalId)
    }
}
/** Where somebody starts who has seen nothing: the first regular season. */
internal fun firstEpisode(episodes:List<Media>):Media?=orderedEpisodes(episodes).let{l->l.firstOrNull{(episodeNumber(it).season ?: 0)>0} ?: l.firstOrNull()}
internal fun episodeCode(m:Media)=episodeNumber(m).let{n->if(n.season!=null && n.episode!=null)tr("S{0} A{1}",n.season,n.episode) else m.displayTitle()}

/** How the episodes are shown is a side matter: one small button beside the seasons. */
@Composable internal fun EpisodeDisplayMenu(choice:BrowseChoice,fresh:Boolean,acknowledge:()->Unit,update:(BrowseChoice)->Unit){
    var open by remember{mutableStateOf(false)}
    IconButton(onClick={open=true}){Icon(Icons.Default.Tune,tr("Weergave van afleveringen"))}
    if(open)AlertDialog(onDismissRequest={open=false},title={Text(tr("Afleveringen"))},text={
        Column{
            CatalogDisplayControls(choice,0,false,null,countLabel=tr("Weergave"),update=update)
            if(fresh)TextButton(onClick={acknowledge();open=false}){Text(tr("Nieuw-markeringen wissen"))}
        }
    },confirmButton={TextButton(onClick={open=false}){Text(tr("Gereed"))}})
}

@Composable internal fun SeriesProgressLabel(summary:SeriesSummary,lastObserved:Boolean=false){
    if(summary.total==0)return
    Text(buildString{
        append(tr("{0}/{1} bekeken",summary.seen,summary.total))
        if(summary.started>0)append(tr(" · {0} bezig",summary.started))
        if(summary.fresh>0)append(tr(" · {0} nieuw",summary.fresh))
        if(lastObserved)append(tr(" · laatst gecontroleerd"))
    },style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
    WatchProgressBar(summary.fraction)
}
