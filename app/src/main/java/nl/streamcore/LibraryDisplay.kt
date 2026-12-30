package nl.streamcore

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal fun libraryGridCells(choice:BrowseChoice):GridCells =
    if(choice.layout==CatalogLayout.LIST)GridCells.Fixed(1)
    else GridCells.Adaptive(if(choice.density==CardDensity.COMPACT)108.dp else 156.dp)

/** Only shown in a secure dialog. Never persisted, copied or transmitted. */
@Composable internal fun PrivateStreamUrl(media:Media){
    var reveal by remember(media.source,media.id,media.url){mutableStateOf(false)}
    val safe=safeStreamOrigin(media.url)
    val masked=remember(media.url){maskedStreamUrl(media.url)}
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())){
        Text(if(reveal)masked ?: media.url else safe,softWrap=false,style=MaterialTheme.typography.bodySmall)
    }
    if(safe!=tr("Onbekend")){
        TextButton(onClick={reveal=!reveal}){Text(if(reveal)tr("Stream-URL verbergen") else tr("Volledige stream-URL tonen"))}
        if(reveal)Text(if(masked!=null)tr("*U* en *P* staan op de plek van je gebruikersnaam en wachtwoord.") else tr("Bevat mogelijk inloggegevens. Alleen lokaal zichtbaar."),style=MaterialTheme.typography.labelSmall)
    }
}

internal fun episodeMetadata(episodes:List<MetadataEpisode>,media:Media):MetadataEpisode? =
    if(media.kind!=MediaKind.EPISODE || media.season<0 || media.episode<=0)null
    else episodes.singleOrNull{it.season==media.season && it.number==media.episode}

@Composable internal fun EpisodeActions(media:Media,vm:MainModel,details:()->Unit){
    var open by remember{mutableStateOf(false)}
    Box{
        IconButton(onClick={open=true}){Icon(Icons.Default.MoreVert,tr("Afleveringsopties"),tint=MaterialTheme.colorScheme.onSurfaceVariant)}
        DropdownMenu(open,{open=false}){
            DropdownMenuItem(text={Text(tr("Afleveringsdetails"))},onClick={open=false;details()})
            DropdownMenuItem(text={Text(if(vm.isWatchlisted(media))tr("Van watchlist verwijderen") else tr("Op watchlist zetten"))},enabled=vm.initialized,onClick={open=false;vm.watchlist(media)})
            DropdownMenuItem(text={Text(if(vm.isFavorite(media))tr("Verwijder favoriet") else tr("Favoriet"))},onClick={open=false;vm.favorite(media)})
            WatchMenuItems(vm,media){open=false}
        }
    }
}

/** [current]: the episode the series continues with. The play button carries the progress of the episode. */
@Composable internal fun EpisodeCard(media:Media,vm:MainModel,choice:BrowseChoice,metadata:MetadataEpisode?,current:Boolean=false,details:()->Unit){
    val grid=choice.layout!=CatalogLayout.LIST
    val container=if(current)MaterialTheme.colorScheme.primaryContainer.copy(alpha=.82f) else MaterialTheme.colorScheme.surfaceContainer.copy(alpha=.82f)
    Surface(onClick=details,modifier=Modifier.fillMaxWidth().testTag("episode"),shape=MaterialTheme.shapes.large,color=container,contentColor=MaterialTheme.colorScheme.onSurface){
        if(!grid)Row(Modifier.padding(start=12.dp,top=12.dp,bottom=12.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)){
            EpisodePlay(media,vm)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){EpisodeText(media,vm,metadata,choice.density,current)}
            OfflineEpisodeButton(media,vm)
            EpisodeActions(media,vm,details)
        }else Column(Modifier.padding(10.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){EpisodePlay(media,vm);Spacer(Modifier.weight(1f));OfflineEpisodeButton(media,vm);EpisodeActions(media,vm,details)}
            EpisodeText(media,vm,metadata,if(choice.density==CardDensity.LARGE)CardDensity.LARGE else CardDensity.COMPACT,current)
        }
    }
}
@Composable private fun EpisodePlay(media:Media,vm:MainModel){
    val seen=vm.seen(media)
    Box(Modifier.size(48.dp),contentAlignment=Alignment.Center){
        FilledIconButton(onClick={vm.play(media)},modifier=Modifier.size(44.dp),colors=IconButtonDefaults.filledIconButtonColors(containerColor=Color.White.copy(alpha=if(seen).16f else .94f),contentColor=if(seen)Color.White else Color.Black)){
            Icon(Icons.Default.PlayArrow,episodeCode(media)+tr(" afspelen"))
        }
        if(!seen)vm.progressFraction(media)?.takeIf{it>0f}?.let{CircularProgressIndicator(progress={it},modifier=Modifier.size(48.dp),strokeWidth=3.dp,trackColor=Color.Transparent)}
    }
}
@Composable private fun EpisodeText(media:Media,vm:MainModel,metadata:MetadataEpisode?,density:CardDensity,current:Boolean){
    val number=episodeNumber(media).episode ?: media.episode.takeIf{it>0}
    Text((number?.let{"$it. "} ?: "")+(metadata?.title?.takeIf{it.isNotBlank()} ?: media.displayTitle()),style=MaterialTheme.typography.titleMedium,maxLines=if(density==CardDensity.COMPACT)3 else 2,overflow=TextOverflow.Ellipsis)
    val resume=vm.resumePosition(media)
    val facts=listOfNotNull(metadata?.runtime?.let{"$it min"},if(resume>0)tr("Verder op ")+playbackClock(resume) else if(vm.seen(media))tr("Bekeken") else if(current)tr("Volgende") else null,tr("Nieuw").takeIf{vm.isFreshEpisode(media)})
    if(facts.isNotEmpty())Text(facts.joinToString(" · "),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
    if(density!=CardDensity.COMPACT)(metadata?.overview?.takeIf{it.isNotBlank()} ?: media.description.takeIf{it.isNotBlank()})?.let{
        Text(it,maxLines=if(density==CardDensity.LARGE)5 else 2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The same picture as the series, with what belongs to this one episode in front of it. */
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
    FullScreenDialog(onClose){
        Surface(Modifier.fillMaxSize()){WithProcessBar(vm,Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))){
            val picture=rememberBackdrop(visual?.record?.details?.backdropBase64) ?: visual?.poster
            val surface=MaterialTheme.colorScheme.surface
            val height=LocalConfiguration.current.let{if(it.screenWidthDp>it.screenHeightDp)it.screenHeightDp*.6f else it.screenHeightDp*.42f}.dp
            if(picture!=null)Box(Modifier.fillMaxWidth().height(height).graphicsLayer{translationY=-scroll.value*.4f;alpha=(1f-scroll.value/size.height).coerceIn(0f,1f)}){
                Image(picture,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to surface.copy(alpha=.55f),.3f to Color.Transparent,.7f to surface.copy(alpha=.72f),1f to surface)))
            }
            Column(Modifier.fillMaxSize().verticalScroll(scroll).safeDrawingPadding().padding(horizontal=16.dp).padding(bottom=24.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                Spacer(Modifier.height(if(picture!=null)height*.52f else 56.dp))
                Text(parent.displayTitle(),style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.primary)
                Text(metadata?.title?.takeIf{it.isNotBlank()} ?: media.displayTitle(),Modifier.semantics{heading()},style=MaterialTheme.typography.headlineMedium)
                val progress=vm.progressEntry(media)
                val position=progress?.position ?: vm.resumePosition(media)
                Text(listOfNotNull(tr("Seizoen ")+media.season,tr("Aflevering ")+media.episode,metadata?.runtime?.let{"$it min"},tr("Bekeken").takeIf{vm.seen(media)}).joinToString("  ·  "),style=MaterialTheme.typography.labelLarge)
                PlaybackActionBar(if(vm.resumePosition(media)>0)tr("Verder kijken") else tr("Afspelen"),play={vm.play(media)}){close->
                    WatchMenuItems(vm,media,close=close)
                }
                OfflineStatus(media,vm)
                if(position>0L){Text(playbackClock(position)+(progress?.duration?.let{" / "+playbackClock(it)} ?: ""),style=MaterialTheme.typography.labelMedium);vm.progressFraction(media)?.let{WatchProgressBar(it)}}
                Text(metadata?.overview?.takeIf{it.isNotBlank()} ?: media.description.ifBlank{tr("Geen samenvatting beschikbaar.")},style=MaterialTheme.typography.bodyLarge)
                Row{
                    LibraryBookmark(media,vm)
                    IconButton(onClick={vm.favorite(media)}){Icon(if(vm.isFavorite(media))Icons.Default.Star else Icons.Default.StarBorder,tr("Favoriet"))}
                }
                DetailSection(tr("Herkomst en metadata")){
                    Text(media.title)
                    Text(vm.sources.find{it.id==media.source}?.name.orEmpty()+" · "+media.group)
                    if(inspectionEnabled)Text(inspectionStatus,style=MaterialTheme.typography.bodySmall)
                    Text(if(metadata!=null)tr("Afleveringsmetadata uit de opgeslagen serieversie.") else tr("Geen eenduidige afleveringsmetadata beschikbaar."),style=MaterialTheme.typography.bodySmall)
                    TextButton(onClick={edit=true}){Text(tr("Metadata ophalen / wijzigen"))}
                }
            }
            IconButton(onClick=onClose,modifier=Modifier.safeDrawingPadding().padding(4.dp),colors=IconButtonDefaults.iconButtonColors(containerColor=surface.copy(alpha=.6f))){Icon(Icons.Default.ArrowBack,tr("Terug"))}
        }}
    }
    if(edit)MetadataDialog(parent){edit=false}
}
