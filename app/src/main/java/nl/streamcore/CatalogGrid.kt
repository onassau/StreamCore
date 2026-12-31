package nl.streamcore

import androidx.compose.animation.core.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey

@Composable
fun CatalogDisplayControls(choice:BrowseChoice,count:Int,update:(BrowseChoice)->Unit)=CatalogDisplayControls(choice,count,false,null,update=update)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogDisplayControls(choice:BrowseChoice,count:Int,menuOpen:Boolean,onMenu:(()->Unit)?,countLabel:String?=null,update:(BrowseChoice)->Unit) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
        Text(countLabel ?: "$count items",Modifier.weight(1f),style=MaterialTheme.typography.labelMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
        if(onMenu!=null) FilterChip(selected=menuOpen,onClick=onMenu,label={Text(tr("Menu"))})
        val modes=listOf(
            Triple(CatalogLayout.LIST,CardDensity.LARGE,tr("Grote lijst")),
            Triple(CatalogLayout.LIST,CardDensity.NORMAL,tr("Kleine lijst")),
            Triple(CatalogLayout.GRID,CardDensity.NORMAL,tr("Groot grid")),
            Triple(CatalogLayout.GRID,CardDensity.COMPACT,tr("Klein grid")))
        val shape=RoundedCornerShape(12.dp)
        Row(Modifier.helpTopic("catalog.layout").clip(shape).border(1.dp,MaterialTheme.colorScheme.outline,shape),verticalAlignment=Alignment.CenterVertically){
            modes.forEachIndexed{index,(layout,density,label)->
                val selected=choice.layout==layout && when(layout){
                    CatalogLayout.LIST->(choice.density==CardDensity.LARGE)==(density==CardDensity.LARGE)
                    CatalogLayout.GRID->(choice.density==CardDensity.COMPACT)==(density==CardDensity.COMPACT)
                }
                if(index>0)Box(Modifier.width(1.dp).height(44.dp).background(MaterialTheme.colorScheme.outline))
                Box(Modifier.size(44.dp).background(if(selected)MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface)
                    .selectable(selected=selected,role=Role.RadioButton,onClick={update(choice.copy(layout=layout,density=density))})
                    .semantics{contentDescription=label},contentAlignment=Alignment.Center){
                    CompositionLocalProvider(LocalContentColor provides if(selected)MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.primary){
                        DisplayModeIcon(layout,density)
                    }
                }
            }
        }
    }
}

@Composable private fun DisplayModeIcon(layout:CatalogLayout,density:CardDensity){
    val ink=LocalContentColor.current
    Canvas(Modifier.size(22.dp)){
        if(layout==CatalogLayout.LIST){
            val n=if(density==CardDensity.LARGE)2 else 4
            val h=size.height/(n*1.5f)
            repeat(n){i->
                val y=(i+.25f)*size.height/n
                drawRect(ink,Offset(0f,y),Size(size.width*.23f,h))
                drawRect(ink,Offset(size.width*.3f,y),Size(size.width*.7f,h))
            }
        }else{
            val n=if(density==CardDensity.COMPACT)3 else 2
            val step=size.width/n
            val gap=step*.22f
            repeat(n){y->repeat(n){x->
                drawRect(ink,Offset(x*step+gap/2,y*step+gap/2),Size(step-gap,step-gap),style=Stroke(1.6.dp.toPx()))
            }}
        }
    }
}

@Composable
internal fun CatalogGrid(media:LazyPagingItems<Media>,density:CardDensity,vm:MainModel,scope:CatalogBrowseScope?=null,openDetails:((Media,Boolean)->Unit)?=null,gridState:LazyGridState=rememberLazyGridState(),projection:List<PresentedCard>?=null) {
    LaunchedEffect(media,gridState,vm.identityEnabled,projection){
        if(vm.identityEnabled)snapshotFlow{
            vm.identityEpoch to gridState.layoutInfo.visibleItemsInfo.mapNotNull{i->
                peekPresented(media,projection,i.index)
            }
        }.collectLatest{(_,visible)->delay(SCREEN_REST);vm.identityRunner.show(gridState,visible)}
    }
    DisposableEffect(gridState){onDispose{vm.identityRunner.hide(gridState)}}
    LazyVerticalGrid(state=gridState,columns=if(density==CardDensity.LARGE && mKindSupportsExpanded(scope))GridCells.Fixed(1) else GridCells.Adaptive(density.width.dp),
        horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp),
        contentPadding=PaddingValues(bottom=16.dp)){
        items(projection?.size ?: media.itemCount,key=if(projection==null)media.itemKey{it.catalogKey()} else {i:Int->projection[i].media.catalogKey()}){i->
            presentedItem(media,projection,i)?.let{m->
                Column((if(projection==null)Modifier else quietly()).joined(m.catalogKey(),m.variantCount)){
                MediaGridCard(m,vm.sources.find{it.id==m.source},vm.isFavorite(m),vm.resumePosition(m),
                    play={vm.play(m)},favorite={vm.favorite(m)},vm=vm,scope=scope,openDetails=openDetails,expanded=density==CardDensity.LARGE && m.kind in setOf(MediaKind.MOVIE,MediaKind.SERIES))
                projection?.getOrNull(i)?.suggestions?.let{AttachedMatchSuggestions(it,vm){openDetails?.invoke(m,false)}}
                }
            }
        }
        if(media.loadState.append is LoadState.Loading)item(span={GridItemSpan(maxLineSpan)}){LinearProgressIndicator(Modifier.fillMaxWidth())}
        if(media.loadState.append is LoadState.Error)item(span={GridItemSpan(maxLineSpan)}){TextButton(onClick={media.retry()}){Text(tr("Opnieuw proberen"))}}
    }
}

private fun mKindSupportsExpanded(scope:CatalogBrowseScope?)=scope?.kind in setOf(MediaKind.MOVIE,MediaKind.SERIES)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MediaGridCard(m:Media,source:Source?,isFavorite:Boolean,position:Long,play:()->Unit,favorite:()->Unit,vm:MainModel?=null,scope:CatalogBrowseScope?=null,openDetails:((Media,Boolean)->Unit)?=null,expanded:Boolean=false,poster:Boolean=false,badge:@Composable (Modifier)->Unit={}){
    var metadata by remember(m.id,m.source){mutableStateOf(false)}
    var chooserOnly by remember(m.id,m.source){mutableStateOf(false)}
    val visual=rememberMetadataVisual(m)
    val cardText=rememberMetadataCardText(m,visual?.record)
    fun details(compact:Boolean){vm?.entryActions?.cancel();if(openDetails!=null)openDetails(m,compact) else {chooserOnly=compact;metadata=true}}
    val interaction=remember{MutableInteractionSource()}
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if(pressed).95f else 1f,spring(dampingRatio=.7f,stiffness=Spring.StiffnessMediumLow),label="press")
    val action=Modifier.catalogEntryAction(m,vm,scope,{details(false)},play,interaction=interaction)
    if(metadata){if(vm!=null)MediaDetailsDialog(m,vm,scope,chooserOnly){metadata=false} else MetadataDialog(m){metadata=false}}
    // Posters stand on their own; only the wide row keeps a card surface.
    Card(Modifier.helpTopic(if(m.kind==MediaKind.TV)"card.channel" else "card").fillMaxWidth().graphicsLayer{scaleX=press;scaleY=press},
        colors=if(expanded)CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer.copy(alpha=.82f)) else CardDefaults.cardColors(containerColor=Color.Transparent)){
        if(expanded)Row(Modifier.fillMaxWidth().padding(8.dp),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.Top){
            Row(Modifier.weight(1f).then(action),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            PosterWithProgress(Modifier.width(100.dp).aspectRatio(2f/3f),vm?.progressFraction(m)){MetadataCardArtwork(m,source,visual,it,ContentScale.Crop)}
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Text(cardText.title,style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                MetadataCardDetails(cardText)
                badge(Modifier)
                if(m.variantCount>1)Text(variantSummary(m,true),style=MaterialTheme.typography.labelSmall)
                val overview=visual?.record?.overview?.takeIf{it.isNotBlank()} ?: m.description.takeIf{it.isNotBlank()}
                if(overview!=null)Text(overview,maxLines=4,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall)
                if(vm?.seen(m)==true)Text(tr("Bekeken"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                vm?.seriesSummary(m)?.let{SeriesProgressLabel(it,lastObserved=true)}
            }
            }
            Column{
                if(vm!=null)LibraryBookmark(m,vm)
                IconButton(onClick=favorite){Icon(if(isFavorite)Icons.Default.Star else Icons.Default.StarBorder,if(isFavorite)tr("Favoriet verwijderen") else tr("Favoriet toevoegen"))}
                if(m.hasDetails())DetailsButton{details(false)}
            }
        }else Column{
            Box{
                PosterWithProgress(Modifier.fillMaxWidth().aspectRatio(if(m.kind==MediaKind.TV)16f/9f else 2f/3f).then(action),vm?.progressFraction(m)){MetadataCardArtwork(m,source,visual,it,if(m.kind==MediaKind.TV)ContentScale.Fit else ContentScale.Crop)}
                badge(Modifier.align(Alignment.TopStart).fillMaxWidth(.56f).padding(3.dp))
                if(vm!=null)MediaOverflow(m,vm,Modifier.align(Alignment.TopEnd).helpTopic("card.menu"),play,{details(false)})
                else{
                    if(m.hasDetails())DetailsButton(Modifier.align(Alignment.BottomStart)){details(false)}
                    IconButton(onClick=favorite,modifier=Modifier.align(Alignment.TopEnd)){Icon(if(isFavorite)Icons.Default.Star else Icons.Default.StarBorder,if(isFavorite)tr("Favoriet verwijderen") else tr("Favoriet toevoegen"))}
                }
            }
            Text(cardText.title,Modifier.fillMaxWidth().then(action).padding(top=6.dp),style=MaterialTheme.typography.labelLarge,maxLines=if(poster)1 else 2,overflow=TextOverflow.Ellipsis)
            MetadataCardDetails(cardText,keepLine=poster)
            if(m.variantCount>1)Text(tr("{0} versies",m.variantCount),Modifier.helpTopic("card.versions"),style=MaterialTheme.typography.labelSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
            if(vm?.seen(m)==true)Text(tr("Bekeken"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
            vm?.seriesSummary(m)?.let{SeriesProgressLabel(it,lastObserved=true)}
        }
    }
}


@Composable internal fun AttachedMatchSuggestions(suggestions:List<Media>,vm:MainModel,open:()->Unit){
    suggestions.forEach{item->
        MatchSuggestionCard(recommended=false,onClick=open){
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                ProviderArtwork(item,vm.sources.find{it.id==item.source},Modifier.width(36.dp).aspectRatio(2f/3f))
                Column(Modifier.weight(1f)){
                    Text(item.group.ifBlank{item.title},style=MaterialTheme.typography.labelSmall,maxLines=2,overflow=TextOverflow.Ellipsis)
                    Text(tr("Match beoordelen"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
