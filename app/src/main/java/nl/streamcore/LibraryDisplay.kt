package nl.streamcore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

internal fun libraryGridCells(choice:BrowseChoice):GridCells =
    if(choice.layout==CatalogLayout.LIST)GridCells.Fixed(1)
    else GridCells.Adaptive(if(choice.density==CardDensity.COMPACT)108.dp else 156.dp)

/** Only shown in a secure dialog. Never persisted, copied or transmitted. */
@Composable internal fun PrivateStreamUrl(media:Media){
    var reveal by remember(media.source,media.id,media.url){mutableStateOf(false)}
    val safe=safeStreamOrigin(media.url)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())){
        Text(if(reveal)media.url else safe,softWrap=false,style=MaterialTheme.typography.bodySmall)
    }
    if(safe!="Onbekend"){
        TextButton(onClick={reveal=!reveal}){Text(if(reveal)"Stream-URL verbergen" else "Volledige stream-URL tonen")}
        if(reveal)Text("Bevat mogelijk inloggegevens. Alleen lokaal zichtbaar.",style=MaterialTheme.typography.labelSmall)
    }
}

internal fun episodeMetadata(episodes:List<MetadataEpisode>,media:Media):MetadataEpisode? =
    if(media.kind!=MediaKind.EPISODE || media.season<0 || media.episode<=0)null
    else episodes.singleOrNull{it.season==media.season && it.number==media.episode}

@Composable internal fun EpisodeActions(media:Media,vm:MainModel,details:()->Unit,grid:Boolean=false){
    var open by remember{mutableStateOf(false)}
    // Narrow right-hand action rail; less frequent actions remain available.
    val controls:@Composable ()->Unit={
        IconButton(onClick={vm.play(media)}){Icon(Icons.Default.PlayArrow,"Afspelen")}
        if(!grid)LibraryBookmark(media,vm)
        Box{
            IconButton(onClick={open=true}){Icon(Icons.Default.MoreVert,"Afleveringsopties")}
            DropdownMenu(open,{open=false}){
                DropdownMenuItem(text={Text("Afleveringsdetails")},onClick={open=false;details()})
                if(grid)DropdownMenuItem(text={Text(if(vm.isWatchlisted(media))"Van watchlist verwijderen" else "Op watchlist zetten")},enabled=vm.initialized,onClick={open=false;vm.watchlist(media)})
                DropdownMenuItem(text={Text(if(vm.isFavorite(media))"Verwijder favoriet" else "Favoriet")},onClick={open=false;vm.favorite(media)})
                WatchMenuItems(vm,media){open=false}
            }
        }
    }
    if(grid)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center){controls()}
    else Column(Modifier.width(48.dp),horizontalAlignment=Alignment.CenterHorizontally){controls()}
}

@Composable internal fun EpisodeCard(media:Media,vm:MainModel,choice:BrowseChoice,metadata:MetadataEpisode?,details:()->Unit){
    val large=choice.density==CardDensity.LARGE || (choice.layout==CatalogLayout.GRID && choice.density!=CardDensity.COMPACT)
    Card(Modifier.fillMaxWidth().clickable(onClick=details)){
        if(choice.layout==CatalogLayout.LIST)Row(Modifier.padding(8.dp),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                EpisodeText(media,vm,metadata,large)
            }
            EpisodeActions(media,vm,details)
        }else Column(Modifier.padding(6.dp)){
            EpisodeText(media,vm,metadata,large)
            EpisodeActions(media,vm,details,grid=true)
        }
    }
}

@Composable private fun EpisodeText(media:Media,vm:MainModel,metadata:MetadataEpisode?,large:Boolean){
    Text("S"+media.season+" · A"+media.episode,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
    Text(metadata?.title?.takeIf{it.isNotBlank()} ?: media.displayTitle(),style=MaterialTheme.typography.titleSmall,maxLines=if(large)4 else 3,overflow=TextOverflow.Ellipsis)
    if(large) (metadata?.overview?.takeIf{it.isNotBlank()} ?: media.description.takeIf{it.isNotBlank()})?.let{
        Text(it,maxLines=3,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall)
    }
    if(vm.seen(media))Text("Bekeken",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
    if(vm.isFreshEpisode(media))Text("Nieuw beschikbaar",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
    vm.resumePosition(media).takeIf{it>0}?.let{Text("Verder · "+playbackClock(it),style=MaterialTheme.typography.labelSmall)}
    vm.progressFraction(media)?.let{WatchProgressBar(it)}
}

@Composable internal fun EpisodeDetailDialog(media:Media,parent:Media,vm:MainModel,visible:Boolean,onClose:()->Unit){
    val visual=rememberMetadataVisual(parent)
    val metadata=episodeMetadata(visual?.record?.details?.episodes.orEmpty(),media)
    val scroll=rememberScrollState()
    var edit by rememberSaveable(media.source,media.id){mutableStateOf(false)}
    val inspectionStatus=rememberMkvDetailInspection(listOf(media),vm,visible)
    val context=androidx.compose.ui.platform.LocalContext.current
    val metadataRevision by MetadataPreferences.changes.collectAsState()
    val inspectionEnabled=remember(context,metadataRevision){MetadataPreferences(context).inspection()}
    if(!visible)return
    BackScreenChrome()
    Dialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false)){
        Surface(Modifier.fillMaxSize()){
            Column(Modifier.fillMaxSize().padding(16.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    IconButton(onClick=onClose){Icon(Icons.Default.ArrowBack,"Terug")}
                    Text("Afleveringsdetails",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),verticalArrangement=Arrangement.spacedBy(10.dp)){
                    Text(parent.displayTitle(),style=MaterialTheme.typography.titleMedium)
                    Text("Seizoen "+media.season+" · Aflevering "+media.episode,style=MaterialTheme.typography.labelLarge)
                    Text(metadata?.title?.takeIf{it.isNotBlank()} ?: media.displayTitle(),style=MaterialTheme.typography.headlineSmall)
                    metadata?.runtime?.let{Text("$it min")}
                    PlaybackActionBar(if(vm.resumePosition(media)>0)"Verder kijken" else "Afspelen",play={vm.play(media)}){close->
                        WatchMenuItems(vm,media,close)
                    }
                    val progress=vm.progressEntry(media)
                    val position=progress?.position ?: vm.resumePosition(media)
                    if(position>0L){Text(playbackClock(position)+(progress?.duration?.let{" / "+playbackClock(it)} ?: ""));vm.progressFraction(media)?.let{WatchProgressBar(it)}}
                    Row{
                        LibraryBookmark(media,vm)
                        IconButton(onClick={vm.favorite(media)}){Icon(if(vm.isFavorite(media))Icons.Default.Star else Icons.Default.StarBorder,"Favoriet")}
                    }
                    Text("Samenvatting",style=MaterialTheme.typography.titleMedium)
                    Text(metadata?.overview?.takeIf{it.isNotBlank()} ?: media.description.ifBlank{"Geen samenvatting beschikbaar."})
                    Text(if(metadata!=null)"Afleveringsmetadata uit de opgeslagen serieversie." else "Geen eenduidige afleveringsmetadata beschikbaar.",style=MaterialTheme.typography.bodySmall)
                    TextButton(onClick={edit=true}){Text("Metadata ophalen / wijzigen")}
                    HorizontalDivider()
                    Text("Herkomst",style=MaterialTheme.typography.titleMedium)
                    Text(media.title)
                    if(inspectionEnabled)Text(inspectionStatus,style=MaterialTheme.typography.bodySmall)
                    Text(vm.sources.find{it.id==media.source}?.name.orEmpty()+" · "+media.group)
                }
            }
        }
    }
    if(edit)MetadataDialog(parent){edit=false}
}
