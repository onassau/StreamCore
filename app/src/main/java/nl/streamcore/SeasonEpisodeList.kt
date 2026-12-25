package nl.streamcore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun SeasonEpisodeList(seriesKey:String,episodes:List<Media>,loading:Boolean,summary:SeriesSummary?=null,seasonSummary:(List<Media>)->SeriesSummary?={null},
    next:Media?=null,onNext:(Media)->Unit={},onAcknowledge:()->Unit={},choice:BrowseChoice=BrowseChoice(),onDisplay:(BrowseChoice)->Unit={},extra:@Composable ()->Unit={},episodeContent:@Composable (Media)->Unit){
    val sections=remember(episodes){seasonSections(episodes)}
    var expanded by rememberSaveable(seriesKey){mutableStateOf(arrayListOf<String>())}
    var initialized by rememberSaveable(seriesKey){mutableStateOf(false)}
    var contents by rememberSaveable(seriesKey){mutableStateOf(false)}
    var jump by remember(seriesKey){mutableStateOf<String?>(null)}
    val listState=rememberLazyGridState()
    LaunchedEffect(sections){
        if(!initialized && sections.isNotEmpty()){
            expanded=arrayListOf((sections.firstOrNull{(it.number ?: 0)>0} ?: sections.first()).key);initialized=true
        }
    }
    LaunchedEffect(jump,sections,expanded){
        val target=jump ?: return@LaunchedEffect
        val index=sections.indexOfFirst{it.key==target}
        if(index>=0){
            val offset=sections.take(index).sumOf{1+if(it.key in expanded)it.episodes.size else 0}
            listState.scrollToItem(offset)
        }
        jump=null
    }
    Column(Modifier.fillMaxSize().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Text("${sections.size} seizoenen / secties · ${episodes.size} afleveringen",Modifier.weight(1f),style=MaterialTheme.typography.labelMedium)
            FilledTonalIconButton(onClick={contents=true},enabled=sections.isNotEmpty()){
                Icon(Icons.Default.List,"Seizoenen kiezen")
            }
        }
        CatalogDisplayControls(choice,episodes.size,false,null,countLabel="Weergave",update=onDisplay)
        if(summary!=null && summary.total>0){
            SeriesProgressLabel(summary)
            if(summary.fresh>0)TextButton(onClick=onAcknowledge,enabled=!loading){Text("Nieuw-markeringen wissen")}
        }
        if(next!=null)Button(onClick={onNext(next)},enabled=!loading,modifier=Modifier.fillMaxWidth().heightIn(min=50.dp),shape=MaterialTheme.shapes.small,
            colors=ButtonDefaults.buttonColors(containerColor=androidx.compose.ui.graphics.Color.White,contentColor=androidx.compose.ui.graphics.Color.Black)){
            Icon(Icons.Default.PlayArrow,null);Spacer(Modifier.width(6.dp))
            Text("Volgende onbekeken · "+next.displayTitle(),maxLines=2)
        }
        extra()
        if(sections.isEmpty()&&!loading)Text("Geen afleveringen beschikbaar")
        LazyVerticalGrid(columns=libraryGridCells(choice),modifier=Modifier.weight(1f),state=listState,contentPadding=PaddingValues(bottom=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            sections.forEach{section->
                val open=section.key in expanded
                item(key="season:"+section.key,span={GridItemSpan(maxLineSpan)}){
                    Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceVariant,modifier=Modifier.fillMaxWidth().clickable{
                        expanded=ArrayList(if(open)expanded-section.key else expanded+section.key)
                    }){
                        Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically){
                            Icon(if(open)Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowRight,null)
                            Column(Modifier.weight(1f)){
                                Text(section.label,style=MaterialTheme.typography.titleMedium)
                                Text("${section.episodes.size} afleveringen",style=MaterialTheme.typography.labelSmall)
                                seasonSummary(section.episodes)?.let{SeriesProgressLabel(it)}
                            }
                        }
                    }
                }
                if(open)items(section.episodes,key={it.source+":"+it.id}){episodeContent(it)}
            }
        }
    }
    if(contents)AlertDialog(onDismissRequest={contents=false},title={Text("Seizoenen kiezen")},text={
        LazyColumn(Modifier.heightIn(max=360.dp)){
            items(sections,key={it.key}){section->
                TextButton(onClick={
                    expanded=ArrayList((expanded+section.key).distinct())
                    contents=false;jump=section.key
                },modifier=Modifier.fillMaxWidth()){
                    Text(section.label+" · "+section.episodes.size)
                }
            }
        }
    },confirmButton={TextButton(onClick={contents=false}){Text("Sluiten")}})
}

@Composable internal fun SeriesProgressLabel(summary:SeriesSummary,lastObserved:Boolean=false){
    if(summary.total==0)return
    Text(buildString{
        append("${summary.seen}/${summary.total} bekeken")
        if(summary.started>0)append(" · ${summary.started} bezig")
        if(summary.fresh>0)append(" · ${summary.fresh} nieuw")
        if(lastObserved)append(" · laatst gecontroleerd")
    },style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
    WatchProgressBar(summary.fraction)
}
