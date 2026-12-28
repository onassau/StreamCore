package nl.streamcore

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.streamcore.ipc.*

internal fun offlineSize(bytes:Long)=if(bytes<1_000_000_000L)"${bytes/1_000_000L} MB" else String.format(java.util.Locale.forLanguageTag(AppLanguage.code),"%.1f GB",bytes/1e9)
internal fun offlineReason(reason:OfflineReason?)=when(reason){
    OfflineReason.WATCHING->tr("Wacht tot er niemand meer kijkt")
    OfflineReason.NETWORK->tr("Wacht op wifi")
    OfflineReason.CHARGING->tr("Wacht op de lader")
    OfflineReason.SERVER->tr("Server antwoordt niet, probeert opnieuw")
    OfflineReason.LIMIT->tr("Te veel verbindingen, probeert opnieuw")
    OfflineReason.HOST->tr("Wordt zo hervat")
    OfflineReason.SPACE->tr("Te weinig opslagruimte")
    OfflineReason.DENIED->tr("Geweigerd door de provider")
    OfflineReason.GONE->tr("Niet meer bij de provider")
    OfflineReason.UNKNOWN->tr("De bron is weg of staat uit")
    OfflineReason.UNSUPPORTED->tr("Dit soort stream kan niet offline")
    OfflineReason.DAMAGED->tr("Bestand beschadigd, haal het opnieuw op")
    null->tr("Lukte niet")
}
internal fun offlineLabel(item:OfflineItem)=when(item.state){
    OfflineState.READY->tr("Staat offline klaar · {0}",offlineSize(item.total))
    OfflineState.LOADING->if(item.total>0)tr("{0} van {1}",offlineSize(item.have),offlineSize(item.total)) else tr("Wordt klaargezet")
    OfflineState.QUEUED->tr("In de wachtrij")
    OfflineState.PAUSED->tr("Gepauzeerd")
    OfflineState.WAITING,OfflineState.FAILED->offlineReason(item.reason)
}

/** Opens the screen of the add-on that writes ordinary files; the lock of the device comes first there. */
@Composable private fun rememberSaver():(List<OfflineItem>)->Unit{
    val context=LocalContext.current
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){}
    return {items->OfflineSelection(context).read()?.let{addonSetupIntent(context,OfflineWire.SAVE,it.component.packageName)}?.let{intent->
        AddonExtras.put(context,intent);runCatching{launcher.launch(intent.putExtra(OfflineWire.IDS,items.filter{it.ready}.map{it.id}.toTypedArray()))}
    }}
}
/** What can be done with titles that are, or are on their way to, this device. */
@Composable private fun OfflineMenu(items:List<OfflineItem>,vm:MainModel,open:Boolean,close:()->Unit){
    val context=LocalContext.current;val scope=rememberCoroutineScope();val saver=rememberSaver()
    var sure by remember{mutableStateOf(false)}
    val moving=items.filter{it.state in setOf(OfflineState.QUEUED,OfflineState.LOADING,OfflineState.WAITING)}
    val still=items.filter{it.state in setOf(OfflineState.PAUSED,OfflineState.FAILED,OfflineState.WAITING)}
    DropdownMenu(open,close){
        if(OfflinePreferences.save(context) && items.any{it.ready})DropdownMenuItem(text={Text(tr("Lokaal bewaren"))},leadingIcon={Icon(Icons.Default.SaveAlt,null)},onClick={close();saver(items)})
        if(vm.canManageSources){
            if(still.isNotEmpty())DropdownMenuItem(text={Text(if(still.all{it.state==OfflineState.PAUSED})tr("Doorgaan") else tr("Nu proberen"))},leadingIcon={Icon(Icons.Default.PlayArrow,null)},onClick={close();scope.launch{OfflineShelf.resume(context,still)}})
            if(moving.isNotEmpty())DropdownMenuItem(text={Text(tr("Pauzeren"))},leadingIcon={Icon(Icons.Default.Pause,null)},onClick={close();scope.launch{OfflineShelf.pause(context,moving)}})
            DropdownMenuItem(text={Text(tr("Van dit toestel verwijderen"))},leadingIcon={Icon(Icons.Default.Delete,null)},onClick={close();sure=true})
        }
    }
    if(sure)AlertDialog(onDismissRequest={sure=false},title={Text(tr("Van dit toestel verwijderen?"))},text={Text(if(items.size==1)items[0].card.title else tr("{0} afleveringen",items.size))},
        confirmButton={TextButton(onClick={sure=false;vm.removeStored(items)}){Text(tr("Verwijderen"))}},dismissButton={TextButton(onClick={sure=false}){Text(tr("Annuleren"))}})
}

/** One button that tells everything: the size beforehand, how far it is, and that it is ready. */
@Composable internal fun OfflineButton(media:Media,series:Media?,picture:ImageBitmap?,vm:MainModel){
    val view by OfflineShelf.state.collectAsState()
    if(!view.linked || media.kind !in setOf(MediaKind.MOVIE,MediaKind.EPISODE))return
    val item=view.item(media);val source=vm.sources.firstOrNull{it.id==media.source && it.enabled}
    if(item==null && !vm.canManageSources)return
    var menu by remember{mutableStateOf(false)}
    var size by remember(media.source,media.id){mutableStateOf<Long?>(null)};var asked by remember(media.source,media.id){mutableStateOf(false)}
    val possible=!media.hls && source!=null
    LaunchedEffect(media.source,media.id,item==null,vm.playing==null){
        // Somebody who only passes by does not cost the provider a request.
        if(item==null && possible && vm.playing==null && !DemoVideo.missing(source)){delay(700);size=OfflineShelf.size(media,source!!)};asked=true
    }
    val color=if(item?.state==OfflineState.FAILED)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Surface(onClick={if(item==null)vm.makeOffline(listOf(media),series,picture) else menu=true},enabled=item!=null || possible,modifier=Modifier.fillMaxWidth().testTag("offline-button").helpTopic("details.offline"),
        shape=MaterialTheme.shapes.small,color=MaterialTheme.colorScheme.surfaceVariant.copy(alpha=.7f),contentColor=color){
        Column{
            Row(Modifier.fillMaxWidth().heightIn(min=50.dp).padding(horizontal=14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                OfflineIcon(item,24)
                Text(when{item!=null->offlineLabel(item);possible->tr("Offline klaarzetten");else->offlineReason(OfflineReason.UNSUPPORTED)},Modifier.weight(1f),style=MaterialTheme.typography.titleSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                if(item==null && possible)Text(size?.let(::offlineSize) ?: if(asked)tr("grootte volgt") else "…",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                if(item!=null)Box{Icon(Icons.Default.MoreVert,null);OfflineMenu(listOf(item),vm,menu){menu=false}}
            }
            if(item!=null && !item.ready && item.total>0)LinearProgressIndicator(progress={item.fraction},modifier=Modifier.fillMaxWidth().height(3.dp))
        }
    }
}
@Composable private fun OfflineIcon(item:OfflineItem?,size:Int){
    Box(Modifier.size(size.dp),contentAlignment=Alignment.Center){
        when(item?.state){
            null->Icon(Icons.Default.DownloadForOffline,null,Modifier.fillMaxSize())
            OfflineState.READY->Icon(Icons.Default.OfflinePin,null,Modifier.fillMaxSize(),tint=MaterialTheme.colorScheme.primary)
            OfflineState.FAILED->Icon(Icons.Default.ErrorOutline,null,Modifier.fillMaxSize(),tint=MaterialTheme.colorScheme.error)
            OfflineState.PAUSED->Icon(Icons.Default.PauseCircle,null,Modifier.fillMaxSize())
            else->if(item.total>0)CircularProgressIndicator(progress={item.fraction},modifier=Modifier.fillMaxSize(),strokeWidth=2.5.dp) else Icon(Icons.Default.Schedule,null,Modifier.fillMaxSize())
        }
    }
}
/** The same button, small, at every episode. */
@Composable internal fun OfflineEpisodeButton(media:Media,vm:MainModel){
    val view by OfflineShelf.state.collectAsState()
    if(!view.linked || media.hls)return
    val item=view.item(media);if(item==null && !vm.canManageSources)return
    var menu by remember{mutableStateOf(false)}
    val says=episodeCode(media)+" · "+(item?.let(::offlineLabel) ?: tr("Offline klaarzetten"))
    Box{
        IconButton(onClick={if(item==null)vm.makeOffline(listOf(media),vm.selectedSeries,null) else menu=true},modifier=Modifier.semantics{contentDescription=says}.testTag("offline-episode")){OfflineIcon(item,24)}
        if(item!=null)OfflineMenu(listOf(item),vm,menu){menu=false}
    }
}
/** A whole season in one go. The sizes add up while the sheet is open; whoever knows enough does not have to wait. */
@Composable internal fun OfflineSeasonButton(episodes:List<Media>,vm:MainModel){
    val view by OfflineShelf.state.collectAsState()
    if(!view.linked || !vm.canManageSources)return
    val possible=episodes.filter{!it.hls}.distinctBy{episodeNumber(it).episode ?: it.id};if(possible.isEmpty())return
    val here=possible.mapNotNull(view::item);val rest=possible.filter{view.item(it)==null}
    var ask by remember{mutableStateOf(false)};var menu by remember{mutableStateOf(false)}
    Box{
        TextButton(onClick={if(rest.isEmpty())menu=true else ask=true},modifier=Modifier.testTag("offline-season")){
            Icon(if(rest.isEmpty() && here.all{it.ready})Icons.Default.OfflinePin else Icons.Default.DownloadForOffline,null,Modifier.size(18.dp));Spacer(Modifier.width(6.dp))
            Text(when{rest.isEmpty() && here.all{it.ready}->tr("Seizoen staat klaar");here.isNotEmpty()->tr("{0} van {1} offline",here.count{it.ready},possible.size);else->tr("Seizoen offline")},maxLines=1)
        }
        OfflineMenu(here,vm,menu){menu=false}
    }
    if(ask){
        var total by remember{mutableLongStateOf(0L)};var known by remember{mutableIntStateOf(0)};var done by remember{mutableStateOf(false)}
        LaunchedEffect(Unit){
            for(m in rest){val source=vm.sources.firstOrNull{it.id==m.source && it.enabled} ?: break
                if(DemoVideo.missing(source))break
                OfflineShelf.size(m,source)?.let{total+=it;known++}}
            done=true
        }
        AlertDialog(onDismissRequest={ask=false},title={Text(tr("Seizoen offline klaarzetten?"))},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(if(rest.size==1)tr("1 aflevering") else tr("{0} afleveringen",rest.size))
            Text(when{known==rest.size->tr("Samen {0}, vrij {1}",offlineSize(total),offlineSize(view.free));done && known==0->tr("De grootte volgt tijdens het ophalen.");done->tr("Minstens {0}, vrij {1}",offlineSize(total),offlineSize(view.free));else->tr("Grootte optellen… {0}",offlineSize(total))},style=MaterialTheme.typography.bodyMedium)
            if(total>view.free)Text(offlineReason(OfflineReason.SPACE),color=MaterialTheme.colorScheme.error)
        }},confirmButton={TextButton(onClick={ask=false;vm.makeOffline(rest,vm.selectedSeries,null)}){Text(tr("Klaarzetten"))}},dismissButton={TextButton(onClick={ask=false}){Text(tr("Annuleren"))}})
    }
}

/** On films and series without a connection: the way to what does play. */
@Composable internal fun OfflineHint(vm:MainModel,open:()->Unit){
    val view by OfflineShelf.state.collectAsState();val context=LocalContext.current
    if(!view.linked || view.ready.isEmpty())return
    var online by remember{mutableStateOf(true)}
    LaunchedEffect(Unit){while(true){online=hasInternet(context);delay(4_000)}}
    if(online)return
    Surface(onClick=open,modifier=Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=6.dp).testTag("offline-hint"),shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.primaryContainer,contentColor=MaterialTheme.colorScheme.onPrimaryContainer){
        Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Icon(Icons.Default.AirplanemodeActive,null)
            Column(Modifier.weight(1f)){Text(tr("Geen internet"),style=MaterialTheme.typography.titleSmall);Text(readyText(view.ready.size),style=MaterialTheme.typography.bodySmall)}
            Icon(Icons.Default.KeyboardArrowRight,null)
        }
    }
}
private fun readyText(count:Int)=when(count){0->tr("Nog niets klaar");1->tr("1 titel staat klaar");else->tr("{0} titels staan klaar",count)}

/** One poster of the shelf: a film, or all stored episodes of one series. */
internal data class OfflineTile(val key:String,val title:String,val items:List<OfflineItem>){val series get()=items[0].card.series.isNotBlank()}
internal fun offlineTiles(items:List<OfflineItem>)=items.groupBy{i->if(i.card.series.isBlank())i.id else offlineMedia(i)?.let{"series:"+it.source+":"+it.seriesId} ?: ("series:"+i.card.series)}
    .map{(key,list)->OfflineTile(key,list[0].card.series.ifBlank{list[0].card.title},list.sortedWith(compareBy({it.card.season},{it.card.episode})))}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun OfflineScreen(vm:MainModel,page:String,go:(String)->Unit,browse:(MediaKind)->Unit){
    val view by OfflineShelf.state.collectAsState();val travel by OfflineTrips.state.collectAsState()
    val tiles=remember(view.items){offlineTiles(view.items)}
    var open by rememberSaveable{mutableStateOf<String?>(null)}
    var kids by remember{mutableStateOf(false)}
    if(view.answered && travel.loaded)when(page){
        "trip"->{OfflineTripPage(view,travel,vm,{go("");browse(it)}){go("")};return}
        "check"->{OfflineDeparturePage(view,travel,vm){go("")};return}
    }
    if(kids)KidsSetup(view,travel){kids=false}
    LazyVerticalGrid(GridCells.Adaptive(108.dp),Modifier.fillMaxSize().testTag("offline-screen"),contentPadding=PaddingValues(bottom=24.dp),verticalArrangement=Arrangement.spacedBy(12.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){
        item(key="head",span={GridItemSpan(maxLineSpan)}){
            Surface(Modifier.fillMaxWidth(),shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.primaryContainer,contentColor=MaterialTheme.colorScheme.onPrimaryContainer){
                Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
                    TravelPlane()
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        Text(if(view.answered)readyText(view.ready.size) else tr("Laden…"),style=MaterialTheme.typography.titleLarge)
                        LinearProgressIndicator(progress={if(view.used+view.free>0)(view.used.toDouble()/(view.used+view.free)).toFloat() else 0f},modifier=Modifier.fillMaxWidth())
                        Text(tr("{0} in gebruik · {1} vrij",offlineSize(view.used),offlineSize(view.free)),style=MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if(view.answered && travel.loaded && (travel.trip!=null || vm.canManageSources))item(key="trip",span={GridItemSpan(maxLineSpan)}){OfflineTripCard(view,travel,vm,{if(vm.canManageSources)go("trip")},{go("check")}){kids=true}}
        item(key="away",span={GridItemSpan(maxLineSpan)}){OfflineAwayCard()}
        if(view.answered && tiles.isEmpty())item(key="empty",span={GridItemSpan(maxLineSpan)}){Empty(tr("Nog niets klaar"),tr("Open een film of aflevering en tik op Offline klaarzetten. Daarna speelt hij ook zonder internet."))}
        if(!view.answered)items(6,key={"wait$it"}){Box(Modifier.fillMaxWidth().aspectRatio(2f/3f).clip(MaterialTheme.shapes.medium).background(placeholderFill()))}
        items(tiles,key={it.key}){tile->OfflineCardView(tile,vm){open=tile.key}}
    }
    tiles.firstOrNull{it.key==open}?.let{tile->ModalBottomSheet(onDismissRequest={open=null}){OfflineSheet(tile,vm){open=null}}}
    LaunchedEffect(view.answered,tiles){if(view.answered && open!=null && tiles.none{it.key==open})open=null}
}
/** Five quick taps make "Lokaal bewaren" appear, the same as the switch in the settings. The plane takes off for it. */
@Composable private fun TravelPlane(){
    val context=LocalContext.current
    var taps by remember{mutableIntStateOf(0)};var last by remember{mutableLongStateOf(0L)}
    val flight=remember{androidx.compose.animation.core.Animatable(0f)};val scope=rememberCoroutineScope()
    Icon(Icons.Default.AirplanemodeActive,null,Modifier.size(44.dp).offset{androidx.compose.ui.unit.IntOffset((flight.value*36.dp.toPx()).toInt(),(-flight.value*30.dp.toPx()).toInt())}.testTag("offline-plane").clickable(remember{MutableInteractionSource()},null){
        val now=android.os.SystemClock.elapsedRealtime();taps=if(now-last<600)taps+1 else 1;last=now
        if(taps==5){
            taps=0;val on=!OfflinePreferences.save(context);OfflinePreferences.setSave(context,on)
            android.widget.Toast.makeText(context,if(on)tr("Lokaal bewaren staat aan. Je vindt het bij elke titel die klaarstaat.") else tr("Lokaal bewaren staat uit."),android.widget.Toast.LENGTH_LONG).show()
            scope.launch{flight.animateTo(1f,androidx.compose.animation.core.tween(450));flight.animateTo(0f,androidx.compose.animation.core.tween(650))}
        }
    }.clearAndSetSemantics{})
}
@Composable internal fun rememberOfflinePoster(item:OfflineItem):ImageBitmap?{
    val context=LocalContext.current
    var picture by remember(item.id){mutableStateOf<ImageBitmap?>(null)}
    LaunchedEffect(item.id){picture=OfflineShelf.poster(context,item.id)?.let{withContext(Dispatchers.Default){BitmapFactory.decodeByteArray(it,0,it.size)?.asImageBitmap()}}}
    return picture
}
@Composable private fun OfflineCardView(tile:OfflineTile,vm:MainModel,open:()->Unit){
    val poster=rememberOfflinePoster(tile.items[0]);val ready=tile.items.count{it.ready}
    val moving=tile.items.firstOrNull{it.state==OfflineState.LOADING} ?: tile.items.firstOrNull{!it.ready}
    Column(Modifier.clip(MaterialTheme.shapes.medium).clickable(onClick=open).testTag("offline-tile"),verticalArrangement=Arrangement.spacedBy(4.dp)){
        Box(Modifier.fillMaxWidth().aspectRatio(2f/3f).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceVariant)){
            if(poster!=null)Image(poster,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop) else Icon(if(tile.series)Icons.Default.VideoLibrary else Icons.Default.Movie,null,Modifier.align(Alignment.Center).size(36.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(alpha=.8f)))).padding(8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                CompositionLocalProvider(LocalContentColor provides Color.White){
                    OfflineIcon(moving ?: tile.items[0],18)
                    if(tile.series)Text("$ready/${tile.items.size}",style=MaterialTheme.typography.labelMedium)
                }
            }
        }
        Text(tile.title,style=MaterialTheme.typography.labelLarge,maxLines=1,overflow=TextOverflow.Ellipsis)
        val sub=if(moving!=null)offlineLabel(moving) else offlineSize(tile.items.sumOf{it.total})
        Text(sub,style=MaterialTheme.typography.labelSmall,maxLines=1,overflow=TextOverflow.Ellipsis,color=if(moving?.state==OfflineState.FAILED)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        val fraction=if(tile.series)null else tile.items[0].let(::offlineMedia)?.let{vm.storedProgress(it)}?.fraction()
        if(fraction!=null && fraction>0f)LinearProgressIndicator(progress={fraction},modifier=Modifier.fillMaxWidth().height(3.dp))
    }
}
@Composable private fun OfflineSheet(tile:OfflineTile,vm:MainModel,close:()->Unit){
    var menu by remember{mutableStateOf(false)}
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=20.dp).padding(bottom=32.dp).testTag("offline-sheet"),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Row(horizontalArrangement=Arrangement.spacedBy(14.dp)){
            rememberOfflinePoster(tile.items[0])?.let{Image(it,null,Modifier.width(84.dp).aspectRatio(2f/3f).clip(MaterialTheme.shapes.medium),contentScale=ContentScale.Crop)}
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Text(tile.title,style=MaterialTheme.typography.headlineSmall)
                Text(if(tile.series)tr("{0} van {1} offline",tile.items.count{it.ready},tile.items.size)+" · "+offlineSize(tile.items.sumOf{it.have}) else offlineLabel(tile.items[0]),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box{IconButton(onClick={menu=true}){Icon(Icons.Default.MoreVert,tr("Opties"))};OfflineMenu(tile.items,vm,menu){menu=false}}
        }
        val ready=tile.items.filter{it.ready}
        // A series goes on with the first episode that was not seen to the end.
        val next=ready.firstOrNull{i->offlineMedia(i)?.let{vm.storedProgress(it)}?.seen!=true} ?: ready.firstOrNull()
        Button(onClick={next?.let{close();vm.playStored(it)}},enabled=next!=null,modifier=Modifier.fillMaxWidth().heightIn(min=52.dp).testTag("offline-play"),shape=MaterialTheme.shapes.small,colors=ButtonDefaults.buttonColors(containerColor=Color.White,contentColor=Color.Black)){
            Icon(Icons.Default.PlayArrow,null);Spacer(Modifier.width(8.dp))
            val going=next?.let(::offlineMedia)?.let{vm.storedProgress(it)}?.resume()?.let{it>0}==true
            Text((if(going)tr("Verder kijken") else tr("Afspelen"))+(if(tile.series && next!=null)" · "+tr("S{0} A{1}",next.card.season,next.card.episode) else ""),style=MaterialTheme.typography.titleMedium)
        }
        if(tile.series)for(item in tile.items){
            var own by remember(item.id){mutableStateOf(false)}
            Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(enabled=item.ready){close();vm.playStored(item)}.padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                OfflineIcon(item,24)
                Column(Modifier.weight(1f)){
                    Text(tr("S{0} A{1}",item.card.season,item.card.episode)+" · "+item.card.title,style=MaterialTheme.typography.titleSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                    Text(if(item.ready)offlineSize(item.total) else offlineLabel(item),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box{IconButton(onClick={own=true}){Icon(Icons.Default.MoreVert,tr("Opties"))};OfflineMenu(listOf(item),vm,own){own=false}}
            }
        }
    }
}

/** Choose the add-on once; after that only the wishes about when to fetch are left here. */
@Composable internal fun OfflineSettings(){
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    val view by OfflineShelf.state.collectAsState()
    var revision by remember{mutableIntStateOf(0)}
    var found by remember{mutableStateOf<List<OfflineChoice>?>(null)};var chosen by remember{mutableStateOf<OfflineChoice?>(null)}
    var note by remember{mutableStateOf("")};var save by remember{mutableStateOf(OfflinePreferences.save(context))};var away by remember{mutableStateOf(OfflineAway.allowed(context))}
    LifecycleResumeEffect(Unit){revision++;onPauseOrDispose{}}
    LaunchedEffect(revision){found=withContext(Dispatchers.IO){discoverOfflineAddons(context)};chosen=withContext(Dispatchers.IO){OfflineSelection(context).read()};OfflineShelf.refresh(context)}
    var trying by remember{mutableStateOf<OfflineChoice?>(null)}
    val setup=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){r->
        if(r.resultCode!=Activity.RESULT_OK && trying!=chosen)OfflineSelection(context).clear()
        note=if(r.resultCode==Activity.RESULT_OK)tr("Klaar. Bij elke film en aflevering staat nu Offline klaarzetten.") else tr("Toegang is nog niet bevestigd.")
        trying=null;revision++
    }
    fun link(choice:OfflineChoice){
        trying=choice
        val intent=if(OfflineSelection(context).choose(choice))addonSetupIntent(context,OfflineWire.SETUP,choice.component.packageName) else null
        if(intent==null || runCatching{setup.launch(AddonExtras.put(context,intent))}.isFailure){note=tr("Instellen mislukt.");revision++}
    }
    Text(tr("Zet films en afleveringen thuis klaar op dit toestel. Onderweg speelt StreamCore ze af zonder internet."))
    val now=chosen
    when{
        found==null->PlaceholderText(2)
        now==null && found!!.isEmpty()->SettingsNote(tr("Hiervoor is een add-on nodig die nog niet op dit toestel staat. Je vindt hem via Add-ons zoeken op GitHub."))
        now==null->for(choice in found!!){
            Text(choice.label,style=MaterialTheme.typography.titleSmall);Text(choice.component.packageName,style=MaterialTheme.typography.bodySmall)
            Button(onClick={link(choice)}){Text(tr("Vertrouwen en koppelen"))}
        }
        else->{
            FactRow(tr("Add-on"),now.label,false)
            FactRow(tr("Staat klaar"),if(view.answered)readyText(view.ready.size) else null,!view.answered,tr("Add-on antwoordt niet"))
            FactRow(tr("Opslag"),if(view.answered)tr("{0} in gebruik · {1} vrij",offlineSize(view.used),offlineSize(view.free)) else null,!view.answered)
            SettingsToggle(tr("Alleen ophalen via wifi"),view.wifiOnly){on->scope.launch{OfflineShelf.rules(context,on,view.chargingOnly)}}
            SettingsToggle(tr("Alleen ophalen aan de lader"),view.chargingOnly){on->scope.launch{OfflineShelf.rules(context,view.wifiOnly,on)}}
            SettingsNote(tr("Kijkt er iemand, dan wacht het ophalen vanzelf. Titels blijven staan tot je ze verwijdert."))
            SettingsToggle(tr("Mijn andere toestellen mogen hier klaarzetten"),away){away=it;OfflineAway.setAllowed(context,it)}
            SettingsNote(tr("Kies op je telefoon een film of serie voor dit toestel. Dit toestel haalt hem dan zelf op. Koppel je toestellen daarvoor met Synced Devices Mesh."))
            SettingsToggle(tr("Lokaal bewaren"),save){save=it;OfflinePreferences.setSave(context,it)}
            SettingsNote(tr("Toont bij titels die klaarstaan een knop om ze als gewoon bestand op een plek naar keuze te bewaren. Je toestel vraagt eerst om je schermvergrendeling."))
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedButton(onClick={link(now)}){Text(tr("Toegang bevestigen"))}
                TextButton(onClick={OfflineSelection(context).clear();revision++;note=tr("Ontkoppeld. Wat klaarstaat blijft in de add-on.")}){Text(tr("Ontkoppelen"))}
            }
        }
    }
    if(note.isNotEmpty())Text(note,style=MaterialTheme.typography.bodySmall)
}
