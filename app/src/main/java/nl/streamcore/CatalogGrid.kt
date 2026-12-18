package nl.streamcore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import kotlinx.coroutines.flow.collect
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey

@Composable
fun CatalogDisplayControls(choice:BrowseChoice,count:Int,update:(BrowseChoice)->Unit)=CatalogDisplayControls(choice,count,false,null,update=update)

@Composable
fun CatalogDisplayControls(choice:BrowseChoice,count:Int,menuOpen:Boolean,onMenu:(()->Unit)?,countLabel:String?=null,update:(BrowseChoice)->Unit) {
    if(onMenu!=null)Text(countLabel ?: "$count items",style=MaterialTheme.typography.labelMedium)
    Row(if(onMenu!=null)Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
        if(onMenu==null)Text(countLabel ?: "$count items",Modifier.weight(1f),style=MaterialTheme.typography.labelMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
        if(onMenu!=null)FilterChip(selected=menuOpen,onClick=onMenu,label={Text("Menu")})
        FilterChip(selected=choice.layout==CatalogLayout.LIST,onClick={update(choice.copy(layout=CatalogLayout.LIST))},label={Text("Lijst")},leadingIcon={Icon(Icons.Default.ViewList,null,Modifier.size(18.dp))})
        FilterChip(selected=choice.layout==CatalogLayout.GRID,onClick={update(choice.copy(layout=CatalogLayout.GRID))},label={Text("Grid")},leadingIcon={Icon(Icons.Default.GridView,null,Modifier.size(18.dp))})
    }
    if(choice.layout==CatalogLayout.GRID)Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
        CardDensity.entries.forEach{density->
            FilterChip(selected=choice.density==density,onClick={update(choice.copy(density=density))},label={Text(density.label)})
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
        }.collect{(_,visible)->vm.identityRunner.offer(visible)}
    }
    LazyVerticalGrid(state=gridState,columns=if(density==CardDensity.LARGE && mKindSupportsExpanded(scope))GridCells.Fixed(1) else GridCells.Adaptive(density.width.dp),
        horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp),
        contentPadding=PaddingValues(bottom=16.dp)){
        items(projection?.size ?: media.itemCount,key=if(projection==null)media.itemKey{it.catalogKey()} else {i:Int->projection[i].media.catalogKey()}){i->
            presentedItem(media,projection,i)?.let{m->
                MediaGridCard(m,vm.sources.find{it.id==m.source},m.id in vm.favorites,vm.positions[m.id] ?: 0L,
                    play={if(m.kind in setOf(MediaKind.MOVIE,MediaKind.SERIES))vm.playVisible(m){} else vm.play(m)},favorite={vm.favorite(m)},vm=vm,scope=scope,openDetails=openDetails,expanded=density==CardDensity.LARGE && m.kind in setOf(MediaKind.MOVIE,MediaKind.SERIES))
            }
        }
        if(media.loadState.append is LoadState.Loading)item(span={GridItemSpan(maxLineSpan)}){LinearProgressIndicator(Modifier.fillMaxWidth())}
        if(media.loadState.append is LoadState.Error)item(span={GridItemSpan(maxLineSpan)}){TextButton(onClick={media.retry()}){Text("Opnieuw proberen")}}
    }
}

private fun mKindSupportsExpanded(scope:CatalogBrowseScope?)=scope?.kind in setOf(MediaKind.MOVIE,MediaKind.SERIES)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MediaGridCard(m:Media,source:Source?,isFavorite:Boolean,position:Long,play:()->Unit,favorite:()->Unit,vm:MainModel?=null,scope:CatalogBrowseScope?=null,openDetails:((Media,Boolean)->Unit)?=null,expanded:Boolean=false){
    var metadata by remember(m.id,m.source){mutableStateOf(false)}
    var chooserOnly by remember(m.id,m.source){mutableStateOf(false)}
    val visual=rememberMetadataVisual(m)
    val cardText=metadataCardText(m,visual?.record)
    fun details(compact:Boolean){if(openDetails!=null)openDetails(m,compact) else {chooserOnly=compact;metadata=true}}
    val action=if(m.kind==MediaKind.MOVIE || m.kind==MediaKind.SERIES) Modifier.combinedClickable(onClick={if(m.variantCount>1 && vm!=null)details(true)else play()},onLongClick={details(false)},onLongClickLabel="Details") else Modifier.clickable(onClick=play)
    if(metadata){if(vm!=null)MediaDetailsDialog(m,vm,scope,chooserOnly){metadata=false} else MetadataDialog(m){metadata=false}}
    Card(Modifier.fillMaxWidth().then(action)){
        if(expanded)Row(Modifier.fillMaxWidth().padding(8.dp),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.Top){
            MetadataCardArtwork(m,source,visual,Modifier.width(100.dp).aspectRatio(2f/3f))
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Text(cardText.title,style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                MetadataCardDetails(cardText)
                Text(if(m.variantCount>1)"${m.variantCount} versies" else m.group.ifBlank{source?.name.orEmpty()},style=MaterialTheme.typography.labelSmall)
                val overview=visual?.record?.overview?.takeIf{it.isNotBlank()} ?: m.description.takeIf{it.isNotBlank()}
                if(overview!=null)Text(overview,maxLines=4,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall)
                if(position>0L)Text("Verder · ${position/60000} min",style=MaterialTheme.typography.labelSmall)
            }
            IconButton(onClick=favorite){Icon(if(isFavorite)Icons.Default.Star else Icons.Default.StarBorder,if(isFavorite)"Favoriet verwijderen" else "Favoriet toevoegen")}
        }else Column(Modifier.padding(6.dp)){
            Box{
                MetadataCardArtwork(m,source,visual,Modifier.fillMaxWidth().aspectRatio(if(m.kind==MediaKind.TV)16f/9f else 2f/3f))
                IconButton(onClick=favorite,modifier=Modifier.align(Alignment.TopEnd).size(48.dp)){
                    Surface(shape=androidx.compose.foundation.shape.CircleShape,color=MaterialTheme.colorScheme.surface.copy(alpha=0.82f),modifier=Modifier.size(30.dp)){
                        Box(contentAlignment=Alignment.Center){
                            Icon(if(isFavorite)Icons.Default.Star else Icons.Default.StarBorder,
                                if(isFavorite)"Favoriet verwijderen" else "Favoriet toevoegen",
                                Modifier.size(18.dp),tint=if(isFavorite)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
            Text(cardText.title,Modifier.padding(top=6.dp),style=MaterialTheme.typography.labelLarge,maxLines=2,minLines=2,overflow=TextOverflow.Ellipsis)
            MetadataCardDetails(cardText)
            Text(if(m.variantCount>1)"${m.variantCount} versies" else m.group.ifBlank{source?.name.orEmpty()},style=MaterialTheme.typography.labelSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
            if(position>0L)Text("Verder · ${position/60000} min",style=MaterialTheme.typography.labelSmall,maxLines=1)
        }
    }
}
