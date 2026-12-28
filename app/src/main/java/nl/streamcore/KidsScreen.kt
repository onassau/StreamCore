package nl.streamcore

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import nl.streamcore.ipc.OfflineItem

/** The simple screen: only what an adult chose and what really plays. It stays after a restart of the app. */
internal object KidsMode{
    private var loaded=false
    var on by mutableStateOf(false);private set
    var tiles by mutableStateOf(emptySet<String>());private set
    private fun prefs(context:Context)=context.applicationContext.getSharedPreferences("offline",Context.MODE_PRIVATE)
    fun load(context:Context){if(!loaded){loaded=true;on=prefs(context).getBoolean("kids",false);tiles=prefs(context).getStringSet("kidsTiles",null).orEmpty().toSet()}}
    fun start(context:Context,chosen:Set<String>){tiles=chosen;on=true;prefs(context).edit().putStringSet("kidsTiles",chosen).putBoolean("kids",true).apply()}
    fun stop(context:Context){on=false;prefs(context).edit().putBoolean("kids",false).apply()}
}
/** What plays when a child taps: where it was, otherwise the first episode that was not seen. */
internal fun kidsNext(tile:OfflineTile,progress:(OfflineItem)->WatchProgress?):OfflineItem?{
    val ready=tile.items.filter{it.ready}
    return ready.firstOrNull{progress(it)?.seen!=true} ?: ready.firstOrNull()
}
internal fun kidsTiles(items:List<OfflineItem>,chosen:Set<String>)=offlineTiles(items.filter{it.ready}).filter{it.key in chosen}
/** The title that was on last and is not finished comes first, large. */
internal fun kidsFirst(tiles:List<OfflineTile>,progress:(OfflineItem)->WatchProgress?):OfflineTile?=
    tiles.filter{t->t.items.any{progress(it)?.seen!=true}}.maxByOrNull{t->t.items.maxOf{progress(it)?.lastPlayed ?: 0L}} ?: tiles.firstOrNull()

/** Asked once, by the adult: which titles may be seen. Nothing appears there by itself. */
@Composable internal fun KidsSetup(view:OfflineView,travel:OfflineTravel,close:()->Unit){
    val context=LocalContext.current
    val tiles=remember(view.items){offlineTiles(view.ready)}
    var chosen by remember{mutableStateOf(KidsMode.tiles.ifEmpty{tiles.filter{t->t.items.any{it.id in travel.trip?.titles.orEmpty()}}.map{it.key}.toSet()} intersect tiles.map{it.key}.toSet())}
    val locked=remember{context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure==true}
    AlertDialog(onDismissRequest=close,title={Text(tr("Wat mag je kind zien?"))},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text(if(locked)tr("StreamCore toont alleen dit. Eruit gaan kan met je schermvergrendeling.") else tr("StreamCore toont alleen dit. Eruit gaan kan door het slotje 3 seconden vast te houden."),style=MaterialTheme.typography.bodyMedium)
        LazyColumn(Modifier.heightIn(max=320.dp)){items(tiles,key={it.key}){t->
            Row(Modifier.fillMaxWidth().heightIn(min=48.dp).toggleable(t.key in chosen,role=Role.Checkbox){chosen=if(it)chosen+t.key else chosen-t.key}.testTag("kids-choice"),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Checkbox(t.key in chosen,null);Text(t.title,maxLines=2,overflow=TextOverflow.Ellipsis)
            }
        }}
    }},confirmButton={TextButton(onClick={KidsMode.start(context,chosen);close()},enabled=chosen.isNotEmpty(),modifier=Modifier.testTag("kids-start")){Text(tr("Kinderscherm aan"))}},dismissButton={TextButton(onClick=close){Text(tr("Annuleren"))}})
}

@Composable internal fun KidsScreen(vm:MainModel){
    val context=LocalContext.current;val view by OfflineShelf.state.collectAsState();val travel by OfflineTrips.state.collectAsState()
    val progress={i:OfflineItem->offlineMedia(i)?.let(vm::storedProgress)}
    val tiles=remember(view.items,KidsMode.tiles){kidsTiles(view.items,KidsMode.tiles)}
    val first=kidsFirst(tiles,progress)
    var open by rememberSaveable{mutableStateOf<String?>(null)};val series=tiles.firstOrNull{it.key==open}
    var now by remember{mutableLongStateOf(System.currentTimeMillis())}
    LaunchedEffect(Unit){while(true){delay(30_000);now=System.currentTimeMillis()}}
    // Back never leaves this screen; the lock does.
    BackHandler{open=null}
    fun tap(tile:OfflineTile){if(tile.items.size>1)open=tile.key else kidsNext(tile,progress)?.let{vm.playStored(it)}}
    Surface(Modifier.fillMaxSize().testTag("kids-screen"),color=MaterialTheme.colorScheme.background){
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(MaterialTheme.colorScheme.primaryContainer.copy(alpha=.55f),MaterialTheme.colorScheme.background,MaterialTheme.colorScheme.background))).safeDrawingPadding()){
            LazyVerticalGrid(GridCells.Adaptive(150.dp),Modifier.fillMaxSize(),contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(18.dp),horizontalArrangement=Arrangement.spacedBy(16.dp)){
                if(series!=null){
                    item(key="series",span={GridItemSpan(maxLineSpan)}){Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        FilledTonalIconButton(onClick={open=null},modifier=Modifier.size(56.dp)){Icon(Icons.Default.ArrowBack,tr("Terug"),Modifier.size(30.dp))}
                        Text(series.title,Modifier.weight(1f).padding(end=56.dp),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
                    }}
                    items(series.items,key={"episode:"+it.id},span={GridItemSpan(maxLineSpan)}){i->
                        Surface(onClick={vm.playStored(i)},modifier=Modifier.fillMaxWidth().testTag("kids-episode"),shape=MaterialTheme.shapes.extraLarge,color=MaterialTheme.colorScheme.surfaceContainerHigh){
                            Row(Modifier.heightIn(min=76.dp).padding(horizontal=18.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)){
                                Text("${i.card.episode}",style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                                Column(Modifier.weight(1f)){Text(i.card.title,style=MaterialTheme.typography.titleLarge,maxLines=2,overflow=TextOverflow.Ellipsis);KidsProgress(progress(i))}
                                if(progress(i)?.seen==true)Icon(Icons.Default.CheckCircle,tr("Bekeken"),tint=MaterialTheme.colorScheme.primary) else Icon(Icons.Default.PlayCircle,null,Modifier.size(40.dp))
                            }
                        }
                    }
                }else{
                    if(first==null)item(key="none",span={GridItemSpan(maxLineSpan)}){Column(Modifier.fillMaxWidth().padding(top=80.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp)){
                        if(!view.answered && view.linked)CircularProgressIndicator() else{Icon(Icons.Default.Movie,null,Modifier.size(64.dp));Text(tr("Er staat nog niets klaar"),style=MaterialTheme.typography.titleLarge)}
                    }}
                    else{
                        val next=kidsNext(first,progress)
                        item(key="hero",span={GridItemSpan(maxLineSpan)}){KidsHero(first,next,next?.let(progress),kidsArrival(first,next,travel,now,progress)){next?.let{vm.playStored(it)}}}
                        items(tiles,key={it.key}){t->Column(Modifier.clip(MaterialTheme.shapes.extraLarge).clickable{tap(t)}.testTag("kids-tile"),verticalArrangement=Arrangement.spacedBy(8.dp)){
                            Box(Modifier.fillMaxWidth().aspectRatio(2f/3f).clip(MaterialTheme.shapes.extraLarge).background(MaterialTheme.colorScheme.surfaceVariant)){
                                rememberOfflinePoster(t.items[0])?.let{Image(it,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)}
                            }
                            Text(t.title,Modifier.padding(horizontal=4.dp),style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                        }}
                    }
                }
            }
            KidsLock(Modifier.align(Alignment.TopEnd).padding(12.dp)){KidsMode.stop(context)}
        }
    }
}
@Composable private fun KidsProgress(p:WatchProgress?){p?.fraction()?.takeIf{it>0f && !p.seen}?.let{f->LinearProgressIndicator(progress={f},modifier=Modifier.fillMaxWidth().padding(top=8.dp).height(6.dp))}}
@Composable private fun KidsHero(tile:OfflineTile,next:OfflineItem?,p:WatchProgress?,arrival:String?,play:()->Unit){
    Surface(onClick=play,enabled=next!=null,modifier=Modifier.fillMaxWidth().padding(end=52.dp).testTag("kids-hero"),shape=MaterialTheme.shapes.extraLarge,color=MaterialTheme.colorScheme.surfaceContainerHigh){
        Row(Modifier.padding(16.dp),horizontalArrangement=Arrangement.spacedBy(18.dp),verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.width(110.dp).aspectRatio(2f/3f).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceVariant)){rememberOfflinePoster(tile.items[0])?.let{Image(it,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)}}
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text(tile.title,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold,maxLines=3,overflow=TextOverflow.Ellipsis)
                if(tile.series && next!=null)Text(next.card.title,style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                KidsProgress(p)
                Row(Modifier.clip(MaterialTheme.shapes.extraLarge).background(Color.White).padding(horizontal=18.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Icon(Icons.Default.PlayArrow,null,Modifier.size(32.dp),tint=Color.Black);Text(if((p?.resume() ?: 0L)>0L && p?.seen!=true)tr("Kijk verder") else tr("Kijken"),style=MaterialTheme.typography.titleLarge,color=Color.Black,maxLines=1)
                }
                if(arrival!=null)Text(arrival,style=MaterialTheme.typography.titleSmall,color=MaterialTheme.colorScheme.primary)
            }
        }
    }
}
/** In films and episodes, because a child does not have to read the clock for that. */
internal fun kidsArrival(tile:OfflineTile,next:OfflineItem?,travel:OfflineTravel,now:Long,progress:(OfflineItem)->WatchProgress?):String?{
    if(next==null)return null
    val minutes=offlineMinutes(next,travel,progress(next)) ?: return null
    if(!tile.series){
        val left=progress(next)?.takeIf{!it.seen}?.let{p->(p.resume()/60_000).toInt()} ?: 0
        return offlineFits(travel.trip,now,(minutes-left).coerceAtLeast(1))?.let{if(it>=1)tr("Past nog voor we er zijn") else tr("We zijn er al voor het einde")}
    }
    return when(val n=offlineFits(travel.trip,now,minutes)){null->null;0->tr("We zijn er bijna!");1->tr("Nog 1 aflevering, dan zijn we er");else->tr("Nog {0} afleveringen, dan zijn we er",n)}
}
/** With a screen lock on the device that lock decides; without one, holding for three seconds does. */
@Composable private fun KidsLock(modifier:Modifier,leave:()->Unit){
    val context=LocalContext.current;val done by rememberUpdatedState(leave)
    var hint by remember{mutableStateOf(false)}
    val ask=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){if(it.resultCode==Activity.RESULT_OK)done()}
    val guard=remember{context.getSystemService(KeyguardManager::class.java)}
    fun credential()=@Suppress("DEPRECATION") guard?.takeIf{it.isDeviceSecure}?.createConfirmDeviceCredentialIntent(tr("Kinderscherm uit"),tr("Alleen voor volwassenen"))
    LaunchedEffect(hint){if(hint){delay(2_500);hint=false}}
    val says=tr("Kinderscherm uit")
    Column(modifier,horizontalAlignment=Alignment.End){
        Box(Modifier.size(48.dp).clip(MaterialTheme.shapes.extraLarge).background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha=.7f)).testTag("kids-lock")
            .semantics{contentDescription=says;role=Role.Button;onClick{credential()?.let{ask.launch(it)} ?: run{hint=true};true};onLongClick{if(credential()==null)done();true}}
            .pointerInput(Unit){detectTapGestures(onPress={
                val lock=credential()
                if(lock!=null){if(tryAwaitRelease())runCatching{ask.launch(lock)}}
                else{hint=true;if(withTimeoutOrNull(3_000){tryAwaitRelease();true}==null)done()}
            })},contentAlignment=Alignment.Center){Icon(Icons.Default.Lock,null,Modifier.size(22.dp))}
        if(hint)Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.inverseSurface){Text(tr("Houd 3 seconden vast"),Modifier.padding(10.dp),style=MaterialTheme.typography.labelMedium)}
    }
}
